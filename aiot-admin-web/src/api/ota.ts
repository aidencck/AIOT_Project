import http from '@/api/http';
import type {
  FirmwarePackageCreateReq,
  FirmwarePackageResp,
  OtaUpgradeTaskCreateReq,
  OtaUpgradeTaskResp
} from '@/types/ota';

export function listFirmwarePackages(productKey?: string) {
  return http.get<FirmwarePackageResp[], FirmwarePackageResp[]>('/api/v1/ota/firmware-packages', {
    params: productKey ? { productKey } : undefined
  });
}

export function createFirmwarePackage(data: FirmwarePackageCreateReq) {
  return http.post<string, string>('/api/v1/ota/firmware-packages', data);
}

export function createOtaTask(data: OtaUpgradeTaskCreateReq) {
  return http.post<string, string>('/api/v1/ota/tasks', data);
}

// DEV-24：查看 OTA 升级任务列表 GET /api/v1/ota/tasks
export function listOtaTasks(homeId?: string) {
  return http.get<OtaUpgradeTaskResp[], OtaUpgradeTaskResp[]>('/api/v1/ota/tasks', {
    params: homeId ? { homeId } : undefined
  });
}

// DEV-26：查看 OTA 任务详情 GET /api/v1/ota/tasks/{taskId}
export function getOtaTask(taskId: string) {
  return http.get<OtaUpgradeTaskResp, OtaUpgradeTaskResp>(`/api/v1/ota/tasks/${taskId}`);
}

export function deleteFirmwarePackage(packageId: string) {
  return http.delete<void, void>(`/api/v1/ota/firmware-packages/${packageId}`);
}

export function cancelOtaTask(taskId: string) {
  return http.post<void, void>(`/api/v1/ota/tasks/${taskId}/cancel`);
}
