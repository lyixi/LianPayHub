package com.lianpayhub.repository;

import com.lianpayhub.domain.product.ProductInfo;
import com.lianpayhub.domain.product.ProductType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductInfoRepository extends JpaRepository<ProductInfo, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from ProductInfo p where p.id = ?1")
    Optional<ProductInfo> lockById(Long id);

    List<ProductInfo> findByAppIdOrderBySortOrderAscIdAsc(String appId);
    Optional<ProductInfo> findByAppIdAndProductCode(String appId, String productCode);
    boolean existsByAppIdAndProductCode(String appId, String productCode);
    boolean existsByAppIdAndProductTypeAndSubtypeId(String appId, ProductType productType, Integer subtypeId);
    @org.springframework.data.jpa.repository.Query("select max(p.subtypeId) from ProductInfo p where p.appId=?1 and p.productType=?2")
    Integer maxSubtypeId(String appId, ProductType productType);
}
