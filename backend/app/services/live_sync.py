"""One LISTEN connection per API process; SSE carries no list contents."""
import asyncio
import logging
from threading import Event, Thread

import psycopg
from fastapi import APIRouter, Depends, HTTPException
from fastapi.responses import StreamingResponse
from sqlalchemy.engine import make_url

from ..config import settings
from ..database import SessionLocal
from ..security import get_current_user, oauth2_scheme

router = APIRouter()
subscribers: dict[int, set[asyncio.Event]] = {}


def notify(user_id: int | None):
    for key, events in subscribers.items():
        if user_id is None or key == user_id:
            for event in events:
                event.set()


def listen(loop, stop):
    url = make_url(settings.database_url).set(drivername="postgresql")
    while not stop.is_set():
        try:
            with psycopg.connect(url.render_as_string(hide_password=False),
                                 autocommit=True, connect_timeout=5) as conn:
                conn.execute("LISTEN shopping_events")
                if stop.is_set():
                    return
                loop.call_soon_threadsafe(notify, None)
                while not stop.is_set():
                    for message in conn.notifies(timeout=1):
                        if stop.is_set():
                            return
                        if message.payload.isdecimal():
                            loop.call_soon_threadsafe(notify, int(message.payload))
        except RuntimeError:
            # Shutdown can close the loop between the stop check and dispatch.
            if stop.is_set() and loop.is_closed():
                return
            raise
        except psycopg.Error:
            logging.warning("Live sync disconnected; reconnecting")
            stop.wait(5)


def start_listener():
    stop = Event()
    if make_url(settings.database_url).get_backend_name() == "postgresql":
        Thread(target=listen, args=(asyncio.get_running_loop(), stop), daemon=True).start()
    return stop


def authorized_id(token: str = Depends(oauth2_scheme)):
    # Release the session before streaming.
    with SessionLocal() as db:
        return get_current_user(token, db).id


@router.get("/sync/events")
async def events(user_id: int = Depends(authorized_id)):
    if make_url(settings.database_url).get_backend_name() != "postgresql":
        raise HTTPException(404)

    async def stream():
        event = asyncio.Event()
        group = subscribers.setdefault(user_id, set())
        group.add(event)
        try:
            # Catch changes missed while disconnected, including during login.
            yield "data: sync\n\n"
            deadline = asyncio.get_running_loop().time() + 900
            while asyncio.get_running_loop().time() < deadline:
                try:
                    await asyncio.wait_for(event.wait(), 15)
                    event.clear()
                    yield "data: sync\n\n"
                except asyncio.TimeoutError:
                    yield ": keepalive\n\n"
        finally:
            group.discard(event)
            if not group:
                subscribers.pop(user_id, None)

    return StreamingResponse(stream(), media_type="text/event-stream",
                             headers={"Cache-Control": "no-store", "X-Accel-Buffering": "no"})
