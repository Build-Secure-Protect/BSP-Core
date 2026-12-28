# BSP-Core 1.37.1

Pick up your whole base and set it down somewhere else! The new **Base Teleporter** is a machine you build block by block. It moves everything around it in one jump: walls, machines, chests, networks, pets and players. The new **Rift Chest** gives your team one shared store, open from any Rift Chest on any server of the network. Plasma lines feed every machine what it needs and show you where they fall short, your teammates appear on JourneyMap, and big machine halls run smoother. This file covers everything since 1.32.0: versions 1.33.0, 1.34.0, 1.35.0, 1.36.0, 1.37.0 and 1.37.1.

**Existing worlds:** nothing to do by hand. Illyrium alloying gives more than before (see "Illyrium"), and a plasma run with a repeater beyond its cable's reach stops until the repeater is moved closer or the cable is better (see "Plasma").

**Every player needs 1.37.1 as well as the servers** (the network protocol changed, and new blocks and items are added). On a network, update every server together.

## For players: the Base Teleporter

- **Move a whole base in one jump.** Blocks go with their contents and settings, and so do the players, animals, mobs, item frames, paintings, armour stands, minecarts and boats among them. Furnaces, farms and redstone carry on where they left off. Dropped items stay behind.
- **Build it your way.** The **Relocation Core** stands in the middle, and the parts join onto it:
  - **Energy Cells** and **Plasma Reservoirs** hold what a jump burns, filled by cables through a **Relocation Input Port** for each;
  - **Stability Anchors** hold the base steady, one per 5,000 blocks;
  - **Warp Coils** shorten the charge;
  - an **Upgrade Bay** holds upgrade chips;
  - a **Relocation Trigger** starts a jump from redstone;
  - **Relocation Conduits** join parts that don't touch the core;
  - **Display Panels** make the core's screen bigger, up to 5 by 3;
  - **Relocation Frames** and **Relocation Armour** finish the look. Armour shapes itself into slopes and corners against the parts beside it.
- **Choose what goes.** The core moves a region round itself: a box, cylinder, sphere or hexagonal prism, in the size you set. **Teleport Pylons** at its edge hold it together: at least four, and more for a bigger region.
- **Choose where it lands.** Place a **Landing Beacon** and the core lands exactly where it stood. The landing must be clear, already explored and within 500 blocks. A base can jump to another world where totems are allowed, for twice the cost, unless it holds blocks that can't cross yet: those of Refined Storage, Create, Mekanism, Ender IO, XNet, Waystones, Thermal and some others. The core names the block that stops it.
- **What it costs.** 1,000 FE and 10 mB of Wave Plasma for each block. The charge takes 30 seconds plus a second per 1,000 blocks, up to 5 minutes. Your team's cores then rest for 30 minutes.
- **Two layout bonuses.** Mirror the parts round the core for a 15% faster charge. Put an anchor on all four sides for less damage if pylons fall.
- **Everyone sees it coming.** The core's front counts down in glowing glyphs, motes rise off the whole region, and everyone near is warned in chat at 10 seconds.
- **Guard your pylons.** If too many fall during the charge, the jump stops and part of the base breaks. Cancelling, a broken beacon or a steal starting nearby stops it with no damage, and half the energy and plasma comes back.
- **Six upgrade chips:**
  - **Range Upgrade:** 500 blocks further, up to 5,000 in all;
  - **Overwrite Upgrade:** lands on blocks in the way;
  - **Allegiance Filter:** takes only your team and its pets; everyone else floats down where the base was;
  - **Shock Dampener I, II and III:** less breaks when pylons fall.
- **The core tells you what's missing.** Its five views show the region, what the jump needs, the landing, your chips and the status. SHOW OUTLINE draws the region and the landing in the world.
- **Some things hold a jump back:** another team's claim, another player's totem in the region or within 48 blocks of the landing, a steal within 150 blocks, unbreakable blocks, and a machine or network cut in two by the region's edge. The core says why.
- **Other mods come along.** Refined Storage, Applied Energistics 2, Create, Mekanism, Ender IO, Sophisticated Storage, Functional Storage, XNet, Waystones, Thermal, Integrated Dynamics, Compact Machines, RFTools, Powah, Flux Networks, Industrial Foregoing, PneumaticCraft, Botania and more arrive joined up as they were. Chisels & Bits blocks keep their shape, and XyCraft's Hover Pylons, Collectors, Light Fields and Water Blocks work where they land. Some blocks can't move, and the core names any that stop a jump. Among them:
  - Create's train and logistics blocks, and Steam 'n' Rails;
  - Railcraft signals and switch motors;
  - Electrodynamics' quarry rigs;
  - XNet Wireless Routers;
  - XyCraft tanks;
  - Lootr chests and MFFS blocks;
  - BSP-Teleport's portals and Access Shops.
- **Its own guide book.** The **Base Teleporter Guide**, crafted from a book and a Relocation Conduit, walks you through your first jump, has a page for every block, and answers "Why Won't It Start?".
- **See it built in 3D.** Hold Shift over any of its blocks in JEI, or sneak and right-click an unfinished core, to watch a small working machine go together step by step.

## For players: the Rift Chest

- **One store for the whole team.** Every Rift Chest opens the same store, on every server of the network. A team of one has a store too. One server can have it open at a time; if it's busy, you're told where and by whom.
- **It grows.** **Rift Slot Upgrades I, II and III** take it from 27 slots to 54.
- **It holds fluids.** **Rift Tank Upgrades** add up to three tanks, and **Rift Capacity Upgrades** take each from 32 buckets to 256. Fill and empty them with buckets or tank items.
- **Pipe things in.** Fit a **Rift Item Adapter** or **Rift Fluid Adapter** to a side and a teammate's pipe can fill the store. A Plasma Cable on a Fluid Adapter brings in Wave Plasma, which can charge your Power Cells. Nothing can be piped out.
- **A log.** LOG lists the last 100 puts and takes, for everyone in the team.
- **What stays out:** Shatter Totems, Decoy Totems, Shatter Coins and raid kit gear.
- **In a raid:** a chest broken while its team's totem is being stolen spills one random stack, three at most per steal. At any other time it drops only itself and its adapters.
- **Two new parts,** the **Dimensional Core** and the **Teleport Core**, go into the costliest machines.

## For players: plasma

- **Every machine is fed what it can use.** What one machine doesn't need goes to those that want more, and machines are fed before tanks. With too little for all, they get equal amounts.
- **The network map shows spare and short.** Cables are blue when they bring enough, violet when they bring more than is used, and red when they bring too little. Click any block for its figures. A network of more than 900 blocks is marked where it stops.
- **Plasma Network Scanner:** a handheld device that opens the map from any cable or machine on the line.
- **Better routes.** Plasma takes a longer way round when that has the better cable, and loops share evenly.
- **Small flows count.** A share under 1 mB/t is no longer lost.
- **A Plasma Repeater must be within reach of the cable leading to it,** like a machine. The map shows what is out of reach.
- **Water no longer washes away** plasma cables, Plasma Repeaters, placed Plasma Batteries or the Factory Motivator.

## For players: Shatter Coins

- **Coin Vault: add anyone by name,** online or offline, if they have joined before. One switch lets your whole team in and follows it as people join and leave. The Access tab shows who is online.
- **Coin Factory: see the coin being made.** Each slice shows the coin in its press, with the time left, and so does Jade. Breaking a factory gives that coin or blank back; it used to be lost.

## For players: Illyrium

- **More from each ore.** The Illyrium Crucible makes 3 nuggets from each alloy job instead of 1, so an ingot takes 3 Illyrium Ore instead of 9.
- **Yield modules.** The Illyrium Crucible and Illyrium Refinery have three module slots each. An **Alloy Yield Module** adds a nugget to every alloy job. A **Refining Yield Module** gives a 1 in 6 chance of a second dust, so three make it 1 in 2.
- **Filters stack:** Iron to 16, Diamond to 12, Netherite to 8 and Illyrium to 4. The refinery takes the whole stack and works through it.

## For players: totems and teams

- **Team Map, with JourneyMap:** your teammates show on your map and minimap at any distance in the same world, each with their own face in a ring of the team's colour. Allies show if their team shares its coordinates. Everyone else stays hidden.
- **Siege works on explosions.** While your Siege runs, an enemy's Fortify doesn't save blocks from explosions you set off. Totems you own still resist them.
- **Totems on moving constructs, with BSP-Mobile:** a totem's powers, steals and alarms, and the land its Anchor keeps loaded, follow the construct as it travels.
- **Harvest starts sooner in a new world.** The first ore no longer waits for the world to grow old enough.

## Performance

- **Machines hidden behind blocks or out of sight are no longer drawn** (hidden ones with Entity Culling installed).
- **Machines cost less to draw,** some of them a fraction of what they did. From a distance they are drawn without their small inner parts.
- **Aura cubes are far cheaper,** and show their grid only near you. With a shader pack on they no longer block the view.
- **Fewer things vanish at the edge of the screen,** such as Score Screens, Vendor Posts and joined Coin Vaults.

## Other fixes

- Jade no longer says "No plasma flowing" on a cable that carries plasma, and a cut-off cable no longer keeps showing its last figure.
- Two plasma sources on one run add up, on screens and in machines.
- Looking at a Power Cell, a Plasma Battery or an empty Wave Emitter no longer changes the item.
- With Quark, pistons no longer move BSP-Core's machines, plasma cables and other blocks that hold data.
- With MFFS, a server no longer hangs as it stops while new land is being made near an MFFS machine.
- With Ballistix, removing a launch silo no longer takes a silo at the same coordinates in another world off the laser designator's list.

## For server owners and admins

- **Base Teleporter backups.** Every jump is backed up first, and the backup is read back and checked before anything moves; if that fails, nothing moves. Backups are kept for 14 days. We still recommend a normal world backup before large bases jump.
  - `/bsp relocation list` and `info <id>` show them;
  - `restore <id>` brings the base home **as it is now**;
  - `rollback <id>` previews putting it back **exactly as it was before the jump**, and `confirm` runs it;
  - `undo <id>` takes a rollback back;
  - `lock <id>` and `unlock <id>` keep a backup from being deleted;
  - `forget <id>` deletes one.
- **What a rollback covers.** Blocks, contents and mobs, plus what these mods keep outside their blocks: Refined Storage, Sophisticated Storage and Backpacks, Mekanism, Dank Storage, RFTools, Compact Machines' rooms, AE2 spatial cells and more. The preview names anything that isn't covered. Storage shared by channel or frequency, such as Ender Storage and the Rift Chest, stays as it is now; danks do go back, with every dank on the same frequency. Read the preview before you confirm: it lists what will change.
- **If the server stops mid-jump,** both places stay frozen until an admin restores or forgets the move. Admins are told when they join.
- **Base Teleporter settings** are in `/bsp admin`, SETTINGS, BASE TELEPORTER: size limits, costs, times, range, cooldown, backup days, servers where it is off, and a list of blocks a base may not hold. It is off on a server named `spawn` by default.
- **With BSP Region Guard,** a base can't land touching another team's claim, and the new `relocation` flag keeps bases from jumping into or out of a region. Claims don't move with a base.
- **Rift Chest:** settings are under `[rift_chest]`. On a network its two database tables are made at start. A disbanded team's store is kept for 30 days. A season reset empties every store.
- **Team Map:** settings are under `[team.map]`. On a dedicated server it sets the JourneyMap server options it needs and keeps your old values, which come back if you switch it off. Operators see everyone and stay off other players' maps; both can be changed.
- **Illyrium:** servers still on the old setting of 1 nugget move to 3 at their next start. Setting it back to 1 afterwards is kept.
- **Client setting:** `[render] machineDetailDistance` (24 blocks) sets where machines lose their small parts.
- **For other mods and packs:** BSP-Core's metals now have shared `forge` tags for ingots, plates and storage blocks. The API gains `BspRelocation`, `BspRiftChest`, `BspPlasma` and more. See `docs/API.md`.
