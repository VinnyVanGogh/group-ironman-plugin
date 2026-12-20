# Screenshots to take before the next Hub update

Every image in `docs/images/` was committed between 2026-11-09 and 2026-11-30. The panel
and overlay code last changed on 2026-12-11, so all of them are stale and
`python3 tools/hub_ready.py .` will flag them. This list covers every screen the plugin
has, both the shots to retake and the new ones worth adding.

**Names:** use placeholder accounts only (`GIM1`, `GIM2`, `GIM3`). Crop or redact every
real name in chat, on the minimap and over heads.

**Format:** PNG, cropped to the panel or overlay plus a little game context, at 1x scale.
Save each at the path given. A shot marked **new** is not in the README yet: add it to the
README section named in brackets.

## A. Rendered from made-up scenes (`./gradlew screenshots`, run on the Mac)

`ReadmeShots` draws these from fixed data, so no account names are involved:

1. `settings-tab-leader.png`: the Settings tab as group leader, with editors listed.
2. `settings-tab-member.png`: the same tab as a member (read-only).
3. `settings-who-posts.png`: who posts what, each member's own choice per event.
4. `panel-group-hiscores.png`: a Group tab member without the plugin, levels from the hiscores.
5. `storage-log.png`: the Log tab with storage changes and activity since you last played.
6. `settings-thresholds-advanced.png`: Thresholds and Advanced settings.

## B. Captured from a running client (dev loader, all plugins)

Set up first: three placeholder accounts in one group with sync joined, GIM1 and GIM2
online, GIM3 offline. Shopping Run and Player Compare are loaded for shots 16–17.

### Sidebar panel tabs

7. `panel-group.png`: **Group**. GIM1 and GIM2 cards expanded (online, world shown), GIM3 collapsed and offline.
8. `group-sync.png`: the sync header before and after *Join group sync* (two shots side by side, or `group-sync-before.png` + `group-sync-after.png`).
9. `member-bank.png`: **Banks**. One member's last closed bank, a full one, with the GE total and the "last closed" time.
10. `storage-snapshot.png`: **Storage**. A filled group storage with the total value.
11. `find-panel.png`: **Find**. One item held in several places (a bank, an inventory, worn).
12. `find-chatbox.png`: the `::find <item>` reply in the chat box for the same item.
13. **new** `panel-activities.png` [Activities]: the **Activities** tab with *Live now* showing GIM1 in a boss run and GIM2 in a minigame; *All* filter.
14. **new** `panel-activities-bossing.png` [Activities]: the same tab with the *Bossing* filter.
15. **new** `panel-gear-bring-this.png` [Gear]: **Gear**, *Bring this* for Vorkath (or Zulrah), with missing items marked.
16. **new** `panel-compare.png` [Compare]: **Compare** with Player Compare loaded, after *Open group compare*, showing 2–3 members side by side.
17. **new** `panel-shopping.png` [Shopping]: **Shopping** with Shopping Run loaded, showing the group's lists with items someone already holds marked.
18. **new** `panel-compare-missing.png` and `panel-shopping-missing.png` [Compare/Shopping]: the same two tabs **without** the companion plugin, showing the one-line install message.

### In-game overlays

19. **new** `overlay-member-markers.png` [Group]: groupmates' names and highlights over their heads in a busy area (the GE works).
20. `group-events.png`: an event toast (a level-up or a valuable drop) in the current style.
21. **new** `overlay-event-toast-rare.png` [Group events]: a pet or rare-drop toast, the most eye-catching one.
22. **new** `overlay-sync-reminder.png` [Group]: the reminder shown when you haven't joined sync.
23. `docs/images/group-box/*.png`: retake all 10 group-box shots, compact/small/medium/large/wide × icons/text, with the same layout and names as now.

### RuneLite configuration (Configure GIM Utilities)

24. `settings-overview.png`: every section collapsed.
25. `settings-group.png`: *Group* open (sync, group key, what you share).
26. `settings-in-game.png`: *In-game* open.
27. `settings-discord-what-to-post.png`: *Discord: what to post* open. Check it against the README text.
28. `settings-discord-how-to-post.png`: *Discord: how to post* open.
29. `settings-discord-daily-digest.png`: *Discord: daily digest* open (the hour and the categories).

### What lands in Discord (test server, test webhook)

30. **new** `discord-event-post.png` [Discord]: one real event post (a level-up or drop) in a test channel.
31. **new** `discord-daily-digest.png` [Discord]: one daily digest message in the same channel.

Use a throwaway test server; crop the server name, the channel list and any real usernames.

## C. Cleanup

- `docs/images/settings-discord-connection.png` is no longer referenced by README or SETUP: the *Discord: connection* section moved to Discord Runner. Delete it, or move a retake to Discord Runner's repo.
- `docs/images/icon-source.png` is the icon source, not a screenshot. Leave it.

## Done when

- Every file above is committed.
- Each **new** shot is referenced in the README section named in brackets.
- `python3 tools/hub_ready.py .` exits 0.
