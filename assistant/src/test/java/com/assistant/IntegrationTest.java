package com.assistant;

import com.assistant.config.FakeChatConfig;
import com.assistant.config.FakeEmbeddingConfig;
import com.assistant.config.TestcontainersConfig;
import com.assistant.constant.QueueNames;
import com.jayway.jsonpath.JsonPath;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base for tests that run the whole app against real containers. All subclasses share one
 * Spring context and one set of containers. Skipped when Docker is not available.
 * Embeddings and the chat model are faked ({@link FakeEmbeddingConfig}, {@link FakeChatConfig}), so tests need neither Ollama nor OpenAI.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "spring.ai.openai.api-key=test-key",
        "app.jwt.secret=test-secret-0123456789abcdef0123456789abcdef",
        "app.qa.rate-limit-per-minute=5"
})
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FakeEmbeddingConfig.class, FakeChatConfig.class})
public abstract class IntegrationTest {

    protected static final String PASSWORD = "correct-horse-battery";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected RabbitTemplate rabbitTemplate;

    /** A fresh email per call, so tests never collide in the shared database. */
    protected static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    protected void register(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isCreated());
    }

    /** Logs in and returns the raw token response JSON. */
    protected String login(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Registers a new user and returns an "Authorization" header value for them. */
    protected String newUserBearer(String email) throws Exception {
        register(email);
        return "Bearer " + JsonPath.read(login(email), "$.accessToken");
    }

    protected static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}""".formatted(email, password);
    }

    // ---------- workspaces and documents ----------

    /** Creates a workspace (the caller becomes its admin) and returns its ID. */
    protected String createWorkspace(String bearer) throws Exception {
        String body = mockMvc.perform(post("/api/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Docs team\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    protected ResultActions upload(String bearer, String workspaceId, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart(documentsUrl(workspaceId)).file(file)
                .header(HttpHeaders.AUTHORIZATION, bearer));
    }

    protected static String documentsUrl(String workspaceId) {
        return "/api/workspaces/" + workspaceId + "/documents";
    }

    protected static MockMultipartFile markdown(String name, String text) {
        return new MockMultipartFile("file", name, "text/markdown", text.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Drains the ingestion queue looking for this document's message. Other tests' messages are
     * consumed along the way, which is fine because no listener runs in tests (it needs the
     * local or worker profile), so nothing else reads the queue.
     */
    protected boolean queuedMessageFor(String documentId) {
        for (int i = 0; i < 200; i++) {
            Message message = rabbitTemplate.receive(QueueNames.INGESTION_QUEUE, 2_000);
            if (message == null) {
                return false;
            }
            String json = new String(message.getBody(), StandardCharsets.UTF_8);
            if (documentId.equals(JsonPath.read(json, "$.documentId"))) {
                return true;
            }
        }
        return false;
    }
}
