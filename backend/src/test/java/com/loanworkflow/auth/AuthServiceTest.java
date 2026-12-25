package com.loanworkflow.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;

class AuthServiceTest {

    private final AuthService service = new AuthService();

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
}
