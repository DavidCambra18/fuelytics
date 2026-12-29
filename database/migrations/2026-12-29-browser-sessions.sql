CREATE TABLE IF NOT EXISTS browser_sessions (
  token_hash BYTEA PRIMARY KEY,
  user_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  last_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
  expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_browser_sessions_user ON browser_sessions (user_id);
CREATE INDEX IF NOT EXISTS idx_browser_sessions_expiry ON browser_sessions (expires_at);
CREATE INDEX IF NOT EXISTS idx_browser_sessions_activity ON browser_sessions (last_seen_at);
