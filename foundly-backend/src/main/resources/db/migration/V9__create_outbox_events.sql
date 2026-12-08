CREATE TABLE outbox_events (
    event_id uuid PRIMARY KEY,
    match_id uuid NOT NULL,
    recipient_user_id uuid NOT NULL,
    event_type text NOT NULL,
    payload jsonb NOT NULL,
    created_at timestamptz NOT NULL,
    available_at timestamptz NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    claim_token uuid,
    published_at timestamptz,
    UNIQUE (match_id, recipient_user_id, event_type)
);

CREATE INDEX outbox_events_pending_idx
    ON outbox_events (available_at, created_at, event_id) WHERE published_at IS NULL;
