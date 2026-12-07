package com.lianpayhub.repository;

import com.lianpayhub.domain.device.DeviceInfo;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceInfoRepository extends JpaRepository<DeviceInfo, Long> {
    @org.springframework.data.jpa.repository.Query("select d from DeviceInfo d "
            + "where (?1 is null or d.appId = ?1) and (d.deviceCode = ?2 or str(d.userId) = ?2 or str(d.id) = ?2)")
    Page<DeviceInfo> searchByIdentifier(String appId, String keyword, Pageable pageable);

    Optional<DeviceInfo> findByAppIdAndDeviceCode(String appId, String deviceCode);
    Page<DeviceInfo> findByAppId(String appId, Pageable pageable);
    Page<DeviceInfo> findByAppIdAndUserId(String appId, Long userId, Pageable pageable);
    Page<DeviceInfo> findByUserId(Long userId, Pageable pageable);
    Page<DeviceInfo> findByAppIdAndDeviceCode(String appId, String deviceCode, Pageable pageable);
    Page<DeviceInfo> findByDeviceCode(String deviceCode, Pageable pageable);
    List<DeviceInfo> findTop10ByAppIdOrderByIdDesc(String appId);
    List<DeviceInfo> findTop10ByUserIdOrderByIdDesc(Long userId);
    long countByAppId(String appId);
    long countByUserId(Long userId);
    void deleteByAppId(String appId);
    long countByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
    long countByAppIdAndCreatedAtBetween(String appId, LocalDateTime start, LocalDateTime end);
    long countByUserIdAndCreatedAtBetween(Long userId, LocalDateTime start, LocalDateTime end);
}
