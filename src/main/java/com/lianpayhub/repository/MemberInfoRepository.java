package com.lianpayhub.repository;

import com.lianpayhub.domain.member.MemberInfo;
import com.lianpayhub.domain.member.MemberSubjectType;
import com.lianpayhub.domain.member.MemberStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberInfoRepository extends JpaRepository<MemberInfo, Long> {
    boolean existsByAppIdAndMemberSubjectTypeAndUserIdAndMembershipTypeAndStatusAndExpireAt(
            String appId, MemberSubjectType subjectType, Long userId, String type, MemberStatus status, LocalDateTime expiry);
    Optional<MemberInfo> findFirstByAppIdAndMemberSubjectTypeAndUserIdAndMembershipTypeAndMembershipLevelOrderByExpireAtDesc(
            String appId, MemberSubjectType subjectType, Long userId, String type, int level);

    List<MemberInfo> findByAppIdInAndMemberSubjectTypeAndUserIdOrderByMembershipLevelDescExpireAtDesc(
            List<String> appIds, MemberSubjectType subjectType, Long userId);
    Optional<MemberInfo> findFirstByAppIdAndMemberSubjectTypeAndUserIdOrderByExpireAtDesc(
            String appId, MemberSubjectType subjectType, Long userId);

    Optional<MemberInfo> findFirstByAppIdAndMemberSubjectTypeAndDeviceIdOrderByExpireAtDesc(
            String appId, MemberSubjectType subjectType, Long deviceId);

    Page<MemberInfo> findByAppId(String appId, Pageable pageable);
    Page<MemberInfo> findByUserId(Long userId, Pageable pageable);
    Page<MemberInfo> findByUserIdAndAppId(Long userId, String appId, Pageable pageable);
    List<MemberInfo> findTop10ByAppIdOrderByIdDesc(String appId);
    List<MemberInfo> findTop10ByUserIdOrderByIdDesc(Long userId);
    long countByAppId(String appId);
    long countByUserId(Long userId);
    long countByUserIdAndAppId(Long userId, String appId);
    void deleteByAppId(String appId);
    void deleteByUserId(Long userId);

    Optional<MemberInfo> findByOrderId(Long orderId);
}
