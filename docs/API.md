# BSP-Core API for other mods

Package `com.mrgregles.bsp_core.api`. Compile against the BSP-Core jar; keep every call in one adapter class on your side. These classes are the only ones meant for other mods; anything else in the jar may change without notice. Nothing here is final until BSP-Core 1.1.

| Class | What it offers |
|---|---|
| `BspBank` | A player's Shatter Pieces: `balance`, `charge` and `credit` (callback on the server thread), `format`. |
| `BspTotems` | `placed(server, owner)` the owner's placed totems as `GlobalPos`; `isMain(level, pos)`; `totemAt(server, where)`; `beingStolen(server, owner)` with the thief and the fraction of the steal left; `upgrade(name)` to look an upgrade up by name; `highestLevel(player, buff)` / `highestLevel(server, uuid, buff)` across the player's carried totems, their totems placed on this server and, with network storage, their totems placed on the network's other servers (since 1.10.1, BSP-Teleport request R11; the other servers' levels are as last read, every `storage.noticeSeconds`, and a totem removed or stolen there stops counting for its old owner at the next read; the by-id form counts carried totems only for a player online here); `allPlaced(server)` and `placedNear(level, pos, radius)` as `Placed(owner, where)`; `stealRadius()`; `isTotem(blockState)`; `isTotem(itemStack)` a live Shatter Totem item (not a spent husk) and `giveBack(serverPlayer, stack)` hands a totem back without ever dropping it (both for inventory sync mods, see below); `thiefAt(level, pos)`; `stealsAnywhere(server)` / `stealsAnywhere(server, owner)` every steal running on this server and, with network storage, on the other servers as `StealAnywhere(serverId, local, dimension, pos, owner, thief, thiefName, fractionLeft)`. `thiefAt`, `beingStolen` and `stealsAnywhere` never load a chunk (since 1.4.5, BSP-Teleport request R10): a steal needs a thief standing there, so a totem in an unloaded chunk has none. `highestLevel` reads placed totems' levels from the ledger without loading their chunks (a totem whose levels were never kept, one not loaded since updating, is read from its block once). `forgetPlayer(server, uuid)` (since 1.4.5, BSP-Stress Test request ST-C1) leaves nothing of a player's totems and gives nothing back, online or offline; returns how many totems it took; the command is `/bsp totem forget <player>`. `destroyed(server, itemStack, by)` (BSP-InventorySync request R8; `public static void destroyed(MinecraftServer, ItemStack, String)`, safe to find by reflection) for a live Shatter Totem taken out of play for good by an admin: the totem is retired in the ledger, here and (over Redis) on the network's other servers, so no lost-totem rule gives it back and any copy of it that turns up is a husk; it is dropped from its holder's logout placements and the totems kept through a death (when they are online on this server), a transfer under way, the items owed on this server and the network's `pending_items`; one log line names the totem id and `by`. A spent husk or any other item is ignored; a second call for the same totem does no harm. Server thread only. Without Redis the other servers keep their own record of the totem until it reaches them. Since the version after 1.34.0 (BSP-Mobile requests M-R2 and MR-B1): `isFriend(server, owner, player)` and `blastProtection(level, pos)`; and, with BSP-Mobile installed, distances round a totem aboard a construct are measured where the construct is (M-R1). See "Totems aboard a construct" below. |
| `BspCoins` | (Since 1.4.3.) Shatter Coins carried as one balance in copper units: `tiers()` (keys, cheapest first), `value(tier)`, `worth(player)`, `pay(player, value)` (smallest coins first, change back; false and nothing taken when short), `give(player, value)` (largest first). Inventory coins only; the bank is `BspBank`. |
| `BspStorage` | (Since 1.4.5.) The JDBC driver BSP-Core uses (BSP-Teleport request R9): `jdbcDriver()` a new instance as `Optional<java.sql.Driver>` (the MySQL driver bundled, relocated, in the full jar; the server's own MySQL driver with the slim jar; else MariaDB's; empty when none), `jdbcDriverClass()` its class name, `jdbcUrlPrefix()` the URL scheme it takes (`jdbc:mysql://`, or `jdbc:mariadb://`). Connect with `driver.connect(url, props)`: `DriverManager` refuses drivers loaded by a mod class loader. Never name the relocated class yourself; it may move. |
| `BspScores` | (Since 1.4.5.) The leaderboard (BSP-RankUp request RU-R1): `score(server, uuid)` as `Score(player, name, rank, points, totems, bestTier)`, `points`, `totemsHeld`, `bestTier` (1 = Tier I to 5 = Tier V, 0 = none), `board(server)` best first. `tierPoints(tier)` (after 1.35.0, BSP-Server Utilities request SU-BC4): what one totem of that tier is worth, 1 = Tier I to 5 = Tier V like `bestTier`; 0 for any other number. Points are the sum of the player's totems' tier points (`scoring.tierPoints`), plus any score an admin set by hand (`/bsp score set`, since 1.8.2; never below 0, cleared at season end, and a player with only such a score has `totems` 0 and `bestTier` 0); a totem counts for its owner while placed and its carrier while carried; on a network the board is every server's combined, counting only the servers that refreshed their rows within `scoring.serverTimeoutMinutes` (30; since 1.11.1), so a server down longer than that drops its players' totems from the board (and a `ScoreEvent.Changed` with a negative delta fires) until it is back. Placed totems in a world the server does not have are not counted. Read from the last board: cheap to call. Rebuilt every `scoring.refreshSeconds` (30), on a single server within a second of a change. |
| `BspPlayers` | `isAdmin`, `isModerator`; Shatter Coins in hand: `coinValue`, `payCoins`, `giveCoins` (values in Copper); `isDimensionAllowed` (always false for Compact Machines rooms, see below). |
| `BspZones` | `isNoTotemServer()` / `isNoTotemServer(serverId)` / `noTotemServers()` (since 1.4.3): servers listed in `restrictions.noTotemServers` allow no totem placement anywhere (holding is allowed; `BspPlayers.isDimensionAllowed` is false for every world there). `isBlocked(level, pos, key)` for Anti Totem zone rules; keys `TOTEM_PLACE`, `TOTEM_DROP`, and for a teleport mod to enforce `TELEPORT_IN`, `TELEPORT_OUT`, `SET_HOME` (admins switch them on per zone in the Anti Totem block's Rules tab; off on a new block). |
| `BspTransfer` | For server transfers (`handBack(player, items, messageKey)` returns items to a player the way an arriving transfer does: totems recorded as arrived and given back without ever being dropped, the rest added or dropped; `messageKey` may be null for no message): `beginTransfer(player)` just before sending them away takes their carried totems and stores them for the journey (the arrival server hands them back) and tells the player; `endTransfer(player)` when the teleport is cancelled hands them straight back; `isTransferring(uuid)`. A transfer that does not happen within `restrictions.transferSeconds` (10) returns the totems by itself; a stored totem whose owner never logs in anywhere is placed back at the departure point after `restrictions.transferTotemTimeoutHours` (48). Without a shared database the totems are held in memory and placed at the departure point on a real logout, as usual. |
| `BspTeams` | Teams: `teamOf(server, uuid)` / `team(server, teamId)` as `Team(id, name, colour, leader, members)`; `sameTeam(server, a, b)` (teammates count as friends with every access flag on each other's totems; a player is not their own teammate); `teammates(server, uuid)`; `members(server, teamId)` as `Member(uuid, name, leader, onlineHere, server, seenMs)` (`server` is the network server they are online on, "" when offline; `seenMs` is wall-clock and never 0 for a member: at the latest it is the moment they joined, since they were online to accept, and it moves on at every login and logout seen on any server); `all(server)`. Team teleports: a teleport mod calls `teleportsHandledBy(modId)` once at setup and handles `TeamEvent.TeleportRequest`; `requestTeleport(player, target)` asks it the way the TELEPORT key does. Alliances: `allianceOf(server, uuid)` as `Alliance(id, name, teams)`; `allied(server, a, b)` (two different teams of one alliance; teammates are not allies); `allyFlags(server, owner, player)` (the perks the owner's team gives that ally as `TotemAccess` flags: CLOAK 16, WARD 4, ALARM 2, MACHINES 8, never UPGRADES); `allies(server, uuid)` as `Ally(uuid, name, teamId, teamName, colour, server, dimension, pos, seenMs)` (`server` "" when offline, `dimension` "" when not known yet, `pos` empty unless their team shares coordinates). Ally teleports: `allyTeleportsHandledBy(modId)` and `TeamEvent.AllyTeleportRequest`; `requestAllyTeleport(player, target)`. Otherwise read-only: players run a team from the Team screen. |
| `BspKits` | Kits: `kits(server)` / `kit(server, id)` as `Info(id, name, description, icon, items, inBrowser, once, cooldownSeconds, price, ranks, servers, grant, enabled, conditions)`; `status(player, id)` as `Status(state, number, text)` (states `READY`, `OWED`, `REDEEMED`, `COOLDOWN`, `CONDITION`, `RANK`, `SERVER`, `PRICE`, `SPACE`, `HIDDEN`; `number` is the seconds, pieces or slots the state names, `text` the ranks or servers; for `CONDITION`, `text` is the unmet condition's key and `number` its number); `redeem(player, id, then)` under every rule with the price charged; `give(server, uuid, id)` as a reward (no price, rank, cooldown, once or server rule; delivered when it fits, otherwise it waits for them); `owed(server, uuid)`; `timesTaken(server, uuid, id)`. Kits are made in the admin panel's KITS tab. |
| `BspMarket` | (Since 1.16.0, BSP-Server Utilities request SU-BC1.) The marketplace read-only: `openLots(server)` as `Lot(id, seller, sellerName, price, listedMs, endsMs, serverId, items)` and `openOrders(server)` as `Order(id, buyer, buyerName, item, wanted, filled, each, placedMs, endsMs, serverId)` (with `price()` and `toGo()`), lots and orders past their end (and orders with nothing left to send) left out; `lotsReadMs` / `ordersReadMs` and `refresh(server, then)` for the network copy. Server thread only. See "`BspMarket` and `BspLottery`" below. |
| `BspLottery` | (Since 1.16.0, BSP-Server Utilities request SU-BC1.) `summary(server, then)` as `Summary(pot, entrants, phase, lastWins)` with `Win(name, pieces, atMs)`; `entrants(server, then)` the names in; `phase()` `IDLE`, `COUNTING` or `DRAWING`; `connected()`; `draw(server, by, then)` as `/bsp lottery draw`. Server thread only. See "`BspMarket` and `BspLottery`" below. |
| `BspBounties` | (Since 1.19.0.) Bounties for a staff web page: `open`, `find`, `on`, `placedBy`, `huntedBy` as `Info` (notes included), `history` as `Closed`, `players(server, search, then)`, `targetRefusal`, `rules`; staff actions `add` (paid by the server), `remove` (with or without a refund), `extend`, `blankNotes`. Server thread only, no permission check. See "Bounties (`BspBounties`)" below. |
| `BspRiftChest` | (Since 1.33.0, `VERSION` 1, task EC-11.) The teams' Rift Chest stores for a staff panel: `stores(server, then)` as `Summary`, `store(server, team, then)` as `Detail` (every slot, tanks, upgrade tiers, log), and changes named by the store's stamp: `put`, `take` (to a player's items owed, or deleted), `setTank`, `setUpgrades`. Server thread only, no permission check. See "Rift Chest stores (`BspRiftChest`)" below. |
| `BspPlasma` | (Since 1.34.0, BSP-Weapons request WP-R7; `VERSION` 2 since 1.35.0, WP-R10.) The Wave Plasma in Power Cells and Plasma Batteries, as items: `isContainer`, `stored`, `capacity`, `drain`, `fill`, `containers`; `VERSION` 2: `power`, `stamp`. See "Plasma in cells and batteries (`BspPlasma`)" below. |

## Events

Package `com.mrgregles.bsp_core.api.event`, posted on `MinecraftForge.EVENT_BUS` on the server thread; notifications only, never cancelable.

| Event | When |
|---|---|
| `TotemEvent.Placed` | a totem with an owner now stands (placed, or claimed where none stood); `getOwner`, `getWhere` |
| `TotemEvent.Removed` | the totem is gone (picked up, mined, reissued, wiped); `getOwner` is who owned it |
| `TotemEvent.Moved` | (since 1.34.0) the totem was carried with the blocks round it by a base move or by putting one back; `getFrom` is where it stood, `getWhere` where it stands now, `getOwner` its owner. No `Placed` or `Removed` is posted for it |
| `TotemEvent.OwnerChanged` | the owner changed while it stood (a completed steal or an operator); `getPrevious`, `getOwner` (null = unclaimed) |
| `TotemEvent.StealStarted` | a steal began; `getThief`, `getThiefName`, `getSeconds`. Not fired for an attempt the steal-back rule refuses (since 1.12.0: a totem stolen from the thief or a teammate, within `kit.stealBackHours` of a kit handing them a totem); nothing starts then. Also fired for the steal of a set totem in a Totem Forge (`getWhere` is the forge's controller, `getOwner` the pourer), as is `StealEnded`, so the network's `steals` table and the raid rules cover it; `BspTotems.thiefAt` and this server's own `stealsAnywhere` entries look at placed totems only |
| `TotemEvent.StealEnded` | the steal ended; `isSuccess` (an `OwnerChanged` follows), or `getReasonKey` for why it failed. After 1.35.0 also `getTier` (1 = Tier I to 5 = Tier V, a set totem in a Totem Forge is 1; 0 when the event was posted without one), `isByOperator` and `getOperator` (the operator who finished the steal from the admin panel; null when the thief stood it out). The seven-value constructor stays |
| `RecallEvent.CrossServer` | the owner clicked a Recall offer for a totem on another server (`/bsp recall <server>`); `getTargetServer()` is that server's `storage.serverId`; a teleport mod moves them there and calls `setHandled()`; BSP-Core lands them near the totem on arrival |
| `SeasonEvent.Ended` | a season ended on this server; `getEndedNumber`, `isFullReset` (coins wiped too), `getBy`, `isSeasonReset` (a season reset: every player starts over in every BSP mod; implies `isFullReset`), `isOrigin` (typed on this server), `getResetMs` (when the season reset was made, the same on every server, even one that hears of it after a later season end; 0 when not a season reset). On a network each server fires its own when it picks the new season up. See "Season reset" below |
| `SeasonEvent.Wiped` | a player was wiped for a season reset on this server, at their first login since it, after BSP-InventorySync's restore; `getPlayer`, `getEndedNumber`, `isNewPlayer` (they had never played: nothing taken, only marked; posted for them too, so every player is heard of) |
| `ShopEvent.VenuesChanged` | one of this server's Market Stalls, Vendor Posts or Stall Displays was placed, assigned, changed, broken or learned as its chunk loaded; `getShopId` (null when unassigned). See "Shops (`BspShops`)" |
| `ShopEvent.Changed` | a shop record was saved or deleted here, or another server's change was read here; `getShopId`, `isDeleted`, `isHeard`. See "Shops (`BspShops`)" |
| `TeamEvent.Created` | a team was made; `getLeader`, `getTeamId`, `getTeamName` |
| `TeamEvent.Joined` | a player accepted an invite; `getPlayer` |
| `TeamEvent.Left` | a player is out: `getReason()` is `LEFT`, `KICKED` or `DISBANDED`; `getPlayer` |
| `TeamEvent.LeaderChanged` | the lead passed on; `getPrevious`, `getLeader` |
| `TeamEvent.Disbanded` | the team is gone (a `Left` with `DISBANDED` came first for every member); `getBy` is null for an admin command |
| `TeamEvent.TeleportRequest` | a member pressed TELEPORT on a teammate's row: `getPlayer()` (the `ServerPlayer` to move), `getTarget()` / `getTargetName()`, `getTargetServer()` ("" when the target is on this server); the teleport mod moves them under its own rules (no price for a team teleport; its cooldown and warm-up, destination access, zone flags, and its raid rule, which refuses a landing within 150 blocks of any running steal on the network) and calls `setHandled()` on every request it receives, refusals included (it tells the player why in its own words); only when nothing handled the event does BSP-Core say no teleport mod answered, which in practice means a pack without BSP-Teleport |
| `TeamEvent.Allied` | (`AllianceEvent`s carry `getAllianceId`, `getAllianceName` too.) the team made an alliance (alone in it) or joined one |
| `TeamEvent.AllianceLeft` | the team is out of its alliance (its leader left, it was disbanded, an admin ended it, or it broke it); `isEnded()` when the alliance is gone |
| `TeamEvent.AllianceBroken` | a member of the team started a steal on an ally's totem, so the team was thrown out (an `AllianceLeft` came first), or on a team it left within `alliance.leftStealHours` (no `AllianceLeft` then): `getThief`, `getOwner`, `isEnded`. The steal goes ahead |
| `TeamEvent.AllyTeleportRequest` | a player pressed TELEPORT on an ally's row on the ALLIES page: `getPlayer()`, `getTarget()` / `getTargetName()`, `getTargetServer()` ("" here); the team is the player's. A teleport mod asks the target first and moves the player only on accept, under its own rules, and calls `setHandled()` on every request |
| `ScoreEvent.Changed` | (Since 1.4.5.) a rebuilt leaderboard gives a player different points than the last: `getPlayer`, `getName`, `getPoints` (0 when their last totem left the board), `getDelta`, `getTotems`, `getBestTier`; none for the first board after a start |
| `KitEvent.Given` | a kit's items landed in a player's inventory; `getPlayer`, `getKitId`, `getKitName`, `getHow()` is `FIRST_JOIN`, `REDEEMED`, `REWARD`, `ADMIN` or `TEST` (TEST keeps no record) |
| `KitEvent.Owed` | a kit became owed to a player (a reward, an admin's gift or a first login that did not fit, or they were offline); it is delivered when it fits and they are settled in, or from the WAITING card in their browser |
| `TradeEvent.Completed` | a live trade at a Trade Post was made, after the pieces and items moved: `getFirst` / `getFirstName` (who asked), `getFirstGave` (copies), `getFirstPieces`, and the same for `getSecond` (who accepted) |
| `MarketEvent.Listed` | a player listed a lot on the marketplace, after paying the listing tax: `getLotId`, `getSeller`, `getSellerName`, `getPrice` (pieces, before tax), `getItems` (copies), `getTax` |
| `MarketEvent.Sold` | a lot was bought, after the pieces and items moved: the same, plus `getBuyer`, `getBuyerName` and `getTax` (what the buyer paid on top of the price; the seller paid the same at listing). Both go into the lottery pot, the bank account `Market.POT` |
| `PlayerResetEvent.Forgotten` | an admin reset a player to a brand-new player (`/bsp player reset`) and the reset reached this server: on the server it was typed on at once, on the others through Redis or, for a server that was down, its next read of the `player_resets` table. Forget the player's records kept on this server; only when `isOrigin()` is true, also the records the whole network shares (your database rows). `getPlayer`, `getName`, `getResetMs` (one value for every event of one reset), `getBy`. See "Player reset" below |
| `PlayerResetEvent.Cleared` | what the reset player carries was wiped on this server (at once if they were online and settled, else at their next login after an inventory sync mod's restore): inventory, ender chest, Curios, XP, effects, advancements, statistics and BSP-Core's persistent keys are already empty; `getEntity` is the player. Clear what your mod keeps on the player entity |

Upgrade names for `BspTotems.upgrade` are the constants of `TotemUpgrades.Buff` (for example `SWIFTNESS`, `RECALL`); the enum itself may be used directly.

`TRIPWIRE` (since 1.11.0) has levels 1 to 4, one per totem tier from Tier II; the level is the range bought, not the range the owner has picked with the NEXT key on its card. Every placed Shatter Totem is now a redstone source (`isSignalSource` is true); it gives 15 on every side, as weak power, while its Tripwire is set off, and 0 otherwise. The range setting is `TripRange` in the block entity and in the picked-up item's tag (absent = the highest range bought, 0 = off); the signal is `TripSignal`, in the block entity only. A Decoy Totem also reports `isSignalSource` (and gives 0), so dust cannot tell the two apart.

Two upgrades exist only for a teleport mod to read; BSP-Core sells them on the tree (Home spoke, Carried prices at half XP, three levels each) and does nothing with them itself: `EXTRA_HOMES` (meant as one more home slot per level) and `SWIFT_TRAVEL` (meant as 25 % off the teleport cooldown per level). Read them with `BspTotems.highestLevel`.

## Base relocation (`BspRelocation`, `RelocationEvent`; since 1.34.0, owner's Q78)
A relocation moves a box of blocks by an offset within one world, copying each block and its block entity data as they stand. No block's own `onPlace`, `setPlacedBy` or `onRemove` runs; `setRemoved` runs at the old place and `onLoad` at the landing. A mod that keeps data about its blocks by position outside the blocks moves it from these events.

| Event | When |
|---|---|
| `RelocationEvent.Check` | before a move starts, and again in the tick it reads the box; `refuse(reason)` stops it (the first reason is shown). `goes(pos)` says whether a block in the box goes: a region may be a sphere or another shape inside it. Nothing has changed yet |
| `RelocationEvent.Moved` | once the blocks stand at their new place, block entities loaded; also when an admin's restore puts a move back (`isRestore()`). `isMoved(oldPos)` says which positions went (a restore can leave some behind), `getOffset()` how far. `oldEntryWins()`: an entry your block made at its new position as it loaded is replaced by the old one (true), or kept and the old one dropped (false, only for a restore of a move stopped before this event was posted). May come twice for the same blocks (an interrupted restore is run again): look at what you hold |

Both carry `getServer`, `getDimension` (the world the blocks leave), `getToDimension` (the world they land in), `getMin`/`getMax` (the box the blocks leave, inclusive), `getOffset`, `contains(pos)`. Server thread.

`BspRelocation` (`VERSION` 5 since the version after 1.34.0; 4 in 1.34.0; 2 added `RelocationEvent.getToDimension()`, the landing's world when a move crosses to another world; within one world it equals `getDimension()`; 3 added the backups for a staff panel, below; 4 added `RelocationEvent.Check.goes(pos)`: whether that block goes, for a region whose shape is not the whole box; 5 added the full rollback and the lock, below):
- `handlesBlocksOf(namespace)`: call once at start-up when your mod moves what it keeps about its blocks. Until a BSP sister mod (`bsp_teleport`, `bsp_region_guard`, `bsp_server_utilities`, `bsp_inventorysync`, `bsp_mod_fixes`) calls it, any of its blocks in a box refuses the move.
- `isFrozen(level, pos)`: whether a move or a restore holds that place now (or a move stopped by a crash holds it until an admin restores it); nothing there may be broken, placed or used. For a teleport mod, a place to refuse as a landing.
- **Region Guard flag:** with BSP Region Guard installed, BSP-Core registers a state flag `relocation` (allow by default, category BSP-Core). A region that denies it keeps Base Teleporters from jumping into or out of it; claims of another team refuse a landing regardless.
- **Not safe yet:** the server config list `relocation.notSafeYet` (edited on the admin panel, SETTINGS, BASE TELEPORTER, and shared across the network) holds mod ids or block ids; a box holding one is refused before any handler runs. A sister mod that cannot yet move its blocks can ask the owner to list its id instead of refusing from `Check`.

**Backups for a staff panel (VERSION 3).** Every move is backed up before anything changes (kept `relocation.keepDays`, 14 by default). Server thread only; reads the world folder, so read when the panel opens, not every tick.

| Call | What it does |
|---|---|
| `backups(server)` | every backup on this server, newest first, as `Backup` records |
| `backup(server, id)` | one, or null |
| `restore(server, id, by, done)` | puts a move back for a staff member the panel checked (BSP-Core checks nothing, as `BspRiftChest`); `Result(ok, message)` says whether it started; `done` later hears how it ended. `by` ("Name (panel)") goes in the backup and the log |
| `forget(server, id, confirm, by)` | deletes a backup; one that did not finish needs `confirm` (forgetting lets both places go as they are) |
| `restore(player, id, done)`, `forget(player, id, confirm)` | the same for an admin in the game: BSP-Core checks `mayManage(player)` (admins) and answers with a sentence |

`Backup`: `id`, `state` (the last step reached: `DONE`, or where it stopped), `unfinished` (both places stay frozen until restored or forgotten), `restored`, `started` and `updated` (ms), `by` (who started it: "core x, y, z" for a Base Teleporter, a name for an admin's test move), `owner` (UUID; null for a test move or a backup made before VERSION 3), `ownerName` and `team` (as this server knows them now; null when unknown), `fromWorld`/`fromMin`/`fromMax` (the old place), `toWorld`/`toMin`/`toMax` (the landing), `positions`, `blocks` (counted), `blockEntities`, `entities`, `topBlocks` (the ten commonest, most first), `error`. A restore posts `RelocationEvent.Moved` with `isRestore()` as it lands.

**The full rollback (VERSION 5).** `restore` brings a base home as it stands now; a rollback puts it back exactly as its backup has it, and can be undone. Server thread only.

| Call | What it does |
|---|---|
| `previewRollback(server, id, undo, done)` | what a rollback (`undo` true: undoing one) would do, changing nothing. `done` gets a `Preview` now or some ticks later (chunks may load first). It reads both places whole: on a button, not a timer |
| `actions(server, id)` | what can be done with one backup now: `restore`, `rollback`, `undo` and `forget`, each null when it can be asked for, else a sentence saying why not; `forgetNeedsConfirm`. For a screen's buttons, when a backup is picked. Null when there is no such backup |
| `restoreThen(server, id, by, done)` | `restore`, whose `done` gets a `Result` as below |
| `rollback(server, id, undo, replace, by, done)` | runs it for a staff member the caller has checked. `replace`: also over what was built since where the base goes. `Result` says whether it started; `done` gets a `Result` when it ends: `ok` when all of it is back; not `ok` also when it then refused with nothing changed, or when a mod's part could not be put back (the sentence says which) |
| `setLocked(server, id, locked, by)` | a locked backup is never deleted, by age or by `forget` |
| `rollback(player, id, undo, replace, done)`, `setLocked(player, id, locked)` | the same for an admin in the game: BSP-Core checks `mayManage(player)` |

`Preview`: `possible` (when `builtInTheWay` is not 0, only with `replace`), `builtAt` (up to eight of those places), `blocksGone`/`blocksChanged`/`blocksAdded` (the base now against the copy), `itemsThatComeBack` and `itemsThatGo` (item id to count), `mobs`, `players`, `notCovered` (blocks whose mod keeps their contents outside the block: those contents are not in the backup), and `lines`: all of it as sentences for staff. Show the lines before asking to confirm. `Backup` also has `busy` (it, or a restore, rollback or undo of it, is running now: read again a little later), `rolledBack` (a full rollback, which can be undone) and `lockedBy` (null when not locked).

- A mixed network: the Base Teleporter adds packets (the Landing Beacon's name screen), so every server needs this version together (network protocol 30).

## Player reset (`PlayerResetEvent`)

(Since 1.23.0.) `/bsp player reset <name>` makes a player a brand-new player on the whole network, and the one command is meant to do it in every BSP mod. BSP-Core resets BSP-RankUp itself (its `AdminEdits.playerReset`, and the LuckPerms groups of RankUp's awards from the server the reset is typed on, when RankUp and LuckPerms are both installed there). Every other mod listens for the event and forgets its own records:

- Listen by class name so no new BSP-Core jar is needed to build: `Class.forName("com.mrgregles.bsp_core.api.event.PlayerResetEvent$Forgotten")`, then `MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, type, e -> ...)` and read `getPlayer()`, `getName()`, `getResetMs()`, `isOrigin()` by reflection. Do the same for `$Cleared` (`getEntity()`).
- `Forgotten` normally reaches each server once per reset (after a crash it can come again; compare `getResetMs()`), and a server that was down hears of it hours later. Delete shared rows (MySQL) only when `isOrigin()` is true: a late server must not delete what the player has made since the reset. Forget local copies (SavedData, caches) on every server.
- A reset older than a server's own record of resets (a server that joined the network later) is never posted there.
- `Cleared` comes on the server where the player is wiped, after BSP-InventorySync's restore and before kits and first-join items are handed over; it may come once per server for a mod that keeps per-server player files.

## Season reset (`SeasonEvent.Ended` with `isSeasonReset()`)

(Since the version after 1.24.1.) `/bsp season reset` ends the season and starts every player over on the whole network, and the one command is meant to do it in every BSP mod (owner decisions SR1 to SR16). What BSP-Core does is in the changelog. Every other mod listens for `SeasonEvent.Ended` and, when `isSeasonReset()` is true, resets what it keeps of players for the new season:

- Listen by class name as for the player reset, and read `isSeasonReset()`, `isOrigin()` and `getResetMs()` by reflection: older BSP-Core jars lack them (treat a missing method as false, or 0). Use `getResetMs()` to keep what a player gained after the reset, on a server that hears of it late.
- The event is posted on every server once that server's own BSP-Core records are cleared: at once on the server it was typed on (`isOrigin()` true, which has already reset what BSP-Core shares in the database), and on the others when they read the new season, at once through the Redis notice `season_reset` (payload `<reset number>|<new season number>`) or at their next season sync; a server that was down hears it when it starts. Change shared rows (MySQL) only when `isOrigin()` is true; forget local copies on every server.
- Right after the event every player on that server is sent off the network. Each player is wiped at their next login (`SeasonEvent.Wiped`), so per-player work can also wait for then. A player who had never played is only marked, and `Wiped` is still posted for them with `isNewPlayer()` true.
- What each mod is asked to do: BSP-RankUp, every ladder back to the bottom for every player (points, counts and bonus zero, rung rewards earnable again, LuckPerms tracks moved for offline players too), seasonal awards taken back, permanent awards and the seasons-survived count kept (and counted up), and no LuckPerms group off its ladders touched (VIP, bug hunter, staff, winners' groups); BSP-Region Guard, on every server, every plot bought from an admin back on sale at its original price with no refund and its owners and members removed, outlined claims removed, blocks left as built, and a plot paid with store credit refunded with a fresh ticket of each kind that paid (`BspStoreCredit.seasonRefundClaim(server, dimension, claimId)`, called on the claim's server for each claim given up; it knows the kinds of claims bought from this version on); BSP-Teleport, homes, access grants, back and offline positions wiped; BSP-InventorySync, pending gives and graves dropped (snapshots kept); BSP-Server Utilities, chunk-unloading entries cleared (the rules agreement stays); the proxy, every player's last server forgotten and every player disconnected on the `season_reset` notice.
- The proxy listens on BSP-Core's Redis channel as it does for `player_reset`: kind `season_reset`, payload `<reset number>|<new season number>` (for example `3|12`).

## Inventory sync mods (`BspTotems.isTotem(ItemStack)`, `BspTotems.giveBack`; BSP-InventorySync requests R1 and R2)

A mod that saves a player's inventory on one server and restores it on another must leave Shatter Totems to BSP-Core, or a totem is duplicated: one in the world (or waiting in BSP-Core's records for the player's return) and one in the synced inventory.

- `public static boolean isTotem(ItemStack stack)`: true for a live Shatter Totem, `bsp_core:shatter_totem` that is not a spent husk (a totem not yet given its identity counts as live). False for a husk, any other item and the empty stack. The same rule BSP-Core applies to every inventory. **A snapshot must never carry a stack this says yes to**: drop them before saving.
- `public static void giveBack(ServerPlayer player, ItemStack stack)`: puts the totem into the selected hotbar slot when it is empty, else the first free slot; the totem itself is never dropped. When the inventory is full, the item in the selected slot (or, if that holds a totem, the first slot that does not) is dropped at the player's feet to make room; when every slot holds a totem, the totem goes on the cursor. Server thread only. **A restore hands totems back through this call**: live totems found in an inventory that a restore is about to replace go back to the player through BSP-Core.

Both are plain static methods with exactly these signatures, so a mod may find them with `MethodHandles.publicLookup().findStatic` instead of compiling against BSP-Core. Since BSP-Core 1.4.1; the 1.4.0 jar and older have neither, so check `ModList` for version 1.4.1 or fall back when the lookup fails.

Logins wait for the restore (BSP-InventorySync request R3, since 1.4.1): when `bsp_inventorysync` is loaded and `storage.deliverOnRestore` is on, BSP-Core listens for `com.mrgregles.bsp_inventorysync.api.event.InventoryRestoredEvent` (by class name, like the kits) and only then strips coins from an older epoch, runs the season check and hands over the items owed to the player, locally and from the shared `pending_items` table. A sync mod should post that event once per login on the server thread, after its restore and after handing live totems back through `giveBack`. Until it arrives, BSP-Core leaves the player's `pending_items` rows in the database; after `storage.restoreWaitSeconds` (30) it settles the login anyway. Kits already wait for the same event (`kit.deliverOnRestore`). A login is never settled on a dead player (request R4): a player who logs in on the death screen is settled at the respawn, on the respawned entity; when they are also waiting for the restore, the countdown stands still until the respawn and the restore event, posted after it, releases them.

## Totems aboard a construct, friends and blast protection (BSP-Mobile requests M-R1, M-R2 and MR-B1; since 1.35.0)
All three are read-only, for the server thread, and load no chunk.

- `BspTotems.isFriend(MinecraftServer server, UUID owner, UUID player)`: true when `player` is on the access list of any totem `owner` has placed on this server, with at least one flag on. Listed with every flag off is no friend, and the owner is not their own friend. Teammates and allies are not looked at: ask `BspTeams`. Totems carried, or placed on another server of the network, do not count. A totem in an unloaded chunk is answered from the ledger; one the ledger has no friends for yet (not loaded since updating) is read once from its saved chunk on the disk, without loading it.
- `BspTotems.blastProtection(ServerLevel level, BlockPos pos)`: the chance from 0 to 1 that Fortify saves a block there from a blast (config `fortifyExplosionProtection`, for the strongest Fortify covering it), 0 when nothing covers it. `pos` may be a place in the world or a block aboard a construct. It only gives the chance: roll it yourself for each block.
- **World positions.** With BSP-Mobile installed, a totem, Totem Projector or other block aboard a construct is measured from where the construct is in the world, through `com.mrgregles.bsp_mobile.api.MobilePositions.toWorld(Level, Vec3)` and `toWorld(Level, BlockPos)`, found by name. Positions you pass in may be either kind. Without BSP-Mobile nothing changes.
  - `placedNear(level, pos, radius)` measures in the world; the `where` it returns stays the totem's own block, which is what `totemAt`, `isMain` and `thiefAt` take.
  - `stealsAnywhere` gives the world position in `pos`, for a rule that measures from a steal. A steal on another server of the network has the position from when it began.
  - Anchor: the chunks held for a totem or Totem Projector aboard are those round the place in the world it is over, checked once a second, and the chunk its own block stands in (outside the allowance).
  - `placed`, `allPlaced`, `beingStolen` and the `TotemEvent`s give the totem's own block. To measure from one, turn it into a world position first.

## Servers without totem placement (`BspZones.isNoTotemServer`)

Since BSP-Core 1.4.3. `restrictions.noTotemServers` lists servers by `storage.serverId`; keep the same list on every server. On a listed server a Shatter Totem cannot be placed or dropped anywhere, but may be held, and `BspPlayers.isDimensionAllowed` answers false for every world (so a region mod that treats "worlds where totems live" as PvP worlds sees none there). `BspZones.isNoTotemServer()` (this server), `isNoTotemServer(serverId)` and `noTotemServers()` let another mod show or use the rule. A totem carried at logout on a listed server goes back to the player's previous spot on a server that allows placement: with `storage.mode = "mysql"` those spots live in the shared table `totem_spots` (one row per player: server, world, block), and the request to the server that places the totem back is a row in `totem_returns` announced with the Redis kind `totem_return` (payload: the target server's id).

## Compact Machines rooms: never a totem

A fixed rule, not a setting: a Shatter Totem is never placed, dropped or left lying in a Compact Machines room (`compactmachines:compact_world`), whatever `restrictions.allowedDimensions` lists, and nothing switches it off. A room is reachable only through its machine, and a room whose machine is lost is emptied for good (BSP-Server Utilities), so a totem standing in one would be lost with it. `BspPlayers.isDimensionAllowed` answers false for that dimension, and the server logs one WARN at start for each time the list names it. The dimension is matched by its id; Compact Machines stays optional and BSP-Core loads none of its classes.

- Placing and dropping a totem in a room is refused, as in any world the list leaves out (the player sees "Shatter Totems can never be inside Compact Machines rooms").
- A player may carry a totem in their inventory inside a room. Their death and their logout send it to their last spot in an allowed world (a spot remembered in a room under an older config is skipped; the Overworld spawn as a last resort).
- A totem found standing or lying in a room anyway (a world from before the rule, a config that once listed the dimension, a command, a Totem Forge broken inside a room while it holds a set totem) goes to its owner: into their inventory when they are on the server, otherwise kept for their next login and counted in transit meanwhile. A totem nobody owns goes to the Overworld spawn; a bare totem block with neither owner nor identity (a `/setblock`, a schematic paste) is no totem and is simply removed. Each one is logged. Shortly after start (on a network server once its database is connected, two minutes at most; a totem found in a room waits until then) BSP-Core also takes out every totem its ledger has standing in a room, loading the chunk from disk to reach it. If Compact Machines is taken off a server, totems still standing in its rooms stay there (the log says so at start).

Since BSP-Core 1.17.1. Request SU-BC2 from BSP-Server Utilities.

## Steals across the network

With `storage.mode = "mysql"` every running steal is written to the shared `steals` table on `StealStarted` and removed on `StealEnded` (a server also clears its own rows when it starts, so a crash leaves nothing behind, and rows an hour past their expected end are dropped as stale). Each server reads the other servers' rows every `storage.noticeSeconds` and at once on a Redis notice, so `BspTotems.stealsAnywhere` answers from a cache and never touches the database on the server thread. A remote entry's `fractionLeft` is estimated from the start and expected end times; a steal pauses while the thief is outside the radius, so the estimate can run a little behind the real steal. Without network storage the list holds this server's steals only.

Requests from other mods live in their own vault notes (for BSP-Teleport: `BSP-Teleport/Claude Notes/Teleport - Requests for BSP-Core.md`).

## Teams across the network

With `storage.mode = "mysql"` the team record is the shared tables `teams`, `team_members` and `team_messages`; each server keeps a local copy (`bsp_core_teams`), writes every change through and announces it over Redis (kind `team`), and reads a team back when another server announces it. `BspTeams` and `TeamEvent` answer from the local copy, which is a moment behind a change made elsewhere; `TeamEvent`s fire only on the server where the change was made.

## Alliances across the network

With `storage.mode = "mysql"` the alliance record is the shared tables `alliances`, `alliance_teams` (one row per team in an alliance, with the perks it gives and whether it shares coordinates), `alliance_messages`, `alliance_reads`, `alliance_waits` (the waits after a break) and `alliance_former` (teams that left an alliance in the last `alliance.leftStealHours`: a steal between them still counts as a break). Each server keeps a local copy (`bsp_core_alliances`), writes every change through and announces it over Redis (kind `alliance`, the id; `-id` when it ended). Seating a team is one transaction that locks the alliance, counts the places and checks the waits, so two servers never fill one past `alliance.maxTeams`; a refused seat takes the team out again where it was accepted. Invites to a leader on another server travel as `alliance_invite`, and the break card as `alliance_broken` (the chat lines go through the notices table, so a player offline at the time hears them at login within its 15 minutes). Every five minutes each server reads all alliances and the waits again, dropping the alliances the database no longer has (except one changed on that server in the last half minute). Allied players' positions are written to `online_players` (`dim`, `x`, `y`, `z`, `pos_ms`) every `alliance.positionSeconds`.

## The marketplace across the network

With `storage.mode = "mysql"` the open lots are the table `market_lots` (one row per open lot: `id`, `seller`, `seller_name`, `price`, `listed_ms`, `ends_ms`, `server_id`, and `data`, the whole lot as SNBT with its items) and the Collect boxes `market_collect` (one row per stack, `uuid` and `item` as SNBT). A row leaves `market_lots` when the lot is bought, cancelled or ended, inside the same transaction that moves its money or its items. A purchase also puts the lot's items into the buyer's `market_collect` rows in that transaction. Emptying a box first marks its rows (`taking` = an attempt id, `taking_ms`), then deletes them once the items are delivered; rows marked for more than ten minutes are unmarked by the minute sweep, and a reader of the boxes should leave marked rows out. `market_attempts` (`id`, `ms`) records every listing by its lot id, and every write of items a server held while the database was away, so a server whose answer was lost can ask whether the change went in; rows older than 30 days are deleted. The lottery pot is the `bank_accounts` row of `Market.POT` (name "Lottery pot"). Every change is announced over Redis with kind `market` (empty payload); servers then read the open lots' ids and fetch only the lots they do not have (lots never change once listed), and do the same every minute. A lot that ends is closed by the server it was listed on (`server_id`), or by any server ten minutes after its end. A Collect box changed by a closing is announced with kind `mbox` (payload: the player's UUID). `MarketEvent`s fire only on the server where the listing or purchase happened. Other mods read the open lots and orders through `BspMarket` (below) rather than these tables. The Portable Banker's market unlock is the `bank_accounts` column `remote_market` (1 when bought), beside the Shopping Network's `remote_shops`; the season reset sets both to 0.

## The admin panel across the network

With `storage.mode = "mysql"` each server rewrites its rows of `admin_totems` (`server_id`, `dimension`, `x`, `y`, `z`, `owner_uuid`, `tier` 0 = I, `carried` 1 when in a player's inventory, the player's position then) in the same transaction as its `scores` rows, at every leaderboard refresh (`scoring.refreshSeconds`). The admin panel reads every player in `grants` (named from `bank_accounts`, else `scores`) and every server's `admin_totems`, and adds its own server's totems live. Since 1.11.1 both `scores` and `admin_totems` have `updated_at` (the database's time of the row's write, so the servers' clocks do not matter): readers leave out rows of other servers older than `scoring.serverTimeoutMinutes`, and rows older than 7 days are deleted at each refresh. Other mods should read `BspScores`, not this table.

## The daily login reward across the network

`bank.dailyRewardPieces` (default 50, 0 off) is paid once a day per player: at their first login of the day, or at midnight (on the shop clock, `shop.timeZone`) to everyone online. With `storage.mode = "mysql"` the table `daily_rewards` (`uuid` primary key, `day`, the last day paid as days since 1970-01-01 on that clock) is claimed with one conditional `UPDATE ... SET day = ? WHERE uuid = ? AND (day < ? OR day > ? + 1)` on a row made first with `INSERT IGNORE` (no locking read, so no gap locks, under any isolation level), in the same transaction that adds the pieces to `bank_accounts` and writes the `bank_log` row (type `GRANT`, `with_name` "Shatter Bank", `detail` "daily reward"); a missing bank row rolls the claim back. Two servers never pay one day; a day more than one ahead (a clock that ran ahead) does not block the real one. Without network storage the world keeps the last day paid (`bsp_core_daily_reward`). The day is read when the player arrives. A claim that could not be settled (the database away, its answer lost, no bank row yet) is tried again every 30 seconds for that day while the player stays online; trying again is safe. The chat line goes through the network's notices, so it reaches a player who moved to another server. A network server with `shop.timeZone` empty warns at start.

## The lottery across the network

Other mods read the lottery and draw it through `BspLottery` (since 1.16.0, below); it has no events. This is what it keeps and sends, for anyone reading the database or the logs.

**Who played.** Every player seen on the network is a row of `lottery_players` (`uuid` primary key, `name`, `seen_ms`, `ranks`, `op`, `server_id`), written by the server they are on at each login and logout. `seen_ms` only moves forward; `ranks` (the player's LuckPerms groups, lower-cased, comma-separated and sorted) and `op` (1 for a server operator) are as they were at that moment, so a draw can leave out ranks for players who are offline.

**Settings.** The shared state key `lottery_settings` (SNBT: `Days`, 1 to 90, default 7; `LeftOut`, the LuckPerms ranks left out, lower-cased and comma-separated, default `admin,mod,moderator,owner,staff`). A player is in a draw when they are not an operator, hold none of the ranks left out, and were seen within the days. Without network storage the records, the settings and the wins are in the world's saved data (`bsp_core_lottery`).

**The pot** is the `bank_accounts` row of `Market.POT` (name "Lottery pot"). It fills from the market's taxes and the shops' share of each purchase (`shop.lotteryPercent`); admins move pieces into or out of it with `/bsp lottery add|take <pieces> <reason>` or the admin page, logged on the pot as `ADMIN` rows with the admin's name and the reason.

**A draw** is run by the server it is started on (`/bsp lottery draw`, or DRAW on the admin page). It claims the shared state key `lottery_draw` (value `<draw id>@<ms>`; a claim older than two minutes is taken over), reads the players who are in and the pot, and refuses with nobody in or an empty pot before anything shows. It then tells every server over Redis with kind `lottery`, payload `start|<draw>|<pot>|<players>`; each server says in chat that the lottery is being drawn and counts 5 to 1, one a second. At the end of the count the drawing server picks the winner at random among the players who were in at the start (sorted by UUID; the seed is in its log) and pays them the whole pot in one transaction, which also writes both `bank_log` rows and puts the win at the front of the shared state key `lottery_wins` (SNBT, the ten newest: `Id`, `Name`, `Pieces`, `Ms`, `Entrants`, `Draw`). When the payout's answer is lost it reads `lottery_wins` to tell whether it went in. It then sends `won|<draw>|<uuid>|<name>|<pieces>|<players>` or `fail|<draw>|<reason>` (`empty`, `untouched` for surely not paid, `unsure` when even that could not be told, `stopped` when the drawing server stopped during the count), and frees the claim. The `bank_log` rows are of type `LOTTERY`: the pot's (negative, `with_name` the winner, `detail` "draw <id>") and the winner's (positive); a winner who was offline is told at their next login from that row. An operator on the drawing server at the moment of the draw is left out whatever was recorded. Without Redis on a network, only the drawing server shows the countdown.

**Safety.** A server meant to keep its records on the network whose database is not connected neither draws, nor moves the pot, nor changes the settings, nor records players: it never acts on its own old copies. The pot cannot be added to or taken from while a draw is running (a live `lottery_draw` claim). Every server records its online players as seen every five minutes and once while stopping, so a long stay never reads as away; a sighting whose LuckPerms lookup failed keeps the ranks stored before.

**What clients get.**
- `LotterySummaryPacket`, to every player when theirs changes (checked once a second) and at login: the pot, up to 60 names in, the count, the last three winners, the draw's phase on that server and the player's own standing. It feeds the `bsp_core:lottery` Score Screen board (`ClientLottery`; the Score Screen draws it itself, and its `BoardLine`s, the pot, the count and the winners, serve the Side look) and the Portable Banker's lottery card.
- `LotteryPagePacket`, in answer to `LotteryPageAskPacket`, which the Trade Post's LOTTERY tab sends about once a second while it shows (only from a player with a Trade Post screen open): the pot, up to 200 names in, the count, the asker's standing, the last five winners and the draw's phase.
- `LotteryAdminPacket`, in answer to `LotteryAdminActionPacket` (REFRESH, DAYS, RANK, ADD, TAKE, DRAW) from the admin page, operators only (permission level 2): the pot, the settings, the rank names (LuckPerms' loaded groups, the ranks left out and every rank seen), and up to 300 players seen since the season began with their standing.

Who is in and the winners come from a copy each server reads at most every five seconds (and again at once after a draw), shared by all three, so watchers cost no extra database reads.

## `BspMarket` and `BspLottery` (BSP-Server Utilities request SU-BC1)

(Since 1.16.0.) For a staff page that shows the market and lets an admin draw the lottery. **Server thread only**: from another thread (a web request) hand the call over with `server.execute(...)`. Every callback runs on the server thread; no argument may be null except `by`. Nothing in `BspMarket` changes the market, except that `refresh` first sends on what this server held while the database was away, as the minute's refresh does. Guard the calls (`NoClassDefFoundError`) to keep working with an older BSP-Core.

```java
server.execute(() -> {
    List<BspMarket.Lot> lots = BspMarket.openLots(server);       // newest first, ended lots left out
    List<BspMarket.Order> orders = BspMarket.openOrders(server);
    long age = System.currentTimeMillis() - BspMarket.lotsReadMs(server);
    BspLottery.summary(server, s -> show(lots, orders, s.pot(), s.entrants(), s.phase(), s.lastWins()));
});
// an admin's DRAW, after the panel has checked who may press it
server.execute(() -> BspLottery.draw(server, staffName, key -> reply(key)));   // ok, busy, unreachable, nobody, empty
```

**`BspMarket`**
- `openLots(server)`: `List<Lot>`, newest first. `Lot(String id, UUID seller, String sellerName, long price, long listedMs, long endsMs, String serverId, List<ItemStack> items)`: the price in pieces for the whole lot; `serverId` the `storage.serverId` it was listed on ("local" on a single server); `items` an unmodifiable list whose stacks are copies with all their data (enchantments, names, contents), which the caller may change.
- `openOrders(server)`: `List<Order>`, newest first. `Order(String id, UUID buyer, String buyerName, ItemStack item, int wanted, int filled, long each, long placedMs, long endsMs, String serverId)`: `item` one plain stack of 1 (a copy); `each` the pieces paid per item; `price()` is `wanted * each`, the whole price taken from the buyer when the order was placed; `toGo()` how many are still wanted.
- A lot or order is left out from its `endsMs` on, although the market holds it until it is closed (checked every 30 seconds; on a network by the server it was listed or placed on, or by any server ten minutes after its end). An order with nothing left to send is left out too.
- On a single server both read the world's saved data and are always current. On a network they answer from this server's copy of `market_lots` and `market_orders`, read again at start, every minute and whenever another server changes them (Redis kind `market` for lots, `orders` for orders). `lotsReadMs(server)` and `ordersReadMs(server)` say when the copy was last read whole (now on a single server; 0 before a network server's first read). While a network server's database is not connected, both lists are empty and both read times 0: never this world's own records in the network's place. `refresh(server, Runnable then)` reads both again and then runs `then`, whether the reads worked or not (compare the read times); it runs at once on a single server, and may never run if the server stops first.

**`BspLottery`**
- `summary(server, Consumer<Summary> then)`: `Summary(long pot, int entrants, Phase phase, List<Win> lastWins)`. `pot` is this server's copy of the pot's bank account; `entrants` how many players are in; `lastWins` the kept wins, newest first (at most ten), each `Win(String name, long pieces, long atMs)`.
- `entrants(server, Consumer<List<String>> then)`: the names of the players in, in alphabetical order ignoring case: seen within the lottery's days, and neither an operator nor holding a rank left out as last recorded (at each login and logout, and every five minutes while online). A draw checks again as it starts: anyone on the drawing server's operator list then is out, online or not.
- Who is in and the wins come from the copy the LOTTERY page and the Score Screen boards share, read again when older than five seconds (on a network from the database; a failed read keeps the last copy, and before the first good read there are no names and no wins). `then` runs at once when the copy is fresh or a read is already under way (the older copy), else once it has been read.
- `connected()`: false on a network server whose database is not connected (yet, or any more). Then `summary` answers a pot of 0, nobody in and no wins, `entrants` an empty list, and `draw` "unreachable".
- `phase()`: where the draw stands on this server. `IDLE`; `COUNTING` from a draw's start until its result is shown on this server, whichever server runs the draw (the winner is picked and paid as the count ends); `DRAWING` while a draw asked for on this server is being started (the claim, who is in and the pot checked), or is still being paid a minute after its countdown began.
- `draw(server, String by, Consumer<String> then)`: draws the lottery exactly as `/bsp lottery draw` does (the countdown on every server, the payout through the bank, the wins list), answering as the command does: `ok` (the countdown has begun), `busy` (a draw is running here or anywhere on the network), `unreachable` (the network could not be reached; nothing was drawn), `nobody` (no player is in) or `empty` (the pot holds nothing). `by` is written in the server's log as the one who started the draw (one line, at most 64 characters; "api" when null or blank). `then` runs at once on a single server and after the database answers on a network (never, if the server stops first). BSP-Core checks no permission here: the caller decides who may draw.

## Staff: bank accounts, refunds and market cancels (`BspBank`, `BspMarket`; the Bank & Market page)

(Since 1.18.0.) What the in-game admin page's BANK & MARKET screens read and do, for a staff web page (BSP-Server Utilities). Same rules as above: **server thread only** (hand a web request's call over with `server.execute(...)`), every callback on the server thread, no argument null. **No permission check is made here**: the caller decides who may refund or cancel, and passes who did it in `by` (at most 64 characters, e.g. `"Name (panel)"`). In game, admins may, and moderators holding the LuckPerms permission `bsp_core.admin.bank`. Guard the calls (`NoClassDefFoundError`, `NoSuchMethodError`) to keep working with an older BSP-Core.

```java
server.execute(() -> BspBank.findPlayer(server, "Wren_88", who -> {          // null: nobody by that name
    BspBank.account(server, who.id(), acc -> show(acc.pieces(), acc.coins()));  // null: the network's database is unreachable
    BspBank.log(server, who.id(), rows -> show(rows));                         // newest first
    show(BspMarket.lotsOf(server, who.id()), BspMarket.ordersOf(server, who.id()));
}));
// a refund of 320 pieces of row 1234, after the panel checked who may
server.execute(() -> BspBank.refund(server, player, 1234, 320, 0, false, staff + " (panel)", key -> reply(key)));
server.execute(() -> BspMarket.cancelOrder(server, orderId, staff + " (panel)", c -> reply(c.key(), c.piecesBack())));
```

**`BspBank`**
- `findPlayer(server, name, then)`: `Named(UUID id, String name)`, or null. Online here, known to the bank (on a network, anywhere on it), or in the server's profile cache.
- `account(server, player, then)`: `Account(UUID player, String name, long pieces, List<Integer> coins, boolean known)`. `coins` are the coins kept **in the bank** (not the Coin Vault, not the inventory), by tier, cheapest first, named by `BspCoins.tiers()`. On a network read from the database first (this server's copy if that one read fails); null when the database is not connected. `known` false: the bank never saw them (every figure 0; looking makes no account).
- `log(server, player, then)`: `List<Row>`, newest first, or **null** when on a network the database cannot be read (row ids are the database's: never shown from a copy), what the bank keeps (`bank.logDays`, default 90; `bank.logEntries`, default 500). `Row(long id, long ms, String type, String with, String detail, long pieces, int coinTier, int coinCount, String serverId, long refundedPieces, int refundedCoins, long refundOf)`:
  - `id`: the row's own number, never reused (on a network the database's `bank_log.id`). Use it to refund.
  - `pieces`, `coinCount`: signed from the player's side, money in positive. `coinTier`: an index into `BspCoins.tiers()`, -1 when no coins moved.
  - `type`: BOUGHT, SOLD, PAID, RECEIVED, DEPOSIT (coins banked as coins), CONVERT (coins turned into pieces: pieces +, coins -), WITHDRAW, GRANT, ADMIN, RENT, FEE, MARKET, TAX, LOTTERY, REFUND, BOUNTY (since 1.19.0). More may come: show an unknown type as it is.
  - `piecesLeft()`, `coinsLeft()`: what can still be refunded. `payment()`: PAID or RECEIVED. A REFUND row's `refundOf` is the row it refunds and `with` the staff member.
- `refund(server, player, rowId, pieces, coins, alsoOtherPlayer, by, then)`: reverses up to `pieces` and `coins` of the row (each at most what is left, either may be 0, not both): what the player lost comes back to their bank, what they gained is taken back. A coin conversion's coins and pieces are separate amounts, so a page offers "give the coins back" and "take back the pieces it made" apart. `alsoOtherPlayer`: a payment's pieces are reversed on the other player too; this needs the other player's own row of the payment (same amount, within a minute, enough left), which is marked as well, so a payment is never reversed on them twice. DEPOSIT and WITHDRAW rows (the player's own coins between pocket and bank) are not refunded. Each refund writes a REFUND row; parts add up, never past the row. The player (and the other player) get a chat line at once or at their next login. On a network it is one database transaction. `then` gets `ok`, or why nothing changed: `unreachable`, `no_row` (not kept any more), `amount`, `nothing`, `too_much`, `no_coins`, `not_payment`, `other_unknown`, `other_row` (the other player's row of the payment is gone or has too little left: nothing changed), `own_coins` (a deposit or withdrawal), `already` (refunded meanwhile), `short` (the player no longer has what would be taken back), `other_short`.

**`BspMarket`**
- `lotsOf(server, seller)`, `ordersOf(server, buyer)`: one player's open lots and orders, as `openLots` and `openOrders` have them.
- `cancelLot(server, id, by, then)`: the lot's items go to the seller's Collect box (any Trade Post), the listing tax stays paid. `cancelOrder(server, id, by, then)`: what the order still holds goes back to the buyer's bank. Both give `Cancelled(String key, long piecesBack)` with `key` `ok`, `gone` (already sold, cancelled or run out) or `unreachable`; the owner is told at once or at their next login; `by` goes in the server log.

## Bounties (`BspBounties`)

(Since 1.19.0.) What the admin panel's BOUNTIES tab reads and does, for a staff web page (BSP-Server Utilities). **Server thread only** (hand a web request's call over with `server.execute(...)`), every callback on the server thread, no argument null. **No permission is checked here**: the caller decides who may, and passes who did it in `by` (at most 64 characters, e.g. `"Name (panel)"`). In game, admins may, and moderators holding the LuckPerms permission `bsp_core.admin.bounty`. Guard the calls (`NoClassDefFoundError`, `NoSuchMethodError`) to keep working with an older BSP-Core.

```java
server.execute(() -> {
    show(BspBounties.open(server));                       // newest first, notes included
    show(BspBounties.history(server));                    // closed ones, newest first
    BspBounties.players(server, "wre", list -> show(list)); // targets to pick from, online first
});
// a staff bounty of 25,000 pieces on Wren for 3 days, with a 5,000 bonus inside the first day
server.execute(() -> BspBounties.add(server, staff + " (panel)", wren, "Wren_88", -1, 25_000, 5_000, 86_400_000L, 3 * 86_400_000L, "", r -> reply(r.key())));
server.execute(() -> BspBounties.remove(server, id, true, staff + " (panel)", r -> reply(r.key())));
server.execute(() -> BspBounties.extend(server, id, 86_400_000L, staff + " (panel)", r -> reply(r.key())));
```

- `Info(String id, UUID target, String targetName, UUID placer, String placerName, int coinTier, long amount, long bonus, long bonusEndsMs, long fee, long placedMs, long endsMs, String notes, String serverId, List<Hunter> hunters)`, with `Hunter(UUID id, String name, long acceptedMs)`. `coinTier` -1 for pieces, else an index into `BspCoins.tiers()`; `amount` and `bonus` are pieces or a count of coins of that tier. The bonus is paid on top only when the kill comes before `bonusEndsMs` (0: no bonus). `fee` is the pieces the placer paid into the lottery pot. A staff bounty's `placer` is `BspBounties.SERVER` and its `placerName` "Server". Times are epoch ms.
- `open(server)`: every running bounty (past-their-end ones left out until the sweep closes them, within 30 seconds); on a network this server's copy, at most a minute old. `find`, `on(target)`, `placedBy(placer)`, `huntedBy(hunter)`.
- `history(server)`: `Closed(Info bounty, String ending, long closedMs, UUID hunter, String hunterName, String by, boolean bonusPaid)`, newest first: `ending` is `CLAIMED` (`hunter` set), `CANCELLED` (by the placer, before anyone accepted), `EXPIRED`, `REMOVED` (staff, refunded), `REMOVED_NO_REFUND`, `TARGET_STAFF` (the target is staff now: everything refunded, the fee too); more may come. The newest 500; on a network kept 90 days.
- `players(server, search, then)`: `Player(UUID id, String name, boolean online, String refusal)` for every player the bank knows (anyone who joined; on a network every server's), name containing `search`, online first, at most 200. `refusal` (since 1.19.2, SU-BC3) is null when a bounty may be placed on them, else `staff` or `protected`, the same answer as `targetRefusal`, worked out once for the list. `targetRefusal(server, id, name)`: null, or `staff` / `protected` (staff and players under new-player protection cannot be targets); `add` checks it again.
- `rules(server)` (since 1.19.2, SU-BC3): `Rules(long minPieces, long maxPieces, long maxCoins, int maxDays, long minDurationMs, int notesMax, int maxOpen, int maxAccepted, int taxPercent, long piecesPerCopper)`, read from the config at each call (it may change while the server runs), with `maxDurationMs()` and `fee(value)`. A bounty of pieces asks `minPieces` (`bounty.minPieces`, 1,000) to `maxPieces`; of coins, 1 to `maxCoins` coins of one tier (a coin's worth in copper units: `BspCoins.value(tier)`; a copper unit is `piecesPerCopper` pieces at a bank). The bonus is 0 up to the same maximum. It runs `minDurationMs` (an hour) to `maxDays` (`bounty.maxDays`, 30) days. Notes over `notesMax` (`bounty.notesMax`, 256) characters are cut, not refused. `maxOpen` and `maxAccepted` are a player's limits; staff bounties have none and pay no fee. `fee(value)` is what a player's bounty pays on reward plus bonus (`market.taxPercent` rounded up, at least 1; 0 for none).
- `add(server, by, target, targetName, coinTier, amount, bonus, bonusWithinMs, durationMs, notes, then)`: a staff bounty paid by the server (nothing is taken, no fee, no limit per placer). `durationMs` from 1 hour to `bounty.maxDays` (30) days; a bonus needs `bonusWithinMs` shorter than that; at least `bounty.minPieces` pieces or one coin. The target is told. Keys: `ok`, `unreachable`, `time`, `price`, `bonus`, `bonus_time`, `staff`, `protected`.
- `remove(server, id, refund, by, then)`: off the board; with `refund` the placer gets the reward and bonus back (pieces to their bank, coins to their Collect box; the fee stays paid), without it nothing. The placer, every hunter and the target are told (at once or at their next login). Keys: `ok`, `unreachable`, `gone`.
- `extend(server, id, addMs, by, then)`: `addMs` more from the bounty's stored end (from now if it has passed), never past `bounty.maxDays` from now (it stops at that). On a network the database works it out from its own record, so two servers extending the same bounty at once both count, and a bounty this server has not read yet can be extended (since 1.19.2). The placer and the hunters are told. Keys: `ok`, `unreachable`, `gone`, `time` (`addMs` not positive), `max` (already ends as late as it may).
- `blankNotes(server, id, by, then)`: empties the notes. Keys: `ok`, `unreachable`, `gone`.
- Bank rows of these moves have the type `BOUNTY` (the fee's row in the pot is `TAX`).
- Every call answers its caller once the change is made, even when a chat line to a player fails (since 1.19.2, SU-BC3: the failure is a WARN in the server log). The same holds for `BspBank.refund` and `BspMarket.cancelLot` / `cancelOrder`, and in game for bank transfers, market sales and buy orders filled.
- The server log's line for `extend` gives what was added, the new end and the time left to the minute ("extended bounty b… on Wren_88 by 1 h 0 m, to end 21 Nov 14:02 (in 2 d 0 h 55 m)"); the players' line gives the time left to the nearest hour from a day up.

## Rift Chest stores (`BspRiftChest`)

(Since 1.33.0. `BspRiftChest.VERSION` 1; task EC-11, for BSP-Server Utilities' staff panel.) Every team has one Rift Chest store for the whole network (27 to 54 slots, up to three tanks, upgrades, a log of 100 lines). These calls read every store and let staff change one: give items back to a team, take items out to a player or delete them, set a tank, set the upgrades. There is no in-game staff screen for it. **Server thread only** (hand a web request's call over with `server.execute(...)`); every callback runs on the server thread, and may run before the call returns (a refusal that needs no database). No argument may be null except where named. **No permission is checked here**: the caller decides who may, and passes who did it in `by` (at most 64 characters kept; blank becomes "Staff"; e.g. `"Name (panel)"`). Guard the calls (`NoClassDefFoundError`, `NoSuchMethodError`). `VERSION` is a constant, which the compiler copies into your code: read the server's by reflection (`BspRiftChest.class.getField("VERSION").getInt(null)`).

```java
server.execute(() -> BspRiftChest.stores(server, list -> reply(list)));                  // null: the records cannot be reached
server.execute(() -> BspRiftChest.store(server, teamId, d -> reply(d)));                // null: no store (or unreachable)
server.execute(() -> BspRiftChest.put(server, teamId, d.summary().stamp(), items, staff + " (panel)", a -> reply(a.key())));
server.execute(() -> BspRiftChest.take(server, teamId, stamp, slot, 0, playerId, staff + " (panel)", a -> reply(a.key())));  // all of the slot, to the player
```

- `stores(server, then)`: `Summary(team, teamName, used, slots, tanks, openBy, waitingFor, waitingForName, waitEndsMs, stamp)` for every store, teams by name first, then disbanded teams' stores that wait for their old leader (`teamName` "", `waitingFor` the old leader, `waitEndsMs` when the wait ends, epoch ms; their items then go to that leader). `used` is the slots with something in them, `slots` how many the store has. `openBy` is `OpenBy(server, playerName)` while a server holds the store (null: nobody); `playerName` is "" for a moment's hold (a pipe delivery, another staff change). A server whose hold ran out less than 5 minutes ago still shows: it may only be cut off from the database with players in the store. `Tank(fluid, mB, capacityMb, locked, lockedFluid, plasma, out)`: the fluid's registry id ("" when empty), LOCK and the fluid it keeps, whether it holds Wave Plasma, whether its bucket slot is set to OUT. With network storage the list is read from the database (every store's full record: ask when the page needs it, not every second); a store open on this server is shown as it is here, one open on another server as last written (seconds behind). A store whose record cannot be read is left out.
- `store(server, team, then)`: `Detail(summary, slots, slotTier, tankTier, capacityTier, log)`: every slot the store has, in order (empty stacks for empty slots; copies with their NBT), the Slot, Tank and Capacity Upgrade tiers (0 to 3), and the log oldest first as `LogLine(ms, who, item, count, kind)`, `kind` one of `PUT`, `TAKE`, `SPILL`, `PIPE`, `STAFF_PUT`, `STAFF_TAKE` (more may come). A log line's `item` is the bare item (no NBT); a staff tank change is logged as the fluid's bucket in whole buckets (at least 1), an upgrade change as the upgrade item, `count` the tiers moved. A team whose store was never opened has none: `null`; `emptyStamp()` is the stamp to give such a team items with `put`.
- Items: send a slot as SNBT with `stack.save(new CompoundTag()).toString()`; build `put`'s stacks with `ItemStack.of(TagParser.parseTag(snbt))`. A stack over its stack size is spread over slots.
- **Every change names the `stamp` it read** (`Summary.stamp`, or the last `Answer.stamp`: an answer's stamp is always one you may pass next). It is refused as `stale` when the store changed since (a player, a pipe, another staff member), with the store's stamp now: read it again. It is refused as `in_use` (with `openBy`) while a server holds the store, as above, and as `busy` for the second this server takes to let it go after a player closed it: try again. Otherwise it is made under a short hold and written before the answer, which carries the new stamp. `unreachable`: the records could not be read or written, or the team id is neither a team nor a waiting store; `lost`: another server took the store before the write. Nothing changed in either case.
- Every change writes a staff line in the team's LOG (shown in amber as "<by> (staff)": what and how many, put or taken) and, once written, a line in BSP-Core's log.
- `put(server, team, stamp, items, by, then)`: puts every stack or none (`put`). The same items a player could put in: Shatter Totems, Decoy Totems, Shatter Coins and raid kit gear are refused, also inside containers and backpacks (`refused_item`, `row` = its index in `items`). `no_room`: not everything fits, `fit` = how many items (not stacks; part stacks are topped up first) would have gone in; nothing is put in.
- `take(server, team, stamp, slot, count, toPlayer, by, then)`: takes `count` items out of `slot` (from 0): at most what the slot holds, all of it when 0 or less; the answer does not say how many, so re-read. With a player id they become that player's items owed, delivered at their next login on any server (`taken`), in the same database write as the store's: both land or neither. With `toPlayer` null they are deleted (`deleted`). `bad_slot`, `empty_slot`.
- `setTank(server, team, stamp, tank, fluid, mB, by, then)`: tank from 0; sets it to `mB` of `fluid`, or empties it with a null fluid, `Fluids.EMPTY` or `mB` 0 (`tank_set`). Get the fluid with `ForgeRegistries.FLUIDS.getValue(new ResourceLocation(id))`; a flowing fluid is kept as its source (`minecraft:water`), as pipes put it in. Wave Plasma is never set by hand (`plasma`, also when the tank holds plasma: empty it first); a tank holding plasma can be emptied. `no_tank`, `too_much` (over the tank's size), `locked` (LOCK keeps another fluid).
- `setUpgrades(server, team, stamp, slotTier, tankTier, capacityTier, by, then)`: each 0 to 3 (`upgrades_set`); `bad_tier` when out of range or a Capacity tier with no tank. Lowering is refused while it would cut off a filled slot (`items_in_rows`, `row` = the slot), remove a tank holding fluid (`tank_not_empty`, `row` = the tank) or leave a tank over its size (`tank_too_full`). Upgrades taken away are not given back to anyone.
- `Answer(ok, key, stamp, fit, row, openBy)`: `row` is the item, slot or tank a refusal is about (also the slot or tank of `taken`, `deleted`, `tank_set`), -1 for none.
- A mixed network: every server needs this version together (network protocol 29); an older server would show staff log lines as pipe lines.

## Live trades across the network

Trade messages go over Redis with kind `trade`; the payload is the target server id (or `*`) and a space, then an SNBT compound with `t` (presence, request, answer, start, refuse, ended, act, state, prepare, short, escrowed, outcome, cancel). The hand-over uses the tables `trade_escrow` (one row per stack a player put in escrow for an attempt: `attempt`, `owner`, `item` SNBT, `ms`) and `trade_outcomes` (`attempt` primary key, `outcome` "done" or "aborted"); finished trades send their items through `pending_items`. `TradeEvent.Completed` fires on the server that ran the trade (the asker's). Each escrow also writes `e:<attempt>` into `market_attempts` in its transaction, so a server whose escrow answer was lost can tell whether it went in.

## Kits (`BspKits`)

A kit is an admin-made bundle of up to 36 stacks with full NBT, given at first login (per network or per server), redeemed from the players' kit browser, or given as a reward. The rules on a redeem, in the order they are checked and reported one at a time: enabled and in the browser, redeemable on this server, a rank the player has (LuckPerms group names, any of them), not already taken when once-only, the cooldown run out, the kit's conditions met, the price affordable, and the space: a kit is never given to an inventory that cannot take it (the check simulates the insert into the 36 main slots, topping up part stacks first; armour and offhand slots are never used), and the price is charged only after that check. A reward (`give`) skips every rule but the space (conditions too): the kit becomes owed, is delivered at once when the player is online here and it fits, otherwise waits for their next login or their TAKE IT in the browser, and `KitEvent.Owed` then `KitEvent.Given` say so.

```java
// a rank-up reward
BspKits.give(server, player.getUUID(), "vip_toolkit");
// what the browser would show for it
BspKits.status(player, "vip_toolkit").ifPresent(s -> { if (!s.ready()) log(s.state() + " " + s.number() + " " + s.text()); });
```

**Totems in kits** (since 1.12.0). A Shatter Totem in a kit is kept blank (no id, owner, season, tier or upgrades; `Info.items` shows it so), and each hand-out gives the taker a new Tier I totem in their name for the season in progress, placed by the same rule as `BspTotems.giveBack` (never dropped). `KitEvent.Given` fires after it is in the inventory.

**The steal-back rule** (since 1.12.0). A kit that hands a player a totem (any hand-out but TEST ON ME) starts a watch of `kit.stealBackHours` (3; 0 off) on them. While it runs, neither they nor their teammates can start a steal on a totem stolen from them this season, and a steal of one already running fails when it ends; the attempt is refused silently (no `StealStarted`, no message saying why) and logged. Each finished steal is recorded by totem id. On a network: tables `totem_losses` (`uuid`, `totem_id`, `season`, `lost_at`; earlier seasons' rows are deleted at the next write) and `steal_watch` (`uuid`, `until_at` by the database's clock), Redis kind `steal_watch` (payload: the player) to read them at once; each server also keeps its own record (`bsp_core_steal_backs`). The refused player's client shows "NAUGHTY NAUGHTY" for 5 seconds (`NaughtyPacket`, network protocol 7).

**Conditions** (since 1.12.0). A kit can list conditions a player must meet, every one of them, by key in `Info.conditions`. The first is `no_totem`: the player owns no live Shatter Totem. Owning counts totems in their name in their inventory, offhand, armour and ender chest (an unowned one in their hands too), placed on this server (also one being stolen, until the steal ends), last seen with them by this server held, put away or dropped, marked in transit for them within the last ten minutes, and placed on the other servers as last read; husks and earlier seasons' totems do not count. `status` uses the last read of the other servers (every `storage.noticeSeconds`, counted as the redeem counts them); a redeem (`redeem`, or the browser's REDEEM) asks the database afresh instead: the `admin_totems` rows (not carried) of the other servers heard from within `scoring.serverTimeoutMinutes`, together with the `totems` rows written in that time, each place once, plus the Shatter Totems waiting in `pending_items`. While the network storage is down a kit with this condition is refused ("try again shortly"). The `kits` table keeps the keys comma-joined in its `conditions` column. An unmet condition reports `CONDITION` with the key in `text` (for `no_totem`, `number` is how many totems they own). A condition key a server does not know (saved by a newer one) is never met there. Conditions are checked after once and the cooldown, before the price.

**Login order.** Kits are never put into an inventory at login time. What is owed is delivered on BSP-InventorySync's `InventoryRestoredEvent` when that mod is loaded (BSP-Core listens to it by class name, no compile-time dependency; `kit.deliverOnRestore`), otherwise `kit.grantDelayTicks` after the login. A mod that gives kits at login should call `BspKits.give` and leave the delivery to BSP-Core.

**Shop counts across the network.** With `storage.mode = "mysql"` every shop card's stock and sell room are rows of `shop_counts` (with the usual prefix): `shop`, `card` (its place in the shop), `side` (`B` stock, `S` sell room), `who` (empty for everyone, else a player UUID), `left_lots` (-1 full), `at_ms` (the countdown's end, or the refill time or draw it was filled for). A trade holds both rows of a card side in one transaction: an `INSERT ... ON DUPLICATE KEY UPDATE` locks them exclusively from the start, then `SELECT ... FOR UPDATE`; a transaction MySQL ends over a lock (errors 1213, 1205) runs once more, and each connection waits at most 5 s for a lock (`innodb_lock_wait_timeout`). Redis kind `shopcount` tells the other servers what changed: after a trade the payload is `shop|card|B or S|player` and they re-read just that card side's everyone row and that player's row; a payload of the shop id alone (a reset, cards moved, an import, a new draw) has them re-read the shop's rows and its draw (without a lock). The state row `shop_counts_moved` names the server whose counts were moved in at the first start. A rotating shop's draw is a row of `shop_draws`: `shop`, `shown` (card places, comma separated), `used` (no repeats: the places shown so far this cycle), `drawn_at`, `next_at`, `for_shop` (the shop record's edit stamp the draw was made for: a server whose copy of the shop is older takes the draw but never makes one); it is changed under `SELECT ... FOR UPDATE`, and the same `shopcount` notice follows. Other mods never touch the tables.

**Across the network.** With `storage.mode = "mysql"` the kits are the shared tables `kits`, `kit_items` and `kit_redeems` (with the usual prefix); each server keeps a local copy (`bsp_core_kits`), writes every change through, announces it over Redis (kind `kit`: a kit id, `-id` for a deletion, `r:<uuid>` for a player's records) and reads the fresh copy back. `BspKits` reads the local copy, which is current to within a moment; a player's own records are re-read at their login. Other mods never touch the tables.

**Ranks.** A kit's ranks are LuckPerms group names, read through `compat/LuckPermsBridge` (the Forge edition directly, the Bukkit plugin on Mohist by reflection); with BSP-RankUp loaded the admin's rank picker and the players' cards use `RankUpApi.ladder(server)` read by name, so RankUp needs no change for kits. A `KIT` reward kind on RankUp's side would call `BspKits.give(server, uuid, kitId)`.

**For staff tools** (since 1.27.0, `BspKits.VERSION` 1; 2 from 1.27.1; 3 from 1.27.2: `ready`, `Choices.kitsOn`, `Detail.owed`; 4 from 1.29.1: `Answer.row`, `Record.nextMs`, the database's own stamp check). Read on the server thread.
- `details(server)` and `detail(server, id)` (id in any case) answer `Detail`: `id`, `name`, `description`, `icon` (as set; an `ItemRow` with `item` "" when none, and the browser then shows the first item), `items` (`ItemRow`: registry id, count, NBT as SNBT, "" for none), `enabled`, `inBrowser`, `once`, `cooldownSeconds`, `price`, `ranks`, `servers`, `conditions`, `grant` (`NONE`, `NETWORK`, `SERVERS`), `grantServers`, `created` and `edited` (epoch ms), `taken`, `lastTakenBy`, `lastTakenMs`, `missing` (saved items this server cannot resolve, left out of `items`), and `owed` (since 1.27.2, `VERSION` 3: how many players this server's records have the kit waiting for; players who have not logged in here since it was given elsewhere are counted from their next login). An answer is a snapshot.
- `edited` is the kit's **edit stamp**: every save moves it on (never back, never the same twice); a hand-out does not. A kit saved before stamps reads 0. With `storage.mode = "mysql"` it is the `kits.edited_ms` column. A database read that started before a save or delete on this server never undoes it here; the next read brings the network's record. With `storage.mode = "mysql"` the database checks the stamp too (since 1.29.1, `VERSION` 4): a save or delete lands only while the database still holds the stamp this server last had. When two servers change one kit at the same moment, the first to reach the database wins. The other server's change is not written: it logs a warning and takes the network's copy a moment later, posting `KitEvent.Changed` (heard). Its answer was already `saved` or `deleted`, so a staff tool that saved should take a heard `Changed` for the same kit as the record. A save that reaches the database after another server's delete of the kit is lost too, and the kit stays deleted. A delete that loses to another server's save brings the kit back; the players' records of it then went from that server only (they come back from the database at each player's next login there). A write that fails (the database unreachable) never makes the next change of that kit look lost. The admin panel's KITS tab names the stamp too: a SAVE over a kit changed or deleted since it was opened is refused (since 1.27.1), and so is a DELETE of a kit changed since the tab read it (since 1.29.1; a kit deleted meanwhile is already gone, and the DELETE is refused as for any missing kit).
- `choices(server)` answers `Choices`: `ranks` (RankUp's ladder in order when `ranksFromLadder`, else LuckPerms' group names; empty without LuckPerms), `servers` (the network's server ids, `thisServer` first), `conditions` (`Condition`: key and the editor's sentence), `grants`, `maxItems`, and `kitsOn` (since 1.27.2: false when `kit.enabled` is off on this server: nobody redeems, receives a first-login grant or is delivered a kit here, a gift is still recorded as owed and waits until kits are on (or for another server), and staff may still change kits).
- `ready(server)` (since 1.27.2): true when this server answers for every kit now: alone, always; on a network, while its database is connected and once its first full read of the kits since connecting has landed.
- `KitEvent.Changed` (`getKitId`, `getKitName`, `isDeleted`, `isHeard`) is posted for each kit saved or deleted on this server (the KITS tab, a command, a staff call) and each edit or delete read from another server (`isHeard`). A re-read with the same stamp, and a kit being taken, post nothing.

**Changing kits from a staff tool** (since 1.27.1, `BspKits.VERSION` 2: check it before calling these, a 1.27.0 server answers 1 and has none of them). On the server thread; each change but `create` and `copy` names the kit's stamp as it was read and is refused (`stale`) if the kit changed since. Each answers `Answer` (`ok`, `key`, `kit`, `edited`, `owed`, and `row` since `VERSION` 4): `key` is `created`, `saved`, `deleted`, `reset` or `given`, or why not (`stale`, `no_kit`, `bad_id`, `taken`, `bad_field`, `bad_value`, `bad_item`, `too_many_items`, `missing_items`, `too_large`); `edited` is the new stamp (the stamp now after a refusal; 0 after a delete or when there is no kit). `row`, for `bad_item`, is the item row (from 0, in slot order) that broke a rule: in the rows sent to `setItems`, or in the kit's own items for any other change (a kit saved before a rule); -1 when it was the icon, and for every other answer. `by` is the staff member's name, written to BSP-Core's log with each change; the change posts `KitEvent.Changed` as any save does.
- `create(server, id, name, by)`: a kit with no items, switched off. `id` is 2 to 24 of `a-z 0-9 _` (kept lower-case); `name` is cleaned (control characters and colour codes become spaces) and 1 to 24 characters.
- `copy(server, id, newId, name, by)`: every setting, the icon and the items under a new id, switched off; the times taken, the last taker and players' records stay with the original.
- `set(server, id, field, value, edited, by)`, fields in `FIELDS`: `name` (1 to 24 after cleaning), `description` (up to 80), `inBrowser` and `once` (`true`/`false`), `cooldownSeconds` and `price` (whole numbers from 0 to 1,000,000,000,000), `ranks`, `servers` and `grantServers` (comma-joined, empty for none; ranks lower-case; up to 512 characters), `conditions` (comma-joined keys from `choices`), `grant` (`NONE`, `NETWORK`, `SERVERS`).
- `setItems(server, id, rows, edited, by)`: the items in slot order, up to `maxItems`; each row an item id, a count from 1 to its stack size and SNBT up to `SNBT_MAX` (32,768) characters. One bad row, an InventorySync placeholder (in a slot of its own or inside another item), or a Shatter Totem or store credit ticket inside another item refuses the whole change (`bad_item`); more rows than `maxItems` answers `too_many_items`; a kit whose saved form would take more than `KIT_BYTES_MAX` (30,000) bytes answers `too_large` (the KITS tab must be able to send it back). Shatter Totems and store credit tickets are kept blank, as in the KITS tab; a damageable item reads back with its `Damage:0`.
- `setIcon(server, id, row or null, edited, by)`: the icon (count 1, SNBT up to `ICON_SNBT_MAX`, 4,096 characters); `null` or an empty item id clears it.
- `setEnabled(server, id, on, edited, by)`: the kit's switch.
- `delete(server, id, edited, by)`: the kit and every player's record of it, as the KITS tab deletes; `owed` counts the players this server's records had it owed to.
- A kit holding items this server cannot read (`missing` above 0: a mod not loaded here) is refused every change but `delete` (`missing_items`); change it on a server that has the mod.

**A player's kits from a staff tool** (since 1.27.1, `BspKits.VERSION` 2).
- `records(server, uuid, (rows, fresh) -> ...)`: the player's `Record`s (`kit`, `kitName` ("" for a kit no longer here), `scope` ("" for the network's record, else the server id of a first-login grant), `count`, `lastMs`, `owed`, and `nextMs` since `VERSION` 4: when they may take the kit again by its once and cooldown rules, 0 for now, -1 for never (a once-only kit already taken, a kit no longer here, and every first-login grant row), otherwise the epoch ms its cooldown ends; the browser's other rules (rank, server, price, conditions, the kit's switch) are not in it), called back on the server thread. With network storage they are read from the database first (`fresh` true); without it, or if the read fails, this server's copy answers (`fresh` false). Owed kits are not delivered by the read.
- `reset(server, uuid, kitId or null, by)`: forgets the player's records of one kit or every kit across the network, as `/bsp kit reset` does: once-only kits can be taken again, cooldowns start fresh, and kits still owed are owed no longer. `key` `reset`; `owed` counts the records that went; `edited` is the kit's stamp for one kit, 0 for every kit; `no_kit` for an id that is neither a kit nor in the player's records (a deleted kit's rows can be forgotten by its id), `bad_value` for no player.
- `give(server, uuid, id, by)`: an admin gift, as the KITS tab's GIVE TO: no price, rank, cooldown, once, condition or server rule, and the kit's switch is ignored. It is delivered at once when the player is online here, kits are on here and it fits; otherwise it waits for their next login on a server with kits on, or their TAKE IT. `key` `given`; `owed` is how many of the kit wait for them afterwards. `KitEvent.How.ADMIN`. The older `give(server, uuid, id)` stays the reward gift (`How.REWARD`).

```java
@SubscribeEvent
public static void onKit(KitEvent.Changed e) {
    BspKits.detail(e.getServer(), e.getKitId()).ifPresentOrElse(panel::update, () -> panel.remove(e.getKitId()));
}
```

## Raid kits (`BspRaidKits`, Region Guard request RG-C18)

Since 1.30.0. `BspRaidKits.VERSION` 1; 2 since 1.31.0, with the staff tools (below); 3 since 1.31.1, with backpacks and danks in `removeKitItems`. Server thread only, except `isKitItem`.

Players buy one raid kit (the items they take into an extraction raid) and one extraction pack (how many stacks they may get out) at a Raid Kit Shop. Both wait for their next raid on any arena and follow them across the network. Buying another of either pays the waiting one back and replaces it; CANCEL pays it back. Prices: kits in pieces (the bank) or coins (copper-coin units from the inventory), packs in pieces.

| Call | What it does |
|---|---|
| `Optional<Loadout> waiting(ServerPlayer)` | The waiting gear, from memory: cheap enough to ask every second. Empty when nothing waits, and while the player's row is still being read just after they joined. `Loadout(String kitId, String kitName, List<ItemStack> kitItems, String packId, String packName, int packSlots)`: ids and names are "" for a missing half, `kitItems` are unmarked copies, `packSlots` is 0 without a pack. |
| `Taken take(ServerPlayer)` | Uses up the waiting kit and pack together, all or nothing, with no refund. `Taken(String kitId, String kitName, List<ItemStack> markedItems, String packId, String packName, int packSlots, CompoundTag receipt)`: `markedItems` are fresh copies carrying the KIT mark. `Taken.EMPTY` (`isEmpty()`) when nothing waits. Needs no connection: safe inside `PlayerLoggedOutEvent`. |
| `void putBack(MinecraftServer, UUID, Taken)` | Returns a `Taken` to waiting, unchanged, for a player here or elsewhere (for a player not on this server the network's row is read first). A half the player bought again since stays, and the half coming back is paid back instead. Putting the same `Taken` back twice changes nothing the second time. |
| `boolean isKitItem(ItemStack)` | The stack carries the KIT mark, or holds a marked stack in its tag (a shulker box, a bundle). Reads the tag only: safe on the client. |
| `int removeKitItems(ServerPlayer)` | Removes every marked stack, no refund: inventory, armour, offhand, cursor, the 2x2 crafting grid, the ender chest and Curios (the Holo Grid's INVENTORY box is the player's own inventory). Since `VERSION` 3 it also empties the slots holding marked stacks in every Sophisticated Backpack and Dank Storage dank carried in any of those, nested ones included (a backpack in a backpack or in a shulker box); their contents live in the world's saved data, not the item, so `isKitItem` does not see them. Returns the stacks removed, stored ones counted. Needs no connection. |
| `List<RaidKitInfo> kits(MinecraftServer)` | Every raid kit, switched off ones too: `RaidKitInfo(id, name, description, icon, items, price, currency "pieces" or "coins", enabled)`. |
| `List<PackInfo> packs(MinecraftServer)` | Every pack, fewest slots first: `PackInfo(id, name, slots, price, enabled)`. |
| `int baseSlots()` | The stacks out of a raid without a pack, as the shop shows it: the network's number when staff set one (since `VERSION` 2), otherwise this server's `raidKits.baseSlots` (13 by default). Cheap: ask at every gate. |

**The KIT mark:** `BspRaidKits.MARK_TAG` = `BspRaidKit`, a compound in the stack's tag: `BspRaidKit: {kit: "<raid kit id>"}`. Marked stacks never stack with unmarked ones.

**BSP-Core's own rules for marked stacks:** BSP-Core removes them whenever a player leaves a server (`PlayerLoggedOutEvent` at HIGH: after an arena mod's HIGHEST, before BSP-InventorySync's save at LOWEST) and at every login's settle (after BSP-InventorySync's restore), from carried backpacks and danks too (since `VERSION` 3). Marked stacks a held or worn backpack or dank picks up are handed to the player within a second: into the inventory, or dropped at their feet, still marked, when it is full. They are refused by trades, the Trade Post, the market and buy orders, shops that buy and the Sell Here box, the safety deposit box, the Lead-Lined Chest, every BSP-Core machine and port, the Holo Grid's drops into machine boxes, season prize slots, kits and shop cards. They go into no container slot but the player's own inventory and Curios.

**Events** (Forge bus, server thread): `RaidKitEvent.Bought` and `RaidKitEvent.Cancelled`, with `getPlayer()`, `getPart()` (`KIT` or `PACK`), `getId()` and `getName()`. A replaced purchase posts `Bought` only. `take` and `putBack` post nothing. Since `VERSION` 2 both also have `isStaff()` and `getBy()` (the staff member, "" for the player's own purchase or cancel).

### Staff tools (`VERSION` 2, BSP-Core 1.31.0, Region Guard request RG-C19)

For BSP-Server Utilities' staff panel: what admins do in the admin panel's KITS tab, plus the players' side. Server thread only. The same pattern as the kits api (`BspKits`): every change names the stamp it read and is refused as `stale` when that moved since, and names the staff member (`by`), who goes to BSP-Core's log (`BSP-Core raid kits: <by> <what> <id> (<detail>)`). Items are `BspKits.ItemRow(item, count, nbt)`.

Records:
- `KitDetail(String id, String name, String description, ItemRow icon, List<ItemRow> items, long price, String currency, boolean enabled, long created, long edited, int missing)`. `icon.item()` is "" when none is set (the shop shows the first item). `edited` is the stamp a change names. `missing` counts items this server could not resolve (a mod not loaded here): such a kit can only be deleted here.
- `PackDetail(String id, String name, int slots, long price, boolean enabled, long created, long edited)`.
- `Settings(int baseSlots, boolean fromConfig, int configBaseSlots, long edited, int maxKits, int maxPacks, int maxItems, int minPackSlots, int maxPackSlots)`.
- `Answer(boolean ok, String key, String id, long edited, int row, long refunded, String refundCurrency)`. `edited` is the stamp now, after a refusal too (0 when there is none or it was deleted); for a player's gear it is that half's `boughtMs` now. `row` is the bad item's row for `bad_item` (-1 for the icon and every other answer). `refunded` and `refundCurrency` ("pieces", "coins", "" for none) say what a cancel or a replaced gift paid back.
- `Waiting(String kitId, String kitName, List<ItemRow> kitItems, long kitPrice, String kitCurrency, long kitBoughtMs, String packId, String packName, int packSlots, long packPrice, long packBoughtMs, long owedCoins, long owedPieces)`, with `hasKit()`, `hasPack()` and `Waiting.NONE`. Prices are what was paid (0 for a gift). `owedCoins` and `owedPieces` wait for the player's next login.

| Call | What it does |
|---|---|
| `List<KitDetail> kitDetails(MinecraftServer)`, `Optional<KitDetail> kitDetail(MinecraftServer, String id)` | Raid kits whole, in the order they were made. |
| `List<PackDetail> packDetails(MinecraftServer)`, `Optional<PackDetail> packDetail(MinecraftServer, String id)` | Packs whole, fewest slots first. |
| `Settings settings(MinecraftServer)` | The base slots in use and where they come from, the settings' stamp, and the fixed limits (48 kits, 24 packs, stacks in a kit, 14 to 64 slots). |
| `Answer createKit(MinecraftServer, String id, String name, String by)` | A raid kit, switched off, with no items, priced 0 in pieces. `id`: 2 to 24 of `a-z 0-9 _` (any case, kept lower-case), used by no kit or pack. `name`: 1 to 24 characters after cleaning. |
| `Answer setKit(MinecraftServer, String id, String field, String value, long edited, String by)` | One field (`KIT_FIELDS`): `name`, `description` (up to 80), `price` (a whole number from 0; in coins at most 2,147,483,647), `currency` (`pieces` or `coins`). |
| `Answer setKitItems(MinecraftServer, String id, List<ItemRow> items, long edited, String by)` | Replaces the items, in slot order, up to `Settings.maxItems`. Shatter Coins, store credit, totems, gear with the KIT mark, InventorySync placeholders, an unknown item or a count over the stack size refuse the whole list (`bad_item`, naming the row). An empty list only for a kit that is off. |
| `Answer setKitIcon(MinecraftServer, String id, ItemRow icon, long edited, String by)` | Sets the icon (count 1, data up to `BspKits.ICON_SNBT_MAX`), or clears it with `null` or an empty item id. |
| `Answer setKitEnabled(MinecraftServer, String id, boolean on, long edited, String by)` | On or off in the shops; on needs items (`no_items`). |
| `Answer deleteKit(MinecraftServer, String id, long edited, String by)` | Deletes it. Gear already bought with it still waits and is handed out as bought. |
| `Answer createPack(MinecraftServer, String id, String name, String by)` | A pack, switched off, 27 slots, priced 0. Ids are shared with kits. |
| `Answer setPack(MinecraftServer, String id, String field, String value, long edited, String by)` | One field (`PACK_FIELDS`): `name`, `slots` (14 to 64), `price` (pieces, from 0). |
| `Answer setPackEnabled(...)`, `Answer deletePack(...)` | As for kits. Packs already bought still wait. |
| `Answer setBaseSlots(MinecraftServer, int slots, long edited, String by)` | The base slots for the whole network, 0 to 64, or -1 to put every server back on its own config; `edited` is `Settings.edited`. Region Guard's gates (`baseSlots()`), the shops and every server follow at once. |
| `void waitingOf(MinecraftServer, UUID, BiConsumer<Waiting, Boolean> then)` | Any player's waiting gear, online or not, on any server. With network storage it is read from the database first (`fresh` true); without it, or when the read fails, it is this server's copy (`fresh` false). `then` runs on the server thread. |
| `void cancel(MinecraftServer, UUID, RaidKitEvent.Part part, long boughtMs, boolean refund, String by, Consumer<Answer> then)` | Cancels the waiting kit or pack when its `boughtMs` still matches. With `refund` it is paid back in full (pieces to the bank; coins to the player on this server, otherwise at their next login); without it nothing is. A player on this server is told in chat. |
| `void give(MinecraftServer, UUID, RaidKitEvent.Part part, String id, long boughtMs, String by, Consumer<Answer> then)` | Gives a kit or pack free, when what waits still has `boughtMs` (0 when nothing waits). One already waiting is paid back in full and replaced. A switched-off kit or pack can be given; a kit needs items. The kit's items are copied as they are now; cancelling a gift later pays nothing back. A player on this server is told in chat. |

Refusal keys: `stale`, `no_kit`, `no_pack`, `bad_id`, `taken`, `bad_field`, `bad_value`, `bad_item`, `too_many_items`, `no_items`, `missing_items`, `too_large`, `too_many_kits`, `too_many_packs`; for a player's gear also `nothing`, `busy` (they are buying or cancelling at this moment), `loading` (they are on this server and their gear is not read yet) and `network` (the database could not be read). A player who is not on this server has the network's row read before a cancel or gift, so the answer comes a moment later.

**Events** for staff tools: `RaidKitEvent.ListChanged` (a raid kit or pack created, edited or deleted: `getPart()`, `getId()`, `getName()`, `getChange()` `CREATED`/`EDITED`/`DELETED`, `getBy()`, `isHeard()` for a change made on another server and read here) and `RaidKitEvent.SettingsChanged` (`getBy()`, `isHeard()`). Both come from the staff api and from the admin panel's KITS tab alike. They are not `RaidKitEvent`s: a listener for `RaidKitEvent` gets only `Bought` and `Cancelled`.

## Boards on the Score Screen (`BspBoards`, BSP-Teleport request R8)

Client side. Register once, at client setup or when the mod's data first arrives:

```java
BspBoards.register(new ResourceLocation("bsp_teleport", "home_servers"), Component.literal("HOME SERVERS"),
        () -> List.of(BspBoards.BoardLine.of(Component.literal("BSP-Wild"), Component.literal("12 home · 3 full · 2 renting"), accessTokenStack)));
```

`BoardLine(text, value, icon, colour)`: `text` at the left, `value` at the right (null for none), `icon` an `ItemStack` drawn before the text (`ItemStack.EMPTY` for none), `colour` the value's RGB (0 for the screen's gold). The supplier runs on the render thread while a page shows it, at most once a second however many screens show the board (`BspBoards.invalidate(id)` when your data changes shows it at once), so keep it cheap and never block; an exception is logged once and the board shows "Nothing on this board yet". `unregister(id)`, `boards()`, `board(id)`, `lines(id)`. Admins pick a board in a screen's settings (Show: Board, or Rotate with the board among the pages); a screen stores the id as `namespace:path`, so a client without the providing mod sees "Board ... is not installed here" once and that client's rotation then skips it. Nothing is synced by BSP-Core: the lines come from data the registering mod already has on the client.

**Notes (since the Trade Post line).** `BoardLine` has a fifth part, `note` (a `Component`, null for none): a small grey line such as an age ("3 h ago"), drawn under the text in the Tiles look and just before the value in the Ledger and Side looks. Lines made as before have no note: `new BoardLine(text, value, icon, colour)` and both `BoardLine.of(...)` still work, and a mod compiled against the four-part record keeps working; add a note with `line.withNote(Component)` or the five-part constructor. In the Tiles look, when the tiles would have to shrink below what their contents need, they keep that size and scroll up at the screen's speed instead.

**BSP-Core's own board** is `bsp_core:market`, "Market Board": the newest open lots of the marketplace (at most 60, newest first), each with its first item as the icon, its count and name ("+2 more" for a lot of three stacks), the price in pieces as the value and its age as the note. Its data comes from the server: every second the server checks the newest lots and, when they changed, sends them to every client (and to each player at login). Picking the Market Board in a screen's settings sets the look to Tiles; the admin can change it.

## The network connection settings

The database and Redis connection (host, port, database, user, password, table prefix, SSL; Redis host, port, password, TLS, db) is in `config/bsp_core-network.toml`, a COMMON config that is never sent to clients (the SERVER config `bsp_core-server.toml` is sent to every player who joins). `storage.mode`, `storage.serverId`, `storage.redis.enabled` and `storage.redis.channel` stay in the server config. The class is `storage.NetworkConfig`. For BSP-InventorySync and BSP-Server Utilities, which read them by reflection, `BSPConfig.STORAGE_HOST`, `STORAGE_PORT`, `STORAGE_DATABASE`, `STORAGE_USER`, `STORAGE_PASSWORD`, `STORAGE_SSL`, `STORAGE_TABLE_PREFIX`, `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `REDIS_SSL` and `REDIS_DB` still exist and now read the network file (`STORAGE_SERVER_ID`, `REDIS_ENABLED` and `REDIS_CHANNEL` are still the server config's own); they are not an API, and another mod should ask for one rather than reading them.

## Proxy relay: `bsp_core:proxy` (BSP-Velocity Additions, request VA-C2)

With `proxy.relayChat = true` (default false) BSP-Core sends the Velocity proxy every **public** chat line after every listener on this server ran: a `LOWEST`-priority `ServerChatEvent` listener that a cancelled event never reaches (team chat and chat Region Guard blocked are cancelled, so they never go). The message is a vanilla `CustomPayload` (clientbound `ClientboundCustomPayloadPacket`) on channel **`bsp_core:proxy`**, sent through the **sender's own connection**, so the proxy sees it on that player's `ServerConnection`. The proxy must register the channel and mark the `PluginMessageEvent` handled, so the bytes do not travel on to the client (a client that receives them logs an unknown channel and ignores them; nothing breaks). Nothing else is ever sent on the channel today.

Byte layout (Minecraft's `FriendlyByteBuf` encodings: `writeUtf` is a VarInt length followed by UTF-8; `writeUUID` is two big-endian longs):

| # | Field | Type | Meaning |
|---|---|---|---|
| 1 | `version` | byte | `1`. The proxy ignores a version it does not know. |
| 2 | `kind` | Utf (max 32) | `"chat"`. Other kinds may follow later; ignore unknown ones. |
| 3 | `sender` | UUID | the player who spoke |
| 4 | `name` | Utf (max 64) | their profile name |
| 5 | `text` | Utf (max 32767) | the final message as plain text, after any listener's change (the team tag, say) |
| 6 | `json` | Utf (max 32767) | the decorated line the server showed, as a Component JSON string: the chat type's `<Name> text` with any datapack decoration and the message's own styles |
| 7 | `server` | Utf (max 64) | this backend's `storage.serverId`, for the `[Server]` tag the proxy shows staff and writes in its console (the plugin warns once and uses the Velocity server name when the two differ, so keep them the same) |

`BspProxy` in the api: `CHANNEL`, `relayEnabled()`, and `relayChat(player, message)` for a mod that shows public chat another way and wants those lines relayed too (Region Guard's `receive-chat` re-send, if it ever wants them seen across the network). Commands such as `/me`, `/say` and `/tellraw` are not chat events and are not relayed.

**What the proxy does with it.** BSP-Velocity Additions shows each line on the other servers and, since its task T25 (2026-11-18), also keeps them for a **chat history on joining the network**: a player joining gets the last 50 public lines of the last 30 minutes from every server, between `─── Earlier chat ───` and `─── Now ───`, replayed from the `json` field (prefixes, colours and RankUp images kept; staff see the server tag). It is kept in the proxy's memory only and can be switched off there (`[chatHistory] enabled = false`). So: anything relayed as kind `chat` reaches the history, and team chat and chat blocked by Region Guard's flags must never be relayed (they are cancelled before the relay's `LOWEST` listener, which skips cancelled lines). A new kind is safe: the proxy ignores kinds and versions it does not know.

## Discord alerts: `bsp_core:discord` on Redis (for the Discord bot)

With `discord.enabled = true` (default false; never in a single-player or LAN world) BSP-Core publishes one JSON object per alert on the Redis channel **`discord.redisChannel`** (default `bsp_core:discord`), through the same Redis link as network storage (so it needs `storage.mode = "mysql"` and `storage.redis.enabled`). The channel is separate from the storage channel, so the bot's Redis user can be allowed this channel only. The message is the bare JSON, with no `kind:server:` prefix. Pub/sub keeps nothing: an alert sent while the bot is down is lost. The game servers never hold a Discord token or a Discord id: the bot looks the player up by Minecraft UUID in its own links.

When: at the moment the game warns the owner of a steal (after the thief's Shroud), the server where the totem stands sends a `channel` alert for every steal of an owned totem, and a `warning` to the owner when the totem has Herald; at most one `warning` per player every 30 s (other totems raided in that window get the public line only). When that steal ends, an owner who got the `warning` gets one `saved` or `stolen`. Unclaimed totems send nothing.

| Field | In | Meaning |
|---|---|---|
| `v` | all | `1`. Ignore a version you do not know. |
| `type` | all | `warning`, `saved`, `stolen` or `channel`. Ignore unknown types. |
| `server` | all | `discord.serverName`, else `storage.serverId` |
| `sentAt` | all | epoch milliseconds |
| `player` | not `channel` | the owner's Minecraft UUID |
| `world`, `x`, `y`, `z` | not `channel` | the totem's dimension id and block position |
| `thief` | not `channel` | the thief's profile name |
| `secondsLeft` | `warning` | seconds of the steal left when it was sent (it ends about `secondsLeft` seconds later, a little later when the thief steps away). The bot counts that from when it receives the alert, not from `sentAt`, so clocks that differ between machines never drop a live warning; it drops an outcome or a channel line 60 s after it arrived. |
| `reason` | `saved` | `left` (the thief stayed away too long), `interrupted` (the thief logged out, died or changed world), `totem_gone` (the totem was taken down), `cancelled` (an operator stopped it), `ended` (anything else) |

A `channel` alert holds exactly `v`, `type`, `server` and `sentAt`: the public line names the server and nothing else.

Example: `{"v":1,"type":"warning","server":"Frostwarf","sentAt":1761419040000,"player":"0f3c...","world":"minecraft:overworld","x":120,"y":64,"z":-340,"thief":"Steve","secondsLeft":45}`

**Linking (the bot's side of `/bsp discord`).** All keys sit under the channel's name, so the bot's Redis user needs only `&bsp_core:discord` and `~bsp_core:discord:*`:

| Key or message | Written by | Meaning |
|---|---|---|
| `<channel>:code:<CODE>` | BSP-Core, `SET ... EX 600` | a code waiting for `/link CODE` in Discord. Value `{"v":1,"player":"<uuid>","name":"<profile name>","server":"<server>","expiresAt":<ms>}`. Six characters from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`; a player's new code deletes their last. The bot takes it with `GETDEL` (single use) and links the Discord user who ran the command to `player`. |
| `<channel>:linked:<uuid>` | the bot | set (any value, no Discord id in it) while the player is linked; BSP-Core only checks `EXISTS` for `/bsp discord status` and Herald's card. |
| `<channel>:undelivered:<uuid>` | the bot (suggested `EX 604800`) | a direct message to the player could not be delivered (Discord error 50007 or 403). BSP-Core deletes it at the player's next login (`DEL`, any Redis version) and, if it was there, tells them once to allow DMs from the BSP server. |
| `{"v":1,"type":"unlink","player":"<uuid>","sentAt":<ms>}` on the channel | BSP-Core | the player unlinked in game: BSP-Core has already deleted the `linked` key; the bot deletes its own link. |

The Discord user id stays with the bot. BSP-Core shows a player only "linked" or "not linked". The bot's `GETDEL` needs Redis 6.2 or newer; BSP-Core's own calls (`SET`, `DEL`, `EXISTS`, `PUBLISH`) work on any version.

## Region Guard

`BspLandOffice.open(player)` opens the Land Office for a player; `BspLandOffice.open(player, x1, z1, x2, z2)` opens it with ground the player outlined (Region Guard calls this when the wand selection is complete), drawn on the map and priced when it lies in an open area. The office lists plots for sale, open areas, the player's own claims and other players' claims within 160 blocks (`claimsNear`) from `RegionGuardApi.get().claims()`, reads the wand outline with `selection(player)` when opened from the block, buys, enlarges and abandons through it, and redraws every open office on `ClaimPurchasedEvent` / `ClaimAbandonedEvent`; the outlined ground is held on the server for the purchase. Needs Region Guard API version 4. When Region Guard prices claims in Shatter Coins (`claims().paysInCoins()`, API 6), the office shows `claims().priceText(level, id, amount)` for prices, the cost per block and the quote, and the coins the player carries instead of the bank balance; an older Region Guard keeps the pieces display. At a Land Office block (since 1.13.0, Region Guard requests RG-C15 and RG-C16, API 8) the office lists `claims().plotsForSale(level, office)` and `claims().openAreas(level, office)` and checks `claims().listedAt(level, office, id)` before every quote and purchase of a plot or open area; the wand outline's office, and any office with a Region Guard older than API 8, keeps the world-wide lists. Admins and operators (permission level 2) get an ADMIN key there that calls `api.client.OfficePlotsView.open(office)`. On the chosen plot the screen asks `api.client.BannedListView.count(id, ...)` once (API 7, RG-C12) and, when anything is banned, shows "N BANNED" and a BANNED key that calls `BannedListView.open(id)`. Both client calls live in `client/RegionGuardViews`, which the server never loads. `TeamInventoryButton.areas(screen)`, which BSP-Core's JEI and EMI plugins keep their overlays out of, also reports Region Guard's `client.BannedInventoryButton$Corner` (RG-C13).

When BSP Region Guard is installed, BSP-Core's Anti Totem checks (placing a totem, dropping one, and the "stands in a totem zone" rule) also ask Region Guard's regions through `RegionGuardApi.get().regions().allows(level, pos, Flags.TOTEM_PLACE / TOTEM_DROP, player)`, and a no from either side refuses. The adapter is `compat.regionguard.RegionGuardZones`; Region Guard is an optional dependency, compiled against its jar in `../BSP-Region Guard/build/libs` and reached only when loaded.

## Totem looks: permissions, hat ids and storage

(Since 1.21.0.) BSP-Core only reads these permissions through LuckPerms; grant them with LuckPerms commands (a store's rewards file, a rank, a season prize). Operators have everything. Without LuckPerms only operators may dress totems.

| Permission | Gives |
|---|---|
| `bsp_core.looks` | The LOOKS tab on the owner's totems (colour, gradient, painting, the owner's own head, saved looks) and every hat not named in `looks.exclusiveHats`. Meant for the VIP rank. |
| `bsp_core.looks.hat.<hat id>` | One hat, exclusive or not. Without `bsp_core.looks` it does not unlock the tab: the newest hat bought is worn by all the player's undressed totems, and the locked tab picks between their hats. |

Hat ids, in the tab's order: `top_hat`, `halo`, `flat_cap`, `beer_cap`, `sports_cap`, `beanie`, `wizard`, `devil`, `cowboy`, `viking`, `party`, `chef`, `propeller`. A store product for one hat runs `lp user {uuid} permission set bsp_core.looks.hat.<hat id> true`. A hat is "bought" when a check first sees its permission (at login and every five minutes while online); taking the permission away takes the hat off.

Config `[looks] exclusiveHats` (server): hats `bsp_core.looks` does not include. Client config `[looks] leaderSparks`: the Score Leader's sparks on or off for that player.

Client config `[render] machineDetailDistance` (24, from 8 to 64): machines nearer than this are drawn in full, further off (and in a shader pack's shadow pass) as their outside only. Read by `client/Detail.full(be)`; used by the Coin Factory, Magnetic Centrifuge, Accelerator, Decelerator, Illyrium Crucible and Refinery, Totem Forge, Coin Vault, Tetrium Crucible, Combination Forge, Bounty Board, Compass Tuner and the Base Teleporter's blocks (which only get lighter shapes).

A totem's look is saved on the totem block entity (`Look` in its tag) and on its item while carried, and is dropped when the totem changes owner; clients get only what the totem shows (`Shown`), never a look hidden by a lapsed rank. Each player's record (dressing, hats, hat choice, five saved looks, staff clears) is the overworld's `bsp_core_look_owners`; with `storage.mode = "mysql"` it is also the table `look_owners` (`uuid` primary key, `data` base64 NBT, `updated_ms`, `cleared_ms`), the newer row winning and a clear's time never lowered, with Redis kind `looks` (payload: the player's id) telling the other servers. Staff: `/bsp looks show|clear` (the held or looked-at totem) and `/bsp looks show|clear <player>`.

## Demo Totems (`bsp_core:demo_totem`)

(Since 1.22.0.) A Demo Totem is an ordinary block and item, not a Shatter Totem: `BspTotems.isTotem(ItemStack)` is false for it, and no API call, event, score or ledger ever sees it. Inventory sync mods carry it like any item. Its block entity keeps `Look` (a totem look, as above) and `LookBy` (the dressing admin's name) in its tag; the item keeps the same two keys at the top of its tag, and a plain one has no tag. Only admins (`restrictions.admins`, or operators when that list is empty) place, break or dress it; `/bsp totem demo [player] [count]` gives it to admins only.

## Lead-Lined Chest

(Since 1.13.0.) `bsp_core:lead_lined_chest` (block, item, block entity and menu type of the same name). Its block entity is deliberately **not** a `net.minecraft.world.Container`: Voltaic's radiation scan only counts `Container` block entities, which is why nothing in it radiates. Reach its items through `ForgeCapabilities.ITEM_HANDLER` (27 slots, every side, no side too), as hoppers and pipes do. Two side by side join into a double chest with the vanilla `type` block state (`single`, `left`, `right`); then the capability on either half reaches all 54 slots, the `right` half's first as in vanilla, and the capability is invalidated whenever the pair joins or splits, so ask again. It is a `MenuProvider`, so `BlockState.getMenuProvider` is not null and claim mods treat it as a chest, and `Clearable`, so `Clearable.tryClear` empties it before a structure or a move replaces it. With Region Guard, a chest only joins a neighbour the placing player may open (`Flags.CHEST_ACCESS` through `compat/regionguard/RegionGuardZones.mayOpenChest`). Never wrap it in a `Container` adapter that Voltaic could see. BSP-Core ships `data/bsp_core/radiation/bsp_core_radiation_shielding.json` (Voltaic reads every namespace's `radiation/*radiation_shielding.json`, keyed by block): the chest at transmission 0.05, `bsp_core:radiation_shielding_panel` 0.0, `radiation_shielding_window` 0.1, `radiation_shielding_door` 0.03, all at level 1.0. The door is a vanilla `DoorBlock`, so Voltaic's open-door rule applies to it: open, about 0.96 gets through. The window is `bsp_core:radiation_shielding_window` with a horizontal `axis` state (the way the pane runs); panels and windows draw their joined look on the client only (a wrapped baked model), so nothing about joining is stored or sent.

## Store credit

(Since 1.14.0.) `bsp_core:store_credit` is a store credit ticket, one per stack. Give one from a plugin, a mod or the console with `/give <player> bsp_core:store_credit{Kind:"<id>"}` (the kind ids are in `/bsp credit kinds`) or `/bsp credit give <player> <kind> [count]` (1 to 64; works for a player who is offline, who gets the tickets at their next login, on a network through the shared pending items). Nothing else in the item's tag should be set: the server mints a ticket the first time it is seen in a player's inventory (`Serial`, and a `Shown` copy of its state for the tooltip), and every copy of a minted ticket spends from one record, so never copy a minted ticket to hand out more credit; put a blank one (only `Kind`) in kits, shop cards and rewards, as BSP-Core does itself. Kinds and tickets live in the overworld's saved data (`bsp_core_store_credit`); with network storage the record is the database's `credit_kinds` (id, the kind's saved form) and `credit_tickets` (serial, kind, left_pieces, first_use_ms, owner, owner_name, voided, created_ms, warned, updated_ms) tables, changed only through BSP-Core (spends are one conditional `UPDATE` per ticket in a transaction), with Redis kind `credit` (`k:<id>`, `k:-<id>`, `t:<serial>[,...]`) telling the other servers. The Land Office pays with it since task 5: while an office quote or purchase runs, `BspBank.balance` adds the player's credit for that plot (by name, or open ground) and `BspBank.charge` takes credit first; a `BspBank.credit` whose reason starts with "refund" during it goes back on the ticket; `ClaimAbandonedEvent` takes the credit share of the refund back. Other callers of `BspBank` are not affected. Shops pay with it since task 4 (`Shops.creditPlace`: a shop and its parents). Spending (task 2) is inside BSP-Core (`credit/CreditSpend`): credit from the tickets in the player's inventory that may pay at the place, soonest end first, then the bank, all or nothing; the first purchase binds a ticket and starts its time limit. The Java API for teleports (`BspStoreCredit`) comes in task 6.

### `BspStoreCredit` (teleports; BSP-Teleport request SC-1)

(Since 1.14.0.) For a mod that charges Shatter Pieces for something store credit may pay for. Server thread only.

```java
var TP = BspStoreCredit.Use.TELEPORT;
if (BspStoreCredit.spendable(player, TP) < price) { refuse(); return; }   // bank + teleport credit
BspStoreCredit.charge(player, price, TP, "BSP Teleport", "Warp Mines", receipt -> {
    if (receipt == null) { refuse(); return; }                            // short, unreachable or the credit changed: nothing taken
    say("Paid " + price + (receipt.credit() > 0 ? ", " + receipt.credit() + " with store credit (" + receipt.ticketName() + ": " + receipt.creditLeft() + " left)" : ""));
    if (!move()) BspStoreCredit.refund(player.server, receipt, "Warp Mines (not moved)");
});
```

- `credit(player, use)`: what the player's tickets for this use can pay now (0 when none). `spendable(player, use)`: bank balance plus that.
- `charge(player, pieces, use, from, reason, Consumer<Receipt>)`: credit first (the ticket that runs out soonest, then the one with least left), the bank for the rest, all or nothing; the answer comes on the server thread (later on a network); null when nothing was taken; nothing to pay gives an empty receipt. The ticket's first purchase starts its clock and binds it, and BSP-Core says so itself.
- `Receipt`: `player()`, `credit()`, `bank()`, `ticketName()`, `creditLeft()`, `ticketSpent()`; keep it for `refund(server, receipt, reason)`, which puts the credit back on its ticket (lost if the ticket ran out or was voided) and the bank's part in the bank, also while the player is offline.
- `testTicket(player, pieces, use)`: GameTests only; a minted ticket holding `pieces` for that use, in the player's inventory.
- Coin prices are not paid with credit. Guard the calls (`NoClassDefFoundError`) to keep working with an older BSP-Core.

## Warp Ward (`BspWarpWard`, BSP-Teleport request WW-1)

(Since 1.17.0.) A Projector fed with plasma carrying the Mob Chamber's Warp Ward power keeps outsiders from teleporting into or out of its reach (16, 24 or 32 blocks round it at levels I to III, `mob_chamber.powerReach`). BSP-Core refuses ender pearls and chorus fruit itself (`EntityTeleportEvent.EnderPearl` / `ChorusFruit` cancelled: the pearl is spent, the fruit eaten). A teleport mod asks before it moves a player. Server thread only.

```java
Component why = BspWarpWard.why(player, targetLevel, targetPos);
if (why != null) { player.displayClientMessage(why, true); return; }   // "A Warp Ward holds you here" / "A Warp Ward keeps you out"
```

- `why(player, toLevel, to)`: the reason, or null if no Warp Ward stops the move. The start is where the player stands; the end is `to` in `toLevel` (any loaded world on this server). `blocks(player, toLevel, to)` is the same as a yes/no.
- An outsider is anyone the projector's Ward does not leave alone (the owner, their team, players with Ward access and allies with the Ward perk are left alone), who is not covered by new-player protection, and not in creative or spectator.
- Only projectors in loaded chunks count. A move to another server is not checked at the far end; ask there before the player lands.
- Guard the calls (`NoClassDefFoundError`) to keep working with an older BSP-Core.

## Damage, Fortify and Ward for other mods' weapons (BSP-Weapons requests WP-R2, WP-R3 and WP-R5; after 1.35.0)
Read-only, for the server thread; none loads a chunk.

- `BspTotems.damageBonus(Player player)`: the attack damage the Damage power adds to the player's melee hits right now: its level on the totem in their offhand, or on the cell of a Wave Emitter running there, times `damagePerLevel`. 0 with neither. It is not `highestLevel(player, DAMAGE)`: placed totems, and those in the pack or the main hand, add nothing to melee.
- `BspTotems.fortifyBreakSpeedMultiplier(ServerLevel level, BlockPos pos, UUID player)`: what a player's mining speed at `pos` is multiplied by. 1 where no Fortify covers it, for an owner of the totem, and while the player is online here and under Siege; else `fortifyBreakSpeed` for the strongest Fortify there, never below `limits.minIntruderMiningSpeed`.
- `BspTotems.isWardIntruder(ServerLevel level, BlockPos pos, UUID player)`: whether `pos` lies in a Ward, a claimed totem's or a Projector's, that takes the player for an intruder: neither an owner nor let past by the access list, their team or an alliance. It asks about the place, not where the player stands, and does not look at their game mode (BSP-Core's own Ward leaves creative and spectator alone).
- **Siege and explosions (WP-R9):** BSP-Core's own Fortify rule on `ExplosionEvent.Detonate` leaves an explosion alone while the player behind it (`Explosion.getIndirectSourceEntity()`) is under Siege, except round totems they own. Give your explosions their source entity or owner and nothing else is needed. `blastProtection` does not know who set a blast off and stays the plain chance.
- The first three follow the totems and Projectors loaded now, and take positions aboard a BSP-Mobile construct.
- **Item tags:** `forge:ingots/tetrium`, `forge:ingots/magnatite`, `forge:ingots/charged_magnatite`, `forge:ingots/illyrium`, `forge:plates/tetrium`, `forge:storage_blocks/tetrium`, `forge:storage_blocks/magnatite`, `forge:storage_blocks/illyrium` (the last three as block tags too). The ores and raw metals are only in `forge:ores` and `forge:raw_materials`, never in a metal's own tag there: please add none.

## Plasma in cells and batteries (`BspPlasma`, BSP-Weapons requests WP-R7 and WP-R10)

(Since 1.34.0, `VERSION` 1; `power` and `stamp` need `VERSION` 2, since 1.35.0.) Reads a Power Cell or Plasma Battery as an item, takes plasma out of it and tells the powers stamped into it, for a machine or recipe in another mod that runs on Wave Plasma. It covers the items only: not placed batteries, tanks, cables or the network. Plasma stays closed to fluid pipes.

```java
if (BspPlasma.drain(cell, 8000, true) == 8000) {   // all of it or nothing
    BspPlasma.drain(cell, 8000, false);
}
```

| Call | What it does |
|---|---|
| `boolean isContainer(ItemStack)` | A Power Cell or Plasma Battery, of any tier, charged or not. |
| `int stored(ItemStack)` | mB in it; 0 for anything else. |
| `int capacity(ItemStack)` | mB it can hold, by the server's config (`plasma.cellCapacity`, `plasma.batteryCapacity`, which clients are sent); 0 for anything else. |
| `int drain(ItemStack, int mB, boolean simulate)` | Takes up to `mB` out and returns what came, never more than is stored. The powers stamped in and every other tag stay, also when the last mB goes. Raid kit gear (`BspRaidKits.isKitItem`) gives 0. |
| `int fill(ItemStack, int mB, boolean simulate)` | Puts up to `mB` in and returns what fitted, never past the capacity. Stamps no power. For recipe pages and tests; it does not refuse raid kit gear. |
| `List<ItemStack> containers()` | One empty stack of every container, cells first, by tier (seven). Fresh stacks each call. Call it once items are registered. |
| `int power(ItemStack, TotemUpgrades.Buff)` | (`VERSION` 2.) The level of that power stamped in; 0 for a power it does not have, one that item may not hold, a null power, and anything that is no container. |
| `boolean stamp(ItemStack, TotemUpgrades.Buff, int level)` | (`VERSION` 2.) Sets the level, 0 takes the power off, and says whether the item now has it. Costs no plasma. For recipe pages and tests; it does not refuse raid kit gear. `false`, and nothing changed, for a power that item may not hold, a level under 0 or over `Buff.maxLevel()`, one power more than it has room for (`plasma.cellPowers`, `plasma.batteryPowers`), a null power, no container, and a stack of more than one. |

- `isContainer`, `stored`, `capacity`, `power` and simulated calls leave the stack exactly as it was: one without a tag still has none. They are safe on a client.
- `drain`, `fill` and `stamp` change the stack passed in. Call them (the first two without `simulate`) only on the side that owns the stack (the server, for a real inventory), and tell the inventory it changed.
- `drain` and `fill` return 0 and change nothing for an amount of 0 or less, a stack that is no container, the empty stack and a stack of more than one.
- If the config's capacity was lowered below what an item holds, `stored` answers the capacity, and the plasma above it is lost at the next `drain`, as when the Wave Emitter or a placed battery draws from it.
- Cells hold Carried powers (Damage and the like), batteries the powers a projector receives. A Tier 1 battery has room for none.
- Match a container by its item, never by its tag: one drained to 0 keeps a tag that a new one lacks.
- Guard the calls (`NoClassDefFoundError`) to keep working with an older BSP-Core.

## Coin stamps (since 1.15.0)

A Shatter Coin pressed by a Coin Factory carries the string tag `PressTeam`: the factory owner's team id, or `none` outside a team; `PressTeamName` holds the team's name for the tooltip. A coin without `PressTeam` is clean. Differently stamped coins do not stack. A mod that takes coins should accept any stamp (`BspCoins.pay` does; its change carries the stamp of the coin it broke). A mod that keeps coins and hands them back should hand back the same stacks, tags included, not new coins. `BspCoins.give` makes new coins stamped for the receiver's current team (`none` outside a team).

## Shop import file (format 1)

`/bsp shop import <file> [test]` reads `config/bsp_core/shops/<file>.json` (letters, digits, `_`, `-`, `.` only; no folders). All or nothing: one error refuses the file. A shop whose id is on the server is replaced whole: when its cards are the same items (with the same data, lot size and section) in the same places, its counts and draw stay and its change time keeps its date, and only a card whose limits, refill rules or match rule changed starts its counts again; otherwise its counts and draw start again. Shops not named are untouched; nothing is deleted. Names hold up to 64 characters, a requirement's reason 64 and its permission 128. The full report is written to `<file>-report.txt` beside it.

```json
{
  "format": 1,
  "allowCoinPayouts": false,
  "shops": [
    {
      "id": "spawn_challenge", "name": "Challenge", "kind": "rotating", "parent": "", "remote": true, "buyOnly": false,
      "style": "cash_machine", "columns": 0, "rows": 3, "hours": {"mode": "always"},
      "displaySlots": 4, "intervalHours": 168, "rotateAt": {"every": "monday", "at": "00:00"}, "noRepeat": true, "broadcast": true,
      "pages": [[
        {"item": "mekanism:steel_casing", "count": 1, "sell": 2500, "currency": "pieces",
         "sellGlobal": 200, "sellPlayer": 4, "sellRefill": "rotation", "match": "item", "weight": 1,
         "lore": ["The Challenge buys up to 4 each per week."], "note": "for people; ignored"}
      ]]
    }
  ]
}
```

**Shop keys** (all but `id` optional; a missing key takes the value a new shop has): `id` (`[a-z0-9_]{1,32}`), `name`, `kind` (`shop`, `sub`, `rotating`, `offer`), `parent` (a sub-shop's parent, in the file or on the server; parents may not go round in a loop or more than 16 deep), `remote`, `buyOnly`, `enabled` (the shop's on/off switch; absent: a shop already on the server keeps its own, a new one is on; only a top shop's counts, its sections follow it), `style` (`cash_machine`, `passbook`, `market_board`), `columns` (0 automatic, or 4 to 7), `rows` (2 or 3), `hours` (`{"mode": "always"}`, `{"mode": "real", "open": "09:00", "close": "21:00"}`, `{"mode": "game", "open": 0, "close": 12000}`), `displaySlots`, `intervalHours`, `rotateAt` (a day or weekday time), `noRepeat`, `broadcast`, `offerPercent`, `offerEnd` (`2026-12-31T23:59` in `shop.timeZone`, or empty), `requires`, `pages` (lists of up to 21 cards), `note` (ignored).

**Card keys**: `item` (registry id), `count` (lot size, 1 to the stack size), `nbt` (SNBT), `buy` and `sell` (-1 or absent for off), `currency` (`pieces`, `copper`, `gold`, `diamond`, `netherite`, `illyrium`; a `sell` in coins needs `allowCoinPayouts`), `stockGlobal`, `stockPlayer`, `sellGlobal`, `sellPlayer` (lots, -1 none), `restockMinutes` (the old form of `stockRefill: {"after": N}`), `stockRefill`, `stockPlayerRefill`, `sellRefill`, `sellPlayerRefill`, `instant`, `hidden`, `section` (a sub-shop's id: the card opens it and `item` is its picture), `match` (`exact` or `item`), `weight` (0 to 100), `lore` (up to three lines of 60 characters), `requires`, `note` (ignored).

**`requires`** (on a shop or a card): `{"permission": "bsp.shop.gold", "playtimeHours": 10, "whenLocked": "show", "reason": "Gold rank and up"}`, every key optional. The permission is asked of LuckPerms (any node; without LuckPerms only operators pass); playtime is BSP-RankUp's minutes when it is installed, else the server's Time Played. `show` greys the card with what it needs; `hide` leaves it off the player's page (a shop: off their Shopping Network list, and it does not open for them). A shop's requirement covers its sub-sections and theirs, and the section card that opens a locked or hidden shop is locked or hidden with it. A card or shop that hides from anyone never shows on a stall's counter or a Stall Display.

**Refill and rotation rules**: an object, `{"after": 720}` (minutes from running out), `{"every": "day", "at": "06:00"}`, `{"every": "monday", "at": "00:00"}`, or text: `"rotation"` (a rotating shop's cards only), `"same"` (per-player rules: follow the shop-wide one; the default), `"never"`, `"12h"`, `"90m"`, `"2d"`, `"day 06:00"`, `"monday 00:00"`.

A key this version does not know is a warning, not an error, so a file written for a later version still imports.

`/bsp shop export <id|all> <file> [overwrite]` writes the same format with every key (rules as objects; `"never"`, `"same"` and `"rotation"` as text; `rotateAt` only when set; `allowCoinPayouts: true` when a card pays out coins). One shop is written with its sub-sections (shops whose parent chain leads to it). Counts and draws are never written. An existing file is kept unless `overwrite` is given.

## Shops (`BspShops`, BSP-Server Utilities requests SU-BC5 to SU-BC10)

For the staff web panel's SHOPS tab. A shop is one record for the network, so **any one server answers for every shop**; a server's Market Stalls, Vendor Posts and Stall Displays are blocks, so each server answers only for its own. Field names follow the panel's (Server Utilities' `docs/API.md`, "Shops"). **Server thread only**: from another thread, hand the call to the server with `server.execute(...)`. No argument may be null unless marked.

Gate on `BspShops.VERSION` (an `int`, raised as the api grows):

| `VERSION` | What it has |
|---|---|
| 1 | `list`, `read`, `export`, `ready`, `timeZone`, `ShopEvent.Changed`; the shop changes `create`, `createSection`, `delete`, `set`, `setHours`, `setRequires`, `setEnabled`; the card changes `addItem`, `setItem`, `setItemRequires`, `moveItem`, `removeItem`, `refill`; `copy`; `venues`, `venuesChangedAt`, `ShopEvent.VenuesChanged`; `report` |

Version 1 is in BSP-Core **1.26.0** (network protocol 25). Check that `BspShops` exists, then read `VERSION`.

**Where it differs from the panel's data** (Server Utilities' `docs/API.md`, "Shops"):
- A section's picture is an item id with SNBT (`createSection(..., pictureItem, pictureNbt, ...)`), not a `v`: turn a potion's `v` into `{Potion:"<v>"}`.
- A card's `note` goes in as one string with a new line between lines. It comes out as a list.
- Opening hours and requirements have calls of their own (`setHours`, `setRequires`, `setItemRequires`). `set` and `setItem` take every other field.
- `draws` holds only the draw on show: BSP-Core keeps no history of draws.
- A report row has no `v`: the bank log keeps an item's id, not its data. Coins are five counts a row (`coinsIn`, `coinsOut`), not one `currency`. The report gives `total`, `shops` (one line a shop) and `items` (one line a shop and item), with `rows` the count of trades.
- `opensAt` is empty while the shop is open, and while it is off (it will not open until switched on).
- `Peek.v`, `Venue.pin` and a card's `v` and `nbt` are `""` when there is none, not left out.
- A section card takes `section` as well as `hidden` and requires (empty turns it into an item card).
- A section whose parent is gone may be given `parent` `""` (it becomes a top shop, off). Any other section never moves to the top level.
- A note's empty lines are dropped, so line positions are not kept.
- `cycleLeft` counts every card the draw can pick, section cards included.

**Reads (version 1).**
- `boolean ready(server)`: true when this server can answer for every shop now. A server alone is always ready; a network server only while its database is connected and once its first full read of the shops since connecting has landed (since 1.27.2; before, it could answer true for a moment before that read), because its copy of the shops is then the network's, read again at every change and every five minutes.
- `String timeZone()`: the zone that fixed times are read in (`shop.timeZone`, or the server's own), as an id ("Europe/London").
- `List<Summary> list(server)`: every shop and section, sorted by id.
- `Detail read(server, id)`: one shop or section whole, or null when there is none.
- `String export(server, id)`: the shop and every section under it in the import file's format 1 (below), pretty printed, as `/bsp shop export` writes it but without writing a file. It answers null for a missing shop and for `all`. `/bsp shop import` reads it back.

**`Summary`** fields:
- `id`, `name`
- `kind`: `shop`, `sub`, `rotating` or `offer`
- `parent`: empty for a top shop
- `enabled`: the top shop's switch, which a section follows
- `remote`, `buyOnly`, `style`, `columns` (0 automatic, or 4 to 7), `rows`
- `cards`: every card, section cards included
- `hours`: `Hours(mode, open, close)`. `mode` is `ALWAYS`, `REAL` (minutes of the server's clock, 0 to 1,439) or `GAME` (ticks of the Minecraft day, 0 to 23,999); a window may wrap past midnight.
- `openNow`: false while the shop is off or outside its own hours. A stall or post may keep hours of its own.
- `opensAt`: when it opens next, in words ("09:00", or "06:00 (game)", where tick 0 is 06:00); empty when open now or always open.
- `requires`: `Needs(permission, playtimeHours, hide, reason)`. The permission is empty and the hours 0 when none.
- `offerPercent`; `offerEnd` (epoch ms, 0 for none)
- `displaySlots`, `intervalHours`
- `rotateAt`: "none", or a fixed change time ("day 06:00", "monday 00:00")
- `noRepeat`, `broadcast`
- `nextChange`: epoch ms, for a rotating shop; 0 otherwise
- `edited`: the record's stamp, which only grows. Every change through this api will name the stamp it was read at.
- `peek`: the first four item cards on show that are not hidden, each a `Peek(item, v)`: the registry id and, for a potion or a tipped arrow, the potion's id in `v` (empty otherwise).

**`Detail`** fields:
- `shop`: the `Summary`
- `cards`: every card as a `Card`
- `onShow`: a rotating shop's card places on show now
- `cycleLeft`: with no repeats, how many cards are still to show in this cycle; -1 without no repeats
- `draws`: a list holding the draw on show, each a `Draw(at, cards)`. BSP-Core keeps only the current draw, so this list holds at most one.

A shop that does not rotate answers empty, -1 and empty for the last three.

**`Card`** fields:
- `i`: its place from 0, across the pages
- `item`, `v`; `nbt`: the item's data as SNBT, as the import file's `nbt`, empty for none
- `count`: the lot size
- `buy`, `sell`: -1 when that side is off
- `currency`: -1 for pieces, 0 to 4 for copper, gold, diamond, netherite, illyrium coins
- `stockGlobal`, `stockPlayer`, `sellGlobal`, `sellPlayer`: in lots, -1 for none
- `stockRefill`, `stockPlayerRefill`, `sellRefill`, `sellPlayerRefill`: text, one of `never`, `same` (per player only: follows the shop-wide rule), `rotation`, `90m`, `12h`, `2d`, `day 06:00`, `monday 00:00`
- `instant`, `hidden`
- `section`: the section a section card opens, empty for an item card. A section card's item is only its picture.
- `match`: `exact` or `item`
- `weight`
- `note`: up to three lines
- `requires`: a `Needs`
- `stockLeft`, `sellLeft`: what is left now for everyone; -1 for no limit, and for section cards

The records are copies: changing them changes nothing. Listing or reading a rotating shop whose draw is due makes the draw, as a player opening it would.

**Shop changes (version 1).**

Every change names the `edited` stamp it was read at: the shop's own, or for `createSection` the parent's. `create` and `copy` change no existing shop and name none. A shop changed since then (in game, or by another caller) is refused with `stale`, and nothing is changed; the answer's `edited` is then the stamp it has now. Every change takes `by`, the staff member's name, which goes into BSP-Core's log ("BSP-Core shops: <by> <what> <id>").

Each call answers `Answer(ok, key, shop, edited, parent, parentEdited, deleted, index, ids)`:
- `key`: `created`, `saved` or `deleted` when `ok`. Otherwise one of `stale`, `no_shop`, `bad_id`, `taken`, `bad_field`, `bad_value`, `bad_item`, `bad_price`, `no_item`, `no_parent`, `parent_loop`, `not_top`, `rotation_cards`, `rotation_only`.
- `edited`: the shop's new stamp (0 after a delete).
- `parent`, `parentEdited`: a parent whose page changed too (a section card put on or taken off), with its new stamp; empty and 0 otherwise.
- `deleted`: the shops a delete took, the shop first.
- `index`: where a card added or moved now stands; -1 otherwise.
- `ids`: for a copy, each old id mapped to its new one, the top first; empty otherwise.

The calls:
- `create(server, id, name, kind, by)`: a top shop, **made off**. `kind` is `shop`, `rotating` or `offer`. The id is `[a-z0-9_]{1,32}` and new (`taken` otherwise).
- `createSection(server, id, name, parent, pictureItem, pictureNbt, parentEdited, by)`: a section under `parent`, whose stamp is checked. Its section card goes to the end of the parent's page in the same step, with the picture `pictureItem` (a registry id) and `pictureNbt` (SNBT, empty for none, at most 4,096 characters; `bad_item` otherwise). The section takes the parent's network flag and style.
- `delete(server, id, edited, by)`: the shop with every section under it, and its section card on its parent's page.
- `setEnabled(server, id, on, edited, by)`: a top shop's switch; `not_top` for a section.
- `set(server, id, field, value, edited, by)`, with `value` as text:
  - `name`: cleaned, then 1 to 64 characters
  - `kind`: `shop`, `rotating`, `offer`, or `sub` (only for a section). `rotation_cards` while leaving rotating with a card that refills each rotation.
  - `parent`: a shop id. Never a loop, and the tree never more than 16 deep (`parent_loop`); `no_parent` when there is no such shop. The section card moves with it: off the old parent's page and onto the end of the new one's, as it was, or a new chest card when there was none. A section never moves to the top level (`bad_value`). A top shop given a parent keeps its kind and follows its new top shop's switch.
  - `remote`, `buyOnly`, `noRepeat`, `broadcast`: `true` or `false`
  - `style`: `cash_machine`, `passbook` or `market_board`
  - `columns`: 0, or 4 to 7
  - `rows`: 2 or 3
  - `displaySlots`: 1 to 54
  - `intervalHours`: 1 to 8,760
  - `rotateAt`: `none`, `day HH:MM` or `<weekday> HH:MM`
  - `offerPercent`: 0 to 99
  - `offerEnd`: epoch ms within the next ten years, or 0 for none
- `setHours(server, id, Hours, edited, by)`: `ALWAYS`, `REAL` (minutes 0 to 1,439) or `GAME` (ticks 0 to 23,999).
- `setRequires(server, id, Needs, edited, by)`, for the whole shop and everything under it:
  - a permission node: letters, digits and `. _ - *`, up to 128 characters
  - hours played: 0 to 100,000
  - `hide`
  - a reason: up to 64 characters, cleaned
  - An empty node with 0 hours clears it.

**Card changes (version 1).** These follow the Workbench's rules, with the same stamp check and `by`. A card is named by its place `index` (from 0, across the pages); `no_item` when there is none.
- `addItem(server, id, item, snbt, count, at, edited, by)`: a card of `item` (a registry id) with `snbt` (its data, empty for none, at most 4,096 characters; `bad_item` otherwise).
  - The lot is `count`, 1 to 64, kept to the item's stack.
  - It goes at place `at`; past the end, it goes at the end. The cards after it move up a place and their counts start again.
  - It is made with both sides off until `buy` or `sell` is set.
- `setItem(server, id, index, field, value, edited, by)`, with fields by the panel's names (`BspShops.CARD_FIELDS`) and `value` as text:
  - `count`: 1 to 64, kept to the stack
  - `buy`, `sell`: -1 (off), or 0 to 10^12 pieces. **A coin price is at most 10,000 coins** (`bad_price`), also when `currency` changes. The Workbench, `/bsp shop add` and the import file keep the same cap.
  - `currency`: -1 (pieces) to 4 (illyrium)
  - `stockGlobal`, `stockPlayer`, `sellGlobal`, `sellPlayer`: -1 (none), or 0 to 10^9 lots
  - the four refill rules, as `Card`'s text. `same` is only for the per-player two, and `rotation` only in a rotating shop (`rotation_only`).
  - `instant`, `hidden`: `true` or `false`
  - `section`: a shop id to open, or empty
  - `match`: `exact` or `item`
  - `weight`: 0 to 100
  - `note`: up to three lines of up to 60 characters, separated by new lines. A `|` in a line becomes a space, and the lines are cleaned. Empty clears it.
- A change to a limit, a refill rule, the lot size or the match rule starts the card's counts again; a price or a note leaves them.
- A section card takes only `hidden` and `section` (and `setItemRequires`): `bad_field` otherwise. An empty `section` makes it an item card again.
- `setItemRequires(server, id, index, Needs, edited, by)`: as `setRequires`, for one card.
- `moveItem(server, id, from, to, edited, by)`: every card between the two places starts its counts again.
- `removeItem(server, id, index, edited, by)`: the cards after it move up a place and start their counts again.
- `refill(server, id, index, edited, by)`: every count of the card, everyone's and each player's, fills again now. The record is not changed, so its stamp stays.

**Known limits of the changes.**
- **The stamp check is made on the server that takes the call.** It is checked against that server's copy, which takes a moment to hear of another server's save. Send a shop's changes to one server.
- **A move under another parent answers only the new parent's stamp,** in `parent` and `parentEdited`. The old parent's page changed too: read it again before changing it. Its `ShopEvent.Changed` tells of it.
- **A section whose parent is gone is off.** This can happen while another server's delete is being heard, or for a section left behind by a delete before 1.26.0. It has no switch of its own until it is given no parent (`set` `parent` `""`).
- **Taking a section card off a page** (a delete or a move) restarts the counts of the cards after it on that page, as removing a card in the Workbench does.
- **A database read never undoes a change made here:** a read that started before this server saved or deleted a shop leaves that shop as this server has it, and the next read brings the network's record.
- **`all` is not a shop id** (`bad_id`): it names every shop in the export and the report.
- **Item data** (`nbt`, a picture's SNBT) may nest at most 64 deep (`bad_item`); the import file keeps the same limit.

**Copy (version 1).** `copy(server, id, newId, name, by)` copies a top shop and every section under it. Nothing is changed, so it names no stamp.
- **New ids:** the copy is `newId` named `name` (cleaned, 1 to 64 characters). Each section becomes `<newId>_1`, `<newId>_2`… in tree order, parents before their sections. Ids already taken are skipped, and `newId` is cut so that each id fits 32 characters.
- **What is rewritten:** parents, and section cards that point inside the copy, now point at the new ids. A section card that opens a shop outside the copy keeps its target.
- **What is copied:** every setting and every card. Counts and draws are not copied, so the copy starts full and draws afresh.
- **The copy is made off.**
- **Refusals,** which make nothing: `no_shop`; `not_top` (a section: copy its top shop); `bad_id`; `taken` (the new id); `bad_value` (the name).
- `/bsp shop copy <id> <newId> <name>` does the same in game.

**Venues (version 1).** `venues(server)` lists this server's own Market Stalls, Vendor Posts and Stall Displays. Each server answers only for its own, so ask each. Each entry is a `Venue`:
- `kind`: `stall`, `post` or `display`
- `dim` (as `minecraft:overworld`), `x`, `y`, `z`
- `shop`: the shop it sells; empty when unassigned
- `hours`: its own opening hours, or null when the shop's own hours count
- `pin`: a display's pinned item id; empty for none

The register is kept up to date as venues are placed, assigned, changed and broken, and as their chunks load. A venue from before this version is learned the first time its chunk loads; until then it is missing. It is saved with the overworld.

A display's `pin` is noted when the display changes, not when cards move in its shop. A venue moved from one shop to another posts the event for both shops.

`venuesChangedAt(server)` gives when this server's venues last changed, in epoch ms (0 when not since start). `ShopEvent.VenuesChanged` (`getShopId`: the shop the venue sells or sold, or null) is posted on each change, and only on that server.

**The report (version 1).** `report(server, days, shopId, then)` adds up the shop trades of the last `days` days, as `/bsp shop report` does, but writes no CSV. It covers the shop and every section under it, or every shop when `shopId` is null.
- `days` is kept within the bank log's keeping time, `bank.logDays`. The answer's `capped` is true when that span is shorter than asked.
- `then` runs on the server thread: at once on a server alone, and a moment later on a network, where the trades come from MySQL.

It answers `Report(ok, days, capped, rows, total, shops, items, sellers)`:
- `ok`: false when the trades could not be read (on a network: the database not connected or not answering). This server's rows are never given in the network's place.
- `rows`: how many trades were counted.
- `total`: one line for every trade.
- `shops`: one line a shop, busiest first.
- `items`: one line a card's item, busiest first.
- `sellers`: the ten players paid most, each `Seller(name, pieces)`.

Each line is a `ReportRow`:
- `shop`: empty for rows from before trades named their shop; then `shopName` is the name they carried
- `shopName`
- `item`: a registry id; empty on a shop line
- `bought`, `sold`: items players bought and sold
- `piecesIn`: their purchases; `piecesOut`: their sales
- `coinsIn`, `coinsOut`: five counts, copper to illyrium

An unknown shop answers an empty report with `ok` true.

**Cleaning.** Names, notes and reasons are cleaned the same way everywhere: the Workbench, the commands, the import file and this api. Control characters (C0 and C1), line and paragraph separators and `§` colour codes become spaces, runs of spaces become one, and the ends are trimmed. A permission node with any other character is refused everywhere (in the import file it is an error).

**Change event.** `ShopEvent.Changed` (`getShopId`, `isDeleted`, `isHeard`) is posted for each shop record saved or deleted on this server (Workbench, commands, an import, this api). It is also posted when this server reads another server's change (`isHeard` true): its Redis notice, or the five-minute catch-up finding a newer record. A delete with sections posts one for each shop gone. A parent whose section card left posts its own. Counts bought and sold are not shop changes and post nothing.

## Shop report and the bank log

Buy and sell rows of the bank log name the shop and the item: `BankTransaction.shopId()` and `itemId()` (empty on rows from before, and on rows that are not shop trades); on a network the `bank_log` table has the columns `shop_id` and `item_id`, added at start-up to a table made before them. `/bsp shop report [days] [shop]` (admins, console) adds them up and writes `config/bsp_core/shops/report-<days>d-<date>[-shop].csv` with the columns `shop, shop_name, item, items_bought, items_sold, pieces_in, pieces_out, net_out, coins_in, coins_out`.

The market and the Trade Post write their own row types (`bank_log.type`): `MARKET` for a lot bought or sold (the buyer's row is the price and the purchase tax, negative; the seller's the price, positive; `with_name` the other player, `detail` the lot), `LOTTERY` for a lottery payout (on the pot and the winner), `TAX` for the seller's listing tax and for the lottery pot's own rows (both taxes coming in, and the shops' share of each purchase, `shop.lotteryPercent`, with `with_name` the buyer and `detail` "shop share: ..."), `PAID` / `RECEIVED` for the pieces of a live trade, and `FEE` for the Portable Banker's market unlock ("Market unlocked", paid in coins: `coin_tier`, `coin_count`). The shop report leaves these rows out.

