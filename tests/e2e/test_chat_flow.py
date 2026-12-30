#!/usr/bin/env python3
"""C-01 真实浏览器站内信链路：商品发起会话 → 买家发消息 → 商家回复 → 买家轮询收到。

前置：隔离 MySQL 已导入当前 schema/seed，后端和 Vite 已启动。
使用两个独立 Edge 会话保持买卖双方同时在线，不拦截接口、不伪造消息。
"""

from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
import time
import urllib.parse
from argparse import Namespace
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

from selenium.webdriver.common.by import By

from test_campus_loop import Browser, DEMO_PASSWORD, http_json

BUYER = "student_buyer"
SELLER = "merchant_demo"
ITEM_ID = 2
ITEM_TITLE = "二手机械键盘"
BUYER_MESSAGE = "你好，键盘还在吗？"
SELLER_MESSAGE = "可以，周末图书馆见"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:5174")
    parser.add_argument("--backend-url", default="http://127.0.0.1:18080")
    parser.add_argument("--mysql", default=os.environ.get("CAMPUS_E2E_MYSQL", "mysql"))
    parser.add_argument("--db-host", default="127.0.0.1")
    parser.add_argument("--db-port", default="3308")
    parser.add_argument("--db-user", default="root")
    parser.add_argument("--db-password", default=os.environ.get("CAMPUS_E2E_DB_PASSWORD", ""))
    parser.add_argument("--db-name", default="campus_loop")
    parser.add_argument("--timeout", type=float, default=20)
    parser.add_argument("--headed", action="store_true")
    parser.add_argument("--output-dir", default="docs/test/evidence/e2e")
    raw = parser.parse_args()

    raw.run_id = time.strftime("%H%M%S")
    raw.output_dir = Path(raw.output_dir) / f"chat-{raw.run_id}"
    raw.output_dir.mkdir(parents=True, exist_ok=True)
    for env_name in ("TEMP", "TMP"):
        os.environ[env_name] = str(raw.output_dir)

    browser_args = Namespace(
        base_url=raw.base_url, backend_url=raw.backend_url, run_id=raw.run_id,
        timeout=raw.timeout, headed=raw.headed, output_dir=raw.output_dir,
    )
    buyer = Browser(browser_args)
    merchant = Browser(browser_args)
    steps: list[dict[str, str]] = []
    conversation_id = ""
    analytics: dict = {}
    db_after: dict = {}

    try:
        status, body = http_json("GET", raw.backend_url + f"/api/v1/items/{ITEM_ID}")
        if status != 200:
            raise RuntimeError(f"种子商品不可用: HTTP {status} {body}")
        steps.append({"step": "确认种子商品 2 为 ON_SALE", "detail": body.get("data", {}).get("title", "")})

        # 买家保持在线，先发起会话并发送第一条消息。
        buyer.login(BUYER)
        buyer.get(f"/items/{ITEM_ID}")
        buyer.wait_text("咨询卖家")
        buyer.screenshot("01-item-chat-entry")
        buyer.click_button("咨询卖家")
        buyer.wait_path("/messages/")
        buyer.wait_text(ITEM_TITLE)
        conversation_id = buyer.path().rstrip("/").split("/")[-1]
        buyer.wait.until(lambda d: next(
            (e for e in d.find_elements(By.CSS_SELECTOR, "textarea") if e.is_displayed()), None))
        textarea = buyer.input_by_placeholder("输入消息（1-1000 字）")
        buyer.fill(textarea, BUYER_MESSAGE)
        buyer.click_button("发送")
        buyer.wait_text(BUYER_MESSAGE)
        buyer.screenshot("02-buyer-conversation-sent")
        steps.append({"step": "student_buyer 从商品 2 发起会话并发送消息", "detail": f"conversationId={conversation_id}"})

        # 商家登录，从站内信列表进入该会话并回复。
        merchant.login(SELLER)
        merchant.get("/messages")
        merchant.wait_text(ITEM_TITLE)
        merchant.screenshot("03-merchant-list")
        card = merchant.wait.until(lambda d: next(
            (e for e in d.find_elements(By.CSS_SELECTOR, ".conversation-card")
             if e.is_displayed() and ITEM_TITLE in e.text and BUYER_MESSAGE in e.text), None))
        card.click()
        merchant.wait_path("/messages/")
        merchant.wait_text(BUYER_MESSAGE)
        merchant.screenshot("04-merchant-conversation")
        merchant_textarea = merchant.input_by_placeholder("输入消息（1-1000 字）")
        merchant.fill(merchant_textarea, SELLER_MESSAGE)
        merchant.click_button("发送")
        merchant.wait_text(SELLER_MESSAGE)
        steps.append({"step": "merchant_demo 从站内信列表进入会话并回复", "detail": "merchant message sent"})

        # 买家页面不刷新，验证 3 秒轮询收到商家回复。
        buyer.wait_text(SELLER_MESSAGE, timeout=15)
        buyer.screenshot("05-buyer-polling-received")
        steps.append({"step": "买家页面保持打开，轮询收到商家回复", "detail": "without reload"})

        # API + MySQL 双向核对，确认未读/已读与消息数据真实落库。
        buyer_token = api_login(raw.backend_url, BUYER)
        list_status, list_body = http_json(
            "GET", raw.backend_url + "/api/v1/conversations", token=buyer_token)
        if list_status != 200:
            raise RuntimeError(f"买家会话列表失败: HTTP {list_status}")
        conversations = list_body.get("data", {}).get("items", [])
        conversation = next((c for c in conversations if c.get("id") == conversation_id), None)
        if not conversation:
            raise RuntimeError("买家会话列表未找到新会话")
        if conversation.get("unreadCount") != 0:
            raise RuntimeError(f"买家打开并收到消息后 unreadCount 应为 0: {conversation}")
        if conversation.get("lastMessage") != SELLER_MESSAGE:
            raise RuntimeError(f"会话摘要未更新: {conversation}")
        message_status, message_body = http_json(
            "GET", raw.backend_url + f"/api/v1/conversations/{conversation_id}/messages",
            token=buyer_token)
        if message_status != 200:
            raise RuntimeError(f"消息分页失败: HTTP {message_status}")
        total = message_body.get("data", {}).get("total")
        newest = (message_body.get("data", {}).get("items") or [{}])[0]
        if total != 2 or newest.get("content") != SELLER_MESSAGE:
            raise RuntimeError(f"消息次数/最新消息不符合预期: total={total} newest={newest}")
        analytics = {"unreadCount": conversation.get("unreadCount"), "total": total,
                     "lastMessage": conversation.get("lastMessage")}
        steps.append({"step": "真实 API 核对会话未读与消息分页", "detail": json.dumps(analytics, ensure_ascii=False)})

        db_after = db_verify(raw, conversation_id)
        if (db_after.get("buyerId") != "4" or db_after.get("sellerId") != "2"
                or db_after.get("messageCount") != "2" or db_after.get("buyerUnread") != "0"
                or db_after.get("lastMessage") != SELLER_MESSAGE):
            raise RuntimeError(f"MySQL 会话/未读状态不符合预期: {db_after}")
        steps.append({"step": "MySQL 核对会话双方、消息数和买家未读", "detail": json.dumps(db_after, ensure_ascii=False)})

        result = {
            "case": "C-01-CHAT-FLOW",
            "status": "PASS",
            "executedAt": datetime.now(ZoneInfo("Asia/Shanghai")).isoformat(timespec="seconds"),
            "baseUrl": raw.base_url,
            "backendUrl": raw.backend_url,
            "item": {"id": ITEM_ID, "title": ITEM_TITLE},
            "conversationId": conversation_id,
            "api": analytics,
            "mysql": db_after,
            "steps": steps,
            "screenshots": buyer.shots + merchant.shots,
        }
        result_path = raw.output_dir / "chat-e2e-result.json"
        result_path.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"PASS {result_path}")
        return 0
    except Exception as exc:  # noqa: BLE001
        for name, browser in (("buyer", buyer), ("merchant", merchant)):
            try:
                browser.screenshot(f"99-chat-{name}-failure")
            except Exception:
                pass
        failure = {
            "case": "C-01-CHAT-FLOW",
            "status": "FAIL",
            "error": f"{type(exc).__name__}: {exc}",
            "conversationId": conversation_id,
            "steps": steps,
            "screenshots": buyer.shots + merchant.shots,
        }
        (raw.output_dir / "chat-e2e-result.json").write_text(
            json.dumps(failure, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"FAIL {exc}", file=sys.stderr)
        return 1
    finally:
        buyer.close()
        merchant.close()


def api_login(backend_url: str, username: str) -> str:
    status, body = http_json(
        "POST", backend_url + "/api/v1/auth/login",
        {"username": username, "password": DEMO_PASSWORD},
    )
    if status != 200:
        raise RuntimeError(f"{username} 登录失败: HTTP {status}")
    return body["data"]["token"]


def db_verify(args: argparse.Namespace, conversation_id: str) -> dict:
    env = os.environ.copy()
    if args.db_password:
        env["MYSQL_PWD"] = args.db_password
    safe_id = "".join(ch for ch in conversation_id if ch.isdigit())

    def query(sql: str) -> str:
        result = subprocess.run(
            [
                args.mysql,
                f"--host={args.db_host}", f"--port={args.db_port}", f"--user={args.db_user}",
                f"--database={args.db_name}", "--batch", "--skip-column-names",
                "--default-character-set=utf8mb4", f"--execute={sql}",
            ],
            capture_output=True, text=True, env=env,
        )
        if result.returncode != 0:
            raise RuntimeError(result.stderr.strip() or "mysql query failed")
        return result.stdout.strip()

    row = query(
        "SELECT buyer_id, seller_id, last_message FROM conversation WHERE id=" + safe_id
    ).split("\t")
    return {
        "buyerId": row[0] if len(row) > 0 else "",
        "sellerId": row[1] if len(row) > 1 else "",
        "lastMessage": row[2] if len(row) > 2 else "",
        "messageCount": query(f"SELECT COUNT(*) FROM message WHERE conversation_id={safe_id}"),
        "buyerUnread": query(
            f"SELECT COUNT(*) FROM message WHERE conversation_id={safe_id} "
            "AND receiver_id=4 AND is_read=0"
        ),
    }


if __name__ == "__main__":
    sys.exit(main())
