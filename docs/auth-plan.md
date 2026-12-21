# Authentication and authorization: options and plan

**Status:** proposal, not implemented. Decisions still needed are listed at the end.

## Why

Today every endpoint is open. Anyone who finds the URL can send emails to clients
and read, change or delete their personal data.

## Who calls the API

| Caller | Who uses it | Can it hold a secret? |
|---|---|---|
| **Admin UI** | Staff, in a browser | No: anything in a web page is visible to every visitor |
| **Website newsletter form** | Anyone on the internet | No: the form is public |
| **Docker / Dokploy health checks** | The platform | Not needed |
| *(later)* scripts or automation | Machines | Yes: an API key is fine |

Because neither browser caller can keep a secret, a single shared API key is not enough.
Admins need to **log in**, and the public form needs a **narrow public endpoint with abuse
protection**.

## Endpoints and access

| Endpoint | Risk if open | Access |
|---|---|---|
| `POST /birthdays/send`, `/birthdays/send-to`, `/birthdays/wish` | Sends real emails | Admin |
| `GET /subscribers`, `GET /subscribers/{id}` | Exposes client names, emails, birthdays | Viewer or admin |
| `POST /subscribers`, `PATCH`/`DELETE /subscribers/{id}` | Changes or deletes client data | Admin |
| `POST /public/newsletter/subscribe` *(new)* | Spam or fake signups | Public, with CAPTCHA, rate limit, CORS |
| `/actuator/health/liveness`, `/readiness` | None | Public (used by the Docker HEALTHCHECK) |
| `/actuator/health` (full), `/actuator/info` | Shows listmonk version, git commit, Java/OS details | Admin |
| Swagger UI, `/v3/api-docs`, `/openapi.yaml` | Shows the API | Public in dev, already off in prod |
| Anything else | | Denied by default |

## Options considered

| # | Option | Good for | Drawbacks | Verdict |
|---|---|---|---|---|
| 1 | API keys with roles (`X-API-Key`, stored as SHA-256 hashes) | Scripts and server-to-server calls | No user login; a key in a browser is public | Later, for automation only |
| 2 | HTTP Basic with users in config | Quick setups | Password sent on every request; bcrypt on each call is slow | No |
| 3 | OAuth2 / OpenID Connect through an identity provider (JWT bearer tokens) | Human users: login, MFA, expiry, roles | Needs an identity provider | **Yes, for the admin UI** |
| 4 | Proxy-level protection only (Traefik basic auth, IP allowlist, Cloudflare Access) | Extra layer | All-or-nothing; bypassed if the container is reached directly | Optional extra layer |
| 5 | Mutual TLS (client certificates) | Machine-to-machine with high security | Certificates are a burden to manage | No |
| — | Our own login endpoint that issues JWTs | | Means building token signing, expiry and refresh ourselves | No |

## Chosen design

```
                     ┌─────────────────────── atharva-notifier ────────────────────────┐
Admin UI ──Bearer JWT──► /birthdays/**, /subscribers/**  → roles from token             │
  (login via IdP)    │                                                                  │
Website form ─CAPTCHA─► /public/newsletter/subscribe    → no login; CAPTCHA, rate limit, │
                     │                                    CORS, fixed list, opt-in      │
Docker/Dokploy ──────► /actuator/health/liveness|readiness → public                     │
                     │  /actuator/health, /actuator/info → admin token                  │
                     └──────────────────────────────── listmonk ───────────────────────┘
```

One Spring Security setup, with separate rule sets per path. Stateless: no sessions, no CSRF
(no cookies). API keys (option 1) can be added later as a third way in, using the same
permissions.

### Admin UI: OpenID Connect

Admins sign in with an identity provider (IdP). The admin UI receives a short-lived signed
token and sends `Authorization: Bearer <token>`. This service checks the signature, issuer,
audience, expiry and roles. It never sees passwords.

**Identity provider options:**

| Option | Notes |
|---|---|
| Keycloak (self-hosted on Dokploy) | Standard pairing with Spring and full-featured. Heavy: about 512 MB RAM plus Postgres. |
| Authentik or Zitadel (self-hosted) | Lighter and modern, easy admin panel, MFA. |
| Auth0 or Clerk (managed) | Nothing to host; free plans usually cover a few admins. Login data sits with a third party. |
| Google sign-in, limited to allowed accounts | Simplest if only the owner logs in. Roles are mapped in the service by email allowlist. |

**How the admin UI handles tokens:**
- **Single-page app with PKCE:** the token lives in the browser. Simple, and fine for an internal tool.
- **Backend-for-frontend (BFF):** the UI's server keeps the tokens and the browser only gets a
  session cookie. More secure, but more work.

Either way, this service only checks bearer tokens.

**Roles (set in the IdP):**
- `notifier-admin`: everything.
- `notifier-viewer`: read subscribers only.

### Website newsletter form: separate public endpoint

`POST /subscribers` is **not** opened to the public. It can set status, lists and attributes,
and it skips email confirmation. A narrow endpoint handles signups instead:

`POST /public/newsletter/subscribe` with `{ name, email, birthday?, captchaToken }`

1. **CAPTCHA checked on the server.** Cloudflare Turnstile is free and invisible; hCaptcha works too.
2. **Rate limit per client IP**, for example 5 requests a minute. The app already trusts Traefik's
   forwarded headers, so it sees the visitor's real IP. A Traefik rate-limit middleware in Dokploy
   adds a second layer.
3. **One fixed newsletter list.** Its ID comes from settings, never from the request.
4. **Double opt-in:** listmonk sends a confirmation email (no `preconfirm`). This stops people
   signing up others and protects the sender reputation.
5. **Same reply every time** ("Check your email to confirm"), whether the email is new or
   already subscribed, so attackers can't find out which emails are clients.
6. **Never updates or overwrites existing subscribers.**
7. **CORS:** browser requests accepted only from the website's address. Size limits on every field.

**Alternative considered:** listmonk's own public subscription endpoint/form, which supports
double opt-in. The website could post straight to listmonk and skip this service. Downsides:
- It may not be able to store extra fields such as a birthday (to be checked).
- It exposes the listmonk address publicly.
- We lose our own CAPTCHA and rate-limit rules.

Use our own endpoint if the form collects birthdays.

## Plan

### Phase 1: security base
1. Dependencies in `dependency.gradle`: `spring-boot-starter-security`,
   `spring-boot-starter-oauth2-resource-server`, `spring-security-test`.
2. `SecurityConfig` with rule sets per path:
   - public: health probes, `/public/**`, Swagger in dev
   - admin: everything else
   - stateless, no CSRF, no sessions, deny by default
3. 401 and 403 returned as JSON in the existing `ApiError` format (custom entry point and
   access-denied handler). Add `Unauthorized` and `Forbidden` responses to the OpenAPI spec.
4. CORS settings in `conf/application.yml`: allowed origins for `/public/**` (the website) and
   for admin paths (the admin UI).

### Phase 2: public newsletter signup
1. Add the endpoint to `openapi.yaml` under a new `Newsletter` tag, so the client module
   generates the interface and models.
2. Add `NewsletterService`:
   - CAPTCHA check through Turnstile's verify API (secret from env)
   - fixed list ID from settings
   - double opt-in, same reply every time, never overwrites
3. Rate limiting with Bucket4j (in memory, per IP), plus the Traefik rate-limit middleware.
4. Settings, with secrets from env:
   - `NEWSLETTER_LIST_ID`
   - `TURNSTILE_SECRET`
   - allowed website origin
5. A website snippet: HTML form, Turnstile widget, `fetch` call.
6. Tests with stand-in CAPTCHA and listmonk servers: missing or bad CAPTCHA, over the rate limit,
   wrong origin, existing email, new email.

### Phase 3: admin login with tokens
1. Set up the IdP:
   - a client for the admin UI
   - the `notifier-admin` and `notifier-viewer` roles
   - an API audience
2. Settings: `spring.security.oauth2.resourceserver.jwt.issuer-uri` and audience, from env.
3. A token converter that maps the IdP's role claim to permissions (each IdP puts roles in a
   different place in the token).
4. Permission rules as in *Endpoints and access*. Change
   `management.endpoint.health.show-details` from `always` to `when-authorized`.
5. Swagger in dev: add an OAuth2 security scheme so "Authorize" works.
6. Tests with fake tokens (`spring-security-test` `jwt()`) for every endpoint and role:
   no token → 401, wrong role → 403, correct role → allowed.

### Phase 4: operations
- Audit log line per request: user or caller name, method, path, status. Never log tokens.
- README, `.env.example` and `docker-compose.yml`: new env variables. Set them in Dokploy
  before deploying.
- The admin UI is a separate project, to be scaffolded later.
- *(Optional)* API keys for scripts and automation (option 1). Keys stored as SHA-256 hashes
  and compared in constant time, each with a name and permissions. Rotate by adding a new key,
  switching callers over, then removing the old one.

## Decisions needed

1. **Identity provider:** Keycloak, Authentik/Zitadel, Auth0/Clerk, or Google sign-in?
2. **Website:** what is it built on (WordPress, static site, Next.js)? Does it have its own
   server? If it does, the server could call this service directly with an API key, and the
   CAPTCHA becomes less important.
3. **Signup form fields:** name and email only, or birthday too? Which listmonk list should
   signups go into?
4. **Order:** start with Phases 1 and 2 (public signup) while the identity provider is decided?
