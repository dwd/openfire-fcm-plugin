package org.igniterealtime.openfire.fcmpush;

import org.dom4j.Element;
import org.jivesoftware.openfire.IQHandlerInfo;
import org.jivesoftware.openfire.handler.IQHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xmpp.forms.DataForm;
import org.xmpp.forms.FormField;
import org.xmpp.packet.IQ;
import org.xmpp.packet.JID;
import org.xmpp.packet.PacketError;

import java.util.function.Predicate;

/**
 * Handles the client-facing XEP-0357 ({@code urn:xmpp:push:0}) registration IQs: {@code <enable/>}
 * and {@code <disable/>}.
 * <p>
 * {@code <enable/>} must carry a {@code jid} attribute (the push service JID the client is
 * registering with, which must be local to this server) and a {@code node} attribute (an opaque
 * token chosen by the client to identify this registration). It must also carry a
 * {@code <x xmlns='jabber:x:data' type='submit'>} data form with a field named
 * {@value #FCM_TOKEN_FIELD}, whose value is the FCM registration token that this server should
 * target with wake-up notifications for this registration. This field name is this plugin's own
 * convention (documented in README.md), chosen because XEP-0357 deliberately leaves the publish-options
 * form's fields unspecified for app-server-specific use.
 * <p>
 * {@code <disable/>} must carry a {@code jid} attribute; if a {@code node} attribute is also present,
 * only that single registration is removed, otherwise every registration for that {@code jid} owned by
 * the requester is removed.
 * <p>
 * Only requests from JIDs local to this server are served, since push registrations are stored against
 * the resource owner's own account.
 */
public final class PushIqHandler extends IQHandler {
    private static final Logger LOG = LoggerFactory.getLogger(PushIqHandler.class);

    public static final String NAMESPACE = "urn:xmpp:push:0";

    /** Name of the {@code jabber:x:data} form field carrying the FCM registration token. See class Javadoc. */
    public static final String FCM_TOKEN_FIELD = "fcm_token";

    private final IQHandlerInfo info = new IQHandlerInfo("pubsub", NAMESPACE);
    private final TokenStore tokenStore;
    private final Predicate<JID> isLocal;

    public PushIqHandler(TokenStore tokenStore, Predicate<JID> isLocal) {
        super("XEP-0357 Push Notifications Handler");
        this.tokenStore = tokenStore;
        this.isLocal = isLocal;
    }

    @Override
    public IQ handleIQ(IQ packet) {
        if (packet.getType() != IQ.Type.set) {
            return error(packet, PacketError.Condition.bad_request);
        }
        if (!isLocal.test(packet.getFrom())) {
            return error(packet, PacketError.Condition.not_authorized);
        }
        Element request = packet.getChildElement();
        if (request == null) {
            return error(packet, PacketError.Condition.bad_request);
        }
        String ownerJid = packet.getFrom().toBareJID();
        if ("enable".equals(request.getName())) {
            return handleEnable(packet, request, ownerJid);
        } else if ("disable".equals(request.getName())) {
            return handleDisable(packet, request, ownerJid);
        }
        return error(packet, PacketError.Condition.bad_request);
    }

    private IQ handleEnable(IQ packet, Element request, String ownerJid) {
        String jid = request.attributeValue("jid");
        String node = request.attributeValue("node");
        if (jid == null || jid.isEmpty() || node == null || node.isEmpty()) {
            return error(packet, PacketError.Condition.bad_request);
        }

        Element formElement = request.element(org.dom4j.QName.get(DataForm.ELEMENT_NAME, DataForm.NAMESPACE));
        if (formElement == null) {
            return error(packet, PacketError.Condition.bad_request);
        }
        DataForm form = new DataForm(formElement);
        FormField field = form.getField(FCM_TOKEN_FIELD);
        String fcmToken = field == null ? null : field.getFirstValue();
        if (fcmToken == null || fcmToken.isEmpty()) {
            return error(packet, PacketError.Condition.bad_request);
        }

        tokenStore.save(new PushRegistration(ownerJid, node, fcmToken, new java.util.Date()));
        LOG.debug("Enabled FCM push for {} node {}", ownerJid, node);
        return IQ.createResultIQ(packet);
    }

    private IQ handleDisable(IQ packet, Element request, String ownerJid) {
        String jid = request.attributeValue("jid");
        if (jid == null || jid.isEmpty()) {
            return error(packet, PacketError.Condition.bad_request);
        }
        String node = request.attributeValue("node");
        if (node == null || node.isEmpty()) {
            tokenStore.deleteAll(ownerJid);
            LOG.debug("Disabled all FCM push registrations for {}", ownerJid);
        } else {
            tokenStore.delete(ownerJid, node);
            LOG.debug("Disabled FCM push for {} node {}", ownerJid, node);
        }
        return IQ.createResultIQ(packet);
    }

    private static IQ error(IQ packet, PacketError.Condition condition) {
        IQ response = IQ.createResultIQ(packet);
        response.setError(condition);
        return response;
    }

    @Override
    public IQHandlerInfo getInfo() { return info; }
}
