package net.gourram.ebankservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BankOperation {
    @Id
    private String id;
    private String accountId;
    @Enumerated(EnumType.STRING)
    private OperationType type;
    private double amount;
    private String description;
    private Instant operationDate;
}
