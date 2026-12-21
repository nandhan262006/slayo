import os

import httpx
from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import Response

from .security import PUBLIC_PATHS, verify_token

AUTH_SERVICE_URL = os.getenv("AUTH_SERVICE_URL", "http://auth:8001")
EVENTS_SERVICE_URL = os.getenv("EVENTS_SERVICE_URL", "http://events:8002")

# tiny routing table: prefix -> internal service URL (microservices 101)
ROUTES = {
    "/auth": AUTH_SERVICE_URL,
    "/events": EVENTS_SERVICE_URL,  # service arrives in Phase 2
}

# hop-by-hop headers must not be forwarded (they describe THIS connection)
HOP_HEADERS = {"host", "content-length", "connection", "transfer-encoding"}

app = FastAPI(title="slayo-gateway", version="0.1.0")


@app.get("/health")
def health():
    return {"status": "ok", "service": "gateway"}


@app.api_route("/{path:path}", methods=["GET", "POST", "PUT", "PATCH", "DELETE"])
async def forward_request(request: Request, path: str):
    full_path = "/" + path

    # copy method, body, and safe headers (hop-by-hop headers describe
    # THIS connection — they must not be forwarded)
    request_headers = {
        k: v
        for k, v in request.headers.items()
        if k.lower() not in HOP_HEADERS
    }
    body = await request.body()

    # 1. auth gate: everything not whitelisted needs a valid JWT
    if full_path not in PUBLIC_PATHS:
        auth_header = request.headers.get("authorization", "")
        token = auth_header[7:] if auth_header.lower().startswith("bearer ") else None
        payload = verify_token(token)  # YOUR function — raises 401 if bad
        request_headers["x-gateway-user"] = payload.get("sub", "")

    # 2. find which internal service owns this prefix
    target_url = None
    for prefix, service_url in ROUTES.items():
        if full_path.startswith(prefix):
            target_url = service_url
            break
    if target_url is None:
        raise HTTPException(404, f"No route for {full_path}")

    # 3. pure proxy: forward to the internal service
    async with httpx.AsyncClient(base_url=target_url) as client:
        try:
            upstream = await client.request(
                request.method, full_path, headers=request_headers, content=body, timeout=30.0
            )
        except httpx.RequestError as e:
            raise HTTPException(502, f"Service unreachable: {e}")

    return Response(
        content=upstream.content,
        status_code=upstream.status_code,
        headers=dict(upstream.headers),
    )
