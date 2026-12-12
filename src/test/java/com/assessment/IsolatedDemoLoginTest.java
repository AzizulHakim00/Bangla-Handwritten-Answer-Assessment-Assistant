package com.assessment;

import com.assessment.config.SecurityConfig;
import com.assessment.controller.PageController;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PageController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"TEACHER_PASSWORD=teacher-test-password", "MARKER_PASSWORD=marker-test-password",
    "MODERATOR_PASSWORD=moderator-test-password", "ASSESSMENT_DEMO_WORKSPACE=true",
    "ASSESSMENT_LOCAL_DEMO=true", "ASSESSMENT_SECURE_COOKIES=true"})
class IsolatedDemoLoginTest {
    @Autowired MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"TEACHER", "MARKER", "MODERATOR"})
    void httpsButtonsAuthenticateOnlyAsTheSelectedDemoRole(String role) throws Exception {
        mvc.perform(get("https://assessment.example/login").secure(true))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("name=\"isolated-demo-workspace\" content=\"true\"")));
        mvc.perform(post("https://assessment.example/login").secure(true)
            .param("demoRole", role).param("username", "teacher@school.local").with(csrf()))
            .andExpect(redirectedUrl("/dashboard"))
            .andExpect(authenticated().withUsername(role.toLowerCase(Locale.ROOT) + "@demo.local")
                .withAuthentication(authentication -> org.junit.jupiter.api.Assertions.assertEquals(
                    java.util.Set.of("ROLE_" + role, "TENANT__assessment_demo", "FACTOR_PASSWORD"),
                    authentication.getAuthorities().stream().map(org.springframework.security.core.GrantedAuthority::getAuthority)
                        .collect(java.util.stream.Collectors.toSet()))));
    }

    @Test void httpsDemoRequiresCsrfAndRejectsHttp() throws Exception {
        mvc.perform(post("https://assessment.example/login").secure(true).param("demoRole", "TEACHER"))
            .andExpect(status().isForbidden()).andExpect(unauthenticated());
        mvc.perform(get("http://127.0.0.1:8085/login"))
            .andExpect(status().isOk()).andExpect(content().string(not(containsString("name=\"local-demo-enabled\""))));
        mvc.perform(post("http://127.0.0.1:8085/login").param("demoRole", "TEACHER").with(csrf()))
            .andExpect(status().isNotFound()).andExpect(unauthenticated());
    }
}

@WebMvcTest(PageController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"TEACHER_PASSWORD=teacher-test-password", "MARKER_PASSWORD=marker-test-password",
    "MODERATOR_PASSWORD=moderator-test-password", "ASSESSMENT_DEMO_WORKSPACE=true",
    "ASSESSMENT_FORWARD_HEADERS=native"})
class DualTransportDemoLoginTest {
    @Autowired MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8085/login", "https://assessment.example/login"})
    void bothTransportsSignInToTheSameDemoRole(String url) throws Exception {
        boolean secure = url.startsWith("https:");
        mvc.perform(get(url).secure(secure))
            .andExpect(content().string(containsString("name=\"isolated-demo-workspace\" content=\"true\"")));
        mvc.perform(post(url).secure(secure).param("demoRole", "TEACHER").with(csrf()))
            .andExpect(redirectedUrl("/dashboard"))
            .andExpect(authenticated().withUsername("teacher@demo.local"));
    }

    @Test void unencryptedRemoteHttpCannotUseDemo() throws Exception {
        mvc.perform(get("http://assessment.example/login"))
            .andExpect(content().string(not(containsString("name=\"local-demo-enabled\""))));
        mvc.perform(post("http://assessment.example/login").param("demoRole", "TEACHER").with(csrf()))
            .andExpect(status().isNotFound()).andExpect(unauthenticated());
    }
}
