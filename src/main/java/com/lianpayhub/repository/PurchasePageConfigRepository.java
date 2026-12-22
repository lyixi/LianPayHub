package com.lianpayhub.repository;

import com.lianpayhub.domain.purchase.PurchasePageConfig;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchasePageConfigRepository extends JpaRepository<PurchasePageConfig, Long> {
    List<PurchasePageConfig> findByAppIdOrderByIdDesc(String appId);
    Optional<PurchasePageConfig> findByPageSlug(String pageSlug);
    boolean existsByPageSlug(String pageSlug);
    boolean existsByAppIdAndDefaultProductCode(String appId, String productCode);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update PurchasePageConfig p set p.defaultProductCode = ?3 "
            + "where p.appId = ?1 and p.defaultProductCode = ?2")
    int renameDefaultProduct(String appId, String oldCode, String newCode);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update PurchasePageConfig p set p.defaultPlanCode = ?4 "
            + "where p.appId = ?1 and p.defaultProductCode = ?2 and p.defaultPlanCode = ?3")
    int renameDefaultPlan(String appId, String productCode, String oldCode, String newCode);
}
