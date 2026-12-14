-- Render markdown article text in Computer Modern (CMU Serif) font.
ALTER TABLE shell_script
    ADD COLUMN IF NOT EXISTS use_math_font BOOLEAN NOT NULL DEFAULT FALSE;
