import json
import os
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier, Event
from unittest.mock import MagicMock
from uuid import uuid4

import pytest
from sqlalchemy import create_engine, func, select
from sqlalchemy.orm import sessionmaker
from sqlalchemy.schema import CreateSchema, DropSchema

from app import cli
from app.database import Base
from app.models import ListMember, ShoppingItem, ShoppingList, User
from app.routers.api import add_member_if_missing, create_item
from app.schemas import ItemCreate
from app.services import live_sync


def test_listener_stops_during_connect(monkeypatch):
    stop = Event()
    loop = MagicMock()
    connection = MagicMock()
    connection.__enter__.return_value.execute.side_effect = lambda sql: stop.set()
    monkeypatch.setattr(live_sync.psycopg, "connect", lambda *a, **kw: connection)
    live_sync.listen(loop, stop)
    loop.call_soon_threadsafe.assert_not_called()


@pytest.fixture
def postgres_sessions():
    url = os.getenv("TEST_POSTGRES_URL")
    if not url:
        pytest.skip("TEST_POSTGRES_URL is not set")
    schema = f"shopping_test_{uuid4().hex}"
    engine = create_engine(url, connect_args={"options": f"-csearch_path={schema}"})
    with engine.begin() as connection:
        connection.execute(CreateSchema(schema))
    try:
        Base.metadata.create_all(engine)
        yield sessionmaker(bind=engine, autoflush=False)
    finally:
        with engine.begin() as connection:
            connection.execute(DropSchema(schema, cascade=True))
        engine.dispose()


def test_postgres_revisions_skip_unchanged_items(postgres_sessions):
    from importlib.util import module_from_spec, spec_from_file_location
    from pathlib import Path
    from alembic.migration import MigrationContext
    from alembic.operations import Operations
    from sqlalchemy import event
    from app.routers.api import sync_delta

    path = Path(__file__).parents[1] / "alembic/versions/20261230_0006_sync_revision.py"
    spec = spec_from_file_location("revision", path)
    migration = module_from_spec(spec)
    spec.loader.exec_module(migration)
    with postgres_sessions() as db:
        connection = db.connection()
        with Operations.context(MigrationContext.configure(connection)):
            migration.upgrade()
        user = User(email="owner@example.com", password_hash="local")
        db.add(user)
        db.flush()
        row = ShoppingList(name="Test", owner_id=user.id)
        db.add(row)
        db.flush()
        item = ShoppingItem(list_id=row.id, name="Milk")
        db.add_all([ListMember(list_id=row.id, user_id=user.id), item])
        db.commit()
        initial = sync_delta({}, user, db)
        assert initial["lists"][0].items[0].name == "Milk"
        queries = []
        event.listen(db.connection(), "before_cursor_execute", lambda c, cursor, sql, *args: queries.append(sql))
        assert not sync_delta(initial["versions"], user, db)["lists"]
        assert not any("shopping_items" in sql for sql in queries)
        item.quantity = "2"
        db.flush()
        db.rollback()
        assert not sync_delta(initial["versions"], user, db)["lists"]
        item.quantity = "3"
        db.commit()
        changed = sync_delta(initial["versions"], user, db)
        assert changed["lists"][0].items[0].quantity == "3"
        db.delete(item)
        db.commit()
        assert not sync_delta(changed["versions"], user, db)["lists"][0].items


def test_restore_advances_ids_before_next_create(postgres_sessions, monkeypatch, tmp_path):
    monkeypatch.setattr(cli, "SessionLocal", postgres_sessions)
    backup = tmp_path / "backup.json"
    backup.write_text(json.dumps({
        "format": "shopping-list-backup-v1",
        "users": [{"id": 100, "email": "owner@example.com"}],
        "lists": [{"id": 200, "name": "Restored", "owner_id": 100}],
        "memberships": [{"id": 300, "list_id": 200, "user_id": 100}],
        "items": [{"id": 400, "name": "Restored item", "list_id": 200}],
    }), encoding="utf-8")
    cli.restore_backup(backup)

    with postgres_sessions() as db:
        user = User(email="next@example.com", password_hash="test")
        db.add(user)
        db.flush()
        shopping_list = ShoppingList(name="Next", owner_id=user.id)
        db.add(shopping_list)
        db.flush()
        add_member_if_missing(db, shopping_list.id, user.id)
        item = create_item(shopping_list.id, ItemCreate(name="Next item"), "next-create", user, db)
        assert user.id > 100
        assert shopping_list.id > 200
        assert db.scalar(select(func.max(ListMember.id))) > 300
        assert item["id"] > 400


def test_parallel_create_item_returns_same_result(postgres_sessions):
    with postgres_sessions() as db:
        user = User(email="owner@example.com", password_hash="test")
        db.add(user)
        db.flush()
        shopping_list = ShoppingList(name="Shared", owner_id=user.id)
        db.add(shopping_list)
        db.flush()
        user_id, list_id = user.id, shopping_list.id
        add_member_if_missing(db, list_id, user_id)
        db.commit()

    start = Barrier(2, timeout=10)

    def create():
        with postgres_sessions() as db:
            user = db.get(User, user_id)
            start.wait()
            return create_item(list_id, ItemCreate(name="Milk"), "same-operation", user, db)["id"]

    with ThreadPoolExecutor(max_workers=2) as pool:
        first = pool.submit(create)
        second = pool.submit(create)
        assert first.result(timeout=15) == second.result(timeout=15)
    with postgres_sessions() as db:
        assert db.scalar(select(func.count(ShoppingItem.id))) == 1
