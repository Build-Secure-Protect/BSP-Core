# BSP-Core 1.32.0

Pack it all away, then gear up for the arena! Every BSP material now has a storage block: nine Tetrium Ingots, Raw Illyrium, Tetrium Slag or any other BSP material make one solid block, and the block crafts back into nine. The new **Raid Kit Shop** sells gear and extraction packs for extraction raids in PvP arenas. The Holo Grid gains your own inventory and your Curios slots, and you can drop a stack straight into a machine you are watching. The Team screen tells you what happened without burying it in chat. This file covers everything since 1.28.0: versions 1.29.0, 1.29.1, 1.29.2, 1.30.0, 1.31.0, 1.31.1 and 1.32.0.

**Existing worlds:** nothing to do by hand.

**Every player needs 1.32.0 as well as the servers** (the network protocol changed in 1.30.0, and new blocks and items are added). An older client is told to update when it joins. On a network, update every server together.

## For players: storage blocks

- **Nine blocks, one for each material:**
  - **Block of Tetrium**, **Block of Illyrium** and **Block of Magnatite**, from nine ingots;
  - **Block of Raw Tetrium**, **Block of Raw Illyrium** and **Block of Raw Magnatite**, from nine raw pieces;
  - **Block of Dirty Illyrium**, from nine Dirty Illyrium Ingots;
  - **Block of Tetrium Slag** and **Block of Carbon**, for the slag and Carbon Dust that pile up.
- **Nine in, nine out.** Fill a crafting grid with nine of the material for the block; put the block in on its own to get the nine back. JEI and EMI show both recipes.
- **They look like solid metal and ore.** Each is a plain, full block with its own texture, the same on every face, like vanilla's iron and copper blocks:
  - the three metal blocks are bevelled plates with a pressed panel and four rivets;
  - the raw blocks are rounded lumps of ore;
  - Dirty Illyrium is a rust-flecked plate, Slag a dark grain with orange flecks, Carbon a near-black grain.
- **As strong as an iron block.** Mine them with an iron pickaxe or better; the Block of Illyrium needs a diamond pickaxe.
- **Beacon bases.** Blocks of Tetrium, Illyrium and Magnatite can build a beacon's base, mixed with other metal blocks or on their own.
- **The Block of Illyrium gives off a faint light** (level 6, dimmer than a torch).
- **The Block of Magnatite is a weak magnet.** Dropped items within 5 blocks slowly slide towards it and come to rest against it. A wall between the item and the block stops it, and a whole wall of Magnatite pulls no harder than one block. Dropped Shatter Totems are never pulled.
- **The machines don't take the blocks.** The Tetrium Crucible, Illyrium Crucible and Magnetic Centrifuge refuse a Block of Raw Tetrium and the rest: break it back into nine first.
- The guide book's Tetrium, Illyrium and Magnatite pages each have a page on their blocks.

## For players: raid kits and extraction packs

- **The Raid Kit Shop** is a two-block-tall steel kit vendor with turquoise lights that admins place where raiders gather. Right-click it to see what it sells, for your next extraction raid on any arena:
  - **raid kits**, the gear you take in, each on a card with its items and price: Shatter Pieces from your bank, or Shatter Coins you carry;
  - **extraction packs**, how many stacks you may get out of one raid, from 14 to 64. Without a pack, the NONE card says how many you get out.
- **One of each.** You hold at most one raid kit and one pack, or neither. Buying another pays the first back in full, and so does **BOUGHT · CANCEL**, any time before the raid starts. BUY asks once more before it takes your money.
- **It waits for you anywhere.** What you buy follows you across the network until a raid uses it. The line at the top of the shop names what waits for your next raid. Sign up for the raid itself at the arena's Raid Gate.
- **Raid gear stays in raids.** A kit's items arrive with an amber line, **Raid kit: can't be extracted**. They go into no chest, backpack, shop, trade, market, Safety Deposit Box or machine, and none of them leaves the raid. Leaving the server during the raid takes all of it, and what it cost is not paid back.
- **Backpacks and danks too.** Raid gear a Sophisticated Backpack or a Dank Storage dank picks up comes straight back to your inventory within a second (or drops at your feet when it is full, still marked). Leaving a server empties raid gear out of every backpack and dank you carry; your own things in them stay.
- When staff give you raid gear or cancel it, you are told in chat.
- The guide book has a Raid Kits entry.

## For players: the Holo Grid

- **An INVENTORY box.** A new tile in the drawer, after MAP and ALL TAGS, shows your own inventory the way Minecraft draws it: armour, your model following the mouse, offhand, the 2x2 crafting grid and all 36 slots. In the Holo Grid it works like your inventory screen: pick up, place, split, shift-click, drag to spread, double-click to gather, number keys, the offhand key and crafting. A click outside the box never drops anything, and closing the Holo Grid puts anything on your cursor back. In the popout and the pinned box it is a picture.
- **Drop a stack into a machine.** Click a machine's box while holding a stack, or let go of it over the box, and it goes in as a hopper above the machine would put it; what doesn't fit stays on your cursor. Hovering the box with a stack lights it and says what the drop will do. It needs Remote Control, a powered Remote Control Transmitter in range that covers the machine, and that transmitter's Inventory Link; each drop that puts something in uses one tick of the transmitter's power.
- **A CURIOS box**, with Curios installed: every Curios slot you have, in Curios' own style, with a scroll bar when they don't all fit. Clicking it opens Curios' screen, and closing that brings you back to the Holo Grid. It shows in the popout and can be pinned too.
- **Machine boxes show just the machine.** A machine shown with its own screen leaves out the inventory part under it, so the machine fills more of the box. Under it, a strip shows the tag's name, how busy the machine is ("2/3 busy", "running", "idle") and CLICK TO OPERATE when you may operate it.

## For players: the Team screen

- **The Team screen tells you what happened.** With it open, the answer to its keys ("You invited Avenn to Nightwatch", "You joined Nightwatch", a refusal) and news about your team and alliance (a member joined, declined or didn't answer, someone was removed, the lead was handed over) show in a strip at the foot of the view for 6 seconds: green for done, red for refused, amber for news. Click the strip to put it away. A note pushed out by a newer one goes into chat, so none is lost. With the screen closed they come as chat lines, as before.

## With Tinkers' Construct or Thermal Expansion

- **The metal blocks melt to 810 mB**, nine ingots' worth, in Tinkers' melter and smeltery and in Thermal's Magma Crucible. Tinkers' casting basin casts 810 mB back into the block.
- **Raw blocks melt to nine raw pieces' worth:** 360 mB for Raw Tetrium and 270 mB for Raw Magnatite, taking nine times as long as one piece, so a block is never a shortcut past the BSP machines.
- **The Block of Raw Illyrium and the Block of Dirty Illyrium never melt**, like the items they are made from. Slag and Carbon don't melt either.

## Fixes

- **Machine boxes in the Holo Grid show the machine's items.** A Mekanism machine's box (a factory, an Enrichment Chamber, an Energy Cube) showed its bars and progress but every slot empty. Each slot now shows what the machine holds.
- **A Mob Chamber on HOSTILE or PASSIVE sorts mobs by what they are**, not by the biome list that names them. A jungle chamber on HOSTILE could spawn an ocelot, which the jungle lists with its monsters. HOSTILE spawns only monsters, PASSIVE spawns the ocelot, and ALL spawns both, as the recipe viewer's Mob Chamber page already showed. The same goes for any modded mob a biome lists under another kind.
- **The team invite card is no longer hidden under JourneyMap's minimap.** Team and alliance invite cards at the top right are drawn over the minimap until answered or run out.

## For server owners and admins

- **Storage blocks:**
  - the magnet's reach is `storage_blocks.magnatitePullRange` in the server config: 5 blocks by default, up to 16, and 0 turns the pull off;
  - an item whose persistent data has `PreventRemoteMovement` set (the flag many mods use to keep magnets off their items) is never pulled;
  - like the ingots and ores, the blocks carry no `forge:storage_blocks` tags, so other mods' processing chains can't use them to skip the BSP machines.
- **Raid kits:**
  - The Raid Kit Shop is placed and broken by admins only; it is in BSP-Core's creative tab.
  - The admin panel's KITS tab has three chips over its list: **KITS**, **RAID KITS** and **PACKS**. Raid kits open in the kit editor with their own rows: name, icon, description, items FROM HAND or FROM INVENTORY, the price in pieces or coins, and on/off. Packs are set in place: name, slots, price and on/off. Each shows how many players have it waiting. The lists hold up to 48 raid kits and 24 packs.
  - A raid kit that is switched off can be saved with no items and filled later; switching it on needs at least one item.
  - A kit waits with the items it had when it was bought: your later changes apply to the next purchase.
  - Server config `raidKits.enabled` (on) and `raidKits.baseSlots` (13, the stacks out of a raid without a pack). On a network, staff tools can set the base slots once for every server; until they do, each server's setting is used.
  - A refund the bank can't pay at the moment (the network out of reach) is paid at the player's next login.
  - A season reset or a player reset clears waiting raid gear with no refund, as it resets the bank and coins.
  - The arena side (sign-ups, the raid itself, what counts as extracting) is BSP Region Guard's extraction mode; Sophisticated Backpacks and Dank Storage stay optional.
- **Kits on a network:** the KITS tab refuses a DELETE of a kit changed since the tab read it, from a staff tool, another admin or another server, as it already refused a SAVE ("Changed elsewhere: look at it, then DELETE again"). With `storage.mode = "mysql"`, two servers changing one kit at the same moment can't overwrite each other: the first to reach the database wins and the other takes the network's copy.
- **Holo Grid:** the server needs this version to keep INVENTORY and CURIOS boxes in saved layouts and to take drops into machines.
- **For the other BSP mods:** `BspRaidKits` (new, VERSION 3) gives arena mods and staff tools the raid kits, packs, waiting gear and base slots, with `RaidKitEvent`s for purchases, cancels and list changes; `BspKits.VERSION` 4 names the row a refused item is in and when a player may take a kit again. See `docs/API.md`. Mods built against an earlier BSP-Core keep working.
