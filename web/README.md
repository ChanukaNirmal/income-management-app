# කලුමල්ලිගෙ පඩිපත — agency web app

The Android agency app (`agency/`) as a web app, hosted on Vercel. It reads and writes the
same shared ledger the two Android apps use, so all three stay in step.

```
web/
  api/ledger.js         Vercel serverless proxy to the shared JSON blob (CORS lives here)
  public/index.html     the app shell
  public/app.js         screens, dialogs, install flow
  public/cloud.js       read/modify/write with retries (mirrors CloudStore.update)
  public/ledger.js      models, JSON codec, totals (mirrors core/ Models/JsonCodec/Money)
  public/styles.css     purple theme, phone-first
  public/manifest.webmanifest, public/sw.js, public/icons/   installable as a shortcut
  vercel.json           static output + functions + rewrites
  dev-server.mjs        local preview that behaves like Vercel
```

## Why the proxy exists

The ledger lives in one JSON blob at `superjsonblob.com`. That host sends **no CORS headers**,
so a browser cannot read or write it directly (`GET` and the preflight `OPTIONS` are blocked).
`api/ledger.js` runs on Vercel, where there is no browser CORS check, and adds:

- `Access-Control-Allow-Origin` for the web app
- payload validation, so a bad write cannot wipe the books
- the blob id stays on the server (override with the `LEDGER_BLOB_ID` env var)

## Deploy on Vercel

The web app is one folder inside the Android repository, so point Vercel at that folder.

**Dashboard** — *Add New Project* → import the repository → then:

| Setting | Value |
| --- | --- |
| Root Directory | `web` |
| Framework Preset | Other |
| Build Command | *(empty)* |
| Output Directory | `public` |
| Install Command | *(empty)* |

Deploy. Every later push rebuilds automatically.

**CLI**

```bash
npm i -g vercel
cd web
vercel            # first time, links the project
vercel --prod
```

Optional environment variable: `LEDGER_BLOB_ID` (defaults to the shared ledger).

## Install it on the phone as a shortcut

After the site is live (`https://<project>.vercel.app`):

**Android — Chrome**
1. Open the site.
2. Tap the **⋮** menu → **Add to Home screen** (or the **Install app** banner the app shows).
3. It opens full screen with no browser bars, like the Android app.

**iPhone — Safari**
1. Open the site in **Safari** (not Chrome).
2. Tap **Share** → **Add to Home Screen**.

The shortcut opens `/`, and the installed shortcuts `/?tab=payments` and `/?tab=projects`
open straight into that tab.

## Local preview

```bash
cd web
node dev-server.mjs 4173       # http://localhost:4173
node test-proxy.mjs get        # proxy: GET, CORS, validation, methods
node test-write.mjs            # add + delete a test payment, leaving the ledger as found
node check.mjs                 # headless render of the home screen
node check-install.mjs         # manifest, icons, service worker
```

`dev-server.mjs` serves `public/` and runs `api/ledger.js` the way Vercel does.

## What it does

- **මුල් පිටුව** — ගෙවා ඇති / ගෙවිය යුතු මුදල, මේ මාසයේ projects, මුළු ඇණවුම්
- **projects** — every project grouped by month
- **ගෙවීම්** — record a payment, edit one, delete one

A payment recorded here is unconfirmed until the personal app matches it against a bank SMS,
exactly as in the Android agency app. Deleting a payment writes a tombstone, so the personal
app removes it too. The personal app's bank details are never in this ledger.
