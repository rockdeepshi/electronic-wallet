package com.wallet.security;

import com.wallet.model.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

/**
 * Authenticated principal that carries the public user identifier for observability context.
 */
public final class WalletUserDetails implements UserDetails {

    private final String username;
    private final String password;
    private final String publicUserId;
    private final Collection<? extends GrantedAuthority> authorities;

    private WalletUserDetails(String username,
                              String password,
                              String publicUserId,
                              Collection<? extends GrantedAuthority> authorities) {
        this.username = username;
        this.password = password;
        this.publicUserId = publicUserId;
        this.authorities = authorities;
    }

    public static WalletUserDetails from(User user) {
        return new WalletUserDetails(
                user.getUsername(),
                user.getPassword(),
                user.getPublicUserId(),
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    public String getPublicUserId() {
        return publicUserId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
