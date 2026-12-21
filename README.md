# atharva-notifier

Sends a birthday email every morning at 8:00 AM (India time) to listmonk subscribers
whose birthday is today, through the listmonk API.

## Project structure

A multi-module Gradle build:

```
atharva-notifier/                 root: shared Gradle settings, Docker, CI
  build.gradle                    Java 25, group, version, plugin versions for all modules
  settings.gradle                 lists the modules
  dependency.gradle               dependencies of every module (one block per module)
  Dockerfile, docker-compose*.yml
  atharva-notifier-client/        the API contract
    build.gradle                  OpenAPI generation
    src/main/resources/static/openapi.yaml   the spec
                                  -> generated: in.atharva.notifier.api, in.atharva.notifier.model
  atharva-notifier-service/       the Spring Boot service (depends on the client module)
    build.gradle                  Spring Boot, jar settings
    src/                          hand-written code: delegate impl, service, listmonk client, ...
    conf/                         application.yml, application-{profile}.yml (+ git-ignored application-local.yml)
```

Run Gradle from the root folder: `./gradlew bootJar`, `./gradlew bootRun`, etc.

### API-first

The API is defined in `atharva-notifier-client/src/main/resources/static/openapi.yaml`. On every build, OpenAPI
Generator creates the API code from it into `atharva-notifier-client/build/generated/openapi` (never edit those
files: change the spec and rebuild).

```
atharva-notifier-client:
openapi.yaml ──generates──> api/BirthdaysApi            routes, validation
                            api/BirthdaysApiController  HTTP layer, forwards to the delegate
                            api/BirthdaysApiDelegate    one method per endpoint
                            model/*                     request and response classes

atharva-notifier-service: src/main/java/in/atharva/notifier/
  delegate/BirthdaysApiDelegateImpl   implements the delegate, calls the service
  service/BirthdayService             business logic
  client/ListmonkClient               calls the listmonk API (client/dto: its JSON)
  scheduler/BirthdayScheduler         daily run
  config/                             listmonk settings and HTTP client
  exception/                          errors -> responses from the spec
```

To add or change an endpoint: edit `openapi.yaml`, run `./gradlew compileJava`, then
implement the new delegate method in `BirthdaysApiDelegateImpl`.

## Before you run it

1. In listmonk, create a **transactional** template for the birthday email and note its ID
   (Campaigns -> Templates).
2. Each subscriber needs a `birthday` attribute in `YYYY-MM-DD` form, e.g.
   `{"birthday": "1985-12-20"}`.

## Configuration

The listmonk URL, API user, token and template ID are never stored in the project.
Provide them from outside as environment variables:

| Variable                        | What it is                                                                 |
| ------------------------------- | -------------------------------------------------------------------------- |
| `LISTMONK_URL`                  | listmonk base URL, e.g. `https://listmonk.example.com`                     |
| `LISTMONK_USERNAME`             | listmonk API user name                                                     |
| `LISTMONK_TOKEN`                | that API user's token                                                      |
| `LISTMONK_BIRTHDAY_TEMPLATE_ID` | ID of the birthday transactional template                                  |
| `BIRTHDAY_CRON`                 | optional, when the daily run happens, e.g. `0 0 8 * * *` (8 AM India time) |

The app refuses to start if any of the first four is missing.

## Run

```bash
export LISTMONK_URL=https://listmonk.example.com
export LISTMONK_USERNAME=your-api-user
export LISTMONK_TOKEN=your-api-token
export LISTMONK_BIRTHDAY_TEMPLATE_ID=your-template-id
./gradlew bootRun
```

On Windows use `gradlew.bat bootRun` (set the variables with `set NAME=value`).

## Settings

All settings files live in `atharva-notifier-service/conf/`, outside the jar, so you can
change them without rebuilding:

| File | Purpose |
|---|---|
| `conf/application.yml` | Shared settings (port, listmonk placeholders, cron) |
| `conf/application-local.yml` | Your listmonk values for local runs (git-ignored, never in the image) |
| `conf/application-{profile}.yml` | Settings for a profile, e.g. `application-prod.yml` |

The app reads `./conf/` relative to the folder you start it from; `./gradlew bootRun`
starts it in `atharva-notifier-service/`. A profile file is used when that profile is
active (`SPRING_PROFILES_ACTIVE=prod`).

To deploy without Docker, build the jar and keep the `conf` folder next to it:

```bash
./gradlew bootJar
# copy atharva-notifier-service/build/libs/atharva-notifier.jar and atharva-notifier-service/conf/ to the server
# (conf/ next to the jar), then:
java -jar atharva-notifier.jar
```

To use a different folder, start it with
`java -jar atharva-notifier.jar --spring.config.additional-location=file:/path/to/conf/`.

## Docker / Dokploy

The image contains only the jar and the `conf/` folder at `/app/conf` (no source code;
`application-local.yml` is left out). It takes the same environment variables (see Configuration).

### Image build (GitHub Action)

`.github/workflows/docker-image.yml` runs on every push to `main` (and on `v*` tags,
or by hand from the Actions tab). It builds the jar, packages it, and pushes
`ghcr.io/<owner>/<repo>` with these tags:

- `latest`: the newest commit on `main`
- `sha-<commit>`: every build, for deploying or rolling back to an exact commit
- `1.2.3` and `1.2`: when you push a tag such as `v1.2.3`

Images are built for both `linux/amd64` and `linux/arm64`.

### Deploy on Dokploy

1. Create a **Compose** service from this repo (compose path `./docker-compose.yml`).
2. Under **Environment**, set `IMAGE` (e.g. `ghcr.io/<owner>/atharva-notifier:latest`)
   and the listmonk variables.
3. The GHCR package is private by default. Either make it public (GitHub -> your
   profile -> Packages -> atharva-notifier -> Package settings), or add a registry in
   Dokploy (**Settings -> Registry**: `ghcr.io`, your GitHub user, and a personal access
   token with `read:packages`).
4. Deploy. Each deploy pulls the newest image, so after the Action finishes, redeploy.

Add a domain only if you need to call the endpoints from outside, and protect it
first: the endpoints have no login.

### Run locally with Docker

```bash
cp .env.example .env        # fill it in
./gradlew bootJar
IMAGE=atharva-notifier:local docker compose -f docker-compose.yml -f docker-compose.local.yml up -d --build
```

## HTTPS

**On Dokploy (recommended):** let Dokploy handle HTTPS. In the compose service, open
**Domains**, add your domain, set the container port to `9001`, turn on **HTTPS** and
pick **Let's Encrypt**. Dokploy's Traefik then serves HTTPS with a free, auto-renewed
certificate and forwards plain HTTP to the app. The app trusts the proxy's
`X-Forwarded-*` headers (`server.forward-headers-strategy: native`), so links and
Swagger UI use `https://`. Keep `SSL_ENABLED=false`.

**HTTPS served by the app itself** (no proxy, or local testing): give it a PEM
certificate and key.

| Variable | Example |
|---|---|
| `SSL_ENABLED` | `true` |
| `SSL_CERTIFICATE` | `/app/certs/fullchain.pem` (certificate plus intermediates) |
| `SSL_PRIVATE_KEY` | `/app/certs/privkey.pem` |
| `SSL_PRIVATE_KEY_PASSWORD` | only if the key is encrypted |

The port then serves HTTPS instead of HTTP. Certificate files are re-read when they
change, so renewals need no restart. For local testing, make a self-signed certificate:

```bash
mkdir -p certs
openssl req -x509 -newkey rsa:2048 -nodes -days 365 -subj "/CN=localhost" \
  -addext "subjectAltName=DNS:localhost" -keyout certs/privkey.pem -out certs/fullchain.pem
# bootRun starts in atharva-notifier-service/, so give absolute paths
SSL_ENABLED=true SSL_CERTIFICATE=$PWD/certs/fullchain.pem SSL_PRIVATE_KEY=$PWD/certs/privkey.pem ./gradlew bootRun
# then https://localhost:9001/swagger-ui.html (the browser will warn: self-signed)
```

`certs/` and `*.pem` are git-ignored.

## Health and info

Spring Boot Actuator endpoints (only these are exposed):

| Endpoint | What it says |
|---|---|
| `GET /actuator/health` | Overall status and each check: `listmonk` (reachable, credentials accepted, its version), SSL. `200` when UP, `503` when anything is DOWN |
| `GET /actuator/health/liveness` | Is the app running? Used by the Docker `HEALTHCHECK` |
| `GET /actuator/health/readiness` | Is it ready to take requests? |
| `GET /actuator/info` | App name, build (version, time), git (branch, commit), Java and OS |

```bash
curl http://localhost:9001/actuator/health
curl http://localhost:9001/actuator/info
```

A listmonk outage makes `/actuator/health` DOWN but not liveness, so Docker doesn't
restart the app because of it. Calls to listmonk time out after 5 s (connect) / 20 s (read).
These endpoints aren't part of `openapi.yaml`, so Swagger UI doesn't list them.

## Manage subscribers

List, get, add, update and delete listmonk subscribers. The birthday is stored as the subscriber's
`birthday` attribute (YYYY-MM-DD), which the daily run reads.

```bash
# List, newest first: page (from 1), perPage (1-500, default 50), optional listId
curl "http://localhost:9001/subscribers?page=1&perPage=50"
curl "http://localhost:9001/subscribers?listId=1"

# Get one
curl http://localhost:9001/subscribers/42

# Add (status defaults to enabled; lists are listmonk list IDs)
curl -X POST http://localhost:9001/subscribers -H "Content-Type: application/json" \
  -d '{"email": "priya@example.com", "name": "Priya Kulkarni", "birthday": "1985-12-20", "lists": [1]}'

# Update: only the fields you send change; other attributes and lists are kept
curl -X PATCH http://localhost:9001/subscribers/42 -H "Content-Type: application/json" \
  -d '{"birthday": "1985-12-21"}'

# Delete
curl -X DELETE http://localhost:9001/subscribers/42
```

Responses: `200` with `{subscribers, total, page, perPage}` on list, `200` with the
subscriber on get, `201` with the subscriber (and a `Location` header) on create, `200` on
update, `204` on delete. listmonk's refusals keep listmonk's status and reason, e.g.
`409 {"error": "E-mail already exists."}` or `404 {"error": "Subscriber not found."}`.
New subscriptions are confirmed straight away (no opt-in email for double opt-in lists).

## API documentation (Swagger)

The OpenAPI spec is `atharva-notifier-client/src/main/resources/static/openapi.yaml`. Keep it up to date when
an endpoint changes. With the app running:

- Swagger UI: http://localhost:9001/swagger-ui.html
- Spec: http://localhost:9001/openapi.yaml

"Try it out" in Swagger UI calls the real endpoints and sends real emails.

**Production:** set `SPRING_PROFILES_ACTIVE=prod` (e.g. in Dokploy's Environment) to turn
off Swagger UI, `/v3/api-docs` and `/openapi.yaml`; they then return 404. The settings
are in `atharva-notifier-service/conf/application-prod.yml`.

## Send on demand

```bash
# See who has a birthday today (sends nothing)
curl -X POST "http://localhost:9001/birthdays/send?dryRun=true"

# Send today's wishes now
curl -X POST "http://localhost:9001/birthdays/send"

# Send a wish to one subscriber, any day (they must exist in listmonk)
curl -X POST "http://localhost:9001/birthdays/send-to?email=priya@example.com"

# Send a wish to anyone, from the request body (no listmonk subscriber needed)
curl -X POST "http://localhost:9001/birthdays/wish" \
  -H "Content-Type: application/json" \
  -d '{"name": "Priya Kulkarni", "email": "priya@example.com"}'
```

`/birthdays/wish` uses listmonk's `external` transactional mode. The template receives
the first name as `{{ .Tx.Data.name }}` (and `full_name`, `email`). `.Subscriber.Name`
is empty, so the request sets the subject to `Happy Birthday, {{ .Tx.Data.name }}! 🎉`.

The endpoint has no login, so keep port 9001 private (don't expose it to the internet).
Calling it after the 8 AM run sends the same people a second email.
