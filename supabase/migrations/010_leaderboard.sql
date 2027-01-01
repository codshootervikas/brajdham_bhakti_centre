-- ============================================================================
-- Brajdham Bhakti Centre - 2026 Annual Ranking Leaderboard (010)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.leaderboard_entries (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  year INTEGER NOT NULL DEFAULT 2026,
  devotee_name TEXT NOT NULL,
  total_score INTEGER NOT NULL DEFAULT 0,
  recorded_days INTEGER NOT NULL DEFAULT 0,
  total_days INTEGER NOT NULL DEFAULT 365,
  annual_percentage NUMERIC(5,2) GENERATED ALWAYS AS (
    ROUND((total_score::NUMERIC / GREATEST(total_days, 1)) , 2)
  ) STORED,
  avatar_url TEXT DEFAULT '',
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_leaderboard_year_name
  ON public.leaderboard_entries (year, LOWER(devotee_name));

CREATE INDEX IF NOT EXISTS idx_leaderboard_year_score
  ON public.leaderboard_entries (year, total_score DESC);

ALTER TABLE public.leaderboard_entries ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Public can view leaderboard" ON public.leaderboard_entries;
CREATE POLICY "Public can view leaderboard"
  ON public.leaderboard_entries
  FOR SELECT
  USING (TRUE);

DROP POLICY IF EXISTS "Admins manage leaderboard" ON public.leaderboard_entries;
CREATE POLICY "Admins manage leaderboard"
  ON public.leaderboard_entries
  FOR ALL
  USING (
    EXISTS (
      SELECT 1 FROM public.admin_users
      WHERE auth_user_id = auth.uid() AND is_active = TRUE
    )
  )
  WITH CHECK (
    EXISTS (
      SELECT 1 FROM public.admin_users
      WHERE auth_user_id = auth.uid() AND is_active = TRUE
    )
  );

-- Seed all 23 devotees from the published 2026 Annual Ranking
INSERT INTO public.leaderboard_entries (year, devotee_name, total_score, recorded_days, total_days, avatar_url) VALUES
  (2026, 'HG Radha Mohan Prabhu', 25881, 354, 365, '/static/avatars/radha_mohan.jpg'),
  (2026, 'HG Mohini Radha Mataji', 25077, 324, 365, '/static/avatars/mohini_radha.jpg'),
  (2026, 'HG Hemangi Priya Mataji', 21617, 326, 365, '/static/avatars/hemangi_priya.jpg'),
  (2026, 'HG Prema Vinodini Mataji', 14895, 235, 365, '/static/avatars/prema_vinodini.jpg'),
  (2026, 'Jyoti', 14205, 355, 365, ''),
  (2026, 'Sangeeta', 6440, 110, 365, ''),
  (2026, 'HG Mayapur Lila Mataji', 6159, 146, 365, ''),
  (2026, 'Charu', 5881, 112, 365, ''),
  (2026, 'HG Divya Dham Prabhu', 4248, 99, 365, ''),
  (2026, 'Vikas', 3836, 49, 365, ''),
  (2026, 'Prashant', 2611, 71, 365, ''),
  (2026, 'HG Shivanand Prabhu', 2294, 35, 365, ''),
  (2026, 'HG Vraj Kishor Prabhu', 2123, 32, 365, ''),
  (2026, 'Mansi', 1635, 27, 365, ''),
  (2026, 'Pragya', 1410, 29, 365, ''),
  (2026, 'HG Nand Nandan Prabhu', 1366, 24, 365, ''),
  (2026, 'Kartik Sharma', 586, 13, 365, ''),
  (2026, 'Honey', 551, 8, 365, ''),
  (2026, 'Aarti', 482, 13, 365, ''),
  (2026, 'Sujata', 373, 7, 365, ''),
  (2026, 'Urvashi', 191, 3, 365, ''),
  (2026, 'Kavya Sharma', 78, 2, 365, ''),
  (2026, 'Nicoletta', 69, 1, 365, '')
ON CONFLICT (year, LOWER(devotee_name)) DO UPDATE
SET total_score = EXCLUDED.total_score,
    recorded_days = EXCLUDED.recorded_days,
    total_days = EXCLUDED.total_days,
    avatar_url = CASE WHEN EXCLUDED.avatar_url <> '' THEN EXCLUDED.avatar_url ELSE public.leaderboard_entries.avatar_url END,
    updated_at = NOW();
