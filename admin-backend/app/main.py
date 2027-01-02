from __future__ import annotations

import csv
import io
from pathlib import Path
from typing import Any

import qrcode
from fastapi import Depends, FastAPI, File, Form, Header, HTTPException, Query, Request, Response, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, StreamingResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel

from .auth import (
    ALL_ROLES,
    ROLE_PERMISSIONS,
    _lookup_supabase_admin,
    create_admin_session,
    get_current_admin,
    hash_password,
    log_audit,
    permissions_for_role,
    require_permission,
    verify_password,
)
from .database import get_db, init_db, utc_now_iso
from .supabase_client import (
    create_supabase_auth_client,
    delete_supabase_user_by_jwt,
    fetch_supabase_mobile_sync,
    get_supabase_admin,
    is_supabase_configured,
    upload_to_supabase_storage,
)

app = FastAPI(
    title="Brajdham Bhakti Centre Admin API",
    version="1.0.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

STATIC_DIR = Path(__file__).resolve().parent.parent / "static"


@app.on_event("startup")
def on_startup() -> None:
    init_db()


# ---------- Pydantic Schemas ----------

class LoginRequest(BaseModel):
    email: str
    password: str


class RefreshRequest(BaseModel):
    refresh_token: str


class ForgotPasswordRequest(BaseModel):
    email: str
    redirect_to: str = ""


class ResetPasswordRequest(BaseModel):
    access_token: str
    new_password: str


class AdminProfileUpdateRequest(BaseModel):
    full_name: str
    avatar_url: str = ""


class ChangePasswordRequest(BaseModel):
    old_password: str
    new_password: str
    confirm_password: str


class CreateAdminAccountRequest(BaseModel):
    email: str
    full_name: str
    role: str
    redirect_to: str = ""


class UpdateAdminAccountRequest(BaseModel):
    full_name: str | None = None
    role: str | None = None
    is_active: bool | None = None


class DevoteeUserPayload(BaseModel):
    full_name: str
    mobile_number: str
    spiritual_name: str = ""
    city: str = ""
    spiritual_journey: str = "New to spirituality"
    daily_japa_rounds: str = "4 rounds"
    preferred_language: str = "English"
    status: str = "active"
    mentor_name: str = ""
    sadhana_consent: bool = True


class StatusUpdatePayload(BaseModel):
    status: str


class CoursePayload(BaseModel):
    title: str
    category: str
    level: str = "Beginner"
    access_type: str = "Free"
    status: str = "Published"
    description: str = ""


class LessonPayload(BaseModel):
    title: str
    description: str = ""
    media_type: str = "Video"
    media_url: str = ""
    duration_minutes: int = 15


class ReorderIdsPayload(BaseModel):
    ordered_ids: list[int]


class ScripturePayload(BaseModel):
    scripture_type: str
    reference: str
    sanskrit: str
    transliteration: str
    translation: str
    purport: str
    language: str = "English"
    source_ref: str = "Bhaktivedanta Vedabase"
    is_verse_of_the_day: bool = False
    scheduled_date: str = ""


class HomeSectionItem(BaseModel):
    id: int
    is_visible: bool
    position: int


class HomeSectionsUpdatePayload(BaseModel):
    sections: list[HomeSectionItem]
    daily_message: str | None = None


class BannerPayload(BaseModel):
    title: str
    subtitle: str
    arati_time: str = ""
    action_target: str = "LIVE_DARSHAN"
    is_active: bool = True


class EventPayload(BaseModel):
    title: str
    event_type: str = "Program"
    event_date: str
    event_time: str
    location: str
    description: str
    registration_enabled: bool = True
    is_published: bool = True


class AttendancePayload(BaseModel):
    attended: bool


class MobileEventRegisterPayload(BaseModel):
    devotee_name: str
    mobile_number: str


class MobileLoginPayload(BaseModel):
    mobile_number: str
    password: str


class MobileCheckPayload(BaseModel):
    mobile_number: str
    exclude_user_id: str = ""


class SettingsUpdatePayload(BaseModel):
    settings: dict[str, str]


class WebRegisterRequest(BaseModel):
    full_name: str
    email: str
    mobile_number: str
    password: str
    confirm_password: str = ""
    city: str = ""
    spiritual_name: str = ""
    spiritual_journey: str = "New to spirituality"
    daily_japa_rounds: str = "4 rounds"
    preferred_language: str = "English"


class WebLoginRequest(BaseModel):
    identifier: str
    password: str


class WebDeleteAccountRequest(BaseModel):
    password: str


class WebProfileUpdateRequest(BaseModel):
    full_name: str
    mobile_number: str = ""
    city: str = ""
    spiritual_name: str = ""
    spiritual_journey: str = "New to spirituality"
    daily_japa_rounds: str = "4 rounds"
    preferred_language: str = "English"


class LeaderboardEntryPayload(BaseModel):
    year: int = 2026
    devotee_name: str
    total_score: int
    recorded_days: int
    total_days: int = 365
    avatar_url: str = ""


class SadhanaProgressCardPayload(BaseModel):
    entry_date: str
    get_up: int
    prev_sleep: int
    day_sleep: int
    taking_bath: int
    japa_attendance: int
    rounds_by_730: int
    total_rounds: int
    completion_16_time: int
    book_reading: int
    lecture_hearing: int
    self_study: int
    same_day_filled: int
    ramayan_9pm: int


# ---------- Admin Auth & RBAC ----------

def _ensure_supabase_auth_admin(sb: Any, email: str, full_name: str) -> str | None:
    """Ensures a Supabase Auth user exists for an authorized admin email and links auth_user_id."""
    try:
        created = sb.auth.admin.create_user(
            {
                "email": email,
                "email_confirm": True,
                "user_metadata": {"full_name": full_name},
            }
        )
        uid = created.user.id if created and created.user else None
        if uid:
            sb.table("admin_users").update({"auth_user_id": uid}).ilike("email", email).execute()
        return uid
    except Exception:
        # Likely already exists in auth.users; try to locate via list_users
        try:
            page = 1
            while page <= 5:
                users_resp = sb.auth.admin.list_users(page=page, per_page=100)
                users_list = getattr(users_resp, "users", users_resp) or []
                for u in users_list:
                    if (getattr(u, "email", "") or "").strip().lower() == email.strip().lower():
                        uid = getattr(u, "id", None)
                        if uid:
                            sb.table("admin_users").update({"auth_user_id": uid}).ilike("email", email).execute()
                        return uid
                if len(users_list) < 100:
                    break
                page += 1
        except Exception:
            pass
    return None


@app.post("/api/admin/login")
def admin_login(payload: LoginRequest) -> dict[str, Any]:
    email = payload.email.strip().lower()
    if not email or not payload.password:
        raise HTTPException(status_code=400, detail="Email and password are required")

    if is_supabase_configured():
        sb = get_supabase_admin()
        auth_sb = create_supabase_auth_client()
        if sb is None or auth_sb is None:
            raise HTTPException(status_code=500, detail="Supabase client is not initialized")
        try:
            res = auth_sb.auth.sign_in_with_password({"email": email, "password": payload.password})
        except Exception as exc:
            err_msg = str(exc)
            if "Invalid login credentials" in err_msg or "invalid_credentials" in err_msg:
                raise HTTPException(
                    status_code=401,
                    detail="Invalid email or password. If you are setting up your account for the first time, use 'Forgot / Set Password'.",
                )
            raise HTTPException(status_code=401, detail=f"Authentication failed: {err_msg}")

        if not res or not res.user or not res.session:
            raise HTTPException(status_code=401, detail="Invalid email or password")

        admin = _lookup_supabase_admin(res.user.id, res.user.email or email)
        if not admin:
            raise HTTPException(status_code=403, detail="This account is not authorized to access the Admin Panel")
        if not admin.get("is_active", True):
            raise HTTPException(status_code=403, detail="Your administrator account is currently suspended")

        log_audit(admin["email"], admin["role"], "LOGIN", "admin_session", str(admin["id"]), "Admin logged in via Supabase Auth")
        return {
            "token": res.session.access_token,
            "refresh_token": res.session.refresh_token,
            "expires_in": getattr(res.session, "expires_in", 3600),
            "admin": admin,
            "permissions": permissions_for_role(admin["role"]),
        }

    with get_db() as conn:
        row = conn.execute(
            "SELECT * FROM admin_users WHERE lower(email) = lower(?)",
            (email,),
        ).fetchone()
    if row is None or not row["is_active"]:
        raise HTTPException(status_code=401, detail="Invalid email or inactive admin account")
    if not row["password_hash"] or not verify_password(payload.password, row["password_hash"], row["salt"]):
        raise HTTPException(status_code=401, detail="Invalid password")

    token = create_admin_session(row["id"])
    log_audit(row["email"], row["role"], "LOGIN", "admin_session", str(row["id"]), "Admin logged in")
    return {
        "token": token,
        "refresh_token": "",
        "expires_in": 86400,
        "admin": {
            "id": row["id"],
            "email": row["email"],
            "full_name": row["full_name"],
            "role": row["role"],
            "avatar_url": "",
        },
        "permissions": permissions_for_role(row["role"]),
    }


@app.post("/api/admin/refresh")
def admin_refresh(payload: RefreshRequest) -> dict[str, Any]:
    if not payload.refresh_token.strip():
        raise HTTPException(status_code=400, detail="Refresh token is required")
    if not is_supabase_configured():
        raise HTTPException(status_code=401, detail="Session refresh requires Supabase Auth")
    auth_sb = create_supabase_auth_client()
    if auth_sb is None:
        raise HTTPException(status_code=500, detail="Supabase client is not initialized")
    try:
        res = auth_sb.auth.refresh_session(payload.refresh_token.strip())
    except Exception:
        raise HTTPException(status_code=401, detail="Session expired. Please sign in again.")
    if not res or not res.user or not res.session:
        raise HTTPException(status_code=401, detail="Session expired. Please sign in again.")
    admin = _lookup_supabase_admin(res.user.id, res.user.email or "")
    if not admin or not admin.get("is_active", True):
        raise HTTPException(status_code=403, detail="Admin account is inactive or unauthorized")
    return {
        "token": res.session.access_token,
        "refresh_token": res.session.refresh_token,
        "expires_in": getattr(res.session, "expires_in", 3600),
        "admin": admin,
        "permissions": permissions_for_role(admin["role"]),
    }


@app.post("/api/admin/forgot-password")
def admin_forgot_password(payload: ForgotPasswordRequest, request: Request) -> dict[str, str]:
    email = payload.email.strip().lower()
    if not email:
        raise HTTPException(status_code=400, detail="Email address is required")
    generic_msg = "If an active administrator account exists for this email, a password setup/reset link has been sent."

    if not is_supabase_configured():
        return {"status": "ok", "message": generic_msg}

    sb = get_supabase_admin()
    auth_sb = create_supabase_auth_client()
    if sb is None or auth_sb is None:
        raise HTTPException(status_code=500, detail="Supabase client is not initialized")

    try:
        rows = (
            sb.table("admin_users")
            .select("id,email,full_name,role_name,is_active,auth_user_id")
            .ilike("email", email)
            .limit(1)
            .execute()
            .data
            or []
        )
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Failed to query admin_users: {exc}")

    if not rows or not rows[0].get("is_active", False):
        return {"status": "ok", "message": generic_msg}

    admin_row = rows[0]
    if not admin_row.get("auth_user_id"):
        _ensure_supabase_auth_admin(sb, admin_row["email"], admin_row.get("full_name") or "Administrator")

    redirect_url = payload.redirect_to.strip()
    if not redirect_url or "localhost" in redirect_url or "127.0.0.1" in redirect_url:
        base = str(request.base_url).rstrip("/")
        if not base or "localhost" in base or "127.0.0.1" in base:
            base = "https://brajdhambhakticentre.vercel.app"
        redirect_url = base + "/admin"

    try:
        auth_sb.auth.reset_password_for_email(admin_row["email"], {"redirect_to": redirect_url})
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Could not send reset link: {exc}")

    log_audit(admin_row["email"], admin_row.get("role_name", "Admin"), "PASSWORD_RESET_REQUEST", "admin_users", str(admin_row["id"]), "Password reset/setup link sent")
    return {"status": "ok", "message": generic_msg}


@app.post("/api/admin/reset-password")
def admin_reset_password(payload: ResetPasswordRequest) -> dict[str, str]:
    if len(payload.new_password) < 8:
        raise HTTPException(status_code=400, detail="New password must be at least 8 characters long")
    if not payload.access_token.strip():
        raise HTTPException(status_code=400, detail="Invalid or expired recovery token")
    if not is_supabase_configured():
        raise HTTPException(status_code=400, detail="Password recovery requires Supabase Auth")

    sb = get_supabase_admin()
    if sb is None:
        raise HTTPException(status_code=500, detail="Supabase client is not initialized")

    try:
        user_res = sb.auth.get_user(payload.access_token.strip())
    except Exception:
        raise HTTPException(status_code=401, detail="Recovery link is invalid or has expired. Please request a new one.")

    user = getattr(user_res, "user", None)
    if not user:
        raise HTTPException(status_code=401, detail="Recovery link is invalid or has expired")

    admin = _lookup_supabase_admin(user.id, user.email or "")
    if not admin or not admin.get("is_active", True):
        raise HTTPException(status_code=403, detail="This account is not an active administrator")

    try:
        sb.auth.admin.update_user_by_id(user.id, {"password": payload.new_password})
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Failed to update password: {exc}")

    log_audit(admin["email"], admin["role"], "PASSWORD_RESET_COMPLETE", "admin_users", str(admin["id"]), "Admin password updated via email recovery link")
    return {"status": "password_updated", "message": "Password updated successfully. You can now sign in."}


@app.post("/api/admin/logout")
def admin_logout(admin: dict = Depends(get_current_admin)) -> dict[str, str]:
    log_audit(admin["email"], admin["role"], "LOGOUT", "admin_session", str(admin["id"]), "Admin signed out")
    return {"status": "logged_out"}


@app.get("/api/admin/me")
def admin_me(admin: dict = Depends(get_current_admin)) -> dict[str, Any]:
    return {"admin": admin, "permissions": permissions_for_role(admin["role"])}


@app.put("/api/admin/profile")
def update_admin_profile(payload: AdminProfileUpdateRequest, admin: dict = Depends(get_current_admin)) -> dict[str, Any]:
    full_name = payload.full_name.strip()
    if len(full_name) < 2:
        raise HTTPException(status_code=400, detail="Full name must be at least 2 characters")
    avatar_url = payload.avatar_url.strip()

    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("admin_users").update(
                {"full_name": full_name, "avatar_url": avatar_url}
            ).eq("id", admin["id"]).execute()
            if admin.get("auth_user_id"):
                try:
                    sb.auth.admin.update_user_by_id(
                        admin["auth_user_id"],
                        {"user_metadata": {"full_name": full_name, "avatar_url": avatar_url}},
                    )
                except Exception:
                    pass
    else:
        with get_db() as conn:
            conn.execute("UPDATE admin_users SET full_name = ? WHERE id = ?", (full_name, admin["id"]))

    updated = {**admin, "full_name": full_name, "avatar_url": avatar_url}
    log_audit(admin["email"], admin["role"], "PROFILE_UPDATE", "admin_users", str(admin["id"]), f"Updated profile name to {full_name}")
    return {"admin": updated, "permissions": permissions_for_role(admin["role"])}


@app.post("/api/admin/change-password")
def admin_change_password(payload: ChangePasswordRequest, admin: dict = Depends(get_current_admin)) -> dict[str, str]:
    if not payload.old_password:
        raise HTTPException(status_code=400, detail="Please enter your current password")
    if len(payload.new_password) < 8:
        raise HTTPException(status_code=400, detail="New password must be at least 8 characters long")
    if payload.new_password != payload.confirm_password:
        raise HTTPException(status_code=400, detail="New password and confirmation do not match")
    if payload.old_password == payload.new_password:
        raise HTTPException(status_code=400, detail="New password must be different from the current password")

    if is_supabase_configured():
        sb = get_supabase_admin()
        auth_sb = create_supabase_auth_client()
        if sb is None or auth_sb is None:
            raise HTTPException(status_code=500, detail="Supabase client is not initialized")
        try:
            auth_sb.auth.sign_in_with_password({"email": admin["email"], "password": payload.old_password})
        except Exception:
            raise HTTPException(status_code=400, detail="Current password is incorrect")
        uid = admin.get("auth_user_id")
        if not uid:
            raise HTTPException(status_code=400, detail="Auth user ID not linked")
        try:
            sb.auth.admin.update_user_by_id(uid, {"password": payload.new_password})
        except Exception as exc:
            raise HTTPException(status_code=500, detail=f"Failed to update password: {exc}")
    else:
        with get_db() as conn:
            row = conn.execute("SELECT * FROM admin_users WHERE id = ?", (admin["id"],)).fetchone()
            if row is None or not verify_password(payload.old_password, row["password_hash"], row["salt"]):
                raise HTTPException(status_code=400, detail="Current password is incorrect")
            new_hash, new_salt = hash_password(payload.new_password)
            conn.execute("UPDATE admin_users SET password_hash = ?, salt = ? WHERE id = ?", (new_hash, new_salt, admin["id"]))

    log_audit(admin["email"], admin["role"], "PASSWORD_CHANGE", "admin_users", str(admin["id"]), "Admin changed password")
    return {"status": "password_changed", "message": "Your password has been updated successfully."}


@app.get("/api/admin/admins")
def list_admin_accounts(_: dict = Depends(require_permission("security", "view"))) -> list[dict[str, Any]]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            rows = (
                sb.table("admin_users")
                .select("id,email,full_name,role_name,is_active,avatar_url,created_at")
                .order("id", desc=False)
                .execute()
                .data
                or []
            )
            return [{**r, "role": r.get("role_name", "Admin")} for r in rows]
    with get_db() as conn:
        rows = conn.execute(
            "SELECT id, email, full_name, role, is_active, created_at FROM admin_users ORDER BY id ASC"
        ).fetchall()
    return [dict(r) for r in rows]


@app.post("/api/admin/admins")
def create_admin_account(
    payload: CreateAdminAccountRequest,
    request: Request,
    admin: dict = Depends(require_permission("security", "create")),
) -> dict[str, Any]:
    email = payload.email.strip().lower()
    full_name = payload.full_name.strip()
    role = payload.role.strip()
    if not email or "@" not in email:
        raise HTTPException(status_code=400, detail="Please enter a valid email address")
    if len(full_name) < 2:
        raise HTTPException(status_code=400, detail="Full name is required")
    if role not in ALL_ROLES:
        raise HTTPException(status_code=400, detail=f"Invalid role. Must be one of: {', '.join(ALL_ROLES)}")

    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is None:
            raise HTTPException(status_code=500, detail="Supabase client is not initialized")
        existing = sb.table("admin_users").select("id").ilike("email", email).limit(1).execute().data or []
        if existing:
            raise HTTPException(status_code=409, detail="An administrator account with this email already exists")

        uid = _ensure_supabase_auth_admin(sb, email, full_name)
        inserted = (
            sb.table("admin_users")
            .insert(
                {
                    "email": email,
                    "full_name": full_name,
                    "role_name": role,
                    "is_active": True,
                    "auth_user_id": uid,
                }
            )
            .execute()
            .data
            or []
        )
        redirect_url = payload.redirect_to.strip() or (str(request.base_url).rstrip("/") + "/admin")
        try:
            auth_sb = create_supabase_auth_client()
            if auth_sb is not None:
                auth_sb.auth.reset_password_for_email(email, {"redirect_to": redirect_url})
        except Exception:
            pass
        log_audit(admin["email"], admin["role"], "CREATE_ADMIN", "admin_users", email, f"Created {role} account for {full_name}")
        row = inserted[0] if inserted else {"email": email, "full_name": full_name, "role_name": role, "is_active": True}
        return {**row, "role": row.get("role_name", role)}

    with get_db() as conn:
        existing = conn.execute("SELECT id FROM admin_users WHERE lower(email) = lower(?)", (email,)).fetchone()
        if existing:
            raise HTTPException(status_code=409, detail="An administrator account with this email already exists")
        cur = conn.execute(
            "INSERT INTO admin_users (email, full_name, password_hash, salt, role, is_active, created_at) VALUES (?, ?, '', '', ?, 1, ?)",
            (email, full_name, role, utc_now_iso()),
        )
        row_id = cur.lastrowid
    log_audit(admin["email"], admin["role"], "CREATE_ADMIN", "admin_users", str(row_id), f"Created {role} account for {full_name}")
    return {"id": row_id, "email": email, "full_name": full_name, "role": role, "is_active": True}


@app.patch("/api/admin/admins/{admin_id}")
def update_admin_account(
    admin_id: str,
    payload: UpdateAdminAccountRequest,
    admin: dict = Depends(require_permission("security", "edit")),
) -> dict[str, Any]:
    if str(admin["id"]) == str(admin_id) and payload.is_active is False:
        raise HTTPException(status_code=400, detail="You cannot suspend your own active Super Admin account")
    if payload.role is not None and payload.role not in ALL_ROLES:
        raise HTTPException(status_code=400, detail="Invalid admin role")

    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is None:
            raise HTTPException(status_code=500, detail="Supabase client is not initialized")
        updates: dict[str, Any] = {}
        if payload.full_name is not None:
            updates["full_name"] = payload.full_name.strip()
        if payload.role is not None:
            updates["role_name"] = payload.role
        if payload.is_active is not None:
            updates["is_active"] = payload.is_active
        if not updates:
            raise HTTPException(status_code=400, detail="No fields provided to update")
        res = sb.table("admin_users").update(updates).eq("id", admin_id).execute().data or []
        if not res:
            raise HTTPException(status_code=404, detail="Admin account not found")
        log_audit(admin["email"], admin["role"], "UPDATE_ADMIN", "admin_users", str(admin_id), f"Updated admin account: {updates}")
        return {**res[0], "role": res[0].get("role_name", "")}

    with get_db() as conn:
        row = conn.execute("SELECT * FROM admin_users WHERE id = ?", (admin_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Admin account not found")
        new_name = payload.full_name.strip() if payload.full_name is not None else row["full_name"]
        new_role = payload.role if payload.role is not None else row["role"]
        new_active = (1 if payload.is_active else 0) if payload.is_active is not None else row["is_active"]
        conn.execute(
            "UPDATE admin_users SET full_name = ?, role = ?, is_active = ? WHERE id = ?",
            (new_name, new_role, new_active, admin_id),
        )
    log_audit(admin["email"], admin["role"], "UPDATE_ADMIN", "admin_users", str(admin_id), f"Updated admin account {new_role}")
    return {"id": admin_id, "full_name": new_name, "role": new_role, "is_active": bool(new_active)}


@app.delete("/api/admin/admins/{admin_id}")
def delete_admin_account(
    admin_id: str,
    admin: dict = Depends(require_permission("security", "delete")),
) -> dict[str, str]:
    if str(admin["id"]) == str(admin_id):
        raise HTTPException(status_code=400, detail="You cannot delete your own active account")
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("admin_users").delete().eq("id", admin_id).execute()
    else:
        with get_db() as conn:
            conn.execute("DELETE FROM admin_users WHERE id = ?", (admin_id,))
    log_audit(admin["email"], admin["role"], "DELETE_ADMIN", "admin_users", str(admin_id), "Deleted admin account")
    return {"status": "deleted"}


@app.get("/api/admin/roles")
def list_roles(_: dict = Depends(get_current_admin)) -> dict[str, Any]:
    matrix = {
        role: {mod: sorted(list(acts)) for mod, acts in ROLE_PERMISSIONS.get(role, {}).items()}
        for role in ALL_ROLES
    }
    return {"roles": ALL_ROLES, "permissions": matrix}


@app.get("/api/admin/audit-logs")
def get_audit_logs(_: dict = Depends(require_permission("security", "view"))) -> list[dict[str, Any]]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            rows = (
                sb.table("admin_activity_logs")
                .select("*")
                .order("id", desc=True)
                .limit(100)
                .execute()
                .data
                or []
            )
            return [
                {**r, "role": r.get("role_name", r.get("role", ""))}
                for r in rows
            ]
    with get_db() as conn:
        rows = conn.execute("SELECT * FROM audit_logs ORDER BY id DESC LIMIT 100").fetchall()
    return [dict(r) for r in rows]


# ---------- Dashboard ----------

def _safe_sb_select(sb: Any, table: str, cols: str = "*", **eq_filters: Any) -> list[dict[str, Any]]:
    try:
        q = sb.table(table).select(cols)
        for k, v in eq_filters.items():
            q = q.eq(k, v)
        return q.execute().data or []
    except Exception:
        return []


@app.get("/api/admin/dashboard")
def get_dashboard(_: dict = Depends(require_permission("dashboard", "view"))) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            from datetime import datetime, timedelta, timezone

            users = _safe_sb_select(sb, "user_profiles", "status,spiritual_journey,created_at")
            courses = _safe_sb_select(sb, "courses", "id")
            lessons = _safe_sb_select(sb, "course_lessons", "id")
            enrols = _safe_sb_select(sb, "course_enrolments", "status")
            events = _safe_sb_select(sb, "events", "id", is_published=True)
            books = _safe_sb_select(sb, "spiritual_books", "id")
            try:
                logs = (
                    sb.table("admin_activity_logs")
                    .select("*")
                    .order("id", desc=True)
                    .limit(8)
                    .execute()
                    .data
                    or []
                )
            except Exception:
                logs = []

            total_users = len(users)
            active_users = sum(1 for u in users if u.get("status") == "active")
            now = datetime.now(timezone.utc)
            cutoff_7d = now - timedelta(days=7)
            new_7d = 0
            growth_map: dict[str, int] = {}
            for i in range(6, -1, -1):
                day_str = (now - timedelta(days=i)).strftime("%Y-%m-%d")
                growth_map[day_str] = 0

            counts: dict[str, int] = {}
            for u in users:
                j = u.get("spiritual_journey") or "New to spirituality"
                counts[j] = counts.get(j, 0) + 1
                created_raw = u.get("created_at") or ""
                if created_raw:
                    day_key = created_raw[:10]
                    if day_key in growth_map:
                        growth_map[day_key] += 1
                    try:
                        dt = datetime.fromisoformat(created_raw.replace("Z", "+00:00"))
                        if dt >= cutoff_7d:
                            new_7d += 1
                    except Exception:
                        pass

            return {
                "kpis": {
                    "total_users": total_users,
                    "active_users": active_users,
                    "inactive_users": total_users - active_users,
                    "new_registrations_7d": new_7d if new_7d > 0 or total_users == 0 else total_users,
                    "total_courses": len(courses),
                    "total_lessons": len(lessons),
                    "course_enrolments": len(enrols),
                    "course_completions": sum(1 for e in enrols if e.get("status") == "completed"),
                    "total_books": len(books),
                    "upcoming_events": len(events),
                },
                "journey_breakdown": [{"spiritual_journey": k, "count": v} for k, v in counts.items()],
                "user_growth": [{"date": k, "count": v} for k, v in growth_map.items()],
                "recent_activities": [
                    {**r, "role": r.get("role_name", r.get("role", ""))}
                    for r in logs
                ],
            }

    with get_db() as conn:
        total_users = conn.execute("SELECT COUNT(*) FROM devotee_users").fetchone()[0]
        active_users = conn.execute("SELECT COUNT(*) FROM devotee_users WHERE status = 'active'").fetchone()[0]
        inactive_users = total_users - active_users
        total_courses = conn.execute("SELECT COUNT(*) FROM courses").fetchone()[0]
        total_lessons = conn.execute("SELECT COUNT(*) FROM course_lessons").fetchone()[0]
        enrolments = conn.execute("SELECT COALESCE(SUM(enrolments_count), 0) FROM courses").fetchone()[0]
        completions = conn.execute("SELECT COALESCE(SUM(completions_count), 0) FROM courses").fetchone()[0]
        upcoming_events = conn.execute("SELECT COUNT(*) FROM events WHERE is_published = 1").fetchone()[0]
        recent_logs = conn.execute("SELECT * FROM audit_logs ORDER BY id DESC LIMIT 8").fetchall()
        journey_breakdown = conn.execute(
            "SELECT spiritual_journey, COUNT(*) as count FROM devotee_users GROUP BY spiritual_journey"
        ).fetchall()

    return {
        "kpis": {
            "total_users": total_users,
            "active_users": active_users,
            "inactive_users": inactive_users,
            "new_registrations_7d": total_users,
            "total_courses": total_courses,
            "total_lessons": total_lessons,
            "course_enrolments": enrolments,
            "course_completions": completions,
            "total_books": 0,
            "upcoming_events": upcoming_events,
        },
        "journey_breakdown": [dict(r) for r in journey_breakdown],
        "user_growth": [],
        "recent_activities": [dict(r) for r in recent_logs],
    }


# ---------- User Management ----------

@app.get("/api/admin/users")
def list_users(
    q: str = Query(default=""),
    status_filter: str = Query(default=""),
    _: dict = Depends(require_permission("users", "view")),
) -> list[dict[str, Any]]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            query = sb.table("user_profiles").select("*").order("created_at", desc=True)
            if status_filter.strip():
                query = query.eq("status", status_filter.strip())
            rows = query.execute().data or []
            if q.strip():
                needle = q.strip().lower()
                rows = [
                    r for r in rows
                    if needle in f"{r.get('id','')} {r.get('full_name','')} {r.get('email','')} {r.get('mobile_number','')} {r.get('spiritual_name','')} {r.get('city','')}".lower()
                ]
            return rows

    sql = "SELECT * FROM devotee_users WHERE 1=1"
    params: list[Any] = []
    if q.strip():
        like = f"%{q.strip()}%"
        sql += " AND (full_name LIKE ? OR mobile_number LIKE ? OR spiritual_name LIKE ? OR city LIKE ?)"
        params.extend([like, like, like, like])
    if status_filter.strip():
        sql += " AND status = ?"
        params.append(status_filter.strip())
    sql += " ORDER BY id DESC"
    with get_db() as conn:
        rows = conn.execute(sql, params).fetchall()
    return [dict(r) for r in rows]


@app.post("/api/admin/users")
def create_user(
    payload: DevoteeUserPayload,
    admin: dict = Depends(require_permission("users", "create")),
) -> dict[str, Any]:
    with get_db() as conn:
        cur = conn.execute(
            """
            INSERT INTO devotee_users
            (full_name, mobile_number, spiritual_name, city, spiritual_journey, daily_japa_rounds, preferred_language, status, mentor_name, sadhana_consent, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                payload.full_name.strip(),
                payload.mobile_number.strip(),
                payload.spiritual_name.strip(),
                payload.city.strip(),
                payload.spiritual_journey,
                payload.daily_japa_rounds,
                payload.preferred_language,
                payload.status,
                payload.mentor_name.strip(),
                1 if payload.sadhana_consent else 0,
                utc_now_iso(),
            ),
        )
        new_id = cur.lastrowid
        row = conn.execute("SELECT * FROM devotee_users WHERE id = ?", (new_id,)).fetchone()
    log_audit(admin["email"], admin["role"], "CREATE", "devotee_user", str(new_id), f"Added devotee {payload.full_name}")
    return dict(row)


@app.put("/api/admin/users/{user_id}")
def update_user(
    user_id: int,
    payload: DevoteeUserPayload,
    admin: dict = Depends(require_permission("users", "edit")),
) -> dict[str, Any]:
    with get_db() as conn:
        conn.execute(
            """
            UPDATE devotee_users
            SET full_name=?, mobile_number=?, spiritual_name=?, city=?, spiritual_journey=?,
                daily_japa_rounds=?, preferred_language=?, status=?, mentor_name=?, sadhana_consent=?
            WHERE id=?
            """,
            (
                payload.full_name.strip(),
                payload.mobile_number.strip(),
                payload.spiritual_name.strip(),
                payload.city.strip(),
                payload.spiritual_journey,
                payload.daily_japa_rounds,
                payload.preferred_language,
                payload.status,
                payload.mentor_name.strip(),
                1 if payload.sadhana_consent else 0,
                user_id,
            ),
        )
        row = conn.execute("SELECT * FROM devotee_users WHERE id = ?", (user_id,)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="User not found")
    log_audit(admin["email"], admin["role"], "UPDATE", "devotee_user", str(user_id), f"Updated {payload.full_name}")
    return dict(row)


@app.patch("/api/admin/users/{user_id}/status")
def update_user_status(
    user_id: str,
    payload: StatusUpdatePayload,
    admin: dict = Depends(require_permission("users", "edit")),
) -> dict[str, Any]:
    if payload.status not in {"active", "suspended", "inactive"}:
        raise HTTPException(status_code=400, detail="Invalid status")
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            res = sb.table("user_profiles").update({"status": payload.status}).eq("id", user_id).execute()
            if not res.data:
                raise HTTPException(status_code=404, detail="User not found")
            log_audit(admin["email"], admin["role"], "STATUS", "user_profile", user_id, f"Status -> {payload.status}")
            return res.data[0]
    with get_db() as conn:
        conn.execute("UPDATE devotee_users SET status = ? WHERE id = ?", (payload.status, user_id))
        row = conn.execute("SELECT * FROM devotee_users WHERE id = ?", (user_id,)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="User not found")
    log_audit(admin["email"], admin["role"], "STATUS", "devotee_user", str(user_id), f"Status -> {payload.status}")
    return dict(row)


@app.delete("/api/admin/users/{user_id}")
def delete_user(
    user_id: str,
    admin: dict = Depends(require_permission("users", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("user_profiles").delete().eq("id", user_id).execute()
            try:
                sb.auth.admin.delete_user(user_id)
            except Exception:
                pass
            log_audit(admin["email"], admin["role"], "DELETE", "user_profile", user_id, "Deleted Supabase user")
            return {"status": "deleted"}
    with get_db() as conn:
        res = conn.execute("DELETE FROM devotee_users WHERE id = ?", (user_id,))
    if res.rowcount == 0:
        raise HTTPException(status_code=404, detail="User not found")
    log_audit(admin["email"], admin["role"], "DELETE", "devotee_user", str(user_id), "Deleted devotee user")
    return {"status": "deleted"}


@app.get("/api/admin/users/export/csv")
def export_users_csv(admin: dict = Depends(require_permission("users", "export"))) -> StreamingResponse:
    if is_supabase_configured():
        sb = get_supabase_admin()
        rows = (sb.table("user_profiles").select("*").order("created_at", desc=True).execute().data or []) if sb else []
    else:
        with get_db() as conn:
            rows = [dict(r) for r in conn.execute("SELECT * FROM devotee_users ORDER BY id DESC").fetchall()]
    output = io.StringIO()
    writer = csv.writer(output)
    writer.writerow([
        "ID", "Full Name", "Email", "Mobile", "Spiritual Name", "City", "State", "Country",
        "Spiritual Journey", "Daily Japa Rounds", "Preferred Language", "Registration Completed", "Status", "Mentor",
    ])
    for r in rows:
        writer.writerow([
            r.get("id", ""), r.get("full_name", ""), r.get("email", ""), r.get("mobile_number", ""),
            r.get("spiritual_name", ""), r.get("city", ""), r.get("state", ""), r.get("country", "India"),
            r.get("spiritual_journey", ""), r.get("daily_japa_rounds", ""), r.get("preferred_language", ""),
            r.get("registration_completed", ""), r.get("status", ""), r.get("mentor_name", ""),
        ])
    log_audit(admin["email"], admin["role"], "EXPORT", "devotee_user", "all", "Exported users CSV")
    output.seek(0)
    return StreamingResponse(
        iter([output.getvalue()]),
        media_type="text/csv",
        headers={"Content-Disposition": "attachment; filename=brajdham_devotees.csv"},
    )


# ---------- Course Management ----------

@app.get("/api/admin/courses")
def list_courses(_: dict = Depends(require_permission("courses", "view"))) -> list[dict[str, Any]]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            cats = {c["id"]: c["name"] for c in (sb.table("course_categories").select("id,name").execute().data or [])}
            courses = sb.table("courses").select("*").order("id", desc=True).execute().data or []
            lessons = sb.table("course_lessons").select("*").order("position").execute().data or []
            enrols = sb.table("course_enrolments").select("course_id,status").execute().data or []
            lessons_by_course: dict[int, list[dict[str, Any]]] = {}
            for l in lessons:
                lessons_by_course.setdefault(l["course_id"], []).append(l)
            for c in courses:
                c["category"] = cats.get(c.get("category_id"), "General")
                c["lessons"] = lessons_by_course.get(c["id"], [])
                c["enrolments_count"] = sum(1 for e in enrols if e["course_id"] == c["id"])
                c["completions_count"] = sum(1 for e in enrols if e["course_id"] == c["id"] and e.get("status") == "completed")
            return courses
    with get_db() as conn:
        courses = [dict(r) for r in conn.execute("SELECT * FROM courses ORDER BY id DESC").fetchall()]
        for c in courses:
            lessons = conn.execute(
                "SELECT * FROM course_lessons WHERE course_id = ? ORDER BY position ASC, id ASC",
                (c["id"],),
            ).fetchall()
            c["lessons"] = [dict(l) for l in lessons]
    return courses


@app.post("/api/admin/courses")
def create_course(
    payload: CoursePayload,
    admin: dict = Depends(require_permission("courses", "create")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            cat_rows = sb.table("course_categories").select("id").eq("name", payload.category).limit(1).execute().data or []
            if cat_rows:
                cat_id = cat_rows[0]["id"]
            else:
                cat_id = sb.table("course_categories").insert({"name": payload.category}).execute().data[0]["id"]
            row = sb.table("courses").insert({
                "title": payload.title,
                "category_id": cat_id,
                "level": payload.level,
                "access_type": payload.access_type,
                "status": payload.status,
                "description": payload.description,
            }).execute().data[0]
            row["category"] = payload.category
            row["lessons"] = []
            row["enrolments_count"] = 0
            log_audit(admin["email"], admin["role"], "CREATE", "course", str(row["id"]), f"Created course {payload.title}")
            return row
    with get_db() as conn:
        cur = conn.execute(
            """
            INSERT INTO courses (title, category, level, access_type, status, description, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (payload.title, payload.category, payload.level, payload.access_type, payload.status, payload.description, utc_now_iso()),
        )
        cid = cur.lastrowid
        row = dict(conn.execute("SELECT * FROM courses WHERE id = ?", (cid,)).fetchone())
        row["lessons"] = []
    log_audit(admin["email"], admin["role"], "CREATE", "course", str(cid), f"Created course {payload.title}")
    return row


@app.put("/api/admin/courses/{course_id}")
def update_course(
    course_id: int,
    payload: CoursePayload,
    admin: dict = Depends(require_permission("courses", "edit")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            res = sb.table("courses").update({
                "title": payload.title,
                "level": payload.level,
                "access_type": payload.access_type,
                "status": payload.status,
                "description": payload.description,
            }).eq("id", course_id).execute()
            if not res.data:
                raise HTTPException(status_code=404, detail="Course not found")
            row = res.data[0]
            row["category"] = payload.category
            row["lessons"] = sb.table("course_lessons").select("*").eq("course_id", course_id).order("position").execute().data or []
            log_audit(admin["email"], admin["role"], "UPDATE", "course", str(course_id), f"Updated course {payload.title}")
            return row
    with get_db() as conn:
        conn.execute(
            """
            UPDATE courses SET title=?, category=?, level=?, access_type=?, status=?, description=?
            WHERE id=?
            """,
            (payload.title, payload.category, payload.level, payload.access_type, payload.status, payload.description, course_id),
        )
        row = conn.execute("SELECT * FROM courses WHERE id = ?", (course_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Course not found")
        lessons = conn.execute(
            "SELECT * FROM course_lessons WHERE course_id = ? ORDER BY position ASC",
            (course_id,),
        ).fetchall()
        res = dict(row)
        res["lessons"] = [dict(l) for l in lessons]
    log_audit(admin["email"], admin["role"], "UPDATE", "course", str(course_id), f"Updated course {payload.title}")
    return res


@app.delete("/api/admin/courses/{course_id}")
def delete_course(
    course_id: int,
    admin: dict = Depends(require_permission("courses", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("courses").delete().eq("id", course_id).execute()
            log_audit(admin["email"], admin["role"], "DELETE", "course", str(course_id), "Deleted course")
            return {"status": "deleted"}
    with get_db() as conn:
        res = conn.execute("DELETE FROM courses WHERE id = ?", (course_id,))
    if res.rowcount == 0:
        raise HTTPException(status_code=404, detail="Course not found")
    log_audit(admin["email"], admin["role"], "DELETE", "course", str(course_id), "Deleted course")
    return {"status": "deleted"}


@app.post("/api/admin/courses/{course_id}/lessons")
def add_lesson(
    course_id: int,
    payload: LessonPayload,
    admin: dict = Depends(require_permission("courses", "edit")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            existing = sb.table("course_lessons").select("position").eq("course_id", course_id).order("position", desc=True).limit(1).execute().data or []
            next_pos = (existing[0]["position"] + 1) if existing else 0
            row = sb.table("course_lessons").insert({
                "course_id": course_id,
                "title": payload.title,
                "description": payload.description,
                "media_type": payload.media_type,
                "media_url": payload.media_url,
                "duration_minutes": payload.duration_minutes,
                "position": next_pos,
            }).execute().data[0]
            log_audit(admin["email"], admin["role"], "CREATE", "lesson", str(row["id"]), f"Added lesson {payload.title}")
            return row
    with get_db() as conn:
        max_pos = conn.execute(
            "SELECT COALESCE(MAX(position), -1) FROM course_lessons WHERE course_id = ?",
            (course_id,),
        ).fetchone()[0]
        cur = conn.execute(
            """
            INSERT INTO course_lessons (course_id, title, description, media_type, media_url, duration_minutes, position)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (course_id, payload.title, payload.description, payload.media_type, payload.media_url, payload.duration_minutes, max_pos + 1),
        )
        lid = cur.lastrowid
        row = conn.execute("SELECT * FROM course_lessons WHERE id = ?", (lid,)).fetchone()
    log_audit(admin["email"], admin["role"], "CREATE", "lesson", str(lid), f"Added lesson {payload.title}")
    return dict(row)


@app.patch("/api/admin/courses/{course_id}/lessons/reorder")
def reorder_lessons(
    course_id: int,
    payload: ReorderIdsPayload,
    admin: dict = Depends(require_permission("courses", "edit")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            for idx, lesson_id in enumerate(payload.ordered_ids):
                sb.table("course_lessons").update({"position": idx}).eq("id", lesson_id).eq("course_id", course_id).execute()
            log_audit(admin["email"], admin["role"], "REORDER", "course_lessons", str(course_id), "Reordered lessons")
            return {"status": "reordered"}
    with get_db() as conn:
        for idx, lesson_id in enumerate(payload.ordered_ids):
            conn.execute(
                "UPDATE course_lessons SET position = ? WHERE id = ? AND course_id = ?",
                (idx, lesson_id, course_id),
            )
    log_audit(admin["email"], admin["role"], "REORDER", "course_lessons", str(course_id), "Reordered lessons")
    return {"status": "reordered"}


@app.delete("/api/admin/lessons/{lesson_id}")
def delete_lesson(
    lesson_id: int,
    admin: dict = Depends(require_permission("courses", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("course_lessons").delete().eq("id", lesson_id).execute()
            log_audit(admin["email"], admin["role"], "DELETE", "lesson", str(lesson_id), "Deleted lesson")
            return {"status": "deleted"}
    with get_db() as conn:
        conn.execute("DELETE FROM course_lessons WHERE id = ?", (lesson_id,))
    log_audit(admin["email"], admin["role"], "DELETE", "lesson", str(lesson_id), "Deleted lesson")
    return {"status": "deleted"}


# ---------- Scripture Management ----------

@app.get("/api/admin/scriptures")
def list_scriptures(
    scripture_type: str = Query(default=""),
    language: str = Query(default=""),
    _: dict = Depends(require_permission("scriptures", "view")),
) -> list[dict[str, Any]]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            q = sb.table("scripture_verses").select("*").order("is_verse_of_the_day", desc=True).order("id", desc=True)
            if scripture_type.strip():
                q = q.eq("scripture_type", scripture_type.strip())
            if language.strip():
                q = q.eq("language", language.strip())
            return q.execute().data or []
    sql = "SELECT * FROM scriptures WHERE 1=1"
    params: list[Any] = []
    if scripture_type.strip():
        sql += " AND scripture_type = ?"
        params.append(scripture_type.strip())
    if language.strip():
        sql += " AND language = ?"
        params.append(language.strip())
    sql += " ORDER BY is_verse_of_the_day DESC, id DESC"
    with get_db() as conn:
        rows = conn.execute(sql, params).fetchall()
    return [dict(r) for r in rows]


@app.post("/api/admin/scriptures")
def create_scripture(
    payload: ScripturePayload,
    admin: dict = Depends(require_permission("scriptures", "create")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            if payload.is_verse_of_the_day:
                sb.table("scripture_verses").update({"is_verse_of_the_day": False}).neq("id", 0).execute()
            row = sb.table("scripture_verses").insert({
                "scripture_type": payload.scripture_type,
                "reference": payload.reference,
                "sanskrit": payload.sanskrit,
                "transliteration": payload.transliteration,
                "translation": payload.translation,
                "purport": payload.purport,
                "language": payload.language,
                "source_ref": payload.source_ref,
                "is_verse_of_the_day": payload.is_verse_of_the_day,
                "scheduled_date": payload.scheduled_date or None,
            }).execute().data[0]
            log_audit(admin["email"], admin["role"], "CREATE", "scripture", str(row["id"]), f"Added {payload.reference}")
            return row
    with get_db() as conn:
        if payload.is_verse_of_the_day:
            conn.execute("UPDATE scriptures SET is_verse_of_the_day = 0")
        cur = conn.execute(
            """
            INSERT INTO scriptures (scripture_type, reference, sanskrit, transliteration, translation, purport, language, source_ref, is_verse_of_the_day, scheduled_date)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                payload.scripture_type,
                payload.reference,
                payload.sanskrit,
                payload.transliteration,
                payload.translation,
                payload.purport,
                payload.language,
                payload.source_ref,
                1 if payload.is_verse_of_the_day else 0,
                payload.scheduled_date,
            ),
        )
        sid = cur.lastrowid
        row = conn.execute("SELECT * FROM scriptures WHERE id = ?", (sid,)).fetchone()
    log_audit(admin["email"], admin["role"], "CREATE", "scripture", str(sid), f"Added {payload.reference}")
    return dict(row)


@app.post("/api/admin/scriptures/{scripture_id}/set-verse-of-day")
def set_verse_of_day(
    scripture_id: int,
    admin: dict = Depends(require_permission("scriptures", "publish")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("scripture_verses").update({"is_verse_of_the_day": False}).neq("id", 0).execute()
            res = sb.table("scripture_verses").update({"is_verse_of_the_day": True}).eq("id", scripture_id).execute()
            if not res.data:
                raise HTTPException(status_code=404, detail="Scripture not found")
            log_audit(admin["email"], admin["role"], "PUBLISH", "scripture", str(scripture_id), "Set as Verse of the Day")
            return {"status": "updated"}
    with get_db() as conn:
        conn.execute("UPDATE scriptures SET is_verse_of_the_day = 0")
        res = conn.execute("UPDATE scriptures SET is_verse_of_the_day = 1 WHERE id = ?", (scripture_id,))
    if res.rowcount == 0:
        raise HTTPException(status_code=404, detail="Scripture not found")
    log_audit(admin["email"], admin["role"], "PUBLISH", "scripture", str(scripture_id), "Set as Verse of the Day")
    return {"status": "updated"}


@app.delete("/api/admin/scriptures/{scripture_id}")
def delete_scripture(
    scripture_id: int,
    admin: dict = Depends(require_permission("scriptures", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("scripture_verses").delete().eq("id", scripture_id).execute()
            log_audit(admin["email"], admin["role"], "DELETE", "scripture", str(scripture_id), "Deleted verse")
            return {"status": "deleted"}
    with get_db() as conn:
        conn.execute("DELETE FROM scriptures WHERE id = ?", (scripture_id,))
    log_audit(admin["email"], admin["role"], "DELETE", "scripture", str(scripture_id), "Deleted verse")
    return {"status": "deleted"}


# ---------- Home Page Management ----------

@app.get("/api/admin/home-config")
def get_home_config(_: dict = Depends(require_permission("home", "view"))) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sections = sb.table("home_sections").select("*").order("position").execute().data or []
            banners = sb.table("home_banners").select("*").order("position").execute().data or []
            msg_rows = sb.table("application_settings").select("value").eq("key", "daily_message").limit(1).execute().data or []
            return {
                "sections": sections,
                "banners": banners,
                "daily_message": msg_rows[0]["value"] if msg_rows else "",
            }
    with get_db() as conn:
        sections = [dict(r) for r in conn.execute("SELECT * FROM home_sections ORDER BY position ASC").fetchall()]
        banners = [dict(r) for r in conn.execute("SELECT * FROM home_banners ORDER BY position ASC").fetchall()]
        msg_row = conn.execute("SELECT value FROM app_settings WHERE key = 'daily_message'").fetchone()
    return {
        "sections": sections,
        "banners": banners,
        "daily_message": msg_row["value"] if msg_row else "",
    }


@app.patch("/api/admin/home-sections/reorder")
def update_home_sections(
    payload: HomeSectionsUpdatePayload,
    admin: dict = Depends(require_permission("home", "publish")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            for item in payload.sections:
                sb.table("home_sections").update({"is_visible": item.is_visible, "position": item.position}).eq("id", item.id).execute()
            if payload.daily_message is not None:
                sb.table("application_settings").upsert({"key": "daily_message", "value": payload.daily_message}).execute()
            log_audit(admin["email"], admin["role"], "PUBLISH", "home_config", "sections", "Updated home layout & daily message")
            return {"status": "updated"}
    with get_db() as conn:
        for item in payload.sections:
            conn.execute(
                "UPDATE home_sections SET is_visible = ?, position = ? WHERE id = ?",
                (1 if item.is_visible else 0, item.position, item.id),
            )
        if payload.daily_message is not None:
            conn.execute(
                "INSERT OR REPLACE INTO app_settings (key, value) VALUES ('daily_message', ?)",
                (payload.daily_message,),
            )
    log_audit(admin["email"], admin["role"], "PUBLISH", "home_config", "sections", "Updated home layout & daily message")
    return {"status": "updated"}


@app.post("/api/admin/home-banners")
def create_home_banner(
    payload: BannerPayload,
    admin: dict = Depends(require_permission("home", "create")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            existing = sb.table("home_banners").select("position").order("position", desc=True).limit(1).execute().data or []
            next_pos = (existing[0]["position"] + 1) if existing else 0
            row = sb.table("home_banners").insert({
                "title": payload.title,
                "subtitle": payload.subtitle,
                "arati_time": payload.arati_time,
                "action_target": payload.action_target,
                "is_active": payload.is_active,
                "position": next_pos,
            }).execute().data[0]
            log_audit(admin["email"], admin["role"], "CREATE", "home_banner", str(row["id"]), f"Added banner {payload.title}")
            return row
    with get_db() as conn:
        max_pos = conn.execute("SELECT COALESCE(MAX(position), -1) FROM home_banners").fetchone()[0]
        cur = conn.execute(
            """
            INSERT INTO home_banners (title, subtitle, arati_time, action_target, is_active, position)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            (payload.title, payload.subtitle, payload.arati_time, payload.action_target, 1 if payload.is_active else 0, max_pos + 1),
        )
        bid = cur.lastrowid
        row = conn.execute("SELECT * FROM home_banners WHERE id = ?", (bid,)).fetchone()
    log_audit(admin["email"], admin["role"], "CREATE", "home_banner", str(bid), f"Added banner {payload.title}")
    return dict(row)


@app.delete("/api/admin/home-banners/{banner_id}")
def delete_home_banner(
    banner_id: int,
    admin: dict = Depends(require_permission("home", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("home_banners").delete().eq("id", banner_id).execute()
            log_audit(admin["email"], admin["role"], "DELETE", "home_banner", str(banner_id), "Deleted banner")
            return {"status": "deleted"}
    with get_db() as conn:
        conn.execute("DELETE FROM home_banners WHERE id = ?", (banner_id,))
    log_audit(admin["email"], admin["role"], "DELETE", "home_banner", str(banner_id), "Deleted banner")
    return {"status": "deleted"}


# ---------- Event & Festival Management ----------

@app.get("/api/admin/events")
def list_events(_: dict = Depends(require_permission("events", "view"))) -> list[dict[str, Any]]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            events = sb.table("events").select("*").order("event_date").execute().data or []
            regs = sb.table("event_registrations").select("event_id").execute().data or []
            for ev in events:
                ev["participants_count"] = sum(1 for r in regs if r["event_id"] == ev["id"])
            return events
    with get_db() as conn:
        rows = conn.execute(
            """
            SELECT e.*, (SELECT COUNT(*) FROM event_registrations r WHERE r.event_id = e.id) as participants_count
            FROM events e
            ORDER BY e.event_date ASC, e.id DESC
            """
        ).fetchall()
    return [dict(r) for r in rows]


@app.post("/api/admin/events")
def create_event(
    payload: EventPayload,
    admin: dict = Depends(require_permission("events", "create")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            row = sb.table("events").insert({
                "title": payload.title,
                "event_type": payload.event_type,
                "event_date": payload.event_date,
                "event_time": payload.event_time,
                "location": payload.location,
                "description": payload.description,
                "registration_enabled": payload.registration_enabled,
                "is_published": payload.is_published,
            }).execute().data[0]
            row["participants_count"] = 0
            log_audit(admin["email"], admin["role"], "CREATE", "event", str(row["id"]), f"Created event {payload.title}")
            return row
    with get_db() as conn:
        cur = conn.execute(
            """
            INSERT INTO events (title, event_type, event_date, event_time, location, description, registration_enabled, is_published, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                payload.title,
                payload.event_type,
                payload.event_date,
                payload.event_time,
                payload.location,
                payload.description,
                1 if payload.registration_enabled else 0,
                1 if payload.is_published else 0,
                utc_now_iso(),
            ),
        )
        eid = cur.lastrowid
        row = dict(conn.execute("SELECT * FROM events WHERE id = ?", (eid,)).fetchone())
        row["participants_count"] = 0
    log_audit(admin["email"], admin["role"], "CREATE", "event", str(eid), f"Created event {payload.title}")
    return row


@app.delete("/api/admin/events/{event_id}")
def delete_event(
    event_id: int,
    admin: dict = Depends(require_permission("events", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            sb.table("events").delete().eq("id", event_id).execute()
            log_audit(admin["email"], admin["role"], "DELETE", "event", str(event_id), "Deleted event")
            return {"status": "deleted"}
    with get_db() as conn:
        conn.execute("DELETE FROM events WHERE id = ?", (event_id,))
    log_audit(admin["email"], admin["role"], "DELETE", "event", str(event_id), "Deleted event")
    return {"status": "deleted"}


@app.get("/api/admin/events/{event_id}/participants")
def list_event_participants(
    event_id: int,
    _: dict = Depends(require_permission("events", "view")),
) -> list[dict[str, Any]]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            return sb.table("event_registrations").select("*").eq("event_id", event_id).order("id", desc=True).execute().data or []
    with get_db() as conn:
        rows = conn.execute(
            "SELECT * FROM event_registrations WHERE event_id = ? ORDER BY id DESC",
            (event_id,),
        ).fetchall()
    return [dict(r) for r in rows]


@app.patch("/api/admin/events/registrations/{reg_id}/attendance")
def toggle_attendance(
    reg_id: int,
    payload: AttendancePayload,
    admin: dict = Depends(require_permission("events", "edit")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            res = sb.table("event_registrations").update({"attended": payload.attended}).eq("id", reg_id).execute()
            if not res.data:
                raise HTTPException(status_code=404, detail="Registration not found")
            log_audit(admin["email"], admin["role"], "ATTENDANCE", "event_reg", str(reg_id), f"Attended={payload.attended}")
            return res.data[0]
    with get_db() as conn:
        conn.execute(
            "UPDATE event_registrations SET attended = ? WHERE id = ?",
            (1 if payload.attended else 0, reg_id),
        )
        row = conn.execute("SELECT * FROM event_registrations WHERE id = ?", (reg_id,)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="Registration not found")
    log_audit(admin["email"], admin["role"], "ATTENDANCE", "event_reg", str(reg_id), f"Attended={payload.attended}")
    return dict(row)


@app.get("/api/admin/events/{event_id}/qr")
def get_event_qr(
    event_id: int,
    _: dict = Depends(require_permission("events", "view")),
) -> Response:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            rows = sb.table("events").select("id,title,event_date").eq("id", event_id).limit(1).execute().data or []
            row = rows[0] if rows else None
            if row is None:
                raise HTTPException(status_code=404, detail="Event not found")
            qr_data = f"brajdham://event/{row['id']}?title={row['title']}&date={row['event_date']}"
            img = qrcode.make(qr_data)
            buf = io.BytesIO()
            img.save(buf, format="PNG")
            return Response(content=buf.getvalue(), media_type="image/png")
    with get_db() as conn:
        row = conn.execute("SELECT id, title, event_date FROM events WHERE id = ?", (event_id,)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="Event not found")
    qr_data = f"brajdham://event/{row['id']}?title={row['title']}&date={row['event_date']}"
    img = qrcode.make(qr_data)
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return Response(content=buf.getvalue(), media_type="image/png")


@app.get("/api/admin/events/{event_id}/participants/csv")
def export_event_participants_csv(
    event_id: int,
    admin: dict = Depends(require_permission("events", "export")),
) -> StreamingResponse:
    with get_db() as conn:
        rows = conn.execute(
            "SELECT * FROM event_registrations WHERE event_id = ? ORDER BY id DESC",
            (event_id,),
        ).fetchall()
    output = io.StringIO()
    writer = csv.writer(output)
    writer.writerow(["Registration ID", "Devotee Name", "Mobile Number", "Attended", "Registered At"])
    for r in rows:
        writer.writerow([r["id"], r["devotee_name"], r["mobile_number"], "Yes" if r["attended"] else "No", r["registered_at"]])
    log_audit(admin["email"], admin["role"], "EXPORT", "event_participants", str(event_id), "Exported participants CSV")
    output.seek(0)
    return StreamingResponse(
        iter([output.getvalue()]),
        media_type="text/csv",
        headers={"Content-Disposition": f"attachment; filename=event_{event_id}_participants.csv"},
    )


# ---------- Application Settings ----------

@app.get("/api/admin/settings")
def get_settings(_: dict = Depends(require_permission("settings", "view"))) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            rows = sb.table("application_settings").select("key,value").execute().data or []
            return {r["key"]: r["value"] for r in rows}
    with get_db() as conn:
        rows = conn.execute("SELECT key, value FROM app_settings").fetchall()
    return {r["key"]: r["value"] for r in rows}


@app.put("/api/admin/settings")
def update_settings(
    payload: SettingsUpdatePayload,
    admin: dict = Depends(require_permission("settings", "edit")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            for k, v in payload.settings.items():
                sb.table("application_settings").upsert({"key": k, "value": str(v)}).execute()
            rows = sb.table("application_settings").select("key,value").execute().data or []
            log_audit(admin["email"], admin["role"], "UPDATE", "app_settings", "global", "Updated application settings")
            return {r["key"]: r["value"] for r in rows}
    with get_db() as conn:
        for k, v in payload.settings.items():
            conn.execute("INSERT OR REPLACE INTO app_settings (key, value) VALUES (?, ?)", (k, str(v)))
        rows = conn.execute("SELECT key, value FROM app_settings").fetchall()
    log_audit(admin["email"], admin["role"], "UPDATE", "app_settings", "global", "Updated application settings")
    return {r["key"]: r["value"] for r in rows}


@app.get("/api/admin/supabase-status")
def supabase_status(_: dict = Depends(get_current_admin)) -> dict[str, Any]:
    return {
        "supabase_configured": is_supabase_configured(),
        "mode": "supabase" if is_supabase_configured() else "local_sqlite_fallback",
    }


@app.post("/api/admin/storage/upload")
async def upload_media_to_storage(
    bucket: str = Form(...),
    path: str = Form(...),
    file: UploadFile = File(...),
    admin: dict = Depends(require_permission("home", "create")),
) -> dict[str, str]:
    allowed_buckets = {
        "profile-pictures", "course-thumbnails", "books-materials",
        "banners-images", "audio-lectures", "video-files",
        "event-posters", "certificates",
    }
    if bucket not in allowed_buckets:
        raise HTTPException(status_code=400, detail="Invalid storage bucket")
    if not is_supabase_configured():
        raise HTTPException(status_code=503, detail="Supabase is not configured in .env")
    content = await file.read()
    url = upload_to_supabase_storage(
        bucket=bucket,
        file_path=path,
        content=content,
        content_type=file.content_type or "application/octet-stream",
    )
    log_audit(admin["email"], admin["role"], "UPLOAD", "storage", f"{bucket}/{path}", f"Uploaded {file.filename}")
    return {"public_url": url or ""}


# ---------- Public Mobile App Sync Endpoints ----------

@app.get("/api/mobile/sync")
def mobile_sync() -> dict[str, Any]:
    if is_supabase_configured():
        sb_data = fetch_supabase_mobile_sync()
        if sb_data is not None:
            return sb_data

    with get_db() as conn:
        settings = {r["key"]: r["value"] for r in conn.execute("SELECT key, value FROM app_settings").fetchall()}
        sections = [
            dict(r)
            for r in conn.execute(
                "SELECT section_key, title, subtitle, is_visible, position FROM home_sections WHERE is_visible = 1 ORDER BY position ASC"
            ).fetchall()
        ]
        banners = [
            dict(r)
            for r in conn.execute(
                "SELECT id, title, subtitle, arati_time, action_target FROM home_banners WHERE is_active = 1 ORDER BY position ASC"
            ).fetchall()
        ]
        verse_row = conn.execute(
            "SELECT reference, sanskrit, transliteration, translation, purport, language FROM scriptures WHERE is_verse_of_the_day = 1 LIMIT 1"
        ).fetchone()
        if verse_row is None:
            verse_row = conn.execute(
                "SELECT reference, sanskrit, transliteration, translation, purport, language FROM scriptures LIMIT 1"
            ).fetchone()
        scriptures = [
            dict(r)
            for r in conn.execute(
                "SELECT id, scripture_type, reference, sanskrit, transliteration, translation, purport, language, is_verse_of_the_day FROM scriptures ORDER BY is_verse_of_the_day DESC, id DESC"
            ).fetchall()
        ]
        courses = [
            dict(r)
            for r in conn.execute(
                "SELECT id, title, category, level, access_type, description FROM courses WHERE status = 'Published' ORDER BY id DESC"
            ).fetchall()
        ]
        for c in courses:
            c["lessons"] = [
                dict(l)
                for l in conn.execute(
                    "SELECT id, course_id, title, description, media_type, media_url, duration_minutes, position FROM course_lessons WHERE course_id = ? ORDER BY position ASC",
                    (c["id"],),
                ).fetchall()
            ]
        events = [
            dict(r)
            for r in conn.execute(
                "SELECT id, title, event_type, event_date, event_time, location, description, registration_enabled FROM events WHERE is_published = 1 ORDER BY event_date ASC"
            ).fetchall()
        ]

    return {
        "source": "local_sqlite",
        "app_settings": settings,
        "home_sections": sections,
        "banners": banners,
        "verse_of_the_day": dict(verse_row) if verse_row else None,
        "scriptures": scriptures,
        "courses": courses,
        "events": events,
        "announcements": [],
        "books": [],
    }


@app.post("/api/mobile/register-devotee")
def mobile_register_devotee(payload: DevoteeUserPayload) -> dict[str, Any]:
    with get_db() as conn:
        cur = conn.execute(
            """
            INSERT INTO devotee_users
            (full_name, mobile_number, spiritual_name, city, spiritual_journey, daily_japa_rounds, preferred_language, status, mentor_name, sadhana_consent, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'active', '', ?, ?)
            """,
            (
                payload.full_name.strip(),
                payload.mobile_number.strip(),
                payload.spiritual_name.strip(),
                payload.city.strip(),
                payload.spiritual_journey,
                payload.daily_japa_rounds,
                payload.preferred_language,
                1 if payload.sadhana_consent else 0,
                utc_now_iso(),
            ),
        )
        new_id = cur.lastrowid
    return {"id": new_id, "status": "synced"}


@app.post("/api/mobile/events/{event_id}/register")
def mobile_register_event(event_id: int, payload: MobileEventRegisterPayload) -> dict[str, Any]:
    with get_db() as conn:
        ev = conn.execute("SELECT id, registration_enabled FROM events WHERE id = ?", (event_id,)).fetchone()
        if ev is None or not ev["registration_enabled"]:
            raise HTTPException(status_code=404, detail="Event registration unavailable")
        cur = conn.execute(
            """
            INSERT INTO event_registrations (event_id, devotee_name, mobile_number, attended, registered_at)
            VALUES (?, ?, ?, 0, ?)
            """,
            (event_id, payload.devotee_name.strip(), payload.mobile_number.strip(), utc_now_iso()),
        )
        reg_id = cur.lastrowid
    return {"registration_id": reg_id, "status": "registered"}


def _normalize_mobile_10(mobile: str) -> str:
    digits = "".join(ch for ch in (mobile or "") if ch.isdigit())
    if len(digits) < 10 or len(digits) > 15:
        return ""
    return digits[-10:]


def _find_profile_by_mobile(sb: Any, norm_10: str, exclude_user_id: str | None = None) -> dict[str, Any] | None:
    if not norm_10:
        return None
    rows = sb.table("user_profiles").select("*").execute().data or []
    for r in rows:
        if exclude_user_id and str(r.get("id", "")) == str(exclude_user_id):
            continue
        if _normalize_mobile_10(str(r.get("mobile_number", ""))) == norm_10:
            return r
    return None


@app.post("/api/mobile/check-mobile-available")
def mobile_check_available(payload: MobileCheckPayload) -> dict[str, Any]:
    norm_10 = _normalize_mobile_10(payload.mobile_number)
    if not norm_10:
        raise HTTPException(status_code=400, detail="Please enter a valid 10-digit mobile number.")
    if not is_supabase_configured():
        return {"available": True, "mobile_10": norm_10}
    sb = get_supabase_admin()
    if sb is None:
        return {"available": True, "mobile_10": norm_10}
    existing = _find_profile_by_mobile(sb, norm_10, exclude_user_id=payload.exclude_user_id.strip() or None)
    return {"available": existing is None, "mobile_10": norm_10}


@app.post("/api/mobile/login-with-mobile")
def mobile_login_with_mobile(payload: MobileLoginPayload) -> dict[str, Any]:
    norm_10 = _normalize_mobile_10(payload.mobile_number)
    if not norm_10:
        raise HTTPException(status_code=400, detail="Please enter a valid mobile number.")
    if not payload.password:
        raise HTTPException(status_code=400, detail="Please enter your password.")

    if not is_supabase_configured():
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")

    sb = get_supabase_admin()
    if sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")

    matched = _find_profile_by_mobile(sb, norm_10)
    if matched is None or not str(matched.get("email", "")).strip():
        raise HTTPException(
            status_code=404,
            detail="No account found with this mobile number. Please register first.",
        )

    if matched.get("status") == "suspended":
        raise HTTPException(status_code=403, detail="Your account has been suspended. Please contact temple admin.")

    auth_sb = create_supabase_auth_client()
    if auth_sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")

    try:
        auth_res = auth_sb.auth.sign_in_with_password(
            {"email": matched["email"].strip(), "password": payload.password}
        )
    except Exception:
        raise HTTPException(status_code=401, detail="Incorrect password. Please try again.")

    if not auth_res.session:
        raise HTTPException(status_code=401, detail="Incorrect password. Please try again.")

    return {
        "user_id": auth_res.user.id,
        "access_token": auth_res.session.access_token,
        "refresh_token": auth_res.session.refresh_token,
        "profile": matched,
    }


@app.delete("/api/mobile/account")
def mobile_delete_account(authorization: str | None = Header(default=None)) -> dict[str, str]:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Supabase access token")
    token = authorization.removeprefix("Bearer ").strip()
    if not is_supabase_configured():
        return {"status": "deleted_local"}
    deleted = delete_supabase_user_by_jwt(token)
    if not deleted:
        raise HTTPException(status_code=401, detail="Invalid or expired user token")
    return {"status": "deleted"}


# ---------- Public Devotee Website Auth & Event Registration ----------

def _get_web_user_from_header(authorization: str | None) -> tuple[dict[str, Any], str]:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Please sign in to continue.")
    token = authorization.removeprefix("Bearer ").strip()
    if not is_supabase_configured():
        raise HTTPException(status_code=503, detail="Supabase is not connected yet (Preview Mode).")
    auth_sb = create_supabase_auth_client()
    sb = get_supabase_admin()
    if auth_sb is None or sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")
    try:
        u_res = auth_sb.auth.get_user(token)
        user = getattr(u_res, "user", None)
    except Exception:
        raise HTTPException(status_code=401, detail="Session expired. Please sign in again.")
    if not user:
        raise HTTPException(status_code=401, detail="Session expired. Please sign in again.")
    rows = sb.table("user_profiles").select("*").eq("id", user.id).limit(1).execute().data or []
    profile = rows[0] if rows else {"id": user.id, "email": user.email or "", "full_name": (user.user_metadata or {}).get("full_name", "Devotee")}
    return profile, user.id


@app.get("/api/web/status")
def web_status() -> dict[str, Any]:
    return {
        "supabase_connected": is_supabase_configured(),
        "mode": "live" if is_supabase_configured() else "preview",
    }


@app.post("/api/web/auth/register")
def web_register(payload: WebRegisterRequest) -> dict[str, Any]:
    full_name = payload.full_name.strip()
    email = payload.email.strip().lower()
    digits = "".join(ch for ch in payload.mobile_number if ch.isdigit())
    if len(full_name) < 2:
        raise HTTPException(status_code=400, detail="Please enter your full name.")
    if not email or "@" not in email:
        raise HTTPException(status_code=400, detail="Please enter a valid email address.")
    if len(digits) < 10 or len(digits) > 15:
        raise HTTPException(status_code=400, detail="Please enter a valid mobile number (10 digits).")
    if len(payload.password) < 8:
        raise HTTPException(status_code=400, detail="Password must be at least 8 characters long.")
    if payload.confirm_password and payload.password != payload.confirm_password:
        raise HTTPException(status_code=400, detail="Password and confirmation do not match.")

    if not is_supabase_configured():
        raise HTTPException(
            status_code=503,
            detail="Supabase is not connected yet. Please configure SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY on Vercel.",
        )

    sb = get_supabase_admin()
    auth_sb = create_supabase_auth_client()
    if sb is None or auth_sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")

    # Prevent duplicate accounts with the same normalized 10-digit mobile number
    norm_10 = _normalize_mobile_10(payload.mobile_number)
    if not norm_10:
        raise HTTPException(status_code=400, detail="Please enter a valid mobile number (10 digits).")
    if _find_profile_by_mobile(sb, norm_10) is not None:
        raise HTTPException(
            status_code=409,
            detail="This mobile number is already registered with another account. Please sign in or use a different number.",
        )

    try:
        created = sb.auth.admin.create_user(
            {
                "email": email,
                "password": payload.password,
                "email_confirm": True,
                "user_metadata": {"full_name": full_name},
            }
        )
        user_id = created.user.id if created and created.user else None
    except Exception as exc:
        msg = str(exc)
        if "already been registered" in msg.lower() or "already exists" in msg.lower():
            raise HTTPException(status_code=409, detail="This email is already registered. Please sign in instead.")
        raise HTTPException(status_code=400, detail=f"Could not create account: {msg}")

    if not user_id:
        raise HTTPException(status_code=500, detail="Could not create user account.")

    profile_payload = {
        "id": user_id,
        "email": email,
        "full_name": full_name,
        "mobile_number": payload.mobile_number.strip(),
        "mobile_verified": False,
        "spiritual_name": payload.spiritual_name.strip(),
        "city": payload.city.strip(),
        "country": "India",
        "spiritual_journey": payload.spiritual_journey or "New to spirituality",
        "daily_japa_rounds": payload.daily_japa_rounds or "4 rounds",
        "preferred_language": payload.preferred_language or "English",
        "registration_completed": True,
        "status": "active",
    }
    try:
        sb.table("user_profiles").upsert(profile_payload).execute()
    except Exception:
        # Fallback with minimal core columns if optional columns differ
        sb.table("user_profiles").upsert(
            {
                "id": user_id,
                "email": email,
                "full_name": full_name,
                "mobile_number": payload.mobile_number.strip(),
                "city": payload.city.strip(),
                "spiritual_journey": payload.spiritual_journey or "New to spirituality",
                "daily_japa_rounds": payload.daily_japa_rounds or "4 rounds",
                "preferred_language": payload.preferred_language or "English",
                "status": "active",
            }
        ).execute()

    try:
        session_res = auth_sb.auth.sign_in_with_password({"email": email, "password": payload.password})
        return {
            "access_token": session_res.session.access_token,
            "refresh_token": session_res.session.refresh_token,
            "profile": profile_payload,
        }
    except Exception:
        return {"access_token": "", "refresh_token": "", "profile": profile_payload}


@app.post("/api/web/auth/login")
def web_login(payload: WebLoginRequest) -> dict[str, Any]:
    identifier = payload.identifier.strip()
    if not identifier:
        raise HTTPException(status_code=400, detail="Please enter your email address or mobile number.")
    if not payload.password:
        raise HTTPException(status_code=400, detail="Please enter your password.")
    if not is_supabase_configured():
        raise HTTPException(
            status_code=503,
            detail="Supabase is not connected yet. Connect Supabase to sign in with a registered account.",
        )

    sb = get_supabase_admin()
    auth_sb = create_supabase_auth_client()
    if sb is None or auth_sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")

    email_to_use = identifier.lower()
    if "@" not in identifier:
        norm_10 = _normalize_mobile_10(identifier)
        if not norm_10:
            raise HTTPException(status_code=400, detail="Please enter a valid email address or mobile number.")
        matched = _find_profile_by_mobile(sb, norm_10)
        if not matched or not matched.get("email"):
            raise HTTPException(
                status_code=404,
                detail="No account found with this mobile number. Please register first.",
            )
        if matched.get("status") == "suspended":
            raise HTTPException(status_code=403, detail="Your account is suspended. Please contact the temple admin.")
        email_to_use = matched["email"].strip().lower()
    else:
        existing_email = (
            sb.table("user_profiles")
            .select("id,email,status")
            .ilike("email", email_to_use)
            .limit(1)
            .execute()
            .data
            or []
        )
        if not existing_email:
            raise HTTPException(
                status_code=404,
                detail="No account found with this email address. Please register first.",
            )
        if existing_email[0].get("status") == "suspended":
            raise HTTPException(status_code=403, detail="Your account is suspended. Please contact the temple admin.")

    try:
        auth_res = auth_sb.auth.sign_in_with_password({"email": email_to_use, "password": payload.password})
    except Exception:
        raise HTTPException(status_code=401, detail="Incorrect password. Please try again.")

    if not auth_res or not auth_res.session or not auth_res.user:
        raise HTTPException(status_code=401, detail="Incorrect credentials. Please try again.")

    rows = sb.table("user_profiles").select("*").eq("id", auth_res.user.id).limit(1).execute().data or []
    profile = rows[0] if rows else {
        "id": auth_res.user.id,
        "email": auth_res.user.email or email_to_use,
        "full_name": (auth_res.user.user_metadata or {}).get("full_name", "Devotee"),
        "status": "active",
    }
    if profile.get("status") == "suspended":
        raise HTTPException(status_code=403, detail="Your account is suspended. Please contact the temple admin.")

    return {
        "access_token": auth_res.session.access_token,
        "refresh_token": auth_res.session.refresh_token,
        "profile": profile,
    }


@app.post("/api/web/auth/refresh")
def web_refresh(payload: RefreshRequest) -> dict[str, Any]:
    if not payload.refresh_token.strip():
        raise HTTPException(status_code=400, detail="Refresh token required.")
    if not is_supabase_configured():
        raise HTTPException(status_code=401, detail="Session refresh unavailable.")
    auth_sb = create_supabase_auth_client()
    sb = get_supabase_admin()
    if auth_sb is None or sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")
    try:
        res = auth_sb.auth.refresh_session(payload.refresh_token.strip())
    except Exception:
        raise HTTPException(status_code=401, detail="Session expired. Please sign in again.")
    if not res or not res.session or not res.user:
        raise HTTPException(status_code=401, detail="Session expired. Please sign in again.")
    rows = sb.table("user_profiles").select("*").eq("id", res.user.id).limit(1).execute().data or []
    profile = rows[0] if rows else {"id": res.user.id, "email": res.user.email or "", "full_name": "Devotee"}
    return {
        "access_token": res.session.access_token,
        "refresh_token": res.session.refresh_token,
        "profile": profile,
    }


@app.get("/api/web/auth/me")
def web_me(authorization: str | None = Header(default=None)) -> dict[str, Any]:
    profile, _ = _get_web_user_from_header(authorization)
    return {"profile": profile}


@app.put("/api/web/auth/profile")
def web_update_profile(
    payload: WebProfileUpdateRequest,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    profile, user_id = _get_web_user_from_header(authorization)
    full_name = payload.full_name.strip()
    if len(full_name) < 2:
        raise HTTPException(status_code=400, detail="Full name is required.")
    updates = {
        "full_name": full_name,
        "mobile_number": payload.mobile_number.strip(),
        "city": payload.city.strip(),
        "spiritual_name": payload.spiritual_name.strip(),
        "spiritual_journey": payload.spiritual_journey,
        "daily_japa_rounds": payload.daily_japa_rounds,
        "preferred_language": payload.preferred_language,
    }
    sb = get_supabase_admin()
    if sb is not None:
        if payload.mobile_number.strip():
            norm_10 = _normalize_mobile_10(payload.mobile_number)
            if not norm_10:
                raise HTTPException(status_code=400, detail="Please enter a valid 10-digit mobile number.")
            if _find_profile_by_mobile(sb, norm_10, exclude_user_id=user_id) is not None:
                raise HTTPException(
                    status_code=409,
                    detail="This mobile number is already registered with another account.",
                )
        sb.table("user_profiles").update(updates).eq("id", user_id).execute()
    return {"profile": {**profile, **updates}}


@app.post("/api/web/auth/delete-account")
def web_delete_account(
    payload: WebDeleteAccountRequest,
    authorization: str | None = Header(default=None),
) -> dict[str, str]:
    profile, user_id = _get_web_user_from_header(authorization)
    if not payload.password:
        raise HTTPException(status_code=400, detail="Please enter your account password to delete your account.")
    email = str(profile.get("email", "")).strip()
    if not email:
        raise HTTPException(status_code=400, detail="Registered email not found for this account.")
    auth_sb = create_supabase_auth_client()
    sb = get_supabase_admin()
    if auth_sb is None or sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")
    try:
        verified = auth_sb.auth.sign_in_with_password({"email": email, "password": payload.password})
        if not verified or not verified.session:
            raise HTTPException(
                status_code=401,
                detail="Wrong password! Your account was NOT deleted. Please enter the correct password and try again.",
            )
    except HTTPException:
        raise
    except Exception:
        raise HTTPException(
            status_code=401,
            detail="Wrong password! Your account was NOT deleted. Please enter the correct password and try again.",
        )

    for table_name, col_name in [("sadhana_progress_cards", "user_id"), ("user_profiles", "id")]:
        try:
            sb.table(table_name).delete().eq(col_name, user_id).execute()
        except Exception:
            pass
    try:
        sb.auth.admin.delete_user(user_id)
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Could not permanently delete account: {exc}")
    return {"status": "deleted", "message": "Your account has been permanently deleted."}


@app.post("/api/web/auth/forgot-password")
def web_forgot_password(payload: ForgotPasswordRequest, request: Request) -> dict[str, str]:
    email = payload.email.strip().lower()
    if not email or "@" not in email:
        raise HTTPException(status_code=400, detail="Please enter a valid registered email address.")
    if not is_supabase_configured():
        raise HTTPException(
            status_code=503,
            detail="Email password reset requires Supabase to be connected.",
        )
    auth_sb = create_supabase_auth_client()
    if auth_sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")
    redirect_url = payload.redirect_to.strip()
    if not redirect_url or "localhost" in redirect_url or "127.0.0.1" in redirect_url:
        base = str(request.base_url).rstrip("/")
        if not base or "localhost" in base or "127.0.0.1" in base:
            base = "https://brajdhambhakticentre.vercel.app"
        redirect_url = base + "/"
    try:
        auth_sb.auth.reset_password_for_email(email, {"redirect_to": redirect_url})
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Could not send password reset email: {exc}")
    return {
        "status": "ok",
        "message": "If an account exists for this email, a password reset link has been sent. Please check your inbox.",
    }


@app.post("/api/web/auth/reset-password")
def web_reset_password(payload: ResetPasswordRequest) -> dict[str, str]:
    if len(payload.new_password) < 8:
        raise HTTPException(status_code=400, detail="New password must be at least 8 characters long.")
    if not payload.access_token.strip():
        raise HTTPException(status_code=400, detail="Invalid or expired password reset link.")
    if not is_supabase_configured():
        raise HTTPException(status_code=503, detail="Password reset requires Supabase to be connected.")
    sb = get_supabase_admin()
    auth_sb = create_supabase_auth_client()
    if sb is None or auth_sb is None:
        raise HTTPException(status_code=503, detail="Authentication service unavailable.")
    try:
        user_res = auth_sb.auth.get_user(payload.access_token.strip())
        user = getattr(user_res, "user", None)
    except Exception:
        raise HTTPException(status_code=401, detail="Recovery link is invalid or expired. Please request a new one.")
    if not user:
        raise HTTPException(status_code=401, detail="Recovery link is invalid or expired.")
    try:
        sb.auth.admin.update_user_by_id(user.id, {"password": payload.new_password})
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Could not update password: {exc}")
    return {"status": "password_updated", "message": "Password updated successfully! You can now sign in."}


@app.post("/api/web/events/{event_id}/register")
def web_register_event(event_id: int, payload: MobileEventRegisterPayload) -> dict[str, Any]:
    name = payload.devotee_name.strip()
    digits = "".join(ch for ch in payload.mobile_number if ch.isdigit())
    if len(name) < 2:
        raise HTTPException(status_code=400, detail="Please enter your full name.")
    if len(digits) < 10:
        raise HTTPException(status_code=400, detail="Please enter a valid mobile number.")

    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                res = (
                    sb.table("event_registrations")
                    .insert(
                        {
                            "event_id": event_id,
                            "devotee_name": name,
                            "mobile_number": payload.mobile_number.strip(),
                            "attended": False,
                        }
                    )
                    .execute()
                    .data
                    or []
                )
                return {"registration_id": res[0].get("id") if res else None, "status": "registered"}
            except Exception as exc:
                raise HTTPException(status_code=400, detail=f"Could not register for event: {exc}")

    return mobile_register_event(event_id, payload)


# ---------- Leaderboard (2026 Annual Ranking) ----------

def _format_leaderboard(rows: list[dict[str, Any]]) -> list[dict[str, Any]]:
    sorted_rows = sorted(rows, key=lambda r: int(r.get("total_score", 0)), reverse=True)
    out = []
    for idx, r in enumerate(sorted_rows, start=1):
        score = int(r.get("total_score", 0))
        total_days = max(1, int(r.get("total_days", 365)))
        pct = round(score / total_days, 2)
        out.append(
            {
                "id": r.get("id"),
                "year": int(r.get("year", 2026)),
                "rank": idx,
                "devotee_name": r.get("devotee_name", ""),
                "total_score": score,
                "recorded_days": int(r.get("recorded_days", 0)),
                "total_days": total_days,
                "annual_percentage": pct,
                "avatar_url": r.get("avatar_url", "") or "",
            }
        )
    return out


@app.get("/api/leaderboard")
def get_public_leaderboard(year: int = Query(default=2026)) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                rows = (
                    sb.table("leaderboard_entries")
                    .select("id,year,devotee_name,total_score,recorded_days,total_days,avatar_url")
                    .eq("year", year)
                    .order("total_score", desc=True)
                    .execute()
                    .data
                    or []
                )
                if rows:
                    return {
                        "year": year,
                        "source": "supabase",
                        "count": len(rows),
                        "entries": _format_leaderboard(rows),
                    }
            except Exception:
                pass

    with get_db() as conn:
        rows = [
            dict(r)
            for r in conn.execute(
                "SELECT id, year, devotee_name, total_score, recorded_days, total_days, avatar_url FROM leaderboard_entries WHERE year = ? ORDER BY total_score DESC",
                (year,),
            ).fetchall()
        ]
    return {
        "year": year,
        "source": "local_seed",
        "count": len(rows),
        "entries": _format_leaderboard(rows),
    }


@app.get("/api/admin/leaderboard")
def admin_get_leaderboard(
    year: int = Query(default=2026),
    _: dict = Depends(require_permission("dashboard", "view")),
) -> dict[str, Any]:
    return get_public_leaderboard(year=year)


@app.post("/api/admin/leaderboard")
def admin_create_leaderboard_entry(
    payload: LeaderboardEntryPayload,
    admin: dict = Depends(require_permission("home", "create")),
) -> dict[str, Any]:
    name = payload.devotee_name.strip()
    if not name:
        raise HTTPException(status_code=400, detail="Devotee name is required")
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                res = sb.table("leaderboard_entries").insert(
                    {
                        "year": payload.year,
                        "devotee_name": name,
                        "total_score": payload.total_score,
                        "recorded_days": payload.recorded_days,
                        "total_days": max(1, payload.total_days),
                        "avatar_url": payload.avatar_url.strip(),
                    }
                ).execute().data or []
                log_audit(admin["email"], admin["role"], "CREATE", "leaderboard", name, f"Added score {payload.total_score}")
                return res[0] if res else {"status": "created"}
            except Exception:
                pass
    with get_db() as conn:
        cur = conn.execute(
            "INSERT INTO leaderboard_entries (year, devotee_name, total_score, recorded_days, total_days, avatar_url, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
            (payload.year, name, payload.total_score, payload.recorded_days, max(1, payload.total_days), payload.avatar_url.strip(), utc_now_iso()),
        )
        new_id = cur.lastrowid
    log_audit(admin["email"], admin["role"], "CREATE", "leaderboard", str(new_id), f"Added {name} ({payload.total_score})")
    return {"id": new_id, "status": "created"}


@app.put("/api/admin/leaderboard/{entry_id}")
def admin_update_leaderboard_entry(
    entry_id: int,
    payload: LeaderboardEntryPayload,
    admin: dict = Depends(require_permission("home", "edit")),
) -> dict[str, Any]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                sb.table("leaderboard_entries").update(
                    {
                        "devotee_name": payload.devotee_name.strip(),
                        "total_score": payload.total_score,
                        "recorded_days": payload.recorded_days,
                        "total_days": max(1, payload.total_days),
                        "avatar_url": payload.avatar_url.strip(),
                    }
                ).eq("id", entry_id).execute()
                log_audit(admin["email"], admin["role"], "UPDATE", "leaderboard", str(entry_id), f"Updated {payload.devotee_name} ({payload.total_score})")
                return {"status": "updated"}
            except Exception:
                pass
    with get_db() as conn:
        conn.execute(
            "UPDATE leaderboard_entries SET devotee_name = ?, total_score = ?, recorded_days = ?, total_days = ?, avatar_url = ?, updated_at = ? WHERE id = ?",
            (payload.devotee_name.strip(), payload.total_score, payload.recorded_days, max(1, payload.total_days), payload.avatar_url.strip(), utc_now_iso(), entry_id),
        )
    return {"status": "updated"}


@app.delete("/api/admin/leaderboard/{entry_id}")
def admin_delete_leaderboard_entry(
    entry_id: int,
    admin: dict = Depends(require_permission("home", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                sb.table("leaderboard_entries").delete().eq("id", entry_id).execute()
                log_audit(admin["email"], admin["role"], "DELETE", "leaderboard", str(entry_id), "Deleted leaderboard entry")
                return {"status": "deleted"}
            except Exception:
                pass
    with get_db() as conn:
        conn.execute("DELETE FROM leaderboard_entries WHERE id = ?", (entry_id,))
    return {"status": "deleted"}


# ---------- Daily Sadhana Progress Cards ----------

def _calc_sadhana_total(p: SadhanaProgressCardPayload) -> int:
    for field in ("get_up", "prev_sleep", "day_sleep", "rounds_by_730", "total_rounds", "completion_16_time", "book_reading", "lecture_hearing", "self_study"):
        v = getattr(p, field)
        if v < 0 or v > 5:
            raise HTTPException(status_code=400, detail=f"{field} must be between 0 and 5")
    for field in ("taking_bath", "japa_attendance", "same_day_filled", "ramayan_9pm"):
        v = getattr(p, field)
        if v not in (0, 5):
            raise HTTPException(status_code=400, detail=f"{field} must be 0 or 5")
    return (
        p.get_up + p.prev_sleep + p.day_sleep + p.taking_bath + p.japa_attendance
        + p.rounds_by_730 + p.total_rounds + p.completion_16_time + p.book_reading
        + p.lecture_hearing + p.self_study + p.same_day_filled + p.ramayan_9pm
    )


@app.get("/api/sadhana/progress")
def get_sadhana_progress(
    month: str = Query(default=""),
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    _, user_id = _get_web_user_from_header(authorization)
    rows: list[dict[str, Any]] = []
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                q = sb.table("sadhana_progress_cards").select("*").eq("user_id", user_id).order("entry_date", desc=True)
                rows = q.execute().data or []
            except Exception:
                rows = []
    if not rows:
        with get_db() as conn:
            rows = [
                dict(r)
                for r in conn.execute(
                    "SELECT * FROM sadhana_progress_cards WHERE user_id = ? ORDER BY entry_date DESC",
                    (user_id,),
                ).fetchall()
            ]
    if month and len(month) == 7:
        rows = [r for r in rows if str(r.get("entry_date", "")).startswith(month)]
    total_score = sum(int(r.get("total_score", 0)) for r in rows)
    days_filled = len(rows)
    avg_score = round(total_score / days_filled, 1) if days_filled > 0 else 0.0
    return {
        "user_id": user_id,
        "days_filled": days_filled,
        "total_score": total_score,
        "max_score_per_day": 65,
        "avg_score": avg_score,
        "entries": rows,
    }


@app.post("/api/sadhana/progress")
def save_sadhana_progress(
    payload: SadhanaProgressCardPayload,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    _, user_id = _get_web_user_from_header(authorization)
    total = _calc_sadhana_total(payload)
    date_str = payload.entry_date.strip()[:10]
    if len(date_str) != 10:
        raise HTTPException(status_code=400, detail="entry_date must be YYYY-MM-DD")

    record = {
        "user_id": user_id,
        "entry_date": date_str,
        "get_up": payload.get_up,
        "prev_sleep": payload.prev_sleep,
        "day_sleep": payload.day_sleep,
        "taking_bath": payload.taking_bath,
        "japa_attendance": payload.japa_attendance,
        "rounds_by_730": payload.rounds_by_730,
        "total_rounds": payload.total_rounds,
        "completion_16_time": payload.completion_16_time,
        "book_reading": payload.book_reading,
        "lecture_hearing": payload.lecture_hearing,
        "self_study": payload.self_study,
        "same_day_filled": payload.same_day_filled,
        "ramayan_9pm": payload.ramayan_9pm,
    }

    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is None:
            raise HTTPException(status_code=503, detail="Database connection unavailable.")
        try:
            existing = (
                sb.table("sadhana_progress_cards")
                .select("id")
                .eq("user_id", user_id)
                .eq("entry_date", date_str)
                .limit(1)
                .execute()
                .data
                or []
            )
            if existing:
                raise HTTPException(
                    status_code=409,
                    detail=f"Progress card for {date_str} is already submitted and cannot be repeated.",
                )
            sb.table("sadhana_progress_cards").insert(record).execute()
            return {"status": "saved", "entry_date": date_str, "total_score": total, "max_score": 65, "source": "supabase"}
        except HTTPException:
            raise
        except Exception as exc:
            raise HTTPException(
                status_code=500,
                detail=f"Could not save to database. Please run SQL migration 011_sadhana_progress_cards.sql in Supabase. ({exc})",
            )

    with get_db() as conn:
        exists_local = conn.execute(
            "SELECT id FROM sadhana_progress_cards WHERE user_id = ? AND entry_date = ?",
            (user_id, date_str),
        ).fetchone()
        if exists_local is not None:
            raise HTTPException(
                status_code=409,
                detail=f"Progress card for {date_str} is already submitted and cannot be repeated.",
            )
        conn.execute(
            """
            INSERT INTO sadhana_progress_cards (
                user_id, entry_date, get_up, prev_sleep, day_sleep, taking_bath, japa_attendance,
                rounds_by_730, total_rounds, completion_16_time, book_reading, lecture_hearing,
                self_study, same_day_filled, ramayan_9pm, total_score, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                user_id, date_str, payload.get_up, payload.prev_sleep, payload.day_sleep,
                payload.taking_bath, payload.japa_attendance, payload.rounds_by_730,
                payload.total_rounds, payload.completion_16_time, payload.book_reading,
                payload.lecture_hearing, payload.self_study, payload.same_day_filled,
                payload.ramayan_9pm, total, utc_now_iso(),
            ),
        )
    return {"status": "saved", "entry_date": date_str, "total_score": total, "max_score": 65, "source": "local"}


@app.get("/api/admin/sadhana-cards")
def admin_list_sadhana_cards(
    user_id: str = Query(default=""),
    entry_date: str = Query(default=""),
    _: dict = Depends(require_permission("users", "view")),
) -> list[dict[str, Any]]:
    users_map: dict[str, dict[str, Any]] = {}
    cards: list[dict[str, Any]] = []
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                for u in (sb.table("user_profiles").select("id,full_name,email,mobile_number").execute().data or []):
                    users_map[str(u.get("id", ""))] = u
            except Exception:
                pass
            try:
                q = sb.table("sadhana_progress_cards").select("*").order("entry_date", desc=True)
                if user_id.strip():
                    q = q.eq("user_id", user_id.strip())
                if entry_date.strip():
                    q = q.eq("entry_date", entry_date.strip())
                cards = q.execute().data or []
            except Exception as exc:
                raise HTTPException(
                    status_code=500,
                    detail=f"Could not read sadhana_progress_cards from Supabase. Ensure SQL migration 011_sadhana_progress_cards.sql is run. ({exc})",
                )
    else:
        sql = "SELECT * FROM sadhana_progress_cards WHERE 1=1"
        params: list[Any] = []
        if user_id.strip():
            sql += " AND user_id = ?"
            params.append(user_id.strip())
        if entry_date.strip():
            sql += " AND entry_date = ?"
            params.append(entry_date.strip())
        sql += " ORDER BY entry_date DESC"
        with get_db() as conn:
            cards = [dict(r) for r in conn.execute(sql, params).fetchall()]

    out = []
    for c in cards:
        u = users_map.get(str(c.get("user_id", "")), {})
        out.append(
            {
                **c,
                "devotee_name": u.get("full_name", "") or "Devotee",
                "devotee_email": u.get("email", ""),
                "devotee_mobile": u.get("mobile_number", ""),
            }
        )
    return out


@app.put("/api/admin/sadhana-cards/{card_id}")
def admin_update_sadhana_card(
    card_id: int,
    payload: SadhanaProgressCardPayload,
    admin: dict = Depends(require_permission("users", "edit")),
) -> dict[str, Any]:
    total = _calc_sadhana_total(payload)
    updates = {
        "entry_date": payload.entry_date.strip()[:10],
        "get_up": payload.get_up,
        "prev_sleep": payload.prev_sleep,
        "day_sleep": payload.day_sleep,
        "taking_bath": payload.taking_bath,
        "japa_attendance": payload.japa_attendance,
        "rounds_by_730": payload.rounds_by_730,
        "total_rounds": payload.total_rounds,
        "completion_16_time": payload.completion_16_time,
        "book_reading": payload.book_reading,
        "lecture_hearing": payload.lecture_hearing,
        "self_study": payload.self_study,
        "same_day_filled": payload.same_day_filled,
        "ramayan_9pm": payload.ramayan_9pm,
    }
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                sb.table("sadhana_progress_cards").update(updates).eq("id", card_id).execute()
                log_audit(admin["email"], admin["role"], "UPDATE", "sadhana_card", str(card_id), f"Updated score to {total}/65")
                return {"status": "updated", "total_score": total}
            except Exception:
                pass
    with get_db() as conn:
        conn.execute(
            """
            UPDATE sadhana_progress_cards SET
                entry_date=?, get_up=?, prev_sleep=?, day_sleep=?, taking_bath=?, japa_attendance=?,
                rounds_by_730=?, total_rounds=?, completion_16_time=?, book_reading=?, lecture_hearing=?,
                self_study=?, same_day_filled=?, ramayan_9pm=?, total_score=?, updated_at=?
            WHERE id=?
            """,
            (
                updates["entry_date"], payload.get_up, payload.prev_sleep, payload.day_sleep,
                payload.taking_bath, payload.japa_attendance, payload.rounds_by_730,
                payload.total_rounds, payload.completion_16_time, payload.book_reading,
                payload.lecture_hearing, payload.self_study, payload.same_day_filled,
                payload.ramayan_9pm, total, utc_now_iso(), card_id,
            ),
        )
    return {"status": "updated", "total_score": total}


@app.delete("/api/admin/sadhana-cards/{card_id}")
def admin_delete_sadhana_card(
    card_id: int,
    admin: dict = Depends(require_permission("users", "delete")),
) -> dict[str, str]:
    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is not None:
            try:
                sb.table("sadhana_progress_cards").delete().eq("id", card_id).execute()
                log_audit(admin["email"], admin["role"], "DELETE", "sadhana_card", str(card_id), "Deleted progress card")
                return {"status": "deleted"}
            except Exception:
                pass
    with get_db() as conn:
        conn.execute("DELETE FROM sadhana_progress_cards WHERE id = ?", (card_id,))
    return {"status": "deleted"}


# ---------- Static Web Site & Admin Panel Serving ----------

if STATIC_DIR.exists():
    app.mount("/static", StaticFiles(directory=str(STATIC_DIR)), name="static")


@app.get("/")
@app.get("/api/index")
def serve_public_site() -> FileResponse:
    site_path = STATIC_DIR / "site.html"
    if site_path.exists():
        return FileResponse(site_path)
    index_path = STATIC_DIR / "index.html"
    if not index_path.exists():
        raise HTTPException(status_code=404, detail="Web UI not found")
    return FileResponse(index_path)


@app.get("/admin")
@app.get("/admin/")
def serve_admin_panel() -> FileResponse:
    index_path = STATIC_DIR / "index.html"
    if not index_path.exists():
        raise HTTPException(status_code=404, detail="Admin Web UI not found")
    return FileResponse(index_path)
