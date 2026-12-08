"""exam name

Revision ID: 0007
Revises: 0006
Create Date: 2026-12-08
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = "0007"
down_revision: str | None = "0006"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column("exam", sa.Column("name", sa.String(60)))


def downgrade() -> None:
    with op.batch_alter_table("exam") as b:
        b.drop_column("name")
