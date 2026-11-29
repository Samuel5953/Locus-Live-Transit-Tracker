# Environment Variables

Copy `.env.example` to `.env` for Docker Compose. The Spring Boot application reads the same names from its process environment and falls back to the defaults below.

| Variable | Default | Used by | Description |
|---|---|---|---|
| `DB_NAME` | `smartbus` | Compose | PostgreSQL database name |
| `DB_USER` | `smartbus` | Compose, app | Database username |
| `DB_PASSWORD` | `smartbus` | Compose, app | Database password; must be changed outside local development |
| `DB_PORT` | `5432` | Compose | Host port for PostgreSQL |
| `DB_URL` | `jdbc:postgresql://localhost:5432/smartbus` | app | JDBC URL |
| `DB_POOL_SIZE` | `10` | app | Hikari connection pool size |
| `REDIS_PORT` | `6379` | Compose | Host port for Redis |
| `REDIS_URL` | `redis://localhost:6379` | app (later phases) | Redis connection URL |
| `SERVER_PORT` | `8080` | app | HTTP port |
| `ENVIRONMENT` | `local` | app | Reported by `/api/v1/platform/info` |
| `FLYWAY_ENABLED` | `true` | app | Set to `false` only for schema-managed external deployments |
| `JWT_SECRET` | local development value | app | HMAC secret, minimum 32 bytes; startup fails if shorter |
| `JWT_ACCESS_MINUTES` | `15` | app | Access token lifetime |
| `JWT_REFRESH_DAYS` | `7` | app | Refresh token lifetime |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5273,http://localhost:5173` | app | Allowed browser origins |
| `BOOTSTRAP_ADMIN_EMAIL` | `admin@smartbus.local` | app | Administrator created once at startup |
| `BOOTSTRAP_ADMIN_PASSWORD` | empty | app | When set, bootstraps the administrator; remove afterwards |
| `TRACKING_STALE_AFTER_SECONDS` | `30` | app | Age after which a live GPS fix is flagged stale |
| `TRACKING_STALE_CHECK_MS` | `10000` | app | Stale-detection sweep interval in milliseconds |
| `TRACKING_DEMO_INTERVAL_MS` | `2000` | app | Demo simulator update interval in milliseconds |
| `STRIPE_API_KEY` | empty | app (Phase 7) | Stripe test-mode secret key |
| `STRIPE_WEBHOOK_SECRET` | empty | app (Phase 7) | Stripe webhook signature secret |
| `PAYMENT_PROVIDER` | `SANDBOX` | app (Phase 7) | `SANDBOX` or `STRIPE` |
| `PAYMENTS_SANDBOX_WEBHOOK_SECRET` | `local-sandbox-webhook-secret` | app (Phase 7) | Shared secret for sandbox HMAC webhook signatures |
| `PAYMENTS_WEBHOOK_TOLERANCE_SECONDS` | `300` | app (Phase 7) | Maximum accepted age of a signed webhook |
| `NOTIFICATIONS_REMINDER_POLL_MS` | `30000` | app (Phase 7) | Reminder ETA poll interval in milliseconds |

Security rules:

- Never commit `.env`, real credentials, JWT secrets or provider keys.
- Passwords are stored only as BCrypt hashes; refresh tokens only as SHA-256 hashes.
- Refresh tokens rotate on use. Reusing a spent token revokes every token in its family and writes an audit event.
- Raw payment-card details must never enter the application or database; the payment provider handles them.
