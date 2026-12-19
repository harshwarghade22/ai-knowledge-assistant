package com.assistant.repository;

import com.assistant.model.Question;
import com.assistant.model.dto.usage.UsageTotals;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface QuestionRepository extends JpaRepository<Question, UUID> {

    Page<Question> findByWorkspaceId(UUID workspaceId, Pageable pageable);

    @Query(value = """
            SELECT count(*)                                AS questions,
                   count(*) FILTER (WHERE cached)          AS cachedQuestions,
                   coalesce(sum(prompt_tokens), 0)         AS promptTokens,
                   coalesce(sum(completion_tokens), 0)     AS completionTokens
            FROM questions
            WHERE workspace_id = :workspaceId AND created_at >= :from AND created_at < :to""", nativeQuery = true)
    UsageTotals usageTotals(@Param("workspaceId") UUID workspaceId, @Param("from") Instant from, @Param("to") Instant to);
}
