package net.gourram.creditservice.controllers;

import net.gourram.creditservice.dto.DecisionRequest;
import net.gourram.creditservice.dto.NewCreditRequest;
import net.gourram.creditservice.dto.TelegramLinkCodeResponse;
import net.gourram.creditservice.dto.TelegramLinkStatusResponse;
import net.gourram.creditservice.dto.VerifyTelegramLinkRequest;
import net.gourram.creditservice.entities.Channel;
import net.gourram.creditservice.entities.CreditRequest;
import net.gourram.creditservice.entities.TelegramLink;
import net.gourram.creditservice.service.CreditService;
import net.gourram.creditservice.service.TelegramLinkService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/credits")
public class CreditRestController {

    private final CreditService creditService;
    private final TelegramLinkService telegramLinkService;
    private final String botApiKey;

    public CreditRestController(
            CreditService creditService,
            TelegramLinkService telegramLinkService,
            @Value("${app.bot.api-key:ebank-internal-bot-key}") String botApiKey
    ) {
        this.creditService = creditService;
        this.telegramLinkService = telegramLinkService;
        this.botApiKey = botApiKey;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENT')")
    public CreditRequest create(@RequestBody NewCreditRequest request, Authentication authentication) {
        return creditService.create(authentication.getName(), request.amount(), request.durationMonths(), Channel.ANGULAR);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CLIENT')")
    public List<CreditRequest> mine(Authentication authentication) {
        return creditService.findByClient(authentication.getName());
    }

    @GetMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<CreditRequest> all() {
        return creditService.findAll();
    }

    @GetMapping("/{reference}")
    @PreAuthorize("hasAnyRole('CLIENT', 'CONSEILLER')")
    @PostAuthorize("hasRole('CONSEILLER') or returnObject.clientId == authentication.name")
    public CreditRequest one(@PathVariable String reference) {
        return creditService.findByReference(reference);
    }

    @PutMapping("/{reference}/decision")
    @PreAuthorize("hasRole('CONSEILLER')")
    public CreditRequest decide(@PathVariable String reference, @RequestBody DecisionRequest decision) {
        return creditService.decide(reference, decision.accepted(), decision.reason());
    }

    // --- Telegram linking (authenticated CLIENT via Angular) ---

    @PostMapping("/telegram/link-code")
    @PreAuthorize("hasRole('CLIENT')")
    public TelegramLinkCodeResponse generateTelegramCode(Authentication authentication) {
        return telegramLinkService.generateCode(authentication.getName());
    }

    @GetMapping("/telegram/link")
    @PreAuthorize("hasRole('CLIENT')")
    public TelegramLinkStatusResponse telegramStatus(Authentication authentication) {
        return telegramLinkService.getStatus(authentication.getName());
    }

    @DeleteMapping("/telegram/link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CLIENT')")
    public void unlinkTelegram(Authentication authentication) {
        telegramLinkService.unlink(authentication.getName());
    }

    // --- Internal endpoints called by ebank-chatbot (protected by X-Bot-Api-Key) ---

    @PostMapping("/internal/telegram/verify")
    public Map<String, String> verifyTelegramLink(
            @RequestHeader(value = "X-Bot-Api-Key", required = false) String apiKey,
            @RequestBody VerifyTelegramLinkRequest request
    ) {
        requireBotApiKey(apiKey);
        TelegramLink link = telegramLinkService.verifyAndLink(request.code(), request.telegramChatId());
        return Map.of(
                "clientId", link.getClientId(),
                "telegramChatId", link.getTelegramChatId(),
                "linkedAt", link.getLinkedAt().toString()
        );
    }

    @GetMapping("/internal/telegram/{telegramChatId}")
    public Map<String, String> resolveTelegramClient(
            @RequestHeader(value = "X-Bot-Api-Key", required = false) String apiKey,
            @PathVariable String telegramChatId
    ) {
        requireBotApiKey(apiKey);
        String clientId = telegramLinkService.findClientIdByChatId(telegramChatId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte Telegram non associé"));
        return Map.of("clientId", clientId, "telegramChatId", telegramChatId);
    }

    private void requireBotApiKey(String provided) {
        if (provided == null || !MessageDigest.isEqual(
                botApiKey.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Clé interne chatbot invalide");
        }
    }
}
