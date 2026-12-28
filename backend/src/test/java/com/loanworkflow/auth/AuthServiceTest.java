package com.loanworkflow.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;
import com.loanworkflow.persistence.repository.UserRepository;
import com.loanworkflow.security.DemoUsers;
import com.loanworkflow.security.PasswordConfig;

@DataJpaTest
@ActiveProfiles("test")
@Import({AuthService.class, DemoUsers.class, PasswordConfig.class})
class AuthServiceTest {

    @Autowired
    private AuthService service;

    @Autowired
    private DemoUsers demoUsers;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder encoder;

    @BeforeEach
    void createTheDemoUsers() {
        demoUsers.run();
    }

    @ParameterizedTest
    @CsvSource({"alice, APPLICANT", "bob, OFFICER", "carol, APPROVER", "dan, APPROVER"})
    void validLoginReturnsTheRole(String username, Role role) {
        assertEquals(Optional.of(new User(username, role)), service.login(username, "password123"));
    }

    @ParameterizedTest
    @CsvSource({"marius, APPROVER", "bogdan, APPROVER", "cosmin, APPROVER", "func, OFFICER",
            "user, APPLICANT", "mihai, APPLICANT", "andrei, APPLICANT"})
    void teamUsersLogInWithTheirNameAsPassword(String username, Role role) {
        assertEquals(Optional.of(new User(username, role)), service.login(username, username));
    }

    @Test
    void teamUserCannotUseTheSharedDemoPassword() {
        assertTrue(service.login("marius", "password123").isEmpty());
    }

    @Test
    void wrongPassword() {
        assertTrue(service.login("alice", "nope").isEmpty());
    }

    @Test
    void unknownUser() {
        assertTrue(service.login("mallory", "password123").isEmpty());
    }

    @Test
    void passwordsAreStoredAsBcryptHashesNotAsText() {
        String stored = users.findByUsername("alice").orElseThrow().getPasswordHash();

        assertNotEquals("password123", stored);
        assertTrue(stored.startsWith("$2"), "a BCrypt hash starts with $2");
        assertTrue(encoder.matches("password123", stored));
    }

    @Test
    void runningTwiceDoesNotChangeAnExistingHash() {
        String before = users.findByUsername("bob").orElseThrow().getPasswordHash();

        demoUsers.run();

        assertEquals(before, users.findByUsername("bob").orElseThrow().getPasswordHash());
    }

    @Test
    void aPlaceholderHashFromEarlierIsReplacedAtStartup() {
        var bob = users.findByUsername("bob").orElseThrow();
        bob.setPasswordHash("password123_hash");
        users.save(bob);

        demoUsers.run();

        assertTrue(service.login("bob", "password123").isPresent());
    }

    @Test
    void aNewAccountIsAnApplicantAndCanSignIn() {
        assertEquals(new User("ana.pop", Role.APPLICANT), service.register("ana.pop", "longenough"));

        assertEquals(Optional.of(new User("ana.pop", Role.APPLICANT)), service.login("ana.pop", "longenough"));
    }

    @Test
    void theNewPasswordIsNotSavedAsText() {
        service.register("ana.pop", "longenough");

        String stored = users.findByUsername("ana.pop").orElseThrow().getPasswordHash();
        assertNotEquals("longenough", stored);
        assertTrue(stored.startsWith("$2"));
    }

    @ParameterizedTest
    @CsvSource({"ab", "Alice", "ana pop", "ana@pop", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void aWrongUsernameIsRefused(String username) {
        Assertions.assertThrows(IllegalArgumentException.class, () -> service.register(username, "longenough"));
    }

    @Test
    void thePasswordNeedsAtLeastEightCharacters() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> service.register("ana.pop", "short12"));
        service.register("ana.pop", "eight888");
    }

    @Test
    void thePasswordCanHaveAtMost72Bytes() {
        service.register("ana.pop", "a".repeat(72));

        Assertions.assertThrows(IllegalArgumentException.class, () -> service.register("ion.pop", "a".repeat(73)));
        // 37 two-byte characters are 74 bytes although they are fewer than 72 characters
        Assertions.assertThrows(IllegalArgumentException.class, () -> service.register("dan.pop", "é".repeat(37)));
    }

    @Test
    void aUsernameThatExistsIsRefused() {
        Assertions.assertThrows(UsernameTakenException.class, () -> service.register("alice", "longenough"));
    }
}
