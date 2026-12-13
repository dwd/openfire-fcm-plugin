package org.igniterealtime.openfire.fcmpush;

import org.dom4j.DocumentHelper;
import org.dom4j.Element;
import org.dom4j.QName;
import org.jivesoftware.openfire.IQHandlerInfo;
import org.jivesoftware.openfire.handler.IQHandler;
import org.xmpp.packet.IQ;
import org.xmpp.packet.JID;
import org.xmpp.packet.PacketError;

import java.util.function.Predicate;

/**
 * Optional minimal IQ ({@link #NAMESPACE}) that hands out the <em>public</em> Firebase client
 * configuration (Sender ID + Web API Key, both needed by client-side Firebase SDKs to register for
 * push, never the private service-account key used server-side) to local requesters. Only answers
 * when {@link FcmPushProperties#isServeClientConfig()} is enabled; disabled by default so an
 * administrator must opt in to exposing these values over XMPP.
 */
public final class ClientConfigIqHandler extends IQHandler {
    public static final String NAMESPACE = "urn:xmpp:fcmpush:0:client-config";
    private final IQHandlerInfo info = new IQHandlerInfo("client-config", NAMESPACE);
    private final Predicate<JID> isLocal;

    public ClientConfigIqHandler(Predicate<JID> isLocal) {
        super("FCM Push Client Config Handler");
        this.isLocal = isLocal;
    }

    @Override
    public IQ handleIQ(IQ packet) {
        if (packet.getType() != IQ.Type.get) {
            return error(packet, PacketError.Condition.bad_request);
        }
        if (!isLocal.test(packet.getFrom())) {
            return error(packet, PacketError.Condition.not_authorized);
        }
        if (!FcmPushProperties.isServeClientConfig()) {
            return error(packet, PacketError.Condition.service_unavailable);
        }
        String senderId = FcmPushProperties.getClientSenderId();
        String webApiKey = FcmPushProperties.getClientWebApiKey();
        if (senderId == null || senderId.isBlank() || webApiKey == null || webApiKey.isBlank()) {
            return error(packet, PacketError.Condition.service_unavailable);
        }

        Element result = DocumentHelper.createElement(QName.get("client-config", NAMESPACE));
        result.addElement("sender-id").setText(senderId);
        result.addElement("web-api-key").setText(webApiKey);

        IQ response = IQ.createResultIQ(packet);
        response.setChildElement(result);
        return response;
    }

    private static IQ error(IQ packet, PacketError.Condition condition) {
        IQ response = IQ.createResultIQ(packet);
        response.setError(condition);
        return response;
    }

    @Override
    public IQHandlerInfo getInfo() { return info; }
}
