package com.assistant.controller;

import com.assistant.IntegrationTest;
import com.assistant.config.FakeChatConfig.FakeChatModel;
import com.assistant.service.IngestionService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Embeddings are fake (random but fixed per text), so in these tests a chunk is found through
 * keyword search; the vector half of hybrid search is covered against real Ollama in manual testing.
 */
class QuestionControllerTests extends IntegrationTest {

    private static final String RUNBOOK = "# Runbook\n\nRestart the worker with `make restart` when the queue backs up.\n";
    private static final String NO_ANSWER = "I don't know based on the uploaded documents.";

    @Autowired
    private IngestionService ingestionService;

    @Autowired
    private FakeChatModel chatModel;

    @Test
    void answerStreamsInPiecesAndEndsWithCitations() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        addDocument(admin, workspaceId, "runbook.md", RUNBOOK);

        List<Event> events = ask(admin, workspaceId, "How do I restart the worker?");

        assertThat(events).filteredOn(e -> e.name().equals("token"))
                .extracting(e -> (String) JsonPath.read(e.data(), "$.text"))
                .containsExactly("Restart it with ", "make restart [1].");
        String done = last(events, "done");
        assertThat((String) JsonPath.read(done, "$.answer")).isEqualTo(FakeChatModel.ANSWER);
        assertThat((Boolean) JsonPath.read(done, "$.cached")).isFalse();
        assertThat((List<String>) JsonPath.read(done, "$.citations[*].fileName")).containsExactly("runbook.md");
        assertThat((Integer) JsonPath.read(done, "$.citations[0].number")).isEqualTo(1);
        assertThat((String) JsonPath.read(done, "$.citations[0].snippet")).contains("make restart");
        assertThat(chatModel.lastPrompt()).contains("<source number=\"1\" document=\"runbook.md\">")
                .contains("Question: How do I restart the worker?");
    }

    @Test
    void unrelatedQuestionGetsIDontKnowWithoutCallingTheModel() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        addDocument(admin, workspaceId, "runbook.md", RUNBOOK);
        int callsBefore = chatModel.calls();

        String done = last(ask(admin, workspaceId, "What is the capital of France?"), "done");

        assertThat((String) JsonPath.read(done, "$.answer")).isEqualTo(NO_ANSWER);
        assertThat((List<?>) JsonPath.read(done, "$.citations")).isEmpty();
        assertThat(chatModel.calls()).isEqualTo(callsBefore);
    }

    @Test
    void searchNeverUsesAnotherWorkspacesDocuments() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        addDocument(admin, createWorkspace(admin), "runbook.md", RUNBOOK);
        String otherWorkspace = createWorkspace(admin);

        String done = last(ask(admin, otherWorkspace, "How do I restart the worker?"), "done");

        assertThat((String) JsonPath.read(done, "$.answer")).isEqualTo(NO_ANSWER);
    }

    @Test
    void repeatedQuestionIsServedFromCacheUntilDocumentsChange() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        addDocument(admin, workspaceId, "runbook.md", RUNBOOK);

        ask(admin, workspaceId, "How do I restart the worker?");
        int callsAfterFirst = chatModel.calls();
        String second = last(ask(admin, workspaceId, "  how do I RESTART the worker  "), "done");

        assertThat((Boolean) JsonPath.read(second, "$.cached")).isTrue();
        assertThat((String) JsonPath.read(second, "$.answer")).isEqualTo(FakeChatModel.ANSWER);
        assertThat((List<String>) JsonPath.read(second, "$.citations[*].fileName")).containsExactly("runbook.md");
        assertThat(chatModel.calls()).isEqualTo(callsAfterFirst);

        addDocument(admin, workspaceId, "oncall.md", "# On-call\n\nPage the on-call engineer if the worker restart fails.\n");
        String third = last(ask(admin, workspaceId, "How do I restart the worker?"), "done");

        assertThat((Boolean) JsonPath.read(third, "$.cached")).as("cache cleared by the new document").isFalse();
        assertThat(chatModel.calls()).isEqualTo(callsAfterFirst + 1);
    }

    @Test
    void modelFailureEndsTheStreamWithAnErrorEvent() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        addDocument(admin, workspaceId, "runbook.md", RUNBOOK);

        List<Event> events = ask(admin, workspaceId, "Will the worker restart " + FakeChatModel.FAIL_TRIGGER + "?");

        assertThat(events).extracting(Event::name).doesNotContain("done");
        assertThat((String) JsonPath.read(last(events, "error"), "$.code")).isEqualTo("ANSWER_UNAVAILABLE");
    }

    @Test
    void historyListsQuestionsNewestFirstWithCitations() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        addDocument(admin, workspaceId, "runbook.md", RUNBOOK);
        ask(admin, workspaceId, "What is the capital of France?");
        ask(admin, workspaceId, "How do I restart the worker?");

        mockMvc.perform(get(questionsUrl(workspaceId)).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].question").value("How do I restart the worker?"))
                .andExpect(jsonPath("$.content[0].citations[0].fileName").value("runbook.md"))
                .andExpect(jsonPath("$.content[0].promptTokens").value(FakeChatModel.PROMPT_TOKENS))
                .andExpect(jsonPath("$.content[1].answer").value(NO_ANSWER));
    }

    @Test
    void usageAddsUpTokensAndCost() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        addDocument(admin, workspaceId, "runbook.md", RUNBOOK);
        ask(admin, workspaceId, "How do I restart the worker?");
        ask(admin, workspaceId, "How do I restart the worker?"); // cached: no tokens

        // 120 input tokens at $0.75/M + 15 output tokens at $4.50/M = $0.0001575, rounded to 6 places
        mockMvc.perform(get("/api/workspaces/" + workspaceId + "/usage").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions").value(2))
                .andExpect(jsonPath("$.cachedQuestions").value(1))
                .andExpect(jsonPath("$.promptTokens").value(FakeChatModel.PROMPT_TOKENS))
                .andExpect(jsonPath("$.completionTokens").value(FakeChatModel.COMPLETION_TOKENS))
                .andExpect(jsonPath("$.estimatedCostUsd").value(0.000158));
    }

    @Test
    void questionsPerWorkspaceAreRateLimited() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        for (int i = 0; i < 5; i++) { // the test limit is 5 a minute
            ask(admin, workspaceId, "Question number " + i);
        }

        postQuestion(admin, workspaceId, "One too many")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    void outsidersAndBlankQuestionsAreRejectedBeforeStreaming() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String workspaceId = createWorkspace(admin);
        String outsider = newUserBearer(uniqueEmail());

        postQuestion(outsider, workspaceId, "How do I restart the worker?")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));
        postQuestion(admin, workspaceId, "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get(questionsUrl(workspaceId)).header(HttpHeaders.AUTHORIZATION, outsider))
                .andExpect(status().isNotFound());
    }

    // ---------- helpers ----------

    private record Event(String name, String data) {
    }

    /** Uploads a Markdown file and ingests it straight away (no listener runs in tests). */
    private void addDocument(String bearer, String workspaceId, String name, String text) throws Exception {
        String body = upload(bearer, workspaceId, markdown(name, text))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        ingestionService.ingest(UUID.fromString(JsonPath.read(body, "$.id")));
    }

    private ResultActions postQuestion(String bearer, String workspaceId, String question) throws Exception {
        return mockMvc.perform(post(questionsUrl(workspaceId))
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\": " + quote(question) + "}"));
    }

    /** Asks and waits for the stream to finish, returning its events in order. */
    private List<Event> ask(String bearer, String workspaceId, String question) throws Exception {
        MvcResult result = postQuestion(bearer, workspaceId, question)
                .andExpect(request().asyncStarted())
                .andReturn();
        String body = "";
        for (int i = 0; i < 100 && !body.contains("event:done") && !body.contains("event:error"); i++) {
            Thread.sleep(100);
            body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        }
        List<Event> events = new ArrayList<>();
        for (String block : body.split("\n\n")) {
            String name = null;
            StringBuilder data = new StringBuilder();
            for (String line : block.split("\n")) {
                if (line.startsWith("event:")) {
                    name = line.substring("event:".length());
                } else if (line.startsWith("data:")) {
                    data.append(line.substring("data:".length()));
                }
            }
            if (name != null) {
                events.add(new Event(name, data.toString()));
            }
        }
        assertThat(events).as("stream finished").extracting(Event::name).containsAnyOf("done", "error");
        return events;
    }

    private static String last(List<Event> events, String name) {
        return events.stream().filter(e -> e.name().equals(name)).reduce((a, b) -> b).orElseThrow().data();
    }

    private static String questionsUrl(String workspaceId) {
        return "/api/workspaces/" + workspaceId + "/questions";
    }

    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
