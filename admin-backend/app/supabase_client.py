from __future__ import annotations

import os
from functools import lru_cache
from pathlib import Path
from typing import Any

from dotenv import load_dotenv

ENV_PATH = Path(__file__).resolve().parent.parent / ".env"
load_dotenv(ENV_PATH)


def is_supabase_configured() -> bool:
    url = os.getenv("SUPABASE_URL", "").strip()
    service_key = os.getenv("SUPABASE_SERVICE_ROLE_KEY", "").strip()
    return (
        bool(url)
        and bool(service_key)
        and "YOUR_PROJECT_ID" not in url
        and "YOUR_SUPABASE_SERVICE_ROLE_KEY" not in service_key
    )


@lru_cache(maxsize=1)
def get_supabase_admin():
    """Returns a privileged Supabase client using the Service Role key (backend only)."""
    if not is_supabase_configured():
        return None
    from supabase import create_client

    return create_client(
        os.environ["SUPABASE_URL"].strip(),
        os.environ["SUPABASE_SERVICE_ROLE_KEY"].strip(),
    )


def create_supabase_auth_client():
    """Returns a fresh uncached Supabase client with implicit flow for stateless Vercel recovery/auth calls."""
    if not is_supabase_configured():
        return None
    from supabase import ClientOptions, create_client

    url = os.environ["SUPABASE_URL"].strip()
    key = os.getenv("SUPABASE_ANON_KEY", "").strip() or os.environ["SUPABASE_SERVICE_ROLE_KEY"].strip()
    return create_client(url, key, options=ClientOptions(flow_type="implicit"))


def _safe_query(fn, default):
    try:
        res = fn()
        return res if res is not None else default
    except Exception:
        return default


def fetch_supabase_mobile_sync() -> dict[str, Any] | None:
    client = get_supabase_admin()
    if client is None:
        return None

    settings_rows = _safe_query(
        lambda: client.table("application_settings").select("key,value").execute().data,
        [],
    )
    settings = {row["key"]: row["value"] for row in settings_rows}

    sections = _safe_query(
        lambda: (
            client.table("home_sections")
            .select("section_key,title,subtitle,is_visible,position")
            .eq("is_visible", True)
            .order("position")
            .execute()
            .data
        ),
        [],
    )
    banners = _safe_query(
        lambda: (
            client.table("home_banners")
            .select("id,title,subtitle,arati_time,image_url,action_target")
            .eq("is_active", True)
            .order("position")
            .execute()
            .data
        ),
        [],
    )
    scriptures = _safe_query(
        lambda: (
            client.table("scripture_verses")
            .select("id,scripture_type,reference,sanskrit,transliteration,translation,purport,language,is_verse_of_the_day")
            .order("is_verse_of_the_day", desc=True)
            .order("id", desc=True)
            .execute()
            .data
        ),
        [],
    )
    votd = next((s for s in scriptures if s.get("is_verse_of_the_day")), scriptures[0] if scriptures else None)

    courses = _safe_query(
        lambda: (
            client.table("courses")
            .select("id,title,level,access_type,description,thumbnail_url,category_id")
            .eq("status", "Published")
            .order("id", desc=True)
            .execute()
            .data
        ),
        [],
    )
    if courses:
        course_ids = [c["id"] for c in courses]
        lessons = _safe_query(
            lambda: (
                client.table("course_lessons")
                .select("id,course_id,title,description,media_type,media_url,study_material_url,duration_minutes,position")
                .in_("course_id", course_ids)
                .order("position")
                .execute()
                .data
            ),
            [],
        )
        lessons_by_course: dict[int, list[dict[str, Any]]] = {}
        for lesson in lessons:
            lessons_by_course.setdefault(lesson["course_id"], []).append(lesson)
        for c in courses:
            c["lessons"] = lessons_by_course.get(c["id"], [])

    events = _safe_query(
        lambda: (
            client.table("events")
            .select("id,title,event_type,event_date,event_time,location,description,poster_url,registration_enabled")
            .eq("is_published", True)
            .order("event_date")
            .execute()
            .data
        ),
        [],
    )
    announcements = _safe_query(
        lambda: (
            client.table("announcements")
            .select("id,title,schedule,location,description,tag")
            .eq("is_published", True)
            .order("id", desc=True)
            .execute()
            .data
        ),
        [],
    )
    books = _safe_query(
        lambda: (
            client.table("spiritual_books")
            .select("id,title,author,category,description,cover_url,file_url")
            .eq("is_published", True)
            .order("id", desc=True)
            .execute()
            .data
        ),
        [],
    )
    leaderboard = _safe_query(
        lambda: (
            client.table("leaderboard_entries")
            .select("id,year,devotee_name,total_score,recorded_days,total_days,annual_percentage,avatar_url")
            .eq("year", 2026)
            .order("total_score", desc=True)
            .execute()
            .data
        ),
        [],
    )

    return {
        "source": "supabase",
        "app_settings": settings,
        "home_sections": sections,
        "banners": banners,
        "verse_of_the_day": votd,
        "scriptures": scriptures,
        "courses": courses,
        "events": events,
        "announcements": announcements,
        "books": books,
        "leaderboard": leaderboard,
    }


def upload_to_supabase_storage(
    bucket: str,
    file_path: str,
    content: bytes,
    content_type: str,
) -> str | None:
    client = get_supabase_admin()
    if client is None:
        return None
    client.storage.from_(bucket).upload(
        path=file_path,
        file=content,
        file_options={"content-type": content_type, "upsert": "true"},
    )
    return client.storage.from_(bucket).get_public_url(file_path)


def delete_supabase_user_by_jwt(user_jwt: str) -> bool:
    client = get_supabase_admin()
    if client is None:
        return False
    auth_sb = create_supabase_auth_client()
    if auth_sb is None:
        return False
    user_resp = auth_sb.auth.get_user(user_jwt)
    if not user_resp or not user_resp.user:
        return False
    uid = user_resp.user.id
    for table_name, col_name in [("sadhana_progress_cards", "user_id"), ("user_profiles", "id")]:
        try:
            client.table(table_name).delete().eq(col_name, uid).execute()
        except Exception:
            pass
    client.auth.admin.delete_user(uid)
    return True
