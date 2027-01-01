from fastapi.testclient import TestClient

from app.auth import hash_password
from app.database import get_db, init_db, utc_now_iso
from app.main import app


def _seed_test_admins() -> None:
    init_db()
    sa_hash, sa_salt = hash_password("TestSuper@2026")
    cm_hash, cm_salt = hash_password("TestContent@2026")
    with get_db() as conn:
        for email, name, pw_hash, salt, role in [
            ("test-super@example.com", "Test Super Admin", sa_hash, sa_salt, "Super Admin"),
            ("test-content@example.com", "Test Content Manager", cm_hash, cm_salt, "Content Manager"),
        ]:
            existing = conn.execute("SELECT id FROM admin_users WHERE lower(email) = lower(?)", (email,)).fetchone()
            if existing:
                conn.execute(
                    "UPDATE admin_users SET password_hash = ?, salt = ?, role = ?, is_active = 1 WHERE id = ?",
                    (pw_hash, salt, role, existing["id"]),
                )
            else:
                conn.execute(
                    "INSERT INTO admin_users (email, full_name, password_hash, salt, role, is_active, created_at) VALUES (?, ?, ?, ?, ?, 1, ?)",
                    (email, name, pw_hash, salt, role, utc_now_iso()),
                )


def run_tests() -> None:
    with TestClient(app) as client:
        _seed_test_admins()

        # 1. Serve Public User-Facing Website at / (clean — no public /admin links) and Admin Panel at /admin
        site_res = client.get("/")
        assert site_res.status_code == 200
        assert "Brajdham Bhakti Centre" in site_res.text
        assert "site.js" in site_res.text
        assert "/admin" not in site_res.text

        res = client.get("/admin")
        assert res.status_code == 200
        assert "Brajdham Bhakti Centre" in res.text
        assert "HareKrishna@108" not in res.text
        assert "admin@brajdham.org" not in res.text

        web_status = client.get("/api/web/status")
        assert web_status.status_code == 200
        assert "mode" in web_status.json()

        bad_web_reg = client.post(
            "/api/web/events/1/register",
            json={"devotee_name": "Test Devotee", "mobile_number": "123"},
        )
        assert bad_web_reg.status_code == 400

        ok_web_reg = client.post(
            "/api/web/events/1/register",
            json={"devotee_name": "Radha Devotee", "mobile_number": "9876543210"},
        )
        assert ok_web_reg.status_code == 200
        assert ok_web_reg.json()["status"] == "registered"

        bad_web_login = client.post(
            "/api/web/auth/login",
            json={"identifier": "", "password": "Password123"},
        )
        assert bad_web_login.status_code == 400

        # 2. Super Admin Login
        login = client.post(
            "/api/admin/login",
            json={"email": "test-super@example.com", "password": "TestSuper@2026"},
        )
        assert login.status_code == 200
        token = login.json()["token"]
        headers = {"Authorization": f"Bearer {token}"}

        # 3. Profile Update & Change Password
        prof = client.put(
            "/api/admin/profile",
            headers=headers,
            json={"full_name": "Vikas Singh Test", "avatar_url": ""},
        )
        assert prof.status_code == 200
        assert prof.json()["admin"]["full_name"] == "Vikas Singh Test"

        bad_cp = client.post(
            "/api/admin/change-password",
            headers=headers,
            json={"old_password": "WrongPassword", "new_password": "NewStrong@2026", "confirm_password": "NewStrong@2026"},
        )
        assert bad_cp.status_code == 400

        ok_cp = client.post(
            "/api/admin/change-password",
            headers=headers,
            json={"old_password": "TestSuper@2026", "new_password": "NewStrong@2026", "confirm_password": "NewStrong@2026"},
        )
        assert ok_cp.status_code == 200

        relogin = client.post(
            "/api/admin/login",
            json={"email": "test-super@example.com", "password": "NewStrong@2026"},
        )
        assert relogin.status_code == 200
        headers = {"Authorization": f"Bearer {relogin.json()['token']}"}

        # 4. Dashboard KPIs & Admin Accounts Listing
        dash = client.get("/api/admin/dashboard", headers=headers)
        assert dash.status_code == 200
        assert dash.json()["kpis"]["total_users"] >= 4
        assert "total_books" in dash.json()["kpis"]

        admins_list = client.get("/api/admin/admins", headers=headers)
        assert admins_list.status_code == 200
        assert len(admins_list.json()) >= 2
        assert any(a["email"] == "test-super@example.com" for a in admins_list.json())

        # 5. RBAC check: Content Manager cannot delete users (403)
        cm_login = client.post(
            "/api/admin/login",
            json={"email": "test-content@example.com", "password": "TestContent@2026"},
        )
        assert cm_login.status_code == 200
        cm_headers = {"Authorization": f"Bearer {cm_login.json()['token']}"}
        forbidden = client.delete("/api/admin/users/1", headers=cm_headers)
        assert forbidden.status_code == 403

        # 6. CSV Export & Event QR Code PNG
        csv_res = client.get("/api/admin/users/export/csv", headers=headers)
        assert csv_res.status_code == 200
        assert "Full Name" in csv_res.text

        qr_res = client.get("/api/admin/events/1/qr", headers=headers)
        assert qr_res.status_code == 200
        assert qr_res.headers["content-type"] == "image/png"

        # 7. Public Mobile Sync Endpoint
        sync_res = client.get("/api/mobile/sync")
        assert sync_res.status_code == 200
        sync_json = sync_res.json()
        assert sync_json["verse_of_the_day"] is not None
        assert len(sync_json["banners"]) >= 1
        assert len(sync_json["events"]) >= 1

        # 8. Mobile Login Validation Checks
        bad_mob = client.post(
            "/api/mobile/login-with-mobile",
            json={"mobile_number": "123", "password": "Password1"},
        )
        assert bad_mob.status_code == 400
        assert bad_mob.json()["detail"] == "Please enter a valid mobile number."

        empty_pw = client.post(
            "/api/mobile/login-with-mobile",
            json={"mobile_number": "+919876543210", "password": ""},
        )
        assert empty_pw.status_code == 400
        assert empty_pw.json()["detail"] == "Please enter your password."

    print("ALL FASTAPI TESTS PASSED")


if __name__ == "__main__":
    run_tests()
