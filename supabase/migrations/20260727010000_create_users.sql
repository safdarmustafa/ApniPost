-- profile-v1.0 Phase 1: users table + user_status enum.
-- No RLS / policies in this migration.
-- No reusable public.set_updated_at() trigger function exists in the project
-- (only table-specific otp_challenges helper), so no updated_at trigger is attached.

CREATE TYPE public.user_status AS ENUM (
  'none',
  'trial',
  'active',
  'expired'
);

CREATE TABLE public.users (
  id BIGSERIAL PRIMARY KEY,
  phone VARCHAR(15) NOT NULL UNIQUE,
  name VARCHAR(100),
  profile_photo TEXT,
  status public.user_status NOT NULL DEFAULT 'none',
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_phone
  ON public.users (phone);

CREATE INDEX idx_users_status
  ON public.users (status);
