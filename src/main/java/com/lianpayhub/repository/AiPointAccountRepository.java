package com.lianpayhub.repository;

import com.lianpayhub.domain.ai.AiPointAccount;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiPointAccountRepository extends JpaRepository<AiPointAccount, Long> {
    String ACCOUNT_WALLET = "__ACCOUNT__";
    Optional<AiPointAccount> findByUserIdAndAppId(Long userId, String appId);
    java.util.List<AiPointAccount> findByUserIdOrderByAppIdAsc(Long userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AiPointAccount a where a.userId = :userId and a.appId = :appId")
    Optional<AiPointAccount> lockByUserAndApp(@Param("userId") Long userId, @Param("appId") String appId);

    default Optional<AiPointAccount> findWallet(Long userId) {
        return findByUserIdAndAppId(userId, ACCOUNT_WALLET);
    }

    default Optional<AiPointAccount> lockWallet(Long userId) {
        return lockByUserAndApp(userId, ACCOUNT_WALLET);
    }
}
