CREATE TABLE users (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         citext       NOT NULL UNIQUE CHECK (length(email) <= 254),
    password_hash varchar(100) NOT NULL,
    display_name  varchar(100) NOT NULL,
    role          varchar(20)  NOT NULL CHECK (role IN ('STUDENT', 'STAFF', 'ADMIN')),
    created_at    timestamptz  NOT NULL DEFAULT now()
);
