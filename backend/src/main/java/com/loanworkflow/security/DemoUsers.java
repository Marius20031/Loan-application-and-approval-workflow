package com.loanworkflow.security;

import java.util.LinkedHashMap;
import java.util.Map;

import com.loanworkflow.approval.Role;
import com.loanworkflow.persistence.entity.UserEntity;
import com.loanworkflow.persistence.repository.UserRepository;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes sure the demo users exist with a real password hash.
 * It runs at every start, so users created earlier with a placeholder hash are fixed too.
 */
@Component
@Order(0)
public class DemoUsers implements CommandLineRunner {

    private record Demo(Role role, String password) {
    }

    private static final Map<String, Demo> USERS = demoUsers();

    private final UserRepository userRepository;
    private final PasswordEncoder encoder;

    public DemoUsers(UserRepository userRepository, PasswordEncoder encoder) {
        this.userRepository = userRepository;
        this.encoder = encoder;
    }

    private static Map<String, Demo> demoUsers() {
        Map<String, Demo> users = new LinkedHashMap<>();
        users.put("alice", new Demo(Role.APPLICANT, "password123"));
        users.put("bob", new Demo(Role.OFFICER, "password123"));
        users.put("carol", new Demo(Role.APPROVER, "password123"));
        users.put("dan", new Demo(Role.APPROVER, "password123"));
        users.put("marius", new Demo(Role.APPROVER, "marius"));
        users.put("bogdan", new Demo(Role.APPROVER, "bogdan"));
        users.put("cosmin", new Demo(Role.APPROVER, "cosmin"));
        users.put("func", new Demo(Role.OFFICER, "func"));
        users.put("user", new Demo(Role.APPLICANT, "user"));
        users.put("mihai", new Demo(Role.APPLICANT, "mihai"));
        users.put("andrei", new Demo(Role.APPLICANT, "andrei"));
        return users;
    }

    @Override
    @Transactional
    public void run(String... args) {
        USERS.forEach((name, demo) -> {
            UserEntity user = userRepository.findByUsername(name).orElseGet(UserEntity::new);
            user.setUsername(name);
            user.setRole(demo.role());
            // Only hash again when the stored value is not already a BCrypt hash of this password
            if (user.getPasswordHash() == null || !encoder.matches(demo.password(), user.getPasswordHash())) {
                user.setPasswordHash(encoder.encode(demo.password()));
            }
            userRepository.save(user);
        });
    }
}
