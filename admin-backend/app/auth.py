from __future__ import annotations

import hmac
import secrets
from fastapi import Depends, Header, HTTPException, status

from .database import get_db, hash_password, utc_now_iso
from .supabase_client import get_supabase_admin, is_supabase_configured

ALL_ROLES = [
    "Super Admin",
    "Admin",
    "Content Manager",
    "Course Instructor",
    "Spiritual Mentor",
    "Event Manager",
    "Seva Coordinator",
]

ROLE_PERMISSIONS: dict[str, dict[str, set[str]]] = {
    "Super Admin": {
        "dashboard": {"view"},
        "users": {"view", "create", "edit", "delete", "export"},
        "courses": {"view", "create", "edit", "delete", "publish"},
        "scriptures": {"view", "create", "edit", "delete", "publish"},
        "home": {"view", "create", "edit", "delete", "publish"},
        "events": {"view", "create", "edit", "delete", "publish", "export"},
        "settings": {"view", "edit"},
        "security": {"view", "create", "edit", "delete"},
    },
    "Admin": {
        "dashboard": {"view"},
        "users": {"view", "create", "edit", "export"},
        "courses": {"view", "create", "edit", "publish"},
        "scriptures": {"view", "create", "edit", "publish"},
        "home": {"view", "create", "edit", "publish"},
        "events": {"view", "create", "edit", "publish", "export"},
        "settings": {"view", "edit"},
        "security": {"view"},
    },
    "Content Manager": {
        "dashboard": {"view"},
        "courses": {"view", "create", "edit", "publish"},
        "scriptures": {"view", "create", "edit", "publish"},
        "home": {"view", "create", "edit", "publish"},
    },
    "Course Instructor": {
        "dashboard": {"view"},
        "courses": {"view", "create", "edit"},
    },
    "Spiritual Mentor": {
        "dashboard": {"view"},
        "users": {"view", "edit"},
    },
    "Event Manager": {
        "dashboard": {"view"},
        "events": {"view", "create", "edit", "publish", "export"},
    },
    "Seva Coordinator": {
        "dashboard": {"view"},
        "events": {"view", "edit"},
        "users": {"view"},
    },
}


def permissions_for_role(role: str) -> dict[str, list[str]]:
    return {mod: sorted(list(acts)) for mod, acts in ROLE_PERMISSIONS.get(role, {}).items()}


def verify_password(password: str, stored_hash: str, salt: str) -> bool:
    if not stored_hash or not salt:
        return False
    computed, _ = hash_password(password, salt)
    return hmac.compare_digest(computed, stored_hash)


def create_admin_session(admin_id: int) -> str:
    token = secrets.token_urlsafe(32)
    with get_db() as conn:
        conn.execute(
            "INSERT INTO admin_sessions (token, admin_id, created_at) VALUES (?, ?, ?)",
            (token, admin_id, utc_now_iso()),
        )
    return token


def log_audit(
    admin_email: str,
    role: str,
    action: str,
    entity_type: str,
    entity_id: str,
    details: str,
) -> None:
    try:
        if is_supabase_configured():
            sb = get_supabase_admin()
            if sb is not None:
                sb.table("admin_activity_logs").insert(
                    {
                        "admin_email": admin_email,
                        "role_name": role,
                        "action": action,
                        "entity_type": entity_type,
                        "entity_id": str(entity_id),
                        "details": details,
                    }
                ).execute()
                return
    except Exception:
        pass

    with get_db() as conn:
        conn.execute(
            """
            INSERT INTO audit_logs (admin_email, role, action, entity_type, entity_id, details, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (admin_email, role, action, entity_type, entity_id, details, utc_now_iso()),
        )


def _lookup_supabase_admin(user_id: str, email: str) -> dict | None:
    sb = get_supabase_admin()
    if sb is None:
        return None
    rows = (
        sb.table("admin_users")
        .select("*")
        .eq("auth_user_id", user_id)
        .limit(1)
        .execute()
        .data
        or []
    )
    if not rows and email:
        rows = (
            sb.table("admin_users")
            .select("*")
            .ilike("email", email.strip())
            .limit(1)
            .execute()
            .data
            or []
        )
        if rows and not rows[0].get("auth_user_id") and user_id:
            try:
                sb.table("admin_users").update({"auth_user_id": user_id}).eq("id", rows[0]["id"]).execute()
                rows[0]["auth_user_id"] = user_id
            except Exception:
                pass
    if not rows:
        return None
    row = rows[0]
    return {
        "id": row["id"],
        "auth_user_id": row.get("auth_user_id") or user_id,
        "email": row["email"],
        "full_name": row["full_name"],
        "role": row["role_name"],
        "avatar_url": row.get("avatar_url") or "",
        "is_active": bool(row.get("is_active", True)),
    }


def get_current_admin(authorization: str | None = Header(default=None)) -> dict:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or invalid Authorization header",
        )
    token = authorization.removeprefix("Bearer ").strip()

    if is_supabase_configured():
        sb = get_supabase_admin()
        if sb is None:
            raise HTTPException(status_code=503, detail="Supabase service unavailable")
        try:
            user_resp = sb.auth.get_user(token)
            sb_user = user_resp.user if user_resp else None
        except Exception:
            sb_user = None
        if sb_user is None:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Session expired. Please sign in again.",
            )
        admin = _lookup_supabase_admin(sb_user.id, sb_user.email or "")
        if admin is None or not admin["is_active"]:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="Admin access revoked or account inactive.",
            )
        return admin

    with get_db() as conn:
        row = conn.execute(
            """
            SELECT a.id, a.email, a.full_name, a.role, a.is_active
            FROM admin_sessions s
            JOIN admin_users a ON a.id = s.admin_id
            WHERE s.token = ?
            """,
            (token,),
        ).fetchone()
    if row is None or not row["is_active"]:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Session expired or admin account inactive",
        )
    res = dict(row)
    res.setdefault("avatar_url", "")
    res.setdefault("auth_user_id", str(res["id"]))
    return res


def has_permission(role: str, module: str, action: str) -> bool:
    return action in ROLE_PERMISSIONS.get(role, {}).get(module, set())


def require_permission(module: str, action: str):
    def checker(admin: dict = Depends(get_current_admin)) -> dict:
        if not has_permission(admin["role"], module, action):
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail=f"Role '{admin['role']}' lacks '{action}' permission for '{module}'",
            )
        return admin

    return checker
