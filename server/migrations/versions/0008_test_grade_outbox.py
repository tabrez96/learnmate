"""test grade outbox

Revision ID: 0008
Revises: 0007
Create Date: 2026-12-10
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = "0008"
down_revision: str | None = "0007"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def _foreign_keys(state: str) -> None:
    # The pragma is a no-op inside a transaction, so it runs outside the migration's one.
    with op.get_context().autocommit_block():
        op.execute(f"PRAGMA foreign_keys={state}")


# SQLite rebuilds `test` for both directions. With foreign keys on, dropping the old
# table would cascade-delete its questions, so enforcement is off while it is rebuilt.
def upgrade() -> None:
    _foreign_keys("OFF")
    try:
        with op.batch_alter_table("test") as b:
            b.add_column(sa.Column("grade_outbox_id", sa.Integer(), nullable=True))
            b.create_foreign_key(
                "fk_test_grade_outbox_id_outbox",
                "outbox",
                ["grade_outbox_id"],
                ["id"],
                ondelete="SET NULL",
            )
    finally:
        _foreign_keys("ON")


def downgrade() -> None:
    _foreign_keys("OFF")
    try:
        with op.batch_alter_table("test", recreate="always") as b:
            b.drop_column("grade_outbox_id")
    finally:
        _foreign_keys("ON")
