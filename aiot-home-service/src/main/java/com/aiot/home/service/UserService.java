package com.aiot.home.service;

import com.aiot.home.dto.ChangePasswordReq;
import com.aiot.home.dto.LoginReq;
import com.aiot.home.dto.LoginResp;
import com.aiot.home.dto.RegisterReq;
import com.aiot.home.dto.UserUpdateReq;
import com.aiot.home.dto.UserProfileResp;

public interface UserService {
    LoginResp login(LoginReq req);
    void register(RegisterReq req);

    /**
     * 查询当前登录用户资料（不含密码）
     */
    UserProfileResp getProfile(String userId);

    /**
     * 修改密码（校验原密码 + 新密码强度）
     */
    void changePassword(String userId, ChangePasswordReq req);

    /**
     * 更新用户资料（昵称/手机号，手机号需唯一）
     */
    void updateProfile(String userId, UserUpdateReq req);

    /**
     * 注销用户（软删除，保留审计）
     */
    void deactivate(String userId);
}
