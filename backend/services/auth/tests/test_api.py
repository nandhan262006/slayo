# Fails until security.py + get_current_user in routes.py are done.
# Run:  pytest tests/test_api.py -v

import pytest
from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


@pytest.fixture()
def user():
    return {"email": "arjun@aura.studio", "password": "supersecret99", "studio_name": "Aura Studios"}


def test_health():
    r = client.get("/health")
    assert r.status_code == 200


def test_register(user):
    r = client.post("/auth/register", json=user)
    assert r.status_code == 201
    body = r.json()
    assert body["email"] == user["email"]
    assert "hashed_password" not in body  # never leak hashes


def test_register_duplicate(user):
    client.post("/auth/register", json=user)
    r = client.post("/auth/register", json=user)
    assert r.status_code == 409


def test_login_success(user):
    client.post("/auth/register", json=user)
    r = client.post("/auth/login", json={"email": user["email"], "password": user["password"]})
    assert r.status_code == 200
    assert r.json()["access_token"]
    assert r.json()["token_type"] == "bearer"


def test_login_wrong_password(user):
    client.post("/auth/register", json=user)
    r = client.post("/auth/login", json={"email": user["email"], "password": "wrongpass1"})
    assert r.status_code == 401


def test_me_requires_token():
    r = client.get("/auth/me")
    assert r.status_code == 401


def test_me_with_token(user):
    client.post("/auth/register", json=user)
    tok = client.post("/auth/login", json={"email": user["email"], "password": user["password"]}).json()["access_token"]
    r = client.get("/auth/me", headers={"Authorization": f"Bearer {tok}"})
    assert r.status_code == 200
    assert r.json()["email"] == user["email"]


def test_me_with_garbage_token():
    r = client.get("/auth/me", headers={"Authorization": "Bearer not-a-jwt"})
    assert r.status_code == 401
