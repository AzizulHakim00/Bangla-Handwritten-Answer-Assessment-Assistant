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
import org.springframework.mock.web.MockHttpSession;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

    @Test void groqGetsRoleContextWithoutIdentifyingScriptsAndReportsProviderFailures() throws Exception {
        when(groq.assistantEnabled()).thenReturn(true);
        when(workspaces.readWithoutAudit()).thenReturn(new Workspace());
        var answer = new ObjectMapper().createObjectNode().put("answer", "Open the assigned script.");
        when(groq.text(anyString(), any())).thenReturn(answer).thenThrow(new GroqClient.Unavailable(30));
        var marker = user("marker@school.local").roles("MARKER");
        String message = """
            {"topic":"ask","question":"Where do I start?","previousQuestion":"How does OCR work?","scriptId":"SCR-one"}
            """;

        mvc.perform(post(ENDPOINT).with(marker).with(csrf()).contentType("application/json").content(message))
            .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("Groq AI"));
        mvc.perform(post(ENDPOINT).with(marker).with(csrf()).contentType("application/json").content(message))
            .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("AI unavailable"))
            .andExpect(jsonPath("$.answer", containsString("rate limit")));
        verify(groq, times(2)).text(anyString(), argThat(payload -> payload instanceof Map<?, ?> fields
            && fields.get("question").equals("Where do I start?")
            && fields.get("previousQuestion").equals("How does OCR work?") && !fields.toString().contains("SCR-one")));
    }

    @Test void teacherToolReturnsSessionBoundPdfDownloadsInShuffledOrder() throws Exception {
        when(groq.assistantEnabled()).thenReturn(true);
        var mapper = new ObjectMapper();
        when(workspaces.readWithoutAudit()).thenReturn(new Workspace());
        when(groq.text(anyString(), any())).thenReturn(mapper.readTree("""
            {"action":"practice_pack","questions":2,"students":1,"brief":"অষ্টম শ্রেণির বিজ্ঞান"}
            """));
        when(groq.structuredText(anyString(), any(), eq(7500), anyMap())).thenReturn(mapper.readTree("""
            {"title":"বিজ্ঞান অনুশীলন","questions":[
                {"prompt":"পানি কেন প্রয়োজন?","key":"পানি দেহের তাপমাত্রা নিয়ন্ত্রণ করে।"},
                {"prompt":"গাছ কীভাবে খাদ্য তৈরি করে?","key":"গাছ আলো ব্যবহার করে খাদ্য তৈরি করে।"}],
             "students":[["পানি ছাড়া আমরা বাঁচতে পারি না।","পাতা সূর্যের আলো দিয়ে খাবার বানায়।"]]}
            """));
        var teacher = user("teacher@school.local").roles("TEACHER");
        var result = mvc.perform(post(ENDPOINT).with(teacher).with(csrf()).contentType("application/json").content("""
            {"topic":"ask","question":"Create two Bangla questions and a sample student PDF"}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.source").value("Groq AI")).andReturn();
        var links = mapper.readTree(result.getResponse().getContentAsString()).path("links");
        var session = (MockHttpSession) result.getRequest().getSession(false);
        String student = links.get(2).path("href").asText();
        String zip = links.get(3).path("href").asText();
        mvc.perform(get(student).with(teacher).session(session)).andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"));
        mvc.perform(get(student).with(teacher)).andExpect(status().isNotFound());
        mvc.perform(get(student).with(user("marker@school.local").roles("MARKER")).session(session))
            .andExpect(status().isForbidden());
        var response = mvc.perform(get(zip).with(teacher).session(session)).andExpect(status().isOk()).andReturn();
        try (var archive = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(response.getResponse().getContentAsByteArray()))) {
            var names = new java.util.ArrayList<String>();
            for (var entry = archive.getNextEntry(); entry != null; entry = archive.getNextEntry()) {
                names.add(entry.getName());
                if ("ground_truth.json".equals(entry.getName())) {
                    var manifest = mapper.readTree(archive.readAllBytes());
                    org.junit.jupiter.api.Assertions.assertEquals(2, manifest.path("students").get(0).path("answers").get(0).path("question").asInt());
                }
            }
            org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("Bangla_Question_Set.pdf", "Teacher_Answer_Key.pdf", "Student_01.pdf", "ground_truth.json"), names);
        }
    }

    @Test void explicitTeacherGeneratorUsesSelectedCounts() throws Exception {
        when(groq.assistantEnabled()).thenReturn(true);
        var mapper = new ObjectMapper();
        when(groq.structuredText(anyString(), any(), eq(7500), anyMap())).thenReturn(mapper.readTree("""
            {"title":"জলচক্র","questions":[{"prompt":"বৃষ্টি কীভাবে হয়?","key":"মেঘের জলকণা বড় হলে বৃষ্টি হয়।"}],
             "students":[["মেঘ থেকে বৃষ্টি নামে।"],["জলকণা ভারী হলে নিচে পড়ে।"]]}
            """));
        var teacher = user("teacher@school.local").roles("TEACHER");
        mvc.perform(post(ENDPOINT).with(teacher).with(csrf()).contentType("application/json").content("""
            {"topic":"practice","question":"Grade 6 water cycle","questionCount":1,"studentCount":2}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.source").value("Groq AI"))
            .andExpect(jsonPath("$.links.length()").value(5))
            .andExpect(jsonPath("$.links[3].label").value("Student 2 PDF"));
        verify(groq).structuredText(anyString(), argThat(context -> context instanceof Map<?, ?> values
            && Integer.valueOf(1).equals(values.get("questionCount")) && Integer.valueOf(2).equals(values.get("studentCount"))),
            eq(7500), anyMap());
        mvc.perform(post(ENDPOINT).with(teacher).with(csrf()).contentType("application/json").content("""
            {"topic":"practice","questionCount":6,"studentCount":2}
            """)).andExpect(status().isUnprocessableEntity());
    }
}
