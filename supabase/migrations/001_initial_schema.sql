-- ============================================================================
-- Brajdham Bhakti Centre - Supabase PostgreSQL Schema (001_initial_schema.sql)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- Automatic updated_at trigger function
CREATE OR REPLACE FUNCTION public.set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
  NEW.updated_at = NOW();
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- 1. User Profiles (linked to Supabase Auth auth.users)
CREATE TABLE IF NOT EXISTS public.user_profiles (
  id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  full_name TEXT NOT NULL,
  email TEXT DEFAULT '',
  mobile_number TEXT DEFAULT '',
  spiritual_name TEXT DEFAULT '',
  city TEXT DEFAULT '',
  spiritual_journey TEXT NOT NULL DEFAULT 'New to spirituality',
  daily_japa_rounds TEXT NOT NULL DEFAULT '4 rounds',
  preferred_language TEXT NOT NULL DEFAULT 'English',
  profile_picture_url TEXT DEFAULT '',
  status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'inactive', 'suspended')),
  sadhana_consent BOOLEAN NOT NULL DEFAULT TRUE,
  agreed_to_terms BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_profiles_status ON public.user_profiles(status);
CREATE INDEX IF NOT EXISTS idx_user_profiles_city ON public.user_profiles(city);
CREATE INDEX IF NOT EXISTS idx_user_profiles_mobile ON public.user_profiles(mobile_number);

-- 2. Admin Roles & Permissions + Admin Users
CREATE TABLE IF NOT EXISTS public.admin_roles (
  role_name TEXT PRIMARY KEY,
  permissions JSONB NOT NULL DEFAULT '{}'::jsonb,
  description TEXT DEFAULT ''
);

CREATE TABLE IF NOT EXISTS public.admin_users (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  auth_user_id UUID UNIQUE REFERENCES auth.users(id) ON DELETE CASCADE,
  email TEXT UNIQUE NOT NULL,
  full_name TEXT NOT NULL,
  role_name TEXT NOT NULL REFERENCES public.admin_roles(role_name),
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  two_factor_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. Courses, Categories, Chapters & Lessons
CREATE TABLE IF NOT EXISTS public.course_categories (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name TEXT UNIQUE NOT NULL,
  description TEXT DEFAULT '',
  position INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.courses (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  category_id BIGINT REFERENCES public.course_categories(id) ON DELETE SET NULL,
  title TEXT NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  level TEXT NOT NULL DEFAULT 'Beginner' CHECK (level IN ('Beginner', 'Intermediate', 'Advanced')),
  access_type TEXT NOT NULL DEFAULT 'Free' CHECK (access_type IN ('Free', 'Restricted', 'Enrolment')),
  status TEXT NOT NULL DEFAULT 'Draft' CHECK (status IN ('Draft', 'Published', 'Scheduled')),
  thumbnail_url TEXT DEFAULT '',
  scheduled_publish_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_courses_status ON public.courses(status);

CREATE TABLE IF NOT EXISTS public.course_chapters (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  course_id BIGINT NOT NULL REFERENCES public.courses(id) ON DELETE CASCADE,
  title TEXT NOT NULL,
  position INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.course_lessons (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  course_id BIGINT NOT NULL REFERENCES public.courses(id) ON DELETE CASCADE,
  chapter_id BIGINT REFERENCES public.course_chapters(id) ON DELETE SET NULL,
  title TEXT NOT NULL,
  description TEXT DEFAULT '',
  media_type TEXT NOT NULL DEFAULT 'Video' CHECK (media_type IN ('Video', 'Audio', 'PDF', 'Image', 'YouTube')),
  media_url TEXT DEFAULT '',
  study_material_url TEXT DEFAULT '',
  duration_minutes INT NOT NULL DEFAULT 15,
  position INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_lessons_course_pos ON public.course_lessons(course_id, position);

-- 4. Course Enrolments & Learning Progress
CREATE TABLE IF NOT EXISTS public.course_enrolments (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES public.user_profiles(id) ON DELETE CASCADE,
  course_id BIGINT NOT NULL REFERENCES public.courses(id) ON DELETE CASCADE,
  status TEXT NOT NULL DEFAULT 'enrolled' CHECK (status IN ('enrolled', 'completed')),
  enrolled_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  completed_at TIMESTAMPTZ,
  UNIQUE(user_id, course_id)
);

CREATE TABLE IF NOT EXISTS public.learning_progress (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES public.user_profiles(id) ON DELETE CASCADE,
  lesson_id BIGINT NOT NULL REFERENCES public.course_lessons(id) ON DELETE CASCADE,
  is_completed BOOLEAN NOT NULL DEFAULT FALSE,
  progress_percent INT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE(user_id, lesson_id)
);

-- 5. Quizzes, Questions, Examination Results & Certificates
CREATE TABLE IF NOT EXISTS public.quizzes (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  course_id BIGINT NOT NULL REFERENCES public.courses(id) ON DELETE CASCADE,
  chapter_id BIGINT REFERENCES public.course_chapters(id) ON DELETE SET NULL,
  title TEXT NOT NULL,
  passing_marks INT NOT NULL DEFAULT 60,
  duration_minutes INT NOT NULL DEFAULT 30,
  is_published BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS public.quiz_questions (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  quiz_id BIGINT NOT NULL REFERENCES public.quizzes(id) ON DELETE CASCADE,
  question_type TEXT NOT NULL CHECK (question_type IN ('MCQ', 'TRUE_FALSE', 'DESCRIPTIVE')),
  question_text TEXT NOT NULL,
  options JSONB DEFAULT '[]'::jsonb,
  correct_answer TEXT DEFAULT '',
  marks INT NOT NULL DEFAULT 1,
  position INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.examination_results (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  quiz_id BIGINT NOT NULL REFERENCES public.quizzes(id) ON DELETE CASCADE,
  user_id UUID NOT NULL REFERENCES public.user_profiles(id) ON DELETE CASCADE,
  answers JSONB NOT NULL DEFAULT '{}'::jsonb,
  score INT NOT NULL DEFAULT 0,
  passed BOOLEAN NOT NULL DEFAULT FALSE,
  evaluation_status TEXT NOT NULL DEFAULT 'pending' CHECK (evaluation_status IN ('pending', 'graded')),
  submitted_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.certificates (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES public.user_profiles(id) ON DELETE CASCADE,
  course_id BIGINT NOT NULL REFERENCES public.courses(id) ON DELETE CASCADE,
  certificate_number TEXT UNIQUE NOT NULL,
  certificate_url TEXT DEFAULT '',
  issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 6. Digital Library (Spiritual Books & Articles/Study Materials)
CREATE TABLE IF NOT EXISTS public.spiritual_books (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  title TEXT NOT NULL,
  author TEXT NOT NULL DEFAULT 'His Divine Grace A.C. Bhaktivedanta Swami Prabhupada',
  category TEXT NOT NULL DEFAULT 'Philosophy',
  subcategory TEXT DEFAULT '',
  description TEXT DEFAULT '',
  cover_url TEXT DEFAULT '',
  file_url TEXT DEFAULT '',
  audio_url TEXT DEFAULT '',
  allow_download BOOLEAN NOT NULL DEFAULT TRUE,
  is_published BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.articles_study_materials (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  title TEXT NOT NULL,
  category TEXT NOT NULL DEFAULT 'Study Notes',
  author TEXT DEFAULT '',
  content TEXT NOT NULL DEFAULT '',
  attachment_url TEXT DEFAULT '',
  is_published BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 7. Scripture Management (Bhagavad Gita & Srimad Bhagavatam)
CREATE TABLE IF NOT EXISTS public.scripture_verses (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  scripture_type TEXT NOT NULL CHECK (scripture_type IN ('Bhagavad Gita', 'Srimad Bhagavatam', 'Authorized Quote')),
  reference TEXT NOT NULL,
  sanskrit TEXT NOT NULL DEFAULT '',
  transliteration TEXT NOT NULL DEFAULT '',
  translation TEXT NOT NULL,
  purport TEXT NOT NULL DEFAULT '',
  language TEXT NOT NULL DEFAULT 'English',
  source_ref TEXT NOT NULL DEFAULT 'Bhaktivedanta Vedabase',
  is_verse_of_the_day BOOLEAN NOT NULL DEFAULT FALSE,
  scheduled_date DATE
);

CREATE INDEX IF NOT EXISTS idx_scriptures_votd ON public.scripture_verses(is_verse_of_the_day, scheduled_date);

-- 8. Daily Sadhana Records
CREATE TABLE IF NOT EXISTS public.sadhana_records (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES public.user_profiles(id) ON DELETE CASCADE,
  record_date DATE NOT NULL DEFAULT CURRENT_DATE,
  rounds_completed INT NOT NULL DEFAULT 0,
  target_rounds INT NOT NULL DEFAULT 16,
  mangala_arati BOOLEAN NOT NULL DEFAULT FALSE,
  gita_reading BOOLEAN NOT NULL DEFAULT FALSE,
  kirtan_hearing BOOLEAN NOT NULL DEFAULT FALSE,
  seva_offered BOOLEAN NOT NULL DEFAULT FALSE,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE(user_id, record_date)
);

CREATE INDEX IF NOT EXISTS idx_sadhana_user_date ON public.sadhana_records(user_id, record_date DESC);

-- 9. Spiritual Mentors & Counselling
CREATE TABLE IF NOT EXISTS public.spiritual_mentors (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID REFERENCES public.user_profiles(id) ON DELETE SET NULL,
  name TEXT NOT NULL,
  specialization TEXT DEFAULT '',
  bio TEXT DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS public.mentorship_assignments (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  devotee_id UUID NOT NULL REFERENCES public.user_profiles(id) ON DELETE CASCADE,
  mentor_id UUID NOT NULL REFERENCES public.spiritual_mentors(id) ON DELETE CASCADE,
  confidential_notes TEXT DEFAULT '',
  next_session_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 10. Events & Registrations
CREATE TABLE IF NOT EXISTS public.events (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  title TEXT NOT NULL,
  event_type TEXT NOT NULL DEFAULT 'Program' CHECK (event_type IN ('Festival', 'Ekadashi', 'Program')),
  event_date DATE NOT NULL,
  event_time TEXT NOT NULL DEFAULT '6:00 PM',
  location TEXT NOT NULL,
  description TEXT NOT NULL,
  poster_url TEXT DEFAULT '',
  registration_enabled BOOLEAN NOT NULL DEFAULT TRUE,
  is_published BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_events_date ON public.events(event_date, is_published);

CREATE TABLE IF NOT EXISTS public.event_registrations (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id BIGINT NOT NULL REFERENCES public.events(id) ON DELETE CASCADE,
  user_id UUID REFERENCES public.user_profiles(id) ON DELETE SET NULL,
  devotee_name TEXT NOT NULL,
  mobile_number TEXT NOT NULL,
  attended BOOLEAN NOT NULL DEFAULT FALSE,
  registered_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 11. Seva Management
CREATE TABLE IF NOT EXISTS public.seva_categories (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name TEXT UNIQUE NOT NULL,
  description TEXT DEFAULT ''
);

CREATE TABLE IF NOT EXISTS public.seva_assignments (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  category_id BIGINT REFERENCES public.seva_categories(id) ON DELETE SET NULL,
  user_id UUID REFERENCES public.user_profiles(id) ON DELETE SET NULL,
  title TEXT NOT NULL,
  schedule TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'assigned' CHECK (status IN ('assigned', 'completed', 'cancelled')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 12. Announcements, Notifications & Home Page
CREATE TABLE IF NOT EXISTS public.announcements (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  title TEXT NOT NULL,
  schedule TEXT DEFAULT '',
  location TEXT DEFAULT '',
  description TEXT NOT NULL,
  tag TEXT DEFAULT 'General',
  is_published BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.notifications (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  target_user_id UUID REFERENCES public.user_profiles(id) ON DELETE CASCADE,
  title TEXT NOT NULL,
  body TEXT NOT NULL,
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  scheduled_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.home_banners (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  title TEXT NOT NULL,
  subtitle TEXT NOT NULL DEFAULT '',
  arati_time TEXT DEFAULT '',
  image_url TEXT DEFAULT '',
  action_target TEXT DEFAULT 'LIVE_DARSHAN',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  position INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.home_sections (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  section_key TEXT UNIQUE NOT NULL,
  title TEXT NOT NULL,
  subtitle TEXT DEFAULT '',
  is_visible BOOLEAN NOT NULL DEFAULT TRUE,
  position INT NOT NULL DEFAULT 0
);

-- 13. Feedback, Application Settings & Audit Logs
CREATE TABLE IF NOT EXISTS public.user_feedback (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id UUID REFERENCES public.user_profiles(id) ON DELETE SET NULL,
  category TEXT NOT NULL DEFAULT 'Feedback',
  subject TEXT NOT NULL,
  message TEXT NOT NULL,
  admin_response TEXT DEFAULT '',
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'in_progress', 'resolved')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.application_settings (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.admin_activity_logs (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  admin_email TEXT NOT NULL,
  role_name TEXT NOT NULL,
  action TEXT NOT NULL,
  entity_type TEXT NOT NULL,
  entity_id TEXT NOT NULL,
  details TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON public.admin_activity_logs(created_at DESC);
