package com.example.payment.demoFraudInvestigation.fraudcase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Proves case-scoped chat memory end to end through the REST API with an offline model. */
@SpringBootTest(properties = "capstone.processor-mode=llm")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CaseChatLlmModeIntegrationTest {
    static final StubChatModel MODEL = new StubChatModel(p -> "Noted.");

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        StubChatModel chatModel() {
            return MODEL;
        }
    }

    @Autowired MockMvc mvc;

    private String create() throws Exception {
        String res = mvc.perform(post("/api/cases").contentType(MediaType.APPLICATION_JSON).content(FraudCaseApiIntegrationTest.SAMPLE))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(res, "$.summary.caseId");
    }

    private void chat(String caseId, String q) throws Exception {
        mvc.perform(post("/api/cases/" + caseId + "/chat").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"" + q + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modelUsed").value(true)).andExpect(jsonPath("$.answer").value("Noted."));
    }

    @Test
    void t08_factFromCaseAIsNeverSentToTheModelForCaseB() throws Exception {
        String a = create(), b = create();
        chat(a, "Remember that the branch code is Zorblax-77");
        int before = MODEL.prompts.size();
        chat(b, "What was the branch code?");
        assertThat(MODEL.prompts.get(before).getContents()).doesNotContain("Zorblax-77");
        chat(a, "What was the branch code?");
        assertThat(MODEL.prompts.get(before + 1).getContents()).contains("Zorblax-77");
        assertThat(MODEL.prompts.get(before).getContents()).contains(b).doesNotContain(a);
    }
}
