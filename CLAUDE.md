# Treasure Client — notes for Claude

Treasure Client (TC) is a Minecraft client made by the TreasureClient org (owner: GitHub `theA1guy123`).
It comes in several editions that share one look, one mod list and one set of settings. **This same file is on
every branch of `TreasureClient/Treasure-Client-src`** (WASM, JS, Fabric, Rust, Launcher, Plugin). When you change it,
change it on all of them so they stay identical.

If you have Claude Code memory for this project (`MEMORY.md`), check it before porting or redoing anything: it
has the history of each feature, what was tried, and what the owner has already tested.

## The owner

- The owner is not a programmer. Explain things in plain words, make technical decisions yourself with sensible
  defaults, and finish every task by saying **what changed and what they should test**, in that order.
- "Don't do anything, just look" means discuss only: no edits, no builds, no commits.
- When the owner is brainstorming a future version ("for 1.6 I was thinking..."), collect the whole plan and
  confirm it before writing code. Direct requests ("add this", "fix that") mean act right away.
- The owner tests everything in the real game on their own devices. You can't run the game here (see Machine).
- Don't ask for more `.lag` screenshots or traces than the owner sends; use the ones you have.

## Editions

| Edition | Branch | Local folder | What it is |
|---|---|---|---|
| Browser, WASM | `WASM` (default) | `~/Treasure-Client-1.12-src-WASM` | Eaglercraft 1.12.2 (Java compiled to WebAssembly GC by TeaVM). The main edition. |
| Browser, JS | `JS` | `~/Treasure-Client-1.12-src` | The same client compiled to JavaScript, for devices where WASM doesn't load. |
| Fabric mod | `Fabric` | `~/Treasure-Client-Mod` | TC as a Fabric mod for real Minecraft Java 1.21.11, 26.1, 26.1.2, 26.2, 26.3, plus the Treasure Pack modpacks. |
| Rust | `Rust` | `~/Treasure-Client-Rust` | Browser beta built on Torch (Rust/Bevy, AGPL-3.0) with a 1.12 protocol translator. |
| Launcher | `Launcher` | `~/Treasure-Launcher` | Treasure Launcher: Rust + Tauri 2 desktop launcher (Linux, Windows, macOS). |
| Server plugin | `Plugin` | `~/Treasure-Client-Plugin` | Paper 1.21.11 plugin (needs PacketEvents): sends Treasure Client players the real modern blocks behind ViaBackwards. |
| Website | `main` of `TreasureClient/treasureclient.github.io` | `~/treasureclient.github.io` | https://treasureclient.github.io: play pages, downloads, changelog. Releases live in this repo. |

Other folders on the build machine:
- `~/tc-build`: browser build scripts (`build_all.sh`, `buildwasm.sh`, `buildjs.sh`), `tools/`, `wt/` (wasm-tools),
  `venv/`, and `mockups/` (overlay source `mockups/ui15/tc15.js` + `tc15.css`, harnesses, launcher mockup).
- `~/tc-profiler`: maps Chrome Performance traces to Java names using `.teadbg` files.
- `~/Treasure-Client-mod-jars`: the newest Fabric jars and Treasure Packs. The owner takes them from here.
- `~/Treasure-Client_JS` is not a git repo. Don't touch `~/cleanyourtv`. Never delete the owner's Minecraft launchers.

Beta site: https://treasureclient.github.io/Treasure-Client-src/ is republished by the `deploy-pages` workflow on
**every push to `WASM`** (it also takes `js.html` from the JS branch). So push JS before WASM.

## Rules that apply to every edition

**Commits and releases**
- Commit only when the owner says "commit". Then commit and push every edition that changed. Order for the
  browser: JS first, then WASM (the WASM push publishes the beta).
- Commit messages are plain-language summaries of what changed for players, ending with
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **No GitHub releases unless the owner explicitly asks.** Pushing branches is fine.
- Never commit `desktopRuntime/resources/assets/minecraft/textures/gui/title/forest_bg_1.png` / `forest_bg_2.png`
  (browser repos), or `vendor/azalea/azalea-client/tests/simulation/mod.rs` (Rust). Stage files by name or with
  exclusions; don't blindly `git add -A` in the Rust repo.

**Design**
- Optimizations are code-only and automatic: no new FPS caps during play, no lower resolution or quality,
  Dynamic Resolution stays OFF, never "turn this setting off" as a fix.
- Fixes are client-side.
- Each new mod gets its own box (its own row/tile) in the Mod Menu, in the right tab. Never put a new mod inside
  another mod's box. Video Settings holds settings, not on/off switches.
- The UI must be original. Take ideas from other clients, never copy their layouts.
- Mods use the same setting keys and defaults in every edition (for example `crosshairSize`, `boOn`, `hitAlpha`),
  so a feature behaves the same everywhere.

**Licences**
- Never copy All Rights Reserved code. MIT/Unlicense/public-domain code is fine with credit. Celeritas is LGPL
  (one reason the repo is public). Torch is AGPL: keep it in the Rust edition only, never mix it into Java code.
- Matching another client's public API or behaviour (names, documented functions) is fine; copying its code is not.

**Safety and privacy**
- Never expose the owner's Minecraft access token or any account token. Never ask for or accept passwords,
  secrets or tokens. The owner's personal details (email etc.) never go into code, commits, requests or files.
- Don't route around CORS or bot protection, and never send game assets through someone else's proxy.
- No cracked/offline play of real Minecraft; no cheats. Anything that moves, aims or attacks for the player is a
  cheat (servers ban for it). Never build a bypass for parental/kid-account chat restrictions.
- Tier Tagger: never MCTiers. Use Eaglercraft Ranked + EaglerTiers.
- If an auto-mode check blocks a command (`sudo apt-get`, running downloaded binaries, ...), don't work around it:
  tell the owner to run it themselves with `! <command>`.

## Machine

- Small disk (~24 GB, often only 1–5 GB free). Check `df -h /` before builds and commits. About 6 GB RAM, 8 cores.
- **Never boot the full game headless** (browser or Fabric): it runs out of memory. The owner tests.
- Java: TeaVM (browser) needs Java 21 (`build_all.sh` sets `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`); the
  Fabric mod's Gradle/Loom needs Java 25 (the system default).
- The browser clones are shallow and fetch only their own branch. To look at another branch:
  `git fetch --depth=5 origin JS:refs/remotes/origin/JS`. A full fetch would download GBs of old builds.
- Headless Chromium can hang here; to render SVG icons use `ffmpeg -i icon.svg out.png` instead.
- Target player device: fanless Celeron N4020 Chromebook (2 cores, 4 GB, no DevTools) that heat-throttles to about
  26% speed. The goal is 60 fps at base clock. Lag spikes there are CPU heat, not RAM.

---

## Browser edition (WASM + JS branches)

**Build both:**
```
B=~/tc-build; (bash $B/build_all.sh > $B/build.log 2>&1; echo "exit=$?" >> $B/build.log); grep -E "WASM_DONE|JS_DONE|VALID|WORKER_IMPORTS|error|exit=" $B/build.log
```
- It prints DONE even when javac fails: always grep the logs for `error`.
- It deletes the old HTMLs first, so only fresh builds remain. An interrupted build leaves no HTML; rerun it.
- `VALID` = `wasm-tools validate` passed. A TeaVM record `equals` bug can produce invalid wasm, so avoid
  `equals` on records in hot code and always check VALID.
- `WORKER_IMPORTS_OK`: every new wasm import needs a stub in the worker too, or singleplayer won't start.
- Outputs: `wasm_gc_teavm/javascript_dist/Treasure-Client_WASM.html` and
  `~/Treasure-Client-1.12-src/javascript/Eaglercraft_1.12_Offline_{en_US,International}.html`.
- Only JS: `bash ~/tc-build/buildjs.sh > ~/tc-build/b_j.log 2>&1; grep -h "error:" ~/tc-build/b_j*.log`.

**WASM vs JS.** Work happens in the WASM repo and is copied to JS. Copy a file only if the JS copy still matches
WASM `HEAD` (otherwise it has JS-only changes; merge by hand):
```
J=~/Treasure-Client-1.12-src; for f in $(git diff --name-only | grep -E '^(src|desktopRuntime)/'); do h=$(git show HEAD:$f | md5sum | cut -d' ' -f1); if [ -f "$J/$f" ] && [ "$(md5sum < $J/$f | cut -d' ' -f1)" = "$h" ]; then cp "$f" "$J/$f"; echo "copied $f"; else echo "SKIP $f"; fi; done
```
JS-only parts (never overwrite them with WASM versions):
- `src/teavm/java/net/lax1dude/eaglercraft/internal/*` (the JS runtime; e.g. `PlatformInput.java` is the JS
  counterpart of WASM's `src/wasm-gc-teavm/js/platformInput.js`, so runtime changes are redone by hand).
- `javascript/OfflineDownloadTemplate.txt` (overlay page plus the hidden EaglercraftML loader: keep the loader),
  `javascript/index.html`, ServerData resource packs (enabled in JS), the Gradle 8.5 setup.
- `wasm_gc_teavm/` in the JS repo is an old, unused copy.

**The overlay (menus, Mod Menu, HUD look).** The 1.5 UI is an HTML overlay on top of the game canvas. Its source
is `~/tc-build/mockups/ui15/tc15.js` + `tc15.css`; `python3 apply.py <files>` installs it between the
`/* ===== TC15:` and `/* TC15 END */` markers into all four copies: `wasm_gc_teavm/javascript/OfflineDownloadTemplate.txt`,
`javascript/OfflineDownloadTemplate.txt` (WASM repo), the JS repo's `javascript/OfflineDownloadTemplate.txt`, and
the Rust repo's `web/tc-overlay.js`. Edit tc15.* and re-apply to all four. Test it without the game:
`ui15/build_harness.sh`, serve `~/tc-build/mockups`, open `harness.html?menu=1` / `?mods=1&cat=hud` / `?cos=1`.
Game and overlay talk through storage keys (`tcmenu`, `tcmenuinfo`, `tcmenuact`, `tcmods`, `tchud`, `tckeys`, ...).

**Engine gotchas**
- Eaglercraft uses reversed depth (near = 1, far = 0).
- The frame renders to an offscreen FBO and is blitted. The WebGL context is `alpha:false, depth:false, desynchronized`.
- The HUD is cached in layers (`TCHudCache`: hotbar / own / server). Anything that changes per frame must feed
  the signature, or it won't redraw.
- TeaVM: arrays read back from generic maps can throw only in the browser (see the ViaItemRemap fix). TeaVM
  inlines small methods, so profiler names can mislead.
- Many perf mods are already ported (Celeritas, culling, ImmediatelyFast-style HUD, Lithium-style, Alfheim, ...).
  Check memory before porting another.

**Testing and profiling**
- In-game chat commands `.lag`, `.lag full`, `.perf` show what's slow.
- The owner records Chrome Performance traces (6x CPU throttle) as `~/download*` (check dates for the newest).
  Analyse with `~/tc-profiler` (`analyze.py`, `inside.py`, `callers.py`, `glctx.py`, `timeline.py`, `longtasks.py`).
- After every WASM commit: `cp wasm_gc_teavm/javascript/classes.wasm.teadbg ~/tc-profiler/classes_<short hash>.teadbg`.

**Commit (browser):**
```
EX=(':!desktopRuntime/resources/assets/minecraft/textures/gui/title/forest_bg_1.png' ':!desktopRuntime/resources/assets/minecraft/textures/gui/title/forest_bg_2.png')
git add -A -- . "${EX[@]}" && git commit -q -F msg.txt && git push -q
```
JS repo first, then WASM, then copy the `.teadbg`. The in-game version label is `brandTitle` in `GuiMainMenu.java`
(4 places; update it in both repos when the version changes, e.g. "Treasure Client 1.6 Beta").

---

## Fabric mod (Fabric branch)

- Gradle 9 + Loom 1.19 (Java 25), Fabric Loader 0.20.1, Fabric API per version (see `build.gradle` /
  `gradle.properties`, `-Xmx1400m` for this machine). Mojang mappings on 1.21.11 so names match 26.x.
- **Build:** `bash tools/build_all.sh [versions]` builds `builds/treasure-client-<ver>+<mc>.jar` for every version
  and copies each to `~/Treasure-Client-mod-jars`. A failure leaves `build_<mc>.log`; grep it for `error:`.
  One version only: `./gradlew build -Pmc=<mc>` (then copy the jar to the jars folder by hand).
- **Source folders** (`build.gradle` picks them per version):
  - `src/main`: shared code. It never touches version-specific classes directly; it goes through `compat`
    (`Gfx` drawing, `TCScreen`, `V` for screens/keys/HUD registration, `HudHooks`, `HandHooks`).
  - `src/v1_21` (1.21.11), `src/v26` (all 26.x), `src/v26_1` (26.1, 26.1.2), `src/v26_2` (26.2 and 26.3),
    `src/v26_2a` (26.2 only), `src/v26_3` (26.3 only).
  - Every mixin listed in `treasureclient.mixins.json` (required) must exist in every build, so a per-version
    mixin needs a copy in each folder set. Optional speed-ups go in `treasureclient.boosts.mixins.json`.
- **Mixins can only be tested in the real game, which can't run here.** Before building, check every target
  method name and descriptor against each version's Minecraft jar with `javap` (Loom caches:
  `~/.gradle/caches/fabric-loom/<mc>/minecraft-merged.jar`; 1.21.11 under `minecraftMaven/.../minecraft-merged-1.21.11-*`).
  After building, check that the 1.21.11 jar's mixins were remapped to `method_xxxx` / `field_xxxx` names. Watch for
  overloads (1.21.11 `ChatComponent.addMessage` has two with different intermediary names: give a full descriptor).
- UI drawing: `ui/Ui` works in CSS pixels like the browser (`Ui.begin()`/`end()`, `vw`/`vh`); themes in
  `core/Theme`. Mods are declared in `core/Mods` (`ModDef` with `Toggle`, `Choice`, `Slider`, `Colors`); icons are
  `textures/gui/icons.png`, 64 px cells, 8 columns, order = `Mods.ICONS`.
- **Treasure Pack:** `pack/mods.txt` + `python3 -I tools/build_pack.py` build `builds/pack/Treasure-Pack-*.mrpack`
  for all 5 versions (copied to the jars folder). Packs only link Modrinth downloads; never re-host other mods.
  Rebuild the packs whenever the jars change.
- Modrinth: the mod and pack are published by the owner. Don't upload anything yourself.
- **Commit:** `git add -A && git commit -F msg && git push` (jars and packs in `builds/` are committed too).

---

## Rust edition (Rust branch)

- Based on Torch (github.com/torch-client/torch-client, AGPL-3.0). Remotes: `torch` = upstream, `origin` = ours.
  Keep Torch credited. Torch's cheats are blocked (`registry::CHEATS`, `is_cheat()`); keep it that way.
- Toolchain: nightly from `rust-toolchain.toml`, target `wasm32-unknown-unknown`, wasm-bindgen-cli.
- **Build:**
  ```
  export PATH=$HOME/.cargo/bin:$PATH CARGO_BUILD_JOBS=4 CARGO_INCREMENTAL=0
  F=multiversion,full_font,skins,render_scale,resourcepacks
  bash tools/build_web.sh --no-default-features --features $F && python3 tools/pack_single_html.py web-output/default/site
  ```
  Never add the `eagler` feature (pulls in mio, breaks wasm). Output: `~/tc-build/rust-out/Treasure-Client-Rust.html`.
- It always joins as 1.12 (protocol 340): the translator is `src/eagler/legacy/` (chunks, entities, items, world,
  block entities, Via/TuffX+ support). Block/item/sound tables are TSVs from minecraft-data (MIT, credited).
- TC parts: overlay `web/tc-overlay.js` (injected by `tools/tc_overlay_inject.py`, same tc15 add-on as the
  browser), bridge `src/gui/tc_bridge.rs`, look `src/gui/tc_style.rs`, mods `src/tc_mods.rs`, chat mods `src/tc_chat.rs`.
- **Commit:** refresh the compiled page at `builds/Treasure-Client-Rust.html` on each Rust commit, and never stage
  `vendor/azalea/azalea-client/tests/simulation/mod.rs`.

---

## Treasure Launcher (Launcher branch)

- `core/` (treasure-core: Mojang versions, Java runtimes, Fabric, Modrinth, `.mrpack`, instances, sign-in,
  launching), `cli/` (`tl` test tool: `cargo run -p tl -- help`), `app/src-tauri` (Tauri 2 window), `app/ui`
  (plain HTML/CSS/JS in TC's themes), `tools/make_channel.py` (writes `channel.json`).
- Build/test here: `cargo build`, `cargo test -p treasure-core`. The Tauri app can't compile on this machine (no
  WebKitGTK): installers are built by GitHub Actions (`.github/workflows/launcher.yml`) on every push to `Launcher`;
  they're downloaded from the run's Artifacts. No releases unless asked.
- Sign-in: Microsoft device-code flow; the client ID comes from the `TREASURE_MS_CLIENT_ID` repo variable (or
  `core/src/auth.rs`) once Mojang approves the app. Tokens are redacted from logs and never leave the launcher.
  No offline/cracked accounts.

---

## Server plugin (Plugin branch)

- Paper 1.21.11 plugin, Gradle 8.14 + Java 21: `./gradlew build`, jar in `build/libs/`. PacketEvents 2.15+ is a
  required separate plugin (compileOnly, never bundled). Written from scratch: never copy TuffX+ code.
- Protocol (README.md): the client says hello on `treasure:hello` with the block names it can draw; the server sends
  palette + chunk runs + single blocks on `treasure:blocks` right after each chunk / block change packet. Client side:
  `TreasureBlocksClient.java` (WASM + JS), which places blocks through `TuffViaBlocks.placeState`.
- Protocol 2 (plugin 1.1.0+): for clients that set hello flag 1 it also sends the full height Y -64..319, i.e. all
  blocks below 0 and above 255 (1.12 states from PacketEvents' 1.12 table, modern ones by name) with light, zlib
  compressed, from a 2-thread pool with one ordered queue per player. Client side: `TCTallWorld` (on only when the
  plugin says the world is tall), extra sections in `Chunk.tcSection`, Celeritas section range -4..20. Older clients
  and plugins keep working at 0..255. Modern mobs still need client work.
- Downloads go in GitHub releases tagged `plugin-v<x>` (only when the owner asks; delete them when asked).

---

## Website and releases

- Release steps (only when the owner asks): build; copy the WASM HTML to `versions/1.12WASM.html` and
  `Offline_International.html` to `versions/1.12JS.html`; `gh release create V<x>` with
  `Treasure-Client_<x>_WASM.html` and `_JS.html`; update `changelog.md` + `changelog.html` (short, players' words);
  in `play.html` update `var RELEASE`, the `release-version` spans and the fallback download URLs.
- Keep `google5c58c995f10f29b6.html` (site verification). No TuffX+ anywhere on the site. The beta must stay
  play-only (not downloadable).
