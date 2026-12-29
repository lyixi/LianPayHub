package com.lianpayhub.repository;

import com.lianpayhub.domain.user.UserInfo;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserInfoRepository extends JpaRepository<UserInfo, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserInfo u where u.id = :id")
    Optional<UserInfo> lockById(@Param("id") Long id);
    Optional<UserInfo> findByMobile(String mobile);
    Optional<UserInfo> findByUsername(String username);
    Optional<UserInfo> findByAccountScopeAndMobile(String accountScope, String mobile);
    Optional<UserInfo> findByAccountScopeAndUsername(String accountScope, String username);
    java.util.List<UserInfo> findByAccountScopeOrderByIdAsc(String accountScope);
    Page<UserInfo> findByMobile(String mobile, Pageable pageable);
    boolean existsByMobile(String mobile);
    boolean existsByUsername(String username);

    @Query("select u from UserInfo u where " +
            "(:keyword is null or u.mobile like concat('%', :keyword, '%') " +
            "or u.username like concat('%', :keyword, '%') " +
            "or u.nickname like concat('%', :keyword, '%') " +
            "or u.openId like concat('%', :keyword, '%')) " +
            "and (:mobile is null or u.mobile = :mobile) " +
            "and (:username is null or u.username = :username) " +
            "and (:status is null or u.status = :status) " +
            "and (:appId is null or exists (select b.id from UserAppBinding b where b.userId = u.id and b.appId = :appId))")
    Page<UserInfo> search(@Param("keyword") String keyword,
                          @Param("mobile") String mobile,
                          @Param("username") String username,
                          @Param("status") com.lianpayhub.domain.user.UserStatus status,
                          @Param("appId") String appId,
                          Pageable pageable);

    long countByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
}
