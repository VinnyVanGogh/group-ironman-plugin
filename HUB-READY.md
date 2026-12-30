# GIM Utilities: Plugin Hub readiness

**2026-12-30:** the Compare tab is back inside GIM Utilities, so every step below that
installs or tests Player Compare no longer applies, and row 14's size is now **190,616**
by `tools/tokens.py` (margin 9,384). Nothing was submitted.

Checked 2026-11-29 against `main` (`28c1a03`) plus PR #147 (the v2 split, branch
`staypoint/task-1cab111b`). Features are unchanged (Hub freeze). Nothing was submitted
and nobody was contacted.

**Status: not ready to submit.** Three things only the Board can do are open: the
in-game test, the companion plugins reaching the Hub, and the retaken screenshots.

Legend: **done** = already true, **fixed** = changed in this PR, **BOARD** = only the Board can do it.

## Checklist

| # | Item | State | Evidence |
| --- | --- | --- | --- |
| 1 | `runelite-plugin.properties`: name `GIM Utilities`, author, description, tags, `plugins=` class, `build=standard` | done | `scripts/preflight.sh`: "manifest keys present" |
| 2 | `version=1.0.0` kept | done | Preflight warns "leave version empty", but `UpdateNotes.VERSION` must equal it (`UpdateNotesTest`). Harmless on the Hub, which builds from the commit. |
| 3 | Icon `icon.png` is a real 48x48 PNG, 2637 bytes | done | preflight |
| 4 | Licence BSD-2 at repo root (`LICENSE`) | done | preflight "permissive licence" |
| 5 | Third-party attribution: RuneLite region names and Time Tracking values (BSD-2), OSRS Wiki Group Ironman requirements (CC BY-NC-SA) | done | `THIRD_PARTY_NOTICES.md`, README footer |
| 6 | No reflection, processes, JNI/Unsafe, serialization, dynamic loading, `Thread.sleep`, blocking `shutDown`, `java.awt.Desktop`, forbidden HTTP client, constructed Gson | done | preflight, all "ok" |
| 7 | No network calls of its own (no OkHttp, URL or HTTP code in `src/main`), so no `warning=` is needed. Discord posting moved to Discord Runner. | done | `grep` for `okHttp\|newCall\|HttpUrl\|http(s)://` in `src/main/java` finds nothing |
| 8 | Party join is only ever a player click (*Join group sync* in the panel or via Shift + right-click on the sync-off banner, *Paste group key*); nothing joins on login | done | `GroupService.joinGroup`, `GroupSync.join`; preflight R24 flags `changeParty` at `GroupService.java:414` but it is the click path. Expect a reviewer question; the answer is in the Javadoc above `joinGroup`. |
| 9 | Config group `gimutilities` is specific and distinct from Hub "Group Iron Man" (`groupironman`) and Build Guard | done | preflight; `PluginIdentityTest` |
| 10 | No config key renamed without a migration | done | Removed keys are kept in storage; companions read them read-only (`docs/contracts/*.md` migration tables) |
| 11 | `log.info` in per-event paths | fixed | `GroupService` (account not in group) and `GroupEventEngine` (login burst held) now `log.debug` |
| 12 | Stale first-login chat text (welcome step 2 told players to paste a Discord webhook under *Discord: connection*, a section that no longer exists; the update notes advertised Compare and Path to) | fixed | `UpdateNotes.WELCOME` / `NOTES` now name Discord Runner, Player Compare, Group Shopping; `UpdateNotesTest` updated |
| 13 | Merge conflicts between the split (#147) and main's #142 / #145 | fixed | `GroupEventEngine`, `GroupIronmanPlugin` resolved for the split; `PathStopOverlay` and `PathStopMenuTest` removed (moved to Group Shopping); `NeverOpensWorldMapTest` now allows the three companion bridge classes to send `PluginMessage` |
| 14 | Size under the 200k automatic-review limit | done | `python3 tools/tokens.py`: **191,036** bot estimate (166,840 raw chars/4); main was 264,713. **Margin is 8,964 tokens; any feature added before submitting needs a matching cut.** |
| 15 | README and SETUP describe what ships (companions section, install hints, no dead Discord/Compare/Shopping sections) | done | `663fc4a`; every config key named in README/SETUP exists in `GroupIronmanConfig` (checked by script) |
| 16 | `./gradlew build` and tests | done, with sandbox failures | below |
| 17 | Screenshots match the current panel and settings | **BOARD** | Last retaken 2026-11-09/11; panel and config changed 2026-11-25. Shot list: `docs/screenshots-todo.md`. `tools/hub_ready.py` is not in this repo, so the freshness check was not run. |
| 18 | Agent scaffolding kept out of the published repo: `AGENTS.md`, `BRIEF.md`, `.claude/PLANNING.md`, `.staypoint/test.toml` are tracked | **BOARD** | `runelite-hub-submit` says keep these out; preflight does not fail on them. They contain no secrets or personal data (read `.claude/PLANNING.md`). Decide: leave, or `git rm` them in a follow-up. Not removed here because `AGENTS.md` is the agents' working instructions. |
| 19 | Slug is free in the Hub index | **BOARD** | Could not check (offline sandbox). Proposed slug `gim-utilities`; the name check is the `curl` in `runelite-hub-submit` section 5. Do **not** use `group-ironman-plugin`: `scripts/hub-watch.py` would derive `group-ironman`, which is another author's plugin. |
| 20 | Repo is public | **BOARD** | Not checkable from here. |
| 21 | Companion plugins on the Hub first or together | **BOARD** | See Blockers. |
| 22 | In-game test | **BOARD** | See below. |
| 23 | Write the Hub PR body last, from the submitted commit, with the "why this isn't a PR to an existing plugin" section | **BOARD** | `runelite-hub-submit` `references/pr-template.md` |

### Build and test totals

`./gradlew build` (StayPoint sandbox, RuneLite client 1.13.8): compile, jar and
`compileTestJava` succeed. **991 tests, 77 failed, 2 skipped, 912 passed.** All 77 are
sandbox environment failures, none from the code:

- 66 `FontManager` / `RuneLiteLAF` font load (headless sandbox)
- 8 Mockito/ByteBuddy agent init (4 `AbovePlayerBannerTest`, 4 `BankFiltersUiTest`)
- 3 `SwingDriverTest` (rendering in the sandbox)

(Classified from the JUnit XML. #147 reported 73 for the same causes; the 4 extra are
`AbovePlayerBannerTest`, which came in from main with #145.)
**On a real Mac (review 2026-11-29, head 165ead4): 994 tests, 2 failed.** The 2 were
`OwnCardWithoutSyncTest` (`syncOffKeepsYouOnlineWhileIdle`, `syncOffStillFillsYourOwnCard`):
the split dropped `pollAchievements`' `shop == null` guard, so the mock `Client.getIntStack()`
returned null and `Quest.getState` threw. Fixed in the test setup only (`ticksSinceQuests = 0`);
main code unchanged. **Not yet re-run:** this sandbox skips both tests (no Mockito agent), so the
post-fix total is unverified. Re-run `./gradlew test` on the Board's Mac and record the totals
here; the expected result is 0 failed.
`ContractTests` (`DiscordRunnerContractTest`, `PlayerCompareContractTest`,
`GroupShoppingContractTest`) and `UpdateNotesTest` pass.

## Blockers

0. **Order (Board 2026-11-29): Discord Runner and Group Shopping launch first. GIM submits
   to the Hub only after both are live.** `UpdateNotes.java` already tells players the
   companions are on the Hub, so it is only true once they are. Do not submit GIM before then.
1. **Companions are not on the Hub.** Players lose Discord posting, Compare and Shopping
   until they install them. Per the contracts: Discord Runner "must reach the Plugin Hub
   first (Board 2026-11-25)"; Group Shopping "should be on the Hub before (or with) the
   GIM update that removes the tab". Repos: `VinnyVanGogh/discord-relay-plugin`,
   `VinnyVanGogh/player-compare-plugin` (a "Group" source in Player Compare),
   `VinnyVanGogh/group-shopping-plugin` (name unconfirmed, repo may not exist yet).
   I could not check their Hub or repo status (no network). Submit them first or the
   same day, and confirm each plugin's slug and `PluginMessage` namespace match the
   contract.
2. **PR #147 and this PR are not merged.** The manifest commit below must be the main
   commit that contains both. Order: merge #147, then this PR (it is based on #147's
   branch, so it can only be merged after it).
3. **#142, #144, #145, #146 interplay.** #142 and #145 are already in main and are merged
   into this branch. #144 (shopping list edits) and #146 (digest embeds) touch code that
   moved to the companions; they need to be redone there or dropped.
4. **Screenshots and in-game test** (items 17, 22).

## In-game test (Board, before submitting)

Run `./gradlew run` from the repo root and log in with the Jagex Account steps at
<https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts>. Use a throwaway group
key. For party checks you need two clients (`-PaltHome`, see `SETUP.md` section on a second client).

Without any companion installed:

1. First login on a fresh profile: the four welcome chat lines appear; step 2 names
   Discord Runner, Player Compare and Group Shopping (no Discord webhook instructions).
2. **Group** tab: *Create group key*, then on the second client *Paste group key* and
   *Join group sync*. Nothing joins until you click. Members, stats, banks and the Log fill in.
3. Banks, Storage, Find tabs and `::find`: items from the second client show up.
4. Group box overlay, an event banner (level up or a drop; Shift + right-click > Dismiss clears it) and *Members on world map*.
5. **Compare** tab shows *Install Player Compare to compare your group*; **Shopping**
   shows *Install Group Shopping for shared shopping lists*; Settings shows
   *Install Discord Runner to post to Discord*.
6. Settings: every section opens; each name in `SETUP.md` exists; changing a switch is
   honoured (group-shared settings are read-only on a non-leader).
7. Turn the plugin off and on; log out and in; no errors in the RuneLite console, and no
   `INFO` line per event.

With the three companions installed (dev builds):

8. Discord Runner: on login, the hand-off completes (`hello` / `ready`); a level up posts
   to a test webhook; the old GIM webhook settings were picked up.
9. Player Compare: the **Compare** tab opens its Group view with the group's shared stats.
10. Group Shopping: the **Shopping** tab opens the lists; a list edit on one client
    appears on the other (party transport still goes through GIM).
11. Uninstall each companion and confirm GIM falls back to its one-line install message.

## Hub manifest (to use when the Board submits)

File `plugins/gim-utilities` in a fork of `runelite/plugin-hub`, branch off
`upstream/master` (workflow in `runelite-hub-submit` section 1):

```
repository=https://github.com/VinnyVanGogh/group-ironman-plugin.git
commit=<40-character sha of main after #147 and this PR are merged>
```

Get the sha with `git fetch origin && git rev-parse origin/main` after the merges. It must
be the full 40 characters. `main` is currently `28c1a035bc13e1ee68b9e623b62e65504ec8a72b`
(not the commit to submit: it predates the split). No `warning=` line: the plugin makes
no third-party network calls. One PR for this plugin; push fixes to it rather than
opening another.

## What I could not check

- Hub index slug, repo visibility and the companions' repo or Hub state: no network.
- In-game behaviour: never automated (project rules).
- `tools/hub_ready.py`: absent from this repo.
