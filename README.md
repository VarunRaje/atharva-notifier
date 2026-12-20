# atharva-notifier

Sends a birthday email every morning at 8:00 AM (India time) to listmonk subscribers
whose birthday is today, through the listmonk API.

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

Other settings live in `conf/application.yml`, outside the jar, so you can change them
without rebuilding. The app reads `./conf/` relative to the folder you start it from.

To deploy, build the jar and keep the `conf` folder next to it:

```bash
./gradlew bootJar
# copy build/libs/atharva-notifier.jar and the conf/ folder to the server, then:
java -jar atharva-notifier.jar
```

To use a different folder, start it with
`java -jar atharva-notifier.jar --spring.config.additional-location=file:/path/to/conf/`.

## Docker / Dokploy

The image contains only the jar (no source code) and takes the same environment
variables (see Configuration); no `conf/` folder needed.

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

## Send on demand

```bash
# See who has a birthday today (sends nothing)
curl -X POST "http://localhost:8080/birthdays/send?dryRun=true"

# Send today's wishes now
curl -X POST "http://localhost:8080/birthdays/send"

# Send a wish to one subscriber, any day (they must exist in listmonk)
curl -X POST "http://localhost:8080/birthdays/send-to?email=priya@example.com"

# Send a wish to anyone, from the request body (no listmonk subscriber needed)
curl -X POST "http://localhost:8080/birthdays/wish" \
  -H "Content-Type: application/json" \
  -d '{"name": "Priya Kulkarni", "email": "priya@example.com"}'
```

`/birthdays/wish` uses listmonk's `external` transactional mode. The template receives
the first name as `{{ .Tx.Data.name }}` (and `full_name`, `email`). `.Subscriber.Name`
is empty, so the request sets the subject to `Happy Birthday, {{ .Tx.Data.name }}! 🎉`.

The endpoint has no login, so keep port 8080 private (don't expose it to the internet).
Calling it after the 8 AM run sends the same people a second email.
