# FleetPulse public landing page (Astro SSR + Node adapter) - FTW-45.
# Build context: repository root.
#   docker build -f apps/landing/Dockerfile -t fleetpulse-landing:local .
#   docker run --rm -p 4321:4321 -e CMS_URL=http://host.docker.internal:1337 fleetpulse-landing:local
# The texts are read from the CMS at runtime (CMS_URL), so the same image works in QA and PROD.

FROM docker.io/library/node:24-alpine AS build
WORKDIR /workspace

RUN corepack enable

COPY pnpm-lock.yaml pnpm-workspace.yaml package.json turbo.json ./
COPY packages/eslint-config ./packages/eslint-config
COPY packages/typescript-config ./packages/typescript-config
COPY packages/ui ./packages/ui
COPY apps/landing ./apps/landing

RUN pnpm install --frozen-lockfile --filter @fleetpulse/landing... \
    && pnpm --filter @fleetpulse/landing run build \
    && pnpm --filter @fleetpulse/landing deploy --prod --legacy /prod \
    && cp -r apps/landing/dist /prod/dist

FROM docker.io/library/node:24-alpine AS runtime
WORKDIR /app

ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=4321 \
    CMS_URL=http://cms:1337 \
    CMS_CACHE_SECONDS=60

COPY --from=build --chown=node:node /prod/package.json ./package.json
COPY --from=build --chown=node:node /prod/node_modules ./node_modules
COPY --from=build --chown=node:node /prod/dist ./dist

USER node
EXPOSE 4321
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1:4321/healthz || exit 1
CMD ["node", "./dist/server/entry.mjs"]
