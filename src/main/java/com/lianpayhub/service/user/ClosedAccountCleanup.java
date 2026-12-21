package com.lianpayhub.service.user;

import com.lianpayhub.service.storage.StorageService;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ClosedAccountCleanup {
    private static final Logger log = LoggerFactory.getLogger(ClosedAccountCleanup.class);
    private final JdbcTemplate jdbc;
    private final StorageService storage;
    private final TransactionTemplate transactions;

    public ClosedAccountCleanup(JdbcTemplate jdbc, StorageService storage, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.transactions = new TransactionTemplate(manager);
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void purgeClosedAccounts() {
        List<Long> accounts = jdbc.queryForList("select id from user_info where account_closed_at is not null "
                + "and account_data_purged_at is null order by account_purge_attempted_at, id limit 20", Long.class);
        for (Long account : accounts) {
            try {
                transactions.executeWithoutResult(status -> purge(account));
            } catch (RuntimeException exception) {
                log.warn("注销账号数据清理将重试 userId={} type={}", account, exception.getClass().getSimpleName());
                jdbc.update("update user_info set account_purge_attempted_at=current_timestamp where id=?", account);
            }
        }
    }

    private void purge(Long account) {
        List<String> avatars = jdbc.query("select avatar_storage_key from user_info where id=? and "
                + "account_closed_at is not null and account_data_purged_at is null for update",
                (row, index) -> row.getString(1), account);
        if (avatars.isEmpty()) return;
        avatars.stream().filter(Objects::nonNull).forEach(storage::delete);
        jdbc.queryForList("select storage_key from user_file where user_id=?", String.class, account)
                .forEach(storage::delete);
        jdbc.update("delete from user_file where user_id=?", account);
        jdbc.update("delete from user_storage_quota where user_id=?", account);
        jdbc.update("delete from user_config where user_id=?", account);
        jdbc.update("delete from user_config_version where user_id=?", account);
        jdbc.update("update user_info set avatar_storage_key=null, account_data_purged_at=current_timestamp where id=?", account);
    }
}
