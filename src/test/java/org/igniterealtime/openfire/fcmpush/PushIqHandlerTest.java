package org.igniterealtime.openfire.fcmpush;

import org.dom4j.Element;
import org.junit.jupiter.api.Test;
import org.xmpp.forms.DataForm;
import org.xmpp.forms.FormField;
import org.xmpp.packet.IQ;
import org.xmpp.packet.JID;
import org.xmpp.packet.PacketError;

import static org.junit.jupiter.api.Assertions.*;

class PushIqHandlerTest {
    private static final JID USER = new JID("alice@example.com/mobile");
    private static final JID REMOTE_USER = new JID("mallory@evil.example.com/mobile");

    private static IQ enableIq(JID from, String jid, String node, String fcmToken) {
        IQ iq = new IQ(IQ.Type.set);
        iq.setFrom(from);
        Element enable = iq.setChildElement("enable", PushIqHandler.NAMESPACE);
        if (jid != null) enable.addAttribute("jid", jid);
        if (node != null) enable.addAttribute("node", node);
        if (fcmToken != null) {
            DataForm form = new DataForm(DataForm.Type.submit);
            FormField field = form.addField();
            field.setVariable(PushIqHandler.FCM_TOKEN_FIELD);
            field.addValue(fcmToken);
            enable.add(form.getElement());
        }
        return iq;
    }

    private static IQ disableIq(JID from, String jid, String node) {
        IQ iq = new IQ(IQ.Type.set);
        iq.setFrom(from);
        Element disable = iq.setChildElement("disable", PushIqHandler.NAMESPACE);
        if (jid != null) disable.addAttribute("jid", jid);
        if (node != null) disable.addAttribute("node", node);
        return iq;
    }

    @Test void enableStoresRegistrationAndReturnsResult() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);

        IQ response = handler.handleIQ(enableIq(USER, "push.example.com", "node1", "fcm-token-1"));

        assertNull(response.getError());
        assertEquals(1, store.list("alice@example.com").size());
        assertEquals("fcm-token-1", store.list("alice@example.com").get(0).fcmToken());
        assertEquals("node1", store.list("alice@example.com").get(0).node());
    }

    @Test void enableTwiceForSameNodeReplacesToken() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);

        handler.handleIQ(enableIq(USER, "push.example.com", "node1", "fcm-token-1"));
        handler.handleIQ(enableIq(USER, "push.example.com", "node1", "fcm-token-2"));

        assertEquals(1, store.list("alice@example.com").size());
        assertEquals("fcm-token-2", store.list("alice@example.com").get(0).fcmToken());
    }

    @Test void enableWithoutJidIsBadRequest() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);

        IQ response = handler.handleIQ(enableIq(USER, null, "node1", "fcm-token-1"));

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
        assertTrue(store.list("alice@example.com").isEmpty());
    }

    @Test void enableWithoutNodeIsBadRequest() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);

        IQ response = handler.handleIQ(enableIq(USER, "push.example.com", null, "fcm-token-1"));

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
    }

    @Test void enableWithoutFormIsBadRequest() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);

        IQ response = handler.handleIQ(enableIq(USER, "push.example.com", "node1", null));

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
    }

    @Test void enableWithoutFcmTokenFieldIsBadRequest() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);

        IQ iq = new IQ(IQ.Type.set);
        iq.setFrom(USER);
        Element enable = iq.setChildElement("enable", PushIqHandler.NAMESPACE);
        enable.addAttribute("jid", "push.example.com");
        enable.addAttribute("node", "node1");
        DataForm form = new DataForm(DataForm.Type.submit);
        enable.add(form.getElement());

        IQ response = handler.handleIQ(iq);

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
    }

    @Test void nonLocalRequesterIsRejected() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> false);

        IQ response = handler.handleIQ(enableIq(REMOTE_USER, "push.example.com", "node1", "fcm-token-1"));

        assertEquals(PacketError.Condition.not_authorized, response.getError().getCondition());
        assertTrue(store.registrations.isEmpty());
    }

    @Test void getRequestsAreRejected() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);
        IQ iq = new IQ(IQ.Type.get);
        iq.setFrom(USER);
        iq.setChildElement("enable", PushIqHandler.NAMESPACE);

        IQ response = handler.handleIQ(iq);

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
    }

    @Test void disableWithNodeRemovesOnlyThatRegistration() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);
        handler.handleIQ(enableIq(USER, "push.example.com", "node1", "token1"));
        handler.handleIQ(enableIq(USER, "push.example.com", "node2", "token2"));

        IQ response = handler.handleIQ(disableIq(USER, "push.example.com", "node1"));

        assertNull(response.getError());
        assertEquals(1, store.list("alice@example.com").size());
        assertEquals("node2", store.list("alice@example.com").get(0).node());
    }

    @Test void disableWithoutNodeRemovesAllRegistrationsForOwner() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);
        handler.handleIQ(enableIq(USER, "push.example.com", "node1", "token1"));
        handler.handleIQ(enableIq(USER, "push.example.com", "node2", "token2"));

        IQ response = handler.handleIQ(disableIq(USER, "push.example.com", null));

        assertNull(response.getError());
        assertTrue(store.list("alice@example.com").isEmpty());
    }

    @Test void disableWithoutJidIsBadRequest() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);

        IQ response = handler.handleIQ(disableIq(USER, null, "node1"));

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
    }

    @Test void unknownChildElementIsBadRequest() {
        var store = new InMemoryTokenStore();
        var handler = new PushIqHandler(store, jid -> true);
        IQ iq = new IQ(IQ.Type.set);
        iq.setFrom(USER);
        iq.setChildElement("frobnicate", PushIqHandler.NAMESPACE);

        IQ response = handler.handleIQ(iq);

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
    }
}
