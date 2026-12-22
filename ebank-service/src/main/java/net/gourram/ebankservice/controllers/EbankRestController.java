package net.gourram.ebankservice.controllers;

import net.gourram.ebankservice.dto.NewOperationRequest;
import net.gourram.ebankservice.entities.BankAccount;
import net.gourram.ebankservice.entities.BankOperation;
import net.gourram.ebankservice.service.EbankService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class EbankRestController {
    private final EbankService ebankService;

    public EbankRestController(EbankService ebankService) {
        this.ebankService = ebankService;
    }

    @GetMapping("/accounts")
    public List<BankAccount> getAllBankAccount() {
        return ebankService.getAllBankAccount();
    }

    @GetMapping("/accounts/{id}")
    public BankAccount getBankAccountByID(@PathVariable String id) throws Throwable {
        return ebankService.getBankAccountByID(id);
    }

    @PostMapping("/accounts")
    public BankAccount save(@RequestBody BankAccount bankAccount) {
        return ebankService.save(bankAccount);
    }

    @PostMapping("/accounts/{id}/operations")
    @ResponseStatus(HttpStatus.CREATED)
    public BankOperation recordOperation(@PathVariable String id, @RequestBody NewOperationRequest request) {
        return ebankService.recordOperation(id, request.type(), request.amount(), request.description());
    }

    @GetMapping("/accounts/{id}/operations")
    public List<BankOperation> getAccountOperations(@PathVariable String id) {
        return ebankService.getOperationsByAccount(id);
    }

    @GetMapping("/accounts/operations")
    public List<BankOperation> getAllOperations() {
        return ebankService.getAllOperations();
    }
}
