WITH ranked_trusted AS (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY user_id
               ORDER BY last_signedin_at DESC, created_at DESC, id DESC
           ) AS rn
    FROM devices
    WHERE is_trusted = TRUE
)
UPDATE devices d
SET is_trusted = FALSE
FROM ranked_trusted rt
WHERE d.id = rt.id
  AND rt.rn > 1;

CREATE UNIQUE INDEX IF NOT EXISTS uq_devices_single_trusted_per_user
    ON devices(user_id)
    WHERE is_trusted = TRUE;
