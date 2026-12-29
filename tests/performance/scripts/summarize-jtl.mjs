// 从 JMeter JTL 汇总指标，便于按目标接口核对；不依赖 JMeter/外部包。
// 用法：node tests/performance/scripts/summarize-jtl.mjs <jtl> [--label=<substring>] [--json]
import { readFileSync } from 'node:fs';

const args = process.argv.slice(2);
const file = args.find((a) => !a.startsWith('--'));
const labelNeedle = (args.find((a) => a.startsWith('--label=')) || '').slice('--label='.length);
const asJson = args.includes('--json');
if (!file) {
  console.error('Usage: node summarize-jtl.mjs <file.jtl> [--label=<substring>] [--json]');
  process.exit(2);
}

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

const lines = readFileSync(file, 'utf8').replace(/^\uFEFF/, '').split(/\r?\n/).filter(Boolean);
const header = parseCsvLine(lines.shift());
const idx = Object.fromEntries(header.map((h, i) => [h, i]));
for (const col of ['timeStamp', 'elapsed', 'label', 'responseCode', 'success']) {
  if (!(col in idx)) { console.error(`missing JTL column: ${col}`); process.exit(2); }
}
const rows = lines.map(parseCsvLine).filter((r) => !labelNeedle || (r[idx.label] || '').includes(labelNeedle))
  .map((r) => ({ ts: Number(r[idx.timeStamp]), elapsed: Number(r[idx.elapsed]), code: r[idx.responseCode], success: String(r[idx.success]).toLowerCase() === 'true' }));
if (rows.length === 0) { console.error('no matching JTL rows'); process.exit(2); }
const durations = rows.map((r) => r.elapsed).sort((a, b) => a - b);
const p90 = durations[Math.max(0, Math.ceil(0.9 * durations.length) - 1)];
const failures = rows.filter((r) => !r.success).length;
const start = Math.min(...rows.map((r) => r.ts));
const end = Math.max(...rows.map((r) => r.ts + r.elapsed));
const seconds = Math.max(0.001, (end - start) / 1000);
const codes = {};
for (const r of rows) codes[r.code] = (codes[r.code] || 0) + 1;
const result = {
  file, labelFilter: labelNeedle || '(all)', samples: rows.length,
  averageMs: Math.round((rows.reduce((s, r) => s + r.elapsed, 0) / rows.length) * 10) / 10,
  p90Ms: p90, tps: Math.round((rows.length / seconds) * 100) / 100,
  jmeterFailures: failures, jmeterErrorRatePct: Math.round((failures / rows.length) * 10000) / 100,
  responseCodes: codes,
  startEpochMs: start, endEpochMs: end, elapsedSeconds: Math.round(seconds * 100) / 100,
};
if (asJson) console.log(JSON.stringify(result, null, 2));
else {
  console.log(`file=${result.file}`);
  console.log(`label=${result.labelFilter}`);
  console.log(`samples=${result.samples} elapsedSeconds=${result.elapsedSeconds}`);
  console.log(`averageMs=${result.averageMs} p90Ms=${result.p90Ms} tps=${result.tps}`);
  console.log(`jmeterFailures=${result.jmeterFailures} jmeterErrorRatePct=${result.jmeterErrorRatePct}`);
  console.log(`responseCodes=${Object.entries(result.responseCodes).map(([k, v]) => `${k}:${v}`).join(',')}`);
}
