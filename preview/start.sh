#!/bin/bash
# Starts PostgreSQL, then the server (which runs the migrations), the web app and the proxy.
# If any of them exits, the container exits, so Dokploy shows the preview as failed.
set -euo pipefail

docker-entrypoint.sh postgres -c listen_addresses=localhost &
until pg_isready --quiet --host=localhost --username=postgres; do sleep 0.5; done

# Dokploy sets DOKPLOY_DEPLOY_URL to the preview's domain.
if [[ -n "${DOKPLOY_DEPLOY_URL:-}" ]]; then
  origin="https://${DOKPLOY_DEPLOY_URL#https://}"
else
  origin="http://localhost:3000"
fi

# Previews hold no real data, so the dev login is on to let reviewers try every role.
PORT=8080 WEB_ORIGIN="$origin" DEV_LOGIN="${DEV_LOGIN:-true}" \
  DB_URL=jdbc:postgresql://localhost:5432/oop DB_USER=postgres DB_PASSWORD=postgres \
  java ${JAVA_OPTS:-} -jar /app/server.jar &

PORT=3001 HOST=127.0.0.1 ORIGIN="$origin" API_URL=http://localhost:8080 BODY_SIZE_LIMIT=3M \
  node /app/web/build &

caddy run --config /app/Caddyfile --adapter caddyfile &

wait -n
exit 1
