FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY app ./app
EXPOSE 8100
# Needs access to the Docker socket to start sandbox containers; it is never exposed outside the compose network.
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8100"]
