-- Cleanup helper for expired OTP challenges.
-- Scheduling is hardened in 20260726160002_harden_otp_cleanup_schedule.sql
-- (that migration FAILS if pg_cron cannot be scheduled).

CREATE OR REPLACE FUNCTION public.cleanup_expired_otp_challenges()
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  deleted_count integer;
BEGIN
  DELETE FROM public.otp_challenges
  WHERE expires_at < now();

  GET DIAGNOSTICS deleted_count = ROW_COUNT;
  RETURN deleted_count;
END;
$$;

REVOKE ALL ON FUNCTION public.cleanup_expired_otp_challenges() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.cleanup_expired_otp_challenges() TO service_role;
