package org.igniterealtime.openfire.fcmpush;

import org.jivesoftware.util.SystemProperty;

/**
 * Admin-configured settings for the FCM Push Relay, managed via Openfire's SystemProperty framework.
 * <p>
 * Each setting also keeps an in-process override, used preferentially over the (database-backed)
 * {@link SystemProperty} whenever it has been explicitly set, mirroring the Spiffing plugin's
 * {@code SpiffingProperties} idiom. This matters because {@link SystemProperty#setValue(Object)}/
 * {@link SystemProperty#getValue()} silently no-op while Openfire considers itself still in "setup
 * mode" (e.g. no database connection provider configured), which is always true in unit tests that
 * exercise this class without a running Openfire server.
 */
public final class FcmPushProperties {
    private static volatile String serviceAccountKeyPathOverride;
    private static volatile String projectIdOverride;
    private static volatile Boolean serveClientConfigOverride;
    private static volatile String clientSenderIdOverride;
    private static volatile String clientWebApiKeyOverride;

    /** Absolute path to the Google service-account JSON key file used to authenticate to FCM. */
    @SuppressWarnings("unchecked")
    public static final SystemProperty<String> SERVICE_ACCOUNT_KEY_PATH =
        (SystemProperty<String>) SystemProperty.getProperty("plugin.fcmpush.serviceAccountKeyPath")
            .orElseGet(() -> SystemProperty.Builder.ofType(String.class)
                .setKey("plugin.fcmpush.serviceAccountKeyPath")
                .setDefaultValue(null)
                .setDynamic(true)
                .build());

    /** The Firebase/Google Cloud project id that owns the FCM messaging endpoint. */
    @SuppressWarnings("unchecked")
    public static final SystemProperty<String> PROJECT_ID =
        (SystemProperty<String>) SystemProperty.getProperty("plugin.fcmpush.projectId")
            .orElseGet(() -> SystemProperty.Builder.ofType(String.class)
                .setKey("plugin.fcmpush.projectId")
                .setDefaultValue(null)
                .setDynamic(true)
                .build());

    /** Whether to serve the public Firebase client config (Sender ID + Web API Key) via {@link ClientConfigIqHandler}. */
    @SuppressWarnings("unchecked")
    public static final SystemProperty<Boolean> SERVE_CLIENT_CONFIG =
        (SystemProperty<Boolean>) SystemProperty.getProperty("plugin.fcmpush.serveClientConfig")
            .orElseGet(() -> SystemProperty.Builder.ofType(Boolean.class)
                .setKey("plugin.fcmpush.serveClientConfig")
                .setDefaultValue(false)
                .setDynamic(true)
                .build());

    /** Public Firebase "Sender ID" (a.k.a. the project's GCM/FCM numeric sender id). Not secret. */
    @SuppressWarnings("unchecked")
    public static final SystemProperty<String> CLIENT_SENDER_ID =
        (SystemProperty<String>) SystemProperty.getProperty("plugin.fcmpush.clientSenderId")
            .orElseGet(() -> SystemProperty.Builder.ofType(String.class)
                .setKey("plugin.fcmpush.clientSenderId")
                .setDefaultValue(null)
                .setDynamic(true)
                .build());

    /** Public Firebase Web API Key for client-side SDK initialization. Not secret (unlike the service-account key). */
    @SuppressWarnings("unchecked")
    public static final SystemProperty<String> CLIENT_WEB_API_KEY =
        (SystemProperty<String>) SystemProperty.getProperty("plugin.fcmpush.clientWebApiKey")
            .orElseGet(() -> SystemProperty.Builder.ofType(String.class)
                .setKey("plugin.fcmpush.clientWebApiKey")
                .setDefaultValue(null)
                .setDynamic(true)
                .build());

    public static String getServiceAccountKeyPath() {
        if (serviceAccountKeyPathOverride != null) {
            return serviceAccountKeyPathOverride;
        }
        return SERVICE_ACCOUNT_KEY_PATH.getValue();
    }

    public static void setServiceAccountKeyPath(String path) {
        serviceAccountKeyPathOverride = path;
        try {
            SERVICE_ACCOUNT_KEY_PATH.setValue(path);
        } catch (Exception ignored) {}
    }

    public static String getProjectId() {
        if (projectIdOverride != null) {
            return projectIdOverride;
        }
        return PROJECT_ID.getValue();
    }

    public static void setProjectId(String projectId) {
        projectIdOverride = projectId;
        try {
            PROJECT_ID.setValue(projectId);
        } catch (Exception ignored) {}
    }

    public static boolean isServeClientConfig() {
        if (serveClientConfigOverride != null) {
            return serveClientConfigOverride;
        }
        Boolean val = SERVE_CLIENT_CONFIG.getValue();
        return val != null && val;
    }

    public static void setServeClientConfig(boolean serve) {
        serveClientConfigOverride = serve;
        try {
            SERVE_CLIENT_CONFIG.setValue(serve);
        } catch (Exception ignored) {}
    }

    public static String getClientSenderId() {
        if (clientSenderIdOverride != null) {
            return clientSenderIdOverride;
        }
        return CLIENT_SENDER_ID.getValue();
    }

    public static void setClientSenderId(String senderId) {
        clientSenderIdOverride = senderId;
        try {
            CLIENT_SENDER_ID.setValue(senderId);
        } catch (Exception ignored) {}
    }

    public static String getClientWebApiKey() {
        if (clientWebApiKeyOverride != null) {
            return clientWebApiKeyOverride;
        }
        return CLIENT_WEB_API_KEY.getValue();
    }

    public static void setClientWebApiKey(String webApiKey) {
        clientWebApiKeyOverride = webApiKey;
        try {
            CLIENT_WEB_API_KEY.setValue(webApiKey);
        } catch (Exception ignored) {}
    }

    private FcmPushProperties() {}
}
