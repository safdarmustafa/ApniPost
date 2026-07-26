-- Production hardening: enforce one OTP challenge per phone.
-- Safe to re-run: dedupes existing rows, then adds UNIQUE if missing.

-- Keep the newest challenge per phone; drop older duplicates.
DELETE FROM public.otp_challenges AS older
USING public.otp_challenges AS newer
WHERE older.phone_number = newer.phone_number
  AND older.created_at < newer.created_at;

DELETE FROM public.otp_challenges AS a
USING public.otp_challenges AS b
WHERE a.phone_number = b.phone_number
  AND a.id < b.id
  AND a.created_at = b.created_at;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'otp_challenges_phone_number_key'
      AND conrelid = 'public.otp_challenges'::regclass
  ) THEN
    ALTER TABLE public.otp_challenges
      ADD CONSTRAINT otp_challenges_phone_number_key UNIQUE (phone_number);
  END IF;
END;
$$;
