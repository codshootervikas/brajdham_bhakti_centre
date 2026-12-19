-- ============================================================================
-- Brajdham Bhakti Centre - Seed Data (004_seed_data.sql)
-- ============================================================================

INSERT INTO public.admin_roles (role_name, permissions, description) VALUES
  ('Super Admin', '{"dashboard":["view"],"users":["view","create","edit","delete","export"],"courses":["view","create","edit","delete","publish"],"scriptures":["view","create","edit","delete","publish"],"home":["view","create","edit","delete","publish"],"events":["view","create","edit","delete","publish","export"],"settings":["view","edit"],"security":["view","create","edit","delete"]}'::jsonb, 'Full platform access'),
  ('Admin', '{"dashboard":["view"],"users":["view","create","edit","export"],"courses":["view","create","edit","publish"],"scriptures":["view","create","edit","publish"],"home":["view","create","edit","publish"],"events":["view","create","edit","publish","export"],"settings":["view","edit"],"security":["view"]}'::jsonb, 'Operational admin'),
  ('Content Manager', '{"dashboard":["view"],"courses":["view","create","edit","publish"],"scriptures":["view","create","edit","publish"],"home":["view","create","edit","publish"]}'::jsonb, 'Manages courses, scriptures & home layout'),
  ('Course Instructor', '{"dashboard":["view"],"courses":["view","create","edit"]}'::jsonb, 'Creates and updates course content'),
  ('Spiritual Mentor', '{"dashboard":["view"],"users":["view","edit"]}'::jsonb, 'Guides devotees and views consented sadhana'),
  ('Event Manager', '{"dashboard":["view"],"events":["view","create","edit","publish","export"]}'::jsonb, 'Manages festivals, Ekadashi & attendance'),
  ('Seva Coordinator', '{"dashboard":["view"],"events":["view","edit"],"users":["view"]}'::jsonb, 'Coordinates volunteer seva schedules')
ON CONFLICT (role_name) DO NOTHING;

INSERT INTO public.course_categories (name, description, position) VALUES
  ('Bhagavad Gita', 'Systematic study of Bhagavad Gita As It Is', 0),
  ('Vaishnava Philosophy', 'Nectar of Devotion, Isopanisad & Upadesamrta', 1)
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.scripture_verses (scripture_type, reference, sanskrit, transliteration, translation, purport, language, source_ref, is_verse_of_the_day, scheduled_date) VALUES
  ('Bhagavad Gita', 'Bhagavad Gita 9.26',
   E'पत्रं पुष्पं फलं तोयं यो मे भक्त्या प्रयच्छति ।\nतदहं भक्त्युपहृतमश्नामि प्रयतात्मनः ॥',
   E'patram puspam phalam toyam yo me bhaktya prayacchati\ntad aham bhakty-upahrtam asnami prayatatmanah',
   'If one offers Me with love and devotion a leaf, a flower, a fruit or water, I will accept it.',
   'Lord Krishna emphasizes that devotion (bhakti) is the only qualification required to please Him.',
   'English', 'Bhagavad Gita As It Is (1972 Macmillan)', TRUE, CURRENT_DATE)
ON CONFLICT DO NOTHING;

INSERT INTO public.home_sections (section_key, title, subtitle, is_visible, position) VALUES
  ('darshan_carousel', 'Daily Darshan', 'Live temple altar darshan', TRUE, 0),
  ('verse_of_the_day', 'Verse of the Day', 'Daily wisdom from Bhagavad Gita', TRUE, 1),
  ('quick_features', 'Spiritual Features', 'Scriptures, Japa, Kirtan & Seva', TRUE, 2),
  ('sadhana_tracker', 'Daily Sadhana Tracker', 'Track rounds & spiritual habits', TRUE, 3),
  ('festivals_ekadashi', 'Festivals & Ekadashi', 'Upcoming fasting & celebrations', TRUE, 4),
  ('announcements', 'Temple Events & Announcements', 'Programs & satsang updates', TRUE, 5)
ON CONFLICT (section_key) DO NOTHING;

INSERT INTO public.home_banners (title, subtitle, arati_time, action_target, is_active, position) VALUES
  ('Shringar Arati Darshan', 'Sri Sri Radha Krishna Mandir', '7:15 AM • Today', 'LIVE_DARSHAN', TRUE, 0),
  ('Mangala Arati Darshan', 'Brajdham Bhakti Centre', '4:30 AM • Daily', 'LIVE_DARSHAN', TRUE, 1),
  ('Sandhya Gaura Arati', 'Main Sanctum Hall', '7:00 PM • Evening', 'LIVE_DARSHAN', TRUE, 2)
ON CONFLICT DO NOTHING;

INSERT INTO public.events (title, event_type, event_date, event_time, location, description, registration_enabled, is_published) VALUES
  ('Mokshada Ekadashi & Gita Jayanti', 'Ekadashi', CURRENT_DATE + INTERVAL '2 days', '6:00 PM', 'Main Temple Hall, Brajdham Bhakti Centre', 'Observe Ekadashi fasting from grains and beans, chant extra rounds, and recite Bhagavad Gita.', TRUE, TRUE),
  ('Sunday Love Feast & Bhagavad Gita Class', 'Program', CURRENT_DATE + INTERVAL '7 days', '5:30 PM', 'Main Temple Hall, Brajdham Bhakti Centre', 'Ecstatic Harinam Sankirtan, Bhagavad Gita discourse, and sanctified Krishna Prasadam.', TRUE, TRUE)
ON CONFLICT DO NOTHING;

INSERT INTO public.application_settings (key, value) VALUES
  ('app_name', 'Brajdham Bhakti Centre'),
  ('daily_message', 'Chant Hare Krishna and be happy! Always remember Krishna and never forget Him.'),
  ('primary_color', '#C75B12'),
  ('contact_email', 'seva@brajdham.org'),
  ('contact_phone', '+91 98765 43210'),
  ('supported_languages', 'English,Hindi,Bengali,Marathi,Gujarati,Tamil,Telugu,Kannada,Odia'),
  ('maintenance_mode', 'false'),
  ('app_version', '1.0.0')
ON CONFLICT (key) DO NOTHING;
