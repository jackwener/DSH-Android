# OpenCode Bridge on Android

`dsh-opencode-bridge` lets DSH use OpenCode's free models without an OpenCode install, account or API key. It
registers an LLM adapter plus a model catalog that it refreshes periodically, can trim reasoning from completed
turns, and rotates egress proxies. This page covers the native support this app adds for it.

## Install

Install from the in-app market, category "Models & providers" (entry category `models`, title "OpenCode Bridge").
The npm package is `dsh-opencode-bridge@1.2.4` (MIT, author Vikrant-Aleph,
https://github.com/Vikrant-Aleph/dsh-opencode-bridge). It requires Node `>=20.18.1` and declares no `dsh` engine
range; its peer dependencies require `@deepseek-ai/dsh-*` `>=0.2.1-rc.2`. The plugin exports
`name = 'dsh-opencode-bridge'` and `inject = ['llm']`. As published it does not load on the Android profile;
see Limitations.

## Native settings

The plugin detail screen carries a dedicated card above the generic per-row forms. It renders the plugin's
Schemastery `Config` through the app's normal native schema form; edits save instantly through
`android/ext/config/get|set` and persist in the profile patch. The generic form is not drawn a second time.

| Key | Default | Meaning |
| --- | --- | --- |
| `baseUrl` | `https://opencode.ai/inference/v1` | OpenAI-compatible endpoint the adapter calls. |
| `apiKey` | `public` | Key sent to that endpoint; OpenCode's free tier accepts the literal `public`. |
| `userAgent` | `opencode/latest/2.2.0/cli` | User-Agent sent upstream. |
| `client` | `cli` | Client identifier the adapter presents. |
| `requestIdHeader` | `false` | Send a per-request id header. |
| `toolStrict` | `true` | Request strict tool schemas. |
| `minOutputTokens` | `32000` | Minimum output-token budget per request. |
| `userAgentAttribution` | `false` | Append attribution to the User-Agent. |
| `tracing` | `true` | Enable tracing. |
| `project` | `global` | Project scope presented to the gateway. |
| `projectDirectory` | `""` | Project directory to present; empty means omit. |
| `providers` | `['opencode-bridge']` | Provider ids the adapter registers. |
| `includeDeprecated` | `false` | Include deprecated models in the catalog. |
| `extraModels` | `[]` | Extra model ids to add to the catalog. |
| `requestTimeoutMs` | `600000` | Per-request timeout. |
| `modelRefreshIntervalMs` | `300000` | Catalog refresh interval (max `2147483647`). |
| `requestImagePixelBudget` | `4194304` | Max pixels per request image. |
| `requestImageMaxBytes` | `1048576` | Max bytes per image. |
| `maxRequestImageBytes` | `20971520` | Max total image bytes per request. |
| `maxRequestImages` | `20` | Max images per request. |
| `trimCompletedReasoning` | `false` | Trim reasoning of completed turns. Declared `.volatile()`. |
| `toolResultImages` | `true` | Allow images in tool results. |
| `logLevel` | `warn` | One of `debug`, `info`, `warn`, `error`, `off`. |
| `logDir` | `""` | Log directory; empty means the plugin's default. |
| `logMaxBytes` | `524288` | Rotate a log file after this size. |
| `logMaxFiles` | `5` | Rotated files kept. |
| `logMaxAgeDays` | `7` | Delete logs older than this; `0` disables. |
| `proxies` | `[]` | Egress proxy URLs, rotated. |
| `proxyCooldownMs` | `60000` | Cooldown after a proxy fails. |
| `proxyStorePath` | `""` | Where the proxy store persists; empty means default. |
| `dumpRequestsTo` | — (unset) | Diagnostic: write every outgoing request body to this file; never enable by default. |
| `bunTransport` | `true` | Use the Bun transport when available. |

## Models in the composer

The app keeps no hand-written list of the bridge's models. Once the engine has started, and again whenever the model
menu opens, it calls the plugin-guard RPC `android/models/list` over the SDK channel (the channel of
`android/models/reasoning`, not the web client's `/api/*` routes). The engine answers with every provider route
registered in dsh's `llm` service and the models each lists at that moment:
`{ providers: [ { id, name?, models: [ { id, name?, description? } ] } ] }`.

`js/packages/plugin-guard/engine-models.js` implements it with `llm.listProviders()`, then `await llm.listModels(id)`
per provider on a 20 s deadline. Providers are asked in parallel, so the app waits one deadline rather than one per
provider, and one hung adapter cannot hold its request. A provider that cannot list comes back with `models: []` and
stays in the answer, so its route remains visible even when it lists nothing.

The bridge registers its routes through dsh's `llm` service (`registerAdapter`, `registerModelDiscovery`), so they
appear in that answer with no app-side registration. The app shows plugin-provided providers as read-only sections of
the composer's model menu, under the display names the engine reports: a model can be picked, the provider itself
cannot be edited there. The providers the app already renders from its own settings, and the DeepSeek routes, are
filtered out so nothing is listed twice. Selecting one routes the turn through `android/session/model` like any other
provider, and dsh validates that the route is registered. No API key is needed for the bridge: its adapter supplies
the free lane (`apiKey` defaults to `public`).

The app stores the last list it received and uses it until the engine sends a newer one. A conversation pinned to a
bridge model therefore still resolves after a restart, before the engine has refreshed anything, instead of looking
like a model whose provider disappeared.

No model id is hard-coded anywhere: the bridge's catalog changes from day to day, and the engine is the only source
of truth for it.

## What the phone does not have

Three endpoint families are registered on the web client's connection and do not exist on Android: live log
streaming under `/api/opencode-bridge-logs/*`, proxy testing and management under
`/api/opencode-bridge-proxies/*`, and the context-trim inspector under `/api/opencode-bridge-context/*`. The
cause is the disabled `connection` row and the disabled `ptc-runtime` row: without the former there is no
`ctx.connection.fetch` to register handlers on, and without the latter the plugin's Code Mode/PTC path is
inactive. Persisted seeds such as `proxies` and `logLevel` stay editable in the native form; only the live views
are missing.

## Verify it works

1. Enable the plugin in the market and confirm its row phase reports as active.
2. Open its detail screen; the native card lists the plugin's config keys.
3. Adjust `baseUrl` or `apiKey` only if you need a non-default endpoint.
4. Lower `modelRefreshIntervalMs` to force a faster catalog refresh.
5. Open the model picker and confirm the OpenCode models are listed in the bridge's own section.

## Limitations

- The plugin does not load on the Android profile as published: `lib/code-mode.js` statically imports
  `@deepseek-ai/dsh-tool-executor-ptc` (line ~20), a package the Android engine image does not ship, so the module
  throws before its own `ptcRuntime === undefined` guard (line ~56) can cope with a missing PTC runtime. `1.2.4` is
  the latest npm release and still has the static import. The fix belongs upstream: a lazy `await import(...)`, or the
  PTC package declared as an optional peer. Rewriting that one import as a guarded dynamic import in try/catch is a
  local, uncommitted patch to the installed plugin; it served only to check the model menu above on a device, it is
  not a supported step, and a reinstall from the market overwrites it.
- No web settings panel: the React half needs the web client and the `connection` row.
- No live logs, proxy testing or context-trim inspector.
- `trimCompletedReasoning` is volatile, so the phone cannot persist it through the profile; the engine may
  therefore omit it from the native form.
- The plugin's PTC / Code Mode path is inactive because `ptc-runtime` is disabled on Android.
- No device testing is claimed for the model menu yet: the app-side picker needs an engine built from this branch,
  because the release engine image predates `android/models/list`. The bridge itself was confirmed running on a
  device (`1.2.4`, `npm · Running · 2 tools`) with the native settings card, using the local patch in the first
  bullet, which is not shipped.
