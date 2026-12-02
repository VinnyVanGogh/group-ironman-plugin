# Group Shopping contract, v2 (GIM is a caller)

The contract is owned by Group Shopping: `docs/contracts/group-shopping-v2.md` in its repository. Group Shopping owns the
lists, requests, claims, storage and party sync. GIM Utilities only calls it, over RuneLite `PluginMessage`
(namespace `group-shopping`). The fixtures in `src/test/resources/contracts/group-shopping-v2/` are copies of Group
Shopping's; `GroupShoppingContractTest` checks every message GIM sends against them.

| GIM does | Message |
|---|---|
| Finds out whether Group Shopping runs | sends `hello`; `started` = installed, `stopping` = gone |
| Shopping tab "Open Group Shopping" | sends `open` |
| Gear tab "Add to shopping" | sends `addItems` onto the list `Shopping` |
| Gear tab "Request from group" | sends `request` |
| Gear tab "Make shopping list" | sends one `request` and one `addItems`, both named `Bring this: <place>` |
| Group page "Shopping lists" | reads `listChanged` (name, item count, `removed`); read-only, forgotten on `stopping` |
| Request banners | reads `requestMade`, `requestClaimed`, `requestDone` with `own: true` |

`createList` is built and fixture-tested for callers that want a new list; the Gear tab does not use it yet.

## One-time import of the v1 bridge

GIM used to keep the lists in its group cache file. If that file still holds a `shop` entry, GIM sends the v1 `hello`
once the cache is read. Group Shopping answers `ready` (v1), GIM sends `restore` with the entry, Group Shopping merges
it and sends `bye` (v1). GIM then drops the entry from its cache file and keeps nothing. Group Shopping may also send
`ready` on its own; GIM answers it the same way, with an empty `restore` when it holds nothing. GIM no longer relays
party payloads, snapshots or `store`; Group Shopping syncs its own party.
