package net.gourram.ebankservice.repository;

import net.gourram.ebankservice.entities.BankOperation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BankOperationRepository extends JpaRepository<BankOperation, String> {
    List<BankOperation> findByAccountIdOrderByOperationDateDesc(String accountId);
    List<BankOperation> findAllByOrderByOperationDateDesc();
}
