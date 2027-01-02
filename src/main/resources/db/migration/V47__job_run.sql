CREATE TABLE IF NOT EXISTS registration.job_run
(
    id             bigserial    NOT NULL,
    job_name       varchar(40)  NOT NULL,
    trigger        varchar(20)  NOT NULL,
    status         varchar(20)  NOT NULL,
    started_at     timestamp    NOT NULL,
    finished_at    timestamp,
    created_count  integer      NOT NULL DEFAULT 0,
    error_message  varchar(500),
    PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_job_run_name_started
    ON registration.job_run (job_name, started_at DESC);

CREATE TABLE IF NOT EXISTS registration.job_lock
(
    lock_name    varchar(40)  NOT NULL,
    locked_until timestamp    NOT NULL,
    owner        varchar(80)  NOT NULL,
    PRIMARY KEY (lock_name)
);
