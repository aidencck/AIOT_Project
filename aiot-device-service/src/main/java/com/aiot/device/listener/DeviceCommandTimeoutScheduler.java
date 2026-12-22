package com.aiot.device.listener;

import com.aiot.device.service.DeviceCommandService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Implements [D1/W2.2] 指令超时可观测：周期扫描 PENDING/SENT 且超过 timeout-ms 未回执的指令，置为 TIMEOUT。
 */
@Component
public class DeviceCommandTimeoutScheduler {

    private final DeviceCommandService deviceCommandService;
    private final long timeoutMs;

    public DeviceCommandTimeoutScheduler(
            DeviceCommandService deviceCommandService,
            @Value("${aiot.device.command.timeout-ms:60000}") long timeoutMs) {
        this.deviceCommandService = deviceCommandService;
        this.timeoutMs = timeoutMs;
    }

    @Scheduled(fixedDelayString = "${aiot.device.command.timeout-scan-ms:60000}")
    public void scanTimeouts() {
        deviceCommandService.markTimeouts(timeoutMs);
    }
}
