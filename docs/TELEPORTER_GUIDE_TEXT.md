# Base Teleporter Guide: text for review

Every page of the in-game guide book, in the order it appears. Reword anything you like and send the file back:
the changes are then copied into `tools/gen_teleporter_book.py`, which builds the book. Keep each page short: a book page
holds roughly 100 words, or about 60 next to a recipe or picture.

*Italics* are item names (shown in colour in the book) and **bold** is bold. Lines marked `[recipe]`, `[picture]` or
`[3D structure]` show what else is on that page and are not text you need to edit.

---

# Moving a Base

From an empty floor to your first jump, step by step.

## Your First Jump

**Page 1**

A Base Teleporter picks up your whole base and sets it down somewhere else: walls, machines, chests and all. These pages take you through one jump, in order.

Try it with a small base first.

**Page 2: 1. The machine**

- Place a *Relocation Core* inside your base.
- Build the machine round it. Sneak and right-click the core with an empty hand to see each step in 3D.
- Right-click both *Input Ports*: one to energy, one to plasma. Run a cable to each.

Building the Machine has the details.

**Page 3: 2. The region**

- Right-click the core and open **REGION**. Set the size until your base fits, with Show outline on.
- Stand at least four *Teleport Pylons* at the outline, one or more in each quarter round the core.

Region and Pylons has the details.

**Page 4: 3. The landing**

- Go to where the base should stand and place a *Landing Beacon*. The core lands exactly there, so leave room on every side, and below if your base has a cellar.
- Back at the core, open **LANDING** and pick the beacon. Press Check landing.

Where It Lands has the details.

**Page 5: 4. The jump**

- Open **NEEDS**. It counts your base and shows the energy, plasma and anchors a jump takes. Add parts until every line is met.
- Open **STATUS** and press START.
- Stay inside the region to go along.

Refused? See Why Won't It Start?

## Building the Machine

**Page 1**  `[item shown] relocation_core`

The *Relocation Core* stands two blocks high, with the machine built round it. Right-click it to open its screen. Only its owner, teammates with Machines access on the owner's totem, and admins can use it. A core with no owner goes to the first player who right-clicks it. Anyone can read the countdown on its front.

**Page 2: The parts**

*Energy Cells* hold the energy and *Plasma Reservoirs* the Wave Plasma a jump burns. *Stability Anchors* hold the base steady: one for so many blocks. *Warp Coils* shorten the charge. *Upgrade Bays* hold upgrade chips. A *Relocation Trigger* starts a jump from redstone.

Cells and reservoirs keep what they hold when broken.

**Page 3**  `[item shown] relocation_input_port`

A *Relocation Input Port* lets cables fill the machine. Right-click it and choose energy or plasma, then put a cable of that kind on any free side. A machine needs one for each. It fills every joined cell or reservoir evenly, near ones first, and gives nothing back.

**Page 4: Joining up**

Cells, reservoirs, anchors and bays join when they touch the core, a *Relocation Conduit* line that reaches it, or a joined part of their own kind, so they bank up. Input ports join like them, and also onto a joined cell or reservoir. Coils and triggers must touch the core. A part joins only cores of the team that placed it. Parts far down a long conduit line count half.

**Page 5: One machine**

*Display Panels* beside the core make its screen bigger. Parts placed together share one casing, so the machine reads as one unit.

A *Relocation Frame* is structure and joins nothing. *Relocation Armour* shapes itself against the parts beside it: a slope against one, a corner where two meet or on a diagonal. On the ground it is a low skirt; on top of parts, a full ramp. It joins nothing.

**Page 6: Bonuses**

Mirror every part round the core, left to right and front to back, and the charge runs 15% faster. A Stability Anchor on each of the core's four sides cuts the damage from falling pylons by a further quarter. The core's NEEDS view shows which bonuses are on.

**Page 7**  `[3D structure] A small machine`

Every part a jump needs, and both bonuses. Fifteen blocks.

**Page 8: Step by step**

To see it go together step by step, sneak and right-click an unfinished core with an empty hand. With JEI, hold **Shift** over any block of the machine.

## Region and Pylons

**Page 1: The region**

The core moves a region round itself: a box, a cylinder standing or lying, a sphere, or a hexagonal prism standing or lying. Set its shape, size and offset on the core's REGION view; Show outline draws it in the world.

**Page 2: What it may hold**

The core and every joined part must be inside, and the region may not reach into another team's claim, hold another player's totem or leave a zone that blocks teleporting out. Every block but air counts, fluids too.

**Page 3**  `[item shown] teleport_pylon`

*Teleport Pylons* hold the region together. Stand them within a block of its outer surface: one per 256 blocks of surface, at least four, and one or more in each quarter round the core, seen from above. Stacked pylons count once.

**Page 4: Losing pylons**

The core shows pylons standing, pylons needed and how many can fall. If more fall during a charge, the jump cancels and part of the base breaks, as if mined.

Containers are a quarter as likely to break, and spill. Shock Dampeners and anchors on all four sides make it less.

**Page 5: Whole machines**

A machine or network goes whole or stays whole. Pipes and cables of one storage or logic network, a storage controller with its storages, a Plasma Tank, a multiblock, or a line of turning shafts and belts may not cross the region's edge: START is refused and the core names the place.

## Where It Lands

**Page 1**  `[item shown] landing_beacon`

A teammate places a *Landing Beacon* where the base should go: the core lands exactly where it stood. Right-click it to name it. The core's LANDING view lists your team's beacons, greyed when out of range; pick one and the core checks the landing.

**Page 2: The landing**

Every spot must be clear: air, grass, snow, water or lava. Land never visited, and a landing overlapping the region, are refused. So is one touching another team's claim, a zone that blocks teleporting in or a totem placed there, land past the world border, a running steal within 150 blocks or another player's totem within 48.

**Page 3: In the way**

With an *Overwrite Upgrade* blocks in the way are replaced, except totems, decoys, what cannot be broken and anything that keeps items or settings.

Land claims stay where they are: a landing outside your team's claims leaves the base unclaimed there.

**Page 4: Range**

A core reaches 500 blocks in a straight line; in the Nether each block counts eight. Each *Range Upgrade* adds 500, up to 5,000.

A base may land in another world where totems are allowed, for twice the energy and plasma. The beacon goes into the core on the jump; the LANDING view hands it back.

## Charging and Jumping

**Page 1: Starting**

Press START on the core's screen, or send redstone into a Trigger. The core takes the energy and plasma at once, then charges: longer for bigger bases, shorter with Warp Coils.

Everyone sees the countdown on the core's screen and the motes rising off the region; your team also gets a boss bar near the base or the landing.

**Page 2: Cancelling**

CANCEL stops the charge with half the energy and plasma back. A broken beacon, a steal starting nearby, or a trigger losing its signal cancels it too, with no damage. Only falling pylons do damage.

After a jump the team's cores rest 30 minutes before the next, and so does any core at the landing. Blocks placed in the region during the charge are paid for as it jumps.

**Page 3: Who goes**

Players, animals and mobs in the region go with the base, riders with their mounts and leashed animals with their posts. Item frames, paintings, armour stands, minecarts, boats, parked aircraft, seats and glue always go. Dropped items, experience and arrows stay.

With an *Allegiance Filter*, only your team and its pets go; everyone else floats down where the base was.

**Page 4: Triggers**

A *Relocation Trigger* touching the core reads the redstone run into it, its channels lighting with the signal. On the STATUS view pick PULSE (a signal turning on) or LEVEL (at or above a strength), and ANY (one trigger is enough) or ALL (every trigger together). With LEVEL it can also cancel the charge when the signal goes. A trigger starts a charge only while someone who may use the core is online.

## Upgrade Chips

**Page 1**  `[item shown] upgrade_bay`

An *Upgrade Bay* has four slots, one for each kind of chip. Right-click with a chip to stand it in its slot; right-click with an empty hand to take the last one out. Only those who may use the core can. A bay holds one chip of each kind, so more chips need more bays.

**Page 2: The chips**

*Range Upgrade*: 500 blocks more range.

*Overwrite Upgrade*: the base lands on blocks in the way.

*Allegiance Filter*: only your team and its pets go.

*Shock Dampener* I, II and III: falling pylons break a quarter, a half or three quarters fewer blocks. The best one fitted counts.

## Why Won't It Start?

**Page 1**

The core tells you what is wrong: read **STATUS** after pressing START. **REGION**, **NEEDS** and **LANDING** list their own problems. The next pages say how to put each one right.

**Page 2: The machine**

- **FE or plasma short**: wait for the cables, or add cells or reservoirs if they are full.
- **Nothing comes in**: check that each Input Port is set to the kind of cable on it.
- **Anchors short**: add Stability Anchors.
- **A part is not counted**: it must join the core. Coils and Triggers have to touch it.

**Page 3: The region**

- **More pylons needed**: add them within a block of the region's edge.
- **A quarter has no pylon**: every quarter round the core needs one.
- **Parts outside**: make the region bigger or move it with the offset.
- **Part is not loaded**: walk nearer to that side.
- **Too big**: make the region smaller.

**Page 4: In the base**

- **Another team's claim or totem**: make the region smaller.
- **Cut by the edge**: a machine or network is half in, half out. The core names the place. Take it in whole or leave it out.
- **The move could not start**: a block will not move. The line below names it: take it out first.

**Page 5: The landing**

- **No beacon chosen**: pick one on LANDING.
- **Out of range**: fit a Range Upgrade or land nearer.
- **Blocks in the way**: clear them or fit an Overwrite Upgrade.
- **Never visited**: walk over the whole landing once.
- **Overlaps the region**: put the beacon further off.

**Page 6: Waiting**

- **Cooling down**: a team's cores rest after each jump.
- **A steal is running nearby**: wait until it ends.
- **Not allowed**: only the owner, teammates with Machines access and admins can start it.
- **Do not work here**: this server has them switched off.
- **Backup could not be saved**: nothing moved. Tell an admin.

## Teleporter Recipes

**Page 1**  `[recipe] relocation_core`

**Page 2: Energy Cell**  `[recipe] relocation_energy_cell`

**Page 3: Plasma Reservoir**  `[recipe] relocation_plasma_reservoir`

**Page 4**  `[recipe] relocation_input_port`

Steel and bronze from any mod will do.

**Page 5**  `[recipe] stability_anchor, warp_coil`

**Page 6**  `[recipe] relocation_trigger, upgrade_bay`

**Page 7**  `[recipe] display_panel, relocation_conduit`

**Page 8**  `[recipe] relocation_frame, relocation_armour`

**Page 9**  `[recipe] teleport_pylon, landing_beacon`

**Page 10**  `[recipe] range_upgrade, overwrite_upgrade`

**Page 11**  `[recipe] allegiance_filter, shock_dampener_1`

**Page 12**  `[recipe] shock_dampener_2, shock_dampener_3`

---

# The Blocks

Every block of the Base Teleporter: what it does and how it is made.

## Relocation Core

**Page 1: Relocation Core**  `[item shown] relocation_core`

The heart of the machine, two blocks high. Its five views set up a jump: REGION, NEEDS, LANDING, UPGRADES and STATUS. Its front shows the countdown to everyone, so keep it clear.

**Page 2: Relocation Core**  `[recipe] relocation_core`

## Energy Cell

**Page 1: Energy Cell**  `[item shown] relocation_energy_cell`

Holds the energy for a jump. Joins by touching the core, a conduit line or another joined cell. It takes nothing from a cable: an Input Port fills it. It keeps its energy when broken.

**Page 2: Energy Cell**  `[recipe] relocation_energy_cell`

## Plasma Reservoir

**Page 1: Plasma Reservoir**  `[item shown] relocation_plasma_reservoir`

Holds the Wave Plasma for a jump. Joins like an Energy Cell and is filled through an Input Port. It keeps its plasma when broken.

**Page 2: Plasma Reservoir**  `[recipe] relocation_plasma_reservoir`

## Input Port

**Page 1: Input Port**  `[item shown] relocation_input_port`

The way in for energy and plasma. Right-click it to choose which. Joins by touching the core, a conduit line, a joined cell or reservoir, or another port. Put the cable on any free side.

**Page 2: Input Port**  `[recipe] relocation_input_port`

Steel and bronze from any mod will do.

## Stability Anchor

**Page 1: Stability Anchor**  `[item shown] stability_anchor`

Holds the base steady: a bigger base needs more. Joins like an Energy Cell. With one on each of the core's four sides, falling pylons do less damage.

**Page 2: Stability Anchor**  `[recipe] stability_anchor`

## Warp Coil

**Page 1: Warp Coil**  `[item shown] warp_coil`

Shortens the charge. It must touch the core.

**Page 2: Warp Coil**  `[recipe] warp_coil`

## Upgrade Bay

**Page 1: Upgrade Bay**  `[item shown] upgrade_bay`

Holds upgrade chips, one of each kind. Right-click with a chip to put it in, and with an empty hand to take one out. Joins like an Energy Cell.

**Page 2: Upgrade Bay**  `[recipe] upgrade_bay`

## Relocation Trigger

**Page 1: Relocation Trigger**  `[item shown] relocation_trigger`

Starts a jump from redstone. It must touch the core; under it works well. Choose on the STATUS view how it reads the signal.

**Page 2: Relocation Trigger**  `[recipe] relocation_trigger`

## Display Panel

**Page 1: Display Panel**  `[item shown] display_panel`

Makes the core's screen bigger. Place panels in line with the core's front, touching the core or another panel, up to five wide and three high.

**Page 2: Display Panel**  `[recipe] display_panel`

## Relocation Conduit

**Page 1: Relocation Conduit**  `[item shown] relocation_conduit`

Joins parts that do not touch the core. Run a line of them from the core to the part. Parts at the end of a very long line count half.

**Page 2: Relocation Conduit**  `[recipe] relocation_conduit`

## Relocation Frame

**Page 1: Relocation Frame**  `[item shown] relocation_frame`

For looks. It joins nothing, so it can go anywhere.

**Page 2: Relocation Frame**  `[recipe] relocation_frame`

## Relocation Armour

**Page 1: Relocation Armour**  `[item shown] relocation_armour`

For looks. It shapes itself to the parts beside it: a slope, a corner or a block. It joins nothing.

**Page 2: Relocation Armour**  `[recipe] relocation_armour`

## Teleport Pylon

**Page 1: Teleport Pylon**  `[item shown] teleport_pylon`

Holds the region together. Stand pylons within a block of the region's edge, one or more in each quarter round the core. The core says how many it needs.

**Page 2: Teleport Pylon**  `[recipe] teleport_pylon`

## Landing Beacon

**Page 1: Landing Beacon**  `[item shown] landing_beacon`

Marks where the core will stand after the jump. Right-click it to name it. The core keeps the beacon after a jump and hands it back on the LANDING view.

**Page 2: Landing Beacon**  `[recipe] landing_beacon`

