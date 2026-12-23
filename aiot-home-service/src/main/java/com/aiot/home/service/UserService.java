package com.aiot.home.service;

import com.aiot.home.dto.ChangePasswordReq;
import com.aiot.home.dto.LoginReq;
import com.aiot.home.dto.LoginResp;
import com.aiot.home.dto.RegisterReq;
import com.aiot.home.dto.UserUpdateReq;
import com.aiot.home.dto.UserProfileResp;
import com.aiot.home.dto.UserDataExportResp;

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

    /**
     * Implements [P0-D] DSAR 删除闭环（数据主体删除请求）：立即匿名化 PII + 标记删除（is_deleted=1）+ 保留审计。
     *
     * <p>仅允许操作「本人」数据：{@code operatorUserId} 必须等于 {@code userId}，否则抛 FORBIDDEN（越权）。
     * 删除为不可逆匿名化（覆写 phone/password/nickname），区别于 {@link #deactivate(String)} 的仅置软删标志。</p>
     *
     * @param userId         数据主体（目标用户）ID
     * @param operatorUserId 发起请求的当前登录用户 ID（用于归属二次校验）
     */
    void dsarDelete(String userId, String operatorUserId);

    /**
     * Implements [P0-D] 数据可携带导出：返回数据主体 PII 结构化视图（凭据字段脱敏、不含密码）。
     *
     * <p>仅允许导出「本人」数据：{@code operatorUserId} 必须等于 {@code userId}，否则抛 FORBIDDEN（越权）。</p>
     *
     * @param userId         数据主体（目标用户）ID
     * @param operatorUserId 发起请求的当前登录用户 ID（用于归属二次校验）
     * @return 结构化 PII 导出（手机号脱敏）
     */
    UserDataExportResp exportUserData(String userId, String operatorUserId);
}
