#!/usr/bin/env python3
"""QA-03 基础安全测试脚本。

只依赖 Python 标准库和本机 mysql 客户端；不打印或保存完整 JWT、密码哈希。
默认针对本地校园循环系统执行，输出可复核的 JSON 结果。
"""

from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime
from pathlib import Path
from typing import Any

PASSWORD = "Campus@123"
SEED_USERS = ("admin", "merchant_demo", "student_demo", "student_buyer")


class Client:
    def __init__(self, base_url: str, timeout: int = 20) -> None:
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout

    def request(
        self,
        method: str,
        path: str,
        payload: dict[str, Any] | None = None,
        token: str | None = None,
    ) -> dict[str, Any]:
        headers = {"Accept": "application/json"}
        data = None
        if payload is not None:
            headers["Content-Type"] = "application/json; charset=utf-8"
            data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        if token:
            headers["Authorization"] = f"Bearer {token}"
        request = urllib.request.Request(
            self.base_url + path, data=data, headers=headers, method=method
        )
        try:
            with urllib.request.urlopen(request, timeout=self.timeout) as response:
                status = response.status
                raw = response.read().decode("utf-8", errors="replace")
        except urllib.error.HTTPError as exc:
            status = exc.code
            raw = exc.read().decode("utf-8", errors="replace")
        parsed: Any = None
        try:
            parsed = json.loads(raw)
        except json.JSONDecodeError:
            pass
        return {"status": status, "body": parsed, "raw": raw}

    def login(self, username: str, password: str = PASSWORD) -> tuple[dict[str, Any], str | None]:
        result = self.request("POST", "/auth/login", {"username": username, "password": password})
        body = result["body"] if isinstance(result["body"], dict) else {}
        token = (body.get("data") or {}).get("token") if body.get("code") == 0 else None
        return result, token


class Recorder:
    def __init__(self) -> None:
        self.results: list[dict[str, Any]] = []

    def add(
        self,
        case_id: str,
        category: str,
        title: str,
        passed: bool,
        expected: str,
        actual: str,
        evidence: dict[str, Any],
    ) -> None:
        self.results.append(
            {
                "id": case_id,
                "category": category,
                "title": title,
                "status": "PASS" if passed else "FAIL",
                "expected": expected,
                "actual": actual,
                "evidence": evidence,
            }
        )


def mysql_query(args: argparse.Namespace, sql: str) -> list[list[str]]:
    command = [
        args.mysql,
        f"--host={args.db_host}",
        f"--port={args.db_port}",
        f"--user={args.db_user}",
        "--database=campus_loop",
        "--default-character-set=utf8mb4",
        "--batch",
        "--skip-column-names",
        f"--execute={sql}",
    ]
    env = os.environ.copy()
    if args.db_password:
        env["MYSQL_PWD"] = args.db_password
    completed = subprocess.run(command, capture_output=True, env=env, text=True)
    if completed.returncode != 0:
        raise RuntimeError(completed.stderr.strip() or "mysql query failed")
    return [line.split("\t") for line in completed.stdout.splitlines() if line.strip()]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:18080/api/v1")
    parser.add_argument("--mysql", default="mysql")
    parser.add_argument("--db-host", default="127.0.0.1")
    parser.add_argument("--db-port", type=int, default=3306)
    parser.add_argument("--db-user", default="root")
    parser.add_argument("--db-password", default="")
    parser.add_argument("--commit", default="unknown")
    parser.add_argument(
        "--output",
        default="docs/test/evidence/QA-03_security_2026-12-30.json",
    )
    args = parser.parse_args()

    client = Client(args.base_url)
    recorder = Recorder()
    health = client.request("GET", "/health")

    def login_token(username: str) -> str:
        result, token = client.login(username)
        if result["status"] != 200 or not token:
            raise RuntimeError(f"login failed for {username}: HTTP {result['status']}")
        return token

    admin = login_token("admin")
    merchant = login_token("merchant_demo")
    user_a = login_token("student_demo")
    user_b = login_token("student_buyer")

    # SEC-PW-01: 数据库中的密码必须是不可逆哈希，不能是种子明文。
    rows = mysql_query(
        args,
        "SELECT username, role, LEFT(password_hash, 4), CHAR_LENGTH(password_hash), "
        "(password_hash = 'Campus@123') FROM sys_user "
        "WHERE username IN ('admin','merchant_demo','student_demo','student_buyer') ORDER BY id",
    )
    hash_ok = len(rows) == 4 and all(
        row[2] in ("$2a$", "$2b$", "$2y$") and row[3] == "60" and row[4] == "0"
        for row in rows
    )
    admin_login, _ = client.login("admin")
    login_data = admin_login["body"].get("data", {}) if isinstance(admin_login["body"], dict) else {}
    response_text = admin_login["raw"]
    no_password_field = not any(
        marker in response_text for marker in ("passwordHash", "password_hash", "Campus@123", "$2a$", "$2b$")
    )
    recorder.add(
        "SEC-PW-01",
        "密码存储",
        "数据库密码为 BCrypt 哈希，登录响应不返回明文/哈希",
        hash_ok and no_password_field and admin_login["status"] == 200,
        "4 个种子账号均为 BCrypt 前缀、长度 60、不等于明文；登录响应无密码/哈希字段",
        f"账号数={len(rows)}；前缀/长度/明文={[(r[0], r[2], r[3], r[4]) for r in rows]}；"
        f"登录状态={admin_login['status']}；响应含密码字段={not no_password_field}",
        {
            "db_check": [
                {"username": r[0], "role": r[1], "password_prefix": r[2], "length": int(r[3]),
                 "is_seed_plaintext": int(r[4])}
                for r in rows
            ],
            "http": {"method": "POST", "path": "/auth/login", "username": "admin",
                     "status": admin_login["status"], "tokenIssued": bool(login_data.get("token")),
                     "responseFields": sorted(login_data.keys()) if isinstance(login_data, dict) else []},
        },
    )

    # SEC-AUTH-01: 三角色访问管理接口；未登录必须是 401。
    admin_resp = client.request("GET", "/admin/users?page=1&pageSize=10", token=admin)
    user_resp = client.request("GET", "/admin/users?page=1&pageSize=10", token=user_a)
    merchant_resp = client.request("GET", "/admin/users?page=1&pageSize=10", token=merchant)
    anon_resp = client.request("GET", "/admin/users?page=1&pageSize=10")
    auth_ok = (
        admin_resp["status"] == 200
        and user_resp["status"] == 403
        and merchant_resp["status"] == 403
        and anon_resp["status"] == 401
    )
    recorder.add(
        "SEC-AUTH-01",
        "越权/角色隔离",
        "管理员用户列表仅 ADMIN 可访问",
        auth_ok,
        "未登录=401；USER=403；MERCHANT=403；ADMIN=200",
        f"未登录={anon_resp['status']}；USER={user_resp['status']}；"
        f"MERCHANT={merchant_resp['status']}；ADMIN={admin_resp['status']}",
        {
            "method": "GET",
            "path": "/admin/users?page=1&pageSize=10",
            "matrix": {
                "anonymous": anon_resp["status"],
                "USER": user_resp["status"],
                "MERCHANT": merchant_resp["status"],
                "ADMIN": admin_resp["status"],
            },
        },
    )

    # SEC-AUTH-02: 注册不能自选 ADMIN（避免角色提升）。
    register_resp = client.request(
        "POST",
        "/auth/register",
        {
            "username": "qaadmin_attempt",
            "password": "Test1234",
            "nickname": "qa-admin-attempt",
            "role": "ADMIN",
        },
    )
    register_blocked = register_resp["status"] == 400
    recorder.add(
        "SEC-AUTH-02",
        "越权/角色提升",
        "注册接口拒绝 ADMIN 角色",
        register_blocked,
        "POST /auth/register role=ADMIN 被参数校验拒绝，HTTP 400",
        f"HTTP {register_resp['status']}；code={(register_resp['body'] or {}).get('code')}",
        {
            "method": "POST",
            "path": "/auth/register",
            "input": {"username": "qaadmin_attempt", "role": "ADMIN"},
            "status": register_resp["status"],
            "response": (register_resp["body"] or {}).get("message"),
        },
    )

    # SEC-IDOR-01: 跨用户访问会员订单必须被拒绝。
    create_resp = client.request(
        "POST", "/membership/orders", {"planCode": "MONTHLY"}, token=user_a
    )
    created = (create_resp["body"] or {}).get("data") or {}
    order_id = created.get("id")
    owner_resp = client.request("GET", f"/membership/orders/{order_id}", token=user_a)
    other_resp = client.request("GET", f"/membership/orders/{order_id}", token=user_b)
    admin_order_resp = client.request("GET", f"/membership/orders/{order_id}", token=admin)
    idor_ok = (
        bool(order_id)
        and create_resp["status"] == 200
        and owner_resp["status"] == 200
        and other_resp["status"] == 403
        and admin_order_resp["status"] in (403, 404)
    )
    recorder.add(
        "SEC-IDOR-01",
        "越权/跨用户资源",
        "会员订单只能由订单所有者访问",
        idor_ok,
        "student_demo 创建并访问 200；student_buyer 访问 403；ADMIN 访问 403/404（角色隔离）",
        f"创建={create_resp['status']}；本人={owner_resp['status']}；"
        f"他人={other_resp['status']}；ADMIN={admin_order_resp['status']}；orderId={order_id}",
        {
            "orderId": order_id,
            "createStatus": create_resp["status"],
            "ownerStatus": owner_resp["status"],
            "otherUserStatus": other_resp["status"],
            "adminStatus": admin_order_resp["status"],
            "otherUserMessage": (other_resp["body"] or {}).get("message"),
        },
    )

    # SEC-IDOR-02: C 域订单详情只允许订单买家/卖家，其他用户不得读取。
    order_owner = client.request("GET", "/orders/2", token=user_b)
    order_seller = client.request("GET", "/orders/2", token=merchant)
    order_other = client.request("GET", "/orders/2", token=user_a)
    order_admin = client.request("GET", "/orders/2", token=admin)
    order_anon = client.request("GET", "/orders/2")
    order_ok = (
        order_owner["status"] == 200
        and order_seller["status"] == 200
        and order_other["status"] == 404
        and order_admin["status"] == 403
        and order_anon["status"] == 401
    )
    recorder.add(
        "SEC-IDOR-02",
        "越权/跨用户资源",
        "订单详情只对订单买家/卖家可见",
        order_ok,
        "student_buyer（买家）=200；merchant_demo（卖家）=200；student_demo（第三方）=404；ADMIN=403；匿名=401",
        f"买家={order_owner['status']}；卖家={order_seller['status']}；"
        f"第三方={order_other['status']}；ADMIN={order_admin['status']}；匿名={order_anon['status']}",
        {
            "path": "/orders/2",
            "buyerStatus": order_owner["status"],
            "sellerStatus": order_seller["status"],
            "otherUserStatus": order_other["status"],
            "adminStatus": order_admin["status"],
            "anonymousStatus": order_anon["status"],
        },
    )

    # SEC-IDOR-03: C 域会话/消息只允许会话参与者；第三方、管理员、匿名都不得读写。
    chat_owner = client.request("GET", "/conversations/1", token=user_b)
    chat_seller = client.request("GET", "/conversations/1", token=merchant)
    chat_other = client.request("GET", "/conversations/1", token=user_a)
    chat_other_messages = client.request("GET", "/conversations/1/messages", token=user_a)
    message_count_before = int(mysql_query(
        args, "SELECT COUNT(*) FROM message WHERE conversation_id = 1")[0][0])
    chat_other_send = client.request(
        "POST", "/conversations/1/messages", {"content": "越权消息不应落库"}, token=user_a
    )
    message_count_after = int(mysql_query(
        args, "SELECT COUNT(*) FROM message WHERE conversation_id = 1")[0][0])
    chat_admin = client.request("GET", "/conversations/1", token=admin)
    chat_anon = client.request("GET", "/conversations/1")
    chat_ok = (
        chat_owner["status"] == 200
        and chat_seller["status"] == 200
        and chat_other["status"] == 403
        and chat_other_messages["status"] == 403
        and chat_other_send["status"] == 403
        and message_count_before == message_count_after
        and chat_admin["status"] == 403
        and chat_anon["status"] == 401
    )
    recorder.add(
        "SEC-IDOR-03",
        "越权/跨用户资源",
        "站内信会话与消息只对买卖双方可见",
        chat_ok,
        "student_buyer（买家）=200；merchant_demo（卖家）=200；student_demo（第三方）访问/读消息/发消息=403，且发送后 message 数量不变；ADMIN=403；匿名=401",
        f"买家={chat_owner['status']}；卖家={chat_seller['status']}；"
        f"第三方访问={chat_other['status']}，读消息={chat_other_messages['status']}，"
        f"发消息={chat_other_send['status']}，message={message_count_before}→{message_count_after}；"
        f"ADMIN={chat_admin['status']}；匿名={chat_anon['status']}",
        {
            "conversationId": "1",
            "buyerStatus": chat_owner["status"],
            "sellerStatus": chat_seller["status"],
            "otherGetStatus": chat_other["status"],
            "otherMessagesStatus": chat_other_messages["status"],
            "otherSendStatus": chat_other_send["status"],
            "messageCountBefore": message_count_before,
            "messageCountAfter": message_count_after,
            "adminStatus": chat_admin["status"],
            "anonymousStatus": chat_anon["status"],
        },
    )

    # SEC-INJ-01/02: 登录和商品搜索的 SQL 注入型输入不得绕过校验。
    sqli_login, _ = client.login("admin' OR '1'='1", "WrongPass1")
    keyword = "' OR 1=1 --"
    item_resp = client.request(
        "GET",
        "/items?keyword=" + urllib.parse.quote(keyword) + "&page=1&pageSize=10",
    )
    items = (item_resp["body"] or {}).get("data", {}).get("items", [])
    recorder.add(
        "SEC-INJ-01",
        "输入/注入防护",
        "登录用户名注入不会绕过认证",
        sqli_login["status"] in (400, 401) and not (
            isinstance(sqli_login["body"], dict)
            and (sqli_login["body"].get("data") or {}).get("token")
        ),
        "注入字符串 + 错误密码返回 400/401，不签发 Token",
        f"HTTP {sqli_login['status']}；code={(sqli_login['body'] or {}).get('code')}",
        {
            "method": "POST",
            "path": "/auth/login",
            "input": {"username": "admin' OR '1'='1", "password": "WrongPass1"},
            "status": sqli_login["status"],
            "message": (sqli_login["body"] or {}).get("message"),
        },
    )
    recorder.add(
        "SEC-INJ-02",
        "输入/注入防护",
        "商品关键词注入不会扩展为全量查询",
        item_resp["status"] == 200 and len(items) == 0,
        "GET /items keyword=\"' OR 1=1 --\" 返回 200，且不含字面关键词时结果数为 0",
        f"HTTP {item_resp['status']}；items={len(items)}",
        {
            "method": "GET",
            "path": "/items",
            "query": {"keyword": keyword, "page": "1", "pageSize": "10"},
            "status": item_resp["status"],
            "itemCount": len(items),
        },
    )

    # SEC-INFO-01: 登录失败不暴露账号存在性或内部错误信息。
    existing_bad, _ = client.login("admin", "WrongPass1")
    missing_bad, _ = client.login("no_such_user_qa03", "WrongPass1")
    messages = {
        "existing": (existing_bad["body"] or {}).get("message"),
        "missing": (missing_bad["body"] or {}).get("message"),
    }
    leak_markers = ("Exception", "SQL", "password_hash", "BCrypt", "stack")
    no_leak = all(
        marker not in (existing_bad["raw"] + missing_bad["raw"]) for marker in leak_markers
    )
    no_enumeration = existing_bad["status"] == missing_bad["status"] == 401 and messages["existing"] == messages["missing"]
    recorder.add(
        "SEC-INFO-01",
        "敏感信息/信息泄露",
        "错误密码与不存在账号返回一致，不泄露内部细节",
        no_leak and no_enumeration,
        "两者均 401 且 message 一致；响应不含异常/SQL/密码哈希标记",
        f"existing={existing_bad['status']}/{messages['existing']}；"
        f"missing={missing_bad['status']}/{messages['missing']}；leak={not no_leak}",
        {
            "existingStatus": existing_bad["status"],
            "missingStatus": missing_bad["status"],
            "existingMessage": messages["existing"],
            "missingMessage": messages["missing"],
            "leakMarkersFound": [m for m in leak_markers if m in existing_bad["raw"] + missing_bad["raw"]],
        },
    )

    environment = {
        "executedAt": datetime.now().astimezone().isoformat(timespec="seconds"),
        "baseUrl": args.base_url,
        "commit": args.commit,
        "healthStatus": health["status"],
        "healthBody": health["body"],
        "mysqlVersion": mysql_query(args, "SELECT VERSION()")[0][0],
        "temporaryMysql": "local temp instance for QA-03 evidence",
    }
    summary = {
        "total": len(recorder.results),
        "passed": sum(r["status"] == "PASS" for r in recorder.results),
        "failed": sum(r["status"] == "FAIL" for r in recorder.results),
    }
    output = {"environment": environment, "summary": summary, "results": recorder.results}
    output_path = Path(args.output)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(output, ensure_ascii=False, indent=2), encoding="utf-8")

    for result in recorder.results:
        print(f"{result['id']} [{result['status']}] {result['title']}")
    print(f"SUMMARY total={summary['total']} passed={summary['passed']} failed={summary['failed']}")
    print(f"EVIDENCE {output_path}")
    return 0 if summary["failed"] == 0 else 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # noqa: BLE001
        print(f"SECURITY_SMOKE_ERROR: {exc}", file=sys.stderr)
        sys.exit(2)
