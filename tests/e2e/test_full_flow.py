#!/usr/bin/env python3
"""Campus Loop 真实主流程 Selenium 端到端测试（#12 / #42）。

从干净隔离 MySQL 的种子数据开始，使用两个真实浏览器会话（买家、商家）：
注册登录 → 买卖双方购买会员/模拟支付 → 商家发布多图富文本商品 →
买家搜索并查看详情 → 站内信问答 → 买家真实下单锁单 → 商家确认 →
买家确认线下完成 → 买家评价 → 商家信誉更新；最后验证管理员角色守卫与数据库状态。

不使用 SQL 已完成订单夹具，不 Mock 接口。通过 SELECT 核对 MySQL 终态。
"""

from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
import time
import urllib.parse
import uuid
from argparse import Namespace
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

from selenium.webdriver.common.by import By

from test_campus_loop import Browser, http_json


def confirm_dialog(browser: Browser) -> None:
    def primary(driver):
        for button in driver.find_elements(By.CSS_SELECTOR, ".el-message-box__btns .el-button--primary"):
            if button.is_displayed():
                return button
        return None

    browser.wait.until(primary).click()


def api_login(backend_url: str, username: str, password: str) -> str:
    status, body = http_json(
        "POST", backend_url + "/api/v1/auth/login",
        {"username": username, "password": password},
    )
    if status != 200 or body.get("code") != 0:
        raise RuntimeError(f"{username} API 登录失败: HTTP {status} {body}")
    return body["data"]["token"]


def purchase_membership(browser: Browser) -> None:
    browser.get("/membership")
    browser.wait_path("/membership")
    browser.wait_text("模拟支付")
    browser.wait_text("未开通")
    browser.click_button("创建会员订单")
    browser.click_button("模拟支付成功")
    browser.wait_text("有效会员")


def db_query(args: argparse.Namespace, sql: str) -> str:
    env = os.environ.copy()
    if args.db_password:
        env["MYSQL_PWD"] = args.db_password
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


def db_verify(args: argparse.Namespace, order_id: str, item_id: str,
              merchant_id: str, buyer_id: str, conversation_id: str) -> dict:
    def digits(value: str) -> str:
        safe = "".join(ch for ch in value if ch.isdigit())
        if not safe:
            raise ValueError(f"非数字 ID: {value!r}")
        return safe

    oid, iid = digits(order_id), digits(item_id)
    mid, bid, cid = digits(merchant_id), digits(buyer_id), digits(conversation_id)
    order_row = db_query(
        args,
        f"SELECT status, item_id, buyer_id, seller_id, completed_at FROM trade_order WHERE id={oid}",
    ).split("\t")
    item_row = db_query(args, f"SELECT status, seller_id FROM item WHERE id={iid}").split("\t")
    review_row = db_query(
        args, f"SELECT COUNT(*), MAX(rating), MAX(content) FROM review WHERE order_id={oid}"
    ).split("\t")
    conversation_row = db_query(
        args,
        f"SELECT COUNT(*) FROM conversation WHERE id={cid} AND item_id={iid} "
        f"AND buyer_id={bid} AND seller_id={mid}",
    ).split("\t")
    return {
        "orderStatus": order_row[0] if len(order_row) > 0 else "",
        "orderItemId": order_row[1] if len(order_row) > 1 else "",
        "orderBuyerId": order_row[2] if len(order_row) > 2 else "",
        "orderSellerId": order_row[3] if len(order_row) > 3 else "",
        "orderCompletedAt": order_row[4] if len(order_row) > 4 else "",
        "itemStatus": item_row[0] if len(item_row) > 0 else "",
        "itemSellerId": item_row[1] if len(item_row) > 1 else "",
        "reviewCount": review_row[0] if len(review_row) > 0 else "",
        "reviewMaxRating": review_row[1] if len(review_row) > 1 else "",
        "reviewContent": review_row[2] if len(review_row) > 2 else "",
        "conversationCount": conversation_row[0] if len(conversation_row) > 0 else "",
        "messageCount": db_query(args, f"SELECT COUNT(*) FROM message WHERE conversation_id={cid}"),
        "unreadCount": db_query(args, f"SELECT COUNT(*) FROM message WHERE conversation_id={cid} AND is_read=0"),
        "buyerPaidMemberships": db_query(
            args, f"SELECT COUNT(*) FROM membership_order WHERE user_id={bid} AND status='PAID'"
        ),
        "merchantPaidMemberships": db_query(
            args, f"SELECT COUNT(*) FROM membership_order WHERE user_id={mid} AND status='PAID'"
        ),
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:5173")
    parser.add_argument("--backend-url", default="http://127.0.0.1:8080")
    parser.add_argument("--mysql", default=os.environ.get("CAMPUS_E2E_MYSQL", "mysql"))
    parser.add_argument("--db-host", default="127.0.0.1")
    parser.add_argument("--db-port", default="3306")
    parser.add_argument("--db-user", default="root")
    parser.add_argument("--db-password", default=os.environ.get("CAMPUS_E2E_DB_PASSWORD", ""))
    parser.add_argument("--db-name", default="campus_loop_bverify")
    parser.add_argument("--timeout", type=float, default=20)
    parser.add_argument("--headed", action="store_true")
    parser.add_argument("--output-dir", default="docs/test/evidence/e2e")
    parser.add_argument("--git-head", default="unknown")
    args = parser.parse_args()

    args.run_id = time.strftime("%m%d-%H%M%S") + "-" + uuid.uuid4().hex[:4]
    args.output_dir = Path(args.output_dir) / f"full-{args.run_id}"
    args.output_dir.mkdir(parents=True, exist_ok=True)
    for env_name in ("TEMP", "TMP"):
        os.environ[env_name] = str(args.output_dir.resolve())
    suffix = uuid.uuid4().hex[:6]
    buyer_username = f"e2e_fb_{suffix}"
    merchant_username = f"e2e_fm_{suffix}"
    buyer_nickname = f"全流程买家-{suffix}"
    merchant_nickname = f"全流程商家-{suffix}"
    password = "E2ePass123"
    title = f"全流程闲置教材 {suffix}"
    price = "66.60"
    buyer_message = f"全流程咨询：键盘还在吗？{suffix}"
    seller_message = f"全流程回复：可以，周末图书馆见 {suffix}"
    review_text = f"全流程真实订单评价：物品与描述一致 {suffix}"

    browser_args = Namespace(
        base_url=args.base_url, backend_url=args.backend_url, run_id=args.run_id,
        timeout=args.timeout, headed=args.headed, output_dir=args.output_dir,
    )
    steps: list[dict[str, str]] = []
    screenshots: list[str] = []
    buyer = Browser(browser_args)
    merchant = Browser(browser_args)
    admin = None
    order_id = item_id = conversation_id = order_no = ""
    ids: dict[str, str] = {}
    api_evidence: dict = {}
    db_evidence: dict = {}
    try:
        health_status, health = http_json("GET", args.backend_url + "/api/v1/health")
        if health_status != 200 or health.get("data", {}).get("status") != "UP":
            raise RuntimeError(f"后端健康检查失败: HTTP {health_status} {health}")
        steps.append({"step": "确认真实后端与数据库健康", "detail": json.dumps(health.get("data"), ensure_ascii=False)})

        # 1. 两个新账号通过真实页面注册并购买会员。
        buyer.register(buyer_username, buyer_nickname, password, "USER")
        buyer.login(buyer_username, password)
        buyer.wait_text("普通用户")
        purchase_membership(buyer)
        buyer.screenshot("01-buyer-membership-active")
        steps.append({"step": "买家注册登录并模拟支付会员", "detail": f"username={buyer_username}"})

        merchant.register(merchant_username, merchant_nickname, password, "MERCHANT")
        merchant.login(merchant_username, password)
        merchant.wait_text("商家")
        purchase_membership(merchant)
        merchant.screenshot("02-merchant-membership-active")
        steps.append({"step": "商家注册登录并模拟支付会员", "detail": f"username={merchant_username}"})

        # 2. 商家发布带两张图片和富文本的新商品。
        merchant.get("/my/items")
        merchant.click_button("发布商品")
        merchant.wait_path("/items/new")
        merchant.select_option("分类", "图书教材")
        merchant.fill(merchant.form_input("标题"), title)
        merchant.fill(merchant.form_input("摘要"), "Selenium 主流程：多图、富文本、真实交易")
        merchant.fill(merchant.form_input("价格"), price)
        merchant.fill(
            merchant.form_textarea("描述"),
            "<p>主流程真实发布：<b>成色良好</b>，支持<em>线下验货</em>。</p>",
        )
        fixtures = Path(__file__).resolve().parent / "fixtures"
        for index, image_name in enumerate(("e2e-cover-1.png", "e2e-cover-2.png"), start=1):
            file_inputs = merchant.driver.find_elements(By.CSS_SELECTOR, "input[type='file']")
            if not file_inputs:
                raise AssertionError("发布表单缺少图片上传控件")
            file_inputs[0].send_keys(str(fixtures / image_name))
            merchant.wait.until(
                lambda d, expected=index: len(d.find_elements(By.CSS_SELECTOR, ".img-preview")) >= expected
            )
        merchant.click_button("提交发布")
        merchant.wait_path("/my/items")
        merchant.wait_row(title)
        merchant.wait_text("在售")
        merchant.screenshot("03-merchant-item-published")
        steps.append({"step": "商家发布多图/富文本商品并看到在售", "detail": title})

        q = urllib.parse.urlencode({"keyword": title, "page": 1, "pageSize": 10})
        status, item_list = http_json("GET", args.backend_url + "/api/v1/items?" + q)
        if status != 200 or item_list.get("code") != 0:
            raise RuntimeError(f"公开搜索接口失败: HTTP {status} {item_list}")
        item = next((i for i in item_list["data"]["items"] if i.get("title") == title), None)
        if not item:
            raise RuntimeError(f"公开搜索未找到新商品: {item_list}")
        item_id = str(item["id"])
        buyer_id = buyer.driver.execute_script("return localStorage.getItem('userId')")
        merchant_id = merchant.driver.execute_script("return localStorage.getItem('userId')")
        ids = {"itemId": item_id, "buyerId": buyer_id, "merchantId": merchant_id}
        steps.append({"step": "公开搜索接口命中新发布商品", "detail": f"itemId={item_id}, buyerId={buyer_id}, merchantId={merchant_id}"})

        # 3. 买家在真实页面搜索并查看详情（两图与富文本）。
        buyer.get("/items")
        buyer.fill(buyer.input_by_placeholder("搜索标题或描述"), suffix)
        buyer.click_button("搜索")
        card = buyer.wait.until(lambda d: next(
            (c for c in d.find_elements(By.CSS_SELECTOR, ".item-card")
             if c.is_displayed() and title in c.text), None))
        steps.append({"step": "买家页面关键词搜索命中", "detail": title})
        card.click()
        buyer.wait.until(lambda d: buyer.path().rstrip("/") == f"/items/{item_id}")
        buyer.wait_text(title)
        buyer.wait_text("¥" + price)
        buyer.wait_text("图书教材")
        buyer.wait.until(lambda d: len(d.find_elements(By.CSS_SELECTOR, ".thumbs .thumb img")) == 2)
        buyer.wait.until(lambda d: all(
            img.get_attribute("complete") == "true" and int(img.get_attribute("naturalWidth") or 0) > 0
            for img in d.find_elements(By.CSS_SELECTOR, ".thumbs .thumb img")))
        if not buyer.driver.find_elements(By.CSS_SELECTOR, ".desc b"):
            raise AssertionError("详情未渲染富文本 <b> 内容")
        buyer.screenshot("04-public-item-detail")
        steps.append({"step": "买家查看详情：标题/价格/分类/两图/富文本", "detail": buyer.path()})

        # 4. 站内信：买家发起会话并发送；商家回复；买家页面轮询收到。
        buyer.click_button("咨询卖家")
        buyer.wait_path("/messages/")
        conversation_id = buyer.path().rstrip("/").split("/")[-1]
        buyer.wait_text(title)
        buyer.fill(buyer.input_by_placeholder("输入消息（1-1000 字）"), buyer_message)
        buyer.click_button("发送")
        buyer.wait_text(buyer_message)
        buyer.screenshot("05-buyer-chat-sent")
        steps.append({"step": "买家从商品详情发起会话并发送消息", "detail": f"conversationId={conversation_id}"})

        merchant.get("/messages")
        merchant.wait_text(title)
        conversation_card = merchant.wait.until(lambda d: next(
            (e for e in d.find_elements(By.CSS_SELECTOR, ".conversation-card")
             if e.is_displayed() and title in e.text and buyer_message in e.text), None))
        conversation_card.click()
        merchant.wait_path(f"/messages/{conversation_id}")
        merchant.wait_text(buyer_message)
        merchant.screenshot("06-merchant-chat-opened")
        merchant.fill(merchant.input_by_placeholder("输入消息（1-1000 字）"), seller_message)
        merchant.click_button("发送")
        merchant.wait_text(seller_message)
        steps.append({"step": "商家在站内信列表进入会话并回复", "detail": seller_message})

        buyer.wait_text(seller_message, timeout=15)
        buyer.screenshot("07-buyer-polling-received")
        steps.append({"step": "买家不刷新页面，轮询收到商家回复", "detail": "3 秒轮询生效"})

        # 5. 真实下单：买家从商品详情报价页下单，商家确认，买家确认完成。
        buyer.get(f"/items/{item_id}")
        buyer.wait_text("立即下单")
        buyer.screenshot("08-item-before-order")
        buyer.click_button("立即下单")
        buyer.wait.until(lambda d: buyer.path().startswith("/orders/"))
        buyer.wait_text("待商家确认")
        order_id = buyer.path().rstrip("/").split("/")[-1]
        order_no = buyer.driver.find_element(By.CSS_SELECTOR, ".order-no").text.strip()
        buyer.screenshot("09-order-created-pending")
        steps.append({"step": "买家从详情页真实创建订单，商品锁定待确认", "detail": f"orderId={order_id}, orderNo={order_no}"})

        merchant.get("/orders")
        order_row = merchant.wait_row_with_button(order_no, "确认订单")
        merchant.click_button("确认订单", order_row)
        confirm_dialog(merchant)
        merchant.wait_text("已确认，待线下完成")
        merchant.screenshot("10-merchant-confirmed")
        steps.append({"step": "商家在订单管理确认订单", "detail": "PENDING_CONFIRM → CONFIRMED"})

        buyer.get(f"/orders/{order_id}")
        buyer.wait_text("已确认，待线下完成")
        buyer.click_button("确认完成")
        confirm_dialog(buyer)
        buyer.wait_text("已完成")
        buyer.screenshot("11-buyer-completed")
        steps.append({"step": "买家确认线下交易完成", "detail": "CONFIRMED → COMPLETED"})

        # 6. 从真实已完成订单评价，商家信誉页更新。
        buyer.click_button("去评价")
        buyer.wait_path("/my/reviews")
        review_row = buyer.wait_row_with_button(title, "去评价")
        buyer.click_button("去评价", review_row)
        buyer.wait_path(f"/orders/{order_id}/review")
        rate = buyer.wait.until(lambda d: d.find_element(By.CSS_SELECTOR, ".el-rate"))
        items = rate.find_elements(By.CSS_SELECTOR, ".el-rate__item")
        if len(items) != 5:
            raise AssertionError(f"评分控件应有 5 星，实际 {len(items)}")
        items[4].click()
        buyer.fill(buyer.input_by_placeholder("分享商品状况、线下交易体验等"), review_text)
        buyer.click_button("提交评价")
        buyer.wait_text("评价提交成功")
        buyer.screenshot("12-buyer-review-submitted")
        steps.append({"step": "买家对真实已完成订单提交 5 星文字评价", "detail": "一单一评"})

        buyer.click_button("查看商家信誉")
        buyer.wait_path(f"/sellers/{merchant_id}")
        buyer.wait_text(review_text)
        buyer.wait_text(buyer_nickname)
        buyer.wait_text("1 条评价")
        buyer.wait_text("5.0")
        buyer.screenshot("13-seller-reputation-updated")
        steps.append({"step": "商家信誉页展示新评价、买家昵称与信誉结果", "detail": "reviewCount=1, averageRating=5.0"})

        buyer.get("/my/reviews")
        buyer.wait_path("/my/reviews")
        reviewed_row = buyer.wait_row_with_button(title, "查看评价")
        if "已评价" not in reviewed_row.text:
            raise AssertionError("提交后评价入口未显示已评价")
        buyer.screenshot("14-my-reviews-reviewed")
        steps.append({"step": "买家评价入口更新为已评价", "detail": "列表状态与提交结果一致"})

        # 7. 管理员角色验证（第三个真实浏览器会话）。
        admin = Browser(browser_args)
        admin.login("admin", expected_path="/admin/users")
        admin.wait_text("用户与商家管理")
        admin.screenshot("15-admin-users")
        admin.get("/orders")
        admin.wait_path("/403")
        admin.wait_text("无权限访问该页面")
        admin.screenshot("16-admin-role-guard")
        steps.append({"step": "管理员角色登录、用户管理可访问、订单页被守卫拒绝", "detail": "三角色切换与权限隔离"})

        # 8. API 与 MySQL 双向核对真实状态。
        buyer_token = api_login(args.backend_url, buyer_username, password)
        merchant_token = api_login(args.backend_url, merchant_username, password)
        status, order_body = http_json(
            "GET", args.backend_url + f"/api/v1/orders/{order_id}", token=buyer_token)
        if status != 200 or order_body.get("data", {}).get("status") != "COMPLETED":
            raise RuntimeError(f"买家订单 API 状态不符合预期: HTTP {status} {order_body}")
        order_view = order_body["data"]
        status2, merchant_order = http_json(
            "GET", args.backend_url + f"/api/v1/orders/{order_id}", token=merchant_token)
        if status2 != 200 or merchant_order.get("data", {}).get("status") != "COMPLETED":
            raise RuntimeError(f"商家订单 API 状态不符合预期: HTTP {status2} {merchant_order}")
        status3, reviewable = http_json(
            "GET", args.backend_url + "/api/v1/reviews/reviewable-orders", token=buyer_token)
        entry = next((x for x in reviewable.get("data", []) if x.get("orderId") == order_id), None)
        if status3 != 200 or not entry or not entry.get("reviewed") or not entry.get("reviewId"):
            raise RuntimeError(f"评价入口 API 未显示已评价: HTTP {status3} {reviewable}")
        status4, reputation = http_json(
            "GET", args.backend_url + f"/api/v1/merchants/{merchant_id}/reputation")
        if status4 != 200 or reputation.get("data", {}).get("reviewCount") != 1 \
                or reputation.get("data", {}).get("averageRating") != "5.0":
            raise RuntimeError(f"商家信誉 API 不符合预期: HTTP {status4} {reputation}")
        status5, item_reviews = http_json(
            "GET", args.backend_url + f"/api/v1/items/{item_id}/reviews")
        reviews_data = item_reviews.get("data", {})
        if status5 != 200 or reviews_data.get("total") != 1 \
                or reviews_data.get("items", [{}])[0].get("content") != review_text \
                or reviews_data.get("items", [{}])[0].get("buyerNickname") != buyer_nickname:
            raise RuntimeError(f"商品评价 API 不符合预期: HTTP {status5} {item_reviews}")
        api_evidence = {
            "order": order_view,
            "merchantOrderStatus": merchant_order["data"]["status"],
            "reviewableOrders": reviewable["data"],
            "reputation": reputation["data"],
            "itemReviews": reviews_data,
        }
        steps.append({"step": "API 核对订单/评价入口/商家信誉/商品评价", "detail": "全部与页面一致"})

        db_evidence = db_verify(args, order_id, item_id, merchant_id, buyer_id, conversation_id)
        expected = {
            "orderStatus": "COMPLETED", "itemStatus": "SOLD", "reviewCount": "1",
            "reviewMaxRating": "5", "reviewContent": review_text, "conversationCount": "1",
            "messageCount": "2", "unreadCount": "0", "buyerPaidMemberships": "1",
            "merchantPaidMemberships": "1",
        }
        for key, value in expected.items():
            if db_evidence.get(key) != value:
                raise RuntimeError(f"MySQL {key} 期望 {value!r}，实际 {db_evidence.get(key)!r}: {db_evidence}")
        if not db_evidence.get("orderCompletedAt"):
            raise RuntimeError("MySQL 订单 completed_at 为空")
        steps.append({"step": "MySQL 核对订单/商品终态、评价、会话消息与会员订单", "detail": json.dumps(db_evidence, ensure_ascii=False)})

        screenshots = buyer.shots + merchant.shots + (admin.shots if admin else [])
        result = {
            "case": "QA-01-FULL-MAIN-FLOW",
            "status": "PASS",
            "executedAt": datetime.now(ZoneInfo("Asia/Shanghai")).isoformat(timespec="seconds"),
            "gitHead": args.git_head,
            "environment": {
                "baseUrl": args.base_url, "backendUrl": args.backend_url,
                "database": args.db_name, "mysqlHost": args.db_host, "mysqlPort": args.db_port,
                "browser": "Microsoft Edge (Selenium Manager)", "headless": not args.headed,
            },
            "accounts": {
                "buyer": {"username": buyer_username, "nickname": buyer_nickname, "id": buyer_id},
                "merchant": {"username": merchant_username, "nickname": merchant_nickname, "id": merchant_id},
            },
            "item": {"id": item_id, "title": title, "price": price},
            "order": {"id": order_id, "orderNo": order_no},
            "conversation": {"id": conversation_id, "buyerMessage": buyer_message, "sellerMessage": seller_message},
            "review": {"content": review_text, "rating": 5},
            "api": api_evidence,
            "mysql": db_evidence,
            "steps": steps,
            "screenshots": screenshots,
            "scope": [
                "真实 Vite 前端 + Spring Boot 后端 + 隔离 MySQL；无接口 Mock",
                "两个新注册账号通过真实页面购买会员并模拟支付",
                "商家发布两张 PNG 图片/富文本商品，买家搜索并查看",
                "买家与商家双会话真实站内信问答，买家轮询收到回复",
                "真实下单→商家确认→买家确认完成→商品 SOLD→对真实订单评价→商家信誉更新",
                "管理员角色与权限守卫；API 与 MySQL 终态核对",
            ],
        }
        result_path = args.output_dir / "full-e2e-result.json"
        result_path.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"PASS {result_path}")
        print(f"steps={len(steps)} screenshots={len(screenshots)} order={order_no} item={item_id}")
        return 0
    except Exception as exc:  # noqa: BLE001
        for name, browser in (("buyer", buyer), ("merchant", merchant), ("admin", admin)):
            if browser is None:
                continue
            try:
                browser.screenshot(f"99-full-{name}-failure")
            except Exception:
                pass
        screenshots = buyer.shots + merchant.shots + (admin.shots if admin else [])
        result = {
            "case": "QA-01-FULL-MAIN-FLOW", "status": "FAIL",
            "executedAt": datetime.now(ZoneInfo("Asia/Shanghai")).isoformat(timespec="seconds"),
            "gitHead": args.git_head, "error": f"{type(exc).__name__}: {exc}",
            "ids": ids, "moduleIds": {"orderId": order_id, "conversationId": conversation_id},
            "api": api_evidence, "mysql": db_evidence, "steps": steps, "screenshots": screenshots,
        }
        result_path = args.output_dir / "full-e2e-result.json"
        result_path.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"FAIL {result_path}: {exc}", file=sys.stderr)
        return 1
    finally:
        buyer.close()
        merchant.close()
        if admin is not None:
            admin.close()


if __name__ == "__main__":
    sys.exit(main())
