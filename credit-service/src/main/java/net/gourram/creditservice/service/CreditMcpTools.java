package net.gourram.creditservice.service;

import net.gourram.creditservice.entities.Channel;
import net.gourram.creditservice.entities.CreditRequest;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CreditMcpTools {

    private final CreditService creditService;
    private final TelegramLinkService telegramLinkService;

    public CreditMcpTools(CreditService creditService, TelegramLinkService telegramLinkService) {
        this.creditService = creditService;
        this.telegramLinkService = telegramLinkService;
    }

    @McpTool(
            name = "submitCreditRequest",
            description = "Submit a credit request from Telegram ONLY AFTER explicit client confirmation. "
                    + "Requires a verified linked telegramChatId, amount (1000-1000000), and durationMonths (6-300)."
    )
    public CreditRequest submitCreditRequest(
            @McpToolParam(description = "Verified Telegram chat id linked to the E-Bank client account") String telegramChatId,
            @McpToolParam(description = "Requested credit amount between 1000 and 1000000") BigDecimal amount,
            @McpToolParam(description = "Credit duration in months between 6 and 300") int durationMonths
    ) {
        String clientId = telegramLinkService.requireClientIdByChatId(telegramChatId);
        return creditService.create(clientId, amount, durationMonths, Channel.TELEGRAM);
    }

    @McpTool(
            name = "getMyCreditRequests",
            description = "List all credit requests and their statuses belonging strictly to the client linked to this telegramChatId."
    )
    public List<CreditRequest> getMyCreditRequests(
            @McpToolParam(description = "Verified Telegram chat id linked to the E-Bank client account") String telegramChatId
    ) {
        String clientId = telegramLinkService.requireClientIdByChatId(telegramChatId);
        return creditService.findByClient(clientId);
    }

    @McpTool(
            name = "getMyCreditRequestByReference",
            description = "Get the status and advisor decision of a specific credit request owned by the client linked to this telegramChatId."
    )
    public CreditRequest getMyCreditRequestByReference(
            @McpToolParam(description = "Verified Telegram chat id linked to the E-Bank client account") String telegramChatId,
            @McpToolParam(description = "Credit request reference, for example CR-XXXXXXXXXXXXX") String reference
    ) {
        String clientId = telegramLinkService.requireClientIdByChatId(telegramChatId);
        CreditRequest request = creditService.findByReference(reference);
        if (!clientId.equals(request.getClientId())) {
            throw new IllegalArgumentException("Accès refusé : cette demande ne vous appartient pas.");
        }
        return request;
    }
}
