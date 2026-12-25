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

    // Demo users. The team members are approvers; the others are customers or bank staff.
    // Large loans need two different approvers.
    private static final Map<String, Role> ROLES = Map.ofEntries(
            Map.entry("alice", Role.APPLICANT),
            Map.entry("bob", Role.OFFICER),
            Map.entry("carol", Role.APPROVER),
            Map.entry("dan", Role.APPROVER),
            Map.entry("marius", Role.APPROVER),
            Map.entry("bogdan", Role.APPROVER),
            Map.entry("cosmin", Role.APPROVER),
            Map.entry("func", Role.OFFICER),
            Map.entry("user", Role.APPLICANT),
            Map.entry("mihai", Role.APPLICANT),
            Map.entry("andrei", Role.APPLICANT));

    // The original demo users share one password; the others use their own name as password.
    private static final Map<String, String> PASSWORDS = Map.ofEntries(
            Map.entry("alice", "password123"),
            Map.entry("bob", "password123"),
            Map.entry("carol", "password123"),
            Map.entry("dan", "password123"),
            Map.entry("marius", "marius"),
            Map.entry("bogdan", "bogdan"),
            Map.entry("cosmin", "cosmin"),
            Map.entry("func", "func"),
            Map.entry("user", "user"),
            Map.entry("mihai", "mihai"),
            Map.entry("andrei", "andrei"));

    private final Map<String, byte[]> hashes = hashAll();

    /** The user with their role, or empty when the username or password is wrong. */
    public Optional<User> login(String username, String password) {
        if (username == null || password == null || !hashes.containsKey(username)) {
            return Optional.empty();
        }
        if (!MessageDigest.isEqual(hashes.get(username), hash(password))) {
            return Optional.empty();
        }
        return Optional.of(new User(username, ROLES.get(username)));
    }

    private static Map<String, byte[]> hashAll() {
        Map<String, byte[]> result = new java.util.HashMap<>();
        PASSWORDS.forEach((name, password) -> result.put(name, hash(password)));
        return result;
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
