package org.igniterealtime.openfire.fcmpush;

import java.util.Date;

/**
 * A single XEP-0357 push registration: maps an owner's bare JID and an opaque push node
 * (as supplied by the client in {@code <enable/>}) to the FCM registration token that should
 * receive wake-up notifications for that node.
 */
public record PushRegistration(String ownerJid, String node, String fcmToken, Date createdDate) {
}
