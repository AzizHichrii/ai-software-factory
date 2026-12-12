package com.company.aifactory.llm;

import com.company.aifactory.llm.LlmModels.LlmRequest;
import com.company.aifactory.llm.LlmModels.LlmResponse;

/** Provider abstraction so agents never depend on a specific vendor. */
public interface LlmClient {

    LlmResponse complete(LlmRequest request);

    String provider();

    String model();
}
