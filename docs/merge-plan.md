# GIM Utilities — Open PR Review & Merge Plan (RUNELITE-713)

Prepared 2026-12-09 against `origin/main` = `6182ce71d2e0fa19516c0031e62cdb8fa2abc4bf`.  
**No PRs were merged and `main` was not pushed.**

## Baseline & Constraints

- **Token budget (`python3 tools/tokens.py`)**:
  - `origin/main` (`6182ce7`): **`199,921` bot tokens** (`174,600` raw chars/4).
  - Plugin Hub hard limit: **`200,000`**; project target: **`< 190,000`**.
  - **Critical blocker**: `origin/main` (`6182ce7`) sat only **79 tokens** under the 200k Plugin Hub cap (PR `#162` has since merged to `origin/main` `047722c`, bringing `main` to `199,749`). Merging `#162` (`-172`), `#160` (`-21`), and `RUNELITE-713` (`-76`) recovers `269` tokens (`199,652`), keeping `main` under the 200k cap — but that is still **not enough** for any of the four feature PRs (`#144`, `#127`, `#134`, `#132` add `+16,192` tokens combined, reaching `215,844`). **A dedicated token-reduction / extraction PR shedding at least 26,000 tokens (minimum `25,845`) is required before submitting all four feature PRs under the 190k target.**
- **Test baseline in this sandbox**:
  - `./gradlew test` on `origin/main` completes `1,071` tests with **`77` pre-existing headless-sandbox UI failures** (`RuneLiteLAF`/`FontManager` font I/O, Mockito `ByteBuddyAgent` attach in `AbovePlayerBannerTest`/`BankFiltersUiTest`, and `SwingDriverTest` file writes) and `11` skipped; all `983` non-UI tests pass.
  - Every rebased branch below was checked out and verified with `./gradlew test` (zero non-baseline failures; all new unit tests pass) and `bash scripts/preflight.sh` (`Nothing failed`).
- **Plugin Hub rules checked on every PR**: Java 11 compatible, no reflection, no direct `File`/NIO I/O, no `new Gson()` / `new OkHttpClient()`, no `Thread.sleep()`, no `java.awt.Desktop`, no game menu/widget writes (except `#162`, which *removes* the last `createMenuEntry` call on `main`), no `warning=` tampering, no new dependencies, no Hub manifest edits.

---

## Open PR Summary & Running Token Total

| Order | PR | Branch | Task | Status / Review | Token Δ | Running Total (no trim) | Notes / Blockers |
|---:|---|---|---|---|---:|---:|---|
| 0 | `main` | `origin/main` | `6182ce7` | Baseline | — | **199,921** | 3 pre-existing `preflight.sh` warns (`createMenuEntry`, floating `runelite-client`, non-empty version). |
| 1 | **#162** | `staypoint/task-69c753a0` (`31b57616`) | RUNELITE-712 | **Merged** (`047722c`) | **-172** | **199,749** | Sync-off banner says Shift + right-click; drops `onMenuOpened` (`createMenuEntry`), eliminating the only restricted-behaviour `WARN` in `preflight.sh`. |
| 2 | **#160** | `staypoint/task-54f7860f` (`00f6d28e`) | RUNELITE-685 | **Ready** (Sourcery Approved) | **-21** | **199,728** | Renames `GroupShopping` → `ShoppingRun` (`shopping-run` namespace). Clean merge (3 behind / 2 ahead). **Must merge before `#144`.** |
| 3 | **RUNELITE-713** | `staypoint/task-c3210dfc` | RUNELITE-713 | **This PR** (needs Board in-game test) | **-76** | **199,652** | Part 1 Discord webhook URL/clean/fallback + governance reload + visible skip reasons + this merge plan (plus local R05 token-budget cleanup in `DiscordRunner`/`GroupEventEngine`). Clean on `preflight.sh` & tests (5/5 new repro tests pass); stays under 200k Hub cap! |
| — | *(gate)* | *(new trim PR)* | *TBD* | **BLOCKER before feature PRs** | **>= -26,000** | *~173,652* | Required (min `25,845`) so all four feature PRs below (`+16,192` → `~189,844`) stay under the 190k target and 200k hard Hub cap. |
| 4 | **#144** | `staypoint/task-468b3fd7` (`1d23d831`) | RUNELITE-516 | **Blocked** (token cap + rename after `#160`) | **+8,094** | **207,746** | Editable "Bring this" per-boss lists & shopping list. Hub rules clean. Currently mergeable on `main` (3 behind / 7 ahead), but references `GroupShopping` / `docs/contracts/group-shopping-v2.md` — must rebase & rename to `ShoppingRun` (`shopping-run`) after `#160`. |
| 5 | **#127** | `staypoint/task-ebaa9acd` (`171c5ed1` local) | — | **Rebased; blocked on token cap & lease push** | **+2,608** | **210,354** | Looting bag contents & Wilderness risk value (skulled/unskulled). Uses `long` for prices (R19 clean). Rebased cleanly onto `origin/main`; `1084` tests (`77` baseline failed, all `13` new `RiskValueTest` + `PluginIdentityTest` pass); `preflight.sh` clean. |
| 6 | **#134** | `staypoint/task-23dbffa6` (`b53a8328` local) | RUNELITE-215 | **Rebased; blocked on token cap & lease push** | **+3,602** | **213,956** | Group vitals HUD beside character (HP, prayer, spec, run). Hub rules clean. Rebased cleanly onto `origin/main`; `1082` tests (`77` baseline failed, all `11` new `VitalsHudTest` + `PluginIdentityTest` pass); `preflight.sh` clean. |
| 7 | **#132** | `staypoint/task-5b99e469` (`c65b0355` local) | — | **Rebased; blocked on token cap & lease push** | **+1,888** | **215,844** | Share need and shop alerts (`STOCK_SHORT`, `REQUEST`). Hub rules clean. Rebased cleanly onto `origin/main`; `1079` tests (`77` baseline failed, all new `SharedAlertsTest` + `PluginIdentityTest` pass); `preflight.sh` clean. Note: `ShoppingBoard` / `shopAlert` moved to Shopping Run in `54968e3`. |
| ✗ | **#133** | `staypoint/task-87890032` (`89fe0b4b`) | RUNELITE-194 | **CLOSE — superseded by Shopping Run split** | *(+4,161)* | *(excluded)* | Clipboard list import (`ListImport`, `ShoppingTab`, `ShoppingList`, `ShoppingSync`, `RequestBook`). Every target class was deleted from GIM Utilities in `54968e3` and moved to Shopping Run. Do not merge or rebase here; port directly to the Shopping Run repo. |

---

## Why This Merge Order

1. **#162 (RUNELITE-712) first**: Shrinks token count (`-172`), already Sourcery-approved, zero conflicts with `main`, and removes the only `WARN` under `Restricted behaviour` (`createMenuEntry`) in `scripts/preflight.sh`.
2. **#160 (RUNELITE-685) second**: Shrinks token count (`-21`), already Sourcery-approved, clean against `main` and `#162`, and establishes the `ShoppingRun` / `shopping-run` contract name before `#144` touches shopping handoff code.
3. **RUNELITE-713 (this PR) third**: Fixes live Discord webhook failures (URL cleaning/query strings, invalid own-box fallback over leader-shared webhooks, governance reload on login/party update, and visible secret-free skip reasons). Touches only `Webhooks`, `DiscordRunner`, `GroupEventEngine`, `GroupService`, plus new tests and this doc — zero overlap with `#162` or `#160`.
4. **Token shrink PR fourth (hard gate)**: Shed at least `26,000` tokens (min `25,845`) before landing all four of `#144`, `#127`, `#134`, `#132` (`+16,192`) so the Plugin Hub bot stays strictly below `190,000` (hard cap `200,000`).
5. **#144 fifth**: Largest feature (`+8,094` tokens); rebase onto post-`#160` `main` to swap `GroupShopping` → `ShoppingRun` before merging.
6. **#127 sixth**: Touches `GroupCodec`, `MemberStatus`, `GroupService`, `PanelModel`, `GroupIronmanPanel`, `GroupIronmanPlugin`. Cleanly separated from `#134`/`#132` config positions (`#127` adds no new config switches in the `58+` range).
7. **#134 seventh**: Adds 10 `vitalsHud*` config switches at positions `61..70` (shifted past PR #128's `58..60`). Merge before `#132` or shift `#132`'s 5 `share*` positions (`61..65` → `71..75`) when merging both!
8. **#132 eighth**: Adds 5 `share*` config switches (currently rebased at `61..65` against `origin/main`; shift to `71..75` if `#134` merges first, and bump `PluginIdentityTest` switch count).
9. **Close #133**: Port `ListImport` to the Shopping Run companion plugin instead of re-introducing deleted `ShoppingTab` code into GIM Utilities.

> **Config position collision note between `#134` and `#132`**: Both branches were rebased independently onto `origin/main` (`6182ce7`), where the last position in `GroupIronmanConfig` is `60` (`memberOutline`). Therefore `#134` uses `61..70` and `#132` uses `61..65`. Whichever merges second will need a 5-line position shift (and `PluginIdentityTest` switch-count update).

---

## Conflicts Resolved on Rebased Branches

All three conflicting branches were rebased onto `origin/main` (`6182ce7`) in isolated clones under `.worktrees/` and verified with `./gradlew test` and `bash scripts/preflight.sh`.

### PR #127 (`staypoint/task-ebaa9acd`) → local commit `171c5ed134a750030de83ba1ff5b5bb58c92ff1a`
- `CHANGELOG.md`: Merged unreleased entry cleanly.
- `GroupCodec.java`: Kept `main`'s pet/slayer fields (`pt`, `sa`, `sn`, `sm`) alongside `#127`'s Wilderness risk/skull fields (`wd`, `sk`).
- `MemberStatus.java`: Preserved `wilderness` and `skulled` across `main`'s `withPet(...)` / `withTask(...)` builders and `equals`/`hashCode`.
- `GroupService.java`: Kept `followerName`/`slayerTask` alongside `wildernessRiskText`/`skulled`.
- `GroupIronmanPanel.java` & `PanelModel.java`: Dropped deleted `ShoppingTab.View` references from old `#127`, kept `main`'s `pet` display alongside `#127`'s Wilderness risk line.
- `GroupIronmanPlugin.java`: Resolved event/panel wiring cleanly.
- `PluginIdentityTest.java`: Updated switch count assertion to `113` (`main` `109` + 4 switches in `#127`).

### PR #134 (`staypoint/task-23dbffa6`) → local commit `b53a83289005230883a22e87c9ca40b2e16089d7`
- `BRIEF.md`: Appended `#134` section cleanly after `main`'s entries.
- `GroupEventEngine.java`: Updated `PluginIcons` constructor call to `main`'s 3-argument form.
- `GroupIronmanConfig.java`: Dropped deleted `overlayPathStop` key; shifted `vitalsHud*` positions `58..67` → `61..70` so they do not collide with PR #128's `memberMinimapDots`/`memberNames`/`memberOutline` (`58..60`).
- `PluginIdentityTest.java`: Updated switch count assertions (`119` switches, `16` on by default).

### PR #132 (`staypoint/task-5b99e469`) → local commit `c65b0355db8e23ed9270bfa6d0edbfbd63475013`
- `ShoppingBoard.java`: Removed (deleted in companion split `54968e3`; shopping moved to Shopping Run).
- `GroupService.java`: Dropped `shopAlert()` (depended on removed `ShoppingBoard`); kept `say(String)` and shared alert helpers for `STOCK_SHORT` and `REQUEST`.
- `GroupEventEngine.java`: Kept `SharedAlerts` handling (`STOCK_SHORT`, `REQUEST`) and `shopNear(...)` helper ready for a future Shopping Run contract event.
- `GroupIronmanConfig.java`: Shifted `share*` positions `58..62` → `61..65` past `memberOutline` (`60`).
- `PluginIdentityTest.java`: Updated switch count assertions (`119` switches, `15` on by default).

---

## Rebased Branch Push Status (Action Needed by Board)

`git_push_lease` for the ordered set (`#127`, `#134`, `#132`) was refused by the StayPoint daemon with the same 403 recorded in `docs/pr-sweep-2026-12-03.md`:

> `daemon refused the write (403): a write's Board request must name this run's preview of the same call` (`git_push_lease` accepts no preview/dry-run parameter).

All three verified commit objects exist in this repo's local object store (`.worktrees/` has been cleaned up via Board gate `834c835676fff858ff02f314`). Once ready to update those PR branches, run:

```bash
git push --force-with-lease=staypoint/task-ebaa9acd:b13b43b26a1cb71c6e0e4890da9a24d3f77af4f2 \
  origin 171c5ed134a750030de83ba1ff5b5bb58c92ff1a:refs/heads/staypoint/task-ebaa9acd

git push --force-with-lease=staypoint/task-23dbffa6:6edbe0213bda603cad7507d0dbb39aeb6273ca49 \
  origin b53a83289005230883a22e87c9ca40b2e16089d7:refs/heads/staypoint/task-23dbffa6

git push --force-with-lease=staypoint/task-5b99e469:3dc4b3d16ae2c08b28851f03a74d976cca519b9d \
  origin c65b0355db8e23ed9270bfa6d0edbfbd63475013:refs/heads/staypoint/task-5b99e469
```

---

## Ready-to-Post PR Review Comments

*(StayPoint runs have no unattended `gh pr comment` tool; paste or post these on each PR as appropriate.)*

- **#162 (RUNELITE-712)**: Reviewed against `origin/main` (`6182ce7`). Clean merge (0 behind / 2 ahead), Sourcery Approved, Hub rules clean, drops the last `createMenuEntry` call (clears the only restricted-behaviour preflight warning on `main`), and reduces token count by `-172` (`199,749`). **Recommended #1 to merge.**
- **#160 (RUNELITE-685)**: Reviewed against `origin/main` (`6182ce7`). Clean merge (3 behind / 2 ahead), Sourcery Approved, Hub rules clean, reduces token count by `-21` (`199,728` after `#162`). Pure rename `GroupShopping` → `ShoppingRun` (`shopping-run`). **Recommended #2 to merge (must land before `#144`).**
- **#144 (RUNELITE-516)**: Reviewed against `origin/main` (`6182ce7`). Hub rules clean and currently mergeable on `main` (3 behind / 7 ahead), but **blocked** on two items: (1) adds `+8,094` bot tokens (`~208k`, over the 200k Plugin Hub cap and 190k target — needs a token-trim PR first); (2) references `GroupShopping` / `docs/contracts/group-shopping-v2.md` and will need a rebase/rename to `ShoppingRun` (`shopping-run`) once `#160` merges.
- **#127 (Looting bag & Wilderness risk)**: Reviewed and rebased onto `origin/main` (`6182ce7`) → local commit `171c5ed134a750030de83ba1ff5b5bb58c92ff1a` (remote push blocked by StayPoint `git_push_lease` daemon 403; exact command in `docs/merge-plan.md`). Hub rules clean (uses `long` for prices, R19 compliant), `preflight.sh` clean, all `13` new `RiskValueTest` + `PluginIdentityTest` pass (`1084` run, `77` sandbox UI baseline). Adds `+2,608` tokens — **blocked on token-trim PR before merging for Hub submission.**
- **#134 (Group vitals HUD, RUNELITE-215)**: Reviewed and rebased onto `origin/main` (`6182ce7`) → local commit `b53a83289005230883a22e87c9ca40b2e16089d7` (remote push blocked by StayPoint `git_push_lease` daemon 403; exact command in `docs/merge-plan.md`). Dropped deleted `overlayPathStop`, updated `PluginIcons` 3-arg call, shifted `vitalsHud*` config positions `58..67` → `61..70`. Hub rules clean, `preflight.sh` clean, all `11` new `VitalsHudTest` + `PluginIdentityTest` pass (`1082` run, `77` sandbox UI baseline). Adds `+3,602` tokens — **blocked on token-trim PR before merging for Hub submission.**
- **#132 (Share need and shop alerts)**: Reviewed and rebased onto `origin/main` (`6182ce7`) → local commit `c65b0355db8e23ed9270bfa6d0edbfbd63475013` (remote push blocked by StayPoint `git_push_lease` daemon 403; exact command in `docs/merge-plan.md`). Dropped removed `ShoppingBoard` / `shopAlert()` (moved to Shopping Run in `54968e3`), kept `STOCK_SHORT` & `REQUEST` shared alerts + `shopNear()`, shifted `share*` config positions `58..62` → `61..65` (shift to `71..75` if `#134` merges first). Hub rules clean, `preflight.sh` clean, all new `SharedAlertsTest` + `PluginIdentityTest` pass (`1079` run, `77` sandbox UI baseline). Adds `+1,888` tokens — **blocked on token-trim PR before merging for Hub submission.**
- **#133 (Clipboard list import, RUNELITE-194)**: **Recommend closing this PR in `group-ironman-plugin` and porting to Shopping Run.** Every class it extends (`ShoppingTab`, `ShoppingList`, `ShoppingSync`, `RequestBook`) was deleted from GIM Utilities in `54968e3` when shopping split into the Shopping Run companion plugin. Adds `+4,161` tokens.

---

## Companion Follow-ups (Out of Scope Here)

1. **Discord Runner (`discord-relay-plugin@f6c205f2`)** — needed to finish eliminating silent webhook drops for Hub/post-split users:
   - Port the `Webhooks` URL/clean/`withGroup` fixes (`?thread_id=`, `?wait=`, `/api/vN/`, case-insensitive host, `<...>` angle brackets, Unicode edge whitespace `\u00A0`/`\u200B-\u200F`/`\uFEFF`, `!valid(url)` fallback to leader's shared webhook) into Discord Runner's `DiscordWebhook` / `Webhooks`.
   - Upgrade HTTP 4xx/5xx/429 and network (`status == 0`) failure logging in `DiscordSender.send()` from `log.debug(...)` (invisible in RuneLite's default INFO log) to `log.warn(...)` + once-per-session secret-free chat alert (status code + webhook label, never URL or token).
2. **Shopping Run** — port PR #133 (`ListImport`) and the `ShoppingBoard` shop-approach alert half of PR #132.
