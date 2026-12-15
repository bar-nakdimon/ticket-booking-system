-- Identifies the booking's entries in Redis, so a booking only ever removes its own.
-- Bookings created before this migration have no Redis entries, so the column may be empty.
ALTER TABLE bookings ADD COLUMN hold_token UUID;
