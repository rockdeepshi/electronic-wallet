package com.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wallet.dto.RegisterRequest;
import com.wallet.dto.LoginRequest;
import com.wallet.dto.AuthResponse;
import com.wallet.exception.AuthenticationException;
import com.wallet.exception.InvalidOperationException;
import com.wallet.model.Account;
import com.wallet.model.User;
import com.wallet.repository.UserMapper;
import com.wallet.repository.AccountMapper;
import com.wallet.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Unit tests for AuthService.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private AccountMapper accountMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @InjectMocks
    private AuthService authService;

    private RegisterRequest registerRequest;
    private LoginRequest loginRequest;
    private User testUser;

    @BeforeEach
    void setUp() {
        registerRequest = new RegisterRequest();
        registerRequest.setUsername("testuser");
        registerRequest.setPassword("password123");

        loginRequest = new LoginRequest();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("password123");

        testUser = new User();
        testUser.setId(1L);
        testUser.setPublicUserId("usr_testpublicid");
        testUser.setUsername("testuser");
        testUser.setPassword("encodedPassword");
    }

    @Test
    void register_Success() {
        // Given
        when(userMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPassword");
        when(userMapper.insert(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(1L);
            return 1;
        });
        when(accountMapper.insert(any())).thenReturn(1);
        when(jwtTokenProvider.generateToken(1L, "testuser")).thenReturn("test-token");

        // When
        AuthResponse response = authService.register(registerRequest);

        // Then
        assertNotNull(response);
        assertEquals("test-token", response.getToken());
        assertEquals("Bearer", response.getType());
        assertEquals(1L, response.getUserId());
        assertNotNull(response.getPublicUserId());
        assertTrue(response.getPublicUserId().startsWith("usr_"));
        assertEquals("testuser", response.getUsername());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(userCaptor.capture());
        assertEquals("testuser", userCaptor.getValue().getUsername());
        assertEquals("encodedPassword", userCaptor.getValue().getPassword());
        assertEquals(response.getPublicUserId(), userCaptor.getValue().getPublicUserId());

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountMapper).insert(accountCaptor.capture());
        assertEquals(1L, accountCaptor.getValue().getUserId());
        assertEquals(java.math.BigDecimal.ZERO, accountCaptor.getValue().getBalance());
        assertEquals("CNY", accountCaptor.getValue().getCurrency());
    }

    @Test
    void register_DuplicateUsername_ThrowsException() {
        // Given
        when(userMapper.selectOne(any(QueryWrapper.class))).thenReturn(testUser);

        // When & Then
        assertThrows(InvalidOperationException.class, () -> authService.register(registerRequest));
        verify(userMapper, never()).insert(any(User.class));
    }

    @Test
    void login_Success() {
        // Given
        when(userMapper.selectOne(any(QueryWrapper.class))).thenReturn(testUser);
        when(passwordEncoder.matches("password123", "encodedPassword")).thenReturn(true);
        when(jwtTokenProvider.generateToken(1L, "testuser")).thenReturn("test-token");

        // When
        AuthResponse response = authService.login(loginRequest);

        // Then
        assertNotNull(response);
        assertEquals("test-token", response.getToken());
        assertEquals(1L, response.getUserId());
        assertEquals("usr_testpublicid", response.getPublicUserId());
    }

    @Test
    void login_InvalidPassword_ThrowsException() {
        // Given
        when(userMapper.selectOne(any(QueryWrapper.class))).thenReturn(testUser);
        when(passwordEncoder.matches("password123", "encodedPassword")).thenReturn(false);

        // When & Then
        assertThrows(AuthenticationException.class, () -> authService.login(loginRequest));
    }

    @Test
    void login_UserNotFound_ThrowsException() {
        // Given
        when(userMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);

        // When & Then
        assertThrows(AuthenticationException.class, () -> authService.login(loginRequest));
    }

    @Test
    void findByUsername_Success() {
        // Given
        when(userMapper.selectOne(any(QueryWrapper.class))).thenReturn(testUser);

        // When
        User result = authService.findByUsername("testuser");

        // Then
        assertNotNull(result);
        assertEquals("testuser", result.getUsername());
    }

    @Test
    void findById_Success() {
        // Given
        when(userMapper.selectById(1L)).thenReturn(testUser);

        // When
        User result = authService.findById(1L);

        // Then
        assertNotNull(result);
        assertEquals(1L, result.getId());
    }
}
