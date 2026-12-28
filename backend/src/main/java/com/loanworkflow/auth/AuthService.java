package com.loanworkflow.auth;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;
import com.loanworkflow.persistence.entity.UserEntity;
import com.loanworkflow.persistence.repository.UserRepository;

/** Checks a username and password against the users table. Passwords are stored only as BCrypt hashes. */
@Service
public class AuthService {

    // Lowercase only, so nobody can register as "Alice" next to "alice"
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9._-]{3,30}");
    private static final int MIN_PASSWORD_CHARS = 8;
    // BCrypt does not use more than 72 bytes of a password
    private static final int MAX_PASSWORD_BYTES = 72;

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

    /**
     * Creates an account. The new user is always an APPLICANT: staff accounts are not made here,
     * or anybody could register as an approver.
     */
    public User register(String username, String password) {
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw new IllegalArgumentException(
                    "The username has 3 to 30 characters: lowercase letters, numbers, '.', '_' and '-'.");
        }
        if (password == null || password.length() < MIN_PASSWORD_CHARS
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException(
                    "The password has at least 8 characters and at most 72 bytes.");
        }
        if (userRepository.existsByUsername(username)) {
            throw new UsernameTakenException();
        }
        try {
            // Flush now: two people can ask for the same name at the same moment, and the database
            // refuses the second one
            userRepository.saveAndFlush(new UserEntity(username, encoder.encode(password), Role.APPLICANT));
        } catch (DataIntegrityViolationException e) {
            throw new UsernameTakenException();
        }
        return new User(username, Role.APPLICANT);
    }
}
