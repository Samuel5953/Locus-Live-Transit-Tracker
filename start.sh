#!/usr/bin/env bash
set -e

[ -f .env ] || cp .env.example .env
compose_cmd="podman compose"
command -v docker >/dev/null 2>&1 && compose_cmd="docker compose"
command -v podman-compose >/dev/null 2>&1 && compose_cmd="podman-compose"
$compose_cmd up -d
./mvnw verify
java -jar server/target/smartbus-server-0.1.0-SNAPSHOT.jar &
server_pid=$!
trap 'kill "$server_pid"' EXIT
cd frontend
npm install
VITE_BACKEND_URL=http://localhost:8080 npm run dev
