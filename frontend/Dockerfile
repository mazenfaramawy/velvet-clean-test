# syntax=docker/dockerfile:1.7
# Next.js standalone build. The browser talks only to the API gateway (NEXT_PUBLIC_API_URL, baked in at build).
FROM node:24-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund

FROM node:24-alpine AS build
WORKDIR /app
ARG NEXT_PUBLIC_API_URL=http://localhost:8080
ENV NEXT_PUBLIC_API_URL=$NEXT_PUBLIC_API_URL NEXT_TELEMETRY_DISABLED=1
COPY --from=deps /app/node_modules ./node_modules
COPY . .
RUN npm run build

FROM node:24-alpine
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 PORT=3000 HOSTNAME=0.0.0.0
RUN addgroup -S velvet && adduser -S velvet -G velvet
COPY --from=build --chown=velvet:velvet /app/.next/standalone ./
COPY --from=build --chown=velvet:velvet /app/.next/static ./.next/static
USER velvet
EXPOSE 3000
HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=10 \
  CMD wget -qO- http://127.0.0.1:3000/app/login >/dev/null || exit 1
CMD ["node", "server.js"]
