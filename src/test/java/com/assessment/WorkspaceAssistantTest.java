package com.assessment;

import com.assessment.config.SecurityConfig;
import com.assessment.controller.WorkspaceAssistant;
import com.assessment.model.Workspace;
import com.assessment.service.GroqClient;
import com.assessment.service.WorkspaceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(WorkspaceAssistant.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"TEACHER_PASSWORD=teacher-test-password", "MARKER_PASSWORD=marker-test-password",
    "MODERATOR_PASSWORD=moderator-test-password"})
class WorkspaceAssistantTest {
    @Autowired MockMvc mvc;
    @MockitoBean WorkspaceService workspaces;
    @MockitoBean GroqClient groq;

    private static final String ENDPOINT = "/api/assistant";

    @Test void requiresAuthenticationAndCsrf() throws Exception {
        mvc.perform(post(ENDPOINT).with(csrf()).contentType("application/json").content("""
            {"topic":"guide"}
            """)).andExpect(status().isUnauthorized());
        mvc.perform(post(ENDPOINT).with(user("marker@school.local").roles("MARKER"))
            .contentType("application/json").content("""
            {"topic":"guide"}
            """)).andExpect(status().isForbidden());
    }

    @Test void markerSeesOnlyAssignedQueueAndOcrJobs() throws Exception {
        var workspace = new Workspace();
        workspace.scripts.add(Map.of("id", "SCR-one", "status", "To Review", "marker", "marker@school.local"));
        workspace.scripts.add(Map.of("id", "SCR-two", "status", "To Review", "marker", "someone-else"));
        workspace.jobs.add(Map.of("scriptId", "SCR-one", "status", "RUNNING", "progress", 37));
        workspace.jobs.add(Map.of("scriptId", "SCR-two", "status", "RUNNING", "progress", 82));
        when(workspaces.readWithoutAudit()).thenReturn(workspace);
        var marker = user("marker@school.local").roles("MARKER");

        mvc.perform(post(ENDPOINT).with(marker).with(csrf()).contentType("application/json").content("""
            {"topic":"next"}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.answer", containsString("1 assigned script")));
        mvc.perform(post(ENDPOINT).with(marker).with(csrf()).contentType("application/json").content("""
            {"topic":"ocr","scriptId":"SCR-one"}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.answer", containsString("37%")))
            .andExpect(jsonPath("$.links[0].href").value("/review?script=SCR-one"));
        mvc.perform(post(ENDPOINT).with(marker).with(csrf()).contentType("application/json").content("""
            {"topic":"ocr","scriptId":"SCR-two"}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.answer", containsString("unavailable")))
            .andExpect(jsonPath("$.answer", not(containsString("82%"))));
        verifyNoInteractions(groq);
    }

    @Test void groqGetsGuideAndQuestionWithoutWorkspaceLookupAndFailureFallsBack() throws Exception {
        when(groq.enabled()).thenReturn(true);
        var answer = new ObjectMapper().createObjectNode().put("answer", "Open the assigned script.");
        when(groq.text(anyString(), any())).thenReturn(answer).thenThrow(new GroqClient.Unavailable(30));
        var marker = user("marker@school.local").roles("MARKER");
        String message = """
            {"topic":"ask","question":"Where do I start?","previousQuestion":"How does OCR work?","scriptId":"SCR-one"}
            """;

        mvc.perform(post(ENDPOINT).with(marker).with(csrf()).contentType("application/json").content(message))
            .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("AI guide"));
        mvc.perform(post(ENDPOINT).with(marker).with(csrf()).contentType("application/json").content(message))
            .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("Guide"))
            .andExpect(jsonPath("$.answer", containsString("temporarily unavailable")));
        verify(groq, times(2)).text(anyString(), argThat(payload -> payload instanceof Map<?, ?> fields
            && fields.size() == 4 && fields.get("question").equals("Where do I start?")
            && fields.get("previousQuestion").equals("How does OCR work?") && !fields.toString().contains("SCR-one")));
        verifyNoInteractions(workspaces);
    }
}
