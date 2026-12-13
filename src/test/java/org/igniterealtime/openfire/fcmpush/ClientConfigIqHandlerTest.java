package org.igniterealtime.openfire.fcmpush;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.xmpp.packet.IQ;
import org.xmpp.packet.JID;
import org.xmpp.packet.PacketError;

import static org.junit.jupiter.api.Assertions.*;

class ClientConfigIqHandlerTest {
    private static final JID USER = new JID("alice@example.com/mobile");

    @AfterEach void resetProperties() {
        FcmPushProperties.setServeClientConfig(false);
        FcmPushProperties.setClientSenderId(null);
        FcmPushProperties.setClientWebApiKey(null);
    }

    private static IQ getIq(JID from) {
        IQ iq = new IQ(IQ.Type.get);
        iq.setFrom(from);
        iq.setChildElement("client-config", ClientConfigIqHandler.NAMESPACE);
        return iq;
    }

    @Test void returnsConfigWhenEnabledAndConfigured() {
        FcmPushProperties.setServeClientConfig(true);
        FcmPushProperties.setClientSenderId("1234567890");
        FcmPushProperties.setClientWebApiKey("AIzaFake");
        var handler = new ClientConfigIqHandler(jid -> true);

        IQ response = handler.handleIQ(getIq(USER));

        assertNull(response.getError());
        assertEquals("1234567890", response.getChildElement().elementText("sender-id"));
        assertEquals("AIzaFake", response.getChildElement().elementText("web-api-key"));
    }

    @Test void disabledByDefaultReturnsServiceUnavailable() {
        var handler = new ClientConfigIqHandler(jid -> true);

        IQ response = handler.handleIQ(getIq(USER));

        assertEquals(PacketError.Condition.service_unavailable, response.getError().getCondition());
    }

    @Test void enabledButNotConfiguredReturnsServiceUnavailable() {
        FcmPushProperties.setServeClientConfig(true);
        var handler = new ClientConfigIqHandler(jid -> true);

        IQ response = handler.handleIQ(getIq(USER));

        assertEquals(PacketError.Condition.service_unavailable, response.getError().getCondition());
    }

    @Test void nonLocalRequesterIsRejected() {
        FcmPushProperties.setServeClientConfig(true);
        FcmPushProperties.setClientSenderId("1234567890");
        FcmPushProperties.setClientWebApiKey("AIzaFake");
        var handler = new ClientConfigIqHandler(jid -> false);

        IQ response = handler.handleIQ(getIq(USER));

        assertEquals(PacketError.Condition.not_authorized, response.getError().getCondition());
    }

    @Test void setRequestsAreRejected() {
        FcmPushProperties.setServeClientConfig(true);
        FcmPushProperties.setClientSenderId("1234567890");
        FcmPushProperties.setClientWebApiKey("AIzaFake");
        var handler = new ClientConfigIqHandler(jid -> true);
        IQ iq = new IQ(IQ.Type.set);
        iq.setFrom(USER);
        iq.setChildElement("client-config", ClientConfigIqHandler.NAMESPACE);

        IQ response = handler.handleIQ(iq);

        assertEquals(PacketError.Condition.bad_request, response.getError().getCondition());
    }
}
