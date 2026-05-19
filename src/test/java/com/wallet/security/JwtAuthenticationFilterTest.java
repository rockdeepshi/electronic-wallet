package com.wallet.security;

import com.wallet.model.User;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private JwtTokenProvider tokenProvider;

    @Mock
    private CustomUserDetailsService userDetailsService;

    @Test
    void authenticatedRequestAddsPublicUserIdToMdcDuringFilterChainAndClearsAfterwards() throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenProvider, userDetailsService);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer token");

        User user = new User();
        user.setUsername("alice");
        user.setPassword("encoded");
        user.setPublicUserId("usr_testpublicid");

        when(tokenProvider.validateToken("token")).thenReturn(true);
        when(tokenProvider.getUsernameFromToken("token")).thenReturn("alice");
        when(userDetailsService.loadUserByUsername("alice")).thenReturn(WalletUserDetails.from(user));

        AtomicReference<String> mdcValueInsideChain = new AtomicReference<>();
        FilterChain chain = (req, res) -> mdcValueInsideChain.set(MDC.get("public_user_id"));

        try {
            filter.doFilter(request, response, chain);

            assertThat(mdcValueInsideChain.get()).isEqualTo("usr_testpublicid");
            assertThat(MDC.get("public_user_id")).isNull();
        } finally {
            SecurityContextHolder.clearContext();
            MDC.clear();
        }
    }
}
