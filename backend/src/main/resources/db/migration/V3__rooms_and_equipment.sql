CREATE TABLE rooms (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       varchar(100) NOT NULL,
    building   varchar(100) NOT NULL,
    capacity   integer      NOT NULL CHECK (capacity > 0),
    type       varchar(20)  NOT NULL CHECK (type IN ('LECTURE', 'SEMINAR', 'LAB')),
    active     boolean      NOT NULL DEFAULT true,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now()
);

-- Room names are unique regardless of case ("A-101" and "a-101" are the same room).
CREATE UNIQUE INDEX rooms_name_unique ON rooms (lower(name));

CREATE TABLE equipment (
    id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code varchar(50)  NOT NULL UNIQUE CHECK (code ~ '^[A-Z][A-Z0-9_]*$'),
    name varchar(100) NOT NULL
);

CREATE TABLE room_equipment (
    room_id      bigint  NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    equipment_id bigint  NOT NULL REFERENCES equipment (id),
    quantity     integer NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (room_id, equipment_id)
);

-- Reference data: the equipment rooms can have. Not editable through the API in the MVP.
INSERT INTO equipment (code, name) VALUES
    ('PROJECTOR', 'Projector'),
    ('WHITEBOARD', 'Whiteboard'),
    ('SMARTBOARD', 'Smart board'),
    ('VIDEO_CONFERENCE', 'Video conferencing'),
    ('DOCUMENT_CAMERA', 'Document camera'),
    ('SOUND_SYSTEM', 'Sound system'),
    ('PC_WORKSTATIONS', 'PC workstations');
