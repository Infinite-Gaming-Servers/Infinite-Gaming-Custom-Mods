-- Existing opening.sql installations only. Stop all realm writers before applying.
-- Append the enum value so existing state ordinals are unchanged.
ALTER TABLE crate_order MODIFY state ENUM('READY','ISSUING','DELIVERED','RESERVED') NOT NULL DEFAULT 'READY';
