from datetime import datetime, timedelta, timezone

from jose import jwt

from .conftest import login, register_user, setup_admin


def auth(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def test_health_endpoint_returns_ok(client):
    response = client.get("/health")

    assert response.status_code == 200
    assert response.json()["status"] == "ok"


def test_registration_forbidden_before_setup(client):
    response = client.post("/auth/register", json={"email": "user@example.com", "password": "secret123"})

    assert response.status_code == 403


def test_disabled_admin_cannot_change_setup(client):
    from app.database import SessionLocal
    from app.models import User

    setup_admin(client)
    with SessionLocal() as db:
        db.query(User).update({User.is_active: False})
        db.commit()
    csrf = client.get("/setup").text.split('name="csrf_token" value="')[1].split('"')[0]
    result = client.post("/setup", data=dict(csrf_token=csrf, admin_email="admin@example.com",
                         admin_password="adminpass123", app_name="Changed", external_url="https://example.com"),
                         headers={"origin": "http://testserver"})
    assert result.status_code == 403
    assert client.get("/server-config").json()["app_name"] != "Changed"


def test_setup_requires_csrf_token(client):
    response = client.post(
        "/setup",
        data={
            "admin_email": "admin@example.com",
            "admin_password": "adminpass123",
            "admin_password_confirm": "adminpass123",
            "app_name": "Список покупок",
            "external_url": "https://shopping.example.com",
            "allow_registration": "true",
        },
    )

    assert response.status_code == 422


def test_setup_rejects_invalid_csrf_token(client):
    response = client.post(
        "/setup",
        data={
            "csrf_token": "invalid-token",
            "admin_email": "admin@example.com",
            "admin_password": "adminpass123",
            "admin_password_confirm": "adminpass123",
            "app_name": "Список покупок",
            "external_url": "https://shopping.example.com",
            "allow_registration": "true",
        },
        headers={"origin": "http://testserver"},
    )

    assert response.status_code == 403


def test_setup_creates_first_admin(client):
    token = setup_admin(client)

    response = client.get("/admin/status", headers=auth(token))
    assert response.status_code == 200
    assert response.json()["setup_completed"] is True


def test_wrong_password_returns_401(client):
    setup_admin(client)

    response = client.post("/auth/login", json={"email": "admin@example.com", "password": "wrongpass"})

    assert response.status_code == 401


def test_login_issues_refresh_token_and_refreshes_session(client):
    setup_admin(client)
    login_response = client.post(
        "/auth/login",
        json={"email": "admin@example.com", "password": "adminpass123"},
    )
    tokens = login_response.json()

    refresh_response = client.post(
        "/auth/refresh",
        json={"refresh_token": tokens["refresh_token"]},
    )

    assert login_response.status_code == 200
    assert tokens["refresh_token"]
    assert refresh_response.status_code == 200
    assert refresh_response.json()["access_token"] != tokens["access_token"]
    assert refresh_response.json()["refresh_token"] != tokens["refresh_token"]
    assert client.get("/sync", headers=auth(refresh_response.json()["access_token"])).status_code == 200


def test_refresh_token_cannot_be_used_as_access_token(client):
    setup_admin(client)
    response = client.post(
        "/auth/login",
        json={"email": "admin@example.com", "password": "adminpass123"},
    )

    sync_response = client.get("/sync", headers=auth(response.json()["refresh_token"]))

    assert sync_response.status_code == 401


def test_access_token_cannot_be_used_to_refresh_session(client):
    token = setup_admin(client)

    response = client.post("/auth/refresh", json={"refresh_token": token})

    assert response.status_code == 401


def test_disabled_user_cannot_refresh_session(client):
    admin_token = setup_admin(client)
    registration = client.post(
        "/auth/register",
        json={"email": "disabled-refresh@example.com", "password": "userpass123"},
    )
    users = client.get("/admin/users", headers=auth(admin_token)).json()["users"]
    user_id = next(user["id"] for user in users if user["email"] == "disabled-refresh@example.com")
    client.post(f"/admin/users/{user_id}/disable", headers=auth(admin_token))

    response = client.post(
        "/auth/refresh",
        json={"refresh_token": registration.json()["refresh_token"]},
    )

    assert response.status_code == 403


def test_legacy_access_token_without_type_remains_valid(client):
    token = setup_admin(client)
    user_id = jwt.decode(token, "test-secret-for-pytest", algorithms=["HS256"])["sub"]
    legacy_token = jwt.encode(
        {
            "sub": user_id,
            "exp": datetime.now(timezone.utc) + timedelta(minutes=5),
        },
        "test-secret-for-pytest",
        algorithm="HS256",
    )

    response = client.get("/sync", headers=auth(legacy_token))

    assert response.status_code == 200


def test_rate_limit_cleans_idle_keys_and_uses_resolved_client(monkeypatch):
    from fastapi import Request
    from app import rate_limit

    rate_limit.reset_rate_limits()
    request = Request({"type": "http", "client": ("127.0.0.1", 123),
                       "headers": [(b"x-forwarded-for", b"192.0.2.1")]})
    assert rate_limit._client_ip(request) == "127.0.0.1"
    monkeypatch.setattr(rate_limit, "time", type("Time", (), {"monotonic": iter([1, 61]).__next__}))
    rate_limit.check_rate_limit(request, "login", "one")
    rate_limit.check_rate_limit(request, "login", "two")
    assert len(rate_limit._attempts) == 1
    rate_limit.reset_rate_limits()


def test_login_rate_limit_returns_429(client):
    setup_admin(client)

    for _ in range(10):
        response = client.post("/auth/login", json={"email": "limited@example.com", "password": "wrongpass"})
        assert response.status_code == 401
    response = client.post("/auth/login", json={"email": "limited@example.com", "password": "wrongpass"})

    assert response.status_code == 429


def test_non_admin_cannot_access_admin_status(client):
    setup_admin(client)
    user_token = register_user(client, "user@example.com")

    response = client.get("/admin/status", headers=auth(user_token))

    assert response.status_code == 403


def test_user_cannot_access_another_users_list(client):
    admin_token = setup_admin(client)
    create_response = client.post("/lists", json={"name": "private"}, headers=auth(admin_token))
    list_id = create_response.json()["id"]
    user_token = register_user(client, "guest@example.com")

    response = client.patch("/lists/{list_id}".format(list_id=list_id), json={"name": "stolen"}, headers=auth(user_token))

    assert response.status_code == 404


def test_invite_cannot_be_accepted_twice(client):
    admin_token = setup_admin(client)
    create_response = client.post("/lists", json={"name": "shared"}, headers=auth(admin_token))
    list_id = create_response.json()["id"]
    invite = client.post(f"/lists/{list_id}/invite", headers=auth(admin_token)).json()
    user_one_token = register_user(client, "one@example.com")
    user_two_token = register_user(client, "two@example.com")

    first = client.post(f"/invites/{invite['token']}/accept", headers=auth(user_one_token))
    second = client.post(f"/invites/{invite['token']}/accept", headers=auth(user_two_token))

    assert first.status_code == 200
    assert second.status_code == 404


def test_server_config_does_not_expose_secrets(client):
    setup_admin(client)

    response = client.get("/server-config")
    body = response.text.lower()

    assert response.status_code == 200
    assert "jwt_secret" not in body
    assert "postgres_password" not in body
    assert "database_url" not in body
