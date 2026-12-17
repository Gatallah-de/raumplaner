CREATE TABLE bookings (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id      bigint       NOT NULL REFERENCES rooms (id),
    user_id      bigint       NOT NULL REFERENCES users (id),
    title        varchar(200) NOT NULL,
    attendees    integer      NOT NULL CHECK (attendees > 0),
    start_at     timestamptz  NOT NULL,
    end_at       timestamptz  NOT NULL,
    -- Half-open range [start, end): back-to-back bookings (10-11, 11-12) do not overlap.
    period       tstzrange    GENERATED ALWAYS AS (tstzrange(start_at, end_at, '[)')) STORED,
    status       varchar(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CANCELLED')),
    created_at   timestamptz  NOT NULL DEFAULT now(),
    cancelled_at timestamptz,
    CONSTRAINT bookings_time_order CHECK (start_at < end_at),
    CONSTRAINT bookings_cancelled_at CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),
    -- The double-booking guard: no two ACTIVE bookings of the same room may overlap. Enforced by
    -- PostgreSQL itself, so it holds even for requests that arrive at the same moment.
    CONSTRAINT bookings_no_overlap EXCLUDE USING gist (room_id WITH =, period WITH &&) WHERE (status = 'ACTIVE')
);

CREATE INDEX bookings_user_start ON bookings (user_id, start_at);
CREATE INDEX bookings_room_end ON bookings (room_id, end_at) WHERE status = 'ACTIVE';
