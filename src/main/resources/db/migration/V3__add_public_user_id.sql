-- Add a non-enumerable public user identifier for logs/support/troubleshooting.
-- Internal users.id remains the database primary key and should not be exposed by default.

ALTER TABLE users
    ADD COLUMN public_user_id VARCHAR(40) NULL AFTER id;

UPDATE users
SET public_user_id = CONCAT('usr_', REPLACE(UUID(), '-', ''))
WHERE public_user_id IS NULL;

ALTER TABLE users
    MODIFY public_user_id VARCHAR(40) NOT NULL;

CREATE UNIQUE INDEX uk_users_public_user_id ON users(public_user_id);
