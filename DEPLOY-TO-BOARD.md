# Deploying StreamKnockerz to the Dank Productions board

This is the staged production runbook. Everything below is additive — the
element deploys as its OWN Element Deployment; fake-the-music's deployment,
collections, and static mounts are never touched (all StreamKnockerz data
lives in `sk_`-prefixed Mongo collections).

**The artifact is compiled against the board's exact runtime: Elements
3.9.3-rc-3** (verified: the board's `/api/rest/version`), and the identical
build was rehearsed end-to-end (full show cycle, wipe rule, signups, host
roster) on a preview instance.

---

## The artifact

Built `.elm` (~13.4 MB, includes the Blender GLBs + all SFX + the show font),
published in this repo's `maven-repo` branch as a Maven-layout repository:

- **Browser download (for the dashboard upload):**
  https://raw.githubusercontent.com/doctordiggitydank/streamknockerz/maven-repo/maven-layout/com/streamknockerz2/element/elm/element-elm.1.0.25.elm
- **Coordinate (for the API path):** `com.streamknockerz2:element:1.0.25.elm:elm`
- **Repository URL (for the API path):**
  `https://raw.githubusercontent.com/doctordiggitydank/streamknockerz/maven-repo/maven-layout`

Verify the download: SHA-1 = `e57d8e165740cf02b3abdbfbf7b6b2b7451bc8fc`.

---

## Path A — Admin dashboard upload

1. Log into the board's admin panel: `https://fakethemusic.cloud.namazustudios.com/admin/`
   (your instance admin account; DoctorDiggityDank was granted elevation on
   the instance via the Namazu Cloud portal).
2. Open **Elements → Deployments**, create a NEW deployment (do not touch any
   existing one).
3. Upload the `.elm` from the download above.
4. Element path: `/com.streamknockerz.element`
5. Custom attributes for that path:

   ```properties
   sk.host.primary.login = doctordiggitydank
   ```

   (This is the PERMANENT primary host. It must be your actual Twitch login —
   the panel only recognizes the two hosts whose logins match this value plus
   the second host you set from inside the panel.)

6. Enable the deployment. On this runtime the element should load cleanly;
   if the REST surface doesn't answer after enabling, one server restart
   (`/admin/` → restart, or your usual instance restart from the Namazu Cloud
   portal) clears a warm-reload Jackson quirk on some chart builds.

## Path B — API (one curl with your own board session)

Log in however you normally do (dashboard login, or
`POST /api/rest/session` with your userId/password) and put the returned
`sessionSecret` in `$BOARD_SECRET`. Then:

```bash
BOARD_URL="https://fakethemusic.cloud.namazustudios.com"

curl -X PUT "$BOARD_URL/api/rest/elements/deployment/YOUR_DEPLOYMENT_ID" \
  -H "Authorization: Bearer $BOARD_SECRET" \
  -H 'Content-Type: application/json' \
  -d '{
  "state": "ENABLED",
  "name": "StreamKnockerz",
  "useDefaultRepositories": true,
  "repositories": [{ "id": "github-sk", "url": "https://raw.githubusercontent.com/doctordiggitydank/streamknockerz/maven-repo/maven-layout" }],
  "packages": [{
    "elmArtifact": "com.streamknockerz2:element:1.0.9.elm:elm",
    "pathAttributes": { "/com.streamknockerz.element": { "sk.host.primary.login": "doctordiggitydank" } },
    "pathSpiClassPaths": {
      "/com.streamknockerz.element": [
        "com.google.inject:guice:7.0.0",
        "dev.getelements.elements:sdk-spi:3.9.0-sk1",
        "dev.getelements.elements:sdk-spi-guice:3.9.0-sk1",
        "dev.getelements.elements:sdk-guice:3.9.0-sk1"
      ]
    }
  }]
}'
```

(For a NEW deployment use `POST /elements/deployment` with the same body
minus `"state"`, then the PUT above with the returned id to enable.)

The SPI jars (`*-sk1` versions) and the `.elm`+POM+checksums are all in the
same Maven-layout repo, so the resolution is self-contained.

---

## After it's live — verify in under a minute

```bash
# the game brain
curl https://fakethemusic.cloud.namazustudios.com/app/rest/streamknockerz/state
# {"mode":"NONGAME","phase":null,"season":1,...}

# the surfaces
curl -I https://fakethemusic.cloud.namazustudios.com/app/static/streamknockerz/bar.html   # 200
curl -I https://fakethemusic.cloud.namazustudios.com/app/static/streamknockerz/host.html  # 200
```

**OBS browser source (2560 × 500, bottom of the canvas):**
`https://fakethemusic.cloud.namazustudios.com/app/static/streamknockerz/bar.html`

**Host Panel:** `https://fakethemusic.cloud.namazustudios.com/app/static/streamknockerz/host.html`
— sign in with Twitch; only the two hosts see it linked from the
StreamKnockerz page (after the website element below is deployed).

## The website side (the hosts-only menu link)

The site's change is merged to `DankProductionsWebsite` main (PR #6). Deploy
the website element the way you normally deploy it
(`npm run build:element && mvn install` in that repo → its own `.elm`);
once both are up, the Host Panel link appears in the account bubble — but
only on the StreamKnockerz page and only for hosts.

## FTM safety, for the record

- Own deployment record, own REST mount (`/app/rest/streamknockerz`),
  own static prefix (`/app/static/streamknockerz/`).
- Every Mongo collection is `sk_`-prefixed; nothing reads or writes
  fake-the-music's data.
- The shared Twitch login (the board's one-login design) is only ever READ.
