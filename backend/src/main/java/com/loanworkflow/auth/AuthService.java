package com.loanworkflow.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import org.springframework.stereotype.Service;

import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;

@Service
public class AuthService {

    // Demo users only. Will be replaced by a real database later.
    private static final byte[] SALT = "demo-salt".getBytes(StandardCharsets.UTF_8);

    // One customer and three bank employees. Large loans need two different approvers.
    private static final Map<String, Role> ROLES = Map.of(
            "alice", Role.APPLICANT,
            "bob", Role.OFFICER,
            "carol", Role.APPROVER,
            "dan", Role.APPROVER);

    // All demo users share the same password.
    private final byte[] demoPassword = hash("password123");

    /** The user with their role, or empty when the username or password is wrong. */
    public Optional<User> login(String username, String password) {
        if (username == null || password == null || !ROLES.containsKey(username)) {
            return Optional.empty();
        }
        if (!MessageDigest.isEqual(demoPassword, hash(password))) {
            return Optional.empty();
        }
        return Optional.of(new User(username, ROLES.get(username)));
    }

    private static byte[] hash(String password) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), SALT, 100_000, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
