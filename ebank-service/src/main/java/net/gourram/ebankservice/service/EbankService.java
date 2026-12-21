package net.gourram.ebankservice.service;

import net.gourram.ebankservice.entities.BankAccount;
import net.gourram.ebankservice.feign.CustomerRestClients;
import net.gourram.ebankservice.repository.BankAccountRepository;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class EbankService {
    public BankAccountRepository accountRepository;
    private CustomerRestClients customerRestClients;

    public EbankService(BankAccountRepository accountRepository, CustomerRestClients customerRestClients) {
        this.accountRepository = accountRepository;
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
                .orElseThrow(() -> new RuntimeException("Account not found"));
        bankAccount.setCustomer(
                customerRestClients.getCustomerById(bankAccount.getCustomerId()));
        return bankAccount;
    }

    public BankAccount save(BankAccount bankAccount) {
        bankAccount.setId(UUID.randomUUID().toString());
        bankAccount.setCreatedAt(new Date());
        return accountRepository.save(bankAccount);
    }
}
