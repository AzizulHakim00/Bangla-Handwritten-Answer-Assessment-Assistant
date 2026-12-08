package com.assessment;

import jakarta.servlet.http.HttpSession;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("public-demo")
class PublicDemoTest {
    @Autowired MockMvc browser;

    @DynamicPropertySource
    static void useTemporaryStorage(DynamicPropertyRegistry properties) throws Exception {
        Path storage = Files.createTempDirectory("assessment-public-demo");
        properties.add("assessment.storage", storage::toString);
    }

    @Test
    void datasetIsPublicAndSampleMarksStayInThisBrowserSession() throws Exception {
        browser.perform(get("/dataset")).andExpect(status().isOk());
        browser.perform(get("/samples/dataset.json")).andExpect(status().isOk())
            .andExpect(jsonPath("$.samples.length()").value(2));

        var marker = login("MARKER", null);
        browser.perform(get("/api/scripts/SCR-SAMPLE-01/pages/1").session(marker))
            .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        browser.perform(post("/api/scripts/SCR-SAMPLE-01/review").session(marker).with(csrf())
            .contentType("application/json").content("""
                {"version":1,"question":1,"page":1,"score":0,"ocr":"Synthetic review",
                 "remarks":"","submit":true,"awards":[{"marks":0},{"marks":0},{"marks":0}]}
                """)).andExpect(status().isOk());

        var moderator = login("MODERATOR", marker);
        browser.perform(post("/api/v1/reviews").session(moderator).with(csrf())
            .contentType("application/json").content("""
                {"resource_id":"SCR-SAMPLE-01","expected_version":2,"decision":"APPROVE"}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("Approved"));
        browser.perform(get("/api/exports/marks.zip").session(moderator)).andExpect(status().isOk());
        browser.perform(get("/api/workspace").session(login("MARKER", null)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.scripts[0].status").value("To Review"));
        browser.perform(post("/api/uploads").session(login("TEACHER", null)).with(csrf()))
            .andExpect(status().isForbidden());
    }

    private MockHttpSession login(String role, HttpSession existing) throws Exception {
        var request = post("/login").with(csrf()).param("demoRole", role);
        if (existing instanceof MockHttpSession session) request.session(session);
        return (MockHttpSession) browser.perform(request).andExpect(redirectedUrl("/dashboard"))
            .andReturn().getRequest().getSession(false);
    }
}
