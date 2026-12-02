# Society OS Deployment Guide

## 1. Local Development Stack

Start PostgreSQL 17 locally:
```bash
docker compose -f infra/local/compose.yaml up -d
```

Run backend tests & regenerate `contracts/openapi/openapi.json`:
```bash
npm run api:test
```

Start Spring Boot API (`http://localhost:8080`):
```bash
npm run api:start
```

Start Mobile/Web app in live backend API mode (`apps/mobile/.env.backend`):
```bash
EXPO_PUBLIC_DATA_SOURCE_MODE=api EXPO_PUBLIC_API_BASE_URL=http://localhost:8080 npm run mobile:web
```

## 2. Production Deployment (Docker Compose + PostgreSQL 17 + Caddy TLS)

1. Copy the production env template and fill secrets:
```bash
cp infra/production/.env.example infra/production/.env
```
2. Launch PostgreSQL, Spring Boot API (with Flyway V1-V9 migrations), and Caddy HTTPS reverse proxy:
```bash
npm run deploy:prod:up
```
3. Verify live health & OpenAPI:
```bash
curl -fsS http://127.0.0.1:8080/api/v1/public/health
```
4. Build production mobile apps via EAS with:
- `EXPO_PUBLIC_APP_ENV=production`
- `EXPO_PUBLIC_DATA_SOURCE_MODE=api`
- `EXPO_PUBLIC_API_BASE_URL=https://api.yourdomain.com/api/v1`

## 3. Hardware Device Integration Setup (Society Admin Configurable)
1. Sign in as Society Admin -> Open **Hardware & IoT Adapters** -> **Register Device**.
2. Choose a built-in vendor template (Hikvision, Dahua, FAAC/CAME, Impinj/Zebra, ZKTeco/eSSL, Matrix COSEC, Axis/ONVIF, Elmeasure/Schneider, OCPP 1.6J/2.0.1) or select **Custom OEM** for any brand/model.
3. Configure device endpoint URL, authentication scheme (`API_KEY`, `BEARER_TOKEN`, `HMAC_SHA256`, `BASIC_AUTH`, `NONE`), credential token, and telemetry field mappings.
4. Point vendor webhooks to `POST https://api.yourdomain.com/api/v1/hardware/webhooks/{deviceCode}`.
