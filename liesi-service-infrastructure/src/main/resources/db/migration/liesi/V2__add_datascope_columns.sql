ALTER TABLE ls_campaign ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_campaign ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_campaign ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

ALTER TABLE ls_redeem_batch ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_redeem_batch ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_redeem_batch ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

ALTER TABLE ls_referral_relation ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_referral_relation ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_referral_relation ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

ALTER TABLE ls_reward_log ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_reward_log ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ls_reward_log ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_ls_campaign_scope ON ls_campaign (tenant_id, org_id, dept_id);
CREATE INDEX IF NOT EXISTS idx_ls_redeem_batch_scope ON ls_redeem_batch (tenant_id, org_id, dept_id);
CREATE INDEX IF NOT EXISTS idx_ls_referral_relation_scope ON ls_referral_relation (tenant_id, org_id, dept_id);
CREATE INDEX IF NOT EXISTS idx_ls_reward_log_scope ON ls_reward_log (tenant_id, org_id, dept_id);
