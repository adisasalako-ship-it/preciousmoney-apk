# Multi-stage production Dockerfile for ROYALMONEY Backend on Google Cloud Run
FROM node:22-slim AS builder

WORKDIR /app

# Native build dependencies required for better-sqlite3
RUN apt-get update && apt-get install -y --no-install-recommends python3 make g++ && rm -rf /var/lib/apt/lists/*

COPY package*.json ./
RUN npm ci

COPY tsconfig.json ./
COPY src ./src
RUN npm run build && npm prune --omit=dev

FROM node:22-slim AS runner

WORKDIR /app

ENV NODE_ENV=production
ENV PORT=8080
ENV DATABASE_PATH=/app/data/royalmoney.db
ENV REQUIRE_HTTPS=true
ENV FIREBASE_PROJECT_ID=gen-lang-client-0730921923
ENV FIRESTORE_DATABASE_ID=ai-studio-android-royalmon-2b3e3233-9a35-465e-a5a3-a03366c42bc8

RUN mkdir -p /app/data && chown -R node:node /app

COPY --from=builder --chown=node:node /app/package*.json ./
COPY --from=builder --chown=node:node /app/node_modules ./node_modules
COPY --from=builder --chown=node:node /app/dist ./dist

USER node

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:' + (process.env.PORT || 8080) + '/health').then((r) => process.exit(r.ok ? 0 : 1)).catch(() => process.exit(1))"

CMD ["node", "dist/index.js"]
