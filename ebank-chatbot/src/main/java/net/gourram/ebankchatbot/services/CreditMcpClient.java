package net.gourram.ebankchatbot.services;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;

@Service
public class CreditMcpClient {

    private final ToolCallbackProvider toolCallbackProvider;

    public CreditMcpClient(ToolCallbackProvider toolCallbackProvider) {
        this.toolCallbackProvider = toolCallbackProvider;
    }

    public String submitCreditRequest(String telegramChatId, BigDecimal amount, int durationMonths) {
        String payload = "{\"telegramChatId\":\"" + escapeJson(telegramChatId)
                + "\",\"amount\":" + amount.toPlainString()
                + ",\"durationMonths\":" + durationMonths + "}";
        return callTool("submitCreditRequest", payload);
    }

    public String getMyCreditRequests(String telegramChatId) {
        String payload = "{\"telegramChatId\":\"" + escapeJson(telegramChatId) + "\"}";
        return callTool("getMyCreditRequests", payload);
    }

    public String getMyCreditRequestByReference(String telegramChatId, String reference) {
        String payload = "{\"telegramChatId\":\"" + escapeJson(telegramChatId)
                + "\",\"reference\":\"" + escapeJson(reference) + "\"}";
        return callTool("getMyCreditRequestByReference", payload);
    }

    private String callTool(String toolName, String jsonArgs) {
        Optional<ToolCallback> callback = Arrays.stream(toolCallbackProvider.getToolCallbacks())
                .filter(tc -> {
                    String name = tc.getToolDefinition().name();
                    return name.equals(toolName) || name.endsWith("_" + toolName) || name.endsWith("." + toolName);
                })
                .findFirst();
        if (callback.isEmpty()) {
            throw new IllegalStateException("Outil MCP indisponible : " + toolName
                    + ". Vérifiez que credit-service et gateway-service sont démarrés.");
        }
        return callback.get().call(jsonArgs);
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
