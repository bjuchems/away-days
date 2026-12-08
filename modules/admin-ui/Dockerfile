FROM node:24-bookworm-slim AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci --no-fund --no-audit
COPY angular.json tsconfig.json ./
COPY src src
RUN npm run build

FROM node:24-bookworm-slim
WORKDIR /app
COPY --from=build /app/dist/admin-ui/browser public
COPY server.mjs .
USER node
CMD ["node", "server.mjs"]
