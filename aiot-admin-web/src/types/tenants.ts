// 租户领域类型（组织域 · ACC-07 ~ ACC-16）
export interface TenantResp {
  id: string;
  name: string;
  // 1 启用 0 停用
  status?: number;
  createTime?: string;
}

export interface TenantCreateReq {
  name: string;
}

export interface TenantUpdateReq {
  name?: string;
  status?: number;
}

export interface TenantMemberResp {
  id: string;
  tenantId: string;
  userId: string;
  // 1 OWNER 2 ADMIN 3 MEMBER
  role: number;
  roleName?: string;
}

export interface TenantMemberAddReq {
  userId: string;
  role?: number;
}

export interface TenantMemberRoleUpdateReq {
  role: number;
}

export interface TenantSwitchResp {
  tenantId: string;
  token: string;
}

// 商业化计费/用量：GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM
export interface TenantBillingItem {
  metricKey: string;
  quantity: number;
  unitPrice: number;
  amount: number;
}

export interface TenantBillingResp {
  tenantId: string;
  period: string;
  currency: string;
  totalAmount: number;
  items: TenantBillingItem[];
}
