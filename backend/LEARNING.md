# SLAYO — your backend learning repo

Wedding-photo SaaS, built as microservices. Website = Next.js (repo root).
Backend = FastAPI services + Postgres + Redis, all in Docker.

## Repo map

```
SLAYO/
├── app/, package.json ...        ← Next.js website (Next: `npm run dev`)
└── backend/
    ├── docker-compose.yml        ← run EVERYTHING: `docker compose up --build`
    ├── docker/postgres/init.sql  ← one DB per service (boundaries!)
    ├── gateway/                  ← :8000 public door — JWT check + reverse proxy
    └── services/auth/            ← :8001 register / login / me
```

Service map (full system):
`auth :8001` → `events :8002` → `guests :8003` → `gallery :8004` → `notifications :8005`
All behind `gateway :8000`. Clients NEVER call services directly.

## How to run

```bash
cd backend
docker compose up --build          # postgres + redis + auth + gateway
# test it:
curl http://localhost:8000/health
curl -X POST http://localhost:8000/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"arjun@aura.studio","password":"supersecret99","studio_name":"Aura"}'
```

## Your first mission (do this NOW)

`services/auth/app/security.py` has 4 TODO functions.
Tests are already written and failing — you make them pass:

```bash
cd backend/services/auth
python -m venv .venv && source .venv/bin/activate   # or use the container
pip install -r requirements.txt
pytest tests/test_security.py -v     # <- your target: all green
pytest tests/test_api.py -v          # <- then this turns green too
```

Rules:
- Read the tests FIRST — they are your spec.
- Hints are in the docstrings. Google the error messages, that IS the job.
- Stuck 20+ min? Ask me — but bring the exact error.
- TODO 5 is `get_current_user` in `app/routes.py` — your first taste of
  FastAPI dependency injection.

## Concepts you'll learn, in order

| Phase | Feature | Concepts |
|-------|---------|----------|
| 1 (now) | auth service | hashing, JWT, DI, pytest |
| 2 | events service + gateway | routing tables, proxies, per-service DBs |
| 3 | guests + notifications | Redis pubsub/queues, async workers, webhooks (WhatsApp stub) |
| 4 | gallery | object storage (MinIO→S3), presigned URLs |
| 5 | deploy VPS | docker networking, health checks, replicas, nginx, TLS |

## Deployment (Phase 5 preview)

`docker compose` on a VPS → nginx in front → Let's Encrypt TLS →
scale each service with `docker compose up --scale auth=3`.
Later: same images on Kubernetes unchanged. That's the payoff of clean boundaries.
