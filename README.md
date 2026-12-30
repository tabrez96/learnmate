<!-- about -->

# Learnmate

**A parent-supervised daily study mentor that teaches from your school syllabus and reports every test**

## Screens

### S01 · Parent home

See whether today's study happened and start a session

![S01 Parent home](design/screens/S01-parent-home/screen.png)

### S02 · Todays Material

![S02 Todays Material](design/screens/S02-todays-material/screen.png)

### S03 · Hand over

Confirm the session, note the session PIN and hand the device over

![S03 Hand over](design/screens/S03-hand-over/screen.png)

### S04 · Session home

The student sees today's plan and their progress, and continues

![S04 Session home](design/screens/S04-session-home/screen.png)

### S05 · Mentor

Learn today's topic step by step and ask questions

![S05 Mentor](design/screens/S05-mentor/screen.png)

### S06 · Test

Answer the session's test questions

![S06 Test](design/screens/S06-test/screen.png)

### S07 · Test result

See the score, what to review and the rewards earned

![S07 Test result](design/screens/S07-test-result/screen.png)

### S08 · End session (parent PIN)

A parent ends the session with the session PIN, or force-ends it with the fallback password as a last resort

![S08 End session (parent PIN)](design/screens/S08-end-session-pin/screen.png)

### S09 · Settings

Manage appearance, Telegram, the PIN and fallback password, subjects and their material, exam dates and the mentor

![S09 Settings](design/screens/S09-settings/screen.png)

### S11 · Session locked

Lock the session after 5 minutes with no activity, until a parent unlocks it with the session PIN

![S11 Session locked](design/screens/S11-session-locked/screen.png)

<!-- /about -->

## Releases

Every version tag (`v1`, `v1.1`, ...) builds a signed APK and attaches it to that tag's GitHub release as
`learnmate-<tag>.apk`. Download it from the repository's Releases page and install it on the tablet.

Every CI run on `develop` and on pull requests also attaches an installable debug APK to the run as the
artifact `learnmate-debug-<short sha>` (kept 14 days). Download it from the run's Summary page under Artifacts;
it is built without `local.properties`, so it points at `http://127.0.0.1:8000` with no device token.

Set these once under Settings > Secrets and variables > Actions:

| Secret                      | Value                                                     |
| --------------------------- | --------------------------------------------------------- |
| `LEARNMATE_SERVER_URL`      | The tunnel hostname, e.g. `https://learnmate.example.com` |
| `LEARNMATE_DEVICE_TOKEN`    | The same device token as in the server's `.env`           |
| `ANDROID_KEYSTORE_BASE64`   | The keystore file, base64-encoded on one line             |
| `ANDROID_KEYSTORE_PASSWORD` | The keystore password                                     |
| `ANDROID_KEY_ALIAS`         | The key alias (`learnmate` below)                         |
| `ANDROID_KEY_PASSWORD`      | The key password                                          |

Make the keystore once with the JDK's `keytool` and encode it:

```sh
keytool -genkeypair -v -keystore learnmate-release.jks -alias learnmate -keyalg RSA -keysize 4096 -validity 10000
base64 < learnmate-release.jks | tr -d '\n'   # paste the output into ANDROID_KEYSTORE_BASE64
```

Keep `learnmate-release.jks` and its passwords somewhere safe outside the repo: an update only installs over the
existing app if it is signed with the same key. If a secret is missing, the release workflow stops before building
and names the missing secrets.

To build a signed APK locally, set `ANDROID_KEYSTORE_FILE` (path to the keystore), `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD` as environment variables or Gradle properties, then run
`./gradlew assembleRelease` from `android/` (`cd android` first); without them the release APK is built unsigned.

## Development

### Server (`server/`)

Needs Python 3.14.

```sh
cd server
python3.14 -m venv .venv && . .venv/bin/activate && pip install -e ".[dev]"
alembic upgrade head                                    # migrate
uvicorn learnmate.main:create_app --factory --reload   # run
uvicorn learnmate.main:create_app --factory --reload --host 0.0.0.0   # run, reachable from a tablet on the LAN
pytest                                                  # test
python -m learnmate.rag.reindex                          # re-embed every chunk with EMBED_MODEL (run after changing it)
pytest tests/ingest --real                              # read real pages under data/eval/real/ with the real model (needs ANTHROPIC_API_KEY); output in data/eval/real/out/
pytest tests/rag                                        # retrieval eval (with EMBED_CACHE_DIR set): prints recall@6 and MRR, fails below 0.85
pytest tests/rag --real                                 # also the real set in data/eval/real/ (needs ANTHROPIC_API_KEY); see docs/retrieval-eval.md
python tests/rag/eval/make_photos.py                    # regenerate the eval notebook photos
python tests/ingest/make_fixtures.py                    # regenerate the ingest fixtures
# API calls need the header `Authorization: Bearer <DEVICE_TOKEN>` (only `/api/v1/health` is open)
ruff format . && ruff check --fix .                     # format
ruff format --check . && ruff check .                   # check
```

The database is `learnmate.db` in `DATA_DIR`.

Settings come from the environment:

| Variable                 | Meaning                                                 | Default                                |
| ------------------------ | ------------------------------------------------------- | -------------------------------------- |
| `DATA_DIR`               | Where the database and files are kept                   | `data`                                 |
| `DEVICE_TOKEN`           | Token the app sends on every request                    | empty                                  |
| `MODEL_MAIN`             | Model for lessons, answers and tests                    | `claude-sonnet-5-5`                    |
| `MODEL_FAST`             | Model for page reading and rewriting                    | `claude-haiku-4-5-20251001`            |
| `ANTHROPIC_API_KEY`      | Key for the AI provider                                 | empty                                  |
| `LLM_PROVIDER`           | `anthropic`, or `fake` for offline runs                 | `anthropic`                            |
| `EMBED_MODEL`            | Embedding model                                         | `BAAI/bge-small-en-v1.5`               |
| `EMBED_PROVIDER`         | `fastembed`, or `fake` for offline runs                 | `fastembed`                            |
| `EMBED_CACHE_DIR`        | Where downloaded model files are kept                   | fastembed's default                    |
| `RERANK_ENABLED`         | Turn on result re-ranking                               | `false`                                |
| `RAG_MIN_SIMILARITY`     | Relevance floor for search (see docs/retrieval-eval.md) | `0.53` (tuned for `bge-small-en-v1.5`) |
| `LLM_MONTHLY_BUDGET_USD` | Monthly AI spending cap                                 | `10`                                   |
| `LLM_PRICES`             | USD per million input/output tokens per model, as JSON  | Sonnet 3/15, Haiku 1/5                 |
| `LLM_WEB_SEARCH_USD`     | Price of one web search                                 | `0.01`                                 |

Chunks are embedded on the server with `EMBED_MODEL`. After changing it, run `python -m learnmate.rag.reindex`; start-up also re-embeds any chunk made with a different model. `tests/rag/test_fastembed_real.py` runs only when `EMBED_CACHE_DIR` is set; it downloads the model (about 70 MB) once.

The Telegram bot only starts when `TELEGRAM_BOT_TOKEN` is set (messages wait in the outbox until then); tests never need it. Times in messages use `TIMEZONE` (an IANA name, default `UTC`). The month for the AI budget follows `TIMEZONE`; alerts go to Telegram at 80% and 100%, once each per month.

Every product default in `server/learnmate/config.py` (PIN rules, lockouts, inactivity limits, grade bands) can be overridden by its upper-cased name, e.g. `PIN_LENGTH=6`.

### Android (`android/`)

Needs JDK 17 and the Android SDK.

```sh
cd android
./gradlew assembleDebug                 # build
./gradlew testDebugUnitTest             # test
./gradlew ktlintFormat                  # format
./gradlew ktlintCheck                   # check
./gradlew recordRoborazziDebug          # record screenshots
./gradlew verifyRoborazziDebug          # verify screenshots
```

Screenshots are stored in `app/src/test/screenshots`.

#### Classroom check (debug builds only)

A debug-only screen that checks whether a Google account can grant read-only Classroom and Drive access. Add your Android OAuth client id to `android/local.properties`:

```
google.androidClientId=<your Android OAuth client id>
```

#### Slice run (debug builds only)

A debug-only launcher uploads one real chapter to the server, waits until it is read, starts a learn session on it and opens the mentor screen, where you ask questions. It needs the server connection below and a real API key on the server.

See `docs/slice-report.md` for the procedure and results.

#### Server connection

Add the server address and device token to `android/local.properties`:

```
learnmate.serverUrl=http://192.168.1.20:8000
learnmate.deviceToken=<same value as the server's device token in .env>
```

Use the tunnel's `https://` hostname for a real install. A plain `http://` address (a LAN server) works only in debug builds.

See `docs/classroom-check.md` for the procedure and results.

### Docs (repo root)

```sh
npm install
npx prettier --write .   # format
npx prettier --check .   # check
```

### Deployment (`deploy/`)

See `deploy/README.md`.

```sh
cp deploy/.env.example deploy/.env   # once, if missing
docker compose -f deploy/compose.yaml config --quiet   # check
```

### Secret scan (repo root)

Install betterleaks 1.10.1 from its GitHub releases (the version CI pins in `.github/workflows/ci.yml`), then:

```sh
betterleaks git --redact --verbose .   # scan the full git history; fails on any finding
```

`.betterleaksignore` lists the fingerprints of known false positives (hard-coded test passwords in old commits under `server/tests/`). Add a fingerprint there only after confirming the finding is not a real secret.

### CI

GitHub Actions runs five jobs on every pull request: `server`, `android` (ktlint, unit tests, and the debug APK artifact), `prettier`, `deploy` (validates the Compose file) and `secrets` (betterleaks over the full git history).

`.github/workflows/release.yml` runs on every pushed `v*` tag and publishes the signed APK (see Releases).

---

<sub>Created with ❤️ by Dunder Mifflin agents</sub>
