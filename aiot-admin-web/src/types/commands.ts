// 设备指令领域类型（设备域 · CMD-01 / CMD-02）
export interface CommandReq {
  commandName: string;
  params?: Record<string, unknown>;
  traceId?: string;
}

export interface CommandResp {
  commandId: string;
  messageId: string;
  status: string;
}

// status 取值 PENDING / SENT / ACKED / FAILED / TIMEOUT
export interface DeviceCommandResp {
  commandId: string;
  deviceId?: string;
  productKey?: string;
  deviceName?: string;
  commandName?: string;
  params?: Record<string, unknown>;
  status?: string;
  messageId?: string;
  errorMessage?: string;
  source?: string;
  traceId?: string;
  createdAt?: string;
  updatedAt?: string;
  ackedAt?: string;
}
