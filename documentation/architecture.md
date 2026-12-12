# Architecture

## Vue logique

```mermaid
flowchart TB
    UI[Angular] -->|JWT / REST| API[Controllers]
    API --> SVC[Services : projets, specs, workflow, artefacts, RAG]
    SVC --> WF[WorkflowService]
    WF -->|@Async après commit| ENG[WorkflowEngine = Agent Orchestrator]
    ENG --> AG[Agents]
    AG --> SO[StructuredOutputService : appel → JSON → validation → 1 réparation]
    SO --> LLMS[LlmService : timeout, retries + backoff, journalisation]
    LLMS --> CL{LlmClient}
    CL -->|gemini| SAI["Spring AI ChatModel → Gemini (endpoint OpenAI-compatible)"]
    CL -->|mock| MOCK[MockLlmClient déterministe]
    AG --> RAG[RagService → EmbeddingService → pgvector]
    AG --> ART[ArtifactService : versions de code, hash, chemins validés]
    AG --> RUNC[RunnerClient] --> RUN[Runner FastAPI] --> DOCKER[(Docker)]
    AG --> PYC[AiServiceClient] --> PY[FastAPI ai-service]
```

## Workflow et états

```mermaid
stateDiagram-v2
    [*] --> REQUIREMENTS
    REQUIREMENTS --> WAITING_FOR_INPUT: besoin trop vague (score < 40)
    REQUIREMENTS --> WAITING_FOR_APPROVAL
    WAITING_FOR_INPUT --> REQUIREMENTS: instructions + régénération
    WAITING_FOR_APPROVAL --> ARCHITECTURE: exigences validées
    ARCHITECTURE --> WAITING_FOR_APPROVAL
    WAITING_FOR_APPROVAL --> DATABASE: architecture validée
    DATABASE --> WAITING_FOR_APPROVAL
    WAITING_FOR_APPROVAL --> CODE_GENERATION: modèle validé
    CODE_GENERATION --> TESTING
    TESTING --> REVIEW
    REVIEW --> CORRECTION: NEEDS_REVISION corrigible (max 2)
    CORRECTION --> TESTING: correction appliquée (nouvelle version)
    REVIEW --> COMPLETED
    CORRECTION --> COMPLETED: aucune correction sûre
```

- **Règle d'or** : seul `WorkflowEngine` change l'état du workflow ; un agent reçoit un `AgentContext` et renvoie un `AgentOutcome` normalisé (résumé, avertissements, tokens, modèle, version de prompt, données).
- Chaque exécution d'agent est historisée (`agent_executions`) avec statut `PENDING / RUNNING / WAITING_FOR_APPROVAL / COMPLETED / FAILED / CANCELLED / RETRYING`.
- Les générations sont asynchrones : l'API renvoie l'identifiant du workflow (HTTP 202) et le frontend interroge l'état toutes les 2 s.
- Modifier/valider une version amont marque les livrables aval comme `OBSOLETE`.

## Choix techniques (ADR)

| ADR | Décision | Justification |
|---|---|---|
| 001 | Monolithe modulaire Spring Boot + services Python ciblés | Périmètre PFE, intégration simple ; Python limité à ce qui en bénéficie (extraction PDF/DOCX, analyse, métriques) |
| 002 | Gemini via l'endpoint OpenAI-compatible de Spring AI, derrière l'interface `LlmClient` | Changer de fournisseur = changer la configuration ; mode `mock` pour démo et tests |
| 003 | Génération de code par gabarits déterministes à partir du modèle de données validé | Code compilable et cohérent ; le LLM sert aux étapes qui demandent du raisonnement (exigences, architecture, modèle, résumé de revue, correction) |
| 004 | Décision de revue calculée par des règles déterministes | Un LLM ne peut pas déclarer un code correct/sécurisé ; compilation, tests et contrôles priment |
| 005 | Exécution du code généré par un service `runner` dédié | Le backend n'a jamais accès au socket Docker ; sandboxes sans réseau, non-root, limites CPU/mémoire/pids/temps |
| 006 | Images sandbox avec dépendances pré-téléchargées | Permet `mvn -o test` et `ng build` sans réseau |
| 007 | pgvector (cosine, HNSW) avec embeddings 768 dimensions | Une seule base ; Gemini embeddings tronqués (Matryoshka) puis normalisés |
| 008 | Versions de code immuables (v1, v2, …) | Traçabilité, comparaison, retour arrière après correction dégradante |

## Modèle de données de la plateforme

`users`, `projects`, `requirements`, `architectures`, `database_designs`, `workflows`, `agent_executions`, `artifacts`, `approvals`, `test_results`, `review_reports`, `knowledge_documents`, `document_chunks` (pgvector), `llm_calls` (observabilité), `audit_logs`. Migrations : `backend/src/main/resources/db/migration`.
