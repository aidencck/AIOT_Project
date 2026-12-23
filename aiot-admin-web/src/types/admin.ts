export interface AdminOverview {
  homeCount: number;
  memberCount: number;
  productCount: number;
  deviceCount: number;
  otaTaskCount: number;
  todayAlarmCount: number;
  pendingWorkOrderCount: number;
  oneTimeResolveRate: number;
  aiEvalReadyCount: number;
  aiEvalPassedCount: number;
  aiPersistenceReadMode?: string;
  aiPersistenceConfiguredReadMode?: string;
  aiPersistenceMysqlCutoverReady?: boolean;
  aiPersistenceMysqlCutoverBlockReason?: string;
}

export interface AdminAiEvalReport {
  sceneType: string;
  exists: boolean;
  gatePassed: boolean;
  generatedAt?: number | null;
  content?: Record<string, unknown>;
}

export interface AdminClosureStage {
  stageKey: string;
  stageName: string;
  status: 'READY' | 'ATTENTION' | 'OPTIONAL';
  summary: string;
  actionHint: string;
}

export interface AdminDeviceRecord {
  id: string;
  deviceName?: string;
  homeId?: string;
  productKey?: string;
  status?: number;
  firmwareVersion?: string;
}

export interface DeviceCreateReq {
  deviceName: string;
  productKey: string;
  homeId: string;
  globalDeviceId?: string;
  deviceSn?: string;
  authIdentity?: string;
  roomId?: string;
  gatewayId?: string;
  firmwareVersion?: string;
}

export interface DeviceUpdateReq {
  deviceName?: string;
  globalDeviceId?: string;
  deviceSn?: string;
  authIdentity?: string;
  roomId?: string;
  gatewayId?: string;
  firmwareVersion?: string;
}

// 设备详情（GET /api/v1/devices/{deviceId}）
export interface AdminDeviceDetail {
  id: string;
  deviceId?: string;
  globalDeviceId?: string;
  deviceName?: string;
  productKey?: string;
  deviceSn?: string;
  authIdentity?: string;
  status?: number;
  homeId?: string;
  roomId?: string;
  gatewayId?: string;
  firmwareVersion?: string;
  lastHeartbeatTime?: string;
  deviceSecret?: string;
}

// 设备影子（GET /api/v1/devices/{deviceId}/shadow）
export interface DeviceShadow {
  reported?: Record<string, unknown>;
  desired?: Record<string, unknown>;
  delta?: Record<string, unknown>;
  meta?: Record<string, unknown>;
}

export interface PageResponse<T> {
  total: number;
  pageNo: number;
  pageSize: number;
  records: T[];
}

export interface AdminOtaTaskRecord {
  taskId: string;
  homeId?: string;
  productKey?: string;
  targetVersion?: string;
  status?: number;
  successCount?: number;
  failedCount?: number;
  totalCount?: number;
}

export interface AdminBusinessLiveFlow {
  reportExists?: boolean;
  reportPath?: string;
  verifiedAt?: number;
  scene?: string;
  success?: boolean;
  globalDeviceId?: string;
  deviceId?: string;
  authIdentity?: string;
  deviceSn?: string;
  eventId?: string;
  diagnosisId?: string;
  feedbackId?: string;
  caseId?: string;
}

export interface AdminHistoryItem {
  reportType: string;
  occurredAt: number;
  operator?: string;
  scene?: string;
  success?: boolean;
  accepted?: boolean;
  dryRun?: boolean;
  reportPath?: string;
  message?: string;
}

export interface AdminPersistenceQueryResponse {
  businessLiveFlow?: {
    recentHistory?: AdminHistoryItem[];
  };
  controlPlaneDrain?: {
    recentHistory?: AdminHistoryItem[];
  };
}

export interface HomeOption {
  id: string;
  name?: string;
  homeName?: string;
}

export interface AdminWorkbench {
  selectedHomeId: string;
  closureScore: number;
  homes: HomeOption[];
  members: Array<Record<string, unknown>>;
  products: Array<Record<string, unknown>>;
  devices: AdminDeviceRecord[];
  otaTasks: AdminOtaTaskRecord[];
  opsOverview: Record<string, unknown>;
  aiEvalReports: AdminAiEvalReport[];
  closureStages: AdminClosureStage[];
  overview: AdminOverview;
}

// OPS-04：最近闭环结果 GET /api/v1/admin-console/latest-closure
export interface AdminLatestClosure {
  selectedHomeId?: string;
  homes?: Array<Record<string, unknown>>;
  members?: Array<Record<string, unknown>>;
  products?: Array<Record<string, unknown>>;
  devices?: AdminDeviceRecord[];
  otaTasks?: AdminOtaTaskRecord[];
  opsOverview?: Record<string, unknown>;
  aiEvalReports?: AdminAiEvalReport[];
}

// OPS-08/23：AI 持久化历史明细 GET /api/v1/admin(-console)/ai/persistence/history/detail
export interface AiPersistenceHistoryDetail {
  reportType: string;
  occurredAt?: number;
  reportPath?: string;
  exists?: boolean;
  operator?: string;
  scene?: string;
  success?: boolean;
  accepted?: boolean;
  dryRun?: boolean;
  message?: string;
  content?: Record<string, unknown>;
}

// OPS-19：指定场景 AI 评测回归门结果 GET /api/v1/admin/ai/evals/{sceneType}/regression-gate
export interface AiEvalReport {
  sceneType: string;
  reportType?: string;
  reportPath?: string;
  exists?: boolean;
  gatePassed?: boolean;
  generatedAt?: number | null;
  content?: Record<string, unknown>;
}

// OPS-20：AI 持久化状态（字段较多，按需渲染） GET /api/v1/admin/ai/persistence/status
export type AiPersistenceStatusResp = Record<string, unknown>;

// OPS-22：AI 业务实时流 GET /api/v1/admin/ai/persistence/business-live-flow
export interface AiBusinessLiveFlowStatus {
  report?: Record<string, unknown>;
}
