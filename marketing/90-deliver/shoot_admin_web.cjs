/**
 * shoot_admin_web.cjs — 用真实 aiot-admin-web（Vue3+Vite）渲染并截图
 * 方法：Playwright + 路由级 API 桩（契约形状取自 src/types/*），截真实组件渲染结果。
 * 产物：marketing/50-ui-shots/*.png
 * 说明：这是「真实前端界面」截图（真实组件 + 契约桩数据）；非物理真机截图。
 */
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');

const BASE = 'http://localhost:5173';
const OUT = path.resolve(__dirname, '..', '50-ui-shots');
fs.mkdirSync(OUT, { recursive: true });

const now = 1798000000000; // 固定时间戳，保证可复现

const F = {
  workbench: {
    selectedHomeId: 'home-001',
    closureScore: 96,
    homes: [
      { id: 'home-001', name: '示范住宅 · 张宅' },
      { id: 'home-002', name: '滨江公寓 A 栋 1201' }
    ],
    members: [{ userId: 'u-1001' }, { userId: 'u-1002' }],
    products: [{ productKey: 'LIGHT-01' }, { productKey: 'SENSOR-T1' }],
    devices: [
      { id: 'dev-1001', deviceName: '客厅主灯', homeId: 'home-001', productKey: 'LIGHT-01', status: 1, firmwareVersion: '1.4.2' },
      { id: 'dev-1002', deviceName: '主卧网关', homeId: 'home-001', productKey: 'HUB-001', status: 1, firmwareVersion: '2.0.1' },
      { id: 'dev-1003', deviceName: '厨房温湿度', homeId: 'home-001', productKey: 'SENSOR-T1', status: 1, firmwareVersion: '1.1.0' },
      { id: 'dev-1004', deviceName: '门厅人体感应', homeId: 'home-001', productKey: 'SENSOR-M1', status: 2, firmwareVersion: '1.0.7' },
      { id: 'dev-1005', deviceName: '阳台晾衣架', homeId: 'home-001', productKey: 'ACT-09', status: 1, firmwareVersion: '3.2.0' }
    ],
    otaTasks: [{ taskId: 'ota-01' }, { taskId: 'ota-02' }, { taskId: 'ota-03' }],
    opsOverview: {},
    aiEvalReports: [
      { sceneType: 'DIAGNOSIS', exists: true, gatePassed: true, generatedAt: now },
      { sceneType: 'RULE_SUGGEST', exists: true, gatePassed: true, generatedAt: now },
      { sceneType: 'FEEDBACK', exists: true, gatePassed: false, generatedAt: now }
    ],
    closureStages: [
      { stageKey: 'INGEST', stageName: '设备接入', status: 'READY', summary: '1,000 台设备已纳管，签名认证通过', actionHint: '保持心跳' },
      { stageKey: 'COMMAND', stageName: '指令闭环', status: 'READY', summary: '影子收敛率 1.0000 · p95 342.847ms', actionHint: '无需干预' },
      { stageKey: 'AI', stageName: 'AI 诊断', status: 'ATTENTION', summary: 'FEEDBACK 门禁未通过', actionHint: '复核标注样本' },
      { stageKey: 'OPS', stageName: '运维闭环', status: 'READY', summary: '工单 SLA 正常，一次性解决率 98%', actionHint: '无需干预' }
    ],
    overview: {
      homeCount: 2, memberCount: 7, productCount: 12, deviceCount: 1000,
      otaTaskCount: 3, todayAlarmCount: 4, pendingWorkOrderCount: 2,
      oneTimeResolveRate: 0.98, aiEvalReadyCount: 3, aiEvalPassedCount: 2,
      aiPersistenceReadMode: 'MYSQL', aiPersistenceConfiguredReadMode: 'MYSQL'
    }
  },
  dashOverview: {
    onlineDeviceCount: 986, offlineDeviceCount: 14, todayAlarmCount: 4,
    pendingWorkOrderCount: 2, oneTimeResolveRate: 0.98
  },
  devicesPage: {
    total: 1000, pageNo: 1, pageSize: 20,
    records: [
      { id: 'dev-1001', deviceName: '客厅主灯', homeId: 'home-001', productKey: 'LIGHT-01', status: 1, firmwareVersion: '1.4.2' },
      { id: 'dev-1002', deviceName: '主卧网关', homeId: 'home-001', productKey: 'HUB-001', status: 1, firmwareVersion: '2.0.1' },
      { id: 'dev-1003', deviceName: '厨房温湿度', homeId: 'home-001', productKey: 'SENSOR-T1', status: 1, firmwareVersion: '1.1.0' },
      { id: 'dev-1004', deviceName: '门厅人体感应', homeId: 'home-001', productKey: 'SENSOR-M1', status: 2, firmwareVersion: '1.0.7' },
      { id: 'dev-1005', deviceName: '阳台晾衣架', homeId: 'home-001', productKey: 'ACT-09', status: 1, firmwareVersion: '3.2.0' },
      { id: 'dev-1006', deviceName: '书房空调伴侣', homeId: 'home-001', productKey: 'ACT-11', status: 1, firmwareVersion: '2.4.3' }
    ]
  },
  alarms: [
    { alarmId: 'alarm-2001', ruleId: 'rule-offline', deviceId: 'dev-1004', deviceSn: 'SN-M1-0004', eventType: 'DEVICE_OFFLINE', level: 'WARN', status: 'NEW', occurredAt: now - 600000 },
    { alarmId: 'alarm-2002', ruleId: 'rule-shadow-delta', deviceId: 'dev-1001', deviceSn: 'SN-L01-0001', eventType: 'SHADOW_DELTA', level: 'INFO', status: 'ACKED', occurredAt: now - 3600000, acknowledgedBy: '运维管理员' },
    { alarmId: 'alarm-2003', ruleId: 'rule-power', deviceId: 'dev-1005', deviceSn: 'SN-A09-0005', eventType: 'POWER_ABNORMAL', level: 'ERROR', status: 'NEW', occurredAt: now - 1800000 },
    { alarmId: 'alarm-2004', ruleId: 'rule-dlq', deviceId: 'dev-1002', deviceSn: 'SN-H01-0002', eventType: 'DLQ_GROWTH', level: 'WARN', status: 'RESOLVED', occurredAt: now - 7200000, acknowledgedBy: '运维管理员' }
  ],
  homes: [
    { id: 'home-001', name: '示范住宅 · 张宅', location: '杭州 · 滨江', role: 0 },
    { id: 'home-002', name: '滨江公寓 A 栋 1201', location: '杭州 · 滨江', role: 1 }
  ],
  members: {
    'home-001': [
      { userId: 'u-1001', nickname: '张先生', phone: '138****0001', role: 0 },
      { userId: 'u-1002', nickname: '张太太', phone: '138****0002', role: 1 },
      { userId: 'u-1003', nickname: '家政账号', phone: '138****0003', role: 2 }
    ]
  },
  workOrders: [
    { workOrderId: 'wo-3001', alarmId: 'alarm-2001', deviceId: 'dev-1004', priority: 'P1', status: 'OPEN', slaMinutes: 60, dueAt: now + 1200000 }
  ],
  audits: [
    { auditId: 'aud-01', eventType: 'DEVICE_UPDATE', operator: '运维管理员', targetId: 'dev-1001', details: 'firmwareVersion 1.4.1 -> 1.4.2', traceId: 'trace-8f2a1c', createdAt: now }
  ],
  dlq: { count: 0, deadLetters: [] }
};

function json(route, body) {
  return route.fulfill({
    status: 200,
    contentType: 'application/json',
    headers: { 'access-control-allow-origin': '*' },
    body: JSON.stringify(body)
  });
}

// 仅拦截真实业务 API（同源 /api/...），避免误伤 Vite 源模块 /src/api/*.ts（否则 dynamic import 断裂→白屏）
const isApiRequest = (url) => {
  try {
    return new URL(url).pathname.startsWith('/api/');
  } catch (e) {
    return false;
  }
};

async function routeApi(route) {
  const url = route.request().url();
  const u = url.split('/api/v1')[1] || '';
  if (u.startsWith('/admin-console/workbench')) return json(route, F.workbench);
  if (u.startsWith('/admin/dashboard/overview')) return json(route, F.dashOverview);
  if (u.startsWith('/admin-console/devices/page')) return json(route, F.devicesPage);
  if (u.startsWith('/admin/alarms')) return json(route, F.alarms);
  if (u.startsWith('/admin/work-orders')) return json(route, F.workOrders);
  if (u.startsWith('/admin/audits')) return json(route, F.audits);
  if (u.startsWith('/ops/dlq')) return json(route, F.dlq);
  if (/^\/homes\/[^/]+\/members/.test(u)) {
    const hid = u.split('/')[2];
    return json(route, F.members[hid] || []);
  }
  if (u.startsWith('/homes')) return json(route, F.homes);
  if (u.startsWith('/devices/')) {
    const id = u.split('/')[2];
    const rec = F.devicesPage.records.find((d) => d.id === id) || F.devicesPage.records[0];
    if (u.endsWith('/shadow')) {
      return json(route, { desired: { power: 1 }, reported: { power: 1 }, delta: {}, meta: { version: 12 } });
    }
    return json(route, { ...rec, globalDeviceId: 'g-' + rec.id, deviceSn: 'SN-' + rec.id.toUpperCase() });
  }
  return json(route, {});
}

async function shot(ctx, route, file, wait = 1200) {
  const page = await ctx.newPage();
  page.on('pageerror', (e) => console.error('  [pageerror]', route, e.message));
  await page.goto(BASE + route, { waitUntil: 'load' });
  // 等 #app 真正挂载出内容（Vue 渲染完成），避免白屏截图
  await page
    .waitForFunction(() => {
      const app = document.getElementById('app');
      return !!app && app.childElementCount > 0 && app.innerHTML.length > 200;
    }, { timeout: 15000 })
    .catch(() => console.error('  [warn] app 渲染超时', route));
  await page.waitForTimeout(wait);
  await page.screenshot({ path: path.join(OUT, file), fullPage: true });
  await page.close();
  console.log('  saved', file);
}

(async () => {
  // 本机 Chrome 可用：优先用系统 Chrome 通道，规避 playwright 内置浏览器版本不匹配
  const browser = await chromium.launch({ channel: 'chrome' }).catch(async (e) => {
    console.error('channel=chrome failed:', e.message);
    return chromium.launch({
      executablePath: '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
    });
  });
  const mk = async (viewport, prefix) => {
    const ctx = await browser.newContext({ viewport, deviceScaleFactor: 2 });
    await ctx.addInitScript(() => {
      try {
        localStorage.setItem('aiot.admin.token', 'demo.bearer.token');
        localStorage.setItem('aiot.admin.user', JSON.stringify({ userId: 'u-1001', globalUserId: 'g-1001', nickname: '运维管理员' }));
        localStorage.setItem('aiot.admin.homeId', 'home-001');
      } catch (e) {}
    });
    await ctx.route(isApiRequest, routeApi);
    await shot(ctx, '/dashboard', `${prefix}-dashboard.png`);
    await shot(ctx, '/devices', `${prefix}-devices.png`);
    await shot(ctx, '/homes', `${prefix}-homes.png`);
    await shot(ctx, '/alarms', `${prefix}-alarms.png`);
    await ctx.close();
  };
  console.log('desktop 1440x900');
  await mk({ width: 1440, height: 900 }, 'admin');
  // 注：aiot-admin-web 为桌面运维控制台（styles.css 设 min-width:1280px 且无 @media），
  // 在 390px 视口下不回流，产出的是被裁切的桌面布局而非真实移动端 UI，故不产出移动端截图。
  // 仓库内无消费者移动端 Web 前端（仅 admin-web），移动端 App 商店截图属缺口，见交付说明。

  // 登录页（public，无数据依赖）
  const ctx2 = await browser.newContext({ viewport: { width: 1440, height: 900 }, deviceScaleFactor: 2 });
  await ctx2.route(isApiRequest, routeApi);
  await shot(ctx2, '/auth/login', 'admin-login.png', 800);
  await ctx2.close();

  await browser.close();
  console.log('DONE ->', OUT);
})().catch((e) => { console.error(e); process.exit(1); });
