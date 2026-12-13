package com.company.aifactory.llm;

import com.company.aifactory.llm.LlmModels.LlmRequest;
import com.company.aifactory.llm.LlmModels.LlmResponse;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;

/** Calls an OpenAI-compatible provider (Gemini, Meta Llama API, OpenAI...) through the Spring AI ChatModel. */
public class SpringAiLlmClient implements LlmClient {

    private final ChatModel chatModel;
    private final String model;
    private final String provider;

    public SpringAiLlmClient(ChatModel chatModel, String model, String provider) {
        this.chatModel = chatModel;
        this.model = model;
        this.provider = provider;
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        try {
            ChatResponse response = chatModel.call(new Prompt(List.of(
                    new SystemMessage(request.system()), new UserMessage(request.user()))));
            if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
                throw new LlmException("Empty response from provider", true);
            }
            String text = response.getResult().getOutput().getText();
            if (text == null || text.isBlank()) throw new LlmException("Empty response from provider", true);
            Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
            Integer in = usage == null ? null : usage.getPromptTokens();
            Integer out = usage == null ? null : usage.getCompletionTokens();
            return new LlmResponse(text, in, out, model);
        } catch (HttpClientErrorException e) {
            int code = e.getStatusCode().value();
            if (code == 401 || code == 403) throw new LlmException("LLM authentication failed - check LLM_API_KEY", false, e);
            if (code == 429) throw new LlmException("LLM rate limit reached", true, e);
            if (code == 400 && e.getResponseBodyAsString().contains("token")) {
                throw new LlmException("Context too large for the model", false, e);
            }
            throw new LlmException("LLM request rejected (" + code + ")", false, e);
        } catch (HttpServerErrorException | ResourceAccessException e) {
            throw new LlmException("LLM provider unavailable", true, e);
        } catch (LlmException e) {
            throw e;
        } catch (NonTransientAiException e) {
            throw new LlmException("LLM provider rejected the request: " + describe(e), false, e);
        } catch (TransientAiException e) {
            throw new LlmException("LLM provider temporarily unavailable: " + describe(e), true, e);
        } catch (RuntimeException e) {
            throw new LlmException("LLM call failed: " + e.getClass().getSimpleName(), true, e);
        }
    }

    /** Provider error without secrets, short enough for the UI. */
    static String describe(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        m = m.replaceAll("(?i)(key=|api[_-]?key[\"':= ]+)[A-Za-z0-9._-]+", "$1***").replaceAll("\\s+", " ");
        return m.length() > 300 ? m.substring(0, 300) + "…" : m;
    }

    @Override
    public String provider() {
        return provider;
    }

    @Override
    public String model() {
        return model;
    }
}
