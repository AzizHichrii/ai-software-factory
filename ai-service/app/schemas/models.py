from pydantic import BaseModel, Field


class Chunk(BaseModel):
    index: int
    content: str
    section: str | None = None
    page: int | None = None


class ExtractionResult(BaseModel):
    textLength: int
    chunks: list[Chunk]


class AnalysisRequest(BaseModel):
    files: dict[str, str] = Field(default_factory=dict)


class Finding(BaseModel):
    severity: str
    rule: str
    path: str | None = None
    line: int | None = None
    message: str


class AnalysisResult(BaseModel):
    findings: list[Finding]
    metrics: dict[str, float | int]


class EvaluationQuery(BaseModel):
    question: str
    expected: list[str]
    retrieved: list[str]


class EvaluationRequest(BaseModel):
    queries: list[EvaluationQuery]
    k: int = 4
