-- otp_challenges: temporary OTP verification challenges.
-- Plain OTPs are NEVER stored — only createOtpHash(phone, otp) digests.

CREATE TABLE IF NOT EXISTS public.otp_challenges (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  phone_number TEXT NOT NULL,
  otp_hash TEXT NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT otp_challenges_phone_number_key UNIQUE (phone_number)
);

CREATE INDEX IF NOT EXISTS otp_challenges_phone_number_idx
  ON public.otp_challenges (phone_number);

CREATE INDEX IF NOT EXISTS otp_challenges_expires_at_idx
  ON public.otp_challenges (expires_at);

-- Keep updated_at current on every row change.
CREATE OR REPLACE FUNCTION public.set_otp_challenges_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS otp_challenges_set_updated_at ON public.otp_challenges;

CREATE TRIGGER otp_challenges_set_updated_at
  BEFORE UPDATE ON public.otp_challenges
  FOR EACH ROW
  EXECUTE FUNCTION public.set_otp_challenges_updated_at();

-- RLS: enabled with no policies for anon/authenticated.
-- Only the service-role key (used by Edge Functions) can access this table.
ALTER TABLE public.otp_challenges ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.otp_challenges FROM anon, authenticated;
GRANT ALL ON TABLE public.otp_challenges TO service_role;
