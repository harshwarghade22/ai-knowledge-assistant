package com.assistant.config;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Replaces OpenAI in tests with a model that streams a fixed answer citing source [1]. */
@TestConfiguration(proxyBeanMethods = false)
public class FakeChatConfig {

    @Bean
    @Primary
    FakeChatModel fakeChatModel() {
        return new FakeChatModel();
    }

    public static class FakeChatModel implements ChatModel {

        public static final String ANSWER = "Restart it with make restart [1].";
        /** A question containing this makes the fake model fail, to test error handling. */
        public static final String FAIL_TRIGGER = "explode";
        public static final int PROMPT_TOKENS = 120;
        public static final int COMPLETION_TOKENS = 15;

        private final AtomicInteger calls = new AtomicInteger();
        private volatile String lastPrompt = "";

        public int calls() {
            return calls.get();
        }

        public String lastPrompt() {
            return lastPrompt;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            throw new UnsupportedOperationException("The app only streams answers");
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            calls.incrementAndGet();
            lastPrompt = prompt.getContents();
            if (lastPrompt.contains(FAIL_TRIGGER)) {
                return Flux.error(new IllegalStateException("Model unavailable"));
            }
            return Flux.just(
                    text("Restart it with "),
                    text("make restart [1]."),
                    new ChatResponse(List.of(), ChatResponseMetadata.builder()
                            .usage(new DefaultUsage(PROMPT_TOKENS, COMPLETION_TOKENS)).build()));
        }

        private static ChatResponse text(String piece) {
            return new ChatResponse(List.of(new Generation(new AssistantMessage(piece))));
        }
    }
}
