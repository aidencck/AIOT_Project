export interface FirmwarePackageResp {
  packageId: string;
  productKey?: string;
  version?: string;
  downloadUrl?: string;
  checksum?: string;
  releaseNotes?: string;
  status?: number;
}

export interface FirmwarePackageCreateReq {
  productKey: string;
  version: string;
  downloadUrl: string;
  checksum?: string;
  releaseNotes?: string;
}

export interface OtaUpgradeTaskCreateReq {
  homeId: string;
  productKey: string;
  packageId: string;
  deviceIds: string[];
}

// OTA 升级任务（DEV-24/26 / GET /api/v1/ota/tasks、GET /api/v1/ota/tasks/{taskId}）
export interface OtaUpgradeTaskResp {
  taskId: string;
  homeId?: string;
  productKey?: string;
  packageId?: string;
  targetVersion?: string;
  status?: number;
  successCount?: number;
  failedCount?: number;
  totalCount?: number;
  createdAt?: number;
}
