from __future__ import annotations

import hmac
import secrets
from fastapi import Depends, Header, HTTPException, status

from .database import get_db, hash_password, utc_now_iso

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


def verify_password(password: str, stored_hash: str, salt: str) -> bool:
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
        from .supabase_client import get_supabase_admin, is_supabase_configured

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


def get_current_admin(authorization: str | None = Header(default=None)) -> dict:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or invalid Authorization header",
        )
    token = authorization.removeprefix("Bearer ").strip()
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
    return dict(row)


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
