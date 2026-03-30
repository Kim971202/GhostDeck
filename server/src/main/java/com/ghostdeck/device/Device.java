package com.ghostdeck.device;

import com.ghostdeck.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "devices", indexes = @Index(name = "idx_user_id", columnList = "user_id"))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Device {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String deviceName;

    @Column(length = 100)
    private String osInfo;

    @Column(unique = true, nullable = false)
    private String deviceToken;

    private LocalDateTime lastSeen;

    @CreationTimestamp
    private LocalDateTime createdAt;

    public void updateLastSeen() {
        this.lastSeen = LocalDateTime.now();
    }
}
