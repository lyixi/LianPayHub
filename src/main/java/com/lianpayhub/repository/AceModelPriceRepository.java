package com.lianpayhub.repository;

import com.lianpayhub.domain.ai.AceModelPrice;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AceModelPriceRepository extends JpaRepository<AceModelPrice, Long> {
    Optional<AceModelPrice> findByModelKey(String modelKey);
    List<AceModelPrice> findByActiveTrueOrderByModalityAscModelNameAsc();
}
