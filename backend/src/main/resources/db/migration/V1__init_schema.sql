-- AI Software Factory - initial schema (PostgreSQL 16 + pgvector)

CREATE TABLE users (
    id              UUID PRIMARY KEY,
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    first_name      VARCHAR(100) NOT NULL,
    last_name       VARCHAR(100) NOT NULL,
    role            VARCHAR(20)  NOT NULL,
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_attempts INTEGER      NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL
);

CREATE TABLE projects (
    id             UUID PRIMARY KEY,
    owner_id       UUID         NOT NULL REFERENCES users(id),
    name           VARCHAR(120) NOT NULL,
    description    TEXT,
    initial_prompt TEXT         NOT NULL,
    app_type       VARCHAR(30)  NOT NULL,
    target_stack   VARCHAR(120) NOT NULL,
    language       VARCHAR(10)  NOT NULL,
    status         VARCHAR(30)  NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_projects_owner ON projects(owner_id);
CREATE INDEX idx_projects_status ON projects(status);
CREATE INDEX idx_projects_name ON projects(lower(name));

-- Versioned specification documents (requirements, architecture, data model)
CREATE TABLE requirements (
    id                 UUID PRIMARY KEY,
    project_id         UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    version            INTEGER     NOT NULL,
    content            TEXT,
    structured_content TEXT,
    raw_output         TEXT,
    source             VARCHAR(20) NOT NULL,
    status             VARCHAR(30) NOT NULL,
    parent_version     INTEGER,
    execution_id       UUID,
    created_by         UUID REFERENCES users(id),
    created_at         TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_requirements_version UNIQUE (project_id, version)
);

CREATE TABLE architectures (
    id                 UUID PRIMARY KEY,
    project_id         UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    version            INTEGER     NOT NULL,
    content            TEXT,
    structured_content TEXT,
    raw_output         TEXT,
    diagram_source     TEXT,
    source             VARCHAR(20) NOT NULL,
    status             VARCHAR(30) NOT NULL,
    parent_version     INTEGER,
    execution_id       UUID,
    created_by         UUID REFERENCES users(id),
    created_at         TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_architectures_version UNIQUE (project_id, version)
);

CREATE TABLE database_designs (
    id                 UUID PRIMARY KEY,
    project_id         UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    version            INTEGER     NOT NULL,
    content            TEXT,
    structured_content TEXT,
    raw_output         TEXT,
    sql_content        TEXT,
    erd_source         TEXT,
    source             VARCHAR(20) NOT NULL,
    status             VARCHAR(30) NOT NULL,
    parent_version     INTEGER,
    execution_id       UUID,
    created_by         UUID REFERENCES users(id),
    created_at         TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_database_designs_version UNIQUE (project_id, version)
);

CREATE TABLE workflows (
    id                  UUID PRIMARY KEY,
    project_id          UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    status              VARCHAR(30) NOT NULL,
    current_step        VARCHAR(30),
    correction_attempts INTEGER     NOT NULL DEFAULT 0,
    message             TEXT,
    started_at          TIMESTAMPTZ NOT NULL,
    completed_at        TIMESTAMPTZ,
    created_by          UUID REFERENCES users(id)
);
CREATE INDEX idx_workflows_project ON workflows(project_id);

CREATE TABLE agent_executions (
    id             UUID PRIMARY KEY,
    workflow_id    UUID        NOT NULL REFERENCES workflows(id) ON DELETE CASCADE,
    project_id     UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    agent_type     VARCHAR(30) NOT NULL,
    status         VARCHAR(30) NOT NULL,
    input_summary  TEXT,
    output_summary TEXT,
    warnings       TEXT,
    error_message  TEXT,
    model_name     VARCHAR(100),
    prompt_version VARCHAR(50),
    tokens_input   INTEGER,
    tokens_output  INTEGER,
    duration_ms    BIGINT,
    attempt        INTEGER     NOT NULL DEFAULT 1,
    started_at     TIMESTAMPTZ,
    completed_at   TIMESTAMPTZ
);
CREATE INDEX idx_executions_workflow ON agent_executions(workflow_id);

CREATE TABLE artifacts (
    id               UUID PRIMARY KEY,
    project_id       UUID         NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    execution_id     UUID REFERENCES agent_executions(id) ON DELETE SET NULL,
    artifact_type    VARCHAR(30)  NOT NULL,
    name             VARCHAR(255) NOT NULL,
    relative_path    VARCHAR(500) NOT NULL,
    version          INTEGER      NOT NULL,
    storage_path     VARCHAR(1000) NOT NULL,
    content_type     VARCHAR(100) NOT NULL,
    checksum         VARCHAR(64)  NOT NULL,
    size_bytes       BIGINT       NOT NULL,
    producer         VARCHAR(30)  NOT NULL,
    validation_status VARCHAR(20) NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_artifact_path_version UNIQUE (project_id, relative_path, version)
);
CREATE INDEX idx_artifacts_project_version ON artifacts(project_id, version);

CREATE TABLE approvals (
    id          UUID PRIMARY KEY,
    project_id  UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    target_type VARCHAR(30) NOT NULL,
    target_id   UUID        NOT NULL,
    version     INTEGER     NOT NULL,
    reviewer_id UUID        NOT NULL REFERENCES users(id),
    decision    VARCHAR(20) NOT NULL,
    comment     TEXT,
    created_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_approvals_project ON approvals(project_id);

CREATE TABLE test_results (
    id               UUID PRIMARY KEY,
    project_id       UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    execution_id     UUID REFERENCES agent_executions(id) ON DELETE SET NULL,
    code_version     INTEGER     NOT NULL,
    status           VARCHAR(20) NOT NULL,
    backend_compiled BOOLEAN     NOT NULL,
    frontend_built   BOOLEAN,
    total_tests      INTEGER     NOT NULL,
    passed_tests     INTEGER     NOT NULL,
    failed_tests     INTEGER     NOT NULL,
    skipped_tests    INTEGER     NOT NULL,
    duration_ms      BIGINT      NOT NULL,
    details          TEXT,
    logs             TEXT,
    report_path      VARCHAR(1000),
    created_at       TIMESTAMPTZ NOT NULL
);

CREATE TABLE review_reports (
    id             UUID PRIMARY KEY,
    project_id     UUID        NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    execution_id   UUID REFERENCES agent_executions(id) ON DELETE SET NULL,
    code_version   INTEGER     NOT NULL,
    decision       VARCHAR(30) NOT NULL,
    summary        TEXT,
    report_content TEXT        NOT NULL,
    critical_count INTEGER     NOT NULL,
    major_count    INTEGER     NOT NULL,
    warning_count  INTEGER     NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL
);

CREATE TABLE knowledge_documents (
    id                UUID PRIMARY KEY,
    owner_id          UUID         NOT NULL REFERENCES users(id),
    name              VARCHAR(255) NOT NULL,
    source_path       VARCHAR(1000) NOT NULL,
    document_type     VARCHAR(20)  NOT NULL,
    shared            BOOLEAN      NOT NULL DEFAULT FALSE,
    doc_version       INTEGER      NOT NULL DEFAULT 1,
    processing_status VARCHAR(20)  NOT NULL,
    chunk_count       INTEGER      NOT NULL DEFAULT 0,
    error_message     TEXT,
    created_at        TIMESTAMPTZ  NOT NULL
);

CREATE TABLE llm_calls (
    id             UUID PRIMARY KEY,
    execution_id   UUID,
    provider       VARCHAR(30)  NOT NULL,
    model          VARCHAR(100) NOT NULL,
    agent_type     VARCHAR(30)  NOT NULL,
    prompt_name    VARCHAR(80)  NOT NULL,
    prompt_version VARCHAR(20)  NOT NULL,
    duration_ms    BIGINT       NOT NULL,
    tokens_input   INTEGER,
    tokens_output  INTEGER,
    status         VARCHAR(20)  NOT NULL,
    error_message  TEXT,
    created_at     TIMESTAMPTZ  NOT NULL
);

CREATE TABLE audit_logs (
    id          UUID PRIMARY KEY,
    user_id     UUID,
    action      VARCHAR(60)  NOT NULL,
    target_type VARCHAR(40),
    target_id   UUID,
    details     TEXT,
    created_at  TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_audit_user ON audit_logs(user_id, created_at DESC);
