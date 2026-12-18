# StreamKnockerz

The weekly live Twitch game show — two hosts "knock" on streams via Twitch
StreamTogether, and the consenting streamer becomes the night's only contestant,
run through six timed segments. This repo is the whole game: the server-side
Namazu Elements element (game brain + REST API) plus the two web surfaces it
serves — the **Stream Bar** (OBS overlay) and the **Host Panel**.

Design source of truth: the **StreamKnockerz notebook** on the Namazu Cloud
Design Notebook (21 revisions; every decision in here traces to it).

## Layout

```
api/       Service interfaces + DTOs (the element's exported contract)
element/   Implementation — REST resources, services, Guice module, .elm packaging
  src/main/static/   Built web app (Stream Bar + Host Panel) — do not edit by hand
  src/main/elm/      Element attributes (serve prefix, REST root, host config)
web/       Vite/React source for the Stream Bar and Host Panel
  public/models/     The Blender-built GLBs (logo, chili pepper)
  public/sfx/        The show's sound effects
```

## Build

```bash
# Web app → element/src/main/static, then the full element (.elm artifact)
cd web && npm install && npm run build:element && cd ..
mvn install
# → element/target/com.streamknockerz.element-1.0.0-SNAPSHOT.elm
```

## Deploy

The `.elm` deploys through the Elements REST API (element deployments) onto an
Elements instance. Dev/verify flow: temporary instance → verify → (with the
operator's go-ahead) the Dank Productions board instance.

**Version note:** the element compiles against `elements.version` (currently
3.8.4). This MUST match the host's runtime — see the note in the parent pom.
The Dank Productions board runs a 3.9-line runtime; rebuild with
`-Delements.version=<board version>` before deploying there.

## Surfaces

| Surface | Path | Who |
|---|---|---|
| Stream Bar | `/app/static/streamknockerz/bar.html` | OBS browser source, 2560×500, bottom of the canvas |
| Host Panel | `/app/static/streamknockerz/host.html` | The two hosts (via the site's host-only menu link) |
| REST API | `/element/streamknockerz/rest/api/...` | bar/panel/site |

## Elements conventions honored here

- **FTM priority:** fake-the-music is the top priority on the board. This element
  shares nothing with it — separate REST root (`/element/streamknockerz/rest/api`),
  separate static prefix, all Mongo collections `sk_`-prefixed, and the shared
  Twitch login (the board's one-login design) is only ever READ, never written.
- Host identity derives read-only from the signed-in user (claims via reflection
  on 3.9-line runtimes, Elements name on 3.8.x) — the host roster is exactly two
  people: the permanent primary (`sk.host.primary.login`) plus one settable second.
