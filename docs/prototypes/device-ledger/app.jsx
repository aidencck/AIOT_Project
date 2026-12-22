const { useState, useMemo, useEffect } = React;
const { useTweaks, TweaksPanel, TweakSection, TweakColor, TweakRadio, TweakToggle } = window;

const STATUS = {
  0: { label: '未激活', cls: 'idle' },
  1: { label: '在线', cls: 'online' },
  2: { label: '离线', cls: 'offline' },
};

const SEED_DEVICES = [
  { id: 'dev_a01f3c2e', deviceName: '客厅温湿度传感器', homeId: 'home_8f3a2c', productKey: 'a1x2sensor', status: 1, firmwareVersion: '1.4.2' },
  { id: 'dev_b77d9e01', deviceName: '主卧智能网关', homeId: 'home_8f3a2c', productKey: 'aiot_gateway', status: 1, firmwareVersion: '2.1.0' },
  { id: 'dev_c2e8f6a4', deviceName: '厨房智能插座', homeId: 'home_8f3a2c', productKey: 'smart_plug', status: 2, firmwareVersion: '0.9.5' },
  { id: 'dev_d9b1c0e7', deviceName: '玄关人体传感器', homeId: 'home_8f3a2c', productKey: 'a1x2sensor', status: 0, firmwareVersion: '1.4.2' },
  { id: 'dev_e5f2a8b3', deviceName: '客厅智能灯泡', homeId: 'home_8f3a2c', productKey: 'smart_bulb', status: 1, firmwareVersion: '3.0.1' },
  { id: 'dev_f0c7d9e2', deviceName: '阳台门窗传感器', homeId: 'home_9d2b7e', productKey: 'a1x2sensor', status: 2, firmwareVersion: '1.3.8' },
  { id: 'dev_a8e3f1c5', deviceName: '书房空调伴侣', homeId: 'home_9d2b7e', productKey: 'ac_companion', status: 1, firmwareVersion: '2.4.0' },
  { id: 'dev_b4d8e0a6', deviceName: '卫生间水浸传感器', homeId: 'home_9d2b7e', productKey: 'a1x2sensor', status: 0, firmwareVersion: '1.4.2' },
  { id: 'dev_c91af2d3', deviceName: '客厅空气净化器', homeId: 'home_9d2b7e', productKey: 'air_purifier', status: 1, firmwareVersion: '1.9.3' },
  { id: 'dev_d05b7c9f', deviceName: '次卧温湿度传感器', homeId: 'home_1e5c8a', productKey: 'a1x2sensor', status: 1, firmwareVersion: '1.4.2' },
  { id: 'dev_e7d3f0b8', deviceName: '车库门磁传感器', homeId: 'home_1e5c8a', productKey: 'a1x2sensor', status: 2, firmwareVersion: '1.2.9' },
  { id: 'dev_f1a9c4d6', deviceName: '次卧智能网关', homeId: 'home_1e5c8a', productKey: 'aiot_gateway', status: 0, firmwareVersion: '2.1.0' },
];

const EMPTY_FORM = {
  deviceName: '', productKey: '', homeId: '', deviceSn: '',
  authIdentity: '', globalDeviceId: '', roomId: '', gatewayId: '', firmwareVersion: '',
};

function StatusBadge({ status, pulse }) {
  const s = STATUS[status] || { label: '未知', cls: 'offline' };
  return (
    <span className={'status ' + s.cls + (pulse ? ' pulse' : '')}>
      <span className="lamp" />
      {s.label}
    </span>
  );
}

function App() {
  const [t, setTweak] = useTweaks(window.TWEAK_DEFAULTS);
  const [devices, setDevices] = useState(SEED_DEVICES);
  const [query, setQuery] = useState({ productKey: '', status: '' });
  const [pageNo, setPageNo] = useState(1);
  const [pageSize, setPageSize] = useState(5);
  const [form, setForm] = useState(EMPTY_FORM);
  const [toast, setToast] = useState(null);
  const [confirmId, setConfirmId] = useState(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), 2600);
    return () => clearTimeout(timer);
  }, [toast]);

  const filtered = useMemo(() => {
    return devices.filter((d) => {
      const okPk = !query.productKey || (d.productKey || '').toLowerCase().includes(query.productKey.toLowerCase());
      const okSt = query.status === '' || String(d.status) === String(query.status);
      return okPk && okSt;
    });
  }, [devices, query]);

  const total = filtered.length;
  const totalPages = Math.max(1, Math.ceil(total / pageSize));
  const safePageNo = Math.min(pageNo, totalPages);
  const paged = filtered.slice((safePageNo - 1) * pageSize, safePageNo * pageSize);

  function showToast(text, type) {
    setToast({ text, type });
  }

  function setField(key, value) {
    setForm((f) => ({ ...f, [key]: value }));
  }

  function createDevice() {
    if (!form.deviceName.trim()) return showToast('设备名称不能为空', 'error');
    if (!form.productKey.trim()) return showToast('productKey 不能为空', 'error');
    if (!form.homeId.trim()) return showToast('homeId 不能为空', 'error');
    const id = 'dev_' + Math.random().toString(16).slice(2, 10);
    const record = {
      id,
      deviceName: form.deviceName.trim(),
      homeId: form.homeId.trim(),
      productKey: form.productKey.trim(),
      status: 0,
      firmwareVersion: form.firmwareVersion.trim() || '-',
    };
    setDevices((ds) => [record, ...ds]);
    setForm(EMPTY_FORM);
    setPageNo(1);
    showToast('设备纳管成功', 'success');
  }

  function removeDevice() {
    setDevices((ds) => ds.filter((d) => d.id !== confirmId));
    setConfirmId(null);
    showToast('设备已删除回收', 'success');
  }

  function refresh() {
    setLoading(true);
    setTimeout(() => { setLoading(false); showToast('已刷新设备台账', 'success'); }, 700);
  }

  return (
    <div className="app" data-density={t.density} style={{ '--primary': t.primaryColor }}>
      <header className="page-head">
        <div>
          <h1>设备台账</h1>
          <p>纳管设备并维护台账，支持筛选、创建与删除回收。</p>
        </div>
        <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
          <div className="head-meta"><span className="dot" />{devices.length} 台设备</div>
          <button className="btn btn-ghost" onClick={refresh} disabled={loading}>{loading ? '刷新中...' : '刷新'}</button>
        </div>
      </header>

      <section className="card" data-screen-label="纳管设备">
        <h2 className="card-title">纳管设备 <span className="badge">POST /api/v1/devices</span></h2>
        <div className="form-grid">
          <div className="field"><label htmlFor="f-deviceName">设备名称 <em>*</em></label><input id="f-deviceName" name="deviceName" value={form.deviceName} onChange={(e) => setField('deviceName', e.target.value)} placeholder="例如：客厅温湿度传感器" /></div>
          <div className="field"><label htmlFor="f-productKey">productKey <em>*</em></label><input id="f-productKey" name="productKey" className="mono" value={form.productKey} onChange={(e) => setField('productKey', e.target.value)} placeholder="a1x2sensor" /></div>
          <div className="field"><label htmlFor="f-homeId">homeId <em>*</em></label><input id="f-homeId" name="homeId" className="mono" value={form.homeId} onChange={(e) => setField('homeId', e.target.value)} placeholder="home_8f3a2c" /></div>
          <div className="field"><label htmlFor="f-deviceSn">deviceSn</label><input id="f-deviceSn" name="deviceSn" className="mono" value={form.deviceSn} onChange={(e) => setField('deviceSn', e.target.value)} placeholder="可选" /></div>
          <div className="field"><label htmlFor="f-authIdentity">authIdentity</label><input id="f-authIdentity" name="authIdentity" className="mono" value={form.authIdentity} onChange={(e) => setField('authIdentity', e.target.value)} placeholder="可选" /></div>
          <div className="field"><label htmlFor="f-globalDeviceId">globalDeviceId</label><input id="f-globalDeviceId" name="globalDeviceId" className="mono" value={form.globalDeviceId} onChange={(e) => setField('globalDeviceId', e.target.value)} placeholder="可选" /></div>
          <div className="field"><label htmlFor="f-roomId">roomId</label><input id="f-roomId" name="roomId" className="mono" value={form.roomId} onChange={(e) => setField('roomId', e.target.value)} placeholder="可选" /></div>
          <div className="field"><label htmlFor="f-gatewayId">gatewayId</label><input id="f-gatewayId" name="gatewayId" className="mono" value={form.gatewayId} onChange={(e) => setField('gatewayId', e.target.value)} placeholder="子设备必填" /></div>
          <div className="field"><label htmlFor="f-firmwareVersion">固件版本</label><input id="f-firmwareVersion" name="firmwareVersion" value={form.firmwareVersion} onChange={(e) => setField('firmwareVersion', e.target.value)} placeholder="可选" /></div>
        </div>
        <div className="form-actions">
          <button className="btn btn-primary" onClick={createDevice}>纳管设备</button>
          <button className="btn btn-ghost" onClick={() => setForm(EMPTY_FORM)}>清空表单</button>
        </div>
      </section>

      <section className="card" data-screen-label="设备列表">
        <div className="filter-row">
          <div className="field"><label htmlFor="q-productKey">productKey</label><input id="q-productKey" name="qProductKey" value={query.productKey} onChange={(e) => setQuery((q) => ({ ...q, productKey: e.target.value }))} placeholder="模糊搜索" /></div>
          <div className="field"><label htmlFor="q-status">状态</label>
            <select id="q-status" name="qStatus" value={query.status} onChange={(e) => setQuery((q) => ({ ...q, status: e.target.value }))}>
              <option value="">全部状态</option>
              <option value="0">未激活</option>
              <option value="1">在线</option>
              <option value="2">离线</option>
            </select>
          </div>
          <button className="btn btn-ghost" onClick={() => setPageNo(1)}>查询</button>
          <button className="btn btn-ghost" onClick={() => { setQuery({ productKey: '', status: '' }); setPageNo(1); }}>重置</button>
          <span className="filter-count">命中 {total} 条</span>
        </div>

        {paged.length === 0 ? (
          <div className="empty">
            <svg className="empty-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6">
              <path d="M4 7h16M6 7V5a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v2m-12 0v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7" strokeLinecap="round" strokeLinejoin="round" />
              <path d="M9 11h6M9 15h4" strokeLinecap="round" />
            </svg>
            <h4>没有匹配的设备</h4>
            <p>调整筛选条件，或纳管一台新设备。</p>
            <span className="hint">query: productKey="{query.productKey}" status="{query.status || 'all'}"</span>
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>设备 ID</th>
                  <th>名称</th>
                  <th>homeId</th>
                  <th>productKey</th>
                  <th>状态</th>
                  <th>固件版本</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                {paged.map((d) => (
                  <tr key={d.id}>
                    <td className="mono id-cell">{d.id}</td>
                    <td className="name-cell">{d.deviceName || '-'}</td>
                    <td className="mono muted">{d.homeId || '-'}</td>
                    <td className="mono muted">{d.productKey || '-'}</td>
                    <td><StatusBadge status={d.status} pulse={t.pulse} /></td>
                    <td className="mono muted">{d.firmwareVersion || '-'}</td>
                    <td><button className="btn btn-danger" onClick={() => setConfirmId(d.id)}>删除</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <div className="pagination">
          <span className="info">共 <b>{total}</b> 条 · 第 <b>{safePageNo}</b> / {totalPages} 页</span>
          <button className="page-btn" disabled={safePageNo <= 1} onClick={() => setPageNo(safePageNo - 1)}>上一页</button>
          <button className="page-btn active">{safePageNo}</button>
          <button className="page-btn" disabled={safePageNo >= totalPages} onClick={() => setPageNo(safePageNo + 1)}>下一页</button>
          <div className="page-size"><label htmlFor="pageSize">每页</label>
            <select id="pageSize" name="pageSize" value={pageSize} onChange={(e) => { setPageSize(Number(e.target.value)); setPageNo(1); }}>
              <option value={5}>5</option>
              <option value={10}>10</option>
              <option value={20}>20</option>
            </select>条
          </div>
        </div>
      </section>

      <footer style={{ textAlign: 'center', color: 'var(--ink-3)', fontSize: 11.5, marginTop: 8 }}>
        设备台账 · 可交互原型（示例数据，刷新页面即重置）
      </footer>

      {toast && <div className={'toast ' + toast.type}>{toast.text}</div>}

      {confirmId && (
        <div className="overlay" onClick={() => setConfirmId(null)}>
          <div className="dialog" onClick={(e) => e.stopPropagation()}>
            <h3>删除设备</h3>
            <p>确定删除该设备吗？删除后将从台账中移除。</p>
            <span className="target">{confirmId}</span>
            <div className="dialog-actions">
              <button className="btn btn-ghost" onClick={() => setConfirmId(null)}>取消</button>
              <button className="btn btn-primary" onClick={removeDevice}>确定删除</button>
            </div>
          </div>
        </div>
      )}

      <TweaksPanel title="风格">
        <TweakSection label="主题" />
        <TweakColor label="主色" value={t.primaryColor} options={['#2563eb', '#0f766e', '#7c3aed']} onChange={(v) => setTweak('primaryColor', v)} />
        <TweakSection label="布局" />
        <TweakRadio label="密度" value={t.density} options={['compact', 'regular', 'comfy']} onChange={(v) => setTweak('density', v)} />
        <TweakSection label="状态灯" />
        <TweakToggle label="在线脉冲" value={t.pulse} onChange={(v) => setTweak('pulse', v)} />
      </TweaksPanel>
    </div>
  );
}

ReactDOM.createRoot(document.getElementById('root')).render(<App />);
