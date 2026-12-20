-- ============================================================================
-- Brajdham Bhakti Centre - Secure Mobile-to-Email Login Lookup (007)
-- ============================================================================

-- Normalizes mobile numbers (strips non-digits and +91 / 0 country prefixes)
-- and returns the registered Supabase Auth email for password verification.
CREATE OR REPLACE FUNCTION public.normalize_mobile_10(p_mobile TEXT)
RETURNS TEXT
LANGUAGE SQL
IMMUTABLE
AS $$
  SELECT CASE
    WHEN length(regexp_replace(COALESCE(p_mobile, ''), '\D', '', 'g')) >= 10
      THEN right(regexp_replace(COALESCE(p_mobile, ''), '\D', '', 'g'), 10)
    ELSE ''
  END;
$$;

CREATE OR REPLACE FUNCTION public.lookup_email_by_mobile(p_mobile TEXT)
RETURNS TEXT
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_norm TEXT;
  v_email TEXT;
BEGIN
  v_norm := public.normalize_mobile_10(p_mobile);
  IF v_norm = '' THEN
    RETURN NULL;
  END IF;

  SELECT up.email
  INTO v_email
  FROM public.user_profiles up
  WHERE public.normalize_mobile_10(up.mobile_number) = v_norm
    AND up.registration_completed = TRUE
  ORDER BY up.created_at DESC
  LIMIT 1;

  RETURN NULLIF(trim(COALESCE(v_email, '')), '');
END;
$$;

GRANT EXECUTE ON FUNCTION public.normalize_mobile_10(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.lookup_email_by_mobile(TEXT) TO anon, authenticated;
