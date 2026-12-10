# Shopping Run contract, v2 (GIM is a caller)

The contract is owned by Shopping Run: `docs/contracts/shopping-run-v2.md` in its repository. Shopping Run owns the
lists, requests, claims, storage and party sync. GIM Utilities only calls it, over RuneLite `PluginMessage`
(namespace `shopping-run`). The fixtures in `src/test/resources/contracts/shopping-run-v2/` are copies of Group
Shopping's; `ShoppingRunContractTest` checks every message GIM sends against them.

| GIM does | Message |
|---|---|
| Finds out whether Shopping Run runs | sends `hello`; `started` = installed, `stopping` = gone |
| Shopping tab "Open Shopping Run" | sends `open` |
| Gear tab "Add to shopping" | sends `addItems` onto the list `Shopping` |
| Gear tab "Request from group" | sends `request` |
| Group page "Shopping lists" | reads `listChanged` (name, item count, `removed`); read-only, forgotten on `stopping` |
| Request banners | reads `requestMade`, `requestClaimed`, `requestDone` with `own: true` |

`createList` is built and fixture-tested for callers that want a new list; the Gear tab does not use it yet.

## One-time import of the v1 bridge

GIM used to keep the lists in its group cache file. If that file still holds a `shop` entry, GIM sends the v1 `hello`
once the cache is read. Shopping Run answers `ready` (v1), GIM sends `restore` with the entry, Shopping Run merges
it and sends `bye` (v1). GIM then drops the entry from its cache file and keeps nothing. Shopping Run may also send
`ready` on its own; GIM answers it the same way, with an empty `restore` when it holds nothing. GIM no longer relays
party payloads, snapshots or `store`; Shopping Run syncs its own party.
