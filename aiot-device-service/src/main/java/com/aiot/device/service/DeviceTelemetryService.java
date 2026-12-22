package com.aiot.device.service;

import com.aiot.common.event.DeviceEvent;
import com.aiot.device.dto.DeviceTelemetryResp;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Implements [D5/W2.3] 遥测持久化服务：物模型属性上报落库与查询。
 */
public interface DeviceTelemetryService {

    /** 幂等持久化遥测事件（按 event_id 去重）。返回 true=新写入；false=重复跳过。 */
    boolean persist(DeviceEvent event);

    /** 按设备+时间范围查询遥测（倒序）。 */
    List<DeviceTelemetryResp> query(String deviceId, LocalDateTime from, LocalDateTime to, Integer limit);
}
