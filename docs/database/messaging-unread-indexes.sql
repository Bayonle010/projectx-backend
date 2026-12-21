-- Run manually in PostgreSQL/Neon after the messages table exists.
-- Hibernate cannot create partial indexes, so this one lives here.
-- CONCURRENTLY keeps the index build from blocking message writes.
-- Do not wrap this statement in BEGIN/COMMIT.

-- Unread counts (inbox rows and the menu badge) only look at unread
-- messages, which stay a small slice of the table as people read.
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_messages_unread_by_conversation
    ON messages (conversation_id, sender_id)
    WHERE read_at IS NULL;
