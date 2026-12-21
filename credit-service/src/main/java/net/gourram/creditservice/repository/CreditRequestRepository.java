package net.gourram.creditservice.repository;

import net.gourram.creditservice.entities.CreditRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, String> {
    List<CreditRequest> findByClientIdOrderByCreatedAtDesc(String clientId);
}
