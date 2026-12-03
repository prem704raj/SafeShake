-- Keep only expired token hashes so a previously shared link cannot be claimed as a new session.
CREATE TABLE IF NOT EXISTS revoked_readers (reader_hash TEXT PRIMARY KEY);
