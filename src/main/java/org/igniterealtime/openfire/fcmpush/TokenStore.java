package org.igniterealtime.openfire.fcmpush;

import java.util.List;

/**
 * Persists the mapping from (owner bare JID, push node) to FCM registration token.
 */
public interface TokenStore {
    /** All registrations owned by {@code ownerJid} (bare JID), in no particular order. */
    List<PushRegistration> list(String ownerJid);

    /** Creates or replaces the registration for {@code registration.ownerJid()}/{@code registration.node()}. */
    void save(PushRegistration registration);

    /** Removes the registration for {@code ownerJid}/{@code node}, if any. */
    void delete(String ownerJid, String node);

    /** Removes all registrations owned by {@code ownerJid}. */
    void deleteAll(String ownerJid);
}
