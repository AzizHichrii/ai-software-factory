package com.company.aifactory.config;

import com.company.aifactory.user.User;
import com.company.aifactory.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first administrator from ADMIN_EMAIL / ADMIN_PASSWORD when it does not exist. */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties properties;

    public DataInitializer(UserRepository users, PasswordEncoder encoder, AppProperties properties) {
        this.users = users;
        this.encoder = encoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = properties.admin().email().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) return;
        User admin = new User();
        admin.setEmail(email);
        admin.setPasswordHash(encoder.encode(properties.admin().password()));
        admin.setFirstName("Platform");
        admin.setLastName("Admin");
        admin.setRole(User.Role.ADMIN);
        users.save(admin);
        log.info("Administrator account created: {}", email);
    }
}
