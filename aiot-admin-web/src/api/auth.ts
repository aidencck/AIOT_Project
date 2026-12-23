import http from '@/api/http';
import type {
  ChangePasswordReq,
  LoginReq,
  LoginResp,
  RegisterReq,
  UserProfileResp,
  UserUpdateReq
} from '@/types/auth';

export function login(data: LoginReq) {
  return http.post<LoginResp, LoginResp>('/api/v1/users/login', data);
}

export function register(data: RegisterReq) {
  return http.post<void, void>('/api/v1/users/register', data);
}

// ACC-03：查看当前用户资料 GET /api/v1/users/me
export function getMyProfile() {
  return http.get<UserProfileResp, UserProfileResp>('/api/v1/users/me');
}

// ACC-04：更新当前用户资料 PUT /api/v1/users/me
export function updateMyProfile(data: UserUpdateReq) {
  return http.put<void, void>('/api/v1/users/me', data);
}

// ACC-06：修改当前用户密码 PUT /api/v1/users/me/password
export function changeMyPassword(data: ChangePasswordReq) {
  return http.put<void, void>('/api/v1/users/me/password', data);
}

// ACC-05：注销当前用户账号 DELETE /api/v1/users/me
export function deactivateMyAccount() {
  return http.delete<void, void>('/api/v1/users/me');
}
