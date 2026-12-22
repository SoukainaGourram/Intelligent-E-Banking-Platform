package net.gourram.ebankchatbot.services;

import net.gourram.ebankchatbot.agents.EbankAgent;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class TelegramCreditFlowService {

    private static final BigDecimal MIN_AMOUNT = new BigDecimal("1000");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000");
    private static final int MIN_DURATION = 6;
    private static final int MAX_DURATION = 300;
    private static final Duration SESSION_TTL = Duration.ofMinutes(10);

    private static final Set<String> CONFIRM_WORDS = Set.of("oui", "confirmer", "confirme", "ok", "valider", "yes");
    private static final Set<String> CANCEL_WORDS = Set.of("non", "annuler", "annule", "stop", "no", "/cancel", "/annuler");
    private static final Pattern REFERENCE_PATTERN = Pattern.compile("CR-[A-Z0-9-]+", Pattern.CASE_INSENSITIVE);

    private final TelegramLinkClient linkClient;
    private final CreditMcpClient creditMcpClient;
    private final EbankAgent ebankAgent;
    private final Map<String, CreditDraft> drafts = new ConcurrentHashMap<>();

    public TelegramCreditFlowService(
            TelegramLinkClient linkClient,
            CreditMcpClient creditMcpClient,
            EbankAgent ebankAgent
    ) {
        this.linkClient = linkClient;
        this.creditMcpClient = creditMcpClient;
        this.ebankAgent = ebankAgent;
    }

    public String handleMessage(String chatId, String rawText) {
        String text = rawText == null ? "" : rawText.trim();
        if (text.isEmpty()) {
            return helpMessage();
        }

        String lower = text.toLowerCase(Locale.ROOT);

        if (lower.equals("/start") || lower.equals("/help") || lower.equals("/aide")) {
            return helpMessage();
        }

        if (lower.startsWith("/link ")) {
            return handleLink(chatId, text.substring(6).trim());
        }

        if (CANCEL_WORDS.contains(lower)) {
            CreditDraft removed = drafts.remove(chatId);
            if (removed != null) {
                return "Demande de crédit annulée. Aucune demande n'a été créée.";
            }
            return "Aucune demande en cours à annuler.";
        }

        if (lower.equals("/mes-demandes") || lower.equals("/demandes") || lower.equals("mes demandes")) {
            return handleMyRequests(chatId);
        }

        if (lower.startsWith("/statut") || lower.startsWith("/status")) {
            return handleRequestStatus(chatId, text);
        }

        // Clean expired draft before continuing
        CreditDraft draft = drafts.get(chatId);
        if (draft != null && draft.isExpired()) {
            drafts.remove(chatId);
            draft = null;
        }

        if (lower.equals("/credit") || lower.startsWith("/credit ")) {
            return startCreditFlow(chatId);
        }

        if (draft != null) {
            return continueCreditFlow(chatId, draft, text, lower);
        }

        if (lower.contains("demande de crédit") || lower.contains("demande de credit")
                || lower.contains("crédit") || lower.contains("credit")) {
            return startCreditFlow(chatId);
        }

        return ebankAgent.chat(text, "tg-" + chatId);
    }

    private String handleLink(String chatId, String code) {
        if (code.isBlank()) {
            return "Utilisation : /link <CODE>. Générez d'abord un code depuis votre espace Angular (Mes demandes).";
        }
        try {
            String clientId = linkClient.verifyAndLink(code, chatId);
            return "Compte Telegram associé avec succès à votre identité E-Bank (" + clientId + ").\n"
                    + "Vous pouvez maintenant utiliser :\n"
                    + "• /credit pour déposer une demande de crédit\n"
                    + "• /mes-demandes pour consulter le statut de vos demandes";
        } catch (Exception e) {
            return "Impossible d'associer ce code : vérifiez qu'il est valide et non expiré, "
                    + "puis réessayez depuis Angular (Mes demandes).";
        }
    }

    private String startCreditFlow(String chatId) {
        Optional<String> linked = linkClient.findLinkedClientId(chatId);
        if (linked.isEmpty()) {
            return "Votre compte Telegram n'est pas encore associé à un compte E-Bank.\n"
                    + "1. Connectez-vous sur Angular → Mes demandes\n"
                    + "2. Générez un code d'association Telegram\n"
                    + "3. Envoyez ici : /link <CODE>";
        }
        drafts.put(chatId, CreditDraft.awaitingAmount(linked.get()));
        return "Nouvelle demande de crédit pour le compte " + linked.get() + ".\n"
                + "Quel montant souhaitez-vous emprunter ? (entre 1 000 et 1 000 000)\n"
                + "Envoyez /annuler à tout moment pour interrompre sans créer de demande.";
    }

    private String continueCreditFlow(String chatId, CreditDraft draft, String text, String lower) {
        return switch (draft.step()) {
            case AWAITING_AMOUNT -> {
                BigDecimal amount = parseAmount(text);
                if (amount == null || amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
                    yield "Montant invalide. Indiquez un montant entre 1 000 et 1 000 000 (ou /annuler).";
                }
                drafts.put(chatId, draft.withAmount(amount));
                yield "Parfait. Quelle durée de remboursement souhaitez-vous (en mois, entre 6 et 300) ?";
            }
            case AWAITING_DURATION -> {
                Integer duration = parseDuration(text);
                if (duration == null || duration < MIN_DURATION || duration > MAX_DURATION) {
                    yield "Durée invalide. Indiquez un nombre entier de mois entre 6 et 300 (ou /annuler).";
                }
                drafts.put(chatId, draft.withDuration(duration));
                yield "Récapitulatif de votre demande de crédit :\n"
                        + "• Client : " + draft.clientId() + "\n"
                        + "• Montant : " + draft.amount().toPlainString() + "\n"
                        + "• Durée : " + duration + " mois\n"
                        + "• Canal : TELEGRAM\n\n"
                        + "Confirmez-vous le dépôt de cette demande ? Répondez OUI (ou CONFIRMER) pour valider, "
                        + "ou NON (ou /annuler) pour annuler.";
            }
            case AWAITING_CONFIRMATION -> {
                if (!CONFIRM_WORDS.contains(lower)) {
                    yield "Veuillez répondre explicitement par OUI / CONFIRMER pour déposer la demande, "
                            + "ou NON / ANNULER pour annuler sans rien créer.";
                }
                drafts.remove(chatId);
                try {
                    String mcpResult = creditMcpClient.submitCreditRequest(chatId, draft.amount(), draft.durationMonths());
                    String reference = extractReference(mcpResult);
                    if (reference != null) {
                        yield "Votre demande de crédit a bien été enregistrée via MCP !\n"
                                + "• Référence : " + reference + "\n"
                                + "• Statut : EN_ATTENTE\n"
                                + "Elle est désormais visible dans votre espace Angular (Mes demandes).";
                    }
                    yield "Demande transmise via MCP : " + mcpResult;
                } catch (Exception e) {
                    yield "Le service de crédit est actuellement indisponible. Aucune demande n'a pu être enregistrée. "
                            + "Détail : " + e.getMessage();
                }
            }
        };
    }

    private String handleMyRequests(String chatId) {
        if (linkClient.findLinkedClientId(chatId).isEmpty()) {
            return "Votre compte Telegram n'est pas associé à un compte E-Bank. Utilisez d'abord /link <CODE>.";
        }
        try {
            String result = creditMcpClient.getMyCreditRequests(chatId);
            if (result == null || result.isBlank() || result.equals("[]")) {
                return "Vous n'avez encore aucune demande de crédit.";
            }
            return "Vos demandes de crédit (via MCP) :\n" + result;
        } catch (Exception e) {
            return "Impossible de consulter vos demandes pour le moment : " + e.getMessage();
        }
    }

    private String handleRequestStatus(String chatId, String text) {
        if (linkClient.findLinkedClientId(chatId).isEmpty()) {
            return "Votre compte Telegram n'est pas associé à un compte E-Bank. Utilisez d'abord /link <CODE>.";
        }
        String reference = extractReference(text);
        if (reference == null) {
            return "Utilisation : /statut CR-XXXXXXXXXXXXX";
        }
        try {
            String result = creditMcpClient.getMyCreditRequestByReference(chatId, reference);
            return "Statut de la demande " + reference + " (via MCP) :\n" + result;
        } catch (Exception e) {
            return "Impossible de consulter cette demande : " + e.getMessage();
        }
    }

    private BigDecimal parseAmount(String text) {
        try {
            String normalized = text.replace(" ", "").replace(",", ".");
            return new BigDecimal(normalized);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseDuration(String text) {
        try {
            String normalized = text.toLowerCase(Locale.ROOT).replace("mois", "").trim();
            return Integer.parseInt(normalized);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String extractReference(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        return matcher.find() ? matcher.group().toUpperCase(Locale.ROOT) : null;
    }

    private String helpMessage() {
        return "Bienvenue sur l'assistant E-Bank !\n"
                + "Commandes disponibles :\n"
                + "• /link <CODE> — Associer votre compte Telegram à votre compte E-Bank\n"
                + "• /credit — Déposer une nouvelle demande de crédit (avec confirmation)\n"
                + "• /mes-demandes — Consulter le statut de vos demandes de crédit\n"
                + "• /statut <REF> — Consulter une demande précise\n"
                + "• /annuler — Annuler la demande en cours\n"
                + "Ou posez simplement une question sur les clients et comptes bancaires.";
    }

    enum Step {
        AWAITING_AMOUNT,
        AWAITING_DURATION,
        AWAITING_CONFIRMATION
    }

    record CreditDraft(
            Step step,
            String clientId,
            BigDecimal amount,
            Integer durationMonths,
            Instant updatedAt
    ) {
        static CreditDraft awaitingAmount(String clientId) {
            return new CreditDraft(Step.AWAITING_AMOUNT, clientId, null, null, Instant.now());
        }

        CreditDraft withAmount(BigDecimal amount) {
            return new CreditDraft(Step.AWAITING_DURATION, clientId, amount, null, Instant.now());
        }

        CreditDraft withDuration(int durationMonths) {
            return new CreditDraft(Step.AWAITING_CONFIRMATION, clientId, amount, durationMonths, Instant.now());
        }

        boolean isExpired() {
            return updatedAt.plus(SESSION_TTL).isBefore(Instant.now());
        }
    }
}
