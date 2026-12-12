import os

INTERNAL_TOKEN = os.getenv("INTERNAL_TOKEN", "dev-internal-token")
MAX_UPLOAD_BYTES = int(os.getenv("MAX_UPLOAD_BYTES", str(5 * 1024 * 1024)))
MAX_ANALYSIS_FILES = 2000
