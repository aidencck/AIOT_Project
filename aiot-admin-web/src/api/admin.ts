import http from '@/api/http';
import type {
  AdminAiEvalReport,
  AdminBusinessLiveFlow,
  AdminDeviceDetail,
  AdminDeviceRecord,
  AdminLatestClosure,
  AdminOtaTaskRecord,
  AdminOverview,
  AdminPersistenceQueryResponse,
  AdminWorkbench,
  AiBusinessLiveFlowStatus,
  AiEvalReport,
  AiPersistenceHistoryDetail,
  AiPersistenceStatusResp,
  DeviceCreateReq,
  DeviceShadow,
  DeviceUpdateReq,
  PageResponse
} from '@/types/admin';

export function getWorkbench(homeId?: string) {
  return http.get<AdminWorkbench, AdminWorkbench>('/api/v1/admin-console/workbench', {
    params: homeId ? { homeId } : undefined
  });
}

export function getDevicePage(params: Record<string, unknown>) {
  return http.get<PageResponse<AdminDeviceRecord>, PageResponse<AdminDeviceRecord>>(
    '/api/v1/admin-console/devices/page',
    { params }
  );
}

export function createDevice(data: DeviceCreateReq) {
  return http.post<AdminDeviceRecord, AdminDeviceRecord>('/api/v1/devices', data);
}

export function getDevice(deviceId: string) {
  return http.get<AdminDeviceDetail, AdminDeviceDetail>(`/api/v1/devices/${deviceId}`);
}

export function updateDevice(deviceId: string, data: DeviceUpdateReq) {
  return http.put<void, void>(`/api/v1/devices/${deviceId}`, data);
}

export function deleteDevice(deviceId: string) {
  return http.delete<void, void>(`/api/v1/devices/${deviceId}`);
}

export function getDeviceShadow(deviceId: string) {
  return http.get<DeviceShadow, DeviceShadow>(`/api/v1/devices/${deviceId}/shadow`);
}

export function updateDesiredShadow(
  deviceId: string,
  desired: Record<string, unknown>,
  expectedVersion?: number
) {
  return http.post<void, void>(`/api/v1/devices/${deviceId}/shadow/desired`, desired, {
    params: expectedVersion != null ? { expectedVersion } : undefined
  });
}

// DEV-20：回写设备影子上报态 POST /api/v1/devices/{deviceId}/shadow/reported
export function updateReportedShadow(
  deviceId: string,
  reported: Record<string, unknown>,
  expectedVersion?: number
) {
  return http.post<void, void>(`/api/v1/devices/${deviceId}/shadow/reported`, reported, {
    params: expectedVersion != null ? { expectedVersion } : undefined
  });
}

// DEV-12：查看全量设备列表 GET /api/v1/devices?homeId=
export function listDevicesByHomeId(homeId: string) {
  return http.get<AdminDeviceRecord[], AdminDeviceRecord[]>('/api/v1/devices', {
    params: { homeId }
  });
}

// DEV-14：分页查询设备 GET /api/v1/devices/page
export function getDeviceRESTPage(params: Record<string, unknown>) {
  return http.get<PageResponse<AdminDeviceRecord>, PageResponse<AdminDeviceRecord>>(
    '/api/v1/devices/page',
    { params }
  );
}

// OPS-02：查看控制台总览 GET /api/v1/admin-console/overview
export function getAdminConsoleOverview(homeId?: string) {
  return http.get<AdminOverview, AdminOverview>('/api/v1/admin-console/overview', {
    params: homeId ? { homeId } : undefined
  });
}

// OPS-04：查看最近闭环结果 GET /api/v1/admin-console/latest-closure
export function getLatestClosure(homeId?: string) {
  return http.get<AdminLatestClosure, AdminLatestClosure>('/api/v1/admin-console/latest-closure', {
    params: homeId ? { homeId } : undefined
  });
}

// OPS-08：AI 持久化历史明细（admin-console 镜像）
export function getAiPersistenceHistoryDetail(reportType: string, occurredAt: number) {
  return http.get<AiPersistenceHistoryDetail, AiPersistenceHistoryDetail>(
    '/api/v1/admin-console/ai/persistence/history/detail',
    { params: { reportType, occurredAt } }
  );
}

// OPS-19：指定场景 AI 评测回归门结果（rule-engine）
export function getAiEvalReportByScene(sceneType: string) {
  return http.get<AiEvalReport, AiEvalReport>(
    `/api/v1/admin/ai/evals/${sceneType}/regression-gate`
  );
}

// OPS-20：AI 持久化状态（rule-engine）
export function getAiPersistenceStatus() {
  return http.get<AiPersistenceStatusResp, AiPersistenceStatusResp>(
    '/api/v1/admin/ai/persistence/status'
  );
}

// OPS-21：查询 AI 持久化数据（rule-engine）
export function getRuleEnginePersistenceQuery() {
  return http.get<AdminPersistenceQueryResponse, AdminPersistenceQueryResponse>(
    '/api/v1/admin/ai/persistence/query'
  );
}

// OPS-22：查看 AI 业务实时流（rule-engine）
export function getRuleEngineBusinessLiveFlow() {
  return http.get<AiBusinessLiveFlowStatus, AiBusinessLiveFlowStatus>(
    '/api/v1/admin/ai/persistence/business-live-flow'
  );
}

// OPS-23：查看 AI 持久化历史明细（rule-engine）
export function getRuleEnginePersistenceHistoryDetail(reportType: string, occurredAt: number) {
  return http.get<AiPersistenceHistoryDetail, AiPersistenceHistoryDetail>(
    '/api/v1/admin/ai/persistence/history/detail',
    { params: { reportType, occurredAt } }
  );
}

export function getOtaPage(params: Record<string, unknown>) {
  return http.get<PageResponse<AdminOtaTaskRecord>, PageResponse<AdminOtaTaskRecord>>(
    '/api/v1/admin-console/ota/tasks/page',
    { params }
  );
}

export function getAiEvalReports(sceneTypes?: string[]) {
  return http.get<AdminAiEvalReport[], AdminAiEvalReport[]>(
    '/api/v1/admin-console/ai/evals/regression-gate',
    { params: sceneTypes && sceneTypes.length ? { sceneTypes } : undefined }
  );
}

export function getAiBusinessLiveFlow() {
  return http.get<AdminBusinessLiveFlow, AdminBusinessLiveFlow>(
    '/api/v1/admin-console/ai/persistence/business-live-flow'
  );
}

export function getAiPersistenceQuery() {
  return http.get<AdminPersistenceQueryResponse, AdminPersistenceQueryResponse>(
    '/api/v1/admin-console/ai/persistence/query'
  );
}
