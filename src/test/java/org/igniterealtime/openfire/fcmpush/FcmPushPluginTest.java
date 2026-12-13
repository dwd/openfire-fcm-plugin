package org.igniterealtime.openfire.fcmpush;

import org.jivesoftware.openfire.OfflineMessageListener;
import org.jivesoftware.openfire.handler.IQHandler;
import org.junit.jupiter.api.Test;
import org.xmpp.packet.JID;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FcmPushPluginTest {
    static final class Runtime implements FcmPushPlugin.Runtime {
        final List<IQHandler> iqHandlers = new ArrayList<>();
        final List<OfflineMessageListener> offlineListeners = new ArrayList<>();
        final Set<String> features = new HashSet<>();

        public void addFeature(String namespace) { features.add(namespace); }
        public void removeFeature(String namespace) { features.remove(namespace); }
        public void addIqHandler(IQHandler handler) { iqHandlers.add(handler); }
        public void removeIqHandler(IQHandler handler) { assertTrue(iqHandlers.remove(handler)); }
        public void addOfflineMessageListener(OfflineMessageListener listener) { offlineListeners.add(listener); }
        public void removeOfflineMessageListener(OfflineMessageListener listener) { assertTrue(offlineListeners.remove(listener)); }
        public boolean isLocal(JID jid) { return true; }
    }

    @Test void registersOnceAndUnregistersEverything() {
        var runtime = new Runtime();
        var store = new InMemoryTokenStore();
        var plugin = new FcmPushPlugin(store, runtime);

        plugin.initializePlugin(null, null);
        plugin.initializePlugin(null, null);

        assertEquals(2, runtime.iqHandlers.size());
        assertEquals(1, runtime.offlineListeners.size());
        assertTrue(runtime.features.contains(PushIqHandler.NAMESPACE));
        assertTrue(runtime.features.contains(ClientConfigIqHandler.NAMESPACE));
        assertSame(store, plugin.tokenStore());

        plugin.destroyPlugin();
        plugin.destroyPlugin();

        assertTrue(runtime.iqHandlers.isEmpty());
        assertTrue(runtime.offlineListeners.isEmpty());
        assertFalse(runtime.features.contains(PushIqHandler.NAMESPACE));
        assertFalse(runtime.features.contains(ClientConfigIqHandler.NAMESPACE));
    }

    @Test void canBeReinitializedAfterDestroy() {
        var runtime = new Runtime();
        var store = new InMemoryTokenStore();
        var plugin = new FcmPushPlugin(store, runtime);

        plugin.initializePlugin(null, null);
        plugin.destroyPlugin();
        plugin.initializePlugin(null, null);

        assertEquals(2, runtime.iqHandlers.size());
        assertEquals(1, runtime.offlineListeners.size());
        plugin.destroyPlugin();
    }
}
