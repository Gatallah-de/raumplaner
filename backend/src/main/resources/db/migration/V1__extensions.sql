-- citext: case-insensitive e-mail addresses (users table, M1)
-- btree_gist: lets the bookings EXCLUDE constraint combine room_id (=) with a time range (&&) (M3)
CREATE EXTENSION IF NOT EXISTS citext;
CREATE EXTENSION IF NOT EXISTS btree_gist;
