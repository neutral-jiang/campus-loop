#!/usr/bin/env python3
"""C-02 真实浏览器订单主链路：下单 → 商家确认 → 买家完成。

前置：真实 MySQL 已导入 schema/seed，后端和 Vite 前端已启动；使用隔离测试库。
本脚本不复用 SQL 已完成订单夹具，所有订单动作都经浏览器页面和真实 API 完成。
"""

from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
import time
import urllib.parse
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

from selenium.webdriver.common.by import By

from test_campus_loop import Browser, DEMO_PASSWORD, http_json

ORDER_ITEM_ID = 2
ORDER_ITEM_CATEGORY = "数码电子"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:5173")
    parser.add_argument("--backend-url", default="http://127.0.0.1:8080")
    parser.add_argument("--mysql", default=os.environ.get("CAMPUS_E2E_MYSQL", "mysql"))
    parser.add_argument("--db-host", default="127.0.0.1")
    parser.add_argument("--db-port", default="3308")
    parser.add_argument("--db-user", default="root")
    parser.add_argument("--db-password", default=os.environ.get("CAMPUS_E2E_DB_PASSWORD", ""))
    parser.add_argument("--db-name", default="campus_loop")
    parser.add_argument("--timeout", type=float, default=20)
    parser.add_argument("--headed", action="store_true")
    parser.add_argument("--output-dir", default="docs/test/evidence/e2e")
    args = parser.parse_args()

    args.run_id = time.strftime("%H%M%S")
    args.output_dir = Path(args.output_dir) / f"order-{args.run_id}"
    args.output_dir.mkdir(parents=True, exist_ok=True)
    for env_name in ("TEMP", "TMP"):
        os.environ[env_name] = str(args.output_dir)

    steps: list[dict[str, str]] = []
    screenshots: list[str] = []
    order_id = ""
    order_no = ""
    analytics: dict = {}
    db_after: dict = {}
    browser = Browser(args)
    try:
        # 使用种子商品 2（merchant_demo 发布、ON_SALE），确保这是真实商品而非评价夹具。
        status, body = http_json("GET", args.backend_url + f"/api/v1/items/{ORDER_ITEM_ID}")
        if status != 200:
            raise RuntimeError(f"种子商品不可用: HTTP {status} {body}")
        steps.append({"step": "确认种子商品 2 为 ON_SALE", "detail": body.get("data", {}).get("title", "")})

        browser.login("student_demo")
        browser.get(f"/items/{ORDER_ITEM_ID}")
        browser.wait_text("立即下单")
        browser.screenshot("01-item-before-order")
        browser.click_button("立即下单")
        browser.wait_path("/orders/")
        browser.wait_text("待商家确认")
        order_id = browser.path().rstrip("/").split("/")[-1]
        order_no = browser.driver.find_element(By.CSS_SELECTOR, ".order-no").text.strip()
        browser.screenshot("02-order-created-pending")
        steps.append({"step": "买家 student_demo 在商品详情点击立即下单", "detail": f"orderId={order_id}, orderNo={order_no}"})

        browser.logout()
        browser.login("merchant_demo")
        browser.get("/orders")
        row = browser.wait_row_with_button(order_no, "确认订单")
        browser.click_button("确认订单", row)
        confirm_dialog(browser)
        browser.wait_text("已确认，待线下完成")
        browser.screenshot("03-merchant-confirmed")
        steps.append({"step": "商家 merchant_demo 在订单管理确认订单", "detail": "PENDING_CONFIRM → CONFIRMED"})

        browser.logout()
        browser.login("student_demo")
        browser.get(f"/orders/{order_id}")
        browser.wait_text("已确认，待线下完成")
        browser.click_button("确认完成")
        confirm_dialog(browser)
        browser.wait_text("已完成")
        browser.screenshot("04-buyer-completed")
        steps.append({"step": "买家 student_demo 确认线下交易完成", "detail": "CONFIRMED → COMPLETED"})

        # 真实 API + 真实 MySQL 指标：D 域运营接口应能通过 C 域 Provider 读到这笔已完成订单。
        login_status, login_body = http_json(
            "POST", args.backend_url + "/api/v1/auth/login",
            {"username": "admin", "password": DEMO_PASSWORD},
        )
        if login_status != 200:
            raise RuntimeError(f"admin 登录失败: HTTP {login_status}")
        admin_token = login_body["data"]["token"]
        today = datetime.now(ZoneInfo("Asia/Shanghai")).date().isoformat()
        query = urllib.parse.urlencode({"from": today, "to": today})
        analytics_status, analytics_body = http_json(
            "GET", args.backend_url + f"/api/v1/admin/analytics/overview?{query}",
            token=admin_token,
        )
        if analytics_status != 200:
            raise RuntimeError(f"运营概览失败: HTTP {analytics_status} {analytics_body}")
        analytics = analytics_body.get("data", {})
        categories = analytics.get("hotCategories") or []
        if not analytics.get("metricsAvailable"):
            raise RuntimeError("运营统计 metricsAvailable=false，C 域 Provider 未被 D 域选中")
        if analytics.get("completedOrderCount", 0) < 1:
            raise RuntimeError("运营统计没有计入刚完成的真实订单")
        if not any(c.get("categoryName") == ORDER_ITEM_CATEGORY for c in categories):
            raise RuntimeError(f"运营统计热门类别未包含 {ORDER_ITEM_CATEGORY}: {categories}")
        steps.append({
            "step": "管理员运营接口校验 C 域 PlatformMetricsProvider",
            "detail": f"completedOrderCount={analytics.get('completedOrderCount')}, "
                      f"hotCategories={len(categories)}",
        })

        db_after = db_verify(args, order_id)
        if db_after.get("orderStatus") != "COMPLETED" or db_after.get("itemStatus") != "SOLD":
            raise RuntimeError(f"MySQL 状态不符合预期: {db_after}")
        steps.append({"step": "MySQL 核对订单/商品终态", "detail": json.dumps(db_after, ensure_ascii=False)})

        result = {
            "case": "C-02-ORDER-FLOW",
            "status": "PASS",
            "executedAt": datetime.now(ZoneInfo("Asia/Shanghai")).isoformat(timespec="seconds"),
            "baseUrl": args.base_url,
            "backendUrl": args.backend_url,
            "mysql": db_after,
            "order": {"id": order_id, "orderNo": order_no, "itemId": ORDER_ITEM_ID},
            "analytics": analytics,
            "steps": steps,
            "screenshots": browser.shots,
        }
        result_path = args.output_dir / "order-e2e-result.json"
        result_path.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"PASS {result_path}")
        return 0
    except Exception as exc:  # noqa: BLE001
        try:
            browser.screenshot("99-order-flow-failure")
        except Exception:
            pass
        failure = {
            "case": "C-02-ORDER-FLOW",
            "status": "FAIL",
            "error": f"{type(exc).__name__}: {exc}",
            "steps": steps,
            "order": {"id": order_id, "orderNo": order_no, "itemId": ORDER_ITEM_ID},
            "screenshots": browser.shots,
        }
        (args.output_dir / "order-e2e-result.json").write_text(
            json.dumps(failure, ensure_ascii=False, indent=2), encoding="utf-8"
        )
        print(f"FAIL {exc}", file=sys.stderr)
        return 1
    finally:
        browser.close()


def confirm_dialog(browser: Browser) -> None:
    def get_button(driver):
        buttons = driver.find_elements(By.CSS_SELECTOR, ".el-message-box__btns .el-button--primary")
        for button in buttons:
            if button.is_displayed():
                return button
        return None

    browser.wait.until(get_button).click()


def db_verify(args: argparse.Namespace, order_id: str) -> dict:
    env = os.environ.copy()
    if args.db_password:
        env["MYSQL_PWD"] = args.db_password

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

    order_status = query(
        "SELECT status FROM trade_order WHERE id=" + "".join(ch for ch in order_id if ch.isdigit())
    )
    item_status = query(f"SELECT status FROM item WHERE id={ORDER_ITEM_ID}")
    return {"orderStatus": order_status, "itemStatus": item_status}


if __name__ == "__main__":
    sys.exit(main())
