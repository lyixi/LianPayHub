package com.lianpayhub.repository;

import com.lianpayhub.domain.ai.AiPointLedgerEntry;
import java.util.Optional;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiPointLedgerRepository extends JpaRepository<AiPointLedgerEntry, Long> {
    Optional<AiPointLedgerEntry> findByRequestKey(String requestKey);
    Page<AiPointLedgerEntry> findByUserIdAndAppIdOrderByIdDesc(Long userId, String appId, Pageable pageable);
    Page<AiPointLedgerEntry> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);
    Page<AiPointLedgerEntry> findByUserIdAndWalletIdOrderByIdDesc(Long userId, String walletId, Pageable pageable);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = ?1 and e.walletId = ?2 and e.entryType = ?3")
    BigDecimal totalForWallet(Long userId, String walletId, String entryType);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.appId = :appId and e.deltaPoints > 0")
    BigDecimal totalGranted(@Param("userId") Long userId, @Param("appId") String appId);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.appId = :appId and e.deltaPoints < 0")
    BigDecimal totalSpent(@Param("userId") Long userId, @Param("appId") String appId);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.deltaPoints > 0")
    BigDecimal totalGrantedForUser(@Param("userId") Long userId);

    @Query("select coalesce(sum(e.deltaPoints), 0) from AiPointLedgerEntry e where e.userId = :userId and e.deltaPoints < 0")
    BigDecimal totalSpentForUser(@Param("userId") Long userId);
}
