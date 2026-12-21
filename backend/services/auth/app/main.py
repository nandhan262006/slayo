from fastapi import FastAPI

from . import models
from .database import Base, engine
from .routes import router

Base.metadata.create_all(bind=engine)

app = FastAPI(title="slayo-auth", version="0.1.0")
app.include_router(router, prefix="/auth", tags=["auth"])


@app.get("/health")
def health():
    return {"status": "ok", "service": "auth"}
