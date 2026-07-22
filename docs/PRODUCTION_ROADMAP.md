# Eventiq Backend — Production Roadmap

**Purpose of this document:** a single reference for finishing this backend
to production grade and deploying it. Written to be handed to Claude Code
(or any engineer) as a work order — every section below is either a status
report on what exists today or a concrete, actionable task list. Nothing
here is aspirational filler; where something is a stub, it says so and
says what "done" looks like.

**How to use this with Claude Code:** open this file in the repo root
context, then work through Part 3 (Gap Analysis) and Part 4 (Completion
Plan) top to bottom. Each task is scoped to be a single Claude Code turn.
Check items off as you go — this file is meant to be edited in place as
progress is made, not treated as read-only.

---

## Part 0 — The one fact that overrides everything else below

**Nothing in this codebase has ever been compiled.** It was built across
five phases in a sandbox with no Maven Central access. Every phase's PR
says this. Before doing anything else — before Daraja setup, before
security hardening, before deployment — the very first task is:

```bash
cd eventiq-backend
mvn clean compile
```

Fix whatever the compiler finds. Given the volume of hand-written code
(~90 commits, no automated verification), expect real errors: missed
imports, method signature mismatches from mid-build refactors, MapStruct
mapping issues Hibernate/annotation-processor ordering problems. This is
normal and expected, not a sign the architecture is wrong — treat it as
the first item in Part 4, not a discovery that changes the plan.

Once it compiles: `mvn test` (needs Docker running, for Testcontainers).
Get `LeadExclusivityConcurrencyIntegrationTest` green before trusting
anything else — it's the test protecting the one piece of business logic
that cannot be wrong in production (a lead sold to two vendors is a
refund, a support ticket, and a trust problem all at once).

---

## Part 1 — What This Project Is

Eventiq is a two-sided marketplace backend: **referrers** submit event
leads (someone's wedding, someone's birthday), **vendors** pay to unlock
exclusive access to the lead's contact details, and the referrer earns a
commission when that happens. It is not an event-booking platform — it
never touches the actual service delivery, only the introduction.

Tech stack: Java 21, Spring Boot 3.3, PostgreSQL 16 + PostGIS, Redis,
Flyway, JWT auth, Safaricom Daraja (M-Pesa) for payments.

Architecture: a **modular monolith** — one deployable application,
internally partitioned into ~20 packages under `com.eventiq.backend`,
each following `controller → service → repository → entity`. The rule
enforced (with varying success — see Part 3) throughout: a module never
touches another module's repository directly, only its public service
methods. `wallet/` and `payment/` were built with eventual extraction to
a separate service in mind.

---

## Part 2 — How It Currently Works

### 2.1 Module map

| Module | Owns | Depends on |
|---|---|---|
| `config/` | Security, CORS, JWT/rate-limit config, OpenAPI, R2/Daraja config, request correlation | — |
| `common/` | Shared exceptions, base entity, error shape, cursor pagination | — |
| `auth/` | Registration, login, JWT issue/refresh/rotation, logout | `user/`, `rbac/` |
| `user/` | User entity, profile | `audit/` |
| `rbac/` | Role & Permission entities | — |
| `vendor/` | Vendor profile, packages, verification, search query logic | `user/`, `audit/` |
| `availability/` | Vendor working hours, blocked dates | `vendor/` |
| `event/` | Event type catalog, event lead entity, contact masking | `user/`, `audit/` |
| `referral/` | Thin layer: submit event + open lead atomically | `event/`, `lead/` |
| `media/` | Presigned R2 uploads | `vendor/`, `event/` |
| `search/` | Vendor search (category/county/rating), cached first page | `vendor/` |
| `commission/` | Versioned per-event-type commission rules | `event/`, `audit/` |
| `wallet/` | Balance, ledger, withdrawals (locked, idempotent) | `user/`, `notification/`, `audit/`, `fraud/` |
| `payment/` | Daraja STK Push / B2C, idempotent callbacks | `wallet/` |
| `lead/` | **The exclusivity state machine.** Disputes/refunds | `event/`, `vendor/`, `commission/`, `payment/`, `wallet/`, `notification/`, `audit/` |
| `matching/` | PostGIS distance-ranked lead browsing | `lead/`, `vendor/`, `availability/`, `event/` |
| `review/` | Ratings, moderation | `lead/`, `vendor/`, `audit/` |
| `messaging/` | Lead-scoped chat, contact-leak detection | `lead/`, `user/`, `notification/`, `fraud/` |
| `notification/` | In-app notifications (pure sink module) | — |
| `booking/` | Post-unlock confirmation | `lead/` (via event, not direct call) |
| `transport/` | TRANSPORT-category vendor listings | `booking/`, `vendor/` |
| `admin/` | Event type mgmt, user status mgmt | `event/`, `user/` |
| `fraud/` | Advisory rule-based flags (pure sink module) | — |
| `analytics/` | Read-only aggregate dashboards | `user/`, `vendor/`, `lead/`, `wallet/` |
| `audit/` | Write-once audit trail (pure sink module) | — |
| `subscription/` | Vendor tiers, expiry reaper | `vendor/` |

Three modules are deliberately **decoupled via Spring application events**
instead of direct calls, to avoid circular bean dependencies:
- `payment/` → publishes `PaymentSucceededEvent`/`PaymentFailedEvent`; `lead/` listens.
- `lead/` → publishes `LeadUnlockedEvent`; `booking/` listens.

### 2.2 The money flow, end to end

```
Referrer submits event
        │
        ▼
ReferralSubmissionService (one transaction)
  ├─ EventService.createEvent()
  └─ LeadService.createFromEvent()  ──> Lead[status=OPEN], snapshots active CommissionRule
        │
        ▼
Vendor calls POST /leads/{id}/unlock
        │
        ▼
LeadService.initiateUnlock()
  ├─ LeadLockService.lockForPayment()   [SEPARATE short transaction, SELECT...FOR UPDATE]
  │     OPEN -> PENDING_PAYMENT, commits, releases row lock immediately
  ├─ PaymentService.initiateLeadUnlockPayment()  [NO transaction — external HTTP call]
  │     DarajaClient.initiateStkPush() -> phone gets M-Pesa prompt
  └─ on failure: LeadLockService.releaseLockIfMatches()  [separate transaction, reverts to OPEN]
        │
        ▼   (async — Safaricom calls back whenever the user approves/declines)
POST /payments/mpesa/stk-callback/{token}
        │
        ▼
PaymentService.handleStkCallback()
  ├─ idempotency check on checkoutRequestId (terminal-state guard)
  ├─ status = SUCCESS, receipt recorded
  └─ publishes PaymentSucceededEvent
        │
        ▼
LeadService.onPaymentSucceeded()  [@EventListener, @Transactional]
  ├─ Lead -> UNLOCKED
  ├─ LeadUnlock row written (permanent record)
  ├─ WalletService.credit(referrer, referrerShare)  [locked, idempotent]
  ├─ publishes LeadUnlockedEvent -> BookingService creates Booking
  └─ NotificationService.notify() x2 (referrer + vendor)
```

Two correctness properties this depends on, both load-bearing:

1. **Exclusivity.** Only one vendor can ever transition a Lead out of
   `OPEN`. Verified by `LeadExclusivityConcurrencyIntegrationTest` — 8
   vendors race for real against Testcontainers Postgres.
2. **Idempotency.** Every wallet mutation is keyed on
   `(referenceType, referenceId, type)`, unique at the DB level. A
   retried Daraja webhook (Safaricom does this) cannot double-credit
   anyone — the second attempt is a no-op, not an error.

### 2.3 What's genuinely stubbed vs. what's real

Read this list before assuming anything works end-to-end:

| Area | Status |
|---|---|
| Auth (register/login/refresh/logout) | **Real.** Rotating refresh tokens, reuse-detection, Redis blacklist. |
| Lead exclusivity locking | **Real**, tested under real concurrency. |
| Wallet credit/debit | **Real.** Locked, idempotent, tested. |
| Daraja STK Push / B2C | **Real code, untested against Safaricom.** Never run against even the sandbox — see Part 5. |
| Contact masking | **Real.** Enforced at the mapper layer, not the frontend. |
| Fraud detection | **Stub-adjacent.** Two hardcoded thresholds (large first withdrawal, request velocity). Advisory only — never blocks money. Honest, not fake, but not a real risk engine. |
| Booking fee collection | **Not built.** Field exists on `Booking`; no Daraja flow charges it. |
| Subscription billing | **Not built.** Tier changes are immediate state flips; nothing charges the vendor. |
| Password reset | **Not built at all.** No forgot-password, no reset-password endpoint, despite being in original scope. |
| Email/phone verification | **Not built.** Any email/phone can register unverified. |
| Media storage (R2) | **Real code, needs real Cloudflare credentials.** Boots fine without them; endpoints return a clear error. |
| Admin role assignment | **Not built.** Deliberately — see README, the authorization shape wasn't specified clearly enough to guess at safely. |
| Notification delivery | **In-app only.** No email/SMS/push provider wired to anything. |
| Multi-tenancy | **Not built.** Single-tenant only. |
| CI/CD | **Not built.** No pipeline exists. |
| Observability (tracing/metrics) | **Not built.** Structured JSON logs only. |

---

## Part 3 — Production-Readiness Gap Analysis

Organized by what breaks first at real scale/exposure, not by module.

### 3.1 Correctness gaps (fix before any traffic)

- [ ] **Nothing has been compiled.** See Part 0. This is item zero.
- [ ] **No password reset flow.** A locked-out user has no self-service
      recovery path. This is a support-ticket generator from day one of
      real users and a genuine gap from the original scope.
- [ ] **No email verification.** Anyone can register with `attacker@victim.com`
      and the platform will happily send that address transactional
      content forever (once email is wired — see 3.4). Low severity today
      only because email isn't wired up yet; becomes real the moment it is.
- [ ] **Event bus durability.** `ApplicationEventPublisher` is
      in-process and synchronous-within-transaction for `@EventListener`
      by default in this codebase's usage, but if the JVM crashes between
      the triggering transaction committing and the listener executing
      (a real window, however small), the event is lost — a payment
      succeeds, but the wallet credit and booking creation never happen.
      At current volume this is rare; at SaaS volume it's a recurring,
      hard-to-reproduce support ticket. Needs a transactional outbox
      (write the event as a DB row in the same transaction as the
      business change; a poller reads and dispatches it, deleting on
      success) before this is trustworthy at scale.
- [ ] **Daraja reconciliation.** Nothing periodically diffs
      `payment_transactions` against Daraja's actual transaction history.
      Webhooks get lost in the real world — a payment can succeed on
      Safaricom's side and never reach the callback endpoint (network
      blip, a deploy happening at the wrong moment, Safaricom-side
      retries exhausting before your endpoint recovers). Without
      reconciliation, that lead stays `PENDING_PAYMENT` until the reaper
      expires it — and the vendor loses money for nothing.

### 3.2 Security gaps

- [ ] **Swagger UI / OpenAPI docs are unauthenticated in every profile,
      including prod.** `SecurityConfig.PUBLIC_ENDPOINTS` includes
      `/swagger-ui/**` and `/api-docs/**` unconditionally. Fine for dev,
      a real information-disclosure risk in prod (full API surface,
      including admin endpoints, visible to anyone).
- [ ] **No security headers middleware.** Spring Security's defaults
      cover some of this, but there's no explicit `Content-Security-Policy`,
      `Strict-Transport-Security`, `X-Content-Type-Options` configuration
      reviewed or hardened.
- [ ] **No secrets management.** Everything is env vars. Fine for a
      single Docker Compose deploy; a real risk once there's a CI/CD
      pipeline, multiple environments, and more than one engineer —
      secrets end up in shell history, `.env` files get committed by
      accident, nobody can rotate a leaked key without a deploy.
- [ ] **No dependency vulnerability scanning.** No OWASP Dependency-Check,
      no Snyk/Dependabot configured. `pom.xml` has real, potentially
      outdated version pins that were never checked against CVE databases.
- [ ] **Rate limiting is IP-only and coarse.** Already documented as a
      known limitation in the code, but worth restating: no per-account
      lockout after repeated failed logins, easily bypassed by anyone
      with access to multiple IPs (which is trivial and cheap).
- [ ] **No IP allowlisting on Daraja callback endpoints.** Protected
      only by an unguessable URL token (documented, deliberate tradeoff).
      Adding Safaricom's published IP ranges as a second layer is cheap
      and worth doing before real money flows through it.
- [ ] **JWT signing is HS256 (shared secret), not RS256.** Fine for a
      monolith where only this app ever verifies tokens. Becomes a real
      constraint the moment any other service needs to verify a token
      without also being able to *issue* one.
- [ ] **No audit log retention/immutability guarantee beyond
      application-level discipline.** Nothing stops a compromised admin
      DB credential from deleting `audit_logs` rows directly. Real audit
      trails in regulated contexts need either an append-only storage
      backend or a separate write-only replica.

### 3.3 Scalability gaps

- [ ] **Scheduled jobs (`LeadExpiryReaperScheduler`,
      `SubscriptionExpiryScheduler`) have no distributed coordination.**
      Documented as "safe but redundant" under horizontal scaling — every
      instance runs the job, each does a bit of wasted work re-checking
      already-handled rows. Fine until instance count is high enough that
      the redundant DB load matters; add Shedlock or similar then, not before.
- [ ] **No connection pool tuning for production load.** HikariCP is
      configured with placeholder defaults (`max-pool-size: 10`). Needs
      real load testing to size correctly against actual Postgres
      instance specs and expected concurrent request volume.
- [ ] **No read replica strategy.** All reads (search, analytics,
      notification lists) hit the primary. Fine at current scale; the
      first thing to change once `search/` or `analytics/` queries start
      showing up as slow-query-log regulars.
- [ ] **No caching beyond the 60s search cache.** Vendor profiles,
      event type lists (rarely change) are re-queried on every request.
- [ ] **No API gateway / load balancer configuration exists anywhere in
      this repo.** Single-instance assumption baked into local dev
      tooling (docker-compose) with no production topology defined.

### 3.4 Missing product-completeness pieces

- [ ] Booking fee collection (Daraja flow for the optional fee)
- [ ] Subscription billing collection (no M-Pesa recurring-charge primitive
      exists — needs a manual reminder-based renewal flow, designed and built)
- [ ] Email notification channel (transactional emails: unlock
      confirmation, withdrawal status, dispute outcome)
- [ ] SMS notification channel (arguably higher-value than email for
      this user base — M-Pesa users check SMS more reliably than email)
- [ ] Admin role-assignment endpoint (deliberately deferred — needs a
      real authorization design decision, not a guess)
- [ ] Document/image virus scanning on R2 uploads before they're served publicly

### 3.5 Operational gaps

- [ ] No CI pipeline (build, test, lint on every PR)
- [ ] No CD pipeline (automated deploy on merge to `main`)
- [ ] No infrastructure as code (Terraform/Pulumi) — every environment
      would currently be hand-configured
- [ ] No distributed tracing (OpenTelemetry)
- [ ] No metrics/dashboards (Micrometer → Prometheus/Grafana)
- [ ] No alerting (PagerDuty/Opsgenie wired to anything)
- [ ] No documented backup/restore procedure for Postgres
- [ ] No load testing has ever been performed
- [ ] No documented incident response runbook

---

## Part 4 — Completion Plan (do this in order)

Each phase below is scoped to be workable as a sequence of Claude Code
sessions. Don't skip ahead — later phases assume earlier ones are done.

### Phase A — Make it real (compile, test, verify)

1. `mvn clean compile` — fix every error. Commit fixes in small,
   reviewable chunks, not one giant "fix everything" commit.
2. `mvn test` with Docker running — get every existing test green.
   Investigate and fix, don't skip/disable, any test that fails.
3. Add a `docs/COMPILATION_LOG.md` capturing what was actually wrong —
   this is useful signal for what kind of mistakes to watch for in the
   rest of the plan (e.g., if most errors were missed imports, be extra
   careful about import correctness going forward).
4. Stand up GitHub Actions: a workflow that runs `mvn test` on every PR,
   with branch protection on `main` requiring it to pass. **Do this
   before writing any more feature code** — every phase after this
   point should be protected by CI, not just "trust me it compiles."

### Phase B — M-Pesa Daraja: sandbox setup and real verification

This is explicitly called out in your ask, so here's the concrete path:

1. **Register a Safaricom Developer account** at
   https://developer.safaricom.co.ke — free, takes a few minutes.
2. **Create a sandbox app** in the developer portal. This gives you:
   - Consumer Key / Consumer Secret (→ `DARAJA_CONSUMER_KEY`, `DARAJA_CONSUMER_SECRET`)
   - A test shortcode (Safaricom provides a shared sandbox paybill,
     usually `174379`) (→ `DARAJA_SHORTCODE`)
   - A test passkey published on the developer portal's docs page for
     that shortcode (→ `DARAJA_PASSKEY`)
3. **Expose your local backend to the internet** so Safaricom's sandbox
   can reach your callback URLs — `localhost` will not work.
   ```bash
   ngrok http 8080
   ```
   Take the `https://xxxx.ngrok-free.app` URL it gives you →
   `DARAJA_CALLBACK_BASE_URL`.
4. **Generate a callback token**:
   ```bash
   openssl rand -hex 32
   ```
   → `DARAJA_CALLBACK_TOKEN`.
5. Set all of the above in `.env`, `DARAJA_ENVIRONMENT=sandbox`, restart
   the app.
6. **Run a real STK push** against a Safaricom sandbox test MSISDN
   (published on the developer portal, typically `254708374149`):
   ```bash
   # register + login a vendor, get an accessToken, then:
   curl -X POST http://localhost:8080/api/v1/leads/{leadId}/unlock \
     -H "Authorization: Bearer <vendor token>" -H "Content-Type: application/json" \
     -d '{"phoneNumber":"254708374149"}'
   ```
   Sandbox STK pushes auto-complete without a real phone prompt — watch
   your logs for the callback hitting
   `POST /payments/mpesa/stk-callback/{token}` and confirm the Lead
   actually transitions to `UNLOCKED` and the wallet gets credited.
7. **Do the same for B2C** (withdrawal payout) — this needs additional
   sandbox setup (an initiator name + security credential, generated by
   encrypting a test initiator password with Safaricom's public
   certificate — instructions on the developer portal under
   "Certificates"). This is the most fiddly part of Daraja integration;
   budget real time for it.
8. **Only after sandbox works end-to-end**, apply for production Daraja
   credentials (a real paybill/till, a business registration, and
   Safaricom's go-live review process — this takes days to weeks, start
   it early).
9. Build the **reconciliation job** flagged in 3.1: a scheduled task
   that calls Daraja's transaction status query API for any
   `payment_transactions` row stuck in `PENDING` past a threshold, and
   resolves it instead of leaving it to rot.

### Phase C — Close the security gaps (Part 3.2, in this order)

1. Lock Swagger/OpenAPI behind `hasAuthority('AUDIT_VIEW')` (or disable
   entirely) when `spring.profiles.active=prod`.
2. Add explicit security headers (CSP, HSTS, `X-Content-Type-Options: nosniff`)
   via a `SecurityFilterChain` customization.
3. Move secrets to a real secrets manager (AWS Secrets Manager, GCP
   Secret Manager, or HashiCorp Vault — pick based on where you deploy)
   before setting up the first real production environment.
4. Add OWASP Dependency-Check or enable Dependabot/Snyk on the GitHub repo.
5. Add per-account login lockout (e.g., exponential backoff after N
   failed attempts for a given email, on top of the existing IP-based
   limiter).
6. Add Safaricom's published IP ranges as a second layer on the Daraja
   callback endpoints, alongside the existing URL token.
7. Revisit JWT signing algorithm if/when any other service needs to
   verify (not issue) tokens — switch to RS256 with a public/private
   keypair at that point, not before (unnecessary complexity otherwise).

### Phase D — Close the correctness gaps (Part 3.1)

1. Build the password reset flow: `POST /auth/forgot-password` (issues
   a short-lived, single-use reset token, emailed — depends on Phase F's
   email channel, or SMS'd if you build that channel first),
   `POST /auth/reset-password`.
2. Build email verification: a verification token issued at
   registration, `POST /auth/verify-email`, and gate sensitive actions
   (wallet withdrawal, lead unlock) behind `emailVerified=true` if you
   decide that's the right product tradeoff.
3. Implement the transactional outbox pattern for the three existing
   domain events (`PaymentSucceededEvent`, `PaymentFailedEvent`,
   `LeadUnlockedEvent`). This is real, non-trivial work — budget a full
   phase for it, not an afternoon.
4. Build the Daraja reconciliation job (see Phase B, item 9).

### Phase E — Complete product functionality (Part 3.4)

1. Booking fee collection: design the flow (who initiates — vendor or
   host? what's the refund policy if the booking falls through after
   the fee is paid?), then implement using the same STK-push pattern
   `lead/` already uses.
2. Subscription billing: design the manual renewal-reminder flow (email/SMS
   N days before `renewsAt`, with a payment link), implement.
3. Admin role-assignment endpoint: decide the authorization model first
   (who can grant what — recommend: only `SUPER_ADMIN` can grant `ADMIN`
   or `SUPER_ADMIN`; `ADMIN` can grant nothing above `VENDOR`/`REFERRER`/`HOST`),
   document the decision, then implement.

### Phase F — Notification channels

1. Pick an email provider (SendGrid, AWS SES, Postmark — SES is cheapest
   at scale, SendGrid/Postmark are easier to start with).
2. Pick an SMS provider with Kenya coverage (Africa's Talking is the
   standard choice for this market).
3. Add a `NotificationDispatcher` interface in `notification/` with
   `EmailDispatcher`/`SmsDispatcher` implementations, wired to fire
   after `NotificationService.notify()` writes the in-app row — additive,
   not a rewrite, per the module's existing design.

### Phase G — Observability and operations

1. Add Micrometer + a Prometheus registry; expose `/actuator/prometheus`
   (behind auth, not public).
2. Add OpenTelemetry tracing, at minimum across the STK-push-initiate →
   callback → wallet-credit path — this is the flow you'll most need
   traces for when something goes wrong in production.
3. Set up Grafana dashboards for: request latency/error rate per
   endpoint, lead unlock success rate, payment callback latency,
   database connection pool saturation.
4. Wire alerting (start narrow: payment callback failure rate, database
   connection exhaustion, 5xx rate) to whatever on-call tool you use.
5. Write a one-page incident response runbook: who gets paged, where
   logs/traces live, how to check Daraja's own status page, how to
   manually reconcile a stuck payment.

### Phase H — Scale-out (only once Phase A–G are solid and you have real load data)

1. Load test (k6 or Gatling) the unlock flow and search endpoints
   specifically — these are your highest-contention paths.
2. Tune HikariCP pool size against real numbers from the load test, not guesses.
3. Add Shedlock (or similar) to the scheduled reapers if running
   multiple instances.
4. Add a read replica for `search/` and `analytics/` queries once
   they show up in slow-query logs.
5. Extract `wallet/` + `payment/` into a separate service **only if**
   deploy velocity of the rest of the app is genuinely being gated by
   fear of touching money code — don't extract preemptively.
6. Multi-tenancy, if/when the product direction requires it: prefer
   Postgres Row-Level Security with a `tenant_id` column over
   schema-per-tenant, for operational simplicity at scale.

---

## Part 5 — Deployment Guide

### 5.1 Containerization (exists, needs hardening)

The repo has a working multi-stage `Dockerfile` and `docker-compose.yml`
for local dev. Before production use:

- [ ] Pin base image digests (not just tags) for reproducibility.
- [ ] Run a container image scan (Trivy or Grype) in CI before pushing
      any image to a registry.
- [ ] Confirm the app runs correctly as the non-root user already
      configured in the Dockerfile (it does — verify under real load, not just smoke tests).
- [ ] Set explicit memory/CPU limits and JVM heap flags
      (`-XX:MaxRAMPercentage`) matched to your container resource limits —
      the JVM does not automatically know its cgroup limits without this.

### 5.2 Suggested production topology

```
                    ┌─────────────┐
                    │   CDN /     │  (static assets, R2 public URLs)
                    │   WAF       │
                    └──────┬──────┘
                           │
                    ┌──────▼──────┐
                    │Load Balancer│  (TLS termination, health checks against /api/v1/health)
                    └──────┬──────┘
                           │
              ┌────────────┼────────────┐
              ▼            ▼            ▼
        ┌─────────┐  ┌─────────┐  ┌─────────┐
        │ App pod │  │ App pod │  │ App pod │   (horizontally scaled, stateless)
        └────┬────┘  └────┬────┘  └────┬────┘
              │            │            │
    ┌─────────┼────────────┼────────────┼─────────┐
    ▼         ▼                                    ▼
┌────────┐┌────────┐                          ┌─────────┐
│Postgres││ Redis  │                          │   R2    │
│(primary││(cache, │                          │ (media) │
│+replica)│rate    │                          └─────────┘
└────────┘│limit)  │
          └────────┘
```

- **Compute**: any container platform works (ECS Fargate, Cloud Run,
  Kubernetes, Railway/Render for a simpler start). Given the modular
  monolith design and no session state, this scales horizontally with
  zero code changes.
- **Database**: managed Postgres with PostGIS support (AWS RDS,
  Supabase, Neon, Google Cloud SQL). Confirm PostGIS extension
  availability before picking a provider — not all managed Postgres
  offerings support it.
- **Redis**: managed (ElastiCache, Upstash, Redis Cloud).
- **Secrets**: injected via the platform's native secrets mechanism, not
  baked into images or committed `.env` files.

### 5.3 Environment checklist before first production deploy

- [ ] `JWT_SECRET` — real, 32+ bytes, generated fresh (never reused from dev)
- [ ] `DARAJA_ENVIRONMENT=production` with real (not sandbox) credentials
- [ ] `DARAJA_CALLBACK_BASE_URL` — real HTTPS domain, not ngrok
- [ ] `CORS_ALLOWED_ORIGINS` — exact production frontend domain(s), no wildcards
- [ ] `SPRING_PROFILES_ACTIVE=prod`
- [ ] `ADMIN_EMAIL` / `ADMIN_PASSWORD` set for the initial admin bootstrap,
      **then rotate the password immediately after first login** and
      consider removing the env vars from the running environment after
      bootstrap
- [ ] Database connection string points at the managed production instance,
      with SSL enforced
- [ ] R2 credentials are the production bucket, not a test bucket
- [ ] Flyway migrations run automatically on deploy (already configured) —
      confirm the deploy pipeline runs them before traffic is routed to
      new instances, not after

---

## Part 6 — Appendix

### 6.1 Full environment variable reference

See `.env.example` in the repo root — it is kept current with every
module that reads configuration. Cross-check against this document if
they ever diverge; `.env.example` is the source of truth for variable
names, this document is the source of truth for *why* each group exists.

### 6.2 Useful commands

```bash
# Full local stack
docker compose --env-file .env up --build

# Run just the test suite (needs Docker for Testcontainers)
mvn test

# Run only the concurrency test
mvn test -Dtest=LeadExclusivityConcurrencyIntegrationTest

# Generate a JWT secret
openssl rand -base64 64

# Generate a Daraja callback token
openssl rand -hex 32

# Check for outdated/vulnerable dependencies (once configured — see Phase C)
mvn org.owasp:dependency-check-maven:check
```

### 6.3 Where to look when something breaks

- Payment issues → `payment/` module, `payment_transactions` table,
  Daraja's own status page, then the reconciliation job (once built)
- A lead stuck in `PENDING_PAYMENT` → check
  `LeadExpiryReaperScheduler` logs; it should have released it within
  `LEAD_PAYMENT_LOCK_TTL_MINUTES`
- Wallet balance disputes → `wallet_transactions` table is the
  append-only source of truth; `audit_logs` for who/what triggered any
  admin-side change
- "Why did this vendor not see this lead" → `matching/`'s distance
  query, `availability/`'s blocked-dates, and vendor verification status,
  in that order
