CREATE TABLE IF NOT EXISTS registration.login_attempt
(
    scope              varchar(16)  NOT NULL,
    attempt_key        varchar(320) NOT NULL,
    failure_count      integer      NOT NULL,
    window_started_at  timestamptz  NOT NULL,
    locked_until       timestamptz,
    PRIMARY KEY (scope, attempt_key),
    CONSTRAINT chk_login_attempt_scope CHECK (scope IN ('EMAIL', 'IP', 'SIGNUP_IP')),
    CONSTRAINT chk_login_attempt_count CHECK (failure_count >= 0)
);

CREATE INDEX IF NOT EXISTS idx_login_attempt_locked_until
    ON registration.login_attempt (locked_until);

CREATE INDEX IF NOT EXISTS idx_login_attempt_window_started_at
    ON registration.login_attempt (window_started_at)
    WHERE locked_until IS NULL;
