package com.lianpayhub.service.member;

import com.lianpayhub.domain.member.MemberInfo;
import com.lianpayhub.domain.member.MemberStatus;
import com.lianpayhub.domain.member.MemberSubjectType;
import com.lianpayhub.repository.MemberInfoRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberService {
    public static final String SHARED_SCOPE = "__ACCOUNT__";

    @org.springframework.beans.factory.annotation.Autowired
    private com.lianpayhub.repository.AppInfoRepository apps;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private final MemberInfoRepository memberInfoRepository;

    public MemberService(MemberInfoRepository memberInfoRepository) {
        this.memberInfoRepository = memberInfoRepository;
    }

    @Transactional(readOnly = true)
    public MemberStatusResult getUserMemberStatus(String appId, Long userId) {
        java.util.List<String> scopes = SHARED_SCOPE.equals(scopeFor(appId))
                ? java.util.Arrays.asList(appId, SHARED_SCOPE) : java.util.Collections.singletonList(appId);
        java.util.List<MemberInfo> memberships = memberInfoRepository
                .findByAppIdInAndMemberSubjectTypeAndUserIdOrderByMembershipLevelDescExpireAtDesc(
                        scopes, MemberSubjectType.USER, userId);
        LocalDateTime now = LocalDateTime.now();
        Optional<MemberInfo> active = memberships.stream()
                .filter(member -> member.getStatus() == MemberStatus.ACTIVE && member.getExpireAt().isAfter(now))
                .findFirst();
        return toStatus(active.isPresent() ? active : memberships.stream().findFirst());
    }

    public String scopeFor(String appId) {
        return apps != null && apps.findByAppId(appId).map(com.lianpayhub.domain.app.AppInfo::isSharedMembership)
                .orElse(false) ? SHARED_SCOPE : appId;
    }

    public boolean hasPermanentMembership(String scope, Long userId, String type) {
        return memberInfoRepository.existsByAppIdAndMemberSubjectTypeAndUserIdAndMembershipTypeAndStatusAndExpireAt(
                scope, MemberSubjectType.USER, userId, type, MemberStatus.ACTIVE, MemberInfo.PERMANENT_EXPIRY);
    }

    public void lockUser(Long userId) {
        jdbc.queryForList("select id from user_info where id = ? for update", Long.class, userId);
    }

    @Transactional(readOnly = true)
    public MemberStatusResult getDeviceMemberStatus(String appId, Long deviceId) {
        return toStatus(memberInfoRepository.findFirstByAppIdAndMemberSubjectTypeAndDeviceIdOrderByExpireAtDesc(
                appId, MemberSubjectType.DEVICE, deviceId));
    }

    @Transactional
    public MemberInfo activateOrExtend(ActivateMemberCommand command) {
        return activateOrExtend(command, "vip", 1, null);
    }

    @Transactional
    public MemberInfo activateOrExtend(ActivateMemberCommand command, String type, int level, Integer months) {
        return activateOrExtend(command, type, level, months, false);
    }

    @Transactional
    public MemberInfo activateOrExtend(ActivateMemberCommand command, String type, int level, Integer months, boolean permanent) {
        if (jdbc != null && command.subjectType() == MemberSubjectType.USER && command.userId() != null) {
            lockUser(command.userId());
        }
        Optional<MemberInfo> current = command.subjectType() == MemberSubjectType.USER
                ? memberInfoRepository.findFirstByAppIdAndMemberSubjectTypeAndUserIdAndMembershipTypeAndMembershipLevelOrderByExpireAtDesc(
                        command.appId(), MemberSubjectType.USER, command.userId(), type, level)
                : memberInfoRepository.findFirstByAppIdAndMemberSubjectTypeAndDeviceIdOrderByExpireAtDesc(
                        command.appId(), MemberSubjectType.DEVICE, command.deviceId());

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startAt = current.map(MemberInfo::getExpireAt)
                .filter(expireAt -> expireAt.isAfter(now))
                .orElse(now);
        int days = command.durationDays() == null ? 0 : command.durationDays();
        LocalDateTime expireAt = permanent || MemberInfo.PERMANENT_EXPIRY.equals(startAt) ? MemberInfo.PERMANENT_EXPIRY
                : startAt.plusMonths(months == null ? 0 : months).plusDays(days);

        if (current.isPresent()) {
            MemberInfo memberInfo = current.get();
            memberInfo.extendTo(expireAt, command.packageId(), command.orderId());
            return memberInfo;
        }

        MemberInfo member = new MemberInfo(
                command.appId(),
                command.subjectType(),
                command.userId(),
                command.deviceId(),
                command.packageId(),
                now,
                expireAt,
                command.orderId()
        );
        member.setTerms(type, level);
        return memberInfoRepository.save(member);
    }

    private MemberStatusResult toStatus(Optional<MemberInfo> memberInfo) {
        if (!memberInfo.isPresent()) {
            return MemberStatusResult.inactive();
        }
        MemberInfo member = memberInfo.get();
        boolean active = member.getStatus() == MemberStatus.ACTIVE && member.getExpireAt().isAfter(LocalDateTime.now());
        return new MemberStatusResult(active, member.getStatus(), member.getExpireAt(),
                member.getMembershipType(), member.getMembershipLevel(),
                SHARED_SCOPE.equals(member.getAppId()) ? "SHARED" : "APP");
    }

    @Transactional
    public void handleRefund(String appId, Long userId, Long deviceId, Long orderId) {
        memberInfoRepository.findByOrderId(orderId).ifPresent(MemberInfo::cancel);
    }

    @Transactional
    public MemberInfo grant(GrantMemberCommand command) {
        return activateOrExtend(new ActivateMemberCommand(
                command.appId(),
                command.subjectType(),
                command.userId(),
                command.deviceId(),
                command.packageId(),
                command.durationDays(),
                0L
        ));
    }

    @Transactional
    public MemberInfo updateMembership(Long memberId, String type, int level, LocalDateTime expiresAt) {
        MemberInfo member = memberInfoRepository.findById(memberId)
                .orElseThrow(() -> new com.lianpayhub.common.error.BusinessException(
                        com.lianpayhub.common.error.ErrorCode.NOT_FOUND, "会员记录不存在"));
        String normalized = type.toLowerCase(java.util.Locale.ROOT);
        if (member.getUserId() != null) {
            jdbc.queryForList("select id from user_info where id = ? for update", Long.class, member.getUserId());
            memberInfoRepository.findFirstByAppIdAndMemberSubjectTypeAndUserIdAndMembershipTypeAndMembershipLevelOrderByExpireAtDesc(
                    member.getAppId(), MemberSubjectType.USER, member.getUserId(), normalized, level)
                    .filter(existing -> !existing.getId().equals(memberId)).ifPresent(existing -> {
                        throw new com.lianpayhub.common.error.BusinessException(
                                com.lianpayhub.common.error.ErrorCode.CONFLICT, "该账号已存在同类型和等级的会员");
                    });
        }
        member.setTerms(normalized, level);
        member.extendTo(expiresAt, member.getPackageId(), member.getOrderId());
        return member;
    }

    @Transactional
    public MemberInfo cancel(Long memberId) {
        MemberInfo memberInfo = memberInfoRepository.findById(memberId)
                .orElseThrow(() -> new com.lianpayhub.common.error.BusinessException(
                        com.lianpayhub.common.error.ErrorCode.NOT_FOUND, "会员记录不存在"));
        memberInfo.cancel();
        return memberInfo;
    }
}
