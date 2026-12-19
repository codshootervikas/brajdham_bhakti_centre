# Brajdham Bhakti Centre — Supabase Setup Guide

## 1. Create a Single Supabase Project
1. Go to [Supabase Dashboard](https://supabase.com/dashboard) and create a new project (e.g., `brajdham-bhakti-centre`).
2. Note your **Project URL** (`SUPABASE_URL`), **Anon Public Key** (`SUPABASE_ANON_KEY`), and **Service Role Key** (`SUPABASE_SERVICE_ROLE_KEY`) from **Project Settings → API**.

## 2. Run SQL Migrations (Order Matters)
Open **SQL Editor** in your Supabase Dashboard and execute each file in order:
1. `supabase/migrations/001_initial_schema.sql` — Creates all tables, relationships, and performance indexes.
2. `supabase/migrations/002_rls_policies.sql` — Enables Row Level Security (RLS) and creates RBAC helper functions and policies.
3. `supabase/migrations/003_storage_buckets.sql` — Creates all 8 storage buckets (`profile-pictures`, `course-thumbnails`, `books-materials`, `banners-images`, `audio-lectures`, `video-files`, `event-posters`, `certificates`) with size limits and access policies.
4. `supabase/migrations/004_seed_data.sql` — Seeds the 7 RBAC roles, initial Verse of the Day, Home sections/banners, sample events, and application settings.

## 3. Create Your First Super Admin
1. In **Authentication → Users**, invite/create your admin user (e.g., `admin@brajdham.org`).
2. Copy their `UUID` and run in **SQL Editor**:
   ```sql
   INSERT INTO public.admin_users (auth_user_id, email, full_name, role_name)
   VALUES ('<PASTE_USER_UUID>', 'admin@brajdham.org', 'Super Admin', 'Super Admin');
   ```

## 4. Enable Email/Phone OTP & Realtime
- **Authentication → Providers:** Enable **Email** (with OTP & Password Reset) and **Phone** (configure Twilio/MessageBird for SMS OTP) and **Google** OAuth.
- **Database → Replication:** Enable Realtime on `home_banners`, `home_sections`, `scripture_verses`, `events`, and `announcements`.
- **Project Settings → Database → Backups:** Enable Daily Backups / Point-in-Time Recovery (PITR).

## 5. Configure Admin Backend (`admin-backend/.env`)
Copy `admin-backend/.env.example` to `admin-backend/.env`:
```env
SUPABASE_URL=https://YOUR_PROJECT_ID.supabase.co
SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_KEY
SUPABASE_SERVICE_ROLE_KEY=YOUR_SUPABASE_SERVICE_ROLE_KEY
```
> **Security:** Never place `SUPABASE_SERVICE_ROLE_KEY` in Android `gradle.properties` or browser JavaScript.

## 6. Configure Android Mobile App (`gradle.properties`)
Add to `gradle.properties` (or `local.properties` / CI secrets):
```properties
SUPABASE_URL=https://YOUR_PROJECT_ID.supabase.co
SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_KEY
```
Rebuild the Android app and launch `admin-backend`:
```powershell
cd admin-backend
.\.venv\Scripts\uvicorn.exe app.main:app --host 0.0.0.0 --port 8000 --reload
```
