package com.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wallet.dto.AuthResponse;
import com.wallet.dto.LoginRequest;
import com.wallet.dto.RegisterRequest;
import com.wallet.exception.AuthenticationException;
import com.wallet.exception.InvalidOperationException;
import com.wallet.model.Account;
import com.wallet.model.User;
import com.wallet.repository.AccountMapper;
import com.wallet.repository.UserMapper;
import com.wallet.security.JwtTokenProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Service for user authentication operations.
 */
@Service
public class AuthService {

    private final UserMapper userMapper;
    private final AccountMapper accountMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(UserMapper userMapper,
                       AccountMapper accountMapper,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider jwtTokenProvider) {
        this.userMapper = userMapper;
        this.accountMapper = accountMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // Check if username already exists
        User existingUser = userMapper.selectOne(
                new QueryWrapper<>(new User()).eq("username", request.getUsername())
        );

        if (existingUser != null) {
            throw new InvalidOperationException("Username already exists");
        }

        // Create new user
        User user = new User();
        user.setPublicUserId(generatePublicUserId());
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        userMapper.insert(user);

        // Create account for the user
        Account account = new Account();
        account.setUserId(user.getId());
        account.setBalance(java.math.BigDecimal.ZERO);
        account.setCurrency("CNY");
        accountMapper.insert(account);

        // Generate JWT token
        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername());

        return new AuthResponse(token, "Bearer", user.getId(), user.getPublicUserId(), user.getUsername());
    }

    public AuthResponse login(LoginRequest request) {
        User user = userMapper.selectOne(
                new QueryWrapper<>(new User()).eq("username", request.getUsername())
        );

        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new AuthenticationException("Invalid username or password");
        }

        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername());

        return new AuthResponse(token, "Bearer", user.getId(), user.getPublicUserId(), user.getUsername());
    }

    public User findByUsername(String username) {
        return userMapper.selectOne(
                new QueryWrapper<>(new User()).eq("username", username)
        );
    }

    public User findById(Long id) {
        return userMapper.selectById(id);
    }

    private String generatePublicUserId() {
        return "usr_" + UUID.randomUUID().toString().replace("-", "");
    }
}
