package com.aiot.home.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.exception.BusinessException;
import com.aiot.home.dto.HomeCreateReq;
import com.aiot.home.dto.HomeMemberAddReq;
import com.aiot.home.dto.HomeMemberResp;
import com.aiot.home.dto.HomeMemberRoleUpdateReq;
import com.aiot.home.dto.HomeResp;
import com.aiot.home.dto.HomeUpdateReq;
import com.aiot.home.entity.Home;
import com.aiot.home.entity.HomeMember;
import com.aiot.home.entity.User;
import com.aiot.home.event.HomeCacheOp;
import com.aiot.home.event.HomeCacheUpdateEvent;
import com.aiot.home.repository.HomeMemberRepository;
import com.aiot.home.repository.HomeRepository;
import com.aiot.home.repository.UserRepository;
import com.aiot.home.service.HomeDeleteCompensationTaskService;
import com.aiot.home.service.RoomService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HomeServiceImpl 剩余分支行为测试：创建（幂等/并发锁）、列表、成员增删改、家庭更新等成功与失败分支。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class HomeServiceImplBehaviorTest {

    @Mock
    private HomeRepository homeRepository;

    @Mock
    private HomeMemberRepository homeMemberRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private HomeDeleteCompensationTaskService compensationTaskService;

    @Mock
    private RoomService roomService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private RedisUtils redisUtils;

    @InjectMocks
    private HomeServiceImpl homeService;

    @AfterEach
    void tearDown() {
        Thread.interrupted();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static HomeMember member(String homeId, String userId, Integer role) {
        HomeMember m = new HomeMember();
        m.setId("m-" + homeId + "-" + userId);
        m.setHomeId(homeId);
        m.setUserId(userId);
        m.setRole(role);
        return m;
    }

    private static Home home(String id, String name, String location) {
        Home h = new Home();
        h.setId(id);
        h.setName(name);
        h.setLocation(location);
        return h;
    }

    // ---------- createHome ----------

    @Test
    void createHome_success_insertsHomeAndOwnerMember() {
        when(redisUtils.buildKey(anyString(), anyString(), anyString())).thenReturn("k");
        when(redisUtils.setIfAbsentString(eq("k"), anyString(), anyLong(), any())).thenReturn(true);
        when(homeMemberRepository.selectList(any())).thenReturn(Collections.emptyList());
        when(homeRepository.insert(any(Home.class))).thenAnswer(inv -> {
            ((Home) inv.getArgument(0)).setId("home-new");
            return 1;
        });

        HomeCreateReq req = new HomeCreateReq();
        req.setName("我的家");
        req.setLocation("上海");

        String id = homeService.createHome(req, "user-1");

        assertEquals("home-new", id);
        ArgumentCaptor<HomeMember> memberCaptor = ArgumentCaptor.forClass(HomeMember.class);
        verify(homeMemberRepository).insert(memberCaptor.capture());
        assertEquals("home-new", memberCaptor.getValue().getHomeId());
        assertEquals("user-1", memberCaptor.getValue().getUserId());
        assertEquals(1, memberCaptor.getValue().getRole());
        verify(eventPublisher).publishEvent(any(HomeCacheUpdateEvent.class));
        verify(redisUtils).releaseIfHeld(eq("k"), anyString());
    }

    @Test
    void createHome_reusesExistingHome_whenSameNameAlreadyExists() {
        when(redisUtils.buildKey(anyString(), anyString(), anyString())).thenReturn("k");
        when(redisUtils.setIfAbsentString(eq("k"), anyString(), anyLong(), any())).thenReturn(true);
        when(homeMemberRepository.selectList(any())).thenReturn(List.of(member("h1", "user-1", 1)));
        when(homeRepository.selectList(any())).thenReturn(List.of(home("h-existing", "我的家", null)));

        HomeCreateReq req = new HomeCreateReq();
        req.setName("我的家");

        assertEquals("h-existing", homeService.createHome(req, "user-1"));
        verify(homeRepository, never()).insert(any(Home.class));
    }

    @Test
    void createHome_lockNotAcquired_reusesExistingHome() {
        when(redisUtils.buildKey(anyString(), anyString(), anyString())).thenReturn("k");
        when(redisUtils.setIfAbsentString(eq("k"), anyString(), anyLong(), any())).thenReturn(false);
        when(homeMemberRepository.selectList(any())).thenReturn(List.of(member("h1", "user-1", 1)));
        when(homeRepository.selectList(any())).thenReturn(List.of(home("h-existing", "我的家", null)));

        HomeCreateReq req = new HomeCreateReq();
        req.setName("我的家");

        assertEquals("h-existing", homeService.createHome(req, "user-1"));
    }

    @Test
    void createHome_lockNotAcquired_noExisting_throwsAfterInterrupt() {
        when(redisUtils.buildKey(anyString(), anyString(), anyString())).thenReturn("k");
        when(redisUtils.setIfAbsentString(eq("k"), anyString(), anyLong(), any())).thenReturn(false);
        when(homeMemberRepository.selectList(any())).thenReturn(Collections.emptyList());

        HomeCreateReq req = new HomeCreateReq();
        req.setName("我的家");

        Thread.currentThread().interrupt();
        try {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> homeService.createHome(req, "user-1"));
            assertEquals(ResultCode.FAILED, ex.getResultCode());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void createHome_lockReleasedAfterTransactionCommit() {
        when(redisUtils.buildKey(anyString(), anyString(), anyString())).thenReturn("k");
        when(redisUtils.setIfAbsentString(eq("k"), anyString(), anyLong(), any())).thenReturn(true);
        when(homeMemberRepository.selectList(any())).thenReturn(Collections.emptyList());
        when(homeRepository.insert(any(Home.class))).thenAnswer(inv -> {
            ((Home) inv.getArgument(0)).setId("home-tx");
            return 1;
        });

        HomeCreateReq req = new HomeCreateReq();
        req.setName("我的家");

        TransactionSynchronizationManager.initSynchronization();
        try {
            assertEquals("home-tx", homeService.createHome(req, "user-1"));
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(redisUtils).releaseIfHeld(eq("k"), anyString());
    }

    // ---------- listUserHomes ----------

    @Test
    void listUserHomes_returnsEmptyWhenNoMembership() {
        when(homeMemberRepository.selectList(any())).thenReturn(Collections.emptyList());

        assertTrue(homeService.listUserHomes("user-1").isEmpty());
    }

    @Test
    void listUserHomes_mapsHomesWithRoles() {
        when(homeMemberRepository.selectList(any()))
                .thenReturn(List.of(member("h1", "user-1", 1), member("h2", "user-1", 2)));
        when(homeRepository.selectBatchIds(any()))
                .thenReturn(List.of(home("h1", "家1", "北京"), home("h2", "家2", "上海")));

        List<HomeResp> homes = homeService.listUserHomes("user-1");

        assertEquals(2, homes.size());
        assertEquals("h1", homes.get(0).getId());
        assertEquals("家1", homes.get(0).getName());
        assertEquals(1, homes.get(0).getRole());
        assertEquals(2, homes.get(1).getRole());
    }

    // ---------- listHomeMembers ----------

    @Test
    void listHomeMembers_returnsEmptyWhenNoMembers() {
        when(homeMemberRepository.selectList(any())).thenReturn(Collections.emptyList());

        assertTrue(homeService.listHomeMembers("h1").isEmpty());
    }

    @Test
    void listHomeMembers_enrichesWithUserProfile() {
        when(homeMemberRepository.selectList(any())).thenReturn(List.of(member("h1", "user-1", 1)));
        User user = new User();
        user.setId("user-1");
        user.setNickname("alice");
        user.setPhone("13800138000");
        when(userRepository.selectBatchIds(any())).thenReturn(List.of(user));

        List<HomeMemberResp> members = homeService.listHomeMembers("h1");

        assertEquals(1, members.size());
        assertEquals("user-1", members.get(0).getUserId());
        assertEquals(1, members.get(0).getRole());
        assertEquals("alice", members.get(0).getNickname());
        assertEquals("13800138000", members.get(0).getPhone());
    }

    @Test
    void listHomeMembers_leavesProfileNullWhenUserMissing() {
        when(homeMemberRepository.selectList(any())).thenReturn(List.of(member("h1", "user-1", 3)));
        when(userRepository.selectBatchIds(any())).thenReturn(Collections.emptyList());

        List<HomeMemberResp> members = homeService.listHomeMembers("h1");

        assertEquals(1, members.size());
        assertNull(members.get(0).getNickname());
        assertNull(members.get(0).getPhone());
    }

    // ---------- addHomeMember ----------

    @Test
    void addHomeMember_success() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "家", null));
        User target = new User();
        target.setId("user-2");
        when(userRepository.selectById("user-2")).thenReturn(target);
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "owner", 1), null);

        HomeMemberAddReq req = new HomeMemberAddReq();
        req.setUserId("user-2");
        req.setRole(3);

        homeService.addHomeMember("h1", req, "owner");

        verify(homeMemberRepository).insert(any(HomeMember.class));
        verify(eventPublisher).publishEvent(any(HomeCacheUpdateEvent.class));
    }

    @Test
    void addHomeMember_rejectsWhenHomeMissing() {
        when(homeRepository.selectById("h1")).thenReturn(null);

        HomeMemberAddReq req = new HomeMemberAddReq();
        req.setUserId("user-2");
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.addHomeMember("h1", req, "owner"));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void addHomeMember_rejectsWhenTargetUserMissing() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "家", null));
        when(userRepository.selectById("user-2")).thenReturn(null);

        HomeMemberAddReq req = new HomeMemberAddReq();
        req.setUserId("user-2");
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.addHomeMember("h1", req, "owner"));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void addHomeMember_rejectsWhenOperatorNotMember() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "家", null));
        User target = new User();
        target.setId("user-2");
        when(userRepository.selectById("user-2")).thenReturn(target);
        when(homeMemberRepository.selectOne(any())).thenReturn(null);

        HomeMemberAddReq req = new HomeMemberAddReq();
        req.setUserId("user-2");
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.addHomeMember("h1", req, "outsider"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void addHomeMember_rejectsWhenAdminAddsAdmin() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "家", null));
        User target = new User();
        target.setId("user-2");
        when(userRepository.selectById("user-2")).thenReturn(target);
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "admin", 2));

        HomeMemberAddReq req = new HomeMemberAddReq();
        req.setUserId("user-2");
        req.setRole(2);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.addHomeMember("h1", req, "admin"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void addHomeMember_rejectsWhenAlreadyMember() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "家", null));
        User target = new User();
        target.setId("user-2");
        when(userRepository.selectById("user-2")).thenReturn(target);
        when(homeMemberRepository.selectOne(any()))
                .thenReturn(member("h1", "owner", 1), member("h1", "user-2", 3));

        HomeMemberAddReq req = new HomeMemberAddReq();
        req.setUserId("user-2");
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.addHomeMember("h1", req, "owner"));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(homeMemberRepository, never()).insert(any(HomeMember.class));
    }

    // ---------- updateHomeMemberRole ----------

    @Test
    void updateHomeMemberRole_success() {
        when(homeMemberRepository.selectOne(any()))
                .thenReturn(member("h1", "owner", 1), member("h1", "user-2", 3));

        HomeMemberRoleUpdateReq req = new HomeMemberRoleUpdateReq();
        req.setRole(2);

        homeService.updateHomeMemberRole("h1", "user-2", req, "owner");

        ArgumentCaptor<HomeMember> captor = ArgumentCaptor.forClass(HomeMember.class);
        verify(homeMemberRepository).updateById(captor.capture());
        assertEquals(2, captor.getValue().getRole());
        verify(eventPublisher).publishEvent(any(HomeCacheUpdateEvent.class));
    }

    @Test
    void updateHomeMemberRole_rejectsWhenOperatorNotOwner() {
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "admin", 2));

        HomeMemberRoleUpdateReq req = new HomeMemberRoleUpdateReq();
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHomeMemberRole("h1", "user-2", req, "admin"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void updateHomeMemberRole_rejectsWhenOperatorMissing() {
        when(homeMemberRepository.selectOne(any())).thenReturn(null);

        HomeMemberRoleUpdateReq req = new HomeMemberRoleUpdateReq();
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHomeMemberRole("h1", "user-2", req, "outsider"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void updateHomeMemberRole_rejectsWhenTargetMissing() {
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "owner", 1), null);

        HomeMemberRoleUpdateReq req = new HomeMemberRoleUpdateReq();
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHomeMemberRole("h1", "ghost", req, "owner"));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void updateHomeMemberRole_rejectsWhenTargetIsOwner() {
        when(homeMemberRepository.selectOne(any()))
                .thenReturn(member("h1", "owner", 1), member("h1", "user-2", 1));

        HomeMemberRoleUpdateReq req = new HomeMemberRoleUpdateReq();
        req.setRole(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHomeMemberRole("h1", "user-2", req, "owner"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    // ---------- removeHomeMember ----------

    @Test
    void removeHomeMember_success_publishesRemoveUserRole() {
        HomeMember target = member("h1", "user-2", 3);
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "owner", 1), target);

        homeService.removeHomeMember("h1", "user-2", "owner");

        verify(homeMemberRepository).deleteById(target.getId());
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        HomeCacheUpdateEvent event = (HomeCacheUpdateEvent) captor.getValue();
        assertEquals(HomeCacheOp.REMOVE_USER_ROLE, event.op());
        assertEquals("user-2", event.userId());
    }

    @Test
    void removeHomeMember_rejectsWhenOperatorNotOwner() {
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "member", 3));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.removeHomeMember("h1", "user-2", "member"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void removeHomeMember_rejectsRemovingSelf() {
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "owner", 1));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.removeHomeMember("h1", "owner", "owner"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void removeHomeMember_rejectsWhenTargetMissing() {
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "owner", 1), null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.removeHomeMember("h1", "ghost", "owner"));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void removeHomeMember_rejectsRemovingOwner() {
        when(homeMemberRepository.selectOne(any()))
                .thenReturn(member("h1", "owner", 1), member("h1", "user-2", 1));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.removeHomeMember("h1", "user-2", "owner"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    // ---------- updateHome ----------

    @Test
    void updateHome_updatesNameAndLocation() {
        Home existing = home("h1", "old", "old-loc");
        when(homeRepository.selectById("h1")).thenReturn(existing);
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "user-1", 1));

        HomeUpdateReq req = new HomeUpdateReq();
        req.setName("new");
        req.setLocation("new-loc");

        homeService.updateHome("h1", req, "user-1");

        assertEquals("new", existing.getName());
        assertEquals("new-loc", existing.getLocation());
        verify(homeRepository).updateById(existing);
    }

    @Test
    void updateHome_skipsBlankFields() {
        Home existing = home("h1", "old", "old-loc");
        when(homeRepository.selectById("h1")).thenReturn(existing);
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "user-1", 2));

        HomeUpdateReq req = new HomeUpdateReq();
        req.setName("");
        req.setLocation(null);

        homeService.updateHome("h1", req, "user-1");

        assertEquals("old", existing.getName());
        assertEquals("old-loc", existing.getLocation());
        verify(homeRepository).updateById(existing);
    }

    @Test
    void updateHome_rejectsWhenHomeMissing() {
        when(homeRepository.selectById("h1")).thenReturn(null);

        HomeUpdateReq req = new HomeUpdateReq();
        req.setName("new");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHome("h1", req, "user-1"));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void updateHome_rejectsWhenNotMember() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "old", null));
        when(homeMemberRepository.selectOne(any())).thenReturn(null);

        HomeUpdateReq req = new HomeUpdateReq();
        req.setName("new");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHome("h1", req, "outsider"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void updateHome_rejectsWhenRoleTooHigh() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "old", null));
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "user-1", 3));

        HomeUpdateReq req = new HomeUpdateReq();
        req.setName("new");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHome("h1", req, "user-1"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void updateHome_rejectsWhenRoleNull() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "old", null));
        when(homeMemberRepository.selectOne(any())).thenReturn(member("h1", "user-1", null));

        HomeUpdateReq req = new HomeUpdateReq();
        req.setName("new");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homeService.updateHome("h1", req, "user-1"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    // ---------- existsHome ----------

    @Test
    void existsHome_trueWhenPresent() {
        when(homeRepository.selectById("h1")).thenReturn(home("h1", "old", null));
        assertTrue(homeService.existsHome("h1"));
    }

    @Test
    void existsHome_falseWhenAbsent() {
        when(homeRepository.selectById("h1")).thenReturn(null);
        assertEquals(false, homeService.existsHome("h1"));
        verify(homeRepository, times(1)).selectById("h1");
    }
}
