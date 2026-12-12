package com.company.aifactory.llm;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

public interface LlmCallRepository extends JpaRepository<LlmCall, UUID> {
    long countByStatus(String status);

    @Query("select coalesce(sum(c.tokensInput), 0) from LlmCall c")
    long sumTokensInput();

    @Query("select coalesce(sum(c.tokensOutput), 0) from LlmCall c")
    long sumTokensOutput();
}
