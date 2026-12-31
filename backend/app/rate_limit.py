import time
from collections import defaultdict, deque
from threading import Lock

from fastapi import HTTPException, Request, status


_attempts: dict[tuple[str, str, str, int], deque[float]] = defaultdict(deque)
_next_cleanup = 0.0
_lock = Lock()


def _client_ip(request: Request) -> str:
    # Uvicorn processes forwarding headers only for configured proxies.
    return request.client.host if request.client else "unknown"


def check_rate_limit(
    request: Request,
    scope: str,
    identity: str = "",
    *,
    limit: int = 10,
    window_seconds: int = 60,
) -> None:
    global _next_cleanup
    identity_key = identity.strip().lower() or "anonymous"
    key = (scope, _client_ip(request), identity_key, window_seconds)
    with _lock:
        now = time.monotonic()
        if now >= _next_cleanup:
            for old, times in list(_attempts.items()):
                if not times or now - times[-1] >= old[3]:
                    del _attempts[old]
            _next_cleanup = now + 60
        attempts = _attempts[key]
        while attempts and now - attempts[0] >= window_seconds:
            attempts.popleft()
        if len(attempts) >= limit:
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail="Слишком много попыток. Подождите минуту и попробуйте снова.",
            )
        attempts.append(now)


def reset_rate_limits() -> None:
    global _next_cleanup
    with _lock:
        _attempts.clear()
        _next_cleanup = 0.0
