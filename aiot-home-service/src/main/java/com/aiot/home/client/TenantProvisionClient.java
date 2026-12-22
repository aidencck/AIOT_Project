package com.aiot.home.client;

import com.aiot.common.api.Result;
import com.aiot.common.api.ResultCode;
import com.aiot.common.dto.tenant.TenantProvisionReq;
import com.aiot.common.dto.tenant.TenantProvisionResp;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.http.CrossServiceHttpExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * 租户开通内部客户端（Implements [T3/P2]）。
 *
 * <p>home-service 无法直访租户主数据（tenant 位于 aiot_cloud 库），注册流程经此客户端
 * 调用 device-service 内部接口完成「加入已有租户 / 新建个人租户 + 写入成员关系」，
 * 返回用户所属租户 ID 以写入 {@code user_info.tenant_id}。</p>
 */
@Slf4j
@Component
public class TenantProvisionClient {

    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private final CrossServiceHttpExecutor crossServiceHttpExecutor;
    private final WebClient.Builder webClientBuilder;

    @Value("${aiot.device-service.base-url:lb://aiot-device-service}")
    private String deviceServiceBaseUrl;

    @Value("${aiot.internal.token:}")
    private String internalToken;

    public TenantProvisionClient(CrossServiceHttpExecutor crossServiceHttpExecutor,
                                 WebClient.Builder webClientBuilder) {
        this.crossServiceHttpExecutor = crossServiceHttpExecutor;
        this.webClientBuilder = webClientBuilder;
    }

    /**
     * 开通用户所属租户。
     *
     * @param userId   用户 ID
     * @param nickname 昵称（个人租户命名）
     * @param tenantId 目标租户 ID；为空表示新建个人租户
     * @return 用户所属租户 ID
     */
    public String provision(String userId, String nickname, String tenantId) {
        if (!StringUtils.hasText(internalToken)) {
            throw new BusinessException(ResultCode.FAILED, "缺少内部通信令牌，无法开通租户");
        }
        if (!StringUtils.hasText(deviceServiceBaseUrl)) {
            throw new BusinessException(ResultCode.FAILED, "设备服务地址未配置");
        }
        TenantProvisionReq req = new TenantProvisionReq();
        req.setUserId(userId);
        req.setNickname(nickname);
        req.setTenantId(tenantId);
        String baseUrl = deviceServiceBaseUrl;

        Result<TenantProvisionResp> result = crossServiceHttpExecutor.execute(
                "home-tenant-provision",
                () -> webClientBuilder
                        .clone()
                        .baseUrl(baseUrl)
                        .defaultHeader(INTERNAL_TOKEN_HEADER, internalToken)
                        .build()
                        .post()
                        .uri("/api/v1/internal/tenants/provision")
                        .bodyValue(req)
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<Result<TenantProvisionResp>>() {
                        })
        );
        if (result == null || result.getCode() == null
                || !ResultCode.SUCCESS.getCode().equals(result.getCode())
                || result.getData() == null
                || !StringUtils.hasText(result.getData().getTenantId())) {
            throw new BusinessException(ResultCode.FAILED, "租户开通失败");
        }
        return result.getData().getTenantId();
    }
}
