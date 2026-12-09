FROM node:24-bookworm-slim AS build
WORKDIR /src/modules/admin-ui
COPY modules/away-days-ui-commons/package.json ../away-days-ui-commons/
COPY modules/away-days-ui-commons/src ../away-days-ui-commons/src
COPY modules/admin-ui/package*.json ./
RUN npm ci --no-fund --no-audit
COPY VERSION /src/VERSION
COPY modules/admin-ui/angular.json modules/admin-ui/tsconfig.json modules/admin-ui/write-version.mjs ./
COPY modules/admin-ui/src src
ARG AWAY_DAYS_BUILD_VERSION
RUN AWAY_DAYS_BUILD_VERSION="${AWAY_DAYS_BUILD_VERSION:-$(cat /src/VERSION)-dev}" npm run build

FROM node:24-bookworm-slim
WORKDIR /app
COPY --from=build /src/modules/admin-ui/dist/admin-ui/browser public
COPY modules/admin-ui/server.mjs .
USER node
CMD ["node", "server.mjs"]
