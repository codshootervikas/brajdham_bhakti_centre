from __future__ import annotations

import hashlib
import os
import secrets
import sqlite3
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Iterator

DB_PATH = (
    Path("/tmp/brajdham.db")
    if os.getenv("VERCEL")
    else Path(__file__).resolve().parent.parent / "brajdham.db"
)


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S")


def hash_password(password: str, salt: str | None = None) -> tuple[str, str]:
    if salt is None:
        salt = secrets.token_hex(16)
    digest = hashlib.pbkdf2_hmac(
        "sha256",
        password.encode("utf-8"),
        salt.encode("utf-8"),
        120_000,
    ).hex()
    return digest, salt


@contextmanager
def get_db() -> Iterator[sqlite3.Connection]:
    conn = sqlite3.connect(DB_PATH, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON;")
    try:
        yield conn
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def init_db() -> None:
    with get_db() as conn:
        conn.executescript(
            """
            CREATE TABLE IF NOT EXISTS admin_users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                email TEXT UNIQUE NOT NULL,
                full_name TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                salt TEXT NOT NULL,
                role TEXT NOT NULL,
                is_active INTEGER NOT NULL DEFAULT 1,
                created_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS admin_sessions (
                token TEXT PRIMARY KEY,
                admin_id INTEGER NOT NULL,
                created_at TEXT NOT NULL,
                FOREIGN KEY (admin_id) REFERENCES admin_users(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS audit_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                admin_email TEXT NOT NULL,
                role TEXT NOT NULL,
                action TEXT NOT NULL,
                entity_type TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                details TEXT NOT NULL,
                created_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS devotee_users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                full_name TEXT NOT NULL,
                mobile_number TEXT NOT NULL,
                spiritual_name TEXT DEFAULT '',
                city TEXT DEFAULT '',
                spiritual_journey TEXT DEFAULT 'New to spirituality',
                daily_japa_rounds TEXT DEFAULT '4 rounds',
                preferred_language TEXT DEFAULT 'English',
                status TEXT NOT NULL DEFAULT 'active',
                mentor_name TEXT DEFAULT '',
                sadhana_consent INTEGER NOT NULL DEFAULT 1,
                japa_rounds_today INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS courses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                category TEXT NOT NULL,
                level TEXT NOT NULL,
                access_type TEXT NOT NULL DEFAULT 'Free',
                status TEXT NOT NULL DEFAULT 'Published',
                description TEXT NOT NULL DEFAULT '',
                enrolments_count INTEGER NOT NULL DEFAULT 0,
                completions_count INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS course_lessons (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                course_id INTEGER NOT NULL,
                title TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                media_type TEXT NOT NULL DEFAULT 'Video',
                media_url TEXT NOT NULL DEFAULT '',
                duration_minutes INTEGER NOT NULL DEFAULT 15,
                position INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (course_id) REFERENCES courses(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS scriptures (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                scripture_type TEXT NOT NULL,
                reference TEXT NOT NULL,
                sanskrit TEXT NOT NULL,
                transliteration TEXT NOT NULL,
                translation TEXT NOT NULL,
                purport TEXT NOT NULL,
                language TEXT NOT NULL DEFAULT 'English',
                source_ref TEXT NOT NULL DEFAULT 'Bhaktivedanta Vedabase',
                is_verse_of_the_day INTEGER NOT NULL DEFAULT 0,
                scheduled_date TEXT NOT NULL DEFAULT ''
            );

            CREATE TABLE IF NOT EXISTS home_sections (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                section_key TEXT UNIQUE NOT NULL,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL DEFAULT '',
                is_visible INTEGER NOT NULL DEFAULT 1,
                position INTEGER NOT NULL DEFAULT 0
            );

            CREATE TABLE IF NOT EXISTS home_banners (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL,
                arati_time TEXT NOT NULL DEFAULT '',
                action_target TEXT NOT NULL DEFAULT 'LIVE_DARSHAN',
                is_active INTEGER NOT NULL DEFAULT 1,
                position INTEGER NOT NULL DEFAULT 0
            );

            CREATE TABLE IF NOT EXISTS events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                event_type TEXT NOT NULL,
                event_date TEXT NOT NULL,
                event_time TEXT NOT NULL,
                location TEXT NOT NULL,
                description TEXT NOT NULL,
                registration_enabled INTEGER NOT NULL DEFAULT 1,
                is_published INTEGER NOT NULL DEFAULT 1,
                created_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS event_registrations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_id INTEGER NOT NULL,
                devotee_name TEXT NOT NULL,
                mobile_number TEXT NOT NULL,
                attended INTEGER NOT NULL DEFAULT 0,
                registered_at TEXT NOT NULL,
                FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS app_settings (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS leaderboard_entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                year INTEGER NOT NULL DEFAULT 2026,
                devotee_name TEXT NOT NULL,
                total_score INTEGER NOT NULL DEFAULT 0,
                recorded_days INTEGER NOT NULL DEFAULT 0,
                total_days INTEGER NOT NULL DEFAULT 365,
                avatar_url TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS sadhana_progress_cards (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id TEXT NOT NULL,
                entry_date TEXT NOT NULL,
                get_up INTEGER NOT NULL,
                prev_sleep INTEGER NOT NULL,
                day_sleep INTEGER NOT NULL,
                taking_bath INTEGER NOT NULL,
                japa_attendance INTEGER NOT NULL,
                rounds_by_730 INTEGER NOT NULL,
                total_rounds INTEGER NOT NULL,
                completion_16_time INTEGER NOT NULL,
                book_reading INTEGER NOT NULL,
                lecture_hearing INTEGER NOT NULL,
                self_study INTEGER NOT NULL,
                same_day_filled INTEGER NOT NULL,
                ramayan_9pm INTEGER NOT NULL,
                total_score INTEGER NOT NULL,
                updated_at TEXT NOT NULL,
                UNIQUE(user_id, entry_date)
            );
            """
        )

        seed_initial_data(conn)


def seed_initial_data(conn: sqlite3.Connection) -> None:
    now = utc_now_iso()

    # 1. Seed Super Admin (no hardcoded password; authenticates via Supabase Auth)
    existing_admins = conn.execute("SELECT COUNT(*) FROM admin_users").fetchone()[0]
    if existing_admins == 0:
        conn.execute(
            """
            INSERT INTO admin_users (email, full_name, password_hash, salt, role, is_active, created_at)
            VALUES (?, ?, ?, ?, ?, 1, ?)
            """,
            ("vs0371223@gmail.com", "Vikas Singh", "", "", "Super Admin", now),
        )

    # 2. Seed Devotee Users
    if conn.execute("SELECT COUNT(*) FROM devotee_users").fetchone()[0] == 0:
        conn.executemany(
            """
            INSERT INTO devotee_users
            (full_name, mobile_number, spiritual_name, city, spiritual_journey, daily_japa_rounds, preferred_language, status, mentor_name, sadhana_consent, japa_rounds_today, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            [
                ("Vikas Sharma", "9876543210", "Vrindavan Das", "Vrindavan", "Practising devotee", "16 rounds", "Hindi (हिन्दी)", "active", "Govinda Prabhu", 1, 12, now),
                ("Ananya Verma", "9811223344", "Radha Priya Dasi", "Delhi", "Initiated devotee", "16 rounds", "English", "active", "Govinda Prabhu", 1, 16, now),
                ("Rohan Patel", "9898989898", "", "Ahmedabad", "Interested in Krishna consciousness", "4 rounds", "Gujarati (ગુજરાતી)", "active", "", 1, 4, now),
                ("Meera Nair", "9745012345", "", "Bengaluru", "New to spirituality", "1 – 2 rounds", "English", "inactive", "", 0, 0, now),
            ],
        )

    # 3. Seed Courses & Lessons
    if conn.execute("SELECT COUNT(*) FROM courses").fetchone()[0] == 0:
        cur = conn.cursor()
        cur.execute(
            """
            INSERT INTO courses (title, category, level, access_type, status, description, enrolments_count, completions_count, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                "Discover Yourself — Bhagavad Gita Foundations",
                "Bhagavad Gita",
                "Beginner",
                "Free",
                "Published",
                "A 6-week foundational course exploring the science of the soul, karma, and bhakti-yoga.",
                148,
                92,
                now,
            ),
        )
        c1 = cur.lastrowid
        cur.execute(
            """
            INSERT INTO courses (title, category, level, access_type, status, description, enrolments_count, completions_count, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                "Bhakti Shastri — Nectar of Devotion",
                "Vaishnava Philosophy",
                "Intermediate",
                "Enrolment",
                "Published",
                "Systematic study of Srila Rupa Goswami's Bhakti-rasamrta-sindhu as presented by Srila Prabhupada.",
                64,
                28,
                now,
            ),
        )
        c2 = cur.lastrowid

        cur.executemany(
            """
            INSERT INTO course_lessons (course_id, title, description, media_type, media_url, duration_minutes, position)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            [
                (c1, "Lesson 1: Who Am I? Spirit Soul vs Body", "Understanding Bhagavad Gita Chapter 2", "Video", "https://youtube.com/watch?v=example1", 24, 0),
                (c1, "Lesson 2: The Art of Mantra Meditation", "Practical guide to Hare Krishna Japa", "Audio", "https://cdn.brajdham.org/audio/japa.mp3", 18, 1),
                (c1, "Lesson 3: Karma, Reincarnation & Bhakti", "Transcending material conditioning", "PDF", "https://cdn.brajdham.org/notes/karma.pdf", 20, 2),
                (c2, "Module 1: Characteristics of Pure Devotional Service", "Six symptoms of bhakti", "Video", "https://youtube.com/watch?v=example2", 35, 0),
            ],
        )

    # 4. Seed Scriptures
    if conn.execute("SELECT COUNT(*) FROM scriptures").fetchone()[0] == 0:
        conn.executemany(
            """
            INSERT INTO scriptures (scripture_type, reference, sanskrit, transliteration, translation, purport, language, source_ref, is_verse_of_the_day, scheduled_date)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            [
                (
                    "Bhagavad Gita",
                    "Bhagavad Gita 9.26",
                    "पत्रं पुष्पं फलं तोयं यो मे भक्त्या प्रयच्छति ।\nतदहं भक्त्युपहृतमश्नामि प्रयतात्मनः ॥",
                    "patram puspam phalam toyam yo me bhaktya prayacchati\ntad aham bhakty-upahrtam asnami prayatatmanah",
                    "If one offers Me with love and devotion a leaf, a flower, a fruit or water, I will accept it.",
                    "Lord Krishna emphasizes that devotion (bhakti) is the only qualification required to please Him. Even the simplest offering made with a pure, loving heart is joyfully accepted.",
                    "English",
                    "Bhagavad Gita As It Is (1972 Macmillan)",
                    1,
                    "2026-12-18",
                ),
                (
                    "Bhagavad Gita",
                    "Bhagavad Gita 18.66",
                    "सर्वधर्मान्परित्यज्य मामेकं शरणं व्रज ।\nअहं त्वां सर्वपापेभ्यो मोक्षयिष्यामि मा शुचः ॥",
                    "sarva-dharman parityajya mam ekam saranam vraja\naham tvam sarva-papebhyo moksayisyami ma sucah",
                    "Abandon all varieties of religion and just surrender unto Me. I shall deliver you from all sinful reactions. Do not fear.",
                    "The ultimate instruction of the Bhagavad Gita is unconditional surrender unto Lord Sri Krishna.",
                    "English",
                    "Bhagavad Gita As It Is",
                    0,
                    "2026-12-19",
                ),
                (
                    "Srimad Bhagavatam",
                    "Srimad Bhagavatam 1.2.6",
                    "स वै पुंसां परो धर्मो यतो भक्तिरधोक्षजे ।\nअहैतुक्यप्रतिहता ययात्मा सुप्रसीदति ॥",
                    "sa vai pumsam paro dharmo yato bhaktir adhoksaje\nahaituky apratihata yayatma suprasidati",
                    "The supreme occupation for all humanity is that by which men can attain to loving devotional service unto the transcendent Lord.",
                    "Such devotional service must be unmotivated and uninterrupted to completely satisfy the self.",
                    "English",
                    "Srimad Bhagavatam Canto 1",
                    0,
                    "",
                ),
            ],
        )

    # 5. Seed Home Page Sections & Banners
    if conn.execute("SELECT COUNT(*) FROM home_sections").fetchone()[0] == 0:
        conn.executemany(
            """
            INSERT INTO home_sections (section_key, title, subtitle, is_visible, position)
            VALUES (?, ?, ?, ?, ?)
            """,
            [
                ("darshan_carousel", "Daily Darshan", "Live temple altar darshan", 1, 0),
                ("verse_of_the_day", "Verse of the Day", "Daily wisdom from Bhagavad Gita", 1, 1),
                ("quick_features", "Spiritual Features", "Scriptures, Japa, Kirtan & Seva", 1, 2),
                ("sadhana_tracker", "Daily Sadhana Tracker", "Track rounds & spiritual habits", 1, 3),
                ("festivals_ekadashi", "Festivals & Ekadashi", "Upcoming fasting & celebrations", 1, 4),
                ("announcements", "Temple Events & Announcements", "Programs & satsang updates", 1, 5),
            ],
        )

    if conn.execute("SELECT COUNT(*) FROM home_banners").fetchone()[0] == 0:
        conn.executemany(
            """
            INSERT INTO home_banners (title, subtitle, arati_time, action_target, is_active, position)
            VALUES (?, ?, ?, ?, 1, ?)
            """,
            [
                ("Shringar Arati Darshan", "Sri Sri Radha Krishna Mandir", "7:15 AM • Today", "LIVE_DARSHAN", 0),
                ("Mangala Arati Darshan", "Brajdham Bhakti Centre", "4:30 AM • Daily", "LIVE_DARSHAN", 1),
                ("Sandhya Gaura Arati", "Main Sanctum Hall", "7:00 PM • Evening", "LIVE_DARSHAN", 2),
            ],
        )

    # 6. Seed Events
    if conn.execute("SELECT COUNT(*) FROM events").fetchone()[0] == 0:
        cur = conn.cursor()
        cur.execute(
            """
            INSERT INTO events (title, event_type, event_date, event_time, location, description, registration_enabled, is_published, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 1, 1, ?)
            """,
            (
                "Mokshada Ekadashi & Gita Jayanti",
                "Ekadashi",
                "2026-12-20",
                "6:00 PM",
                "Main Temple Hall, Brajdham Bhakti Centre",
                "Observe Ekadashi fasting from grains and beans, chant extra rounds, and join the complete recitation of Bhagavad Gita.",
                now,
            ),
        )
        e1 = cur.lastrowid
        cur.execute(
            """
            INSERT INTO events (title, event_type, event_date, event_time, location, description, registration_enabled, is_published, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 1, 1, ?)
            """,
            (
                "Sunday Love Feast & Bhagavad Gita Class",
                "Program",
                "2026-12-27",
                "5:30 PM",
                "Main Temple Hall, Brajdham Bhakti Centre",
                "Ecstatic Harinam Sankirtan, Bhagavad Gita discourse, Sandhya Arati, and sanctified Krishna Prasadam.",
                now,
            ),
        )
        e2 = cur.lastrowid
        cur.executemany(
            """
            INSERT INTO event_registrations (event_id, devotee_name, mobile_number, attended, registered_at)
            VALUES (?, ?, ?, ?, ?)
            """,
            [
                (e1, "Vikas Sharma", "9876543210", 1, now),
                (e1, "Ananya Verma", "9811223344", 0, now),
                (e2, "Rohan Patel", "9898989898", 0, now),
            ],
        )

    # 7. Seed App Settings
    default_settings = {
        "app_name": "Brajdham Bhakti Centre",
        "daily_message": "Chant Hare Krishna and be happy! Always remember Krishna and never forget Him.",
        "primary_color": "#C75B12",
        "contact_email": "seva@brajdham.org",
        "contact_phone": "+91 98765 43210",
        "supported_languages": "English,Hindi,Bengali,Marathi,Gujarati,Tamil,Telugu,Kannada,Odia",
        "privacy_policy": "Brajdham Bhakti Centre respects devotee privacy and uses profile and sadhana data solely for spiritual guidance and temple seva.",
        "terms_conditions": "By using Brajdham Bhakti Centre, you agree to uphold respectful Vaishnava etiquette and community guidelines.",
        "maintenance_mode": "false",
        "app_version": "1.0.0",
        "feature_japa_enabled": "true",
        "feature_courses_enabled": "true",
        "feature_events_enabled": "true",
    }
    for k, v in default_settings.items():
        conn.execute(
            "INSERT OR IGNORE INTO app_settings (key, value) VALUES (?, ?)",
            (k, v),
        )

    # 8. Seed 2026 Annual Ranking Leaderboard (23 members)
    if conn.execute("SELECT COUNT(*) FROM leaderboard_entries WHERE year = 2026").fetchone()[0] == 0:
        conn.executemany(
            """
            INSERT INTO leaderboard_entries (year, devotee_name, total_score, recorded_days, total_days, avatar_url, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            [
                (2026, "HG Radha Mohan Prabhu", 25881, 354, 365, "/static/avatars/radha_mohan.jpg", now),
                (2026, "HG Mohini Radha Mataji", 25077, 324, 365, "/static/avatars/mohini_radha.jpg", now),
                (2026, "HG Hemangi Priya Mataji", 21617, 326, 365, "/static/avatars/hemangi_priya.jpg", now),
                (2026, "HG Prema Vinodini Mataji", 14895, 235, 365, "/static/avatars/prema_vinodini.jpg", now),
                (2026, "Jyoti", 14205, 355, 365, "", now),
                (2026, "Sangeeta", 6440, 110, 365, "", now),
                (2026, "HG Mayapur Lila Mataji", 6159, 146, 365, "", now),
                (2026, "Charu", 5881, 112, 365, "", now),
                (2026, "HG Divya Dham Prabhu", 4248, 99, 365, "", now),
                (2026, "Vikas", 3836, 49, 365, "", now),
                (2026, "Prashant", 2611, 71, 365, "", now),
                (2026, "HG Shivanand Prabhu", 2294, 35, 365, "", now),
                (2026, "HG Vraj Kishor Prabhu", 2123, 32, 365, "", now),
                (2026, "Mansi", 1635, 27, 365, "", now),
                (2026, "Pragya", 1410, 29, 365, "", now),
                (2026, "HG Nand Nandan Prabhu", 1366, 24, 365, "", now),
                (2026, "Kartik Sharma", 586, 13, 365, "", now),
                (2026, "Honey", 551, 8, 365, "", now),
                (2026, "Aarti", 482, 13, 365, "", now),
                (2026, "Sujata", 373, 7, 365, "", now),
                (2026, "Urvashi", 191, 3, 365, "", now),
                (2026, "Kavya Sharma", 78, 2, 365, "", now),
                (2026, "Nicoletta", 69, 1, 365, "", now),
            ],
        )
