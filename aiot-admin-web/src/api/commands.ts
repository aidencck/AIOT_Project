import http from '@/api/http';
import type { CommandReq, CommandResp, DeviceCommandResp } from '@/types/commands';

export function submitCommand(deviceId: string, data: CommandReq) {
  return http.post<CommandResp, CommandResp>(`/api/v1/devices/${deviceId}/commands`, data);
}

export function getCommand(deviceId: string, commandId: string) {
  return http.get<DeviceCommandResp, DeviceCommandResp>(
    `/api/v1/devices/${deviceId}/commands/${commandId}`
  );
}
