// 汇总 QA-02 2026-12-30 复测结果；输出 summary.json 与 allthreads-audit.json
// 用法：node tests/performance/scripts/summarize-qa02.mjs [结果目录]
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const repo = resolve(here, '../../..');
const dirArg = process.argv.slice(2).find((a) => !a.startsWith('--'));
const dir = resolve(repo, dirArg || 'tests/performance/results/qa-02-20261230');
const rel = (p) => p.replace(repo, '').replace(/\\/g, '/').replace(/^\//, '');

const defs = [
  ['login-50', 'baseline', 'POST /api/v1/auth/login', 50, 1, 'login-baseline.jmx'],
  ['login-100', 'baseline', 'POST /api/v1/auth/login', 100, 1, 'login-baseline.jmx'],
  ['login-200', 'baseline', 'POST /api/v1/auth/login', 200, 1, 'login-baseline.jmx'],
  ['items-50', 'baseline', 'GET /api/v1/items?page=1&pageSize=10', 50, 10, 'items-baseline.jmx'],
  ['items-100', 'baseline', 'GET /api/v1/items?page=1&pageSize=10', 100, 10, 'items-baseline.jmx'],
  ['items-200', 'baseline', 'GET /api/v1/items?page=1&pageSize=10', 200, 10, 'items-baseline.jmx'],
  ['orders-50', 'baseline', 'POST /api/v1/orders', 50, 1, 'orders-baseline.jmx'],
  ['orders-100', 'baseline', 'POST /api/v1/orders', 100, 1, 'orders-baseline.jmx'],
  ['orders-200', 'baseline', 'POST /api/v1/orders', 200, 1, 'orders-baseline.jmx'],
  ['pay-50', 'baseline', 'POST /api/v1/membership/orders/{orderId}/pay', 50, 1, 'membership-pay-baseline.jmx'],
  ['pay-100', 'baseline', 'POST /api/v1/membership/orders/{orderId}/pay', 100, 1, 'membership-pay-baseline.jmx'],
  ['pay-200', 'baseline', 'POST /api/v1/membership/orders/{orderId}/pay', 200, 1, 'membership-pay-baseline.jmx'],
  ['analytics-50', 'baseline', 'GET /api/v1/admin/analytics/overview', 50, 10, 'analytics-baseline.jmx'],
  ['analytics-100', 'baseline', 'GET /api/v1/admin/analytics/overview', 100, 10, 'analytics-baseline.jmx'],
  ['analytics-200', 'baseline', 'GET /api/v1/admin/analytics/overview', 200, 10, 'analytics-baseline.jmx'],
  ['same-item-100', 'directed', 'POST /api/v1/orders（同一商品）', 100, 1, 'same-item-concurrent-order.jmx'],
  ['payment-100', 'directed', 'POST /api/v1/membership/orders/9999/pay', 100, 1, 'payment-idempotency.jmx'],
];

function parseCsvLine(line) {
  const out = [];
  let cur = '';
  let quoted = false;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (quoted) {
      if (ch === '"' && line[i + 1] === '"') { cur += '"'; i++; }
      else if (ch === '"') quoted = false;
      else cur += ch;
    } else if (ch === '"') quoted = true;
    else if (ch === ',') { out.push(cur); cur = ''; }
    else cur += ch;
  }
  out.push(cur);
  return out;
}

const pct = (v) => Math.round(v * 100) / 100;
const ms = (v) => Math.round(v * 10) / 10;
const time = (epoch) => {
  const d = new Date(epoch + 8 * 3600 * 1000);
  return d.toISOString().replace('T', ' ').slice(0, 19) + ' +08:00';
};
const thresholds = {
  50: { avgMs: 1500, p90Ms: 2000, tps: 30, errorPct: 1 },
  100: { avgMs: 2500, p90Ms: 3000, tps: 30, errorPct: 2 },
};

const allThreadsAudit = [];
const scenarios = [];
for (const [name, kind, targetLabel, threads, loops, jmx] of defs) {
  const file = resolve(dir, name + '.jtl');
  const lines = readFileSync(file, 'utf8').replace(/^\uFEFF/, '').split(/\r?\n/).filter(Boolean);
  const header = parseCsvLine(lines.shift());
  const idx = Object.fromEntries(header.map((h, i) => [h, i]));
  const rows = lines.map(parseCsvLine)
    .filter((r) => r[idx.label] === targetLabel)
    .map((r) => ({
      ts: Number(r[idx.timeStamp]), elapsed: Number(r[idx.elapsed]), code: r[idx.responseCode],
      success: String(r[idx.success]).toLowerCase() === 'true', allThreads: Number(r[idx.allThreads]),
    }));
  if (rows.length === 0) throw new Error('no target rows: ' + name);
  const durations = rows.map((r) => r.elapsed).sort((a, b) => a - b);
  const p90 = durations[Math.max(0, Math.ceil(0.9 * durations.length) - 1)];
  const failures = rows.filter((r) => !r.success).length;
  const start = Math.min(...rows.map((r) => r.ts));
  const end = Math.max(...rows.map((r) => r.ts + r.elapsed));
  const seconds = Math.max(0.001, (end - start) / 1000);
  const codes = {};
  for (const r of rows) codes[r.code] = (codes[r.code] || 0) + 1;
  // 连接失败的 JTL 行 allThreads 列可能为空（失败消息含换行），统计时只取可解析值
  const at = rows.map((r) => r.allThreads).filter((v) => Number.isFinite(v));
  const metrics = {
    samples: rows.length,
    elapsedSeconds: Math.round(seconds * 100) / 100,
    startTime: time(start),
    endTime: time(end),
    averageMs: ms(rows.reduce((s, r) => s + r.elapsed, 0) / rows.length),
    p90Ms: p90,
    tps: pct(rows.length / seconds),
    jmeterFailures: failures,
    jmeterErrorRatePct: pct((failures / rows.length) * 100),
    responseCodes: codes,
    allThreadsMin: Math.min(...at),
    allThreadsMax: Math.max(...at),
    allThreadsAverage: ms(at.reduce((s, v) => s + v, 0) / at.length),
  };
  let status;
  if (kind === 'directed') {
    if (name === 'same-item-100') status = codes['200'] === 1 && codes['409'] === 99 ? 'pass' : 'fail';
    else status = rows.every((r) => r.code === '200' && r.success) ? 'pass' : 'fail';
  } else if (threads === 200) {
    status = Object.keys(codes).every((c) => c === '200') && failures === 0 ? 'stable' : 'unstable';
  } else {
    const t = thresholds[threads];
    status = metrics.averageMs <= t.avgMs && metrics.p90Ms <= t.p90Ms && metrics.tps >= t.tps
      && metrics.jmeterErrorRatePct <= t.errorPct && metrics.allThreadsMax === threads ? 'pass' : 'fail';
  }
  const rec = {
    scenario: name, kind, jmx: 'tests/performance/' + jmx,
    threads, loops, rampUpSeconds: 1, targetLabel, jtl: rel(file), ...metrics, status,
  };
  if (name === 'same-item-100') rec.dbVerification = { before: rel(resolve(dir, 'same-item-before.tsv')), after: rel(resolve(dir, 'same-item-after.tsv')) };
  if (name === 'payment-100') rec.dbVerification = { before: rel(resolve(dir, 'payment-before.tsv')), after: rel(resolve(dir, 'payment-after.tsv')) };
  scenarios.push(rec);
  allThreadsAudit.push({
    scenario: name, jtl: rel(file), targetLabel, samples: rows.length,
    allThreadsMin: metrics.allThreadsMin, allThreadsMax: metrics.allThreadsMax,
    allThreadsAverage: metrics.allThreadsAverage,
    expectedThreads: threads, reachedExpectedConcurrency: metrics.allThreadsMax === threads,
  });
}

const summary = {
  task: 'QA-02 / Issue #13 JMeter 并发与幂等复测',
  generatedAt: time(Date.now()),
  git: { branch: 'feat/qa-02-performance-final', baseCommit: '0b62f0ac7c37079340d9eef5a182862049c0cf97' },
  environment: {
    os: 'Windows 11 (NT 10.0.26300.0)', jdk: 'OpenJDK 21.0.13.1 LTS (Temurin-21.0.13.1+2)',
    jmeter: '5.6.3', mysql: '8.0.28', springBoot: '3.3.5', backendPort: 18080, mysqlPort: 3308,
    database: 'campus_loop', backendJar: 'campus-loop/backend/target/campus-loop-backend-0.1.0-SNAPSHOT.jar',
    backendStartedWith: { CAMPUS_LOOP_DB_URL: 'jdbc:mysql://127.0.0.1:3308/campus_loop?...', CAMPUS_LOOP_SERVER_PORT: '18080' },
    data: { perfUsers: 200, itemsIncluding9901: 201, pendingMembershipOrdersIncluding9999: 201,
      preparation: 'tests/performance/sql/prepare-data.sql 在本轮每个场景前重新执行（可重复）' },
    jmeterRunDirectory: '仓库根 campus-loop（使 CSV 相对路径 tests/performance/data/test-data.csv 生效）',
    jmeterArgs: '-n -Jhost=localhost -Jport=18080 -Jthreads=<50|100|200> -JrampUp=1 -Jloops=<1|10>；集合点由 JMX 的 SyncTimer 提供',
  },
  thresholds: {
    50: 'NFR-04: 平均≤1.5s、P90≤2s、TPS≥30、错误率≤1%',
    100: 'NFR-04: 平均≤2.5s、P90≤3s、TPS≥30、错误率≤2%',
    200: 'NFR-04: 验证稳定性与一致性，不稳定如实记录（无硬性阈值）',
  },
  scenarios,
  directedVerification: {
    sameItem9901: 'JMeter 200:1、409:99；数据库 item 9901 由 ON_SALE 变为 LOCKED，trade_order 仅 1 行有效订单（AFTER_COUNT 1,1；order 266 PENDING_CONFIRM 88.00）。',
    payment9999: 'JMeter 200:100；数据库 membership_order 9999 为一行 PAID 9.90；用户 9001 原有效期末日 2027-01-28 15:48:37 +08:00，9999 有效期至 2027-02-27 15:48:37（+30 天一次），paid_at 2026-12-30 15:48:39 +08:00。',
  },
  notes: [
    '50/100 并发 5 个基线场景全部达到 NFR-04 目标；allThreads 证实目标请求最大有效并发分别达到 50/100。',
    '200 并发 4 个基线（login/items/orders/pay）出现连接层失败（HttpHostConnectException: Connection refused），其中 orders/pay 的 401 来自登录准备请求已被拒绝；analytics-200 无错误。200 并发稳定性未全部通过，按原样记录，未修改生产配置掩盖。',
    '原始 JTL 保留；未修改生产代码，本轮无应用性能优化前后对比，记录的是未优化基线实测结果。',
    'JMeter 的 Login/Orders/Pay 计划每线程 1 次目标请求，TPS 为首尾实际耗时窗口内的吞吐（单次突发），不是长时间持续压测；商品查询/运营统计每线程循环 10 次。',
  ],
};
writeFileSync(resolve(dir, 'summary.json'), JSON.stringify(summary, null, 2) + '\n', 'utf8');
writeFileSync(resolve(dir, 'allthreads-audit.json'), JSON.stringify({
  generatedAt: summary.generatedAt,
  note: 'allThreads 为 JMeter 线程活动数，用于确认是否形成目标并发；不是服务端同时处理请求数的独立测量。',
  scenarios: allThreadsAudit,
}, null, 2) + '\n', 'utf8');
console.log('wrote summary.json and allthreads-audit.json; scenarios=' + scenarios.length);
