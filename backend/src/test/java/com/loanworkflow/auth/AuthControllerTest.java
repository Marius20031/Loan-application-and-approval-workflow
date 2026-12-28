package com.loanworkflow.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;
import com.loanworkflow.security.SecurityConfig;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private AuthService authService;

    private ResultActions login(String json) throws Exception {
        return mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void knownUsers() {
        org.mockito.Mockito.when(authService.login("alice", "password123"))
                .thenReturn(Optional.of(new User("alice", Role.APPLICANT)));
        org.mockito.Mockito.when(authService.login("carol", "password123"))
                .thenReturn(Optional.of(new User("carol", Role.APPROVER)));
        org.mockito.Mockito.when(authService.login("alice", "bad")).thenReturn(Optional.empty());
    }

    @Test
    void connected() throws Exception {
        knownUsers();
        login("{\"username\":\"alice\",\"password\":\"password123\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("user connected"))
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.role").value("APPLICANT"));
    }

    @Test
    void approverRole() throws Exception {
        knownUsers();
        login("{\"username\":\"carol\",\"password\":\"password123\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("APPROVER"));
    }

    @Test
    void rejected() throws Exception {
        knownUsers();
        login("{\"username\":\"alice\",\"password\":\"bad\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingFields() throws Exception {
        login("{\"username\":\"alice\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void meAnswers401WithoutASession() throws Exception {
        mvc.perform(get("/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void meTellsWhoIsSignedInAfterLogin() throws Exception {
        knownUsers();
        MockHttpSession session = (MockHttpSession) login("{\"username\":\"carol\",\"password\":\"password123\"}")
                .andReturn().getRequest().getSession();

        mvc.perform(get("/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("carol"))
                .andExpect(jsonPath("$.role").value("APPROVER"));
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        knownUsers();
        MockHttpSession session = (MockHttpSession) login("{\"username\":\"alice\",\"password\":\"password123\"}")
                .andReturn().getRequest().getSession();

        mvc.perform(post("/logout").session(session)).andExpect(status().isNoContent());
        mvc.perform(get("/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void aNewSessionIdIsCreatedAtEverySignIn() throws Exception {
        knownUsers();
        MockHttpSession first = new MockHttpSession();
        String before = first.getId();

        MockHttpSession after = (MockHttpSession) mvc.perform(
                        post("/login").session(first).contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"alice\",\"password\":\"password123\"}"))
                .andReturn().getRequest().getSession();

        org.junit.jupiter.api.Assertions.assertNotEquals(before, after.getId());
    }

    private ResultActions register(String json) throws Exception {
        return mvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void registerCreatesAnApplicantAndSignsIn() throws Exception {
        org.mockito.Mockito.when(authService.register("ana.pop", "longenough"))
                .thenReturn(new User("ana.pop", Role.APPLICANT));

        MockHttpSession session = (MockHttpSession) register("{\"username\":\"ana.pop\",\"password\":\"longenough\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("user connected"))
                .andExpect(jsonPath("$.username").value("ana.pop"))
                .andExpect(jsonPath("$.role").value("APPLICANT"))
                .andReturn().getRequest().getSession();

        mvc.perform(get("/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("ana.pop"));
    }

    @Test
    void aRoleInTheBodyIsIgnored() throws Exception {
        org.mockito.Mockito.when(authService.register("ana.pop", "longenough"))
                .thenReturn(new User("ana.pop", Role.APPLICANT));

        register("{\"username\":\"ana.pop\",\"password\":\"longenough\",\"role\":\"APPROVER\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("APPLICANT"));
    }

    @Test
    void registerAnswers400ForBadInput() throws Exception {
        org.mockito.Mockito.when(authService.register("a", "x"))
                .thenThrow(new IllegalArgumentException("The username is wrong."));

        register("{\"username\":\"a\",\"password\":\"x\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("The username is wrong."));
    }

    @Test
    void registerAnswers409ForATakenUsername() throws Exception {
        org.mockito.Mockito.when(authService.register("alice", "longenough"))
                .thenThrow(new UsernameTakenException());

        register("{\"username\":\"alice\",\"password\":\"longenough\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("This username is already taken."));
    }

    @Test
    void registerStartsANewSession() throws Exception {
        org.mockito.Mockito.when(authService.register("ana.pop", "longenough"))
                .thenReturn(new User("ana.pop", Role.APPLICANT));
        MockHttpSession first = new MockHttpSession();
        String before = first.getId();

        MockHttpSession after = (MockHttpSession) mvc.perform(
                        post("/register").session(first).contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"ana.pop\",\"password\":\"longenough\"}"))
                .andReturn().getRequest().getSession();

        org.junit.jupiter.api.Assertions.assertNotEquals(before, after.getId());
    }
}
