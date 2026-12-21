package com.lianpayhub.repository;

import com.lianpayhub.domain.ai.PointBenefitClaim;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PointBenefitClaimRepository extends JpaRepository<PointBenefitClaim, Long> {
    Optional<PointBenefitClaim> findByUserIdAndWalletIdAndPeriodTypeAndPeriodStart(
            Long userId, String walletId, String periodType, LocalDate periodStart);
}
