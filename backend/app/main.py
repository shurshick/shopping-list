from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.responses import RedirectResponse

from .routers.admin_ops import router as admin_ops_router
from .routers.api import APP_VERSION, router as api_router
from .setup import router as setup_router
from .services.diagnostics_service import record_event
from .services.migration_service import migration_status
from .services.live_sync import router as events_router, start_listener


@asynccontextmanager
async def lifespan(_: FastAPI):
    try:
        status = migration_status()
        details = f"current={status['current']} head={status['head']} status={status['status']}"
        record_event("migration status", details, "warning" if status["status"] != "up-to-date" else "info")
    except Exception as exc:
        record_event("migration status error", exc.__class__.__name__, "error")
    listener = start_listener()
    try:
        yield
    finally:
        listener.set()


app = FastAPI(title="API синхронизации списка покупок", version=APP_VERSION, lifespan=lifespan, redoc_url=None)
app.include_router(setup_router)
app.include_router(api_router)
app.include_router(events_router)
app.include_router(admin_ops_router)


@app.get("/", include_in_schema=False)
def home():
    return RedirectResponse("/admin")


@app.get("/redoc", include_in_schema=False)
def documentation():
    return RedirectResponse("/docs")
