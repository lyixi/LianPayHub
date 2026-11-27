package com.lianpayhub.repository;

import com.lianpayhub.domain.ai.AiPointLedgerEntry;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiPointLedgerRepository extends JpaRepository<AiPointLedgerEntry, Long> {
    Optional<AiPointLedgerEntry> findByRequestKey(String requestKey);
    Page<AiPointLedgerEntry> findByUserIdAndAppIdOrderByIdDesc(Long userId, String appId, Pageable pageable);
    Page<AiPointLedgerEntry> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.appId = :appId and e.deltaPoints > 0")
    Long totalGranted(@Param("userId") Long userId, @Param("appId") String appId);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.appId = :appId and e.deltaPoints < 0")
    Long totalSpent(@Param("userId") Long userId, @Param("appId") String appId);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.deltaPoints > 0")
    Long totalGrantedForUser(@Param("userId") Long userId);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.deltaPoints < 0")
    Long totalSpentForUser(@Param("userId") Long userId);
}
