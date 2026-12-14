package com.smartbus.server.identity.security;

import com.smartbus.server.identity.application.AccountAccessService;
import com.smartbus.server.identity.domain.AppUser;
import com.smartbus.server.identity.infrastructure.AppUserRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final AppUserRepository appUserRepository;
    private final AccountAccessService accountAccessService;

    public CustomUserDetailsService(
            AppUserRepository appUserRepository,
            AccountAccessService accountAccessService) {
        this.appUserRepository = appUserRepository;
        this.accountAccessService = accountAccessService;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        AppUser user = appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return toUserDetails(user);
    }

    public UserDetails loadUserById(UUID userId) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return toUserDetails(user);
    }

    private UserDetails toUserDetails(AppUser user) {
        boolean locked = user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now());
        return User.withUsername(user.getId().toString())
                .password(user.getPasswordHash())
                .authorities(user.getRole().authority())
                .disabled(!accountAccessService.canSignIn(user))
                .accountLocked(locked)
                .build();
    }
}
