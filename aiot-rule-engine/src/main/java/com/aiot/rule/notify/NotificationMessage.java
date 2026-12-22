package com.aiot.rule.notify;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 通知消息载荷。Implements [AC-Notify]：携带规则/事件溯源字段，保证通知链路可追踪。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationMessage {

    /** 目标通道类型；为空时由 dispatcher 采用默认通道。 */
    private String channel;
    private String title;
    private String content;
    private String ruleId;
    private String eventId;
    private String deviceId;
    private String traceId;

    public NotificationMessage withChannel(String channelType) {
        return NotificationMessage.builder()
                .channel(channelType)
                .title(title)
                .content(content)
                .ruleId(ruleId)
                .eventId(eventId)
                .deviceId(deviceId)
                .traceId(traceId)
                .build();
    }
}
