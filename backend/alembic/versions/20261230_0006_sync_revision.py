"""Transactional list revisions and per-user change notifications."""
from alembic import op
import sqlalchemy as sa

revision = "20261230_0006"
down_revision = "20260614_0005"
branch_labels = None
depends_on = None


def upgrade():
    if not any(c["name"] == "sync_revision" for c in sa.inspect(op.get_bind()).get_columns("shopping_lists")):
        op.add_column("shopping_lists", sa.Column("sync_revision", sa.BigInteger(), nullable=False, server_default="0"))
    if op.get_bind().dialect.name != "postgresql":
        return
    op.execute("""
        CREATE FUNCTION shopping_change() RETURNS trigger LANGUAGE plpgsql AS $$
        BEGIN
            IF TG_TABLE_NAME = 'shopping_items' THEN
                UPDATE shopping_lists SET sync_revision = sync_revision + 1
                    WHERE id = COALESCE(NEW.list_id, OLD.list_id);
                IF TG_OP = 'UPDATE' AND NEW.list_id <> OLD.list_id THEN
                    UPDATE shopping_lists SET sync_revision = sync_revision + 1 WHERE id = OLD.list_id;
                END IF;
            ELSIF TG_TABLE_NAME = 'list_members' THEN
                IF TG_OP <> 'INSERT' THEN
                    PERFORM pg_notify('shopping_events', OLD.user_id::text);
                END IF;
                IF TG_OP <> 'DELETE' THEN
                    PERFORM pg_notify('shopping_events', NEW.user_id::text);
                END IF;
            ELSE
                NEW.sync_revision := OLD.sync_revision + 1;
                PERFORM pg_notify('shopping_events', user_id::text) FROM list_members WHERE list_id = NEW.id;
                RETURN NEW;
            END IF;
            RETURN NULL;
        END $$""")
    op.execute("CREATE TRIGGER revision BEFORE UPDATE ON shopping_lists FOR EACH ROW EXECUTE FUNCTION shopping_change()")
    for table in ("shopping_items", "list_members"):
        op.execute(f"CREATE TRIGGER changes AFTER INSERT OR UPDATE OR DELETE ON {table} "
                   "FOR EACH ROW EXECUTE FUNCTION shopping_change()")


def downgrade():
    if op.get_bind().dialect.name == "postgresql":
        op.execute("DROP TRIGGER revision ON shopping_lists")
        for table in ("shopping_items", "list_members"):
            op.execute(f"DROP TRIGGER changes ON {table}")
        op.execute("DROP FUNCTION shopping_change()")
    op.drop_column("shopping_lists", "sync_revision")
