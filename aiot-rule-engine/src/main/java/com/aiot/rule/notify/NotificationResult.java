package com.aiot.rule.notify;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 通知投递结果。Implements [AC-Notify]：记录通道、成功与否、实际尝试次数与失败原因，供审计留存。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResult {

    private String channel;
    private boolean success;
    /** 实际尝试次数（含首次），失败重试后为最终调用次数。 */
    private int attempts;
    private String errorMessage;

    public static NotificationResult success(String channel, int attempts) {
        return NotificationResult.builder()
                .channel(channel)
                .success(true)
                .attempts(attempts)
                .build();
    }

    public static NotificationResult failure(String channel, int attempts, String errorMessage) {
        return NotificationResult.builder()
                .channel(channel)
                .success(false)
                .attempts(attempts)
                .errorMessage(errorMessage)
                .build();
    }
}
