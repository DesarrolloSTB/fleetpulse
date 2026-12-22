# Multi-stage build for @fleetpulse/customer.
# Build context: repository root (pnpm workspaces).

FROM docker.io/library/node:24-alpine AS build
WORKDIR /workspace

RUN corepack enable

COPY pnpm-lock.yaml pnpm-workspace.yaml package.json turbo.json ./
COPY packages/api-contract ./packages/api-contract
COPY packages/eslint-config ./packages/eslint-config
COPY packages/typescript-config ./packages/typescript-config
COPY packages/ui ./packages/ui
COPY apps/customer ./apps/customer

RUN pnpm install --frozen-lockfile --filter @fleetpulse/customer... \
    && pnpm --filter @fleetpulse/customer... run build

FROM docker.io/nginxinc/nginx-unprivileged:1.27.4-alpine AS runtime

ENV PUBLIC_API_URL="/api" \
    PUBLIC_SENTRY_DSN="" \
    PUBLIC_SENTRY_ENVIRONMENT=""

COPY --from=build /workspace/apps/customer/dist /usr/share/nginx/html
COPY apps/customer/nginx/default.conf.template /etc/nginx/templates/default.conf.template

USER nginx

EXPOSE 4174
