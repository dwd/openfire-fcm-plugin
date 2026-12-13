package org.igniterealtime.openfire.fcmpush;

import java.util.ArrayList;
import java.util.List;

/** A simple in-memory {@link TokenStore} fake, shared by tests that don't need a real database. */
final class InMemoryTokenStore implements TokenStore {
    final List<PushRegistration> registrations = new ArrayList<>();

    @Override
    public List<PushRegistration> list(String ownerJid) {
        return registrations.stream().filter(r -> r.ownerJid().equals(ownerJid)).toList();
    }

    @Override
    public void save(PushRegistration registration) {
        registrations.removeIf(r -> r.ownerJid().equals(registration.ownerJid()) && r.node().equals(registration.node()));
        registrations.add(registration);
    }

    @Override
    public void delete(String ownerJid, String node) {
        registrations.removeIf(r -> r.ownerJid().equals(ownerJid) && r.node().equals(node));
    }

    @Override
    public void deleteAll(String ownerJid) {
        registrations.removeIf(r -> r.ownerJid().equals(ownerJid));
    }
}
