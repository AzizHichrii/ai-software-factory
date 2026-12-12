"""Text extraction, cleaning and chunking for the RAG ingestion pipeline (section 8.3 / 8.4)."""
import io
import re
import unicodedata

from docx import Document
from pypdf import PdfReader

SUPPORTED = {"md", "txt", "pdf", "docx"}


class ExtractionError(ValueError):
    pass


def extract_blocks(filename: str, data: bytes) -> list[tuple[str, int | None]]:
    """Returns (text, page) blocks. Pages are known for PDF only."""
    ext = filename.rsplit(".", 1)[-1].lower() if "." in filename else ""
    if ext not in SUPPORTED:
        raise ExtractionError(f"unsupported format '{ext}'")
    if ext in ("md", "txt"):
        try:
            return [(data.decode("utf-8"), None)]
        except UnicodeDecodeError:
            return [(data.decode("latin-1"), None)]
    if ext == "pdf":
        try:
            reader = PdfReader(io.BytesIO(data))
        except Exception as exc:  # noqa: BLE001 - any parser error means an invalid file
            raise ExtractionError("invalid PDF") from exc
        return [(page.extract_text() or "", i + 1) for i, page in enumerate(reader.pages)]
    try:
        doc = Document(io.BytesIO(data))
    except Exception as exc:  # noqa: BLE001
        raise ExtractionError("invalid DOCX") from exc
    lines = []
    for p in doc.paragraphs:
        style = (p.style.name or "").lower() if p.style is not None else ""
        if style.startswith("heading") and p.text.strip():
            level = re.findall(r"\d+", style)
            lines.append("#" * int(level[0] if level else 1) + " " + p.text.strip())
        else:
            lines.append(p.text)
    return [("\n".join(lines), None)]


def clean(text: str) -> str:
    text = unicodedata.normalize("NFC", text)
    text = re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]", " ", text)
    text = re.sub(r"[ \t]+", " ", text)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def chunk(blocks: list[tuple[str, int | None]], size: int = 800, overlap: int = 120) -> list[dict]:
    """Paragraph-aware chunking that keeps the current Markdown section title as metadata."""
    size = max(200, min(size, 4000))
    overlap = max(0, min(overlap, size // 2))
    chunks: list[dict] = []
    section: str | None = None
    for raw, page in blocks:
        text = clean(raw)
        if not text:
            continue
        buffer = ""
        buffer_section = section
        for paragraph in re.split(r"\n\s*\n", text):
            paragraph = paragraph.strip()
            if not paragraph:
                continue
            heading = re.match(r"^(#{1,6})\s+(.*)", paragraph)
            if heading:
                section = heading.group(2).strip()[:200]
            pieces = [paragraph[i:i + size] for i in range(0, len(paragraph), size)] if len(paragraph) > size else [paragraph]
            for piece in pieces:
                if buffer and len(buffer) + len(piece) + 2 > size:
                    chunks.append({"content": buffer, "section": buffer_section, "page": page})
                    tail = buffer[-overlap:] if overlap else ""
                    buffer = (tail + "\n\n" + piece).strip() if tail else piece
                    buffer_section = section
                else:
                    if not buffer:
                        buffer_section = section
                    buffer = (buffer + "\n\n" + piece).strip()
        if buffer:
            chunks.append({"content": buffer, "section": buffer_section, "page": page})
    return [{"index": i, **c} for i, c in enumerate(chunks)]
