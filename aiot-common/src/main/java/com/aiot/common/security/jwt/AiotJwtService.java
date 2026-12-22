package com.aiot.common.security.jwt;

import io.jsonwebtoken.Claims;

/**
 * Unified JWT issuing + verification service.
 */
public interface AiotJwtService {

    /**
     * Issues a user JWT token with subject=userId and claims "global_user_id" / "phone".
     * Must include JTI to satisfy gateway default validation.
     *
     * <p>默认委托 4 参重载，tenantId=null（不带 tenant claim），保持既有调用兼容。</p>
     */
    default String issueUserToken(String userId, String globalUserId, String phone) {
        return issueUserToken(userId, globalUserId, phone, null);
    }

    /**
     * Issues a user JWT token with tenant claim.
     * Implements [D4/W2.4]：tenantId 非空时增加 claim "tenant_id"；为空则不加该 claim。
     */
    String issueUserToken(String userId, String globalUserId, String phone, String tenantId);

    /**
     * Parses and validates a token; returns claims if valid.
     *
     * Throws BusinessException(ResultCode.UNAUTHORIZED) on invalid/expired token.
     */
    Claims verify(String token);
}
