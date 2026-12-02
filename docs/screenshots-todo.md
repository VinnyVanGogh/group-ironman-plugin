# Screenshots to retake before the Hub submission

The screenshots in `docs/images/` were last committed on 2026-11-09 and 2026-11-11.
`GroupIronmanPanel` and the config changed on 2026-11-25 (companion split), so the
README and SETUP images need a retake. This run had no computer use and its sandbox
cannot load RuneLite's fonts, so nothing was retaken. Do not submit until these are done.

Use placeholder names only (`GIM1`, `GIM2`, `GIM3`). Crop or redact every real account
name (chat, minimap, over heads).

## Rendered by `./gradlew screenshots` (run on the Mac, fonts load there)

These come from made-up scenes (`ReadmeShots`), so no account names are involved:

1. `settings-tab-leader.png`
2. `settings-tab-member.png`
3. `settings-who-posts.png`
4. `panel-group-hiscores.png`
5. `storage-log.png`
6. `settings-thresholds-advanced.png`

## Captured from a running client (`./gradlew run`)

7. `panel-group.png`: Group tab with 3 members online.
8. `group-sync.png`: the sync header before and after *Join group sync*.
9. `settings-overview.png`, `settings-group.png`, `settings-in-game.png`: Configure GIM Utilities, each section open.
10. `settings-discord-what-to-post.png`, `settings-discord-how-to-post.png`, `settings-discord-daily-digest.png`: the Discord sections that remain in GIM's settings (the group's rules; Discord Runner owns the rest). Check each against the README text.
11. `member-bank.png`, `storage-snapshot.png`: Banks and Storage tabs.
12. `find-panel.png`, `find-chatbox.png`: the Find tab and `::find` in the chat box.
13. `group-events.png` and `docs/images/group-box/*.png`: the Group box and banners.
14. New: one shot of the **Compare** tab and one of the **Shopping** tab without the companion installed, showing the one-line install message.

`docs/images/settings-discord-connection.png` is no longer referenced by README or
SETUP (the *Discord: connection* section moved to Discord Runner). Delete it, or retake
it for Discord Runner's repo.
