FROM python:3.11-slim

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY bridge_server.py .
VOLUME ["/data"]

ENV BRIDGE_DB_PATH=/data/bridge.db
ENV BRIDGE_PORT=8787

EXPOSE 8787
CMD ["uvicorn", "bridge_server:app", "--host", "0.0.0.0", "--port", "8787"]
