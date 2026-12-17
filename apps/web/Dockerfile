# Multi-stage build for @fleetpulse/web.
# Build context: repository root (pnpm workspaces).

FROM docker.io/library/node:24-alpine AS build
WORKDIR /workspace

RUN corepack enable

COPY pnpm-lock.yaml pnpm-workspace.yaml package.json turbo.json ./
COPY packages/api-contract ./packages/api-contract
COPY packages/typescript-config ./packages/typescript-config
COPY packages/ui ./packages/ui
COPY apps/web ./apps/web

# A filtered install skips the root devDependencies (turbo), so build with pnpm's own
# topological run: packages/ui first, then apps/web.
RUN pnpm install --frozen-lockfile --filter @fleetpulse/web... \
    && pnpm --filter @fleetpulse/web... run build

FROM docker.io/nginxinc/nginx-unprivileged:1.27.4-alpine AS runtime

ENV PUBLIC_API_URL="" \
    PUBLIC_KEYCLOAK_URL="" \
    PUBLIC_KEYCLOAK_REALM=fleetpulse \
    PUBLIC_KEYCLOAK_CLIENT_ID=fleetpulse-web \
    PUBLIC_SENTRY_DSN="" \
    PUBLIC_SENTRY_ENVIRONMENT=""

COPY --from=build /workspace/apps/web/dist /usr/share/nginx/html/app
COPY apps/web/nginx/default.conf.template /etc/nginx/templates/default.conf.template

USER nginx

EXPOSE 4173
