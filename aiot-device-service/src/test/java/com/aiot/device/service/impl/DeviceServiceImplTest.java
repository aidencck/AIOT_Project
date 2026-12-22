package com.aiot.device.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.dto.home.HomeRoomRelationCheckResp;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.DeviceSecretCodec;
import com.aiot.device.dto.DevicePageReq;
import com.aiot.device.dto.DevicePageResp;
import com.aiot.device.dto.DeviceReq;
import com.aiot.device.dto.DeviceResp;
import com.aiot.device.dto.DeviceUpdateReq;
import com.aiot.device.entity.Device;
import com.aiot.device.entity.DeviceCredential;
import com.aiot.device.entity.Product;
import com.aiot.device.repository.DeviceCredentialRepository;
import com.aiot.device.repository.DeviceRepository;
import com.aiot.device.repository.ProductRepository;
import com.aiot.device.security.HomePermissionService;
import com.aiot.device.support.DeviceIdentityResolver;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeviceServiceImplTest {

    private DeviceRepository deviceRepository;
    private ProductRepository productRepository;
    private DeviceCredentialRepository credentialRepository;
    private HomePermissionService homePermissionService;
    private RedisUtils redisUtils;
    private DeviceServiceImpl deviceService;

    @BeforeEach
    void setUp() {
        // 纯 mock 单测无 Spring/MyBatis 上下文，需手动初始化 MyBatis-Plus 表元数据与 lambda 缓存，
        // 否则 LambdaUpdateWrapper.set(...) 立即解析列名时会抛 "can not find lambda cache for this entity"。
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Device.class);
        TableInfoHelper.initTableInfo(assistant, DeviceCredential.class);

        deviceRepository = mock(DeviceRepository.class);
        productRepository = mock(ProductRepository.class);
        credentialRepository = mock(DeviceCredentialRepository.class);
        homePermissionService = mock(HomePermissionService.class);
        redisUtils = mock(RedisUtils.class);
        when(redisUtils.buildKey(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> "aiot:" + inv.getArgument(0) + ":" + inv.getArgument(1) + ":" + inv.getArgument(2));
        when(redisUtils.buildGlobalKey(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> "aiot:" + inv.getArgument(0) + ":" + inv.getArgument(1) + ":" + inv.getArgument(2));

        deviceService = new DeviceServiceImpl();
        ReflectionTestUtils.setField(deviceService, "deviceRepository", deviceRepository);
        ReflectionTestUtils.setField(deviceService, "productRepository", productRepository);
        ReflectionTestUtils.setField(deviceService, "credentialRepository", credentialRepository);
        ReflectionTestUtils.setField(deviceService, "homePermissionService", homePermissionService);
        ReflectionTestUtils.setField(deviceService, "deviceIdentityResolver", new DeviceIdentityResolver(deviceRepository));
        ReflectionTestUtils.setField(deviceService, "deviceSecretCodec", new DeviceSecretCodec(""));
        ReflectionTestUtils.setField(deviceService, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(deviceService, "objectMapper", new ObjectMapper());
        ReflectionTestUtils.setField(deviceService, "deviceEventStream", "aiot:stream:device-event");
    }

    @Test
    void createDevice_shouldRejectGatewayFromAnotherHome() {
        DeviceReq req = new DeviceReq();
        req.setDeviceName("sensor-1");
        req.setProductKey("pk-sub");
        req.setHomeId("home-1");
        req.setGatewayId("gw-1");

        when(productRepository.selectOne(any()))
                .thenReturn(product("pk-sub", 3))
                .thenReturn(product("pk-gw", 2));
        when(deviceRepository.selectList(any())).thenReturn(List.of());
        when(homePermissionService.checkHomeRoomRelation("home-1", null)).thenReturn(validRelation());

        Device gateway = new Device();
        gateway.setId("gw-1");
        gateway.setProductKey("pk-gw");
        gateway.setHomeId("home-2");
        when(deviceRepository.selectByIdentity("gw-1")).thenReturn(gateway);

        BusinessException ex = assertThrows(BusinessException.class, () -> deviceService.createDevice(req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        assertEquals("网关设备不属于当前家庭", ex.getMessage());
        verify(deviceRepository, never()).insert(any(Device.class));
    }

    @Test
    void createDevice_shouldRejectDuplicateDeviceInSameHome() {
        DeviceReq req = new DeviceReq();
        req.setDeviceName("sensor-1");
        req.setProductKey("pk-1");
        req.setHomeId("home-1");

        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));
        when(homePermissionService.checkHomeRoomRelation("home-1", null)).thenReturn(validRelation());

        Device existed = new Device();
        existed.setId("dev-1");
        existed.setHomeId("home-1");
        when(deviceRepository.selectList(any())).thenReturn(List.of(existed));

        BusinessException ex = assertThrows(BusinessException.class, () -> deviceService.createDevice(req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        assertEquals("设备已存在", ex.getMessage());
    }

    @Test
    void createDevice_shouldClaimUnboundDevice() {
        DeviceReq req = new DeviceReq();
        req.setDeviceName("sensor-1");
        req.setProductKey("pk-1");
        req.setHomeId("home-9");

        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));
        when(homePermissionService.checkHomeRoomRelation("home-9", null)).thenReturn(validRelation());

        Device existed = new Device();
        existed.setId("dev-1");
        existed.setGlobalDeviceId("gdev-1");
        existed.setProductKey("pk-1");
        existed.setDeviceName("sensor-1");
        existed.setHomeId(null);
        when(deviceRepository.selectList(any())).thenReturn(List.of(existed));

        DeviceCredential credential = new DeviceCredential();
        credential.setDeviceId("dev-1");
        credential.setDeviceSecret("secret-1");
        when(credentialRepository.selectOne(any())).thenReturn(credential);

        DeviceResp resp = deviceService.createDevice(req);

        assertEquals("dev-1", resp.getId());
        assertEquals("gdev-1", resp.getGlobalDeviceId());
        assertEquals("gdev-1", resp.getAuthIdentity());
        assertEquals("home-9", resp.getHomeId());
        assertEquals("secret-1", resp.getDeviceSecret());
        verify(deviceRepository, never()).insert(any(Device.class));
        verify(deviceRepository).updateById(existed);
    }

    @Test
    void createDevice_shouldPersistProvidedCompatibilityFields() {
        DeviceReq req = new DeviceReq();
        req.setDeviceName("sensor-2");
        req.setProductKey("pk-1");
        req.setHomeId("home-1");
        req.setGlobalDeviceId("gdev-2");
        req.setDeviceSn("sn-2");
        req.setAuthIdentity("auth-2");

        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));
        when(homePermissionService.checkHomeRoomRelation("home-1", null)).thenReturn(validRelation());
        when(deviceRepository.selectList(any())).thenReturn(List.of());
        doAnswer(invocation -> 1).when(deviceRepository).insert(any(Device.class));

        DeviceResp resp = deviceService.createDevice(req);

        ArgumentCaptor<Device> captor = ArgumentCaptor.forClass(Device.class);
        verify(deviceRepository).insert(captor.capture());
        Device inserted = captor.getValue();
        assertEquals("gdev-2", inserted.getGlobalDeviceId());
        assertEquals("sn-2", inserted.getDeviceSn());
        assertEquals("auth-2", inserted.getAuthIdentity());
        assertEquals("gdev-2", resp.getGlobalDeviceId());
        assertEquals("sn-2", resp.getDeviceSn());
        assertEquals("auth-2", resp.getAuthIdentity());
    }

    @Test
    void createDevice_shouldFallbackDeviceNameToDeviceSn() {
        DeviceReq req = new DeviceReq();
        req.setProductKey("pk-1");
        req.setHomeId("home-1");
        req.setDeviceSn("sn-only");

        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));
        when(homePermissionService.checkHomeRoomRelation("home-1", null)).thenReturn(validRelation());
        when(deviceRepository.selectList(any())).thenReturn(List.of());
        doAnswer(invocation -> 1).when(deviceRepository).insert(any(Device.class));

        deviceService.createDevice(req);

        ArgumentCaptor<Device> captor = ArgumentCaptor.forClass(Device.class);
        verify(deviceRepository).insert(captor.capture());
        assertEquals("sn-only", captor.getValue().getDeviceName());
        assertEquals("sn-only", captor.getValue().getDeviceSn());
    }

    @Test
    void pageDevices_shouldReturnUnifiedPageResponse() {
        DevicePageReq req = new DevicePageReq();
        req.setHomeId("home-1");
        req.setPageNo(2);
        req.setPageSize(5);

        Device device = new Device();
        device.setId("dev-1");
        device.setHomeId("home-1");
        device.setDeviceName("sensor-1");
        device.setProductKey("pk-1");

        Page<Device> devicePage = new Page<>(2, 5);
        devicePage.setTotal(11);
        devicePage.setRecords(List.of(device));
        when(deviceRepository.selectPage(any(), any())).thenReturn(devicePage);

        DevicePageResp resp = deviceService.pageDevices(req);

        assertEquals(11L, resp.getTotal());
        assertEquals(2, resp.getPageNo());
        assertEquals(5, resp.getPageSize());
        assertEquals(1, resp.getRecords().size());
        assertEquals("dev-1", resp.getRecords().get(0).getId());
    }

    @Test
    void updateDevice_shouldRejectRoomOutsideHome() {
        Device device = new Device();
        device.setId("dev-1");
        device.setProductKey("pk-1");
        device.setHomeId("home-1");
        when(deviceRepository.selectByIdentity("dev-1")).thenReturn(device);
        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));

        HomeRoomRelationCheckResp relation = new HomeRoomRelationCheckResp();
        relation.setHomeExists(true);
        relation.setRoomExists(true);
        relation.setRoomBelongsToHome(false);
        when(homePermissionService.checkHomeRoomRelation("home-1", "room-9")).thenReturn(relation);

        DeviceUpdateReq req = new DeviceUpdateReq();
        req.setRoomId("room-9");

        BusinessException ex = assertThrows(BusinessException.class, () -> deviceService.updateDevice("dev-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        assertEquals("房间不属于当前家庭", ex.getMessage());
    }

    @Test
    void updateDevice_shouldApplyProvidedCompatibilityFields() {
        Device device = new Device();
        device.setId("dev-2");
        device.setProductKey("pk-1");
        device.setHomeId("home-1");
        device.setGlobalDeviceId("legacy-global");
        device.setAuthIdentity("legacy-auth");
        when(deviceRepository.selectByIdentity("dev-2")).thenReturn(device);
        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));

        DeviceUpdateReq req = new DeviceUpdateReq();
        req.setGlobalDeviceId("gdev-2");
        req.setDeviceSn("sn-2");
        req.setAuthIdentity("auth-2");

        deviceService.updateDevice("dev-2", req);

        assertEquals("gdev-2", device.getGlobalDeviceId());
        assertEquals("sn-2", device.getDeviceSn());
        assertEquals("auth-2", device.getAuthIdentity());
        verify(deviceRepository).updateById(device);
    }

    @Test
    void updateDevice_shouldRejectDuplicateDeviceNameInSameProduct() {
        Device device = new Device();
        device.setId("dev-1");
        device.setProductKey("pk-1");
        device.setHomeId("home-1");
        device.setDeviceName("sensor-1");
        when(deviceRepository.selectByIdentity("dev-1")).thenReturn(device);
        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));

        Device conflict = new Device();
        conflict.setId("dev-2");
        conflict.setProductKey("pk-1");
        conflict.setDeviceName("sensor-2");
        when(deviceRepository.selectList(any())).thenReturn(List.of(conflict));

        DeviceUpdateReq req = new DeviceUpdateReq();
        req.setDeviceName("sensor-2");

        BusinessException ex = assertThrows(BusinessException.class, () -> deviceService.updateDevice("dev-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        assertTrue(ex.getMessage().contains("设备名称已存在"));
        verify(deviceRepository, never()).updateById(any(Device.class));
    }

    @Test
    void updateDevice_shouldAllowRenameToItsOwnName() {
        Device device = new Device();
        device.setId("dev-1");
        device.setProductKey("pk-1");
        device.setHomeId("home-1");
        device.setDeviceName("sensor-1");
        when(deviceRepository.selectByIdentity("dev-1")).thenReturn(device);
        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));
        when(deviceRepository.selectList(any())).thenReturn(List.of(device));

        DeviceUpdateReq req = new DeviceUpdateReq();
        req.setDeviceName("sensor-1");

        deviceService.updateDevice("dev-1", req);

        assertEquals("sensor-1", device.getDeviceName());
        verify(deviceRepository).updateById(device);
    }

    @Test
    void createDevice_shouldProtectAndFingerprintDeviceSecret() {
        DeviceSecretCodec codec = new DeviceSecretCodec("unit-test-device-secret-key-0123456789");
        ReflectionTestUtils.setField(deviceService, "deviceSecretCodec", codec);

        DeviceReq req = new DeviceReq();
        req.setDeviceName("sensor-3");
        req.setProductKey("pk-1");
        req.setHomeId("home-1");

        when(productRepository.selectOne(any())).thenReturn(product("pk-1", 1));
        when(homePermissionService.checkHomeRoomRelation("home-1", null)).thenReturn(validRelation());
        when(deviceRepository.selectList(any())).thenReturn(List.of());
        doAnswer(invocation -> 1).when(deviceRepository).insert(any(Device.class));

        DeviceResp resp = deviceService.createDevice(req);

        ArgumentCaptor<DeviceCredential> captor = ArgumentCaptor.forClass(DeviceCredential.class);
        verify(credentialRepository).insert(captor.capture());
        DeviceCredential stored = captor.getValue();
        assertTrue(stored.getDeviceSecret().startsWith(DeviceSecretCodec.PROTECTED_PREFIX));
        assertEquals(codec.fingerprint(resp.getDeviceSecret()), stored.getDeviceSecretHash());
        assertEquals(resp.getDeviceSecret(), codec.reveal(stored.getDeviceSecret()));
    }

    @Test
    void deleteDevice_shouldCleanShadowAndPublishDeletedEvent() {
        Device device = new Device();
        device.setId("dev-1");
        device.setGlobalDeviceId("gdev-1");
        device.setHomeId("home-1");
        when(deviceRepository.selectByIdentity("dev-1")).thenReturn(device);
        // 回归：非网关（无子设备）删除行为保持不变——解绑更新命中 0 行
        when(deviceRepository.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        deviceService.deleteDevice("dev-1");

        verify(deviceRepository).deleteById("dev-1");
        verify(redisUtils).delete("aiot:device:shadow:reported:gdev-1");
        verify(redisUtils).delete("aiot:device:shadow:desired:gdev-1");
        verify(redisUtils).delete("aiot:device:shadow:meta:gdev-1");
        verify(redisUtils).delete("aiot:device:shadow:version:gdev-1");
        // 兼容历史主键：canonical 与 deviceId 不一致时两者都要清理
        verify(redisUtils).delete("aiot:device:shadow:reported:dev-1");
        verify(redisUtils).addToStream(eq("aiot:stream:device-event"), any());
    }

    @Test
    void deleteDevice_shouldUnbindSubDevicesWhenDeletingGateway() {
        Device gateway = new Device();
        gateway.setId("gw-1");
        gateway.setGlobalDeviceId("gdev-gw-1");
        gateway.setHomeId("home-1");
        when(deviceRepository.selectByIdentity("gw-1")).thenReturn(gateway);
        // 网关名下存在 2 个子设备
        when(deviceRepository.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(2);

        deviceService.deleteDevice("gw-1");

        // [AC-2.3] 子设备仅解绑：清空 gatewayId（不删除子设备本体、不改其家庭/房间归属）
        ArgumentCaptor<LambdaUpdateWrapper> unbindCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(deviceRepository).update(isNull(), unbindCaptor.capture());
        LambdaUpdateWrapper<Device> unbindWrapper = unbindCaptor.getValue();
        assertTrue(String.valueOf(unbindWrapper.getSqlSet()).contains("gateway"));
        assertTrue(unbindWrapper.getSqlSegment().contains("gateway"));
        assertTrue(unbindWrapper.getParamNameValuePairs().containsValue("gw-1"));

        // 网关本体被删除
        verify(deviceRepository).deleteById("gw-1");

        // [AC-2.3] 仅清理网关自身凭证；子设备凭证必须保留（子设备仍在册，失能即回归缺陷）
        ArgumentCaptor<LambdaQueryWrapper<DeviceCredential>> credentialCaptor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(credentialRepository).delete(credentialCaptor.capture());
        LambdaQueryWrapper<DeviceCredential> credentialWrapper = credentialCaptor.getValue();
        credentialWrapper.getSqlSegment(); // 物化惰性 WHERE 参数：仅按网关 id 删除凭证
        assertTrue(credentialWrapper.getParamNameValuePairs().containsValue("gw-1"));

        // 网关影子清理 + 删除事件仍按既有约定发布
        verify(redisUtils).delete("aiot:device:shadow:reported:gdev-gw-1");
        verify(redisUtils).delete("aiot:device:shadow:desired:gdev-gw-1");
        verify(redisUtils).delete("aiot:device:shadow:meta:gdev-gw-1");
        verify(redisUtils).delete("aiot:device:shadow:version:gdev-gw-1");
        verify(redisUtils).addToStream(eq("aiot:stream:device-event"), any());
    }

    private Product product(String productKey, int nodeType) {
        Product product = new Product();
        product.setProductKey(productKey);
        product.setNodeType(nodeType);
        return product;
    }

    private HomeRoomRelationCheckResp validRelation() {
        HomeRoomRelationCheckResp resp = new HomeRoomRelationCheckResp();
        resp.setHomeExists(true);
        resp.setRoomExists(true);
        resp.setRoomBelongsToHome(true);
        return resp;
    }
}
