package net.gourram.creditservice.service;

import net.gourram.creditservice.dto.TelegramLinkCodeResponse;
import net.gourram.creditservice.dto.TelegramLinkStatusResponse;
import net.gourram.creditservice.entities.TelegramLink;
import net.gourram.creditservice.entities.TelegramLinkCode;
import net.gourram.creditservice.repository.TelegramLinkCodeRepository;
import net.gourram.creditservice.repository.TelegramLinkRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public class TelegramLinkService {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final Duration CODE_TTL = Duration.ofMinutes(15);

    private final SecureRandom random = new SecureRandom();
    private final TelegramLinkRepository linkRepository;
    private final TelegramLinkCodeRepository codeRepository;

    public TelegramLinkService(TelegramLinkRepository linkRepository, TelegramLinkCodeRepository codeRepository) {
        this.linkRepository = linkRepository;
        this.codeRepository = codeRepository;
    }

    @Transactional
    public TelegramLinkCodeResponse generateCode(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identité client manquante");
        }
        codeRepository.deleteByClientId(clientId);
        String code = nextCode();
        Instant expiresAt = Instant.now().plus(CODE_TTL);
        codeRepository.save(TelegramLinkCode.builder()
                .code(code)
                .clientId(clientId)
                .expiresAt(expiresAt)
                .used(false)
                .build());
        return new TelegramLinkCodeResponse(code, expiresAt);
    }

    public TelegramLinkStatusResponse getStatus(String clientId) {
        return linkRepository.findByClientId(clientId)
                .map(link -> new TelegramLinkStatusResponse(true, link.getTelegramChatId(), link.getLinkedAt()))
                .orElseGet(() -> new TelegramLinkStatusResponse(false, null, null));
    }

    @Transactional
    public void unlink(String clientId) {
        linkRepository.deleteByClientId(clientId);
        codeRepository.deleteByClientId(clientId);
    }

    @Transactional
    public TelegramLink verifyAndLink(String rawCode, String telegramChatId) {
        if (rawCode == null || rawCode.isBlank() || telegramChatId == null || telegramChatId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Code et identifiant Telegram obligatoires");
        }
        String code = rawCode.trim().toUpperCase();
        TelegramLinkCode linkCode = codeRepository.findById(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code d'association invalide"));
        if (linkCode.isUsed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce code a déjà été utilisé");
        }
        if (linkCode.getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Ce code a expiré, générez-en un nouveau depuis Angular");
        }

        linkCode.setUsed(true);
        codeRepository.save(linkCode);

        // Ensure one-to-one mapping between clientId and telegramChatId
        linkRepository.findByClientId(linkCode.getClientId()).ifPresent(linkRepository::delete);
        linkRepository.findById(telegramChatId).ifPresent(linkRepository::delete);
        linkRepository.flush();

        return linkRepository.save(TelegramLink.builder()
                .telegramChatId(telegramChatId.trim())
                .clientId(linkCode.getClientId())
                .linkedAt(Instant.now())
                .build());
    }

    public Optional<String> findClientIdByChatId(String telegramChatId) {
        if (telegramChatId == null || telegramChatId.isBlank()) {
            return Optional.empty();
        }
        return linkRepository.findById(telegramChatId.trim()).map(TelegramLink::getClientId);
    }

    public String requireClientIdByChatId(String telegramChatId) {
        return findClientIdByChatId(telegramChatId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Compte Telegram non associé à un compte E-Bank vérifié"
                ));
    }

    private String nextCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
