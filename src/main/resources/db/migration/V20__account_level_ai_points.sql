-- Consolidate legacy per-app point balances into one wallet per user.
INSERT INTO ai_point_account(user_id, app_id, balance_points, created_at, updated_at)
SELECT user_id, '__ACCOUNT__', SUM(balance_points), NOW(), NOW()
FROM ai_point_account
WHERE app_id <> '__ACCOUNT__'
GROUP BY user_id
ON DUPLICATE KEY UPDATE balance_points = balance_points + VALUES(balance_points), updated_at = NOW();

DELETE FROM ai_point_account WHERE app_id <> '__ACCOUNT__';

-- Historical balances become a single account ledger across all APP sources.
CREATE TEMPORARY TABLE ai_point_ledger_account_balances AS
SELECT e.id, (
  SELECT SUM(previous.delta_points)
  FROM ai_point_ledger previous
  WHERE previous.user_id = e.user_id
    AND (previous.created_at < e.created_at OR (previous.created_at = e.created_at AND previous.id <= e.id))
) AS account_balance
FROM ai_point_ledger e;

UPDATE ai_point_ledger e
JOIN ai_point_ledger_account_balances b ON b.id = e.id
SET e.balance_after = b.account_balance;

DROP TEMPORARY TABLE ai_point_ledger_account_balances;
