package com.ghostdeck.session;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SessionLogRepository extends JpaRepository<SessionLog, Long> {
    List<SessionLog> findByUserIdOrderByStartedAtDesc(Long userId);
}
