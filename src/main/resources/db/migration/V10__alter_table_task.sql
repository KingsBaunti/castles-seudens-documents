ALTER TABLE task
    ALTER COLUMN task_type SET NOT NULL,
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT task_status_check CHECK ( status IN(
                                     'NEW',
                                     'PROCESSING',
                                     'COMPLETED',
                                     'FAILED',
                                     'IN_RETRY',
                                     'PERMANENTLY_FAILED'
        ) ),
    ALTER COLUMN retry_attempts SET NOT NULL,
    ALTER COLUMN created_at SET NOT NULL,
    ADD COLUMN processing_started_at TIMESTAMP,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT task_attempts_ckeck CHECK (retry_attempts >=0);


CREATE INDEX idx_task_queue ON task (status, created_at, id);
