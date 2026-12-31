// 汇总 QA-02 后续（Issue #53）稳态压测与 200 并发 accept-count 对照实验
// 用法：node tests/performance/scripts/summarize-qa02-followup.mjs [结果目录]
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { gunzipSync } from 'node:zlib';

const here = dirname(fileURLToPath(import.meta.url));
const repo = resolve(here, '../../..');
const dirArg = process.argv.slice(2).find((a) => !a.startsWith('--'));
const dir = resolve(repo, dirArg || 'tests/performance/results/qa-02-followup-20261230');
const rel = (p) => p.replace(repo, '').replace(/\\/g, '/').replace(/^\//, '');
const pct = (v) => Math.round(v * 100) / 100;
const ms = (v) => Math.round(v * 10) / 10;
const time = (epoch) => {
  const d = new Date(epoch + 8 * 3600 * 1000);
  return d.toISOString().replace('T', ' ').slice(0, 19) + ' +08:00';
};

function parseCsv(text) {
  const rows = [];
  let row = [];
  let field = '';
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (quoted) {
      if (ch === '"' && text[i + 1] === '"') { field += '"'; i++; }
      else if (ch === '"') quoted = false;
      else field += ch;
    } else if (ch === '"') quoted = true;
    else if (ch === ',') { row.push(field); field = ''; }
    else if (ch === '\n') {
      row.push(field);
      rows.push(row);
      row = [];
      field = '';
    } else if (ch !== '\r') field += ch;
  }
  if (field.length || row.length) {
    row.push(field);
    rows.push(row);
  }
  return rows;
}

function actualJtl(relPath) {
  const raw = resolve(dir, relPath);
  if (existsSync(raw)) return raw;
  const gz = raw + '.gz';
  if (existsSync(gz)) return gz;
  throw new Error('JTL not found: ' + raw + ' (or .gz)');
}

function readJtl(file) {
  const buf = readFileSync(file);
  const text = (file.endsWith('.gz') ? gunzipSync(buf) : buf).toString('utf8').replace(/^\uFEFF/, '');
  const rows = parseCsv(text).filter((r) => r.length > 1);
  const header = rows.shift();
  const idx = Object.fromEntries(header.map((h, i) => [h, i]));
  return rows.map((r) => ({
    ts: Number(r[idx.timeStamp]),
    elapsed: Number(r[idx.elapsed]),
    label: r[idx.label],
    code: r[idx.responseCode],
    message: r[idx.responseMessage],
    success: String(r[idx.success]).toLowerCase() === 'true',
    failureMessage: r[idx.failureMessage] || '',
    allThreads: r[idx.allThreads] === '' ? NaN : Number(r[idx.allThreads]),
  }));
}

function metricsOf(rows) {
  const durations = rows.map((r) => r.elapsed).sort((a, b) => a - b);
  const p90 = durations[Math.max(0, Math.ceil(0.9 * durations.length) - 1)];
  const failures = rows.filter((r) => !r.success || r.code !== '200');
  let start = Infinity;
  let end = -Infinity;
  for (const r of rows) {
    if (r.ts < start) start = r.ts;
    if (r.ts + r.elapsed > end) end = r.ts + r.elapsed;
  }
  const seconds = Math.max(0.001, (end - start) / 1000);
  const codes = {};
  for (const r of rows) codes[r.code] = (codes[r.code] || 0) + 1;
  const allThreads = rows.map((r) => r.allThreads).filter(Number.isFinite);
  const successRows = rows.filter((r) => r.success && r.code === '200');
  const successDurations = successRows.map((r) => r.elapsed).sort((a, b) => a - b);
  const successP90 = successDurations.length
    ? successDurations[Math.max(0, Math.ceil(0.9 * successDurations.length) - 1)] : null;
  const successAvg = successRows.length
    ? successRows.reduce((s, r) => s + r.elapsed, 0) / successRows.length : null;
  return {
    samples: rows.length,
    elapsedSeconds: pct(seconds),
    startTime: time(start),
    endTime: time(end),
    averageMs: ms(rows.reduce((s, r) => s + r.elapsed, 0) / rows.length),
    p90Ms: p90,
    tps: pct(rows.length / seconds),
    errorSamples: failures.length,
    errorPct: pct((failures.length / rows.length) * 100),
    responseCodes: codes,
    allThreadsMin: allThreads.length ? allThreads.reduce((m, v) => Math.min(m, v), Infinity) : null,
    allThreadsMax: allThreads.length ? allThreads.reduce((m, v) => Math.max(m, v), -Infinity) : null,
    allThreadsAverage: allThreads.length ? ms(allThreads.reduce((s, v) => s + v, 0) / allThreads.length) : null,
    successSamples: successRows.length,
    successAverageMs: successAvg === null ? null : ms(successAvg),
    successP90Ms: successP90,
    failureMessages: [...new Set(failures.map((r) => r.failureMessage).filter(Boolean))].slice(0, 5),
  };
}

const thresholds = {
  50: { avgMs: 1500, p90Ms: 2000, tps: 30, errorPct: 1 },
  100: { avgMs: 2500, p90Ms: 3000, tps: 30, errorPct: 2 },
};

const steadyDefs = [
  ['steady-login-50', 50, 'login', 'POST /api/v1/auth/login', 'steady/steady-login-50.jtl', 'steady-login.jmx'],
  ['steady-login-100', 100, 'login', 'POST /api/v1/auth/login', 'steady/steady-login-100.jtl', 'steady-login.jmx'],
  ['steady-items-50', 50, 'items', 'GET /api/v1/items?page=1&pageSize=10', 'steady/steady-items-50.jtl', 'steady-items.jmx'],
  ['steady-items-100', 100, 'items', 'GET /api/v1/items?page=1&pageSize=10', 'steady/steady-items-100.jtl', 'steady-items.jmx'],
];
const steadyScenarios = [];
for (const [name, threads, kind, target, file, jmx] of steadyDefs) {
  const actual = actualJtl(file);
  const rows = readJtl(actual);
  const m = metricsOf(rows);
  const t = thresholds[threads];
  const pass = m.errorPct <= t.errorPct && m.averageMs <= t.avgMs && m.p90Ms <= t.p90Ms
    && m.tps >= t.tps && m.elapsedSeconds >= 55 && m.allThreadsMax >= threads;
  steadyScenarios.push({
    scenario: name, kind, jmx: 'tests/performance/' + jmx, threads, durationSecondsRequested: 60, rampUpSeconds: 1,
    targetLabel: target, jtl: rel(actual), ...m, status: pass ? 'pass' : 'fail',
    thresholds: { 50: 'NFR-04: 平均≤1.5s、P90≤2s、TPS≥30、错误率≤1%', 100: 'NFR-04: 平均≤2.5s、P90≤3s、TPS≥30、错误率≤2%' }[threads],
  });
}

const coldStartMatrix = [];
for (const acceptCount of [100, 300]) {
  for (const run of [1, 2, 3]) {
    const file = `cold-start/accept-${acceptCount}/run-${run}/login-200.jtl`;
    const actual = actualJtl(file);
    const rows = readJtl(actual);
    if (rows.length !== 200) throw new Error(`unexpected samples in ${file}: ${rows.length}`);
    const m = metricsOf(rows);
    coldStartMatrix.push({
      acceptCount, run, scenario: `accept-${acceptCount}-run-${run}`,
      jtl: rel(actual), ...m,
      result: m.errorSamples === 0 ? 'no-connection-errors' : 'connection-errors',
    });
  }
}

const coldSummary = {};
for (const acceptCount of [100, 300]) {
  const runs = coldStartMatrix.filter((r) => r.acceptCount === acceptCount);
  coldSummary[acceptCount] = {
    runs: runs.length,
    runsWithConnectionErrors: runs.filter((r) => r.errorSamples > 0).length,
    totalSamples: runs.reduce((s, r) => s + r.samples, 0),
    totalErrors: runs.reduce((s, r) => s + r.errorSamples, 0),
    errorRuns: runs.map((r) => ({ run: r.run, errorSamples: r.errorSamples, errorPct: r.errorPct })),
  };
}

let steadyResources = null;
const resourceFile = resolve(dir, 'steady-resources.csv');
if (existsSync(resourceFile)) {
  const lines = readFileSync(resourceFile, 'utf8').replace(/^\uFEFF/, '').trim().split(/\r?\n/);
  const header = lines.shift().split(',');
  const records = lines.map((line) => {
    const cells = line.split(',');
    return Object.fromEntries(header.map((h, i) => [h, cells[i]]));
  });
  const num = (key) => records.map((r) => Number(r[key])).filter(Number.isFinite);
  const cpu = num('cpuTotalPct');
  const mem = num('javaWorkingSetMB');
  const threads = num('javaThreads');
  const javaCpu = num('javaCpuSeconds');
  steadyResources = {
    file: rel(resourceFile),
    samples: records.length,
    first: records[0].timestamp,
    last: records[records.length - 1].timestamp,
    cpuTotalPct: { min: cpu.reduce((m, v) => Math.min(m, v), Infinity), max: cpu.reduce((m, v) => Math.max(m, v), -Infinity), avg: ms(cpu.reduce((s, v) => s + v, 0) / cpu.length) },
    javaCpuSeconds: { first: javaCpu[0], last: javaCpu[javaCpu.length - 1], delta: ms(javaCpu[javaCpu.length - 1] - javaCpu[0]) },
    javaWorkingSetMB: { min: mem.reduce((m, v) => Math.min(m, v), Infinity), max: mem.reduce((m, v) => Math.max(m, v), -Infinity), avg: ms(mem.reduce((s, v) => s + v, 0) / mem.length) },
    javaThreads: { min: threads.reduce((m, v) => Math.min(m, v), Infinity), max: threads.reduce((m, v) => Math.max(m, v), -Infinity) },
    note: '约 4 秒间隔采样；覆盖 4 个 60 秒稳态场景，由 PowerShell Get-Counter/Get-Process 在本机测得。',
  };
}

const summary = {
  task: 'QA-02 后续 / Issue #53：200 并发连接拒绝根因验证与 50/100 持续 60 秒稳态压测',
  generatedAt: time(Date.now()),
  git: { branch: 'feat/qa-02-followup-53', baseCommit: 'e392742' },
  environment: {
    os: 'Windows 11 (NT 10.0.26300.0)', jdk: 'OpenJDK 21.0.13.1 LTS (Temurin-21.0.13.1+2)',
    application: 'Spring Boot 3.3.5 campus-loop backend jar, port 18080',
    mysql: '8.0.28, 127.0.0.1:3308, database campus_loop, root no password',
    jmeter: '5.6.3', node: process.version,
    steadyBackendFlags: ['--server.tomcat.accept-count=100', '--server.tomcat.max-connections=8192', '--server.tomcat.threads.max=200'],
    coldStartBackendFlags: '同一个后端 jar，仅 --server.tomcat.accept-count 在 100 与 300 间变化，其他参数相同',
    jmeterRunDirectory: '仓库根 campus-loop',
  },
  steadyScenarios,
  coldStartMatrix,
  coldStartSummary: coldSummary,
  rootCauseExperiment: {
    hypothesis: '默认 Tomcat 连接接受队列 accept-count=100 在 200 并发瞬时连接建立时不足，导致部分连接在 HTTP 建立前被拒绝（JMeter 报 HttpHostConnectException: Connection refused）。',
    method: '每次冷启动一个新的后端 JVM，健康检查返回 UP 后立即用 200 线程/rampUp=1 执行 login-baseline；对照 accept-count=100 与 accept-count=300，各 3 次；不改应用代码，只通过命令行参数覆盖 Tomcat 配置。',
    observation: 'accept-count=100 时 3 次冷启动中 2 次出现连接拒绝（10%/11%）；accept-count=300 时 3 次均无连接错误；拒绝发生在连接建立阶段，后端应用日志未见 ERROR。',
    conclusion: '在本次实验条件下，默认 accept-count=100 的连接接受队列不足是 200 并发冷启动连接拒绝的主要瓶颈：仅调整该参数即可消除拒绝，且失败发生在连接建立阶段而非接口返回业务错误。每组仅 3 次冷启动，样本量有限，不排除 JIT/线程启动/GC 等因素放大；未修改生产配置，调大接受队列仅为参数对照，不能据此认为 200 并发延迟已达到理想水平（accept=300 三次冷启动平均延迟仍为 1.47–5.12s）。',
  },
  steadyResources,
  notes: [
    'steady 场景为 50/100 并发持续 60 秒（rampUp 1 秒）；TPS、平均、P90、错误率来自完整 JTL 统计（TPS 以首尾请求时间窗口计算）。',
    '稳态结果在默认 accept-count=100 下取得；请求类型为登录（含 BCrypt）与公开商品列表查询。两者持续 TPS 均高于 NFR-04 的 30 TPS 要求。',
    '未做应用代码或数据库索引优化；200 并发冷启动失败项作为独立问题在 #53 跟踪。',
    'JTL 以 UTF-8 保存；本脚本支持带引号/换行的 CSV 字段。',
  ],
};
writeFileSync(resolve(dir, 'summary.json'), JSON.stringify(summary, null, 2) + '\n', 'utf8');
console.log('wrote summary.json; steady=' + steadyScenarios.length + ', coldStart=' + coldStartMatrix.length);
