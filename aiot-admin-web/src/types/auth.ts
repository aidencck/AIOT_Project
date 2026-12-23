export interface LoginReq {
  phone: string;
  password: string;
}

export interface RegisterReq {
  phone: string;
  password: string;
  nickname: string;
}

export interface LoginResp {
  token: string;
  userId: string;
  globalUserId: string;
  nickname: string;
}

// 个人资料（ACC-03 ~ ACC-06 / GET|PUT|DELETE /api/v1/users/me）
export interface UserProfileResp {
  userId: string;
  globalUserId: string;
  phone?: string;
  nickname?: string;
}

export interface UserUpdateReq {
  nickname?: string;
  phone?: string;
}

export interface ChangePasswordReq {
  oldPassword: string;
  newPassword: string;
}
