-- ============================================================================
-- Brajdham Bhakti Centre - Supabase Storage Buckets (003_storage_buckets.sql)
-- ============================================================================

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
  ('profile-pictures', 'profile-pictures', TRUE, 2097152, ARRAY['image/jpeg', 'image/png', 'image/webp']),
  ('course-thumbnails', 'course-thumbnails', TRUE, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp']),
  ('books-materials', 'books-materials', FALSE, 52428800, ARRAY['application/pdf', 'application/epub+zip']),
  ('banners-images', 'banners-images', TRUE, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp']),
  ('audio-lectures', 'audio-lectures', FALSE, 104857600, ARRAY['audio/mpeg', 'audio/mp4', 'audio/aac', 'audio/wav']),
  ('video-files', 'video-files', FALSE, 524288000, ARRAY['video/mp4', 'video/webm']),
  ('event-posters', 'event-posters', TRUE, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp']),
  ('certificates', 'certificates', FALSE, 10485760, ARRAY['application/pdf', 'image/png'])
ON CONFLICT (id) DO NOTHING;

-- Profile pictures: public read, users manage their own folder (<user_id>/avatar.jpg)
CREATE POLICY "Public read profile pictures" ON storage.objects
  FOR SELECT USING (bucket_id = 'profile-pictures');
CREATE POLICY "Users upload own profile picture" ON storage.objects
  FOR INSERT WITH CHECK (
    bucket_id = 'profile-pictures'
    AND auth.role() = 'authenticated'
    AND auth.uid()::text = (storage.foldername(name))[1]
  );
CREATE POLICY "Users update own profile picture" ON storage.objects
  FOR UPDATE USING (
    bucket_id = 'profile-pictures'
    AND auth.uid()::text = (storage.foldername(name))[1]
  );

-- Public media buckets (course-thumbnails, banners-images, event-posters): public read, admin write
CREATE POLICY "Public read public media" ON storage.objects
  FOR SELECT USING (bucket_id IN ('course-thumbnails', 'banners-images', 'event-posters'));
CREATE POLICY "Admins manage public media" ON storage.objects
  FOR ALL USING (
    bucket_id IN ('course-thumbnails', 'banners-images', 'event-posters')
    AND public.is_admin()
  );

-- Authenticated library & media buckets (books-materials, audio-lectures, video-files)
CREATE POLICY "Authenticated read study media" ON storage.objects
  FOR SELECT USING (
    bucket_id IN ('books-materials', 'audio-lectures', 'video-files')
    AND auth.role() = 'authenticated'
  );
CREATE POLICY "Admins manage study media" ON storage.objects
  FOR ALL USING (
    bucket_id IN ('books-materials', 'audio-lectures', 'video-files')
    AND public.is_admin()
  );

-- Certificates: user reads own folder (<user_id>/cert.pdf), admins issue/manage
CREATE POLICY "Users read own certificates" ON storage.objects
  FOR SELECT USING (
    bucket_id = 'certificates'
    AND (auth.uid()::text = (storage.foldername(name))[1] OR public.is_admin())
  );
CREATE POLICY "Admins manage certificates" ON storage.objects
  FOR ALL USING (bucket_id = 'certificates' AND public.is_admin());
