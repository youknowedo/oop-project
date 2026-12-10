# One container per pull request preview: its own PostgreSQL, the server and the web app.
# The database starts empty on every deploy, so the server applies all Flyway migrations
# from 001, exactly as the PR has them. Build from the repository root:
#   docker build -f preview/Dockerfile -t commit-preview .

FROM eclipse-temurin:17-jdk AS server
WORKDIR /src
COPY server/.mvn .mvn
COPY server/mvnw server/pom.xml ./
RUN ./mvnw --batch-mode --quiet dependency:go-offline
COPY server/src src
# CI already runs the tests and the formatting check.
RUN ./mvnw --batch-mode --quiet package -DskipTests -Dspotless.check.skip=true

FROM node:24-bookworm-slim AS web
WORKDIR /src
RUN npm install --global pnpm@12
COPY web/package.json web/pnpm-lock.yaml web/.npmrc ./
RUN pnpm install --frozen-lockfile
COPY web .
RUN pnpm build && pnpm prune --prod

FROM postgres:17-bookworm
COPY --from=eclipse-temurin:17-jre /opt/java/openjdk /opt/java/openjdk
COPY --from=node:24-bookworm-slim /usr/local/bin/node /usr/local/bin/node
COPY --from=caddy:2 /usr/bin/caddy /usr/local/bin/caddy
ENV PATH="/opt/java/openjdk/bin:$PATH"

WORKDIR /app
COPY --from=server /src/target/server.jar server.jar
COPY --from=web /src/build web/build
COPY --from=web /src/node_modules web/node_modules
COPY --from=web /src/package.json web/package.json
COPY preview/Caddyfile preview/start.sh preview/seed.sql ./

# Only reachable inside the container, so a fixed password is fine.
ENV POSTGRES_PASSWORD=postgres POSTGRES_DB=oop

EXPOSE 3000
ENTRYPOINT ["/app/start.sh"]
