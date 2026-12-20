-- ============================================================================
-- Brajdham Bhakti Centre - Google Auth & Complete Profile Fields (005)
-- ============================================================================

ALTER TABLE public.user_profiles
  ADD COLUMN IF NOT EXISTS date_of_birth TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS gender TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS state TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS country TEXT NOT NULL DEFAULT 'India',
  ADD COLUMN IF NOT EXISTS associated_temple TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS mentor_name TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS spiritual_interests TEXT DEFAULT '',
  ADD COLUMN IF NOT EXISTS registration_completed BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS accepted_privacy_policy BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE INDEX IF NOT EXISTS idx_user_profiles_reg_completed
  ON public.user_profiles(registration_completed);

-- Ensure authenticated users can also soft-update their own last_login_at and profile
-- (Existing RLS policies in 002_rls_policies.sql already restrict SELECT/INSERT/UPDATE to auth.uid() = id)
