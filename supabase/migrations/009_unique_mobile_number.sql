-- ============================================================================
-- Brajdham Bhakti Centre - Unique Mobile Number Protection (009)
-- ============================================================================

-- Helper RPC to check if a normalized 10-digit mobile number is available
CREATE OR REPLACE FUNCTION public.check_mobile_available(
  p_mobile TEXT,
  p_exclude_user_id UUID DEFAULT NULL
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_norm TEXT;
  v_exists BOOLEAN;
BEGIN
  v_norm := RIGHT(REGEXP_REPLACE(COALESCE(p_mobile, ''), '\D', '', 'g'), 10);
  IF LENGTH(v_norm) < 10 THEN
    RETURN FALSE;
  END IF;

  SELECT EXISTS (
    SELECT 1
    FROM public.user_profiles
    WHERE RIGHT(REGEXP_REPLACE(COALESCE(mobile_number, ''), '\D', '', 'g'), 10) = v_norm
      AND (p_exclude_user_id IS NULL OR id <> p_exclude_user_id)
  ) INTO v_exists;

  RETURN NOT v_exists;
END;
$$;

GRANT EXECUTE ON FUNCTION public.check_mobile_available(TEXT, UUID) TO anon, authenticated;

-- NOTE: First delete/update duplicate mobile numbers in Admin Panel (/admin -> Users & Devotees),
-- e.g. keep only 1 account for 7500586818.
-- After removing duplicates, run the statement below to enforce uniqueness at the database level:
--
-- CREATE UNIQUE INDEX IF NOT EXISTS idx_user_profiles_unique_mobile_10
--   ON public.user_profiles (RIGHT(REGEXP_REPLACE(mobile_number, '\D', '', 'g'), 10))
--   WHERE LENGTH(REGEXP_REPLACE(COALESCE(mobile_number, ''), '\D', '', 'g')) >= 10;
