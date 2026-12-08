package com.secureroute.backend.config;

import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "secureroute.seed.enabled", havingValue = "true")
public class DevDataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DevDataSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedUser("admin@secureroute.local", "System Admin", "Admin123!", Role.ADMIN);
        seedUser("dispatcher@secureroute.local", "Lead Dispatcher", "Dispatch123!", Role.DISPATCHER);
        seedUser("agent1@secureroute.local", "Ravi Kumar", "Agent123!", Role.DELIVERY_AGENT);
        seedUser("agent2@secureroute.local", "Meera Nair", "Agent123!", Role.DELIVERY_AGENT);
        seedUser("customer@secureroute.local", "Aarav Shah", "Customer123!", Role.CUSTOMER);
    }

    private void seedUser(String email, String fullName, String rawPassword, Role role) {
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            User user = new User();
            user.setEmail(email);
            user.setFullName(fullName);
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
            user.setRole(role);
            user.setActive(true);
            userRepository.save(user);
        }
    }
}
