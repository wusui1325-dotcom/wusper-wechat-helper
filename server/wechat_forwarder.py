"""Generic Webhook-to-Wusper-Bridge Forwarder Adapter (Port 8788).

Receives callback payloads from common WeChat desktop bots / bridges
(WeChatFerry, wxhelper, GeWeChat, Wechaty, PadLocal, or custom scripts),
normalizes fields, and forwards them to Wusper WeChat Bridge (/api/v1/ingest).
"""
from __future__ import annotations

import json
import os
import time
import urllib.request
from typing import Any, Dict

from fastapi import FastAPI, Request

BRIDGE_URL = os.environ.get("BRIDGE_URL", "http://127.0.0.1:8787").rstrip("/")
BRIDGE_TOKEN = os.environ.get("BRIDGE_TOKEN", "").strip()

app = FastAPI(title="Wusper WeChat Forwarder Adapter", version="1.3.0")


def _forward_to_bridge(payload: Dict[str, Any]) -> Dict[str, Any]:
    data = json.dumps(payload).encode("utf-8")
    headers = {"Content-Type": "application/json"}
    if BRIDGE_TOKEN:
        headers["Authorization"] = f"Bearer {BRIDGE_TOKEN}"
    req = urllib.request.Request(f"{BRIDGE_URL}/api/v1/ingest", data=data, headers=headers, method="POST")
    with urllib.request.urlopen(req, timeout=10) as resp:
        return json.loads(resp.read().decode("utf-8"))


def _normalize(raw: Dict[str, Any]) -> Dict[str, Any]:
    # Support nested 'data' wrapper used by GeWeChat / wxhelper / WeChatFerry callbacks
    obj = raw.get("data") if isinstance(raw.get("data"), dict) else raw

    room_id = str(obj.get("roomid") or obj.get("room_id") or obj.get("fromGroup") or obj.get("source_id") or "").strip()
    is_group = bool(obj.get("is_group", room_id.endswith("@chatroom") or bool(obj.get("roomName") or obj.get("group_name"))))

    source_name = str(
        obj.get("source_name")
        or obj.get("roomName")
        or obj.get("group_name")
        or obj.get("sender_name")
        or obj.get("fromName")
        or room_id
        or "微信來源"
    ).strip()

    sender_name = str(
        obj.get("sender_name")
        or obj.get("senderName")
        or obj.get("fromName")
        or obj.get("sender")
        or source_name
    ).strip()

    content = str(
        obj.get("content")
        or obj.get("text")
        or obj.get("msg")
        or obj.get("message")
        or ""
    ).strip()

    ts_raw = obj.get("timestamp") or obj.get("createTime") or obj.get("ts")
    ts = int(ts_raw) if isinstance(ts_raw, (int, float)) and ts_raw > 0 else int(time.time() * 1000)
    if ts < 10_000_000_000:
        ts *= 1000

    ext_id = str(obj.get("external_msg_id") or obj.get("msgId") or obj.get("id") or "").strip()

    return {
        "source_id": room_id,
        "source_name": source_name,
        "is_group": is_group,
        "sender_name": sender_name,
        "content": content,
        "timestamp": ts,
        "external_msg_id": ext_id or None,
    }


@app.get("/health")
def health():
    return {"ok": True, "service": "wusper-wechat-adapter", "bridge_url": BRIDGE_URL}


@app.post("/webhook")
async def receive_webhook(request: Request):
    raw = await request.json()
    normalized = _normalize(raw if isinstance(raw, dict) else {})
    if not normalized["content"]:
        return {"ok": True, "skipped": True, "reason": "empty content"}
    res = _forward_to_bridge(normalized)
    return {"ok": True, "forwarded": True, "bridge_response": res}
