package com.ghostdeck.session;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "session_logs",
       indexes = @Index(name = "idx_user_date", columnList = "user_id, started_at"))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "device_id", nullable = false)
    private Long deviceId;

    @Enumerated(EnumType.STRING)
    private SessionType sessionType;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    private LocalDateTime endedAt;
    private Integer durationSec;

    @Builder.Default
    private Long bytesTransferred = 0L;

    public void complete(long bytes) {
        this.endedAt = LocalDateTime.now();
        this.bytesTransferred = bytes;
        if (startedAt != null) {
            this.durationSec = (int) java.time.Duration.between(startedAt, endedAt).getSeconds();
        }
    }

    public enum SessionType { RELAY, P2P, TURN }
}
