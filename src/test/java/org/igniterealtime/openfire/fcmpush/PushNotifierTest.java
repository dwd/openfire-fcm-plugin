package org.igniterealtime.openfire.fcmpush;

import org.jivesoftware.openfire.OfflineMessage;
import org.junit.jupiter.api.Test;
import org.xmpp.packet.Message;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PushNotifierTest {

    private static OfflineMessage offlineMessage(String from, String to) {
        Message message = new Message();
        message.setFrom(from);
        message.setTo(to);
        message.setBody("hello");
        return new OfflineMessage(new Date(), message.getElement());
    }

    @Test void sendsNotificationForEachRegisteredToken() {
        var store = new InMemoryTokenStore();
        store.save(new PushRegistration("alice@example.com", "node1", "token1", new Date()));
        store.save(new PushRegistration("alice@example.com", "node2", "token2", new Date()));
        FcmSender sender = mock(FcmSender.class);
        when(sender.send(anyString(), anyString(), anyInt(), anyString())).thenReturn(FcmSender.Result.SUCCESS);
        FcmPushProperties.setProjectId("test-project");
        var notifier = new PushNotifier(store, sender);

        notifier.messageStored(offlineMessage("bob@example.com", "alice@example.com/mobile"));

        verify(sender).send("test-project", "token1", 1, "bob@example.com");
        verify(sender).send("test-project", "token2", 1, "bob@example.com");
    }

    @Test void doesNothingWhenNoRegistrations() {
        var store = new InMemoryTokenStore();
        FcmSender sender = mock(FcmSender.class);
        FcmPushProperties.setProjectId("test-project");
        var notifier = new PushNotifier(store, sender);

        notifier.messageStored(offlineMessage("bob@example.com", "alice@example.com/mobile"));

        verifyNoInteractions(sender);
    }

    @Test void skipsSendWhenProjectIdNotConfigured() {
        var store = new InMemoryTokenStore();
        store.save(new PushRegistration("alice@example.com", "node1", "token1", new Date()));
        FcmSender sender = mock(FcmSender.class);
        FcmPushProperties.setProjectId(null);
        var notifier = new PushNotifier(store, sender);

        notifier.messageStored(offlineMessage("bob@example.com", "alice@example.com/mobile"));

        verifyNoInteractions(sender);
    }

    @Test void removesStaleTokenOnUnregisteredResult() {
        var store = new InMemoryTokenStore();
        store.save(new PushRegistration("alice@example.com", "node1", "stale-token", new Date()));
        FcmSender sender = mock(FcmSender.class);
        when(sender.send(anyString(), eq("stale-token"), anyInt(), any())).thenReturn(FcmSender.Result.UNREGISTERED);
        FcmPushProperties.setProjectId("test-project");
        var notifier = new PushNotifier(store, sender);

        notifier.messageStored(offlineMessage("bob@example.com", "alice@example.com/mobile"));

        assertTrue(store.list("alice@example.com").isEmpty());
    }

    @Test void keepsTokenOnOtherErrorResult() {
        var store = new InMemoryTokenStore();
        store.save(new PushRegistration("alice@example.com", "node1", "token1", new Date()));
        FcmSender sender = mock(FcmSender.class);
        when(sender.send(anyString(), anyString(), anyInt(), any())).thenReturn(FcmSender.Result.OTHER_ERROR);
        FcmPushProperties.setProjectId("test-project");
        var notifier = new PushNotifier(store, sender);

        notifier.messageStored(offlineMessage("bob@example.com", "alice@example.com/mobile"));

        assertEquals(1, store.list("alice@example.com").size());
    }

    @Test void senderExceptionDoesNotPropagate() {
        var store = new InMemoryTokenStore();
        store.save(new PushRegistration("alice@example.com", "node1", "token1", new Date()));
        FcmSender sender = mock(FcmSender.class);
        when(sender.send(anyString(), anyString(), anyInt(), any())).thenThrow(new RuntimeException("boom"));
        FcmPushProperties.setProjectId("test-project");
        var notifier = new PushNotifier(store, sender);

        assertDoesNotThrow(() -> notifier.messageStored(offlineMessage("bob@example.com", "alice@example.com/mobile")));
    }

    @Test void messageBouncedIsANoOp() {
        var store = new InMemoryTokenStore();
        FcmSender sender = mock(FcmSender.class);
        var notifier = new PushNotifier(store, sender);

        assertDoesNotThrow(() -> notifier.messageBounced(new Message()));
        verifyNoInteractions(sender);
    }
}
