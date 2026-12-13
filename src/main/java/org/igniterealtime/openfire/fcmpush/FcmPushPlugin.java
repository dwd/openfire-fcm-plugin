package org.igniterealtime.openfire.fcmpush;

import org.jivesoftware.openfire.OfflineMessageListener;
import org.jivesoftware.openfire.OfflineMessageStrategy;
import org.jivesoftware.openfire.XMPPServer;
import org.jivesoftware.openfire.container.Plugin;
import org.jivesoftware.openfire.container.PluginManager;
import org.jivesoftware.openfire.handler.IQHandler;
import org.xmpp.packet.JID;

import java.io.File;

/**
 * Main entry point for the FCM Push Relay plugin: a XEP-0357 Push Notifications "App Server" that
 * independently implements both the client-facing {@code urn:xmpp:push:0} registration handling and
 * the backend relay to Google Firebase Cloud Messaging (see README.md for the integration rationale).
 * <p>
 * Follows the injectable {@link Runtime}/package-private-constructor pattern used by other Openfire
 * plugins in this ecosystem (e.g. the Spiffing plugin's {@code SpiffingPlugin}) so that
 * {@link #initializePlugin(PluginManager, File)} can be exercised in unit tests with fakes, without a
 * running Openfire server.
 */
public final class FcmPushPlugin implements Plugin {

    interface Runtime {
        void addFeature(String namespace);
        void removeFeature(String namespace);
        void addIqHandler(IQHandler handler);
        void removeIqHandler(IQHandler handler);
        void addOfflineMessageListener(OfflineMessageListener listener);
        void removeOfflineMessageListener(OfflineMessageListener listener);
        boolean isLocal(JID jid);
    }

    private TokenStore tokenStore;
    private final Runtime runtime;

    private PushIqHandler pushIqHandler;
    private ClientConfigIqHandler clientConfigIqHandler;
    private PushNotifier pushNotifier;

    public FcmPushPlugin() {
        this.runtime = new Runtime() {
            public void addFeature(String namespace) { XMPPServer.getInstance().getIQDiscoInfoHandler().addServerFeature(namespace); }
            public void removeFeature(String namespace) { XMPPServer.getInstance().getIQDiscoInfoHandler().removeServerFeature(namespace); }
            public void addIqHandler(IQHandler handler) { XMPPServer.getInstance().getIQRouter().addHandler(handler); }
            public void removeIqHandler(IQHandler handler) { XMPPServer.getInstance().getIQRouter().removeHandler(handler); }
            public void addOfflineMessageListener(OfflineMessageListener listener) { OfflineMessageStrategy.addListener(listener); }
            public void removeOfflineMessageListener(OfflineMessageListener listener) { OfflineMessageStrategy.removeListener(listener); }
            public boolean isLocal(JID jid) { return XMPPServer.getInstance().isLocal(jid); }
        };
    }

    FcmPushPlugin(TokenStore tokenStore, Runtime runtime) {
        this.tokenStore = tokenStore;
        this.runtime = runtime;
    }

    @Override
    public synchronized void initializePlugin(PluginManager manager, File directory) {
        if (pushIqHandler != null) return;
        if (tokenStore == null) {
            tokenStore = new DatabaseTokenStore();
        }

        pushIqHandler = new PushIqHandler(tokenStore, runtime::isLocal);
        runtime.addIqHandler(pushIqHandler);
        runtime.addFeature(PushIqHandler.NAMESPACE);

        clientConfigIqHandler = new ClientConfigIqHandler(runtime::isLocal);
        runtime.addIqHandler(clientConfigIqHandler);
        runtime.addFeature(ClientConfigIqHandler.NAMESPACE);

        pushNotifier = new PushNotifier(tokenStore, new FcmSender());
        runtime.addOfflineMessageListener(pushNotifier);
    }

    @Override
    public synchronized void destroyPlugin() {
        if (pushIqHandler != null) {
            runtime.removeIqHandler(pushIqHandler);
            runtime.removeFeature(PushIqHandler.NAMESPACE);
            pushIqHandler = null;
        }
        if (clientConfigIqHandler != null) {
            runtime.removeIqHandler(clientConfigIqHandler);
            runtime.removeFeature(ClientConfigIqHandler.NAMESPACE);
            clientConfigIqHandler = null;
        }
        if (pushNotifier != null) {
            runtime.removeOfflineMessageListener(pushNotifier);
            pushNotifier = null;
        }
    }

    public TokenStore tokenStore() { return tokenStore; }
}
