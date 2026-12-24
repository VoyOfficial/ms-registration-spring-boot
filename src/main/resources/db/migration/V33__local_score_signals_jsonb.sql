ALTER TABLE registration.place
    ALTER COLUMN local_score_signals TYPE jsonb
    USING CASE
        WHEN local_score_signals IS NULL OR btrim(local_score_signals) = '' THEN NULL
        ELSE local_score_signals::jsonb
    END;
