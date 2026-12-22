package com.aiot.device.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.dto.device.DeviceStatusSummaryResp;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.DeviceSecretCodec;
import com.aiot.device.dto.DevicePageReq;
import com.aiot.device.dto.DevicePageResp;
import com.aiot.device.dto.DeviceReq;
import com.aiot.device.dto.DeviceResp;
import com.aiot.device.dto.DeviceUpdateReq;
import com.aiot.device.dto.PageResp;
import com.aiot.device.entity.Device;
import com.aiot.device.entity.DeviceCredential;
import com.aiot.device.entity.Product;
import com.aiot.device.repository.DeviceCredentialRepository;
import com.aiot.device.repository.DeviceRepository;
import com.aiot.device.repository.ProductRepository;
import com.aiot.device.model.DeviceStatus;
import com.aiot.device.security.HomePermissionService;
import com.aiot.device.service.DeviceService;
import com.aiot.device.support.DeviceIdentityResolver;
import com.aiot.common.dto.home.HomeRoomRelationCheckResp;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class DeviceServiceImpl implements DeviceService {

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private DeviceCredentialRepository credentialRepository;

    @Autowired
    private HomePermissionService homePermissionService;

    @Autowired
    private DeviceIdentityResolver deviceIdentityResolver;

    @Autowired
    private DeviceSecretCodec deviceSecretCodec;

    @Autowired
    private RedisUtils redisUtils;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${aiot.events.device-status-stream:aiot:stream:device-event}")
    private String deviceEventStream;

    private static final List<String> SHADOW_KEY_NAMESPACES = List.of(
            "shadow:reported", "shadow:desired", "shadow:meta", "shadow:version");

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DeviceResp createDevice(DeviceReq req) {
        Product product = resolveProduct(req.getProductKey());
        String roomId = normalizeOptionalId(req.getRoomId());
        String gatewayId = normalizeOptionalId(req.getGatewayId());
        String normalizedDeviceSn = normalizeOptionalId(req.getDeviceSn());
        String normalizedDeviceName = resolveDeviceName(req.getDeviceName(), normalizedDeviceSn);

        validateHomeRoomRelation(req.getHomeId(), roomId);
        validateGatewayBinding(product, req.getHomeId(), gatewayId, null);
        Device existed = findSingleDevice(req.getProductKey(), normalizedDeviceSn, normalizedDeviceName);
        if (existed != null) {
            return handleExistingDeviceOnCreate(existed, req, roomId, gatewayId);
        }

        Device device = new Device();
        String generatedId = IdWorker.getIdStr();
        device.setId(generatedId);
        device.setGlobalDeviceId(resolveGlobalDeviceId(req.getGlobalDeviceId(), generatedId));
        device.setDeviceName(normalizedDeviceName);
        device.setProductKey(req.getProductKey());
        device.setDeviceSn(normalizedDeviceSn);
        device.setAuthIdentity(resolveAuthIdentity(req.getAuthIdentity(),
                normalizedDeviceSn,
                device.getGlobalDeviceId(),
                generatedId));
        device.setStatus(0); // 未激活
        device.setHomeId(req.getHomeId());
        device.setRoomId(roomId);
        device.setGatewayId(gatewayId);
        device.setFirmwareVersion(req.getFirmwareVersion());
        device.setLastHeartbeatTime(LocalDateTime.now());
        deviceRepository.insert(device);

        // 4. Create Credential (一机一密)
        DeviceCredential credential = new DeviceCredential();
        credential.setDeviceId(device.getId());
        credential.setAuthType(1); // 1-一机一密
        String deviceSecret = UUID.randomUUID().toString().replace("-", "");
        // Implements [AC-4.2]：密文落库 + SHA-256 指纹，明文仅在本次响应返回一次
        credential.setDeviceSecret(deviceSecretCodec.protect(deviceSecret));
        credential.setDeviceSecretHash(deviceSecretCodec.fingerprint(deviceSecret));
        credentialRepository.insert(credential);

        DeviceResp resp = convertToResp(device);
        resp.setDeviceSecret(deviceSecret);
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DeviceResp claimUnboundDevice(DeviceReq req) {
        Product product = resolveProduct(req.getProductKey());
        String roomId = normalizeOptionalId(req.getRoomId());
        String gatewayId = normalizeOptionalId(req.getGatewayId());
        String normalizedDeviceSn = normalizeOptionalId(req.getDeviceSn());
        String normalizedDeviceName = resolveDeviceName(req.getDeviceName(), normalizedDeviceSn);
        validateHomeRoomRelation(req.getHomeId(), roomId);
        validateGatewayBinding(product, req.getHomeId(), gatewayId, null);

        Device existed = findSingleDevice(req.getProductKey(), normalizedDeviceSn, normalizedDeviceName);
        if (existed == null || StringUtils.hasText(existed.getHomeId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "设备不可再次认领");
        }
        return claimExistingDevice(existed, req, roomId, gatewayId);
    }

    @Override
    public DeviceResp getDeviceById(String deviceId) {
        return convertToResp(requireDevice(deviceId));
    }

    @Override
    public DeviceStatusSummaryResp getStatusSummary() {
        return deviceRepository.selectStatusSummary();
    }

    @Override
    public List<DeviceResp> listDevicesByHomeId(String homeId) {
        LambdaQueryWrapper<Device> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Device::getHomeId, homeId);
        List<Device> devices = deviceRepository.selectList(wrapper);
        return devices.stream().map(this::convertToResp).collect(Collectors.toList());
    }

    @Override
    public DevicePageResp pageDevices(DevicePageReq req) {
        int pageNo = req.getPageNo() == null || req.getPageNo() < 1 ? 1 : req.getPageNo();
        int pageSize = req.getPageSize() == null || req.getPageSize() < 1 ? 20 : req.getPageSize();
        pageSize = Math.min(pageSize, 200);

        Page<Device> page = new Page<>(pageNo, pageSize);
        LambdaQueryWrapper<Device> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(req.getHomeId()), Device::getHomeId, req.getHomeId())
                .eq(StringUtils.hasText(req.getProductKey()), Device::getProductKey, req.getProductKey())
                .eq(req.getStatus() != null, Device::getStatus, req.getStatus())
                .orderByDesc(Device::getCreateTime);

        IPage<Device> devicePage = deviceRepository.selectPage(page, wrapper);
        return DevicePageResp.from(PageResp.from(devicePage.convert(this::convertToResp)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDevice(String deviceId, DeviceUpdateReq req) {
        Device device = requireDevice(deviceId);
        Product product = resolveProduct(device.getProductKey());

        if (StringUtils.hasText(req.getDeviceName())) {
            // Implements [AC-2.2]：重命名时校验同产品下 deviceName 唯一
            ensureDeviceNameUnique(device.getProductKey(), req.getDeviceName(), device.getId());
            device.setDeviceName(req.getDeviceName());
        }
        if (req.getGlobalDeviceId() != null) {
            device.setGlobalDeviceId(resolveGlobalDeviceId(req.getGlobalDeviceId(), device.getId()));
        }
        if (req.getDeviceSn() != null) {
            device.setDeviceSn(normalizeOptionalId(req.getDeviceSn()));
        }
        if (req.getAuthIdentity() != null) {
            device.setAuthIdentity(resolveAuthIdentity(req.getAuthIdentity(),
                    device.getDeviceSn(),
                    resolveGlobalDeviceId(device),
                    device.getId()));
        }
        if (req.getRoomId() != null) {
            String roomId = normalizeOptionalId(req.getRoomId());
            validateHomeRoomRelation(device.getHomeId(), roomId);
            device.setRoomId(roomId);
        }
        if (req.getGatewayId() != null) {
            String gatewayId = normalizeOptionalId(req.getGatewayId());
            validateGatewayBinding(product, device.getHomeId(), gatewayId, device.getId());
            device.setGatewayId(gatewayId);
        }
        if (req.getFirmwareVersion() != null) {
            device.setFirmwareVersion(req.getFirmwareVersion());
        }

        deviceRepository.updateById(device);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDevice(String deviceId) {
        Device device = findDevice(deviceId);
        if (device == null) {
            return;
        }

        // Implements [AC-2.3]：删除网关设备时，先将其名下所有子设备解绑（清空 gatewayId），随后删除网关自身。
        // 采用「解绑」而非「级联删除」——最小破坏语义：子设备本体仍在场，其家庭/房间归属保持不变，仅解除与网关的拓扑绑定。
        LambdaUpdateWrapper<Device> unbindSubDevices = new LambdaUpdateWrapper<>();
        unbindSubDevices.eq(Device::getGatewayId, device.getId())
                .set(Device::getGatewayId, null);
        int unboundSubDevices = deviceRepository.update(null, unbindSubDevices);
        if (unboundSubDevices > 0) {
            log.info("Compensation audit: unbind sub-devices done, gatewayId={}, affectedDevices={}",
                    device.getId(), unboundSubDevices);
        }

        deviceRepository.deleteById(device.getId());

        // Implements [AC-2.3]：仅清理被删网关自身的 DeviceCredential。
        // 被解绑的子设备仍在册（保留本体与归属），其凭证必须保留，否则子设备将失能、无法再认证——故不删除子设备凭证。
        LambdaQueryWrapper<DeviceCredential> cw = new LambdaQueryWrapper<>();
        cw.eq(DeviceCredential::getDeviceId, device.getId());
        credentialRepository.delete(cw);

        // 级联清理放到事务提交后执行：避免删除事务回滚时已清掉影子/规则引用造成数据丢失
        String canonicalDeviceId = deviceIdentityResolver.resolveGlobalDeviceId(device);
        Runnable cascade = () -> {
            cleanShadowKeys(canonicalDeviceId);
            if (StringUtils.hasText(device.getId()) && !device.getId().equals(canonicalDeviceId)) {
                cleanShadowKeys(device.getId());
            }
            publishDeviceDeletedEvent(device, canonicalDeviceId);
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cascade.run();
                }
            });
        } else {
            cascade.run();
        }
    }

    private void cleanShadowKeys(String shadowDeviceId) {
        if (redisUtils == null || !StringUtils.hasText(shadowDeviceId)) {
            return;
        }
        for (String namespace : SHADOW_KEY_NAMESPACES) {
            try {
                // Implements [R6] 与 DeviceShadowServiceImpl 保持同一「全局 Key」口径，删除命中写入目标
                redisUtils.delete(redisUtils.buildGlobalKey("device", namespace, shadowDeviceId));
            } catch (Exception ex) {
                log.warn("清理设备影子键失败, namespace={}, shadowDeviceId={}", namespace, shadowDeviceId, ex);
            }
        }
    }

    private void publishDeviceDeletedEvent(Device device, String canonicalDeviceId) {
        if (redisUtils == null || objectMapper == null || !StringUtils.hasText(deviceEventStream)) {
            return;
        }
        Map<String, Object> detail = new HashMap<>();
        detail.put("deviceId", device.getId());
        detail.put("globalDeviceId", canonicalDeviceId);
        detail.put("homeId", device.getHomeId());
        DeviceEvent event = DeviceEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .eventType(DeviceEventType.DEVICE_DELETED)
                .deviceId(canonicalDeviceId)
                .timestamp(System.currentTimeMillis())
                .source("aiot-device-service")
                .traceId(MDC.get("traceId"))
                .version(1L)
                .payload(detail)
                .build();
        try {
            String payload = objectMapper.writeValueAsString(event);
            Map<String, String> fields = new HashMap<>();
            fields.put("eventId", event.getEventId());
            fields.put("eventType", event.getEventType().name());
            fields.put("deviceId", canonicalDeviceId);
            fields.put("payload", payload);
            redisUtils.addToStream(deviceEventStream, fields);
        } catch (Exception ex) {
            log.warn("发布设备删除事件失败, deviceId={}", device.getId(), ex);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDeviceStatus(String deviceId, Integer status) {
        Device device = requireDevice(deviceId);
        validateStatusTransition(device.getStatus(), status);
        device.setStatus(status);
        if (status != null && status == 1) {
            device.setLastHeartbeatTime(LocalDateTime.now());
        }
        deviceRepository.updateById(device);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void touchHeartbeat(String deviceId) {
        Device device = requireDevice(deviceId);
        device.setLastHeartbeatTime(LocalDateTime.now());
        deviceRepository.updateById(device);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbindDevicesByHomeId(String homeId) {
        LambdaQueryWrapper<Device> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Device::getHomeId, homeId);
        List<Device> devices = deviceRepository.selectList(wrapper);
        int affected = 0;
        for (Device device : devices) {
            LambdaUpdateWrapper<Device> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(Device::getId, device.getId())
                    .set(Device::getHomeId, null)
                    .set(Device::getRoomId, null)
                    .set(Device::getGatewayId, null);
            deviceRepository.update(null, updateWrapper);
            affected++;
        }
        log.info("Compensation audit: unbind home done, homeId={}, affectedDevices={}", homeId, affected);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbindDevicesByRoomId(String roomId) {
        LambdaQueryWrapper<Device> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Device::getRoomId, roomId);
        List<Device> devices = deviceRepository.selectList(wrapper);
        int affected = 0;
        for (Device device : devices) {
            LambdaUpdateWrapper<Device> updateWrapper = new LambdaUpdateWrapper<>();
            updateWrapper.eq(Device::getId, device.getId())
                    .set(Device::getRoomId, null);
            deviceRepository.update(null, updateWrapper);
            affected++;
        }
        log.info("Compensation audit: unbind room done, roomId={}, affectedDevices={}", roomId, affected);
    }

    private void validateStatusTransition(Integer from, Integer to) {
        DeviceStatus fromStatus = DeviceStatus.fromCode(from);
        DeviceStatus toStatus = DeviceStatus.fromCode(to);
        if (toStatus == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "非法设备状态");
        }
        if (!DeviceStatus.canTransition(fromStatus, toStatus)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED,
                    String.format("非法状态流转: %s(%d) -> %s(%d)，允许流转: 0->1, 1->2, 2->1",
                            fromStatus.getDesc(), fromStatus.getCode(), toStatus.getDesc(), toStatus.getCode()));
        }
    }

    private void validateHomeRoomRelation(String homeId, String roomId) {
        HomeRoomRelationCheckResp relation = homePermissionService.checkHomeRoomRelation(homeId, roomId);
        if (!Boolean.TRUE.equals(relation.getHomeExists())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "家庭不存在");
        }
        if (StringUtils.hasText(roomId) && !Boolean.TRUE.equals(relation.getRoomExists())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "房间不存在");
        }
        if (StringUtils.hasText(roomId) && !Boolean.TRUE.equals(relation.getRoomBelongsToHome())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "房间不属于当前家庭");
        }
    }

    /**
     * Implements [AC-2.2]：校验同一 productKey 下 deviceName 全局唯一，命中冲突即抛出可读错误。
     *
     * <p>设备主身份为 (productKey, deviceName)；新建/幂等创建由 {@code findSingleDevice} 保证，
     * 此处覆盖重命名（更新/认领）路径——排除自身后若仍存在同名设备则视为冲突。</p>
     *
     * @param productKey      产品标识
     * @param deviceName      待校验的设备名称
     * @param currentDeviceId 当前设备 id（排除自身）
     */
    private void ensureDeviceNameUnique(String productKey, String deviceName, String currentDeviceId) {
        if (!StringUtils.hasText(deviceName)) {
            return;
        }
        LambdaQueryWrapper<Device> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Device::getProductKey, productKey)
                .eq(Device::getDeviceName, deviceName);
        for (Device conflict : deviceRepository.selectList(wrapper)) {
            boolean sameDevice = StringUtils.hasText(currentDeviceId)
                    && currentDeviceId.equals(conflict.getId());
            if (!sameDevice) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED,
                        String.format("同一产品下设备名称已存在: productKey=%s, deviceName=%s", productKey, deviceName));
            }
        }
    }

    private Device findSingleDevice(String productKey, String deviceSn, String deviceName) {
        List<Device> existedDevices = findDevicesByPrimaryIdentity(productKey, deviceSn, deviceName);
        if (existedDevices.isEmpty()) {
            return null;
        }
        if (existedDevices.size() > 1) {
            throw new BusinessException(ResultCode.FAILED, "设备唯一性被破坏，请联系管理员修复");
        }
        return existedDevices.get(0);
    }

    private List<Device> findDevicesByPrimaryIdentity(String productKey, String deviceSn, String deviceName) {
        String normalizedDeviceSn = normalizeOptionalId(deviceSn);
        if (StringUtils.hasText(normalizedDeviceSn)) {
            LambdaQueryWrapper<Device> bySnWrapper = new LambdaQueryWrapper<>();
            bySnWrapper.eq(Device::getDeviceSn, normalizedDeviceSn);
            List<Device> devices = deviceRepository.selectList(bySnWrapper);
            if (!devices.isEmpty()) {
                Device first = devices.get(0);
                if (!productKey.equals(first.getProductKey())) {
                    throw new BusinessException(ResultCode.VALIDATE_FAILED, "设备产品与请求不匹配");
                }
                return devices;
            }
        }
        String normalizedDeviceName = resolveDeviceName(deviceName, normalizedDeviceSn);
        LambdaQueryWrapper<Device> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Device::getProductKey, productKey)
                .eq(Device::getDeviceName, normalizedDeviceName);
        return deviceRepository.selectList(wrapper);
    }

    private DeviceResp handleExistingDeviceOnCreate(Device existed, DeviceReq req, String roomId, String gatewayId) {
        if (req.getHomeId().equals(existed.getHomeId())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "设备已存在");
        }
        if (!StringUtils.hasText(existed.getHomeId())) {
            return claimExistingDevice(existed, req, roomId, gatewayId);
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "设备已绑定其他家庭，禁止重复认领");
    }

    private DeviceResp claimExistingDevice(Device existed, DeviceReq req, String roomId, String gatewayId) {
        String resolvedDeviceName = resolveDeviceName(req.getDeviceName(), req.getDeviceSn());
        if (req.getGlobalDeviceId() != null) {
            existed.setGlobalDeviceId(resolveGlobalDeviceId(req.getGlobalDeviceId(), existed.getId()));
        } else if (!StringUtils.hasText(existed.getGlobalDeviceId())) {
            existed.setGlobalDeviceId(existed.getId());
        }
        if ((req.getDeviceName() != null || !StringUtils.hasText(existed.getDeviceName()))
                && StringUtils.hasText(resolvedDeviceName)) {
            // Implements [AC-2.2]：认领/重命名时校验同产品下 deviceName 唯一
            ensureDeviceNameUnique(existed.getProductKey(), resolvedDeviceName, existed.getId());
            existed.setDeviceName(resolvedDeviceName);
        }
        existed.setHomeId(req.getHomeId());
        existed.setRoomId(roomId);
        existed.setGatewayId(gatewayId);
        if (req.getDeviceSn() != null) {
            existed.setDeviceSn(normalizeOptionalId(req.getDeviceSn()));
        }
        if (req.getAuthIdentity() != null) {
            existed.setAuthIdentity(resolveAuthIdentity(req.getAuthIdentity(),
                    existed.getDeviceSn(),
                    resolveGlobalDeviceId(existed),
                    existed.getId()));
        } else if (!StringUtils.hasText(existed.getAuthIdentity())) {
            existed.setAuthIdentity(resolveAuthIdentity(null,
                    existed.getDeviceSn(),
                    resolveGlobalDeviceId(existed),
                    existed.getId()));
        }
        if (StringUtils.hasText(req.getFirmwareVersion())) {
            existed.setFirmwareVersion(req.getFirmwareVersion());
        }
        deviceRepository.updateById(existed);

        DeviceCredential credential = loadCredential(existed.getId());
        DeviceResp resp = convertToResp(existed);
        // Implements [AC-4.2]：认领返回前解密还原为明文（仅此一次对外）
        resp.setDeviceSecret(deviceSecretCodec.reveal(credential.getDeviceSecret()));
        return resp;
    }

    private DeviceCredential loadCredential(String deviceId) {
        LambdaQueryWrapper<DeviceCredential> cw = new LambdaQueryWrapper<>();
        cw.eq(DeviceCredential::getDeviceId, deviceId);
        DeviceCredential credential = credentialRepository.selectOne(cw);
        if (credential == null) {
            throw new BusinessException(ResultCode.FAILED, "设备凭证不存在，请联系管理员处理");
        }
        return credential;
    }

    private void validateGatewayBinding(Product product, String homeId, String gatewayId, String currentDeviceId) {
        if (product.getNodeType() == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "产品节点类型缺失");
        }
        if (product.getNodeType() != 3) {
            if (StringUtils.hasText(gatewayId)) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED, "仅子设备允许绑定网关");
            }
            return;
        }
        if (!StringUtils.hasText(gatewayId)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "子设备必须绑定网关");
        }
        if (!StringUtils.hasText(homeId)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "子设备必须归属家庭");
        }
        Device gateway = findDevice(gatewayId);
        if (gateway == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "网关设备不存在");
        }
        if (StringUtils.hasText(currentDeviceId) && currentDeviceId.equals(gateway.getId())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "设备不能绑定自己作为网关");
        }
        if (!homeId.equals(gateway.getHomeId())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "网关设备不属于当前家庭");
        }
        Product gatewayProduct = resolveProduct(gateway.getProductKey());
        if (gatewayProduct.getNodeType() == null || gatewayProduct.getNodeType() != 2) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "关联的设备不是网关");
        }
    }

    private Product resolveProduct(String productKey) {
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Product::getProductKey, productKey);
        Product product = productRepository.selectOne(wrapper);
        if (product == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "产品不存在");
        }
        return product;
    }

    private String normalizeOptionalId(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    private String resolveDeviceName(String deviceName, String deviceSn) {
        if (StringUtils.hasText(deviceName)) {
            return deviceName;
        }
        return normalizeOptionalId(deviceSn);
    }

    private String resolveGlobalDeviceId(String globalDeviceId, String fallbackDeviceId) {
        return StringUtils.hasText(globalDeviceId) ? globalDeviceId : fallbackDeviceId;
    }

    private String resolveAuthIdentity(String authIdentity,
                                       String deviceSn,
                                       String globalDeviceId,
                                       String fallbackDeviceId) {
        return deviceIdentityResolver.resolveAuthIdentity(authIdentity, deviceSn, globalDeviceId, fallbackDeviceId);
    }

    private Device findDevice(String deviceIdentity) {
        return deviceIdentityResolver.findByIdentity(deviceIdentity);
    }

    private Device requireDevice(String deviceIdentity) {
        return deviceIdentityResolver.requireByIdentity(deviceIdentity, "设备不存在");
    }

    private DeviceResp convertToResp(Device device) {
        DeviceResp resp = new DeviceResp();
        resp.setId(device.getId());
        resp.setGlobalDeviceId(resolveGlobalDeviceId(device));
        resp.setDeviceName(device.getDeviceName());
        resp.setProductKey(device.getProductKey());
        resp.setDeviceSn(device.getDeviceSn());
        resp.setAuthIdentity(deviceIdentityResolver.resolveAuthIdentity(device));
        resp.setStatus(device.getStatus());
        resp.setHomeId(device.getHomeId());
        resp.setRoomId(device.getRoomId());
        resp.setGatewayId(device.getGatewayId());
        resp.setFirmwareVersion(device.getFirmwareVersion());
        resp.setLastHeartbeatTime(device.getLastHeartbeatTime());
        return resp;
    }

    private String resolveGlobalDeviceId(Device device) {
        return deviceIdentityResolver.resolveGlobalDeviceId(device);
    }
}
