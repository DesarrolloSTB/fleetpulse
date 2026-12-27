# Multi-stage build for @fleetpulse/web.
# Build context: repository root (pnpm workspaces).

# The route maths in Rust (FTW-92). Same versions as ci.yml.
FROM docker.io/library/rust:1.85.0-alpine AS wasm
RUN apk add --no-cache musl-dev \
    && rustup target add wasm32-unknown-unknown \
    && cargo install wasm-bindgen-cli --version 0.2.100 --locked
WORKDIR /wasm
COPY apps/wasm/Cargo.toml apps/wasm/Cargo.lock ./
COPY apps/wasm/src ./src
RUN cargo build --locked --release --target wasm32-unknown-unknown \
    && wasm-bindgen target/wasm32-unknown-unknown/release/fleetpulse_wasm.wasm --target web --out-dir pkg --out-name wasm

FROM docker.io/library/node:24-alpine AS build
WORKDIR /workspace

RUN corepack enable

COPY pnpm-lock.yaml pnpm-workspace.yaml package.json turbo.json ./
COPY packages/api-contract ./packages/api-contract
COPY packages/typescript-config ./packages/typescript-config
COPY packages/ui ./packages/ui
COPY packages/eslint-config ./packages/eslint-config
COPY apps/wasm ./apps/wasm
COPY --from=wasm /wasm/pkg ./apps/wasm/pkg
COPY apps/web ./apps/web

# A filtered install skips the root devDependencies (turbo), so build with pnpm's own
# topological run: packages/ui first, then apps/web.
RUN pnpm install --frozen-lockfile --filter @fleetpulse/web... \
    && pnpm --filter @fleetpulse/web... run build

FROM docker.io/nginxinc/nginx-unprivileged:1.27.4-alpine AS runtime

ENV PUBLIC_API_URL="" \
    PUBLIC_WS_URL="" \
    PUBLIC_KEYCLOAK_URL="" \
    PUBLIC_KEYCLOAK_REALM=fleetpulse \
    PUBLIC_KEYCLOAK_CLIENT_ID=fleetpulse-web \
    PUBLIC_SENTRY_DSN="" \
    PUBLIC_SENTRY_ENVIRONMENT=""

COPY --from=build /workspace/apps/web/dist /usr/share/nginx/html/app
COPY apps/web/nginx/default.conf.template /etc/nginx/templates/default.conf.template

USER nginx

EXPOSE 4173
