package com.lianpayhub.repository;

import com.lianpayhub.domain.launch.LaunchRecord;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LaunchRecordRepository extends JpaRepository<LaunchRecord, Long> {
    @org.springframework.data.jpa.repository.Query("select r from LaunchRecord r left join DeviceInfo d on d.id = r.deviceId "
            + "where (?1 is null or r.appId = ?1) and (str(r.deviceId) = ?2 or str(r.userId) = ?2 or d.deviceCode = ?2)")
    Page<LaunchRecord> searchByIdentifier(String appId, String keyword, Pageable pageable);

    Page<LaunchRecord> findByAppId(String appId, Pageable pageable);
    Page<LaunchRecord> findByAppIdAndDeviceId(String appId, Long deviceId, Pageable pageable);
    Page<LaunchRecord> findByAppIdAndUserId(String appId, Long userId, Pageable pageable);
    Page<LaunchRecord> findByUserId(Long userId, Pageable pageable);
    List<LaunchRecord> findTop10ByAppIdOrderByIdDesc(String appId);
    List<LaunchRecord> findTop10ByDeviceIdOrderByIdDesc(Long deviceId);
    List<LaunchRecord> findTop10ByUserIdOrderByIdDesc(Long userId);
    Optional<LaunchRecord> findFirstByAppIdAndDeviceIdAndSessionIdAndEventTypeOrderByIdDesc(
            String appId, Long deviceId, String sessionId, com.lianpayhub.domain.launch.LaunchEventType eventType);
    long countByAppId(String appId);
    long countByUserId(Long userId);
    void deleteByAppId(String appId);
    long countByDeviceId(Long deviceId);

    @Query("select coalesce(sum(r.durationSeconds), 0) from LaunchRecord r where r.deviceId = ?1")
    Long sumDurationSecondsByDeviceId(Long deviceId);

    @Query("select coalesce(avg(r.durationSeconds), 0) from LaunchRecord r where r.deviceId = ?1 and r.durationSeconds is not null")
    Double avgDurationSecondsByDeviceId(Long deviceId);

    long countByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
    long countByAppIdAndCreatedAtBetween(String appId, LocalDateTime start, LocalDateTime end);
    long countByUserIdAndCreatedAtBetween(Long userId, LocalDateTime start, LocalDateTime end);
}
