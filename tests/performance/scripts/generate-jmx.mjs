// QA-02 JMeter 计划生成脚本：node tests/performance/scripts/generate-jmx.mjs
// 生成纯文本 JMX，便于评审 diff；也可直接用 JMeter 5.6.3 打开运行。
import { writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const outDir = resolve(here, '..');
const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const leaf = (xml) => `${xml}<hashTree/>`;
const node = (xml, children = []) => `${xml}<hashTree>${children.join('')}</hashTree>`;
const prop = (name, value) => `<stringProp name="${name}">${esc(value)}</stringProp>`;
const boolProp = (name, value) => `<boolProp name="${name}">${value}</boolProp>`;
const intProp = (name, value) => `<intProp name="${name}">${value}</intProp>`;

const emptyArgs = `<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true"><collectionProp name="Arguments.arguments"/></elementProp>`;
const jsonArgs = (body) => `<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true"><collectionProp name="Arguments.arguments"><elementProp name="" elementType="HTTPArgument"><boolProp name="HTTPArgument.always_encode">false</boolProp>${prop('Argument.value', body)}<stringProp name="Argument.metadata">=</stringProp></elementProp></collectionProp></elementProp>`;

function httpDefaults() {
  return leaf(`<ConfigTestElement guiclass="HttpDefaultsGui" testclass="ConfigTestElement" testname="HTTP 默认值（-Jhost/-Jport 覆盖）" enabled="true">${emptyArgs}${prop('HTTPSampler.domain', '${__P(host,127.0.0.1)}')}${prop('HTTPSampler.port', '${__P(port,8080)}')}${prop('HTTPSampler.protocol', '${__P(protocol,http)}')}${prop('HTTPSampler.contentEncoding', 'UTF-8')}${prop('HTTPSampler.connect_timeout', '5000')}${prop('HTTPSampler.response_timeout', '30000')}</ConfigTestElement>`);
}

function headerManager(auth = false) {
  const authHeader = auth
    ? `<elementProp name="" elementType="Header">${prop('Header.name', 'Authorization')}${prop('Header.value', 'Bearer ${token}')}</elementProp>`
    : '';
  return leaf(`<HeaderManager guiclass="HeaderPanel" testclass="HeaderManager" testname="JSON 请求头" enabled="true"><collectionProp name="HeaderManager.headers"><elementProp name="" elementType="Header">${prop('Header.name', 'Content-Type')}${prop('Header.value', 'application/json')}</elementProp><elementProp name="" elementType="Header">${prop('Header.name', 'Accept')}${prop('Header.value', 'application/json')}</elementProp>${authHeader}</collectionProp></HeaderManager>`);
}

function csvDataSet() {
  return leaf(`<CSVDataSet guiclass="TestBeanGUI" testclass="CSVDataSet" testname="CSV 测试账号（-JdataFile 覆盖）" enabled="true">${prop('delimiter', ',')}${prop('fileEncoding', 'UTF-8')}${prop('filename', '${__P(dataFile,tests/performance/data/test-data.csv)}')}${boolProp('ignoreFirstLine', 'false')}${boolProp('quotedData', 'false')}${boolProp('recycle', 'true')}${boolProp('stopThread', 'false')}${prop('shareMode', 'shareMode.group')}${prop('variableNames', 'username,password,itemId,membershipOrderId')}</CSVDataSet>`);
}

function jsonExtractor() {
  return leaf(`<JSONPostProcessor guiclass="JSONPostProcessorGui" testclass="JSONPostProcessor" testname="提取 data.token" enabled="true">${prop('JSONPostProcessor.referenceNames', 'token')}${prop('JSONPostProcessor.jsonPathExprs', '$.data.token')}${prop('JSONPostProcessor.match_numbers', '1')}${prop('JSONPostProcessor.defaultValues', 'NOT_FOUND')}</JSONPostProcessor>`);
}

function assertion(pattern, equal = true, assumeSuccess = false) {
  const type = equal ? 8 : 1;
  return leaf(`<ResponseAssertion guiclass="AssertionGui" testclass="ResponseAssertion" testname="断言 HTTP ${pattern}" enabled="true"><collectionProp name="Asserion.test_strings"><stringProp name="0">${esc(pattern)}</stringProp></collectionProp>${prop('Assertion.custom_message', '')}${prop('Assertion.test_field', 'Assertion.response_code')}${boolProp('Assertion.assume_success', String(assumeSuccess))}${intProp('Assertion.test_type', type)}</ResponseAssertion>`);
}

function httpRequest({ name, method, path, body = null, auth = false, expect = '200', assumeSuccess = false, extractToken = false }) {
  const isPost = method !== 'GET';
  const xml = `<HTTPSamplerProxy guiclass="HttpTestSampleGui" testclass="HTTPSamplerProxy" testname="${esc(name)}" enabled="true">${boolProp('HTTPSampler.postBodyRaw', String(isPost))}${isPost ? jsonArgs(body) : emptyArgs}${prop('HTTPSampler.domain', '')}${prop('HTTPSampler.port', '')}${prop('HTTPSampler.protocol', '')}${prop('HTTPSampler.contentEncoding', 'UTF-8')}${prop('HTTPSampler.path', path)}${prop('HTTPSampler.method', method)}${boolProp('HTTPSampler.follow_redirects', 'true')}${boolProp('HTTPSampler.auto_redirects', 'false')}${boolProp('HTTPSampler.use_keepalive', 'true')}${boolProp('HTTPSampler.DO_MULTIPART_POST', 'false')}${prop('HTTPSampler.embedded_url_re', '')}${prop('HTTPSampler.connect_timeout', '5000')}${prop('HTTPSampler.response_timeout', '30000')}</HTTPSamplerProxy>`;
  const children = [headerManager(auth), assertion(expect, expect === '200', assumeSuccess)];
  if (extractToken) children.push(jsonExtractor());
  return node(xml, children);
}

function loginRequest({ name = '登录', admin = false, perfUser = false, extractToken = true } = {}) {
  let body;
  if (admin) {
    body = '{"username":"${__P(adminUser,admin)}","password":"${__P(adminPassword,Campus@123)}"}';
  } else if (perfUser) {
    body = '{"username":"${__P(payUser,perf_user_001)}","password":"${__P(payPassword,Campus@123)}"}';
  } else {
    body = '{"username":"${username}","password":"${password}"}';
  }
  return httpRequest({ name, method: 'POST', path: '/api/v1/auth/login', body, extractToken });
}

function threadGroup({ name, children, loops = '1', threads = '${__P(threads,50)}', rampUp = '${__P(rampUp,1)}', scheduler = false, duration = '' }) {
  const xml = `<ThreadGroup guiclass="ThreadGroupGui" testclass="ThreadGroup" testname="${esc(name)}" enabled="true">${prop('ThreadGroup.on_sample_error', 'continue')}<elementProp name="ThreadGroup.main_controller" elementType="LoopController" guiclass="LoopControlPanel" testclass="LoopController" testname="Loop Controller" enabled="true">${boolProp('LoopController.continue_forever', 'false')}${prop('LoopController.loops', loops)}</elementProp>${prop('ThreadGroup.num_threads', threads)}${prop('ThreadGroup.ramp_time', rampUp)}${boolProp('ThreadGroup.scheduler', String(scheduler))}${prop('ThreadGroup.duration', duration)}${prop('ThreadGroup.delay', '')}${boolProp('ThreadGroup.same_user_on_next_iteration', 'true')}</ThreadGroup>`;
  return node(xml, children);
}

function loopController({ name, loops, children }) {
  const xml = `<LoopController guiclass="LoopControlPanel" testclass="LoopController" testname="${esc(name)}" enabled="true">${boolProp('LoopController.continue_forever', 'false')}${prop('LoopController.loops', loops)}</LoopController>`;
  return node(xml, children);
}

function syncTimer() {
  return leaf(`<SyncTimer guiclass="TestBeanGUI" testclass="SyncTimer" testname="同步集合点（等待全部线程）" enabled="true">${intProp('groupSize', 0)}<longProp name="timeout">30000</longProp></SyncTimer>`);
}

function buildPlan({ testName, comment, threadName, children, threads, rampUp, loops, scheduler = false, duration = '' }) {
  const plan = `<TestPlan guiclass="TestPlanGui" testclass="TestPlan" testname="${esc(testName)}" enabled="true">${prop('TestPlan.comments', comment)}${boolProp('TestPlan.functional_mode', 'false')}${boolProp('TestPlan.tearDown_on_shutdown', 'true')}${boolProp('TestPlan.serialize_threadgroups', 'false')}<elementProp name="TestPlan.user_defined_variables" elementType="Arguments" guiclass="ArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true"><collectionProp name="Arguments.arguments"/></elementProp>${prop('TestPlan.user_define_classpath', '')}</TestPlan>`;
  const body = node(plan, [httpDefaults(), threadGroup({ name: threadName, children, threads, rampUp, loops, scheduler, duration })]);
  return `<?xml version="1.0" encoding="UTF-8"?>\n<jmeterTestPlan version="1.2" properties="5.0" jmeter="5.6.3">\n<hashTree>\n${body}\n</hashTree>\n</jmeterTestPlan>\n`;
}

const plans = {};

// 1. 登录基线：100 个独立账号并发登录，每个线程执行一次；集合点保证目标请求真实并发。
plans['login-baseline.jmx'] = buildPlan({
  testName: 'QA-02 登录基线',
  comment: 'POST /api/v1/auth/login；-Jthreads=50/100/200 -JrampUp=1 -JdataFile=...；CSV 账号独立；集合点同步释放。',
  threadName: '登录基线（集合点同步）',
  children: [csvDataSet(), syncTimer(), loginRequest({ name: 'POST /api/v1/auth/login' })],
  loops: '1'
});

// 2. 公开商品查询基线：无登录，每个线程循环 readLoops 次；每轮集合点同步释放。
plans['items-baseline.jmx'] = buildPlan({
  testName: 'QA-02 商品查询基线',
  comment: 'GET /api/v1/items；-Jthreads=50/100/200 -JrampUp=1 -Jloops=10；公开接口；每轮集合点同步释放。',
  threadName: '商品查询基线（集合点同步）',
  children: [
    syncTimer(),
    httpRequest({
      name: 'GET /api/v1/items?page=1&pageSize=10',
      method: 'GET',
      path: '/api/v1/items?page=1&pageSize=10',
      expect: '200'
    })
  ],
  loops: '${__P(loops,10)}'
});

// 3. 下单基线：每线程独立账号与独立商品，先登录，集合点同步后 POST /orders。
plans['orders-baseline.jmx'] = buildPlan({
  testName: 'QA-02 下单基线',
  comment: 'POST /api/v1/orders；CSV 每行一个独立 itemId；-Jthreads=50/100/200 -JrampUp=1；登录后集合点同步释放。',
  threadName: '下单基线（独立账号/商品，集合点同步）',
  children: [
    csvDataSet(),
    loginRequest({ name: '登录（下单准备）' }),
    syncTimer(),
    httpRequest({
      name: 'POST /api/v1/orders',
      method: 'POST',
      path: '/api/v1/orders',
      body: '{"itemId":${itemId}}',
      auth: true,
      expect: '200'
    })
  ],
  loops: '1'
});

// 4. 会员支付基线：每线程独立账号与待支付会员订单，先登录，集合点同步后支付。
plans['membership-pay-baseline.jmx'] = buildPlan({
  testName: 'QA-02 会员支付基线',
  comment: 'POST /api/v1/membership/orders/{orderId}/pay；CSV 每行独立账号/订单；-Jthreads=50/100/200 -JrampUp=1；登录后集合点同步释放。',
  threadName: '会员支付基线（独立账号/订单，集合点同步）',
  children: [
    csvDataSet(),
    loginRequest({ name: '登录（支付准备）' }),
    syncTimer(),
    httpRequest({
      name: 'POST /api/v1/membership/orders/{orderId}/pay',
      method: 'POST',
      path: '/api/v1/membership/orders/${membershipOrderId}/pay',
      body: '{"result":"SUCCESS"}',
      auth: true,
      expect: '200'
    })
  ],
  loops: '1'
});

// 5. 运营统计基线：管理员每线程登录一次，内层循环查询 overview 10 次；每轮集合点同步释放。
plans['analytics-baseline.jmx'] = buildPlan({
  testName: 'QA-02 运营统计基线',
  comment: 'GET /api/v1/admin/analytics/overview；管理员登录后循环查询；-Jthreads=50/100/200 -Jloops=10；每轮集合点同步释放。',
  threadName: '运营统计基线（集合点同步）',
  children: [
    loginRequest({ name: '管理员登录（统计准备）', admin: true }),
    loopController({
      name: '统计查询循环',
      loops: '${__P(loops,10)}',
      children: [
        syncTimer(),
        httpRequest({
          name: 'GET /api/v1/admin/analytics/overview',
          method: 'GET',
          path: '/api/v1/admin/analytics/overview',
          auth: true,
          expect: '200'
        })
      ]
    })
  ],
  loops: '1'
});

// 6. 同一商品并发下单：100 个独立账号同时抢 item 9901；允许 200/409。
plans['same-item-concurrent-order.jmx'] = buildPlan({
  testName: 'QA-02 同一商品并发下单（定向）',
  comment: '100 线程，CSV 独立账号，同一 itemId 默认 9901；集合点后并发 POST /orders；只允许 1 个 200，其余 409；-JitemId 覆盖。',
  threadName: '同一商品并发下单（100 线程）',
  children: [
    csvDataSet(),
    loginRequest({ name: '登录（并发下单准备）' }),
    syncTimer(),
    httpRequest({
      name: 'POST /api/v1/orders（同一商品）',
      method: 'POST',
      path: '/api/v1/orders',
      body: '{"itemId":${__P(itemId,9901)}}',
      auth: true,
      expect: '200|409',
      assumeSuccess: true
    })
  ],
  loops: '1',
  threads: '${__P(threads,100)}',
  rampUp: '${__P(rampUp,1)}'
});

// 7. 同一会员订单并发支付：100 线程同一账号/订单，全部幂等 200。
plans['payment-idempotency.jmx'] = buildPlan({
  testName: 'QA-02 同一会员订单并发支付（定向）',
  comment: '100 线程同一 perf_user_001 与同一待支付订单 9999；集合点后并发 pay；全部应 200，且数据库仅一笔 PAID、仅延期 30 天。',
  threadName: '同一会员订单并发支付（100 线程）',
  children: [
    loginRequest({ name: '登录（幂等支付准备）', perfUser: true }),
    syncTimer(),
    httpRequest({
      name: 'POST /api/v1/membership/orders/${__P(orderId,9999)}/pay',
      method: 'POST',
      path: '/api/v1/membership/orders/${__P(orderId,9999)}/pay',
      body: '{"result":"SUCCESS"}',
      auth: true,
      expect: '200'
    })
  ],
  loops: '1',
  threads: '${__P(threads,100)}',
  rampUp: '${__P(rampUp,1)}'
});

// 8. 登录稳态：持续压测，按 -Jduration 秒运行，线程循环直到调度器结束。
plans['steady-login.jmx'] = buildPlan({
  testName: 'QA-02 登录稳态压测',
  comment: 'POST /api/v1/auth/login 持续循环；-Jthreads=50/100 -Jduration=60 -JrampUp=1 -JdataFile=...；无集合点，调度器到时间停止。',
  threadName: '登录稳态（定时停止）',
  children: [csvDataSet(), loginRequest({ name: 'POST /api/v1/auth/login（稳态循环）' })],
  loops: '999999',
  scheduler: true,
  duration: '${__P(duration,60)}'
});

// 9. 商品查询稳态：公开列表持续循环，按 -Jduration 秒运行。
plans['steady-items.jmx'] = buildPlan({
  testName: 'QA-02 商品查询稳态压测',
  comment: 'GET /api/v1/items?page=1&pageSize=10 持续循环；-Jthreads=50/100 -Jduration=60 -JrampUp=1；无集合点，调度器到时间停止。',
  threadName: '商品查询稳态（定时停止）',
  children: [
    httpRequest({
      name: 'GET /api/v1/items?page=1&pageSize=10',
      method: 'GET',
      path: '/api/v1/items?page=1&pageSize=10',
      expect: '200'
    })
  ],
  loops: '999999',
  scheduler: true,
  duration: '${__P(duration,60)}'
});

for (const [file, content] of Object.entries(plans)) {
  writeFileSync(resolve(outDir, file), content, 'utf8');
  console.log('wrote', file);
}
