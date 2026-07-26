-- OTP expired-challenge cleanup + pg_cron schedule.
--
-- DEPLOYMENT REQUIREMENT:
--   Enable the pg_cron extension in the Supabase Dashboard:
--     Project → Database → Extensions → pg_cron → Enable
--   Then apply this migration (or re-run db push / migration).
--
-- This migration FAILS LOUDLY if scheduling cannot be configured, so
-- expired-OTP cleanup is never left silently unscheduled.
--
-- Manual fallback (only if you must schedule outside this migration):
--   SELECT cron.schedule(
--     'cleanup-expired-otp-challenges',
--     '*/15 * * * *',
--     $$SELECT public.cleanup_expired_otp_challenges();$$
--   );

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

DO $$
DECLARE
  existing_job_id bigint;
BEGIN
  CREATE EXTENSION IF NOT EXISTS pg_cron WITH SCHEMA pg_catalog;

  SELECT jobid
  INTO existing_job_id
  FROM cron.job
  WHERE jobname = 'cleanup-expired-otp-challenges'
  LIMIT 1;

  IF existing_job_id IS NOT NULL THEN
    PERFORM cron.unschedule(existing_job_id);
  END IF;

  PERFORM cron.schedule(
    'cleanup-expired-otp-challenges',
    '*/15 * * * *',
    $cron$SELECT public.cleanup_expired_otp_challenges();$cron$
  );
EXCEPTION
  WHEN OTHERS THEN
    RAISE EXCEPTION
      'OTP cleanup pg_cron scheduling FAILED (%). REQUIRED DEPLOYMENT STEP: enable the pg_cron extension in Supabase Dashboard → Database → Extensions, then re-apply this migration. Manual schedule: SELECT cron.schedule(''cleanup-expired-otp-challenges'', ''*/15 * * * *'', ''SELECT public.cleanup_expired_otp_challenges();'');',
      SQLERRM;
END;
$$;
