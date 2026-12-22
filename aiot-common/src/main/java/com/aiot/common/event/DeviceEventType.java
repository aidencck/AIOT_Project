package com.aiot.common.event;

public enum DeviceEventType {
    DEVICE_ONLINE,
    DEVICE_OFFLINE,
    DEVICE_DELETED,
    DEVICE_PROVISION_SUCCEEDED,
    DEVICE_PROVISION_REJECTED,
    DEVICE_PROVISION_FAILED,
    SHADOW_DESIRED_UPDATED,
    SHADOW_REPORTED_UPDATED,
    /** Implements [AC-5.2]：desired 与 reported 存在 Delta 时产生的下行指令事件，用于异步下发给真实物理设备。 */
    SHADOW_COMMAND_DISPATCH,
    /** Implements [D1/W2.2]：云端指令下行事件（desired 变更或显式控制指令），由设备执行后回执 COMMAND_ACK。 */
    COMMAND_DISPATCH,
    /** Implements [D1/W2.2]：设备执行指令后的回执事件，用于更新指令状态并回写影子 reported（收敛 delta=0）。 */
    COMMAND_ACK,
    /** Implements [D5/W2.3]：物模型属性上报（遥测）事件，独立于设备状态事件流 `aiot:stream:telemetry` 落库。 */
    TELEMETRY_PROPERTY_REPORT
}
