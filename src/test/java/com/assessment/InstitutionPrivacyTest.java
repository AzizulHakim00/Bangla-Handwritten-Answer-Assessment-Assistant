package com.assessment;

import com.assessment.config.InstitutionAccounts;
import com.assessment.controller.AssessmentApi;
import com.assessment.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InstitutionPrivacyTest {
    @Test void pilotCannotStoreAnUncoveredPage() throws Exception {
        var env = new MockEnvironment().withProperty("ASSESSMENT_PILOT","true")
            .withProperty("ASSESSMENT_REQUIRE_ANONYMIZATION","false");
        for (String role : List.of("TEACHER","MARKER","MODERATOR"))
            env.setProperty(role+"_PASSWORD","test-only-credential-"+role);
        var accounts = new InstitutionAccounts(env);
        assertTrue(accounts.maskingRequired());
        var docs = mock(DocumentService.class);
        var service = mock(WorkspaceService.class);
        var api = new AssessmentApi(service, docs, mock(ArtifactSigner.class), accounts);
        var file = new MockMultipartFile("files","a.pdf","application/pdf","%PDF-1.7 synthetic".getBytes());
        when(docs.validate(any(),eq("application/pdf"))).thenReturn(2);
        for (String regions : List.of("", "1,0,0,25,20")) {
            var error = assertThrows(ResponseStatusException.class, () ->
                api.upload(1,"E",List.of(file),0,regions,true,null,null,null,null,null,()->"teacher"));
            assertEquals(400,error.getStatusCode().value());
        }
        verify(docs,times(2)).validate(any(),eq("application/pdf"));
        verify(docs,never()).store(any(),any());
        verifyNoInteractions(service);
    }
}
