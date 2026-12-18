FROM node:24-alpine AS build
WORKDIR /app
RUN npm install --global pnpm@12
COPY package.json pnpm-lock.yaml .npmrc ./
RUN pnpm install --frozen-lockfile
COPY . .
RUN pnpm build && pnpm prune --prod

FROM node:24-alpine
WORKDIR /app
# BODY_SIZE_LIMIT has to stay above the 2 MB banner limit.
ENV NODE_ENV=production PORT=3000 BODY_SIZE_LIMIT=3M
COPY --from=build /app/build build
COPY --from=build /app/node_modules node_modules
COPY --from=build /app/package.json package.json
USER node
EXPOSE 3000
CMD ["node", "build"]
