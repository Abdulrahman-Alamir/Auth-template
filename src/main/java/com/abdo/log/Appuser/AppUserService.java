package com.abdo.log.Appuser;

import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class AppUserService implements UserDetailsService {

    private static final String USER_NOT_FOUND = "user with email %s not found";

    private final AppRepository appRepository;
    private final PasswordEncoder passwordEncoder;

    public AppUserService(
            AppRepository appRepository,
            @Lazy PasswordEncoder passwordEncoder
    ) {
        this.appRepository = appRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public record RegisterCommand(
            String name,
            String username,
            String email,
            String password
    ) {}

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        String normalizedEmail = normalizeEmail(email);
        return appRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UsernameNotFoundException(
                        String.format(USER_NOT_FOUND, normalizedEmail)
                ));
    }

    @Transactional
    public AppUser register(RegisterCommand command) {
        AppUser user = new AppUser();
        user.setName(command.name().trim());
        user.setUsername(command.username() == null ? null : command.username().trim());
        user.setEmail(normalizeEmail(command.email()));
        user.setPassword(command.password());
        user.setAppUserRole(AppUserRole.USER);
        user.setEnable(true);
        user.setLocked(false);

        return signUpUser(user);
    }

    @Transactional
    public AppUser signUpUser(AppUser appUser) {
        String normalizedEmail = normalizeEmail(appUser.getEmail());
        appUser.setEmail(normalizedEmail);

        if (appRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new IllegalStateException("Email already registered");
        }

        appUser.setPassword(passwordEncoder.encode(appUser.getPassword()));
        if (appUser.getUsername() == null || appUser.getUsername().isBlank()) {
            appUser.setUsername(normalizedEmail);
        }
        if (appUser.getAppUserRole() == null) {
            appUser.setAppUserRole(AppUserRole.USER);
        }
        if (appUser.getLocked() == null) {
            appUser.setLocked(false);
        }
        if (appUser.getEnable() == null) {
            appUser.setEnable(true);
        }

        try {
            return appRepository.saveAndFlush(appUser);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException("Email already registered", ex);
        }
    }

    @Transactional
    public AppUser getOrCreateOAuthUser(String email, String name) {
        String normalizedEmail = normalizeEmail(email);
        return appRepository.findByEmail(normalizedEmail)
                .orElseGet(() -> {
                    AppUser newUser = new AppUser();
                    newUser.setEmail(normalizedEmail);
                    newUser.setUsername(normalizedEmail);
                    newUser.setName(name);
                    newUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
                    newUser.setAppUserRole(AppUserRole.USER);
                    newUser.setLocked(false);
                    newUser.setEnable(true);
                    try {
                        return appRepository.saveAndFlush(newUser);
                    } catch (DataIntegrityViolationException ex) {
                        return appRepository.findByEmail(normalizedEmail)
                                .orElseThrow(() -> ex);
                    }
                });
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
