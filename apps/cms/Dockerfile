# FleetPulse CMS (Strapi 5) - FTW-58.
# Build from the repository root, like the Java services:
#   docker build -f apps/cms/Dockerfile -t fleetpulse-cms:local .
# Node 24 (same major as apps/landing; Strapi 5.65 supports 22-26) on Debian slim
# (glibc) so better-sqlite3 and sharp use their prebuilt binaries.

FROM scratch AS rds-ca
ADD --chmod=444 https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem /rds-global-bundle.pem

FROM docker.io/library/node:24-slim AS build
WORKDIR /workspace

RUN corepack enable

COPY pnpm-lock.yaml pnpm-workspace.yaml package.json turbo.json ./
COPY apps/cms ./apps/cms

# The CMS is part of the pnpm workspace: install from the root lockfile.
# --legacy: this workspace does not set inject-workspace-packages and the CMS
# has no workspace dependencies, so the legacy deploy gives a self-contained
# /prod with a usable node_modules (better-sqlite3/sharp prebuilt binaries).
# build/ (admin panel) and .strapi/ are generated and gitignored, so pnpm deploy
# does not pack them; copy them into the deploy directory explicitly.
RUN pnpm install --frozen-lockfile --filter @fleetpulse/cms... \
    && pnpm --filter @fleetpulse/cms run build \
    && pnpm --filter @fleetpulse/cms deploy --prod --legacy /prod \
    && cp -r apps/cms/build /prod/build \
    && cp -r apps/cms/.strapi /prod/.strapi

FROM docker.io/library/node:24-slim AS runtime
WORKDIR /app

ENV NODE_ENV=production

COPY --from=build --chown=node:node /prod ./
# Public RDS CA bundle: lets the CMS verify TLS to RDS (DATABASE_SSL_CA, FTW-169).
COPY --from=rds-ca /rds-global-bundle.pem /etc/ssl/rds-global-bundle.pem

USER node
RUN node -e "require('node:tls').createSecureContext({ ca: require('node:fs').readFileSync('/etc/ssl/rds-global-bundle.pem') })"
EXPOSE 1337
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=5 \
  CMD node -e "fetch('http://127.0.0.1:1337/_health').then(r=>process.exit(r.status===204?0:1)).catch(()=>process.exit(1))"
CMD ["npm", "run", "start"]
