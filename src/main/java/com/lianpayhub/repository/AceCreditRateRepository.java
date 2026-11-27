package com.lianpayhub.repository;

import com.lianpayhub.domain.ai.AceCreditRate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AceCreditRateRepository extends JpaRepository<AceCreditRate, Long> {
    Optional<AceCreditRate> findBySourceId(String sourceId);
    List<AceCreditRate> findAllByOrderByAmountAsc();
}
