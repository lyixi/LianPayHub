CREATE INDEX idx_ai_usage_type_id ON ai_point_ledger (entry_type, id);
CREATE INDEX idx_ai_usage_platform_type ON ai_point_ledger (platform_id, entry_type, id);
CREATE INDEX idx_ai_usage_app_type ON ai_point_ledger (app_id, entry_type, id);
