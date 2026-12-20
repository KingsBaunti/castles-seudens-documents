CREATE SEQUENCE task_sequence
    START 1
    INCREMENT 50;


CREATE TABLE task(
    id BIGINT PRIMARY KEY DEFAULT nextval('task_sequence'),
    task_type VARCHAR(20),
    payload TEXT,
    status VARCHAR(20),
    error_message VARCHAR(500),
    retry_attempts INT,
    created_at TIMESTAMP,
    processed_at TIMESTAMP
);