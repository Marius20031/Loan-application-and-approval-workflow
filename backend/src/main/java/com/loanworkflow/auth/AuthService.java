package com.loanworkflow.auth;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.loanworkflow.approval.User;
import com.loanworkflow.persistence.repository.UserRepository;

/** Checks a username and password against the users table. Passwords are stored only as BCrypt hashes. */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder encoder;

    public AuthService(UserRepository userRepository, PasswordEncoder encoder) {
        this.userRepository = userRepository;
        this.encoder = encoder;
    }

    /** The user with their role, or empty when the username or password is wrong. */
    public Optional<User> login(String username, String password) {
        if (username == null || password == null) {
            return Optional.empty();
        }
        return userRepository.findByUsername(username)
                .filter(entity -> encoder.matches(password, entity.getPasswordHash()))
                .map(entity -> new User(entity.getUsername(), entity.getRole()));
    }
}
