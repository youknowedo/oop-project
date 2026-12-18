#!/bin/bash
# Starts PostgreSQL, then the server (which runs the migrations), loads the demo data and starts
# the web app and the proxy.
# If any of them exits, the container exits, so Dokploy shows the preview as failed.
set -euo pipefail

docker-entrypoint.sh postgres -c listen_addresses=localhost &
until pg_isready --quiet --host=localhost --username=postgres; do sleep 0.5; done

# Dokploy sets DOKPLOY_DEPLOY_URL to the preview's domain.
if [[ -n "${DOKPLOY_DEPLOY_URL:-}" ]]; then
  origin="https://${DOKPLOY_DEPLOY_URL#https://}"
else
  origin="http://localhost:3000"
  export PROTOCOL_HEADER=x-forwarded-proto
fi

# Previews hold no real data, so the dev login is on to let reviewers try every role.
PORT=8080 WEB_ORIGIN="$origin" DEV_LOGIN="${DEV_LOGIN:-true}" \
  DB_URL=jdbc:postgresql://localhost:5432/oop DB_USER=postgres DB_PASSWORD=postgres \
  java ${JAVA_OPTS:-} -jar /app/server.jar &
server=$!

# The server listens only once the migrations have run, so the tables exist from here on.
until (echo > /dev/tcp/localhost/8080) 2> /dev/null; do
  kill -0 "$server"
  sleep 0.5
done
psql --host=localhost --username=postgres --dbname=oop --quiet \
  --set=ON_ERROR_STOP=1 --single-transaction --file=/app/seed.sql

PORT=3001 HOST=127.0.0.1 API_URL=http://localhost:8080 BODY_SIZE_LIMIT=3M \
  node /app/web/build &

caddy run --config /app/Caddyfile --adapter caddyfile &

wait -n
exit 1
