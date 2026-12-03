CREATE TABLE IF NOT EXISTS sessions (
  reader_hash TEXT PRIMARY KEY,
  writer_hash TEXT NOT NULL UNIQUE,
  expires_at INTEGER NOT NULL,
  state TEXT NOT NULL DEFAULT 'active' CHECK(state IN ('active','safe','stopped')),
  sequence INTEGER NOT NULL DEFAULT 0,
  point TEXT,
  updated_at INTEGER NOT NULL,
  acknowledged_at INTEGER
);
CREATE INDEX IF NOT EXISTS sessions_expiry ON sessions(expires_at);
