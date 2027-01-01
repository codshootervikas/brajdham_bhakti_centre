-- ============================================================================
-- Brajdham Bhakti Centre - Daily Sadhana Progress Card (011)
-- 13 scored items x 5 marks max = 65 marks per day
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.sadhana_progress_cards (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  entry_date DATE NOT NULL,
  get_up SMALLINT NOT NULL CHECK (get_up BETWEEN 0 AND 5),
  prev_sleep SMALLINT NOT NULL CHECK (prev_sleep BETWEEN 0 AND 5),
  day_sleep SMALLINT NOT NULL CHECK (day_sleep BETWEEN 0 AND 5),
  taking_bath SMALLINT NOT NULL CHECK (taking_bath IN (0, 5)),
  japa_attendance SMALLINT NOT NULL CHECK (japa_attendance IN (0, 5)),
  rounds_by_730 SMALLINT NOT NULL CHECK (rounds_by_730 BETWEEN 0 AND 5),
  total_rounds SMALLINT NOT NULL CHECK (total_rounds BETWEEN 0 AND 5),
  completion_16_time SMALLINT NOT NULL CHECK (completion_16_time BETWEEN 0 AND 5),
  book_reading SMALLINT NOT NULL CHECK (book_reading BETWEEN 0 AND 5),
  lecture_hearing SMALLINT NOT NULL CHECK (lecture_hearing BETWEEN 0 AND 5),
  self_study SMALLINT NOT NULL CHECK (self_study BETWEEN 0 AND 5),
  same_day_filled SMALLINT NOT NULL CHECK (same_day_filled IN (0, 5)),
  ramayan_9pm SMALLINT NOT NULL CHECK (ramayan_9pm IN (0, 5)),
  total_score SMALLINT GENERATED ALWAYS AS (
    get_up + prev_sleep + day_sleep + taking_bath + japa_attendance +
    rounds_by_730 + total_rounds + completion_16_time + book_reading +
    lecture_hearing + self_study + same_day_filled + ramayan_9pm
  ) STORED,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (user_id, entry_date)
);

CREATE INDEX IF NOT EXISTS idx_sadhana_cards_user_date
  ON public.sadhana_progress_cards (user_id, entry_date DESC);

ALTER TABLE public.sadhana_progress_cards ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users read own sadhana cards" ON public.sadhana_progress_cards;
CREATE POLICY "Users read own sadhana cards"
  ON public.sadhana_progress_cards
  FOR SELECT
  USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users upsert own sadhana cards" ON public.sadhana_progress_cards;
CREATE POLICY "Users upsert own sadhana cards"
  ON public.sadhana_progress_cards
  FOR INSERT
  WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users update own sadhana cards" ON public.sadhana_progress_cards;
CREATE POLICY "Users update own sadhana cards"
  ON public.sadhana_progress_cards
  FOR UPDATE
  USING (auth.uid() = user_id)
  WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Admins read all sadhana cards" ON public.sadhana_progress_cards;
CREATE POLICY "Admins read all sadhana cards"
  ON public.sadhana_progress_cards
  FOR SELECT
  USING (
    EXISTS (
      SELECT 1 FROM public.admin_users
      WHERE auth_user_id = auth.uid() AND is_active = TRUE
    )
  );
