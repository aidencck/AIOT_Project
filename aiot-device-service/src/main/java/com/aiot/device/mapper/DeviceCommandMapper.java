package com.aiot.device.mapper;

import com.aiot.device.entity.DeviceCommand;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface DeviceCommandMapper extends BaseMapper<DeviceCommand> {

    @Select("SELECT * FROM device_command WHERE command_id = #{commandId} AND is_deleted = 0 LIMIT 1")
    DeviceCommand selectByCommandId(@Param("commandId") String commandId);

    @Update("""
            UPDATE device_command
            SET status = 'TIMEOUT', updated_at = NOW()
            WHERE is_deleted = 0
              AND status IN ('PENDING', 'SENT')
              AND created_at < #{deadline}
            """)
    int markTimeoutBefore(@Param("deadline") LocalDateTime deadline);

    /**
     * Implements [T1]：下行桥接成功后回填 MQTT/EMQX 侧下行消息 ID。
     * 以 command_id（幂等键）为唯一条件，命中即更新 message_id。
     */
    @Update("""
            UPDATE device_command
            SET message_id = #{messageId}, updated_at = NOW()
            WHERE command_id = #{commandId}
              AND is_deleted = 0
            """)
    int updateMessageIdByCommandId(@Param("commandId") String commandId, @Param("messageId") String messageId);
}
