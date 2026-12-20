-- ============================================================================
-- Brajdham Bhakti Centre - Super Admin & Admin Profile Upgrade (008)
-- ============================================================================

ALTER TABLE public.admin_users
  ADD COLUMN IF NOT EXISTS avatar_url TEXT DEFAULT '';

-- Ensure all 7 RBAC roles exist
INSERT INTO public.admin_roles (role_name, permissions, description) VALUES
  ('Super Admin', '{"dashboard":["view"],"users":["view","create","edit","delete","export"],"courses":["view","create","edit","delete","publish"],"scriptures":["view","create","edit","delete","publish"],"home":["view","create","edit","delete","publish"],"events":["view","create","edit","delete","publish","export"],"settings":["view","edit"],"security":["view","create","edit","delete"]}'::jsonb, 'Full platform access'),
  ('Admin', '{"dashboard":["view"],"users":["view","create","edit","export"],"courses":["view","create","edit","publish"],"scriptures":["view","create","edit","publish"],"home":["view","create","edit","publish"],"events":["view","create","edit","publish","export"],"settings":["view","edit"],"security":["view"]}'::jsonb, 'Operational admin'),
  ('Content Manager', '{"dashboard":["view"],"courses":["view","create","edit","publish"],"scriptures":["view","create","edit","publish"],"home":["view","create","edit","publish"]}'::jsonb, 'Manages courses, scriptures & home layout'),
  ('Course Instructor', '{"dashboard":["view"],"courses":["view","create","edit"]}'::jsonb, 'Creates and updates course content'),
  ('Spiritual Mentor', '{"dashboard":["view"],"users":["view","edit"]}'::jsonb, 'Guides devotees and views consented sadhana'),
  ('Event Manager', '{"dashboard":["view"],"events":["view","create","edit","publish","export"]}'::jsonb, 'Manages festivals, Ekadashi & attendance'),
  ('Seva Coordinator', '{"dashboard":["view"],"events":["view","edit"],"users":["view"]}'::jsonb, 'Coordinates volunteer seva schedules')
ON CONFLICT (role_name) DO NOTHING;

-- Provision Super Admin record for Vikas Singh (no password stored; linked to Supabase Auth on login/invite)
INSERT INTO public.admin_users (email, full_name, role_name, is_active)
VALUES ('vs0371223@gmail.com', 'Vikas Singh', 'Super Admin', TRUE)
ON CONFLICT (email) DO UPDATE
SET full_name = EXCLUDED.full_name,
    role_name = 'Super Admin',
    is_active = TRUE;
