package org.igniterealtime.openfire.fcmpush;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Exercises {@link FcmSender} against a mocked {@link HttpClient} and a fake access-token supplier:
 * this never calls real Firebase/Google endpoints, per AGENTS.md.
 */
class FcmSenderTest {
    @SuppressWarnings("unchecked")
    private static HttpResponse<String> mockResponse(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }

    @Test void successfulSendReturnsSuccess() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        doReturn(mockResponse(200, "{}")).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        FcmSender.Result result = sender.send("my-project", "token-abc", 1, "bob@example.com");

        assertEquals(FcmSender.Result.SUCCESS, result);
    }

    @Test void sendsCorrectUrlAndAuthorizationHeader() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        doReturn(mockResponse(200, "{}")).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        sender.send("my-project", "token-abc", 1, "bob@example.com");

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(captor.capture(), any());
        HttpRequest request = captor.getValue();
        assertEquals("https://fcm.googleapis.com/v1/projects/my-project/messages:send", request.uri().toString());
        assertEquals(java.util.List.of("Bearer fake-access-token"), request.headers().allValues("Authorization"));
    }

    @Test void unregisteredStatusIsRecognised() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        String body = "{\"error\":{\"status\":\"UNREGISTERED\",\"message\":\"Requested entity was not found.\"}}";
        doReturn(mockResponse(404, body)).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        FcmSender.Result result = sender.send("my-project", "token-abc", 1, null);

        assertEquals(FcmSender.Result.UNREGISTERED, result);
    }

    @Test void notFoundStatusIsRecognisedAsUnregistered() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        String body = "{\"error\":{\"status\":\"NOT_FOUND\",\"message\":\"not found\"}}";
        doReturn(mockResponse(404, body)).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        assertEquals(FcmSender.Result.UNREGISTERED, sender.send("my-project", "token-abc", 1, null));
    }

    @Test void invalidTokenArgumentIsRecognisedAsUnregistered() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        String body = "{\"error\":{\"status\":\"INVALID_ARGUMENT\",\"message\":\"The registration token is not a valid FCM registration token\"}}";
        doReturn(mockResponse(400, body)).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        assertEquals(FcmSender.Result.UNREGISTERED, sender.send("my-project", "token-abc", 1, null));
    }

    @Test void otherInvalidArgumentIsNotTreatedAsUnregistered() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        String body = "{\"error\":{\"status\":\"INVALID_ARGUMENT\",\"message\":\"Required field message is missing.\"}}";
        doReturn(mockResponse(400, body)).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        assertEquals(FcmSender.Result.OTHER_ERROR, sender.send("my-project", "token-abc", 1, null));
    }

    @Test void unknownErrorIsOtherError() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        doReturn(mockResponse(500, "{\"error\":{\"status\":\"INTERNAL\"}}")).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        assertEquals(FcmSender.Result.OTHER_ERROR, sender.send("my-project", "token-abc", 1, null));
    }

    @Test void ioExceptionDuringSendIsOtherErrorNotThrown() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        when(httpClient.send(any(), any())).thenThrow(new IOException("network down"));
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        assertEquals(FcmSender.Result.OTHER_ERROR, sender.send("my-project", "token-abc", 1, null));
    }

    @Test void accessTokenFailureIsOtherErrorNotThrown() {
        HttpClient httpClient = mock(HttpClient.class);
        FcmSender sender = new FcmSender(httpClient, () -> { throw new IOException("no credentials"); });

        assertEquals(FcmSender.Result.OTHER_ERROR, sender.send("my-project", "token-abc", 1, null));
    }

    @Test void malformedResponseBodyIsOtherErrorNotThrown() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        doReturn(mockResponse(400, "not json")).when(httpClient).send(any(), any());
        FcmSender sender = new FcmSender(httpClient, () -> "fake-access-token");

        assertEquals(FcmSender.Result.OTHER_ERROR, sender.send("my-project", "token-abc", 1, null));
    }
}
