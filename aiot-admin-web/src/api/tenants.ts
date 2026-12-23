import http from '@/api/http';
import type {
  TenantBillingResp,
  TenantCreateReq,
  TenantMemberAddReq,
  TenantMemberResp,
  TenantMemberRoleUpdateReq,
  TenantResp,
  TenantSwitchResp,
  TenantUpdateReq
} from '@/types/tenants';

export function getTenants() {
  return http.get<TenantResp[], TenantResp[]>('/api/v1/tenants');
}

export function createTenant(data: TenantCreateReq) {
  return http.post<string, string>('/api/v1/tenants', data);
}

// ACC-17：租户自助开通（登录态，无需平台管理员） POST /api/v1/tenants/self-service
export function selfServiceCreateTenant(data: TenantCreateReq) {
  return http.post<string, string>('/api/v1/tenants/self-service', data);
}

export function getTenant(tenantId: string) {
  return http.get<TenantResp, TenantResp>(`/api/v1/tenants/${tenantId}`);
}

export function updateTenant(tenantId: string, data: TenantUpdateReq) {
  return http.put<void, void>(`/api/v1/tenants/${tenantId}`, data);
}

export function deleteTenant(tenantId: string) {
  return http.delete<void, void>(`/api/v1/tenants/${tenantId}`);
}

export function switchTenant(tenantId: string) {
  return http.post<TenantSwitchResp, TenantSwitchResp>(`/api/v1/tenants/${tenantId}/switch`);
}

export function getTenantMembers(tenantId: string) {
  return http.get<TenantMemberResp[], TenantMemberResp[]>(`/api/v1/tenants/${tenantId}/members`);
}

export function addTenantMember(tenantId: string, data: TenantMemberAddReq) {
  return http.post<void, void>(`/api/v1/tenants/${tenantId}/members`, data);
}

export function removeTenantMember(tenantId: string, userId: string) {
  return http.delete<void, void>(`/api/v1/tenants/${tenantId}/members/${userId}`);
}

export function updateTenantMemberRole(tenantId: string, userId: string, data: TenantMemberRoleUpdateReq) {
  return http.put<void, void>(`/api/v1/tenants/${tenantId}/members/${userId}/role`, data);
}

// 商业化计费/用量：GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM
export function getTenantBilling(tenantId: string, period: string) {
  return http.get<TenantBillingResp, TenantBillingResp>(
    `/api/v1/tenants/${tenantId}/billing?period=${period}`
  );
}
