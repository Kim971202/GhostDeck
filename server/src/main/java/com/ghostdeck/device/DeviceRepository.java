package com.ghostdeck.device;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DeviceRepository extends JpaRepository<Device, Long> {
    List<Device> findByUserId(Long userId);
    Optional<Device> findByDeviceToken(String deviceToken);
    Optional<Device> findByIdAndUserId(Long id, Long userId);
}
