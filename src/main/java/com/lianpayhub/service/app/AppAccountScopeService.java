package com.lianpayhub.service.app;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.AppInfoRepository;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.repository.UserAppBindingRepository;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppAccountScopeService {
    private final AppInfoRepository apps;
    private final UserInfoRepository users;
    private final JdbcTemplate jdbc;
    private final UserAppBindingRepository bindings;

    public AppAccountScopeService(AppInfoRepository apps, UserInfoRepository users, UserAppBindingRepository bindings, JdbcTemplate jdbc) {
        this.apps = apps;
        this.users = users;
        this.jdbc = jdbc;
        this.bindings = bindings;
    }

    @Transactional
    public void splitExistingAccounts(Long appDbId) {
        AppInfo app = requireApp(appDbId);
        String appId = app.getAppId();
        String scoped = UserInfo.appScope(appId);
        for (UserInfo global : users.findByAccountScopeOrderByIdAsc(UserInfo.GLOBAL_SCOPE)) {
            if (!bindings.existsByUserIdAndAppId(global.getId(), appId)) continue;
            UserInfo copy = users.saveAndFlush(global.copyForScope(scoped));
            jdbc.update("update user_refresh_token set revoked_at=now(),revoke_reason='account_scope_split' where user_id=? and app_id=? and revoked_at is null", global.getId(), appId);
            mergeAccountData(global.getId(), copy.getId(), appId, "APP_WINS", false);
            int copiedBinding = jdbc.queryForObject("select count(*) from user_app_binding where user_id=? and app_id=?", Integer.class, copy.getId(), appId);
            if (copiedBinding == 0) jdbc.update("update user_app_binding set user_id=? where user_id=? and app_id=?", copy.getId(), global.getId(), appId);
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> preview(Long appDbId) {
        AppInfo app = requireApp(appDbId);
        String scope = UserInfo.appScope(app.getAppId());
        List<Map<String, Object>> conflicts = new ArrayList<Map<String, Object>>();
        List<Map<String, Object>> usernameConflicts = new ArrayList<Map<String, Object>>();
        List<UserInfo> localUsers = users.findByAccountScopeOrderByIdAsc(scope);
        for (UserInfo local : localUsers) {
            Optional<UserInfo> globalByMobile = users.findByAccountScopeAndMobile(UserInfo.GLOBAL_SCOPE, local.getMobile());
            if (globalByMobile.isPresent()) {
                UserInfo global = globalByMobile.get();
                Map<String, Object> conflict = new LinkedHashMap<String, Object>();
                conflict.put("sourceUserId", local.getId());
                conflict.put("sourceUsername", local.getUsername());
                conflict.put("mobile", local.getMobile());
                conflict.put("globalUserId", global.getId());
                conflict.put("globalUsername", global.getUsername());
                conflict.put("blockers", blockers(local, global, app.getAppId()));
                conflicts.add(conflict);
            } else if (local.getUsername() != null) {
                users.findByAccountScopeAndUsername(UserInfo.GLOBAL_SCOPE, local.getUsername()).ifPresent(global -> {
                    Map<String, Object> conflict = new LinkedHashMap<String, Object>();
                    conflict.put("sourceUserId", local.getId());
                    conflict.put("sourceUsername", local.getUsername());
                    conflict.put("mobile", local.getMobile());
                    conflict.put("globalUserId", global.getId());
                    conflict.put("globalUsername", global.getUsername());
                    usernameConflicts.add(conflict);
                });
            }
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("appId", app.getAppId());
        result.put("appName", app.getAppName());
        result.put("singleAppAccount", app.isSingleAppAccount());
        result.put("scopedAccountCount", localUsers.size());
        result.put("conflicts", conflicts);
        result.put("usernameConflicts", usernameConflicts);
        result.put("canCloseWithoutConflict", conflicts.isEmpty());
        return result;
    }

    @Transactional
    public Map<String, Object> mergeAndDisable(Long appDbId, List<MergeChoice> choices) {
        AppInfo app = requireApp(appDbId);
        if (!app.isSingleAppAccount()) throw new BusinessException(ErrorCode.CONFLICT, "APP 未啟用单独账号");
        Map<Long, MergeChoice> choiceBySource = new HashMap<Long, MergeChoice>();
        if (choices != null) for (MergeChoice choice : choices) choiceBySource.put(choice.sourceUserId, choice);
        String appId = app.getAppId();
        String scope = UserInfo.appScope(appId);
        List<UserInfo> localUsers = users.findByAccountScopeOrderByIdAsc(scope);
        int merged = 0;
        int promoted = 0;
        for (UserInfo local : localUsers) {
            Optional<UserInfo> global = users.findByAccountScopeAndMobile(UserInfo.GLOBAL_SCOPE, local.getMobile());
            if (!global.isPresent()) {
                MergeChoice choice = choiceBySource.get(local.getId());
                if (local.getUsername() != null && users.findByAccountScopeAndUsername(UserInfo.GLOBAL_SCOPE, local.getUsername()).isPresent()) {
                    String replacement = choice == null ? null : normalizeUsername(choice.replacementUsername);
                    if (replacement == null || users.findByAccountScopeAndUsername(UserInfo.GLOBAL_SCOPE, replacement).isPresent()) {
                        throw new BusinessException(ErrorCode.CONFLICT, "请为账号 " + local.getMobile() + " 设置未占用的全局用户名");
                    }
                    local.updateProfile(local.getMobile(), replacement, local.getNickname());
                }
                local.changeAccountScope(UserInfo.GLOBAL_SCOPE);
                promoted++;
                continue;
            }
            MergeChoice choice = choiceBySource.get(local.getId());
            if (choice == null || !global.get().getId().equals(choice.targetUserId)) {
                throw new BusinessException(ErrorCode.CONFLICT, "请为手机号 " + local.getMobile() + " 确认合并目标账号");
            }
            if (!"GLOBAL_WINS".equals(choice.dataPolicy) && !"APP_WINS".equals(choice.dataPolicy)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "合并数据策略必须是 GLOBAL_WINS 或 APP_WINS");
            }
            mergeAccountData(local.getId(), global.get().getId(), appId, choice.dataPolicy, true);
            int existingBinding = jdbc.queryForObject("select count(*) from user_app_binding where user_id=? and app_id=?", Integer.class, global.get().getId(), appId);
            if (existingBinding > 0) jdbc.update("delete from user_app_binding where user_id=? and app_id=?", local.getId(), appId);
            else jdbc.update("update user_app_binding set user_id=? where user_id=? and app_id=?", global.get().getId(), local.getId(), appId);
            users.delete(local);
            merged++;
        }
        app.setSingleAppAccount(false);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("appId", appId);
        result.put("singleAppAccount", false);
        result.put("mergedAccounts", merged);
        result.put("promotedAccounts", promoted);
        return result;
    }

    private void mergeAccountData(Long sourceId, Long targetId, String appId, String policy, boolean mergePoints) {
        if ("GLOBAL_WINS".equals(policy)) {
            jdbc.update("delete source from user_config source join user_config target on target.user_id=? and target.app_id=? and target.config_key=source.config_key where source.user_id=? and source.app_id=?", targetId, appId, sourceId, appId);
            jdbc.update("delete source from user_file source join user_file target on target.user_id=? and target.app_id=? and target.virtual_path_hash=source.virtual_path_hash where source.user_id=? and source.app_id=?", targetId, appId, sourceId, appId);
        } else {
            jdbc.update("delete target from user_config target join user_config source on source.user_id=? and source.app_id=? and source.config_key=target.config_key where target.user_id=? and target.app_id=?", sourceId, appId, targetId, appId);
            jdbc.update("delete target from user_file target join user_file source on source.user_id=? and source.app_id=? and source.virtual_path_hash=target.virtual_path_hash where target.user_id=? and target.app_id=?", sourceId, appId, targetId, appId);
        }
        jdbc.update("insert into user_storage_quota(user_id,app_id,used_bytes,quota_bytes,file_count) select ?,q.app_id,q.used_bytes,q.quota_bytes,q.file_count from user_storage_quota q where q.user_id=? and q.app_id=? on duplicate key update used_bytes=user_storage_quota.used_bytes+values(used_bytes),quota_bytes=greatest(user_storage_quota.quota_bytes,values(quota_bytes)),file_count=user_storage_quota.file_count+values(file_count)", targetId, sourceId, appId);
        jdbc.update("delete from user_storage_quota where user_id=? and app_id=?", sourceId, appId);
        transferPointWallet(sourceId, targetId, appId);
        if (mergePoints) transferPointWallet(sourceId, targetId, "__ACCOUNT__");
        jdbc.update("update payment_order source join payment_order target on target.app_id=source.app_id "
                + "and target.shop_request_key=source.shop_request_key and target.user_id=? "
                + "set source.shop_request_key=null,source.shop_payment_params=null where source.user_id=? and source.app_id=?",
                targetId, sourceId, appId);
        jdbc.update("update payment_order set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        jdbc.update("update member_info set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        jdbc.update("update user_file set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        jdbc.update("update user_config set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        jdbc.update("insert into user_config_version(user_id,app_id,current_version) select ?,v.app_id,v.current_version from user_config_version v where v.user_id=? and v.app_id=? on duplicate key update current_version=greatest(user_config_version.current_version,values(current_version))", targetId, sourceId, appId);
        jdbc.update("delete from user_config_version where user_id=? and app_id=?", sourceId, appId);
        jdbc.update("update launch_record set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        jdbc.update("update app_login_log set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        jdbc.update("update user_refresh_token set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        jdbc.update("update device_info set user_id=? where user_id=? and app_id=?", targetId, sourceId, appId);
        if (mergePoints) {
            jdbc.update("update member_info set user_id=? where user_id=? and app_id='__ACCOUNT__'", targetId, sourceId);
        }
    }

    private void transferPointWallet(Long sourceId, Long targetId, String walletId) {
        jdbc.update("insert into ai_point_account(user_id,app_id,balance_points,created_at,updated_at) "
                + "select ?,source.app_id,source.balance_points,now(),now() from ai_point_account source where source.user_id=? and source.app_id=? "
                + "on duplicate key update balance_points=ai_point_account.balance_points+values(balance_points),updated_at=now()",
                targetId, sourceId, walletId);
        jdbc.update("delete from ai_point_account where user_id=? and app_id=?", sourceId, walletId);
        jdbc.update("update ai_point_purchase_batch set user_id=? where user_id=? and wallet_id=?", targetId, sourceId, walletId);
        jdbc.update("update ai_point_ledger set user_id=? where user_id=? and wallet_id=?", targetId, sourceId, walletId);
        jdbc.update("insert into ai_point_benefit_claim(user_id,wallet_id,period_type,period_start,points) "
                + "select ?,source.wallet_id,source.period_type,source.period_start,source.points "
                + "from ai_point_benefit_claim source where source.user_id=? and source.wallet_id=? "
                + "on duplicate key update points=greatest(ai_point_benefit_claim.points,values(points))",
                targetId, sourceId, walletId);
        jdbc.update("delete from ai_point_benefit_claim where user_id=? and wallet_id=?", sourceId, walletId);
        List<Map<String, Object>> entries = jdbc.queryForList(
                "select id,delta_points from ai_point_ledger where user_id=? and wallet_id=? order by created_at,id",
                targetId, walletId);
        java.math.BigDecimal balance = java.math.BigDecimal.ZERO;
        for (Map<String, Object> entry : entries) {
            balance = balance.add((java.math.BigDecimal) entry.get("delta_points"));
            jdbc.update("update ai_point_ledger set balance_after=? where id=?", balance, entry.get("id"));
        }
    }

    private List<String> blockers(UserInfo source, UserInfo target, String appId) {
        List<String> result = new ArrayList<String>();
        if (source.getUsername() != null && !source.getUsername().equals(target.getUsername())
                && users.findByAccountScopeAndUsername(UserInfo.GLOBAL_SCOPE, source.getUsername())
                .filter(user -> !user.getId().equals(target.getId())).isPresent()) {
            result.add("用户名与其他全局账号冲突");
        }
        return result;
    }

    private AppInfo requireApp(Long id) {
        return apps.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在"));
    }

    public static class MergeChoice {
        public Long sourceUserId;
        public Long targetUserId;
        public String dataPolicy;
        public String replacementUsername;
    }

    private String normalizeUsername(String value) {
        if (value == null) return null;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.matches("^[a-z0-9_][a-z0-9_.-]{2,31}$") ? normalized : null;
    }
}
