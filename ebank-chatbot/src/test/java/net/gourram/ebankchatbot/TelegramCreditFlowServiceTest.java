package net.gourram.ebankchatbot;

import net.gourram.ebankchatbot.agents.EbankAgent;
import net.gourram.ebankchatbot.services.CreditMcpClient;
import net.gourram.ebankchatbot.services.TelegramCreditFlowService;
import net.gourram.ebankchatbot.services.TelegramLinkClient;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class TelegramCreditFlowServiceTest {

    @Test
    void interruptedFlowBeforeConfirmationDoesNotCallMcp() {
        TelegramLinkClient linkClient = mock(TelegramLinkClient.class);
        CreditMcpClient mcpClient = mock(CreditMcpClient.class);
        EbankAgent agent = mock(EbankAgent.class);
        when(linkClient.findLinkedClientId("chat-1")).thenReturn(Optional.of("client1"));

        TelegramCreditFlowService flow = new TelegramCreditFlowService(linkClient, mcpClient, agent);

        assertThat(flow.handleMessage("chat-1", "/credit")).contains("montant");
        assertThat(flow.handleMessage("chat-1", "50000")).contains("durée");
        assertThat(flow.handleMessage("chat-1", "24")).contains("Récapitulatif");
        String cancelled = flow.handleMessage("chat-1", "NON");

        assertThat(cancelled).contains("annulée");
        verifyNoInteractions(mcpClient);
    }

    @Test
    void explicitConfirmationCallsMcpAndReturnsReference() {
        TelegramLinkClient linkClient = mock(TelegramLinkClient.class);
        CreditMcpClient mcpClient = mock(CreditMcpClient.class);
        EbankAgent agent = mock(EbankAgent.class);
        when(linkClient.findLinkedClientId("chat-2")).thenReturn(Optional.of("client1"));
        when(mcpClient.submitCreditRequest(eq("chat-2"), eq(new BigDecimal("75000")), eq(36)))
                .thenReturn("{\"reference\":\"CR-1234567890ABC\",\"status\":\"EN_ATTENTE\"}");

        TelegramCreditFlowService flow = new TelegramCreditFlowService(linkClient, mcpClient, agent);

        flow.handleMessage("chat-2", "/credit");
        flow.handleMessage("chat-2", "75000");
        flow.handleMessage("chat-2", "36");
        String confirmed = flow.handleMessage("chat-2", "OUI");

        assertThat(confirmed).contains("CR-1234567890ABC");
        verify(mcpClient).submitCreditRequest("chat-2", new BigDecimal("75000"), 36);
    }

    @Test
    void statusCommandUsesMcpTrackingTools() {
        TelegramLinkClient linkClient = mock(TelegramLinkClient.class);
        CreditMcpClient mcpClient = mock(CreditMcpClient.class);
        EbankAgent agent = mock(EbankAgent.class);
        when(linkClient.findLinkedClientId("chat-3")).thenReturn(Optional.of("client1"));
        when(mcpClient.getMyCreditRequests("chat-3")).thenReturn("[{\"reference\":\"CR-AAA\",\"status\":\"ACCEPTEE\"}]");

        TelegramCreditFlowService flow = new TelegramCreditFlowService(linkClient, mcpClient, agent);
        String reply = flow.handleMessage("chat-3", "/mes-demandes");

        assertThat(reply).contains("CR-AAA").contains("ACCEPTEE");
        verify(mcpClient, never()).submitCreditRequest(any(), any(), anyInt());
    }
}
