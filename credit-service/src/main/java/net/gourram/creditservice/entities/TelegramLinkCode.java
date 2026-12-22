package net.gourram.creditservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.*;

import java.time.Instant;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TelegramLinkCode {
    @Id
    private String code;

    @Column(nullable = false)
    private String clientId;

    @Column(nullable = false)
    private Instant expiresAt;

    private boolean used;
}
