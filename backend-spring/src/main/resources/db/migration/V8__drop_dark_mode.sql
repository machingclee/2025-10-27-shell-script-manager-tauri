-- The app is dark-only now: the persisted light/dark preference no longer exists.
ALTER TABLE application_state
    DROP COLUMN IF EXISTS dark_mode;
