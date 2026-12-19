-- ============================================================================
-- Brajdham Bhakti Centre - Row Level Security (002_rls_policies.sql)
-- ============================================================================

-- Helper functions (SECURITY DEFINER to safely inspect admin_users without RLS recursion)
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS BOOLEAN
LANGUAGE SQL
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.admin_users
    WHERE auth_user_id = auth.uid() AND is_active = TRUE
  );
$$;

CREATE OR REPLACE FUNCTION public.has_admin_permission(p_module TEXT, p_action TEXT)
RETURNS BOOLEAN
LANGUAGE SQL
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1
    FROM public.admin_users au
    JOIN public.admin_roles ar ON ar.role_name = au.role_name
    WHERE au.auth_user_id = auth.uid()
      AND au.is_active = TRUE
      AND (ar.permissions -> p_module) ? p_action
  );
$$;

-- Enable RLS on all tables
ALTER TABLE public.user_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.course_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.courses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.course_chapters ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.course_lessons ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.course_enrolments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.learning_progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.quizzes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.quiz_questions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.examination_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.certificates ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.spiritual_books ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.articles_study_materials ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.scripture_verses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sadhana_records ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.spiritual_mentors ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.mentorship_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.event_registrations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.seva_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.seva_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.home_banners ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.home_sections ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_feedback ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.application_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_activity_logs ENABLE ROW LEVEL SECURITY;

-- 1. User Profiles (strictly own profile or authorized admin)
CREATE POLICY "Users view own profile" ON public.user_profiles
  FOR SELECT USING (auth.uid() = id OR public.has_admin_permission('users', 'view'));
CREATE POLICY "Users insert own profile" ON public.user_profiles
  FOR INSERT WITH CHECK (auth.uid() = id OR public.has_admin_permission('users', 'create'));
CREATE POLICY "Users update own profile" ON public.user_profiles
  FOR UPDATE USING (auth.uid() = id OR public.has_admin_permission('users', 'edit'));
CREATE POLICY "Admins delete user profile" ON public.user_profiles
  FOR DELETE USING (public.has_admin_permission('users', 'delete'));

-- 2. Admin Roles & Users (admins only)
CREATE POLICY "Admins read roles" ON public.admin_roles
  FOR SELECT USING (public.is_admin());
CREATE POLICY "Admins read admin_users" ON public.admin_users
  FOR SELECT USING (public.is_admin());

-- 3. Courses, Categories, Chapters & Lessons
CREATE POLICY "Public read categories" ON public.course_categories FOR SELECT USING (TRUE);
CREATE POLICY "Admins manage categories" ON public.course_categories
  FOR ALL USING (public.has_admin_permission('courses', 'edit'));

CREATE POLICY "Public read published courses" ON public.courses
  FOR SELECT USING (status = 'Published' OR public.has_admin_permission('courses', 'view'));
CREATE POLICY "Admins manage courses" ON public.courses
  FOR ALL USING (public.has_admin_permission('courses', 'edit'));

CREATE POLICY "Public read chapters" ON public.course_chapters FOR SELECT USING (TRUE);
CREATE POLICY "Admins manage chapters" ON public.course_chapters
  FOR ALL USING (public.has_admin_permission('courses', 'edit'));

CREATE POLICY "Read lessons of published courses" ON public.course_lessons
  FOR SELECT USING (
    EXISTS (SELECT 1 FROM public.courses c WHERE c.id = course_id AND c.status = 'Published')
    OR public.has_admin_permission('courses', 'view')
  );
CREATE POLICY "Admins manage lessons" ON public.course_lessons
  FOR ALL USING (public.has_admin_permission('courses', 'edit'));

-- 4. Enrolments, Learning Progress, Exams & Certificates (own user or admin)
CREATE POLICY "Users manage own enrolments" ON public.course_enrolments
  FOR ALL USING (auth.uid() = user_id OR public.has_admin_permission('courses', 'view'));

CREATE POLICY "Users manage own progress" ON public.learning_progress
  FOR ALL USING (auth.uid() = user_id OR public.has_admin_permission('courses', 'view'));

CREATE POLICY "Read published quizzes" ON public.quizzes
  FOR SELECT USING (is_published = TRUE OR public.has_admin_permission('courses', 'view'));
CREATE POLICY "Admins manage quizzes" ON public.quizzes
  FOR ALL USING (public.has_admin_permission('courses', 'edit'));

CREATE POLICY "Read quiz questions" ON public.quiz_questions
  FOR SELECT USING (auth.role() = 'authenticated' OR public.has_admin_permission('courses', 'view'));
CREATE POLICY "Admins manage questions" ON public.quiz_questions
  FOR ALL USING (public.has_admin_permission('courses', 'edit'));

CREATE POLICY "Users manage own exam results" ON public.examination_results
  FOR ALL USING (auth.uid() = user_id OR public.has_admin_permission('courses', 'view'));

CREATE POLICY "Users view own certificates" ON public.certificates
  FOR SELECT USING (auth.uid() = user_id OR public.has_admin_permission('courses', 'view'));
CREATE POLICY "Admins issue certificates" ON public.certificates
  FOR ALL USING (public.has_admin_permission('courses', 'edit'));

-- 5. Library & Scriptures
CREATE POLICY "Read published books" ON public.spiritual_books
  FOR SELECT USING (is_published = TRUE OR public.has_admin_permission('scriptures', 'view'));
CREATE POLICY "Admins manage books" ON public.spiritual_books
  FOR ALL USING (public.has_admin_permission('scriptures', 'edit'));

CREATE POLICY "Read published articles" ON public.articles_study_materials
  FOR SELECT USING (is_published = TRUE OR public.has_admin_permission('scriptures', 'view'));
CREATE POLICY "Admins manage articles" ON public.articles_study_materials
  FOR ALL USING (public.has_admin_permission('scriptures', 'edit'));

CREATE POLICY "Public read scriptures" ON public.scripture_verses FOR SELECT USING (TRUE);
CREATE POLICY "Admins manage scriptures" ON public.scripture_verses
  FOR ALL USING (public.has_admin_permission('scriptures', 'edit'));

-- 6. Sadhana Records (strictly private to user, or mentor/admin ONLY when sadhana_consent = TRUE)
CREATE POLICY "Users manage own sadhana" ON public.sadhana_records
  FOR ALL USING (
    auth.uid() = user_id
    OR (
      public.has_admin_permission('users', 'view')
      AND EXISTS (SELECT 1 FROM public.user_profiles up WHERE up.id = user_id AND up.sadhana_consent = TRUE)
    )
  );

-- 7. Mentorship
CREATE POLICY "Public read active mentors" ON public.spiritual_mentors
  FOR SELECT USING (is_active = TRUE OR public.is_admin());
CREATE POLICY "Admins manage mentors" ON public.spiritual_mentors
  FOR ALL USING (public.has_admin_permission('users', 'edit'));

CREATE POLICY "Devotees and mentors read assignments" ON public.mentorship_assignments
  FOR SELECT USING (auth.uid() = devotee_id OR public.has_admin_permission('users', 'view'));
CREATE POLICY "Admins manage assignments" ON public.mentorship_assignments
  FOR ALL USING (public.has_admin_permission('users', 'edit'));

-- 8. Events, Registrations & Seva
CREATE POLICY "Public read published events" ON public.events
  FOR SELECT USING (is_published = TRUE OR public.has_admin_permission('events', 'view'));
CREATE POLICY "Admins manage events" ON public.events
  FOR ALL USING (public.has_admin_permission('events', 'edit'));

CREATE POLICY "Users register for events" ON public.event_registrations
  FOR INSERT WITH CHECK (auth.uid() = user_id OR user_id IS NULL);
CREATE POLICY "Users read own event regs" ON public.event_registrations
  FOR SELECT USING (auth.uid() = user_id OR public.has_admin_permission('events', 'view'));
CREATE POLICY "Admins update event regs" ON public.event_registrations
  FOR UPDATE USING (public.has_admin_permission('events', 'edit'));

CREATE POLICY "Public read seva categories" ON public.seva_categories FOR SELECT USING (TRUE);
CREATE POLICY "Users view own seva" ON public.seva_assignments
  FOR SELECT USING (auth.uid() = user_id OR public.has_admin_permission('events', 'view'));
CREATE POLICY "Admins manage seva" ON public.seva_assignments
  FOR ALL USING (public.has_admin_permission('events', 'edit'));

-- 9. Announcements, Notifications & Home Page
CREATE POLICY "Public read announcements" ON public.announcements
  FOR SELECT USING (is_published = TRUE OR public.has_admin_permission('home', 'view'));
CREATE POLICY "Admins manage announcements" ON public.announcements
  FOR ALL USING (public.has_admin_permission('home', 'edit'));

CREATE POLICY "Users read own notifications" ON public.notifications
  FOR SELECT USING (target_user_id IS NULL OR auth.uid() = target_user_id OR public.is_admin());
CREATE POLICY "Admins manage notifications" ON public.notifications
  FOR ALL USING (public.is_admin());

CREATE POLICY "Public read active banners" ON public.home_banners
  FOR SELECT USING (is_active = TRUE OR public.has_admin_permission('home', 'view'));
CREATE POLICY "Admins manage banners" ON public.home_banners
  FOR ALL USING (public.has_admin_permission('home', 'edit'));

CREATE POLICY "Public read visible home sections" ON public.home_sections
  FOR SELECT USING (is_visible = TRUE OR public.has_admin_permission('home', 'view'));
CREATE POLICY "Admins manage home sections" ON public.home_sections
  FOR ALL USING (public.has_admin_permission('home', 'edit'));

-- 10. Feedback, Settings & Audit Logs
CREATE POLICY "Users submit and read own feedback" ON public.user_feedback
  FOR ALL USING (auth.uid() = user_id OR public.is_admin());

CREATE POLICY "Public read app settings" ON public.application_settings FOR SELECT USING (TRUE);
CREATE POLICY "Admins update app settings" ON public.application_settings
  FOR ALL USING (public.has_admin_permission('settings', 'edit'));

CREATE POLICY "Admins view audit logs" ON public.admin_activity_logs
  FOR SELECT USING (public.has_admin_permission('security', 'view'));
CREATE POLICY "Admins insert audit logs" ON public.admin_activity_logs
  FOR INSERT WITH CHECK (public.is_admin());
