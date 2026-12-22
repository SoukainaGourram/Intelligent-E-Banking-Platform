package net.gourram.ebankservice.service;

import net.gourram.ebankservice.dto.BankOperationEvent;
import net.gourram.ebankservice.entities.BankAccount;
import net.gourram.ebankservice.entities.BankOperation;
import net.gourram.ebankservice.entities.OperationType;
import net.gourram.ebankservice.feign.CustomerRestClients;
import net.gourram.ebankservice.repository.BankAccountRepository;
import net.gourram.ebankservice.repository.BankOperationRepository;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class EbankService {
    public BankAccountRepository accountRepository;
    private final BankOperationRepository operationRepository;
    private final OperationProducerService operationProducerService;
    private final CustomerRestClients customerRestClients;

    public EbankService(
            BankAccountRepository accountRepository,
            BankOperationRepository operationRepository,
            OperationProducerService operationProducerService,
            CustomerRestClients customerRestClients
    ) {
        this.accountRepository = accountRepository;
        this.operationRepository = operationRepository;
        this.operationProducerService = operationProducerService;
        this.customerRestClients = customerRestClients;
    }

    @McpTool(name = "getAllBankAccounts", description = "Get the list of all bank accounts of all customers")
    public List<BankAccount> getAllBankAccount() {
        return accountRepository.findAll();
    }

    @McpTool(name = "getAccountsByCustomerId", description = "Get the bank accounts of one customer. Needs the customer id")
    public List<BankAccount> getAccountsByCustomerId(@McpToolParam(description = "The customer id, for example 1") Long customerId) {
        return accountRepository.findByCustomerId(customerId);
    }

    @McpTool(name = "getBankAccountById", description = "Find one bank account by its account id")
    public BankAccount getBankAccountByID(@McpToolParam(description = "The bank account id") String id) throws Throwable {
        BankAccount bankAccount = accountRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        bankAccount.setCustomer(
                customerRestClients.getCustomerById(bankAccount.getCustomerId()));
        return bankAccount;
    }

    public BankAccount save(BankAccount bankAccount) {
        bankAccount.setId(UUID.randomUUID().toString());
        bankAccount.setCreatedAt(new Date());
        return accountRepository.save(bankAccount);
    }

    @Transactional
    public BankOperation recordOperation(String accountId, OperationType type, double amount, String description) {
        if (type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le type d'opération est obligatoire");
        }
        if (amount <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le montant doit être strictement positif");
        }
        BankAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable"));

        if (type == OperationType.DEBIT) {
            if (account.getBalance() < amount) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solde insuffisant");
            }
            account.setBalance(account.getBalance() - amount);
        } else {
            account.setBalance(account.getBalance() + amount);
        }
        accountRepository.save(account);

        Instant now = Instant.now();
        BankOperation operation = operationRepository.save(BankOperation.builder()
                .id("OP-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .accountId(accountId)
                .type(type)
                .amount(amount)
                .description(description == null || description.isBlank() ? type.name() : description.trim())
                .operationDate(now)
                .build());

        operationProducerService.publishOperation(new BankOperationEvent(
                operation.getId(),
                operation.getAccountId(),
                account.getCustomerId(),
                operation.getType(),
                operation.getAmount(),
                operation.getDescription(),
                now
        ));

        return operation;
    }

    public List<BankOperation> getOperationsByAccount(String accountId) {
        return operationRepository.findByAccountIdOrderByOperationDateDesc(accountId);
    }

    public List<BankOperation> getAllOperations() {
        return operationRepository.findAllByOrderByOperationDateDesc();
    }
}
