package com.aiot.device.mapper;

import com.aiot.device.entity.DeviceTelemetry;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface DeviceTelemetryMapper extends BaseMapper<DeviceTelemetry> {

    @Select("SELECT * FROM device_telemetry WHERE event_id = #{eventId} AND is_deleted = 0 LIMIT 1")
    DeviceTelemetry selectByEventId(@Param("eventId") String eventId);

    @Select("""
        SELECT * FROM device_telemetry
        WHERE device_id = #{deviceId} AND is_deleted = 0
          AND (#{from} IS NULL OR event_time >= #{from})
          AND (#{to} IS NULL OR event_time <= #{to})
        ORDER BY event_time DESC
        LIMIT #{limit}
        """)
    List<DeviceTelemetry> selectByDeviceAndTimeRange(@Param("deviceId") String deviceId,
                                                     @Param("from") LocalDateTime from,
                                                     @Param("to") LocalDateTime to,
                                                     @Param("limit") int limit);
}
