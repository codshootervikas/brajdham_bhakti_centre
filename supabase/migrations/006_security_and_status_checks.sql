-- ============================================================================
-- Brajdham Bhakti Centre - Account Security & Status RLS (006)
-- ============================================================================

CREATE OR REPLACE FUNCTION public.is_active_registered_user()
RETURNS BOOLEAN
LANGUAGE SQL
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.user_profiles
    WHERE id = auth.uid()
      AND status = 'active'
      AND registration_completed = TRUE
  );
$$;

-- Prevent suspended users from updating their profile
DROP POLICY IF EXISTS "Users update own profile" ON public.user_profiles;
CREATE POLICY "Users update own profile" ON public.user_profiles
  FOR UPDATE USING (
    (auth.uid() = id AND status <> 'suspended')
    OR public.has_admin_permission('users', 'edit')
  );
