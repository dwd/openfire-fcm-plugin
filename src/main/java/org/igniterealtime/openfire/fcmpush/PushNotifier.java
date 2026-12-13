package org.igniterealtime.openfire.fcmpush;

import org.jivesoftware.openfire.OfflineMessage;
import org.jivesoftware.openfire.OfflineMessageListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xmpp.packet.Message;

import java.util.List;

/**
 * Bridges Openfire's {@link OfflineMessageListener} SPI to FCM: whenever a message is stored offline
 * for a local user that has at least one enabled push registration, sends a wake-up notification to
 * each of that user's registered tokens.
 * <p>
 * This never lets an FCM/network problem affect the offline-message storage path: every call into
 * {@link FcmSender} is wrapped so that at most a warning is logged.
 */
final class PushNotifier implements OfflineMessageListener {
    private static final Logger LOG = LoggerFactory.getLogger(PushNotifier.class);

    private final TokenStore tokenStore;
    private final FcmSender sender;

    PushNotifier(TokenStore tokenStore, FcmSender sender) {
        this.tokenStore = tokenStore;
        this.sender = sender;
    }

    @Override
    public void messageBounced(Message message) {
        // Not stored offline, so there is nothing to wake a client up for.
    }

    @Override
    public void messageStored(OfflineMessage message) {
        try {
            notify(message);
        } catch (Exception e) {
            LOG.warn("Failed to process offline message for FCM push notification: {}", e.getMessage(), e);
        }
    }

    private void notify(OfflineMessage message) {
        if (message.getTo() == null) {
            return;
        }
        String ownerJid = message.getTo().toBareJID();
        List<PushRegistration> registrations = tokenStore.list(ownerJid);
        if (registrations.isEmpty()) {
            return;
        }

        String projectId = FcmPushProperties.getProjectId();
        if (projectId == null || projectId.isBlank()) {
            LOG.warn("Skipping FCM push for {}: no FCM project id configured", ownerJid);
            return;
        }

        String lastMessageSender = message.getFrom() == null ? null : message.getFrom().toBareJID();
        for (PushRegistration registration : registrations) {
            try {
                FcmSender.Result result = sender.send(projectId, registration.fcmToken(), 1, lastMessageSender);
                if (result == FcmSender.Result.UNREGISTERED) {
                    LOG.info("Removing stale FCM registration for {} node {}", ownerJid, registration.node());
                    tokenStore.delete(ownerJid, registration.node());
                }
            } catch (Exception e) {
                LOG.warn("Failed to send FCM push to {} node {}: {}", ownerJid, registration.node(), e.getMessage(), e);
            }
        }
    }
}
