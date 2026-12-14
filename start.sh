#!/usr/bin/env bash
set -e

[ -f .env ] || cp .env.example .env
set -a
. ./.env
set +a

if command -v docker >/dev/null 2>&1; then
  compose_cmd="docker compose"
elif command -v podman-compose >/dev/null 2>&1; then
  compose_cmd="podman-compose"
else
  compose_cmd="podman compose"
fi

$compose_cmd up -d

echo "Waiting for Postgres..."
for _ in $(seq 1 30); do
  if $compose_cmd exec -T postgres pg_isready -U "${DB_USER:-smartbus}" -d "${DB_NAME:-smartbus}" >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

./mvnw verify
java -jar server/target/smartbus-server-0.1.0-SNAPSHOT.jar &
server_pid=$!
trap 'kill "$server_pid" 2>/dev/null || true' EXIT

backend_url="http://localhost:${SERVER_PORT:-8080}"
echo "Waiting for backend at ${backend_url}/actuator/health..."
ready=0
for _ in $(seq 1 60); do
  if ! kill -0 "$server_pid" 2>/dev/null; then
    echo "Backend exited unexpectedly." >&2
    exit 1
  fi
  if curl -fsS "${backend_url}/actuator/health" >/dev/null 2>&1; then
    ready=1
    break
  fi
  sleep 1
done

if [ "$ready" -ne 1 ]; then
  echo "Backend did not become ready at ${backend_url}/actuator/health." >&2
  exit 1
fi

cd frontend
npm install
VITE_BACKEND_URL="$backend_url" npm run dev
