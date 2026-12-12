from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile

from app.core.config import MAX_ANALYSIS_FILES, MAX_UPLOAD_BYTES
from app.core.security import require_internal_token
from app.schemas.models import AnalysisRequest, AnalysisResult, EvaluationRequest, ExtractionResult
from app.services import code_analysis, document_processing, evaluation

router = APIRouter()
internal = APIRouter(prefix="/internal", dependencies=[Depends(require_internal_token)])


@router.get("/health")
def health() -> dict:
    return {"status": "UP"}


@internal.post("/document-extraction", response_model=ExtractionResult)
async def document_extraction(file: UploadFile = File(...), chunk_size: int = Form(800),
                              chunk_overlap: int = Form(120)) -> ExtractionResult:
    data = await file.read(MAX_UPLOAD_BYTES + 1)
    if len(data) > MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="file too large")
    try:
        blocks = document_processing.extract_blocks(file.filename or "document.txt", data)
    except document_processing.ExtractionError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    chunks = document_processing.chunk(blocks, chunk_size, chunk_overlap)
    return ExtractionResult(textLength=sum(len(b[0]) for b in blocks), chunks=chunks)


@internal.post("/code-analysis", response_model=AnalysisResult)
def code_analysis_endpoint(request: AnalysisRequest) -> AnalysisResult:
    if len(request.files) > MAX_ANALYSIS_FILES:
        raise HTTPException(status_code=413, detail="too many files")
    return AnalysisResult(**code_analysis.analyze(request.files))


@internal.post("/evaluation")
def evaluation_endpoint(request: EvaluationRequest) -> dict:
    return evaluation.evaluate([q.model_dump() for q in request.queries], request.k)
