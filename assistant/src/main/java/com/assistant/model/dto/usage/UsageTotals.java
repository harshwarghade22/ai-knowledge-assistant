package com.assistant.model.dto.usage;

/** Sums over a workspace's questions; filled by a native query in QuestionRepository. */
public interface UsageTotals {

    long getQuestions();

    long getCachedQuestions();

    long getPromptTokens();

    long getCompletionTokens();
}
