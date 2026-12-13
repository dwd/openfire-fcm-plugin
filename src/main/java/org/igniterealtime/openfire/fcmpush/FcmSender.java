package org.igniterealtime.openfire.fcmpush;

import com.google.auth.oauth2.GoogleCredentials;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * Sends XEP-0357 wake-up "data message" notifications to Google Firebase Cloud Messaging (FCM) via
 * the HTTP v1 API, authenticated with a Google service-account key through
 * {@code com.google.auth:google-auth-library-oauth2-http}.
 * <p>
 * A "data message" carries no human-visible notification payload (no title/body), only the summary
 * data a XEP-0357 app server is expected to deliver: a message count and, if known, the sender of the
 * most recent message. The client application is responsible for waking up and fetching the actual
 * message content over XMPP.
 */
final class FcmSender {
    private static final Logger LOG = LoggerFactory.getLogger(FcmSender.class);
    private static final List<String> FCM_SCOPES = List.of("https://www.googleapis.com/auth/firebase.messaging");

    private final HttpClient httpClient;
    private final AccessTokenSupplier accessTokenSupplier;

    FcmSender() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), FcmSender::mintAccessTokenFromConfiguredKeyFile);
    }

    /** For tests: lets a fake HTTP client and/or a fake access-token supplier stand in for real FCM/Google calls. */
    FcmSender(HttpClient httpClient, AccessTokenSupplier accessTokenSupplier) {
        this.httpClient = httpClient;
        this.accessTokenSupplier = accessTokenSupplier;
    }

    @FunctionalInterface
    interface AccessTokenSupplier {
        String get() throws IOException;
    }

    /**
     * Sends a wake-up notification for {@code token}. Returns the outcome so the caller can remove
     * stale token mappings; never throws (callers must still not depend on exceptions never occurring,
     * but any failure, including I/O, auth and malformed-response problems, is reported as
     * {@link Result#OTHER_ERROR} rather than propagated).
     */
    Result send(String projectId, String fcmToken, int messageCount, String lastMessageSender) {
        try {
            String accessToken = accessTokenSupplier.get();
            String body = buildRequestBody(fcmToken, messageCount, lastMessageSender);
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return interpret(response);
        } catch (Exception e) {
            LOG.warn("Failed to send FCM push notification: {}", e.getMessage(), e);
            return Result.OTHER_ERROR;
        }
    }

    private static String mintAccessTokenFromConfiguredKeyFile() throws IOException {
        String keyPath = FcmPushProperties.getServiceAccountKeyPath();
        if (keyPath == null || keyPath.isBlank()) {
            throw new IOException("No FCM service-account key file configured");
        }
        try (FileInputStream in = new FileInputStream(keyPath)) {
            GoogleCredentials credentials = GoogleCredentials.fromStream(in).createScoped(FCM_SCOPES);
            credentials.refreshIfExpired();
            return credentials.getAccessToken().getTokenValue();
        }
    }

    private static String buildRequestBody(String fcmToken, int messageCount, String lastMessageSender) {
        JSONObject data = new JSONObject();
        data.put("messageCount", String.valueOf(messageCount));
        if (lastMessageSender != null && !lastMessageSender.isEmpty()) {
            data.put("lastMessageSender", lastMessageSender);
        }

        JSONObject message = new JSONObject();
        message.put("token", fcmToken);
        message.put("data", data);

        JSONObject root = new JSONObject();
        root.put("message", message);
        return root.toString();
    }

    private static Result interpret(HttpResponse<String> response) {
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return Result.SUCCESS;
        }
        String body = response.body() == null ? "" : response.body();
        LOG.warn("FCM push failed with status {}: {}", response.statusCode(), body);
        if (isUnregistered(body)) {
            return Result.UNREGISTERED;
        }
        return Result.OTHER_ERROR;
    }

    private static boolean isUnregistered(String responseBody) {
        try {
            JSONObject json = new JSONObject(responseBody);
            JSONObject error = json.optJSONObject("error");
            if (error == null) {
                return false;
            }
            String status = error.optString("status", "");
            if ("UNREGISTERED".equals(status) || "NOT_FOUND".equals(status)) {
                return true;
            }
            // A malformed/invalid registration token also surfaces as INVALID_ARGUMENT, mentioning the
            // "token" request field in its error message; other INVALID_ARGUMENT causes are not retried
            // here, but are harmless to also drop since the token clearly cannot be delivered to as-is.
            return "INVALID_ARGUMENT".equals(status) && error.optString("message", "").toLowerCase().contains("token");
        } catch (Exception e) {
            return false;
        }
    }

    enum Result {
        SUCCESS,
        /** The token is no longer valid and should be removed from the store. */
        UNREGISTERED,
        OTHER_ERROR
    }
}
