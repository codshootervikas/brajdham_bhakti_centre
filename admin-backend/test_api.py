from fastapi.testclient import TestClient

from app.main import app


def run_tests() -> None:
    with TestClient(app) as client:
        # 1. Serve Admin Panel HTML
        res = client.get("/")
        assert res.status_code == 200
        assert "Brajdham Bhakti Centre" in res.text

        # 2. Super Admin Login
        login = client.post(
            "/api/admin/login",
            json={"email": "admin@brajdham.org", "password": "HareKrishna@108"},
        )
        assert login.status_code == 200
        token = login.json()["token"]
        headers = {"Authorization": f"Bearer {token}"}

        # 3. Dashboard KPIs
        dash = client.get("/api/admin/dashboard", headers=headers)
        assert dash.status_code == 200
        assert dash.json()["kpis"]["total_users"] >= 4

        # 4. RBAC check: Content Manager cannot delete users (403)
        cm_login = client.post(
            "/api/admin/login",
            json={"email": "content@brajdham.org", "password": "Content@108"},
        )
        assert cm_login.status_code == 200
        cm_headers = {"Authorization": f"Bearer {cm_login.json()['token']}"}
        forbidden = client.delete("/api/admin/users/1", headers=cm_headers)
        assert forbidden.status_code == 403

        # 5. CSV Export & Event QR Code PNG
        csv_res = client.get("/api/admin/users/export/csv", headers=headers)
        assert csv_res.status_code == 200
        assert "Full Name" in csv_res.text

        qr_res = client.get("/api/admin/events/1/qr", headers=headers)
        assert qr_res.status_code == 200
        assert qr_res.headers["content-type"] == "image/png"

        # 6. Public Mobile Sync Endpoint
        sync_res = client.get("/api/mobile/sync")
        assert sync_res.status_code == 200
        sync_json = sync_res.json()
        assert sync_json["verse_of_the_day"] is not None
        assert len(sync_json["banners"]) >= 1
        assert len(sync_json["events"]) >= 1

    print("ALL FASTAPI TESTS PASSED")


if __name__ == "__main__":
    run_tests()
