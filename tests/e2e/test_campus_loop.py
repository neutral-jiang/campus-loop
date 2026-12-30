#!/usr/bin/env python3
"""Campus Loop 真实浏览器端到端测试（Selenium + Edge）。

针对已经启动的真实前端、真实后端和真实 MySQL 执行；不 Mock 接口、不改前端构建产物。
当前可用业务覆盖：注册登录、三角色切换、会员模拟支付、商家发布多图/富文本商品、
公开搜索与详情、买家评价入口/提交、商家信誉更新。

聊天和完整下单主链路依赖 C 域 #8/#9。脚本会探测 OpenAPI 并把缺失项如实记为 BLOCKED，
不会把已通过的局部用例表述为完整主流程通过。
"""

from __future__ import annotations

import argparse
import json
import os
import secrets
import shutil
import subprocess
import sys
import tempfile
import time
import traceback
import urllib.error
import urllib.request
from datetime import datetime
from pathlib import Path
from typing import Any

from selenium import webdriver
from selenium.common.exceptions import StaleElementReferenceException
from selenium.webdriver.common.by import By
from selenium.webdriver.common.keys import Keys
from selenium.webdriver.edge.options import Options
from selenium.webdriver.support.ui import WebDriverWait

REPO_ROOT = Path(__file__).resolve().parents[2]
FIXTURES = Path(__file__).resolve().parent / "fixtures"
DEMO_PASSWORD = "Campus@123"
REVIEW_ORDER_ID = 9100
REVIEW_ITEM_TITLE = "宿舍小台灯"
# Edge may load its own MSN new-tab content in the background even in headless mode.
# Those browser-internal CSP/unload messages are not campus-loop application errors.
EDGE_INTERNAL_NOISE = ("ntp.msn.cn", "assets.msn.cn", "assets2.msn.cn", "www.msn.cn",
                       "microsoft.cbc", "edgeChromium")


def http_json(method: str, url: str, payload: dict[str, Any] | None = None,
              token: str | None = None, timeout: float = 15) -> tuple[int, Any]:
    headers = {"Accept": "application/json"}
    data = None
    if payload is not None:
        headers["Content-Type"] = "application/json; charset=utf-8"
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            return exc.code, json.loads(raw)
        except json.JSONDecodeError:
            return exc.code, raw


class Browser:
    def __init__(self, args: argparse.Namespace) -> None:
        self.args = args
        self.base_url = args.base_url.rstrip("/")
        work_root = Path(os.environ.get("CAMPUS_E2E_WORKDIR") or tempfile.gettempdir())
        self.work_dir = work_root / f"campus-e2e-{args.run_id}-{secrets.token_hex(2)}"
        self.work_dir.mkdir(parents=True, exist_ok=True)
        # Edge on some Windows sandboxes needs a writable TEMP and explicit user-data-dir.
        os.environ["TEMP"] = str(self.work_dir)
        os.environ["TMP"] = str(self.work_dir)
        self.profile_dir = self.work_dir / "edge-profile"
        options = Options()
        edge_binary = os.environ.get(
            "CAMPUS_E2E_EDGE_BINARY",
            r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        )
        if Path(edge_binary).is_file():
            # 显式指定二进制，避免精简环境缺失 ProgramFiles(x86) 时 Selenium Manager 探测为空。
            options.binary_location = edge_binary
        if not args.headed:
            options.add_argument("--headless=new")
        for flag in ("--disable-gpu", "--no-sandbox", "--disable-dev-shm-usage",
                     "--no-first-run", "--no-default-browser-check", "--disable-sync",
                     "--disable-features=msEdgeFirstRunExperience,msEdgeWelcomePage,msEdgeOnRamp",
                     "--window-size=1440,1000", f"--user-data-dir={self.profile_dir}"):
            options.add_argument(flag)
        options.set_capability("goog:loggingPrefs", {"browser": "ALL"})
        self.driver = webdriver.Edge(options=options)
        self.driver.set_page_load_timeout(25)
        self.wait = WebDriverWait(self.driver, args.timeout)
        self.args = args
        self.shots: list[str] = []

    def close(self) -> None:
        try:
            self.driver.quit()
        except Exception:
            pass
        shutil.rmtree(self.work_dir, ignore_errors=True)

    def get(self, path: str) -> None:
        self.driver.get(self.base_url + path)

    def path(self) -> str:
        url = self.driver.current_url
        return url[len(self.base_url):] if url.startswith(self.base_url) else url

    def wait_path(self, expected: str, timeout: float | None = None) -> None:
        WebDriverWait(self.driver, timeout or self.args.timeout).until(
            lambda d: self.path().startswith(expected))

    def body_text(self) -> str:
        return self.driver.find_element(By.TAG_NAME, "body").text

    def wait_text(self, text: str, timeout: float | None = None) -> None:
        WebDriverWait(self.driver, timeout or self.args.timeout).until(
            lambda d: text in self.body_text())

    def input_by_placeholder(self, placeholder: str):
        return self.wait.until(lambda d: next(
            (e for e in d.find_elements(By.CSS_SELECTOR, "input[placeholder], textarea[placeholder]")
             if e.is_displayed() and e.get_attribute("placeholder") == placeholder), None))

    def fill(self, element: Any, value: str) -> None:
        element.click()
        element.send_keys(Keys.CONTROL, "a")
        element.send_keys(Keys.BACKSPACE)
        element.send_keys(value)

    def form_input(self, label: str):
        locator = (By.XPATH,
                   f"//div[contains(@class,'el-form-item')][.//label[normalize-space(.)='{label}']]"
                   "//input[not(@type='file')]")
        return self.wait.until(lambda d: self._first_visible(d.find_elements(*locator)))

    def form_textarea(self, label: str):
        locator = (By.XPATH,
                   f"//div[contains(@class,'el-form-item')][.//label[normalize-space(.)='{label}']]"
                   "//textarea")
        return self.wait.until(lambda d: self._first_visible(d.find_elements(*locator)))

    @staticmethod
    def _first_visible(elements: list[Any]):
        for element in elements:
            try:
                if element.is_displayed():
                    return element
            except StaleElementReferenceException:
                continue
        return None

    def select_option(self, label: str, option_text: str) -> None:
        item = self.wait.until(lambda d: next(
            (e for e in d.find_elements(By.XPATH, f"//div[contains(@class,'el-form-item')]"
                                                 f"[.//label[normalize-space(.)='{label}']]")
             if e.is_displayed()), None))
        item.find_element(By.CSS_SELECTOR, ".el-select").click()

        def visible_option(d):
            for option in d.find_elements(By.CSS_SELECTOR, ".el-select-dropdown__item"):
                if option.is_displayed() and option.text.strip() == option_text:
                    return option
            return None

        self.wait.until(visible_option).click()

    def button(self, text: str, scope: Any | None = None):
        def probe(d):
            root = scope or d
            try:
                buttons = root.find_elements(By.TAG_NAME, "button")
            except StaleElementReferenceException:
                return None
            for button in buttons:
                try:
                    if button.is_displayed() and button.is_enabled() and button.text.strip() == text:
                        return button
                except StaleElementReferenceException:
                    continue
            return None

        return WebDriverWait(self.driver, self.args.timeout).until(probe)

    def click_button(self, text: str, scope: Any | None = None) -> None:
        button = self.button(text, scope)
        self.driver.execute_script("arguments[0].scrollIntoView({block:'center'});", button)
        button.click()

    def login(self, username: str, password: str = DEMO_PASSWORD,
              expected_path: str = "/items") -> None:
        self.get("/login")
        self.fill(self.form_input("用户名"), username)
        self.fill(self.form_input("密码"), password)
        self.click_button("登录")
        self.wait_path(expected_path)

    def logout(self) -> None:
        self.click_button("退出登录")
        self.wait_path("/login")

    def register(self, username: str, nickname: str, password: str, role: str) -> None:
        self.get("/register")
        if role == "MERCHANT":
            radio = self.wait.until(lambda d: next(
                (e for e in d.find_elements(By.XPATH, "//label[contains(@class,'el-radio')]")
                 if "商家" in e.text), None))
            radio.click()
        self.fill(self.input_by_placeholder("4-20 位字母、数字或下划线"), username)
        self.fill(self.input_by_placeholder("1-30 个字符"), nickname)
        self.fill(self.input_by_placeholder("6-32 位，至少包含字母和数字"), password)
        password_inputs = [e for e in self.driver.find_elements(By.CSS_SELECTOR, "input[type='password']")
                           if e.is_displayed()]
        self.fill(password_inputs[-1], password)
        self.click_button("注册")
        self.wait_path("/login")

    def wait_row(self, text: str):
        def probe(d):
            for row in d.find_elements(By.CSS_SELECTOR, ".el-table__row"):
                try:
                    if row.is_displayed() and text in row.text:
                        return row
                except StaleElementReferenceException:
                    continue
            return None

        return self.wait.until(probe)

    def wait_row_with_button(self, text: str, button_text: str):
        def probe(d):
            for row in d.find_elements(By.CSS_SELECTOR, ".el-table__row"):
                try:
                    if not row.is_displayed() or text not in row.text:
                        continue
                    if any(b.is_displayed() and b.text.strip() == button_text
                           for b in row.find_elements(By.TAG_NAME, "button")):
                        return row
                except StaleElementReferenceException:
                    continue
            return None

        return self.wait.until(probe)

    def click_menu(self, text: str) -> None:
        item = self.wait.until(lambda d: next(
            (e for e in d.find_elements(By.CSS_SELECTOR, ".el-menu-item")
             if e.is_displayed() and e.text.strip() == text), None))
        item.click()

    def screenshot(self, name: str) -> None:
        target = self.args.output_dir / "screenshots" / f"{name}.png"
        target.parent.mkdir(parents=True, exist_ok=True)
        self.driver.save_screenshot(str(target))
        self.shots.append(str(target.relative_to(self.args.output_dir)).replace("\\", "/"))


class Runner:
    def __init__(self, args: argparse.Namespace) -> None:
        self.args = args
        self.cases: list[dict[str, Any]] = []
        self.context: dict[str, Any] = {}
        self.shots: list[str] = []
        self.console_errors: list[dict[str, Any]] = []
        self.ignored_edge_noise = 0
        self.run_started = datetime.now().astimezone()

    def run_case(self, case_id: str, title: str, func) -> None:
        started = time.monotonic()
        browser = Browser(self.args)
        steps: list[dict[str, Any]] = []
        try:
            func(browser, steps)
            status = "PASS"
            detail = ""
        except Exception as exc:  # noqa: BLE001 - record every real failure
            status = "FAIL"
            detail = f"{type(exc).__name__}: {exc}"
            try:
                browser.screenshot(f"{case_id}-FAILURE")
            except Exception:
                pass
            steps.append({"step": "exception", "status": "FAIL",
                          "detail": traceback.format_exc(limit=4)})
        finally:
            try:
                for entry in browser.driver.get_log("browser"):
                    if entry.get("level") == "SEVERE":
                        message = entry.get("message", "")
                        if any(noise in message for noise in EDGE_INTERNAL_NOISE):
                            self.ignored_edge_noise += 1
                            continue
                        self.console_errors.append({"case": case_id, "level": "SEVERE",
                                                    "message": message[:600]})
            except Exception:
                pass
            self.shots.extend(browser.shots)
            browser.close()
        self.cases.append({"id": case_id, "title": title, "status": status,
                           "failure": detail, "durationMs": round((time.monotonic() - started) * 1000),
                           "steps": steps})
        print(f"{case_id} [{status}] {title}" + (f" -> {detail}" if detail else ""))

    def blocked(self, case_id: str, title: str, reason: str) -> None:
        self.cases.append({"id": case_id, "title": title, "status": "BLOCKED",
                           "failure": reason, "durationMs": 0, "steps": []})
        print(f"{case_id} [BLOCKED] {title} -> {reason}")

    def step(self, steps: list[dict[str, Any]], name: str, detail: str = "") -> None:
        steps.append({"step": name, "status": "PASS", "detail": detail})


def case_user_register_login(browser: Browser, steps: list[dict[str, Any]],
                             args: argparse.Namespace) -> None:
    username = "e2e_u_" + args.run_id
    password = "E2ePass123"
    browser.register(username, "E2E买家", password, "USER")
    steps.append({"step": "注册普通用户并跳转登录页", "status": "PASS", "detail": username})
    browser.login(username, password)
    browser.wait_text("普通用户")
    browser.click_menu("订单评价")
    browser.wait_path("/my/reviews")
    browser.wait_text("暂无可评价的已完成订单")
    browser.screenshot("01-user-review-empty")
    steps.append({"step": "新买家登录并进入订单评价空态", "status": "PASS",
                  "detail": "仅普通用户菜单可见；/my/reviews 空态正确"})


def case_merchant_membership_publish(browser: Browser, steps: list[dict[str, Any]],
                                     args: argparse.Namespace) -> None:
    username = "e2e_m_" + args.run_id
    password = "E2ePass123"
    title = "E2E闲置教材 " + args.run_id
    browser.register(username, "E2E商家", password, "MERCHANT")
    browser.login(username, password)
    browser.wait_text("商家")
    steps.append({"step": "注册商家并登录", "status": "PASS", "detail": username})

    browser.get("/membership")
    browser.wait_path("/membership")
    browser.wait_text("模拟支付")
    browser.wait_text("未开通")
    browser.click_button("创建会员订单")
    browser.click_button("模拟支付成功")
    browser.wait_text("有效会员")
    browser.screenshot("02-merchant-membership-active")
    steps.append({"step": "商家购买会员并模拟支付成功", "status": "PASS",
                  "detail": "页面明确标注模拟支付，支付后显示有效会员"})

    browser.get("/my/items")
    browser.click_button("发布商品")
    browser.wait_path("/items/new")
    browser.select_option("分类", "图书教材")
    browser.fill(browser.form_input("标题"), title)
    browser.fill(browser.form_input("摘要"), "Selenium 真实发布：多图、富文本")
    browser.fill(browser.form_input("价格"), "12.34")
    browser.fill(browser.form_textarea("描述"),
                 "<p>E2E 发布：<b>成色良好</b>，支持<em>线下验货</em>。</p>")

    file_inputs = browser.driver.find_elements(By.CSS_SELECTOR, "input[type='file']")
    if not file_inputs:
        raise AssertionError("发布表单缺少图片上传控件")
    for image_name in ("e2e-cover-1.png", "e2e-cover-2.png"):
        current = browser.driver.find_elements(By.CSS_SELECTOR, "input[type='file']")[0]
        current.send_keys(str(FIXTURES / image_name))
        browser.wait.until(lambda d: len(d.find_elements(By.CSS_SELECTOR, ".img-preview")) >=
                           (1 if image_name.endswith("1.png") else 2))
    previews = browser.driver.find_elements(By.CSS_SELECTOR, ".img-preview img")
    if len(previews) != 2:
        raise AssertionError(f"上传后应有 2 张预览，实际 {len(previews)}")
    steps.append({"step": "填写商品并上传两张 PNG 图片", "status": "PASS", "detail": title})

    browser.click_button("提交发布")
    browser.wait_path("/my/items")
    browser.wait_row(title)
    browser.wait_text("在售")
    browser.screenshot("03-merchant-item-published")
    steps.append({"step": "提交发布并在我的商品看到在售记录", "status": "PASS",
                  "detail": "真实 /items/images 上传与 /items 发布成功"})

    published_row = browser.wait_row(title)
    browser.click_button("编辑", published_row)
    browser.wait.until(lambda d: browser.path().endswith("/edit"))
    browser.wait.until(lambda d: browser.form_input("标题").get_attribute("value") == title)
    browser.wait.until(lambda d: len(d.find_elements(By.CSS_SELECTOR, ".img-preview")) == 2)
    browser.fill(browser.form_input("价格"), "13.57")
    browser.click_button("保存修改")
    browser.wait_path("/my/items")
    edited_row = browser.wait_row(title)
    if "13.57" not in edited_row.text:
        raise AssertionError("编辑保存后列表价格未更新为 13.57")
    browser.screenshot("03b-merchant-item-edited")
    steps.append({"step": "编辑回填标题/价格/图片并保存", "status": "PASS",
                  "detail": "价格 12.34 -> 13.57，两张图片仍保留"})

    args.context["published_title"] = title
    args.context["merchant_username"] = username


def case_public_search_detail(browser: Browser, steps: list[dict[str, Any]],
                              args: argparse.Namespace) -> None:
    title = args.context.get("published_title")
    if not title:
        raise AssertionError("前置商家发布失败，无法执行公开搜索")
    browser.get("/items")
    browser.fill(browser.input_by_placeholder("搜索标题或描述"), args.run_id)
    browser.click_button("搜索")
    card = browser.wait.until(lambda d: next(
        (c for c in d.find_elements(By.CSS_SELECTOR, ".item-card")
         if c.is_displayed() and title in c.text), None))
    steps.append({"step": "游客关键词搜索命中新发布商品", "status": "PASS", "detail": title})
    card.click()
    browser.wait.until(lambda d: "/items/" in browser.path() and not browser.path().endswith("/new"))
    browser.wait_text(title)
    browser.wait_text("¥13.57")
    browser.wait_text("图书教材")
    browser.wait.until(lambda d: len(d.find_elements(By.CSS_SELECTOR, ".thumbs .thumb img")) == 2)
    browser.wait.until(lambda d: all(img.get_attribute("complete") == "true" and
                                     int(img.get_attribute("naturalWidth") or 0) > 0
                                     for img in d.find_elements(By.CSS_SELECTOR, ".thumbs .thumb img")))
    if not browser.driver.find_elements(By.CSS_SELECTOR, ".desc b"):
        raise AssertionError("详情未渲染富文本 <b> 内容")
    steps.append({"step": "详情显示标题/价格/分类/两张图片/富文本", "status": "PASS",
                  "detail": browser.path()})
    browser.screenshot("04-public-item-detail")


def mysql(args: argparse.Namespace, sql: str) -> str:
    command = [args.mysql, f"--host={args.db_host}", f"--port={args.db_port}",
               f"--user={args.db_user}", f"--password={args.db_password}",
               "--default-character-set=utf8mb4", "-N", args.db_name, "-e", sql]
    result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                            timeout=20)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.decode("utf-8", errors="replace")[:500])
    return result.stdout.decode("utf-8", errors="replace").strip()


def case_buyer_review(browser: Browser, steps: list[dict[str, Any]],
                      args: argparse.Namespace) -> None:
    # 仅用于 B 域 #7 的真实数据库夹具：C 域 #9 尚未提供下单/完成接口。
    sql = f"""
DELETE FROM review WHERE order_id = {REVIEW_ORDER_ID};
DELETE FROM trade_order WHERE id = {REVIEW_ORDER_ID};
INSERT INTO trade_order
  (id, order_no, item_id, buyer_id, seller_id, price, status, buyer_remark,
   confirmed_at, completed_at, cancelled_at, created_at, updated_at)
VALUES
  ({REVIEW_ORDER_ID}, 'E2E-REVIEW-{REVIEW_ORDER_ID}', 3, 3, 2, 18.00, 'COMPLETED',
   'Selenium 评价入口夹具（非真实下单）', '2026-12-29 15:00:00',
   '2026-12-29 16:00:00', NULL, '2026-12-29 14:00:00', '2026-12-29 16:00:00');
"""
    mysql(args, sql)
    status, body = http_json("GET", args.backend_url.rstrip("/") + "/api/v1/merchants/2/reputation")
    if status != 200 or body.get("code") != 0:
        raise AssertionError(f"信誉基线读取失败: HTTP {status}")
    baseline = body["data"]["reviewCount"]
    expected_count = baseline + 1
    steps.append({"step": "准备已完成订单夹具（非真实下单）", "status": "PASS",
                  "detail": f"order_id={REVIEW_ORDER_ID}, baselineReviewCount={baseline}"})

    browser.login("student_demo")
    browser.get("/my/reviews")
    browser.wait_path("/my/reviews")
    row = browser.wait_row_with_button(REVIEW_ITEM_TITLE, "去评价")
    browser.click_button("去评价", row)
    browser.wait_path(f"/orders/{REVIEW_ORDER_ID}/review")
    rate = browser.wait.until(lambda d: d.find_element(By.CSS_SELECTOR, ".el-rate"))
    items = rate.find_elements(By.CSS_SELECTOR, ".el-rate__item")
    if len(items) != 5:
        raise AssertionError(f"评分控件应有 5 星，实际 {len(items)}")
    items[4].click()
    browser.fill(browser.input_by_placeholder("分享商品状况、线下交易体验等"),
                 "Selenium 真实评价：物品与描述一致")
    browser.click_button("提交评价")
    browser.wait_text("评价提交成功")
    browser.screenshot("05-buyer-review-submitted")
    steps.append({"step": "买家从本人已完成订单提交 5 星文字评价", "status": "PASS"})

    browser.click_button("查看商家信誉")
    browser.wait_path("/sellers/2")
    browser.wait_text("Selenium 真实评价：物品与描述一致")
    browser.wait_text(f"{expected_count} 条评价")
    browser.wait_text("同学甲")
    browser.screenshot("06-seller-reputation-updated")
    steps.append({"step": "商家页展示新评价、买家昵称与更新后的评价数", "status": "PASS",
                  "detail": f"reviewCount {baseline} -> {expected_count}"})

    browser.get("/my/reviews")
    reviewed_row = browser.wait_row_with_button(REVIEW_ITEM_TITLE, "查看评价")
    if "已评价" not in reviewed_row.text:
        raise AssertionError("提交后入口未显示已评价状态")
    steps.append({"step": "评价入口状态更新为已评价", "status": "PASS"})

    status, body = http_json("GET", args.backend_url.rstrip("/") + "/api/v1/merchants/2/reputation")
    actual = body["data"]["reviewCount"] if status == 200 else None
    if actual != expected_count:
        raise AssertionError(f"信誉接口评价数应为 {expected_count}，实际 {actual}")
    db_count = mysql(args, f"SELECT COUNT(*) FROM review WHERE order_id={REVIEW_ORDER_ID};")
    if db_count != "1":
        raise AssertionError(f"数据库应恰有 1 条该订单评价，实际 {db_count}")
    steps.append({"step": "HTTP 信誉接口与 MySQL 核对", "status": "PASS",
                  "detail": f"reputation.reviewCount={actual}, review rows={db_count}"})


def case_role_switching(browser: Browser, steps: list[dict[str, Any]],
                        args: argparse.Namespace) -> None:
    browser.login("admin", expected_path="/admin/users")
    browser.wait_text("管理员")
    browser.wait.until(lambda d: len(d.find_elements(By.CSS_SELECTOR, ".el-table__row")) > 0)
    browser.screenshot("07-admin-users")
    menu_texts = [e.text.strip() for e in browser.driver.find_elements(By.CSS_SELECTOR, ".el-menu-item")]
    if "订单评价" in menu_texts or "会员中心" in menu_texts:
        raise AssertionError("管理员菜单不应出现买家/商家入口")
    browser.get("/my/reviews")
    browser.wait_path("/403")
    browser.wait_text("无权限访问该页面")
    browser.screenshot("08-admin-role-guard")
    steps.append({"step": "管理员登录、菜单隔离与路由守卫", "status": "PASS"})

    browser.get("/items")
    browser.wait_text("管理员")
    browser.logout()
    browser.login("merchant_demo")
    browser.wait_text("商家")
    browser.get("/my/reviews")
    browser.wait_path("/403")
    steps.append({"step": "切换商家账号，买家评价页被拒绝", "status": "PASS"})

    browser.get("/items")
    browser.wait_text("商家")
    browser.logout()
    browser.login("student_demo")
    browser.wait_text("普通用户")
    browser.click_menu("订单评价")
    browser.wait_path("/my/reviews")
    steps.append({"step": "切换普通用户账号，评价入口可用", "status": "PASS"})


def detect_blocked(backend_url: str) -> list[tuple[str, str, str]]:
    blocked: list[tuple[str, str, str]] = []
    try:
        status, doc = http_json("GET", backend_url.rstrip("/") + "/v3/api-docs")
        paths = set(doc.get("paths", {}).keys()) if status == 200 and isinstance(doc, dict) else set()
    except Exception:
        paths = set()
    if "/api/v1/conversations" not in paths:
        blocked.append(("FLOW-CHAT", "主流程：用户与商家站内信",
                        "OpenAPI 缺少 /api/v1/conversations；C 域 #8 未合入 main"))
    if "/api/v1/orders" not in paths:
        blocked.append(("FLOW-ORDER", "主流程：下单锁单→确认→完成→评价",
                        "OpenAPI 缺少 /api/v1/orders；C 域 #9 未合入 main；本次评价用例使用明确标注的 SQL 已完成订单夹具，不代表下单链路通过"))
    return blocked


def git_head() -> str:
    try:
        return subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=REPO_ROOT,
                                       text=True, stderr=subprocess.DEVNULL).strip()
    except Exception:
        return "unknown"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default=os.environ.get("CAMPUS_E2E_BASE_URL", "http://127.0.0.1:5173"))
    parser.add_argument("--backend-url", default=os.environ.get("CAMPUS_E2E_BACKEND_URL", "http://127.0.0.1:8080"))
    parser.add_argument("--output-dir", default=os.environ.get(
        "CAMPUS_E2E_OUTPUT_DIR", str(REPO_ROOT / "docs/test/evidence/e2e")))
    parser.add_argument("--timeout", type=float, default=15)
    parser.add_argument("--headed", action="store_true")
    parser.add_argument("--allow-db-fixtures", action="store_true")
    parser.add_argument("--mysql", default=os.environ.get("CAMPUS_E2E_MYSQL", "mysql"))
    parser.add_argument("--db-host", default=os.environ.get("CAMPUS_E2E_DB_HOST", "127.0.0.1"))
    parser.add_argument("--db-port", default=os.environ.get("CAMPUS_E2E_DB_PORT", "3306"))
    parser.add_argument("--db-user", default=os.environ.get("CAMPUS_E2E_DB_USER", "root"))
    parser.add_argument("--db-password", default=os.environ.get("CAMPUS_E2E_DB_PASSWORD", ""))
    parser.add_argument("--db-name", default=os.environ.get("CAMPUS_E2E_DB_NAME", "campus_loop_e2e"))
    args = parser.parse_args()
    args.run_id = time.strftime("%H%M%S") + secrets.token_hex(1)
    args.output_dir = Path(args.output_dir) / args.run_id
    args.output_dir.mkdir(parents=True, exist_ok=True)
    args.context = {}

    if args.allow_db_fixtures and not any(k in args.db_name.lower() for k in ("e2e", "verify")):
        raise SystemExit("拒绝在非隔离数据库执行评价夹具；库名须含 e2e 或 verify")

    runner = Runner(args)
    started = time.monotonic()
    print(f"RUN {args.run_id} base={args.base_url} backend={args.backend_url} db={args.db_name}")

    runner.run_case("USER-REGISTER-LOGIN", "普通用户注册、登录、空态评价入口",
                    lambda b, s: case_user_register_login(b, s, args))
    runner.run_case("MERCHANT-MEMBERSHIP-PUBLISH", "商家注册、模拟支付会员、发布多图富文本商品",
                    lambda b, s: case_merchant_membership_publish(b, s, args))
    if args.context.get("published_title"):
        runner.run_case("PUBLIC-SEARCH-DETAIL", "游客搜索并查看多图富文本商品详情",
                        lambda b, s: case_public_search_detail(b, s, args))
    else:
        runner.blocked("PUBLIC-SEARCH-DETAIL", "游客搜索并查看多图富文本商品详情",
                       "前置商家发布用例失败，无法验证真实发布商品")
    if args.allow_db_fixtures:
        runner.run_case("BUYER-REVIEW", "买家从已完成订单提交评价并更新商家信誉",
                        lambda b, s: case_buyer_review(b, s, args))
    else:
        runner.blocked("BUYER-REVIEW", "买家从已完成订单提交评价并更新商家信誉",
                       "未提供 --allow-db-fixtures；C 域 #9 未提供可创建并完成的真实订单")
    runner.run_case("ROLE-SWITCHING", "管理员/商家/普通用户登录切换与权限守卫",
                    lambda b, s: case_role_switching(b, s, args))

    for case_id, title, reason in detect_blocked(args.backend_url):
        runner.blocked(case_id, title, reason)

    passed = sum(c["status"] == "PASS" for c in runner.cases)
    failed = sum(c["status"] == "FAIL" for c in runner.cases)
    blocked = sum(c["status"] == "BLOCKED" for c in runner.cases)
    result = {
        "runId": args.run_id,
        "executedAt": datetime.now().astimezone().isoformat(timespec="seconds"),
        "gitHead": git_head(),
        "environment": {
            "baseUrl": args.base_url,
            "backendUrl": args.backend_url,
            "database": args.db_name,
            "browser": "Microsoft Edge (Selenium Manager)",
            "headless": not args.headed,
            "selenium": "4.55.0",
            "python": sys.version.split()[0],
            "platform": sys.platform,
        },
        "summary": {"passed": passed, "failed": failed, "blocked": blocked,
                    "status": "FAIL" if failed else ("PARTIAL" if blocked else "PASS")},
        "scope": [
            "真实 Vite 前端 + Spring Boot 后端 + MySQL（无 Mock 接口）",
            "注册登录、普通用户/商家/管理员角色",
            "会员购买与模拟支付、商品多图上传/富文本发布、公开搜索与详情",
            "评价入口、提交、商家信誉与数据库核对；评价夹具明确标注非真实下单",
        ],
        "blockedScope": [
            "站内信真实会话与消息（#8）",
            "真实创建订单、锁单、商家确认、买家完成（#9）；未用 SQL 冒充该链路",
        ],
        "cases": runner.cases,
        "screenshots": runner.shots,
        "browserConsoleSevere": runner.console_errors,
        "browserConsoleIgnoredEdgeNoise": runner.ignored_edge_noise,
        "durationMs": round((time.monotonic() - started) * 1000),
        "notes": "PARTIAL 表示已执行用例全部通过，但完整主流程仍被未合入的 C 域接口阻塞，不能关闭 #12。",
    }
    result_path = args.output_dir / "e2e-result.json"
    result_path.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
    (args.output_dir / "console.log").write_text(
        "\n".join(f"{c['id']} [{c['status']}] {c['title']}"
                  + (f" | {c['failure']}" if c.get("failure") else "") for c in runner.cases)
        + f"\nSUMMARY passed={passed} failed={failed} blocked={blocked} status={result['summary']['status']}\n",
        encoding="utf-8")
    print(f"SUMMARY passed={passed} failed={failed} blocked={blocked} status={result['summary']['status']}")
    print(f"EVIDENCE {result_path}")
    return 1 if failed else (2 if blocked else 0)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # noqa: BLE001
        print(f"E2E_ERROR: {type(exc).__name__}: {exc}", file=sys.stderr)
        sys.exit(3)
