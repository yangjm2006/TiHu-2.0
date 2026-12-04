package com.tihu.backend.service;

import cn.dev33.satoken.secure.BCrypt;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.dto.UserDTO;
import com.tihu.backend.entity.User;
import com.tihu.backend.mapper.UserMapper;
import com.tihu.backend.service.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserAccountTest {
    private final UserMapper users = mock(UserMapper.class, withSettings().mockMaker(MockMakers.PROXY));
    private final UserServiceImpl accounts = new UserServiceImpl();

    UserAccountTest() {
        ReflectionTestUtils.setField(accounts, "baseMapper", users);
    }

    @Test
    void publicProfileContainsNoLegacyPersonalData() {
        User user = new User();
        user.setId(15L);
        user.setUsername("读者");
        user.setAvatar("avatar.jpg");
        user.setName("真实姓名");
        user.setAge(20);
        user.setEmail("private@example.org");
        user.setPassword("stored-hash");

        var json = JsonMapper.builder().build().valueToTree(UserDTO.from(user));
        assertEquals("读者", json.get("username").asString());
        assertEquals("avatar.jpg", json.get("avatarUrl").asString());
        for (String field : new String[]{"name", "age", "email", "password", "banExpireTime"}) {
            assertFalse(json.has(field), field);
        }
    }

    @Test
    void permanentBanRequiresCorrectPasswordToRevealAccountStatus() {
        User user = new User();
        user.setUsername("读者");
        user.setPassword(BCrypt.hashpw("books123"));
        user.setStatus(1);
        when(users.lockByUsername("读者")).thenReturn(user);

        assertEquals(401, assertThrows(ApiException.class, () -> accounts.login("读者", "wrong123")).getCode());
        assertEquals(403, assertThrows(ApiException.class, () -> accounts.login("读者", "books123")).getCode());
    }

    @Test
    void banEndsAtTheStoredTimeAndIgnoresInactiveRows() {
        LocalDateTime end = LocalDateTime.of(2026, 12, 1, 12, 0);
        User user = new User();
        user.setBanExpireTime(end);
        assertFalse(user.hasActiveBan(end.minusSeconds(1)));
        user.setStatus(1);
        assertTrue(user.hasActiveBan(end.minusSeconds(1)));
        assertFalse(user.hasActiveBan(end));
        assertFalse(user.hasActiveBan(end.plusSeconds(1)));
    }

    @Test
    void bothModerationRoutesPreserveAdministratorAccounts() {
        User admin = new User();
        admin.setId(1L);
        admin.setRole("ADMIN");
        when(users.lockById(1L)).thenReturn(admin);
        when(users.lockByUsername("管理员")).thenReturn(admin);

        assertEquals(403, assertThrows(ApiException.class, () -> accounts.banUser(1L, 60L)).getCode());
        assertEquals(403, assertThrows(ApiException.class, () -> accounts.banUserByUsername("管理员", null)).getCode());
        verify(users, never()).updateBan(anyLong(), anyInt(), any());
    }
}
