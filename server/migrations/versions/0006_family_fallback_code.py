"""family fallback set date and telegram code

Revision ID: 0006
Revises: 0005
Create Date: 2026-11-30
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = "0006"
down_revision: str | None = "0005"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column("family", sa.Column("fallback_set_at", sa.DateTime()))
    op.add_column("family", sa.Column("fallback_code_hash", sa.String(255)))
    op.add_column("family", sa.Column("fallback_code_expires_at", sa.DateTime()))
    op.add_column(
        "family",
        sa.Column(
            "fallback_code_wrong", sa.Integer(), nullable=False, server_default="0"
        ),
    )
    op.execute(
        "UPDATE family SET fallback_set_at = created_at WHERE fallback_hash IS NOT NULL"
    )


def downgrade() -> None:
    with op.batch_alter_table("family") as b:
        b.drop_column("fallback_code_wrong")
        b.drop_column("fallback_code_expires_at")
        b.drop_column("fallback_code_hash")
        b.drop_column("fallback_set_at")
