#!/usr/bin/env python3
"""OPS-01 本地静态部署冒烟脚本（仅标准库）。

验证拓扑：浏览器/客户端 -> 静态前端（SPA + /api、/uploads 同源代理）-> Spring Boot JAR -> MySQL。
默认使用仓库演示账号（密码 Campus@123，仅本地演示）；真实环境请通过 OPS_DEMO_PASSWORD 传入，
不要把真实密码写入仓库或证据。

用法（从仓库根目录执行）：
  python -X utf8 tests/ops/ops_deploy_smoke.py \
    --base-url http://127.0.0.1:8081 \
    --output docs/test/evidence/OPS-01/ops-deploy-evidence-round3-2026-12-30.json \
    --commit 146c034

前置：
  - 后端 JAR 与静态前端已按 docs/deployment/本地部署与运行.md 启动；
  - 静态前端把 /api、/uploads 同源代理到后端；
  - 上传目录中已有 deploy-check.txt（部署文档中给出了创建命令），用于验证 /uploads 静态映射。
"""

import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request


def make_client(base, timeout):
    def call(method, path, body=None, token=None):
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = "Bearer " + token
        data = None if body is None else json.dumps(body).encode("utf-8")
        req = urllib.request.Request(base + path, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                raw = resp.read()
                text = raw.decode("utf-8", errors="replace")
                try:
                    payload = json.loads(text)
                except Exception:
                    payload = text[:200]
                return resp.status, payload
        except urllib.error.HTTPError as e:
            text = e.read().decode("utf-8", errors="replace")
            try:
                payload = json.loads(text)
            except Exception:
                payload = text[:300]
            return e.code, payload
    return call


def main():
    parser = argparse.ArgumentParser(description="OPS-01 local static deployment smoke checks")
    parser.add_argument("--base-url", default="http://127.0.0.1:8081", help="静态前端同源代理地址")
    parser.add_argument("--output", default="ops-deploy-evidence.json", help="证据 JSON 输出路径")
    parser.add_argument("--commit", default="", help="被测 main 提交（写入证据，可选）")
    parser.add_argument("--admin-username", default="admin")
    parser.add_argument("--student-username", default="student_demo")
    parser.add_argument("--demo-password", default="", help="演示账号密码；默认读取 OPS_DEMO_PASSWORD，再退回仓库演示密码")
    parser.add_argument("--timeout", type=int, default=15)
    args = parser.parse_args()

    base = args.base_url.rstrip("/")
    password = args.demo_password or os.environ.get("OPS_DEMO_PASSWORD", "Campus@123")
    call = make_client(base, args.timeout)
    results = []

    def record(name, status, detail, ok=None):
        if ok is None:
            ok = 200 <= status < 300
        results.append({"check": name, "http": status, "detail": detail, "ok": ok})
        print(("PASS" if ok else "FAIL"), name, status, detail)

    status, health = call("GET", "/api/v1/health")
    record("health via static proxy", status, health)

    status, admin = call("POST", "/api/v1/auth/login", {"username": args.admin_username, "password": password})
    admin_token = admin.get("data", {}).get("token") if isinstance(admin, dict) else None
    record("admin login", status, admin.get("data", {}).get("user") if isinstance(admin, dict) else admin)

    status, student = call("POST", "/api/v1/auth/login", {"username": args.student_username, "password": password})
    student_token = student.get("data", {}).get("token") if isinstance(student, dict) else None
    record("student login", status, student.get("data", {}).get("user") if isinstance(student, dict) else student)

    status, cats = call("GET", "/api/v1/items/categories")
    names = [c["name"] for c in cats.get("data", [])] if isinstance(cats, dict) else []
    record("categories (actual path /items/categories)", status, names, ok=(status == 200 and len(names) == 6))

    status, items = call("GET", "/api/v1/items?page=1&pageSize=10")
    item_rows = [(i["id"], i["title"], i["status"]) for i in items.get("data", {}).get("items", [])] if isinstance(items, dict) else []
    record("public item list", status, item_rows, ok=(status == 200 and len(item_rows) >= 1))

    status, detail = call("GET", "/api/v1/items/2")
    record("public item detail id=2 (ON_SALE)", status, detail, ok=(status == 200 and detail.get("data", {}).get("id") == "2" if isinstance(detail, dict) else False))

    status, plans = call("GET", "/api/v1/membership/plans")
    record("membership plans", status, plans.get("data") if isinstance(plans, dict) else plans)

    status, me = call("GET", "/api/v1/membership/me", token=student_token)
    record("student membership me", status, me.get("data") if isinstance(me, dict) else me)

    status, users = call("GET", "/api/v1/admin/users?page=1&pageSize=10", token=admin_token)
    record("admin user list", status, users.get("data", {}).get("total") if isinstance(users, dict) else users)

    status, anns = call("GET", "/api/v1/announcements?page=1&pageSize=10")
    record("public announcements", status, anns.get("data", {}).get("total") if isinstance(anns, dict) else anns)

    status, preview = call("GET", "/api/v1/admin/analytics/overview", token=admin_token)
    record("admin analytics preview (metricsAvailable expected false until C provider)", status, preview.get("data") if isinstance(preview, dict) else preview)

    for path in ["/", "/login", "/items", "/membership", "/admin/users", "/announcements"]:
        status, body = call("GET", path)
        record("static SPA " + path, status, "index.html" if isinstance(body, str) and "id=\"app\"" in body else str(body)[:80], ok=(status == 200))

    status, body = call("GET", "/uploads/deploy-check.txt")
    record("uploads static mapping", status, str(body)[:80], ok=(status == 200))

    ok_count = sum(1 for r in results if r["ok"])
    summary = {
        "script": "tests/ops/ops_deploy_smoke.py",
        "checkedAt": time.strftime("%Y-%m-%d %H:%M:%S"),
        "commit": args.commit or None,
        "base": base,
        "total": len(results),
        "passed": ok_count,
        "failed": len(results) - ok_count,
        "results": results,
    }
    out_dir = os.path.dirname(os.path.abspath(args.output))
    if out_dir:
        os.makedirs(out_dir, exist_ok=True)
    with open(args.output, "w", encoding="utf-8") as f:
        json.dump(summary, f, ensure_ascii=False, indent=2)
    print("SUMMARY", ok_count, "/", len(results), "passed; evidence:", args.output)
    return 0 if ok_count == len(results) else 1


if __name__ == "__main__":
    sys.exit(main())
