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
public class TelegramLink {
    @Id
    private String telegramChatId;

    @Column(nullable = false, unique = true)
    private String clientId;

    @Column(nullable = false)
    private Instant linkedAt;
}
