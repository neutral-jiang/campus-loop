#!/usr/bin/env python3
"""C-01 真实 MySQL 并发会话回归：8 并发 × 5 轮，每轮一个新买家。

复现 PR #47 评审中“MySQL 默认 REPEATABLE READ 下并发 POST /conversations 返回 500”的
场景，修复后要求每轮 8 个请求全部 200 且返回同一会话，数据库该买家+商品仅 1 行。
"""

from __future__ import annotations

import argparse
import json
import os
import secrets
import subprocess
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

from test_campus_loop import DEMO_PASSWORD, http_json

ITEM_ID = 2
THREADS = 8
ROUNDS = 5


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--backend-url", default="http://127.0.0.1:18080")
    parser.add_argument("--mysql", default=os.environ.get("CAMPUS_E2E_MYSQL", "mysql"))
    parser.add_argument("--db-host", default="127.0.0.1")
    parser.add_argument("--db-port", default="3308")
    parser.add_argument("--db-user", default="root")
    parser.add_argument("--db-password", default=os.environ.get("CAMPUS_E2E_DB_PASSWORD", ""))
    parser.add_argument("--db-name", default="campus_loop")
    parser.add_argument("--output-dir", default="docs/test/evidence/chat-rr")
    args = parser.parse_args()

    run_id = time.strftime("%H%M%S") + secrets.token_hex(2)
    args.output_dir = Path(args.output_dir) / run_id
    args.output_dir.mkdir(parents=True, exist_ok=True)

    try:
        item_status, item_body = http_json("GET", args.backend_url + f"/api/v1/items/{ITEM_ID}")
        if item_status != 200:
            raise RuntimeError(f"商品不可用: HTTP {item_status} {item_body}")
        isolation = db_query(args, "SELECT @@transaction_isolation")
        rounds = []
        for round_index in range(1, ROUNDS + 1):
            username = f"cr{run_id}{round_index}"[:20]
            register_status, register_body = http_json(
                "POST", args.backend_url + "/api/v1/auth/register",
                {"username": username, "password": DEMO_PASSWORD,
                 "nickname": f"并发回归{round_index}", "role": "USER"},
            )
            if register_status != 200:
                raise RuntimeError(f"注册失败: HTTP {register_status} {register_body}")
            buyer_id = str(register_body["data"]["id"])
            login_status, login_body = http_json(
                "POST", args.backend_url + "/api/v1/auth/login",
                {"username": username, "password": DEMO_PASSWORD},
            )
            if login_status != 200:
                raise RuntimeError(f"登录失败: HTTP {login_status}")
            token = login_body["data"]["token"]

            barrier = threading.Barrier(THREADS)

            def call_one():
                barrier.wait(10)
                status, body = http_json(
                    "POST", args.backend_url + "/api/v1/conversations",
                    {"itemId": ITEM_ID}, token=token,
                )
                return status, (body.get("data") or {}).get("id") if isinstance(body, dict) else None

            with ThreadPoolExecutor(max_workers=THREADS) as pool:
                responses = list(pool.map(lambda _: call_one(), range(THREADS)))

            statuses = [status for status, _ in responses]
            ids = {conversation_id for _, conversation_id in responses if conversation_id}
            db_rows = db_query(
                args,
                f"SELECT COUNT(*) FROM conversation WHERE item_id={ITEM_ID} AND buyer_id={buyer_id}",
            )
            round_ok = (
                all(status == 200 for status in statuses)
                and len(ids) == 1
                and db_rows == "1"
            )
            rounds.append({
                "round": round_index,
                "buyerId": buyer_id,
                "username": username,
                "httpStatuses": statuses,
                "conversationIds": sorted(ids),
                "dbConversationRows": int(db_rows),
                "status": "PASS" if round_ok else "FAIL",
            })
            if not round_ok:
                raise RuntimeError(f"第 {round_index} 轮失败: {rounds[-1]}")

        result = {
            "case": "C-01-CHAT-RR-CONCURRENCY",
            "status": "PASS",
            "executedAt": datetime.now(ZoneInfo("Asia/Shanghai")).isoformat(timespec="seconds"),
            "itemId": ITEM_ID,
            "mysqlTransactionIsolation": isolation,
            "threadsPerRound": THREADS,
            "rounds": rounds,
        }
        path = args.output_dir / "chat-rr-concurrency-result.json"
        path.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"PASS {path}")
        return 0
    except Exception as exc:  # noqa: BLE001
        failure = {
            "case": "C-01-CHAT-RR-CONCURRENCY",
            "status": "FAIL",
            "executedAt": datetime.now(ZoneInfo("Asia/Shanghai")).isoformat(timespec="seconds"),
            "error": f"{type(exc).__name__}: {exc}",
            "itemId": ITEM_ID,
            "threadsPerRound": THREADS,
            "roundsTarget": ROUNDS,
        }
        path = args.output_dir / "chat-rr-concurrency-result.json"
        path.write_text(json.dumps(failure, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"FAIL {exc}", file=sys.stderr)
        return 1


def db_query(args: argparse.Namespace, sql: str) -> str:
    env = os.environ.copy()
    if args.db_password:
        env["MYSQL_PWD"] = args.db_password
    completed = subprocess.run(
        [
            args.mysql,
            f"--host={args.db_host}", f"--port={args.db_port}", f"--user={args.db_user}",
            f"--database={args.db_name}", "--batch", "--skip-column-names",
            "--default-character-set=utf8mb4", f"--execute={sql}",
        ],
        capture_output=True, text=True, env=env,
    )
    if completed.returncode != 0:
        raise RuntimeError(completed.stderr.strip() or "mysql query failed")
    return completed.stdout.strip()


if __name__ == "__main__":
    sys.exit(main())
