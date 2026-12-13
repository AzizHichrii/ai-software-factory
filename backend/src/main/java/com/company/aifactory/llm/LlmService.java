package com.company.aifactory.llm;

import com.company.aifactory.config.AppProperties;
import com.company.aifactory.llm.LlmModels.LlmRequest;
import com.company.aifactory.llm.LlmModels.LlmResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.*;

/** Gateway to the configured provider: timeout, bounded retries with backoff, and call logging. */
@Service
public class LlmService {

    private static final Logger log = LoggerFactory.getLogger(LlmService.class);

    private final LlmClient client;
    private final LlmCallRepository calls;
    private final AppProperties.Llm props;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "llm-call");
        t.setDaemon(true);
        return t;
    });

    public LlmService(LlmClient client, LlmCallRepository calls, AppProperties properties) {
        this.client = client;
        this.calls = calls;
        this.props = properties.llm();
    }

    public String provider() {
        return client.provider();
    }

    public String model() {
        return client.model();
    }

    public LlmResponse call(LlmRequest request) {
        if (request.system().length() + request.user().length() > props.maxInputChars()) {
            throw new LlmException("Input exceeds the context budget (" + props.maxInputChars() + " characters)", false);
        }
        LlmException last = null;
        for (int attempt = 1; attempt <= Math.max(1, props.maxRetries()); attempt++) {
            long start = System.currentTimeMillis();
            try {
                Future<LlmResponse> future = executor.submit(() -> client.complete(request));
                LlmResponse response = future.get(props.timeoutSeconds(), TimeUnit.SECONDS);
                logCall(request, System.currentTimeMillis() - start, response, "SUCCESS", null);
                return response;
            } catch (TimeoutException e) {
                last = new LlmException("LLM call timed out after " + props.timeoutSeconds() + "s", true, e);
            } catch (ExecutionException e) {
                last = e.getCause() instanceof LlmException le ? le
                        : new LlmException("LLM call failed", true, e.getCause());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LlmException("LLM call interrupted", false, e);
            }
            logCall(request, System.currentTimeMillis() - start, null, "FAILED", last.getMessage());
            log.warn("LLM call {} / {} failed (attempt {}): {}", request.agent(), request.promptName(), attempt, last.getMessage());
            if (!last.isRetryable()) break;
            log.warn("LLM attempt {} failed ({}), retrying", attempt, last.getMessage());
            sleep(1000L * (1L << (attempt - 1)));
        }
        throw last;
    }

    private void logCall(LlmRequest request, long duration, LlmResponse response, String status, String error) {
        try {
            LlmCall call = new LlmCall();
            call.setExecutionId(request.executionId());
            call.setProvider(client.provider());
            call.setModel(response != null && response.model() != null ? response.model() : client.model());
            call.setAgentType(request.agent().name());
            call.setPromptName(request.promptName());
            call.setPromptVersion(request.promptVersion());
            call.setDurationMs(duration);
            call.setTokensInput(response == null ? null : response.tokensInput());
            call.setTokensOutput(response == null ? null : response.tokensOutput());
            call.setStatus(status);
            call.setErrorMessage(error);
            calls.save(call);
        } catch (RuntimeException e) {
            log.warn("Could not record LLM call: {}", e.getMessage());
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
