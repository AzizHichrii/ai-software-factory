package com.company.aifactory.llm;

import com.company.aifactory.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LlmConfig {

    private static final Logger log = LoggerFactory.getLogger(LlmConfig.class);

    @Bean
    public LlmClient llmClient(AppProperties props, ObjectProvider<ChatModel> chatModel,
                               @Value("${spring.ai.openai.chat.options.model:gemini}") String model,
                               @Value("${spring.ai.openai.api-key:not-set}") String apiKey,
                               @Value("${spring.ai.openai.base-url:}") String baseUrl) {
        if (props.llm().isMock()) {
            log.warn("LLM provider = mock: agents return deterministic offline answers");
            return new MockLlmClient();
        }
        if (apiKey == null || apiKey.isBlank() || apiKey.equals("not-set")) {
            throw new IllegalStateException("LLM_PROVIDER=" + props.llm().provider() + " requires LLM_API_KEY (or GEMINI_API_KEY)");
        }
        log.info("LLM provider = {}, model = {}, endpoint = {}", props.llm().provider(), model, baseUrl);
        return new SpringAiLlmClient(chatModel.getObject(), model, props.llm().provider());
    }
}
