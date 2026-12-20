CREATE TABLE stored_token (
    jti UUID NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES "user"(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_stored_token_user_id ON stored_token(user_id);