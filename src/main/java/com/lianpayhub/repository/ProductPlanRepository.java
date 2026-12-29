package com.lianpayhub.repository;

import com.lianpayhub.domain.product.ProductPlan;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductPlanRepository extends JpaRepository<ProductPlan, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from ProductPlan p where p.id = ?1")
    Optional<ProductPlan> lockById(Long id);
    @org.springframework.data.jpa.repository.Query("select p.productId from ProductPlan p where p.id = ?1")
    Optional<Long> findProductId(Long id);
    boolean existsByProductId(Long productId);
    List<ProductPlan> findByProductIdOrderBySortOrderAscCreatedAtAscIdAsc(Long productId);
    List<ProductPlan> findByAppIdOrderBySortOrderAscCreatedAtAscIdAsc(String appId);
    boolean existsByProductIdAndPlanCode(Long productId, String planCode);
    Optional<ProductPlan> findByProductIdAndPlanCode(Long productId, String planCode);

    @org.springframework.data.jpa.repository.Query("select p.productId as productId, count(p) as planCount "
            + "from ProductPlan p where p.productId in ?1 group by p.productId")
    List<PlanCount> countByProductIds(Collection<Long> productIds);

    interface PlanCount {
        Long getProductId();
        long getPlanCount();
    }
}
