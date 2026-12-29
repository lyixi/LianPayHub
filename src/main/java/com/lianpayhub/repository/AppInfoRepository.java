package com.lianpayhub.repository;

import com.lianpayhub.domain.app.AppInfo;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppInfoRepository extends JpaRepository<AppInfo, Long> {
    Optional<AppInfo> findByAppId(String appId);
    List<AppInfo> findByAppIdIn(Collection<String> appIds);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from AppInfo a where a.appId = ?1")
    Optional<AppInfo> lockByAppId(String appId);
    boolean existsByAppId(String appId);
    void deleteById(Long id);
}
