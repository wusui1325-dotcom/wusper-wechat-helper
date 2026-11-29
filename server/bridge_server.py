"""Wusper WeChat Bridge Server — Self-hosted message relay for Wusper WeChat Helper.

Endpoints:
  GET  /health
  POST /api/v1/ingest        (Bearer token required)
  POST /api/v1/ingest/batch  (Bearer token required)
  GET  /api/v1/messages      (Bearer token required; ?since=<ms>&limit=300)
"""
from __future__ import annotations

import hashlib
import os
import sqlite3
import time
from typing import List, Optional

from fastapi import Depends, FastAPI, Header, HTTPException, Query
from pydantic import BaseModel, Field

DB_PATH = os.environ.get("BRIDGE_DB_PATH", "/data/bridge.db")
BRIDGE_TOKEN = os.environ.get("BRIDGE_TOKEN", "").strip()
SERVICE_NAME = "wusper-wechat-bridge"
SERVICE_VERSION = "1.3.0"

app = FastAPI(title="Wusper WeChat Bridge", version=SERVICE_VERSION)


def _conn() -> sqlite3.Connection:
    os.makedirs(os.path.dirname(DB_PATH) or ".", exist_ok=True)
    conn = sqlite3.connect(DB_PATH, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    return conn


def _init_db() -> None:
    with _conn() as conn:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS bridge_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                external_msg_id TEXT UNIQUE,
                source_id TEXT NOT NULL,
                source_name TEXT NOT NULL,
                is_group INTEGER NOT NULL DEFAULT 1,
                sender_name TEXT NOT NULL,
                content TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """
        )
        conn.execute("CREATE INDEX IF NOT EXISTS idx_bm_ts ON bridge_messages(timestamp)")
        conn.commit()


_init_db()


def _verify_auth(authorization: Optional[str] = Header(None)) -> None:
    if not BRIDGE_TOKEN:
        return
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Bearer token")
    provided = authorization.removeprefix("Bearer ").strip()
    if provided != BRIDGE_TOKEN:
        raise HTTPException(status_code=403, detail="Invalid Bearer token")


class IngestMessageItem(BaseModel):
    source_id: Optional[str] = ""
    source_name: str = Field(..., min_length=1, max_length=120)
    is_group: bool = True
    sender_name: Optional[str] = ""
    content: str = Field(..., min_length=1, max_length=8000)
    timestamp: Optional[int] = None
    external_msg_id: Optional[str] = None


class IngestBatchRequest(BaseModel):
    messages: List[IngestMessageItem]


@app.get("/")
def root():
    return {"service": SERVICE_NAME, "version": SERVICE_VERSION, "status": "ok"}


@app.get("/health")
def health():
    with _conn() as conn:
        total = conn.execute("SELECT COUNT(id) FROM bridge_messages").fetchone()[0]
        sources = conn.execute("SELECT COUNT(DISTINCT source_name) FROM bridge_messages").fetchone()[0]
    return {
        "ok": True,
        "service": SERVICE_NAME,
        "version": SERVICE_VERSION,
        "total_messages": total,
        "total_sources": sources,
        "auth_enabled": bool(BRIDGE_TOKEN),
    }


def _insert_one(conn: sqlite3.Connection, item: IngestMessageItem) -> bool:
    now_ms = int(time.time() * 1000)
    ts = item.timestamp if item.timestamp and item.timestamp > 0 else now_ms
    sender = (item.sender_name or "").strip() or item.source_name.strip()
    src_name = item.source_name.strip()
    src_id = (item.source_id or "").strip() or f"srv_{hashlib.sha256(src_name.encode()).hexdigest()[:16]}"
    ext_id = (item.external_msg_id or "").strip() or hashlib.sha256(
        f"{src_name}|{sender}|{item.content.strip()}|{ts // 15000}".encode()
    ).hexdigest()

    cur = conn.execute(
        """
        INSERT OR IGNORE INTO bridge_messages
        (external_msg_id, source_id, source_name, is_group, sender_name, content, timestamp, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """,
        (ext_id, src_id, src_name, 1 if item.is_group else 0, sender, item.content.strip(), ts, now_ms),
    )
    return cur.rowcount > 0


@app.post("/api/v1/ingest", dependencies=[Depends(_verify_auth)])
def ingest_single(item: IngestMessageItem):
    with _conn() as conn:
        inserted = _insert_one(conn, item)
        conn.commit()
    return {"ok": True, "inserted": 1 if inserted else 0}


@app.post("/api/v1/ingest/batch", dependencies=[Depends(_verify_auth)])
def ingest_batch(req: IngestBatchRequest):
    inserted = 0
    with _conn() as conn:
        for item in req.messages:
            if _insert_one(conn, item):
                inserted += 1
        conn.commit()
    return {"ok": True, "inserted": inserted, "received": len(req.messages)}


@app.get("/api/v1/messages", dependencies=[Depends(_verify_auth)])
def list_messages(
    since: int = Query(0, ge=0),
    limit: int = Query(300, ge=1, le=1000),
):
    with _conn() as conn:
        rows = conn.execute(
            """
            SELECT external_msg_id, source_id, source_name, is_group, sender_name, content, timestamp
            FROM bridge_messages
            WHERE timestamp > ?
            ORDER BY timestamp ASC
            LIMIT ?
            """,
            (since, limit),
        ).fetchall()
    items = [
        {
            "external_msg_id": r["external_msg_id"],
            "source_id": r["source_id"],
            "source_name": r["source_name"],
            "is_group": bool(r["is_group"]),
            "sender_name": r["sender_name"],
            "content": r["content"],
            "timestamp": r["timestamp"],
        }
        for r in rows
    ]
    latest_ts = items[-1]["timestamp"] if items else since
    return {"ok": True, "count": len(items), "latest_timestamp": latest_ts, "messages": items}
