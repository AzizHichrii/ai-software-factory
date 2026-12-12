"""AI Software Factory - Python service for the processing that benefits from the Python ecosystem:
document extraction/chunking for RAG, static code analysis and retrieval evaluation."""
from fastapi import FastAPI

from app.api.routes.endpoints import internal, router

app = FastAPI(title="AI Software Factory - AI service", version="1.0.0")
app.include_router(router)
app.include_router(internal)
