# BSP-Core manual test checklist

Sections are grouped by feature; inside a group they run oldest to newest, so a later section may refine an earlier one (dated sections name the day they were added). Newest sections go at the end of their group.

Run `./gradlew runClient` for single-player checks. For two-player checks run `./gradlew runServer`
(accept the EULA in `run/eula.txt`, set `online-mode=false` in `run/server.properties`), then join
from two clients, or use one `runClient` and one external client.

Enable the grant on the test server: edit `run/<world>/serverconfig/bsp_core-server.toml` and set
`grantTotemOnFirstJoin = true`, or use `/bsp totem give <you>` as an operator.

Contents:
- Shatter Totem
- Powers, auras and placed upgrades
- Totem Compass
- Materials, machines and progression
- Shatter Coins, factory, vault, scoring and admin
- Anti Totem Block and Decoy Totems
- Wave Plasma network
- Batteries, charger, cells and emitter
- Plasma Tank
- Chunk loading
- JEI, Assembly Guide, guide book, advancements and Jade
- Network storage and cross-server
- Fix-up rounds (dated)

# Shatter Totem

## Look (Guardian model)

- [ ] In the inventory the totem is a small kneeling creeper statue whose body pulses turquoise to blue; the orb stays dark green.
- [ ] Placed while owned: gold body, 1.5 blocks tall, face visible above the orb, glows in the dark.
- [ ] Unclaim it as an operator: body turns turquoise. Start a steal: body flashes gold and red; ends: back to gold.
- [ ] Raise Damage to 1 in the operator column: a pale red orb appears front-left of the plinth. Raise to 5: it turns vivid red. Resistance orb (blue) is at the back, Mining Speed (amber) front-right.
- [ ] Mine and re-place the totem: orbs and colour come back exactly as before.

## Orientation

- [ ] In the hotbar and inventory the statue's face and orb are visible (not its back).
- [ ] Held in first and third person the face is visible.
- [ ] Placed from any direction, the statue faces you.

## Item basics

- [ ] BSP creative tab shows a glinting Shatter Totem, tooltip "Unclaimed".
- [ ] Tooltip shows "Owner: <name>" after `/bsp totem give`.
- [ ] Cannot stack two totems. Cannot put a totem in a shulker box or bundle.
- [ ] Putting a totem in a chest pulls it straight back into your inventory with a red message.

## Placing and mining

- [ ] Sneak + right-click a block places a glowing gold figure on a plinth.
- [ ] Right-click the placed block opens the panel showing the owner.
- [ ] Mining your own placed totem gives it back, owner intact.
- [ ] Another player mining it is refused with a red message. An operator can mine it.
- [ ] TNT or a creeper next to it leaves it standing. A piston cannot push it.

## Dropping

- [ ] Q-drop in the Overworld: it lies on the ground, cannot be destroyed by lava or fire.
- [ ] After 30 seconds on the ground it becomes a block where it fell.
- [ ] Another player cannot pick it up while on the ground; the owner can.
- [ ] Throw it into the void (End): it reappears instead of being lost.
- [ ] In a non-allowed dimension (e.g. a Compact Machine, or set `allowedDimensions` to only the Nether and test in the Overworld): Q-drop and placement are refused and the totem stays in your slot.

## Death

- [ ] Die to a mob or fall while carrying it: it drops as the 30 second ground item, no grave contains it.
- [ ] Die to another player: it is immediately placed as a block next to your body.
- [ ] Die in a non-allowed dimension: it appears at your last position in an allowed dimension.

## Logout protection

- [ ] With a totem in your inventory, open the pause menu and press Disconnect / Save and Quit: a warning appears. "No" returns to the pause menu.
- [ ] Press "Yes": you disconnect, and on rejoining the totem is a placed block next to where you stood, not in your inventory.
- [ ] Repeat inside a Compact Machine or other non-allowed dimension: the totem is placed at your last Overworld position instead.

## Stealing solo, as an operator

Make yourself an operator (`/op <you>` in the server console, or single-player with cheats). Right-click
a placed totem: a purple "Operator" column appears on the left.
- [ ] Type any name (e.g. `Dummy`) in the box and press Assign: the panel shows "Owner: Dummy" and a Steal button appears for you.
- [ ] Press Steal: HUD countdown appears. Walk 6+ blocks away: "Return to the totem! 15s" appears. Come back: it clears.
- [ ] Press Cancel steal in the column: the HUD shows "Steal failed".
- [ ] Press Steal again, then Finish steal: the panel shows you as the owner and the HUD shows "You stole Dummy's totem!".
- [ ] Press Unclaim: the panel says the totem is unclaimed. Mining it is refused for non-operators. Steal takes 60 s (or `unclaimedStealSeconds`).
- [ ] Press + on a buff: the level rises in the column. Mine the totem: the item tooltip lists that buff. Reset buffs clears them.

## Stealing (two players)

- [ ] Player B opens A's placed totem: a Steal button is shown. Player A sees no Steal button.
- [ ] B presses Steal: B sees a countdown at the top of the screen; A sees a red warning and countdown.
- [ ] B walks more than 5 blocks away: B sees "Return to the totem! 15s", A sees "Thief is out of range".
- [ ] B stays away 15 s: the steal fails for both.
- [ ] B stays near for the full time (set `stealSeconds = 20` in config for testing): B becomes the owner, B can mine it, A cannot.
- [ ] A can steal it back with the same timer.
- [ ] B dies or disconnects during a steal: the steal fails.

## Upgrades

- [ ] Right-click with the totem in the main hand (not sneaking) opens the upgrade tree.
- [ ] Buying a level costs the configured XP levels; button is disabled when you cannot afford it.
- [ ] Tooltip lists bought buffs. Place and pick up the totem: buffs are still there.
- [ ] With the totem in the offhand: hit a mob for extra damage (Damage), see the Resistance effect icon (Resistance), mine stone faster (Mining Speed).
- [ ] Buffs stop when the totem leaves the offhand.

## Totem tiers and the upgrade tree

Delete `serverconfig/bsp_core-server.toml` in an older test world first, so the new level lists are used.

**Tree and tiers**
- [ ] In survival, buying a level or raising the tier lowers the XP number and the right coin count in the wallet row straight away, including coins kept outside the hotbar. In creative the wallet row reads "CREATIVE: everything is free" and every price reads "Free in creative", on the totem screens and the compass.
- [ ] No two nodes on the tree touch or overlap, including the four around the centre.
- [ ] A totem upgraded before this change (in hand or placed) shows Tier I with no levels after loading; a totem upgraded under the new system keeps everything across relog, pick-up and placing.
- [ ] Right-click with the totem in hand: rings I to IV around the totem, five spokes. At Tier I only Mining Speed, Damage, Fortify and Healing Aura are outlined; everything else is dark. The wallet row shows XP and a count for each of the five coins.
- [ ] The panel shows the selected upgrade's level, NOW and NEXT, and the price as a coin icon with a count plus XP. A Tier I level costs Copper coins.
- [ ] On the Home spoke, after Healing Aura: Extra Homes (Tier II) and then Swift Travel (Tier III), three levels each, at Carried prices with half the XP; the panel reads "+1 home slot(s) in the pack's teleport mod" and "-25% teleport cooldown in the pack's teleport mod". They change nothing in BSP-Core itself; the teleport mod reads their levels.
- [ ] After two levels the panel says the Tier I limit is reached. "Raise" costs 4 Copper coins and 15 XP levels; afterwards the centre reads II, ring II lights, and levels 3 and 4 cost Gold coins.
- [ ] Swiftness opens only once Mining Speed is level 2 and the totem is Tier II; before that the panel says what is needed. The same along every path.
- [ ] With too few of the right coin the reason names the coin and number; other coins are not accepted in its place.
- [ ] Base upgrades in hand say "Place the totem to buy Base upgrades". At the placed totem the owner can buy everything and raise the tier; tier and levels survive picking up, placing and stealing.
- [ ] Another player's placed totem: levels visible, buying refused, Steal button shown. Nothing overlaps in any state.
- [ ] Operator tab: the bar under the panel lowers or raises the selected level, the small bar in the tier box lowers or raises the tier, and Assign, Unclaim, Cancel steal, Finish steal and Reset buffs work.
- [ ] Changing a cost in `upgrades.costs` and rejoining changes the prices shown.

**Carried (totem in the offhand)**
- [ ] Mining Speed, Damage, Swiftness, Vitality (hearts appear and go with the offhand), Featherfall, Night Sight (steady, no flicker).
- [ ] Resistance removes a share of damage; even at level 8 you still take damage.

**Base (totem placed; test with a second player)**
- [ ] Fortify, Healing Aura, Ward (Weakness on intruders), Alarm (outline plus one chat line per visit), Sanctuary (no natural hostile spawns), Deadlock (longer steal), Overclock (machines in range are faster within 5 seconds).

**Raid (in the thief's offhand when the steal starts)**
- [ ] Lockpick shortens the steal; Shroud delays the owner's warning.
- [ ] A steal is never longer than 600 s or shorter than 60 s.

**Always stealable**
- [ ] At Fortify 10 an intruder can still mine blocks next to the totem, at one fifth speed.

## Commands (operator)

- [ ] `/bsp totem locate <player>` lists placed totem positions, and stops listing them once mined.
- [ ] `/bsp totem reset <player>` followed by relogging on a grant-enabled server gives a new totem.

## Demo mode (operators)

- [ ] As an operator, every machine screen shows an OPERATOR box with DEMO OFF to the left of the inventory. A non-operator sees no box.
- [ ] Switch it on with the machine empty: Tetrium Crucible (burner, coils, melt rising, lamps), Combination Forge (head striking, charge fusing), Illyrium Crucible (melt, stirring cross, rings, lava gauges part full), Illyrium Refinery (water, agitator, centrifuge), all looping.
- [ ] Shatter Coin Factory: demo on any controller sets the whole joined machine going: belts, press, blanks turning into coins, changing coin every ten seconds. Unformed slices show nothing.
- [ ] Nothing is produced or consumed in demo mode; a real job still runs normally with demo on or off.
- [ ] Demo stays on after leaving and rejoining the world, and switches off cleanly.
- [ ] A non-operator cannot switch demo, even by clicking where the button would be.

## Friends and access

- [ ] The totem panel's ACCESS tab (owner and admins only): type an online player's name and Add. The row shows four switches, all on; each toggles; x removes. A ninth name is refused.
- [ ] A friend with Upgrades can buy upgrades on your placed totem, change its chunks and switch a projector's powers. Without it, those are refused.
- [ ] A friend with Alarm walks into the Alarm cube without glowing or warning you; with Ward they are not weakened. Projectors honour the same switches.
- [ ] The list survives pick-up and re-placing, and is empty after the totem is stolen.

## A totem cannot be stored away (2026-10-08)

- Drop your totem onto a hopper (or a Create funnel, a Mekanism collector, an item magnet): nothing moves it. It lies there bobbing like an item, only you can pick it up by walking into it, and after 30 s it places itself as before. Falling into the void still returns it.
- Open an AE2 or Refined Storage terminal and drag the totem into the grid: within about three seconds the totem is back in your inventory with the gold message "Your Shatter Totem came back to you." Take the copy out of the grid: it turns into a spent husk (red tooltip "Spent...", no shine, no owner, no upgrades, cannot be placed or opened). Same for a totem that a hopper took from a chest you put it in through any menu we do not catch.
- Normal play does not trigger it: placing the totem, dropping it, dying, logging out, moving it between slots or into the offhand, carrying it on the cursor. If it ever comes back to you without reason, report what you were doing.
- The spent husk is worthless: it cannot be upgraded, placed, or used in the offhand, and admin and death handling ignore it.

# Powers, auras and placed upgrades

## Placed upgrades and auras (needs Shatter Coins: `/give @s bsp_core:shatter_coin 64`)

- [ ] Open your placed totem: Fortify and Healing Aura rows show "Not active" with an "Upgrade: 5 coins" button; "Your Shatter Coins" shows your count.
- [ ] Buy Fortify level 1: 5 coins leave your inventory, the row shows level 1 / radius 1, a violet orb appears at the base, and a faint violet sphere of radius 1.5 surrounds the totem.
- [ ] Raise Fortify to 3 (operator + button is fine): sphere grows to radius 5.5.
- [ ] As a non-owner (assign the totem to a dummy, or use a second account) mine stone inside the sphere: noticeably slower than outside. As the owner: normal speed.
- [ ] Set off TNT inside a level-5 Fortify sphere: blocks in range survive; the totem is untouched.
- [ ] Buy Healing Aura, hurt yourself, stand inside the green sphere: health ticks up once a second. Step outside: it stops.
- [ ] Mine the totem and re-place it: both auras and their spheres are restored.
- [ ] Walk 60 blocks away and back: spheres render from far away and disappear when the totem is removed.

## Aura spheres and other models

- [ ] Stand outside a Fortify or Healing sphere and look through it at a machine, a factory, another totem, a chest and an item frame on the far side: all of them stay visible, tinted by the sphere. The same from inside the sphere looking out.
- [ ] The sphere itself still looks the same: a faint coloured bubble that pulses gently.

## Aura cubes and the hide switch

- [ ] Fortify and Healing Aura draw as cubes with glowing edges around totems and projectors. A player standing inside the cube still sees its edges.
- [ ] The AURAS switch in the totem panel's header hides every aura cube for you only; another player still sees them. The setting survives a restart (`config/bsp_core-client.toml`), and the keybind (unbound by default, under BSP Core in Controls) does the same with an action-bar message.
- [ ] Effects use the cube: a player just outside the sphere but inside the cube's corner is still warded/alarmed/healed.

## Newer powers

- [ ] The tree has five rings now (Tier V outermost). Bouncy sits beside Night Sight on the Dig path, X-ray on the outer ring; Cloaking beside Deadlock; Recall on the outer ring of Home; Recall Block after Shroud. Output starts the plasma path.
- [ ] Bouncy: fall 3+ blocks and bounce back up, higher from a higher fall, with some forward speed; sneaking lands flat; fall damage reduced per level and no damage at level 4. Works from the emitter too.
- [ ] X-ray: press X with X-ray carried. Ores show blue, block entities gold, spawners red through the walls within range, fading with depth; a small ring by the crosshair drains, then shows the recharge. Pressing X again switches it off early.
- [ ] Recall: with Recall on a placed totem, have someone start stealing it while you stand far away: after the thief's Shroud and Recall Block delays a card appears above the hotbar with an arrow and distance; R teleports you to the surface at the level's distance from the totem facing it; N declines; the card runs out after 20 s. Recall then rests 10 minutes. No card appears when you are already within range.
- [ ] Recall Block on the thief's offhand totem delays the card by its seconds.
- [ ] Cloaking: buy it on a totem with a base built around it, then view from outside as a player not on the access list: the cube shows what was there when Cloaking came on (walk in and the real blocks appear; the owner always sees the real blocks). The totem's plasma output is 50 mB/t lower while cloaked. Known limits of this first version: the copy is of the moment it came on (not the land as generated), entities inside are not hidden, and block entities inside briefly lose their contents on the client after walking in until the chunk reloads.

## The 1.0 buffs: Thief's Step, Siege, Harvest; cheaper gates; Damage (2026-10-10)

- Tree: Thief's Step sits beside Recall Block on the Raid path (Tier IV, after Shroud), Siege after it on the outer ring (Tier V); Harvest after Survey on the Anchor path (Tier IV). Four levels each, Raid or Base prices.
- Mining Speed, Swiftness, Featherfall and Night Sight cost half the XP they did (coins unchanged). Damage reaches +8 at level 10 (0.8 a level; `carried.damagePerLevel`).
- Thief's Step (carry it in the offhand, or on an emitter if stamped): your footsteps and landing make no sound to anyone; an Alarm of level 2 / 4 / 6 / 8 or lower neither outlines you nor warns the owner. A higher Alarm still does.
- Siege: press V (key "Siege on/off"). Inside an enemy Fortify your mining runs at full speed for 8 / 12 / 16 / 20 s; an orange ring left of the crosshair drains, then a grey one fills over the 180 / 150 / 120 / 90 s recharge. Press again to stop early. Without the power: "You carry no Siege power".
- Sentinel (Base, Tier III beside Ward, Raid prices): with Alarm and Sentinel on your placed totem, have another player walk into the Alarm cube while you stand anywhere on the server. A bar slides down from the top edge: "TOTEM x, y, z", "1 inside", and from level 2 a red chip with their name, from level 3 their distance from the totem. Level 4: the chip updates every tick, and when you are within 128 blocks of them in the same dimension a red diamond with their name and distance shows through the walls. They leave: the bar slides away within four seconds. A steal in progress turns the head gold: "STEAL: Bob, 212 s". A friend with the Alarm switch sees the same; nobody else does. A player with Thief's Step high enough for your Alarm level is not shown.
- Harvest: on a placed totem with plasma; mine a BSP ore (Tetrium, Illyrium, Magnatite, any form) within 8 / 12 / 16 / 24 blocks: it grows back where it was after 120 / 90 / 60 / 30 s, one at a time, oldest first. While ores wait, the totem's plasma output drops by 25 mB/t (the interface line now reads "its powers take"). Ores mined by someone else count too. Fill the spot with a block: it does not grow back until the spot is clear.

# Totem Compass

## Totem Compass

- [ ] Craft it (4 Tetrium Ingots around 1 Illyrium Ingot) or take it from the BSP tab. Holding it, the needle points toward your nearest placed totem and turns as you turn. Check it points the right way, not mirrored.
- [ ] Right-click: the screen shows "Pointing to your nearest totem". Click a coin button: one coin of that tier leaves your inventory and "Loaded" rises by 1, 5, 10, 30 or 60 seconds.
- [ ] Press Start tracking: the needle swings to the nearest totem owned by someone else (assign a second totem to a dummy name as an operator to test). The timer counts down.
- [ ] When tracking ends the screen shows a 10:00 cooldown, during which Start tracking is disabled and the needle points to your own totem again.
- [ ] A compass tuned at a Compass Tuner with Cooldown 7: the cooldown after tracking is 3:00.

## Totem Compass screen

- [ ] Beside START: "Cooldown after tracking" in small grey and the time under it (10:00 untuned). No cooldown, WIDER or DEEPER keys anywhere.
- [ ] Five coin tiles with the tracking time each adds; clicking one spends a coin and raises STORED. Start greys out when it cannot be used. Header shows READY, TRACKING or COOLDOWN with a clock.
- [ ] The last line reads "Untuned. Tune it at a Compass Tuner." in gold for a new compass, "Tuned at a Compass Tuner." in turquoise after a tune, and "A Compass Tuner copies its upgrades, once." on a compass upgraded on its own screen in an older version.

# Materials, machines and progression

## Illyrium progression

Speed up testing in `serverconfig/bsp_core-server.toml`: set `ticksPerOre`, `ticksPerIngot`, `smeltTicks`, `alloyTicks` and `ticksPerDust` to 40.
- [ ] A new world loads without errors (world generation files are valid). `/locate` is not available for ores, so dig or use spectator: Tetrium Ore is common between y -32 and 80; Illyrium Ore is rare below y -16.
- [ ] Ores need an iron pickaxe (Tetrium) or diamond pickaxe (Illyrium) and drop themselves.
- [ ] Ingots, nuggets and dusts look like recoloured vanilla iron ingots, iron nuggets and redstone.
- [ ] Tetrium Crucible: ore in the top-left slot, coal below it. The flame gauge lights, the bar fills, and 4 nuggets plus 1 slag appear (with no Crucible Yield Upgrade fitted). A lava bucket as fuel leaves an empty bucket.
- [ ] Combination Forge: 9 Tetrium Nuggets plus coal in the lower-left slot give 1 ingot in 30 seconds. With no fuel and no RF it does nothing. 9 Illyrium Nuggets do nothing until an Illyrium Forge Upgrade is in the bottom slot.
- [ ] Crafting table: 9 nuggets make an ingot and an ingot makes 9 nuggets, for both metals.
- [ ] Crush a Tetrium Ingot in a Mekanism Crusher, Create crushing wheels or millstone, and a Thermal Pulverizer: each gives Tetrium Dust.
- [ ] Illyrium Crucible: place the controller on the ground and open it: "Structure incomplete", and small ghost blocks show every missing part. The controller is the middle of the front edge of the bottom layer; the structure goes back and up from it:
  - Bottom layer: Illyrium Casing everywhere except the controller.
  - Middle layer: Lava Pylons on the four corners, Item Hatches in the middle of the left and right edges, Illyrium Core in the centre, front-middle and back-middle empty.
  - Top layer: Lava Pylons on the four corners, Illyrium Casing in the middle of each edge, centre empty.
  Totals: 12 casing, 8 pylons, 2 hatches, 1 core. The warning clears within a second of the last block.
- [ ] Crucible smelting: Illyrium Ore + 2 Tetrium Slag + a lava bucket or magma blocks gives a Dirty Illyrium Ingot. The orange gauge shows lava.
- [ ] Illyrium Refinery: controller on the ground at the middle of the front edge. Bottom layer: Illyrium Core in the centre, casing in the other seven spots. Middle layer: Illyrium Tank Glass in the centre, casing behind it, Item Hatch on its left, Refinery Pump on its right. Top layer: one more glass on the centre. Totals: 8 casing, 1 core, 2 glass, 1 pump, 1 hatch.
- [ ] Hoppers and item pipes on an Item Hatch, and fluid pipes on a Lava Pylon or Refinery Pump, reach the controller's inventory and tank.
- [ ] Refinery: Dirty Illyrium Dust + water bucket + an Iron Filter gives one Pure Illyrium Dust and uses up the filter. A Diamond Filter shows a wear bar and lasts 20.
- [ ] Crucible alloying: Pure Illyrium Dust + Tetrium Dust + lava gives Illyrium Nuggets (3 a job by default, more with Alloy Yield Modules).
- [ ] Side buttons, hoppers and pipes work on all four machines; fluid pipes fill the two multiblock controllers.
- [ ] Blanks: 4 Tetrium Ingots give 2 Shatter Blanks; Shatter Blank + 4 copper gives a Copper Coin Blank; and so on up to Netherite Blank + Illyrium Ingot.
- [ ] With AllTheModium installed, its mining dimension contains Tetrium Ore in the stone and deepslate layers and End Stone Illyrium Ore in the bottom layer.

## Crushing by hand

- [ ] Pickaxe + Tetrium Ingot anywhere in a crafting grid shows a Crushed Tetrium Ingot. Taking it leaves the pickaxe in the grid with one less durability and removes the ingot.
- [ ] The crushed item turns at once into either 1 Tetrium Dust (about 1 in 3) or 3 Tetrium Nuggets, with a message. Shift-click a stack of ingots with a pickaxe: each ingot is rolled separately.
- [ ] Same with a Dirty Illyrium Ingot: about 1 in 6 gives Dirty Illyrium Dust, otherwise 3 Dirty Illyrium Nuggets. Nine Dirty Illyrium Nuggets craft into one Dirty Illyrium Ingot.
- [ ] A pickaxe on its last durability point breaks after the craft.

## RF upgrades

- [ ] Put an RF Upgrade in the bottom-right slot of any machine: a yellow gauge appears and the machine now accepts RF from cables. Without the upgrade it accepts none.
- [ ] With RF stored, a Tetrium Crucible job is about 5%, 10% or 30% quicker for Mk I, II, III.
- [ ] Combination Forge with an RF upgrade and RF: works with no coal and takes about half the time, or less with higher marks.
- [ ] Illyrium Crucible with RF Upgrade Mk III and RF: each job drains about 175 mB of lava where it drained 250.

## Port sockets (multiblocks)

- [ ] Form an Illyrium Crucible. The four pylons stand in the centre of their blocks. Each has an orange socket (lower pylon block) and a yellow socket (upper pylon block) on both outward faces, reaching out to the block face. Each Item Hatch shows one framed socket flush with its outward face.
- [ ] A pipe or cable run to any of those faces meets the socket dead centre, with no gap and no overlap, on all four facings of the controller.
- [ ] Form an Illyrium Refinery. The Item Hatch side shows an item socket; the Refinery Pump side shows a blue water socket with a yellow RF one above it.
- [ ] Crucible: a lava pipe fills the tank only through a lower pylon block (orange); an RF cable charges only through an upper pylon block (yellow). The wrong one does not connect.
- [ ] The yellow RF sockets are dim without an RF upgrade and pulse once one is fitted.
- [ ] Open the screen and cycle a hatch's mode in PORTS: the socket on the machine changes colour straight away (blue in, orange out, turquoise both, grey off).
- [ ] PORTS lists each hatch with "Items: <mode>", the fluid row with what it accepts, and an RF row that reads "No RF upgrade" or "RF in". No text overlaps the STATUS column or the UPGRADES label.
- [ ] Pipes and cables connect at the socketed blocks: items at hatches, lava/water and RF at pylons/pump.

## Recipes and machine components

Full list with grids: `tools/preview/recipe_plan.html` (regenerate with `python3 tools/gen_recipe_plan.py`).
- [ ] BSP creative tab shows the 15 components, each with its own icon and name.
- [ ] Furnace or blast furnace: Tetrium Slag smelts into a Slag Brick.
- [ ] Combination Forge: one Tetrium Ingot gives one Tetrium Plate; nine nuggets still give an ingot. The empty input slot tooltip mentions both.
- [ ] Shared parts craft: Machine Chassis (x2), Tetrium Coil (x2), Drive Motor, Circuit Substrate (x3), Basic Control Circuit.
- [ ] Illyrium Crucible parts craft: Thermal Lining (x4), Crucible Control Circuit, Illyrium Casing (x4), Illyrium Core (any Illyrium Ore in the centre), Lava Pylon (x2), Item Hatch, controller.
- [ ] Illyrium Refinery parts craft: Refinery Control Circuit, Illyrium Tank Glass (x4), Refinery Pump, controller.
- [ ] Factory parts craft: Mint Control Circuit, Conveyor Belt (x3), Press Die, Factory Frame (x2), Factory Press, Blank Hatch, Power Port, controller.
- [ ] Motivator crafts from a Resonance Crystal, Illyrium Processor, two Tetrium Coils and three Tetrium Plates.
- [ ] RF Upgrades Mk I to III and the Illyrium Forge Upgrade use their new recipes; the old ones no longer work.
- [ ] A full survival run is possible in order: Tetrium Crucible, Combination Forge, Illyrium Crucible, Illyrium Refinery, factory slice, Motivator.

## Animated single-block machines

- [ ] Tetrium Crucible, idle: dim burner window, dark coils, low melt, tip glowing. Working: burner glows orange (yellow on RF), coils light in sequence, the melt rises and turns pale near the end, six collar lamps fill, the tip flashes white at the end.
- [ ] Slag piles up in one tray and nuggets in the other as output collects, and empty again when taken. An RF Upgrade shows as a capacitor on the collar.
- [ ] Combination Forge, idle: press head parked high. Working: the head strikes, faster near the end; the nuggets shrink as a glowing ingot grows; rail lights chase; five bed lamps fill. Illyrium jobs glow turquoise.
- [ ] The left front socket lights turquoise with the Illyrium Forge Upgrade, the right one yellow with an RF Upgrade.
- [ ] Both look right in all four facings, and their inventory icons still show the complete machine.

## Redstone control

- [ ] A lever or redstone torch next to a working Tetrium Crucible or Combination Forge pauses it; the header reads PAUSED BY REDSTONE. Removing the signal resumes it.
- [ ] The same at the controller block of the Illyrium Crucible and Illyrium Refinery.
- [ ] A signal at one factory slice's controller pauses only that slice: its lane is framed red, the tooltip says it is paused by redstone, and its belts stop. Other slices keep pressing. No press time is counted while paused.

## Magnatite (materials only; the centrifuge comes next)

- [ ] Magnatite Ore and Deepslate Magnatite Ore are in the BSP creative tab and show dark specks with a blue sheen on stone and deepslate. A diamond pickaxe drops the ore block; an iron pickaxe drops nothing.
- [ ] In a new world the ore is found below Y 8, mostly in deepslate, somewhat more often than diamond.
- [ ] Magnatite Nugget and Ingot have the vanilla iron shapes in dark blue-grey; the Charged Magnatite Ingot is bright blue and glints; Carbon Dust is a black powder; the Copper Tetrium Coil shows copper windings.
- [ ] Nine nuggets craft into an ingot and back. The Combination Forge accepts nine Magnatite Nuggets and makes an ingot.
- [ ] The Copper Tetrium Coil recipe (Copper Ingots, Carbon Dust, Tetrium Coils around a Magnatite Ingot) shows in JEI.

## Magnetic Centrifuge

- [ ] All four blocks are craftable and in the creative tab. Placing the controller shows ghost blocks for the other eight; sneak + right-click opens the Assembly Guide, and holding Shift over any of the blocks in JEI opens it too.
- [ ] Built in all four facings (controller front centre, Rotor in the middle, Item Hatch left, Power Port right as seen from the front), the blocks hide and the Armoured Spin Drum appears: plated sides with slit windows, hazard stripes, lamps, the extractor inside. Breaking any block brings the blocks back.
- [ ] With no RF the screen lists "Needs 60 RF per tick" and nothing runs. With a cable on the Power Port the RF gauge fills and it runs; cables on the casing or controller do nothing. Hoppers and pipes work on the Item Hatch only.
- [ ] One Magnatite Ore (either kind) takes 30 seconds and gives 3 nuggets and 1 Carbon Dust. The extractor spins while working and the lamps turn green; a redstone signal pauses it.
- [ ] A Magnatite Ingot with no coil does nothing and the screen says to fit a coil. With the Copper Tetrium Coil fitted it tries every 30 seconds; over many tries about 1 in 6 succeed, and a failed try leaves the ingot in the input slot. The copper band behind the windows glows blue while charging.
- [ ] Stack a second layer (Rotor + 8 Casing): its blocks hide, a second extractor appears turning the other way, and the status line at the top right of the screen shows the layers and the new numbers. Test up to six: nuggets rise to 7 to 9, the charge chance reaches 1 in 2 at five, and at six a try takes 25 seconds. A seventh layer is ignored.
- [ ] Removing a block from a middle layer drops the layers above it back to ordinary blocks and the numbers fall.
- [ ] Power use rises with layers (60 per layer separating, 240 per layer charging).
- [ ] The status line does not overlap the title, the state text or the PORTS list on the machine screen.
- [ ] The operator demo switch spins the extractors with nothing in the machine.
- [ ] JEI shows a Magnetic Centrifuge category with both jobs, opened by clicking the dial on the machine screen. The guide book has "Magnatite" and "Magnetic Centrifuge" entries. The three new advancements are granted.

# Shatter Coins, factory, vault, scoring and admin

## Balancing for 1.0, first pass (2026-10-09)

New world, or edit the test world's `bsp_core-server.toml` to the new defaults (`ticksPerOre` 300, `smeltTicks` 800, `alloyTicks` 1200, `ticksPerDust` 1800, `filterUses` [5, 20, 100, 1000], `dirtyIllyriumDustChance` 0.25, `separateTicks` 600, `chargeTicks` 600, `pressHours` [8, 16, 32, 64, 96]); the dev world's copy has been updated.

- [ ] Tetrium Crucible: one ore takes 15 seconds (the game test `tetrium_crucible_takes_300_ticks` checks this headlessly).
- [ ] Illyrium Crucible: a Dirty Illyrium Ingot takes 40 seconds, an alloy job 60 seconds; the lava per job is unchanged (250 mB).
- [ ] Illyrium Refinery: one Pure Illyrium Dust takes 90 seconds. An Iron Filter shows 5 uses in its tooltip and lasts five dusts.
- [ ] Magnetic Centrifuge: one ore takes 30 seconds; a charging try takes 30 seconds (25 with six layers, unchanged).
- [ ] JEI: the four filter recipes show string in the cross, not cobweb; the Lava Pylon recipe gives 4.
- [ ] Crafting-grid crushing of Dirty Illyrium Ingots succeeds about 1 in 4 over many tries (the tooltip shows 25%).
- [ ] Coin factory screen: a Copper blank shows 8 h to press (Gold 16, Diamond 32, Netherite 64, Illyrium 96) with no Motivators.
- [ ] New world: Illyrium ore between y -64 and -16 is clearly easier to find than before (8 veins per chunk; about half as common as diamond). X-ray marks it.
- [ ] `python3 tools/balance_report.py` after any further number change; `docs/BALANCE.md` is generated.

## Shatter Coins and the factory (multiblock slices)

Blocks: Shatter Coin Factory Controller, Factory Frame x2, Factory Press, Factory Blank Hatch, Factory Power Port, Motivator. All in the BSP creative tab.

**Building one slice (1 wide, 2 high, 3 long)**
- [ ] BSP creative tab shows the controller, the four factory blocks, the Motivator, five blanks and five coins. No Speed Gears anywhere. Coin tooltips show values 1, 2, 4, 8, 16.
- [ ] Place the controller: ghost blocks show the five missing parts behind and above it. Bottom row from the front: controller, Frame, Blank Hatch. Top row: Frame, Press, Power Port.
- [ ] Right-clicking an incomplete controller says how many blocks are missing and does not open the screen.
- [ ] Place the last part: within a second the blocks vanish and the Cascade Mill model appears: three belts stepping down, press over the middle belt, machinery under the belts, glass on both sides and in the roof, tray in front, screen on the front block.
- [ ] Blue socket on the lower back block, yellow socket on the upper back block.
- [ ] Break any part: the slice turns back into plain blocks and the ghost returns. The controller drops its blanks and coins when broken.
- [ ] All four facings look right (front always toward you when placed).

**Pressing**
- [ ] Put blanks in the lane's blank slot and feed RF into the Power Port (Mekanism cable). A press starts: belts run, the press hammers, blanks ride down from the back and turn into coins of the same tier after the press.
- [ ] Change the blank tier: the items on the belt and in the tray match the tier being pressed.
- [ ] The finished coin appears in the tray slot and as a pile in the tray on the model. Coins can only be taken by hand in the screen.
- [ ] A hopper or pipe on the Blank Hatch inserts blanks. Nothing can pull coins or blanks out of any block of the factory.
- [ ] Tray full (64): the lane turns orange and holds at 100% until coins are taken.
- [ ] Log out and back in, and restart the world: the press carries on and catches up with real time.

**Joining slices**
- [ ] Build a second slice directly beside the first, facing the same way: the wall between them disappears, a slim rib and glowing couplings appear, the tray and roof run through, and a podium screen appears centred in front. Glass stays only on the two outer ends.
- [ ] Add slices up to 10: the podium stays centred. The 11th controller is refused with the limit message.
- [ ] Right-click any controller of the row: the same screen opens with one lane per slice, in the same left-to-right order as the slices seen from the front.
- [ ] Each slice starts and finishes its own presses at its own time.
- [ ] RF is shared: one cable on one Power Port fills the whole machine. Add cables to more Power Ports: the "+N RF/t from N cables" line rises.
- [ ] A slice placed beside a row but facing another way, or owned by another player, does not join.
- [ ] Break one slice in the middle of a row: the row splits into two machines, each with its own screen position.

**Motivators**
- [ ] Place a Motivator on top of a slice (three top cells). On a complete slice it becomes the pulsing half-height pylon; elsewhere it stays a plain small block.
- [ ] 1, 2, 3 Motivators cut that slice's time by 15%, 30%, 50% (lane tooltip and time left), and the pulse gets faster.
- [ ] Neighbouring Motivators link with a base conduit and a beam between cores, along a slice and across joined slices.

**Screen (Floor Plan)**
- [ ] One lane per slice: number, blank slot (blue), a bar filling downward, tray slot (orange), three Motivator pips. No coins move along the bars.
- [ ] A lane with no blank or not enough RF is framed red; a full tray is framed orange. Header reads WORKING, ATTENTION or SWITCHED OFF.
- [ ] Hovering a lane shows slice number, coin and time left or what it needs, and its Motivators.
- [ ] Shift-clicking blanks from the inventory fills the lanes from the left.
- [ ] Power switch stops and restarts the whole machine; while off no time is counted and the model stops and its screen lines turn red.
- [ ] With 10 slices nothing overlaps; the screen fits at GUI scale 3 and 4.
- [ ] Add or remove a slice while the screen is open: it closes, and reopening shows the new layout.

## Coin loot

- [ ] `/loot give @s loot minecraft:chests/simple_dungeon` run many times sometimes gives Copper (1 to 2) and Gold Shatter Coins; the same for abandoned_mineshaft and the three stronghold tables.
- [ ] `minecraft:chests/end_city_treasure` and `minecraft:chests/ancient_city` occasionally give a Diamond Shatter Coin.
- [ ] No table ever gives a Netherite or Illyrium Shatter Coin.

## Scoring and coin stacks

- [ ] Shatter Coins stack to 12 everywhere; a factory tray stops at 12 and shows as full.
- [ ] `/bsp score top` lists players with points, totem count and best tier. One Tier I totem is 1 point; raising it to Tier II makes it 2, Tier III 4, Tier IV 7, Tier V 10.
- [ ] A carried totem counts for the carrier; placing it keeps the score; a stolen totem moves its points to the thief within a second or two.
- [ ] A totem in an unloaded chunk, and one whose owner is offline, still count.
- [ ] The guide book's "Scores and the Leaderboard" entry matches the numbers in the config.

## Score Screen

- [ ] The Score Screen is in the BSP creative tab. One panel placed on its own shows the leaderboard title and rows on its front face, readable, the right way round, in all four facings.
- [ ] Panels placed beside and above it (same facing) join into one display: try 2 x 1, 5 x 3 and 8 x 6. A ninth column or seventh row starts a separate screen. Breaking a panel re-splits the screen sensibly.
- [ ] An L-shaped or ragged group shows a screen over the largest full rectangle from its bottom-left corner.
- [ ] As an admin, right-click any panel: the settings open. A non-admin gets nothing.
- [ ] Each setting changes the screen in the world at once: Scoreboard or Scoring rules; Ranked list, Podium, Spotlight; Pixel, Clean, Bold; text size 60% to 160%; scroll speed 0% to 100%; the title text.
- [ ] Ranked list: the top three are gold; with more players than rows it scrolls and loops. Podium: top three on bars, the rest on a ticker. Spotlight: one player at a time.
- [ ] Scoring rules: five tier lines with their points and three notes, matching `scoring.tierPoints`.
- [ ] The screen changes within a second or two when a totem is placed, stolen or raised a tier.
- [ ] Settings survive a restart, and the text stays bright at night.
- [ ] Nothing behind or beside the screen disappears when looking past it.

## Coin Vault

- [ ] The Coin Vault is in the BSP creative tab, faces the player when placed in all four directions, and needs an iron pickaxe or better for its owner.
- [ ] The owner's right-click opens the tabbed screen. Only Shatter Coins go into the 27 slots (shift-click works both ways); other items are refused. Hoppers and pipes cannot move coins in or out.
- [ ] A second vault placed touching the first joins it: the Storage tab shows "VAULT BLOCK 1 OF 2" with arrows. Build 3 x 3 x 3; a block that would make it 4 long starts a separate vault. Another player's vault next to it never joins.
- [ ] Access tab: type an online player's name and Add. That player can now open the vault and move coins but cannot change Access or Security. The x removes them and closes their screen. An offline name, a duplicate and a ninth name each show a red message.
- [ ] Security tab: lock upgrades cost 4 Gold, then 4 Diamond, then 4 Netherite coins and raise the pick time from 2:00 to 3:00, 4:00, 5:00. The Alarm costs 4 Gold coins. Prices show "Free" in creative. Upgrades apply to every block of a joined vault.
- [ ] A player without access gets the LOCKED view, never the contents. "Pick the lock" starts a countdown on the screen and above the hotbar; it carries on with the screen closed.
- [ ] Walking more than 4 blocks away, dying or logging out fails the pick. A second thief is told someone is already picking.
- [ ] Success: the thief receives about 25% of the coins, a random mix. With 3 or fewer Illyrium coins in the vault none are taken; with 4 or more they can be.
- [ ] With the Alarm fitted, the owner and everyone with access get a red warning with the coordinates when picking starts. The owner is told when coins are taken either way.
- [ ] Interest: with coins stored, the Storage tab's interest line rises over time (for a quick test set `vault.interest` rates very high). The bar fills toward the cap and turns red when full. Redeem gives XP levels and ingots and only works for the owner.
- [ ] Interest counts all of the owner's vaults together, and Illyrium Ingots only build up while a Netherite or Illyrium coin is stored.
- [ ] The owner breaking a vault block drops its coins. Anyone else takes 30 seconds with any tool, gets the vault block but no coins; the owner is told, and receives the coins on next opening any vault of theirs.
- [ ] Explosions and pistons do not move or destroy a vault. Contents, access and upgrades survive a restart.
- [ ] A 28th vault block cannot be placed: a red message shows and the item stays in the hand. Breaking one allows another.
- [ ] The owner breaking an upgraded vault gets an item whose tooltip shows the lock level and alarm; placed again it has them. Placed next to an existing vault, the whole vault takes the higher levels. A vault block broken by someone else drops with no upgrades.
- [ ] Joined look: two vault blocks side by side become one body with a wall of deposit drawers (four per block on the door side) and blinking keyhole lights. Try 2 x 1 x 1, 3 x 3 x 1, 3 x 3 x 3 and a tower 1 x 3 x 1, with the first block facing each of the four directions: the drawers are always on the side the first block faced.
- [ ] An L shape of three blocks shows a two-block vault plus one single safe; all three still share storage pages. Breaking a block of a joined vault re-forms the rest at once, and a lone block turns back into the Classic Safe.
- [ ] The joined vault is lit like its surroundings (not black), is visible from every side with no gaps, does not flicker, and nothing nearby disappears when looking past it. It survives a restart.

## Admin Rack and admin panel

- [ ] The Admin Rack is in the BSP creative tab, faces the player when placed, cannot be mined in survival and can be removed in creative.
- [ ] With `admin.admins` empty, an operator's right-click (or `/bsp admin`) opens the panel; a non-operator gets a red message and the command is not available to them.
- [ ] A name in `admin.moderators` (not an operator) opens the panel with a READ ONLY tag: every action button is grey and nothing happens when clicked.
- [ ] With names in `admin.admins`, only those players have full control, even if others are operators.
- [ ] The list shows every player who was granted a totem, owns one, has a vault or is online, ordered by score, offline names dimmer; it scrolls with the mouse wheel past 14 names.
- [ ] Selecting a player shows each totem's tier and coordinates (placed) or "held" with the carrier's position, and the vault's coins by type, value and block count. Compare against the world.
- [ ] TP beside a totem and "Go to player" move the admin there, including across dimensions. "Go to player" is grey for offline players.
- [ ] "Reset totems" needs a second click, then puts every totem of that player (placed and carried) back to Tier I with no upgrades; the score updates after Refresh.
- [ ] Season tab: "End season" needs a second click. After it: no totem blocks, carried totems or dropped totems remain; every online player has exactly one fresh Tier I totem; the chat announces the winner; the season number goes up and the day returns to 1.
- [ ] A player who was offline at the season end gets one fresh totem, with a message, when they log in, and only once.
- [ ] "Reward holders" gives each holder one Gold Shatter Coin per totem held (change `season.holderRewardItem` to test another item); an offline holder gets theirs at next login.
- [ ] Coin Vaults, coins and factories are unchanged by a season end.
- [ ] "Season prizes" (admins only) opens three rows of ten slots labelled 1ST, 2ND, 3RD. Items placed there are still there after closing, reopening and a restart.
- [ ] End a season with three or more scoring players: first, second and third each receive exactly their row (an offline one at next login, with a message), and the rows are empty afterwards. With only one scoring player, the 2ND and 3RD rows stay filled.
- [ ] "Full reset" is grey until RESET is typed in the box beside it, then needs a second click. After it: everything End season does, plus every Coin Vault is empty and interest shows zero. Switching tabs clears the typed word.
- [ ] A moderator cannot open Season prizes or use Full reset.
- [ ] Full reset also removes every Shatter Coin from online players' inventories, cursor and ender chests, from every Coin Vault and from factory coin trays. A player who was offline loses theirs at next login. Coin blanks and other items are untouched. (Coins in ordinary chests are expected to remain.)
- [ ] A moderator can open Season prizes from the Season tab: it shows READ ONLY and no item can be taken out or put in, including by shift-click.
- [ ] Score Screen settings have a third "Prizes" option. The screen then shows "SEASON n PRIZES" and three rows (1ST, 2ND, 3RD) with each prize item as a flat icon and its count; an empty row says "Not set yet". Check on a small (2 x 1) and a large (8 x 6) screen, in all four facings, that icons are the right way up, not mirrored, bright at night, and do not poke out of or sink into the screen.
- [ ] Changing a prize in the admin panel updates every Prizes screen within a second, and ending a season moves the title to the next season number.

## Step 5: recipes, guide and JEI for the new blocks

- [ ] The Coin Vault and Score Screen (gives 2) can be crafted in survival with the recipes JEI shows. The Admin Rack has no recipe.
- [ ] JEI shows an information page for the Coin Vault, Score Screen and Admin Rack.
- [ ] The guide book has "The Coin Vault" under Shatter Coins with five pages, and "Scores and the Leaderboard" now has the Score Screen recipe and a "Seasons and Prizes" page. Recipes on the pages draw correctly.
- [ ] The Admin Rack's lamps blink in the world and on the item, violet with a few turquoise, and stay bright at night.

## Holder reward and vault advancement

- [ ] "Prizes and rewards" shows four rows: 1ST, 2ND, 3RD and HOLD. Items put in HOLD stay there after a payout.
- [ ] "Reward holders now" (second click to confirm) gives every totem holder one copy of the HOLD row for each totem they hold (two totems, two copies); a player with no totem gets nothing; an offline holder gets theirs at next login. With HOLD empty it says so and pays nothing.
- [ ] Typing a number of hours in the box on the Season tab and pressing Set (or Enter) sets the automatic holder reward; only digits are accepted; 0 or empty turns it off; the "next" time counts down after Refresh. Set 1 hour and confirm a payout happens by itself (within a minute of the hour), and that the setting survives a restart.
- [ ] A Score Screen set to Prizes shows a fourth HOLD row only while the HOLD row has items.
- [ ] Crafting a Coin Vault grants the "Safe Keeping" advancement. Ending a season grants no advancement.
- [ ] The Mods screen's link for BSP-Core opens the CurseForge mod page.

# Anti Totem Block and Decoy Totems

## Anti Totem Block

- [ ] In the BSP creative tab. A non-admin cannot place it (red message, item stays), cannot open it, and cannot break it even in creative. An admin in creative can remove it. Pistons and TNT do nothing to it.
- [ ] Placed, it shows a cage with a cube turning inside, glowing in the zone colour.
- [ ] Admin right-click opens the settings. Rules tab: two totem rules, then Machines and Other blocks listing every BSP block by name; it scrolls; each line toggles between BLOCKED and allowed; "block all / allow all" sets a whole group. A fresh block has totems and machines blocked.
- [ ] Zone tab: the -10, -1, +1, +10 buttons change each of the six distances between 0 and 256; the map shows the zone from above with north up and updates; the summary line at the bottom shows the size.
- [ ] Holding an Anti Totem Block in the main hand, an admin sees the outline of each zone, matching the distances exactly, in the chosen colour; two zones with different colours can be told apart. With anything else in hand, or for a non-admin, there is no outline.
- [ ] Inside the zone a non-admin cannot place a Shatter Totem or any blocked BSP block: red message above the hotbar, item kept, no ghost block. One block outside the zone it works. Allowed blocks can be placed inside. Admins can place anything.
- [ ] A machine placed before the zone was set up keeps working.
- [ ] Dropping a totem inside the zone returns it to the inventory with a message (when "dropping" is blocked).
- [ ] Walking through the zone with a totem is fine. Killed inside the zone (by a player and by other causes), the player gets a gold message and has the totem again after respawning; nothing is placed or dropped at the body.
- [ ] Logging out inside the zone with a totem: the totem is placed just outside the nearest side of the zone, on the surface.
- [ ] A totem dropped just outside that slides or is thrown in places itself outside the zone when its timer runs out.
- [ ] Settings and zones survive a restart, and still apply when the Anti Totem Block's own chunk is not loaded (test with a 200-block zone, standing far from the block).
- [ ] With BSP Region Guard installed: make a region with `totem-place` set to deny and no Anti Totem block near. Placing a totem inside it as a player is refused with BSP-Core's own "cannot be placed here" message and the totem stays in hand; dropping one inside a `totem-drop` deny region gives it back with the "cannot be dropped here" message; outside the region both work. Without Region Guard nothing changes.
- [ ] The Rules tab lists a "Teleports (the pack's teleport mod)" group under Totems with three rules, all "allowed" on a new block; switch them to BLOCKED and back; they save with the zone. (What they do is the teleport mod's to test.)

## Decoy Totems

- [ ] The Decoy Totem, Decoy Power Base, Magnet Core and ten socket parts are in the creative tab, have recipes in JEI, and each part's tooltip says what it does.
- [ ] A decoy placed on a Decoy Power Base with a cable on the base's side or bottom becomes ACTIVE; the base's buffer drains at 100 RF per tick. With no base, or no power, its screen says so.
- [ ] As the owner: an active decoy shows the open cage with a blue cube turning inside, and a faint see-through Shatter Totem around it facing the way it was placed. Unpowered it shows the dark cage only.
- [ ] As another player (a second account): an active decoy looks exactly like a real Tier I Shatter Totem placed beside it: same model, colour, outline and collision. Unpowered or broken, it shows the bare cage. (Known tell: the F3 screen and mods that name the block you look at.)
- [ ] The other player's right-click on an active decoy opens a totem-style panel with the owner's name and a STEAL button. Compare it with a real totem's panel and report what differs.
- [ ] Pressing STEAL: the thief gets a red "That was a decoy!" message, sparks and a clang; the owner gets a gold message with the coordinates. With no casing the decoy is now BROKEN, shows the collapsed cage to everyone and can be mined by anyone.
- [ ] Each trap charge works and is used up: Blast (hurts, no blocks broken), Hex (Slowness, Weakness, Glowing), Poison, Fatigue (Mining Fatigue), Warp (thrown up to 30 blocks away, standing on the surface, never in a block). With the Trap Amplifier and a second charge, both go off.
- [ ] With one Reinforced Casing the decoy survives the first attempt and breaks on the second; with two, on the third. The screen's "Attempts left" counts down.
- [ ] Repair costs 2 Magnatite Ingots, only shows when broken, and returns the decoy to ACTIVE if it has power.
- [ ] Sockets: Range Coil II is refused until Coil I is fitted, and so on along each branch; a part cannot be taken out while a later one on its branch is fitted; charges can always be taken out. Shift-click moves parts in and out. Breaking the decoy drops its parts.
- [ ] Compass: a second player tracking rivals who walks within the decoy's range sees the needle swing to the decoy; outside the range, or with the decoy unpowered or broken, it points at the real totem. The owner's compass ignores their own decoys. Range grows 24, 40, 64, 96 with coils.
- [ ] A sixth decoy cannot be placed. A working decoy cannot be mined by another player; the owner can mine it.
- [ ] Admin panel, Settings tab: the four decoy ranges change with the -8, -1, +1, +8 buttons, survive a restart, and within a few seconds apply to decoys already placed. A moderator sees them but cannot change them.
- [ ] An Anti Totem zone with machines blocked refuses a Decoy Totem.

# Wave Plasma network

## Wave Plasma chain (replaces the Totem Generator)

- [ ] The totem tree's plasma path now starts with Output (Tier I ring, 6 levels), then Anchor, then Survey. Output's detail line reads "Gives off 100 mB/t of Wave Plasma" and rises per level (150, 200, 300, 400, 500, 600).
- [ ] Plasma Extractor directly under a placed, owned totem: an extractor with portholes showing moving ion-blue plasma. A second extractor under the first stacks. Wrong order (extractor above the totem, or a gap) does nothing.
- [ ] Plasma Interface touching an extractor's side: cables plug into it. Place 13 touching interface blocks: the 13th shows a lit seam and is not part of the group. Touch a second, separate interface to an extractor the first already serves: its seam lights.
- [ ] Cables join to each other, to interfaces, to projectors and to a repeater's two ends (not its sides). Breaking a cable updates the neighbours' arms.
- [ ] Projector on a cable run from the interface: right-click opens POWERS / CHUNKS / STATUS. POWERS lists Fortify, Healing Aura, Alarm, Ward, Sanctuary, Overclock, Anchor with the totem's level under OFFERED; switching one to RECEIVING shows the same level under ARRIVES; a third switch is refused until a Channel Expander is fitted (right-click the projector holding one; sneak + right-click empty-handed takes it out).
- [ ] STATUS: PROJECTING with the plasma bar full at 100 of 100 mB/t from a single Tier I totem with one extractor. With two extractors under the totem and the interface touching only one: LOW PRESSURE at 50 mB/t. Touching both: back to 100.
- [ ] Repeater in the run: the plasma arriving drops to 90 mB/t and STATUS reads LOW PRESSURE; raising Output to level 1 (150 mB/t) cures it. With one power received it arrives at full level; with two, each arrives one level lower; a level-1 power behind one repeater shows 0 and a tooltip explaining why.
- [ ] A cable run longer than the cable's reach (16 Tetrium cables) is not fed: NO SIGNAL. A repeater in the middle starts a fresh run and it is fed again.
- [ ] The projector lights up with shards circling only while projecting. Fortify and Healing Aura now draw cubes (edges), not spheres; so does the totem. Each power works at the projector as at the totem, within the cube: Fortify slows non-owner mining and resists explosions; Healing heals the owner; Alarm makes intruders glow and tells the owner; Ward weakens; Sanctuary stops spawns; Overclock speeds machines.
- [ ] Two projectors on one interface each pick their own powers. Breaking a cable, picking up the totem, or breaking the extractor stops the aura within a few seconds. A stolen totem keeps the chain working for the thief.
- [ ] Another player right-clicking the projector sees the screen but the RECEIVE switches are dead and a note says only the owner can change it.
- [ ] Settings (received powers, expander) and the extractor's tank survive a restart. Nothing in the chain accepts RF or other mods' fluid pipes.

## Wrong-block marker and projector status

- [ ] Build a Magnetic Centrifuge with a Factory Power Port in place of the Centrifuge Power Port: the wrong block gets a pulsing red box with a small Centrifuge Power Port floating above it, and right-clicking the controller prints a red chat line naming both blocks and the position. Swapping in the right block forms the machine within a second.
- [ ] The same marker appears on the Illyrium Crucible, Illyrium Refinery and Shatter Coin Factory when a wrong block is in a part's place.
- [ ] A Projector on an interface's cable but short of plasma: its seams glow amber and STATUS says LOW PRESSURE. With enough plasma it turns turquoise, the shards appear, and Fortify or Healing Aura draw their cubes around it.
- [ ] A projector with no interface feeding it stays dark and STATUS says NO SIGNAL.

## Cable pressure (2026-10-07, evening)

Totem -> extractor -> interface -> cables -> Projector Base -> projector, all in one run.

- Right-click the interface and watch the cable labels: every cable on the run reads 100 mB/t (the extractor's share), whether the base is empty, filling or full. A full base no longer drops the cables to the 20 mB/t the projector burns.
- Break a cable: the labels drop to 0 and the base drains over time as before.
- Two bases on one interface: each run reads 50 mB/t. A repeater on a run takes a tenth off (90 mB/t).
- Stack a battery with little charge under the extractor instead of a totem and let it run dry: the cables read what actually got through, then 0.
- Projector STATUS tab: "Projecting" with the pressure bar at 100 / 100 once the base is full. The base's tank fills to 5000 mB and holds there.

## Projector Base tank look (2026-10-07, late)

- Feed a base and stand at the window: the band shows bright, near-solid blue plasma up to the level the tank holds, with a slightly brighter surface line. The base's own floor, ceiling and corner posts no longer paint grey over it.
- Empty base: the band is a dark cavity behind clear glass, not a grey box. No flicker on the plates above and below the glass.
- Cut the cable: the level sinks over a few seconds and the cavity goes dark.
- The Plasma Interface's little extractor tube still has its top and bottom glass.

## Plasma Valve and fair sharing (2026-10-08)

Setup from the owner's screenshot: one totem, one extractor, one interface, two runs; run A has a Battery Charger (with a battery charging) and a Projector Base + projector, run B has a base + projector.

- Fair share, no valves: open the interface. Each run reads half the supply (50 mB/t from a plain totem). Run B's base fills and its projector runs; the charger no longer takes everything. Remove the charger's battery: run A needs less, run B's figure rises.
- Place a Plasma Valve in a run (it joins cables at its two ends; the wrench turns its axis, sneak for the other way). Right-click: the dial, the typed box, the nudge buttons and MAX / SHUT all set the limit, and the hand wheel on the block turns with it (one and a half turns from shut to full). The needle on the side gauge follows.
- Set the valve to 20 mB/t: cables after it read 20, the valve's outlet window holds a sliver of plasma, the inlet window holds what the run is offered, and the other run's figure rises by what this run gave up.
- Lever on the valve, flipped on: the lamp goes red, the screen says SHUT BY REDSTONE, cables beyond read 0 and the base beyond drains. Flip it off: back to normal. A redstone wire or torch next to it does the same. Switch REDSTONE: SHUTS IT to REDSTONE: IGNORED on the screen: the lever no longer matters.
- Limit 0 shuts it the same way (screen says SHUT, interface view labels it "shut").
- A repeater after a valve still costs its tenth; the valve itself costs nothing and powers arrive at full level. A valve counts as one cable for reach.
- Access: a player without Machines access on the totem gets the red "machines" message instead of the screen. Admins always may.
- The valve appears in the interface's 3D view with its passing figure, or "shut".
- Totem removed with stock in the extractor: runs keep receiving from the extractor for a while (at most a projector's need per tick), then stop.

## Jade lines on plasma blocks (2026-10-08)

- Look at a Plasma Extractor under a totem: "Drawing 100 mB/t from the totem" (split by the stack; an extractor with no totem reads "No totem to draw from").
- Projector Base: "Wave Plasma: 4600 / 5000 mB", grey when empty.
- Plasma Valve: "Letting through up to 600 mB/t", or red "Shut (limit 600 mB/t)" when a lever or limit 0 shuts it.
- Cables keep their flow line; everything else still shows only name and RF.

## Cable figures add up (2026-10-08, later)

- Interface view with several runs: the cables leaving the interface add up to the extractors' supply (allowing for rounding down). Before, a run with a valve showed what it was offered rather than what passed, and a run with a repeater showed the figure after the repeater's loss on every cable.
- A run with a repeater: cables before the repeater read a tenth more than cables after it. The gap between the supply and "Delivered" is what the repeaters cost.
- A run with a valve set low: cables on both sides of the valve read the limited figure; only the valve's inlet window and its screen ("Offered X, passing Y") show what the run could have had.

## Joined Plasma Interfaces (2026-10-08)

- Place one interface: a dark cube with a rimmed, recessed panel on every face, bolts at the rim corners, vent slots, and a grey cross on each panel. The frame strips run round all twelve edges.
- Place a second touching it: the faces between them vanish, the frame now runs round the outside of the pair only, and the crosses line up into one grid. Try an L, a row of four and a 2x2x2 cube; inner corners of an L get a frame strip, flat joins do not.
- Feed the group from an extractor: every cross turns blue. Remove the totem: they go grey after a second.
- A thirteenth block, or one touching an extractor another group holds: its crosses pulse red (the old orange seam is gone). The rest of the group stays blue.
- A cable touching any outer face gets a nozzle with a lit window on that face; a face touching an extractor gets the tube; faces with nothing stay plain panels. Repeaters and valves touching an interface along their axis also get a nozzle.
- The item in hand and in JEI shows the single block with turquoise crosses.
- Wording: everything that said "drum" now says "extractor" (interface screen header, legend, guide book, JEI).

## Interface labels and the emitter screen (2026-10-08)

- Interface view: a straight or bent run of cables carrying the same figure shows one label, on the cable nearest its middle. Where the figure changes (after a valve or a repeater) the two runs get their own labels side by side. Repeaters, valves, extractors and bases keep their own labels.
- Wave Emitter: right-click at the sky or open ground (no block within four blocks) to open its screen. Drop a Power Cell in the slot (shift-click works), press ON. The right side shows the cell's name, plasma bar, time left at 20 mB/t (m:ss or h:mm:ss), and each stamped power with its level. Take the cell out and the emitter switches off. Right-clicking at a nearby block still toggles it, and sneaking there still takes the cell out.
- The emitter cannot be moved in the inventory while its screen is open.

## Interface screen: cloak line, zoom and pan (2026-10-08)

- Totem with Output maxed and Cloaking on: the header reads "550 mB/t" with "from the extractors" under it and a grey line "The totem makes 600; Cloaking takes 50". Switch Cloaking off: 600 and the line goes.
- Scroll over the view to zoom (25% to 800%, shown next to the button), right-drag or shift-drag to pan, left-drag still turns. RESET VIEW under the view puts everything back.
- The right column fits inside the box: the help text wraps to the column and the legend sits below it. Nothing runs past the edge at any window size.

## Output, caps and throughput (2026-10-08)

- Totem panel, TOTEM tab: under "This totem is yours" a blue line "Wave Plasma: 100 mB/t (Output 0 of 10)". Buy Output levels: 200, 350, 500, 750, 1,000, 1,500, 2,000, 3,000, 4,500, 6,000. The tree shows ten levels on the Output node.
- A 6,000 mB/t totem on one extractor and one interface with a single run reads 1,000 mB/t on that run (the face cap) and the interface screen shows the rest spare. Add more faces with cables: each run gets up to 1,000.
- A run of Tetrium cables reads at most 250 mB/t, Magnatite 500, Illyrium or Charged Illyrium 1,000. One Tetrium cable in an Illyrium run holds the whole run to 250.
- The valve's dial tops out at 1,000.
- Your test world's `bsp_core-server.toml` has the new Output list and valve max already; a fresh world gets them by default.

## Coloured cables and cable ends (2026-10-08)

- Craft eight Illyrium cables round a blue dye: eight Blue Illyrium Plasma Cables. Dye them red: red ones. JEI shows one dye recipe per colour (48 in all); tab and JEI list all 48.
- A blue run next to a red run: no arms between them, and the interface feeds only the run it touches. Plain next to blue: no join. Blue to a base, charger, valve, repeater or interface: joins.
- Hold the wrench and look at a cable: a box above the crosshair reads "West end: Normal" with the hint line; on the core it reads "Cable core". Right-click an end: Output (copper collar, arrow out), again: Input (arrow in), again: Off (plate, arm gone), again: Normal. Sneak + right-click: Normal. Where a red cable meets a blue end the first click reads "Linked across colours" (copper and white collar) and the two join.
- Output and Input do what they say: an Output end at the base lets plasma reach the base; set that end to Input and the base starves. An Off end is a wall.
- Sneak + right-click a cable's core with the wrench: it drops as an item that says it keeps its ends; place it and the ends are back.
- Jade on a set cable lists its ends. The interface view draws coloured cables in their colour.

## Face cap over branching runs; wrench readout (2026-10-08)

- One cable out of an interface face that later splits to two bases: the first cable reads 1,000 mB/t at most and each branch 500 (with a 6,000 totem). Put a second cable on another face and that run gets its own 1,000.
- A Tetrium trunk feeding two Illyrium branches: the trunk reads 250 and the branches 125 each.
- The wrench readout is a single short line, a little above the crosshair: "West end: Output", "Core: sneak-click picks it up", "Port: Input".

# Batteries, charger, cells and emitter

## Batteries, charger, cells, emitter

- [ ] Magnetic Centrifuge: a Resonance Crystal in the input slot and Magnatite Nuggets in the upgrade slot make a Charged Resonance Crystal (30 s, 20 s with six layers). JEI shows the job.
- [ ] Battery Charger on a cable from an interface: its screen reads FILLING once a battery is in the slot, the tank bar moves, the battery's bar fills. The STAMP switches list the interface's powers; a Tier I battery allows none, II two, III three, IV four. Stamped levels follow the totem's level while the battery sits in a fed charger.
- [ ] A charged Tier II battery placed on a Plasma Extractor (lying on its side) feeds the interface at 100 mB/t with only its stamped powers; a projector on that interface lists only those; the battery item shows its bar draining and keeps its contents when mined.
- [ ] Power Cells take Carried powers only (the charger's list changes to Damage, Resistance, Mining Speed, ...). The Wave Emitter: right-click with a cell in the other hand fits it; in the offhand, right-click switches it on; it gives the cell's powers (test Mining Speed and Swiftness), draws 20 mB/t, switches itself off when the cell is empty; sneak + right-click takes the cell out. It does nothing in the main hand.
- [ ] Only the totem's owner (or a friend with Machines) can open a fed charger; others get a red message.

## Battery Charger facing (2026-10-08)

- Place a charger: its open front faces you, the back (solid wall with the port) faces away. The wrench turns it a quarter at a time; sneak turns it back.
- Cables only join the back. A cable at the front or sides does not connect visually and the interface does not feed the charger through it. Move the cable behind it and it does.
- Unfed: the cradle shows no plasma. Fed: the two pads above and below the slot and the port window on the back light up with plasma; cut the cable and they go dark after the signal lapses.
- The outline and collision follow the facing.

## Battery Charger automation (2026-10-08)

- A hopper on top of a fed charger holding an empty Tier I battery: the battery drops into the cradle. A hopper under the charger (or a pipe on any side but the back) takes nothing until the battery is full, then pulls it out. A second empty battery waits in the top hopper until the cradle is empty again.
- A hopper against the back (the cable side) neither inserts nor extracts. Stones and other items never go in.
- Mekanism transporters, Pipez, AE2 export and import buses and Create funnels behave the same way. Stamping powers still needs the screen.

## Plasma api (`BspPlasma`, BSP-Weapons request WP-R7)
Nothing to see in BSP-Core itself. The GameTests `plasma_api_*` cover the calls; the rest is checked with a BSP-Weapons that uses them.
- [ ] Charge a Power Cell, use it in the Wave Emitter, and charge it again in the Battery Charger: all as before.
- [ ] With such a BSP-Weapons: a job takes its plasma out of the cell, the cell stays where it is, and its tooltip and bar show the new amount at once.
- [ ] A cell carrying a power still has it after its last plasma is taken, and the Wave Emitter gives that power again once the cell is charged.
- [ ] A Power Cell from a raid kit gives no plasma.

# Plasma Tank

## Plasma Injector (2026-10-10)

- [ ] The Plasma Injector is craftable (Slag Brick, Charged Resonance Crystal, Tetrium Plasma Cable, Illyrium Processor, Tetrium Plate, Copper Tetrium Coil) and in the creative tab; JEI shows the recipe; its tooltip names the curve (x3.0 at 500 mB/t).
- [ ] Placing it against a block attaches it to that block: the plate end touches the block, the socket end points away, in all six directions. Jade on it says "No plasma arriving".
- [ ] The look: the nozzle and the four feed tubes touch the machine with no gap in all six facings (they sink a little into its face); the glass barrel, gauge marks, guide rails, plunger ring, bolted cap and port read from a few blocks away. Idle: dark, nothing moves.
- [ ] Fed: plasma stands in the barrel as high as the rate (a sliver at 50 mB/t, full at 500) and breathes; a slug of plasma runs down each tube into the machine, faster with more plasma; the nozzle tip, the lamp on the cap and the port light. Cut the cable: all of it goes dark within two seconds. Check the fill and the slugs run toward the machine in every facing, including on a factory slice (facing down).
- [ ] Only a cable on the port face (the end away from the machine) connects to it, its arm reaching into the port ring; cables on the sides stay unconnected and feed nothing. The ring stands proud of the cap with a dark throat that fills with plasma while fed. A cable into the port from an interface feeds it; the interface's flow view lists it like a base with the mB/t. Jade: "Injecting 100 mB/t: x1.3 speed" with a base totem.
- [ ] Against a Tetrium Crucible fed 100 mB/t an ore takes about 11 s instead of 15; with Output 3 (500 mB/t) about 5 s. Jade on the crucible shows the plasma line. Cutting the cable brings it back to 15 s within two seconds. The Combination Forge, Illyrium Crucible (against any casing or pylon), Refinery and Centrifuge behave the same; the factor stacks with an RF upgrade and with Overclock.
- [ ] Two injectors on one machine add their rates (two at 250 = 500 = x3); an injector pointing at a different block does nothing for this one.
- [ ] Factory: an injector in a Motivator cell (socket up, cable from above or the side) speeds that slice only. The screen's PLASMA gauge lights one cell per 100 mB/t over the machine; the lane tooltip shows "Plasma: 500 mB/t (x3.0 press speed)"; the remaining time on that lane drops; other lanes are unchanged. It stacks with that slice's Motivators (two Motivators + 500 mB/t: 8 h Copper coin in about 1 h 50 min).
- [ ] Other mods: against a vanilla furnace (game test `injector_speeds_a_furnace`) and, in the pack, a Mekanism or Thermal machine: it runs faster and uses its RF faster. With `plasma.injectorForeign = false` or the block in `plasma.injectorBlacklist` nothing happens. A real-time machine (another factory-like block) is not sped up.
- [ ] Game tests `injector_speeds_a_furnace`, `injector_speeds_the_tetrium_crucible`, `injector_boosts_a_factory_slice` pass in `./gradlew runGameTestServer`.
- Overclock (2026-10-10 rule): Overclock travels with the plasma. An injector fed from a totem with Overclock, at any distance along the cables, is stronger: with an injector giving 2x, Overclock I makes it 2.25x, II 2.5x, III 2.75x, IV 3x; Jade on the injector shows the factor with it. An injector fed from a tank, or from a totem without Overclock, gives the plain factor. Cut the cable: back to normal within two seconds. Overclock no longer appears in a projector's POWERS tab and has no radius (`overclockRadius` is gone from the config).

## Plasma Tank (2026-10-08)

- Craft: Tetrium Glass (8 glass round a nugget), Tank Casing (8 plates round a chassis), Tank Glass (8 tetrium glass round a plate), Tank Port (crystal top, tetrium cables sides, casing centre, plate bottom).
- Build a 3 x 3 x 3: casing on the edges, glass on the six face centres, swap one face for a port. The last block placed forms it: the ports' rings light turquoise, Jade says "Wave Plasma: 0 / 65,000,000 mB" on any block. Glass walls show no seams between blocks.
- Wrong builds do not form: a glass block on an edge, a block inside, a side of 2 or 13.
- Feed it: cable from an interface into a port. The level rises; a port on top pours a stream to the surface with a ripple; a side port shows a short spout while above the surface and nothing once under it. Right-click any block: the screen shows the tank, the plasma level, "Input in 100" on the port and the first cables.
- Drain it: a run from a port to a Projector Base with no interface on it. The port gives up to 1,000 mB/t; the base fills and the projector runs on plasma from the tank (with no powers offered). An In-and-out port that is being fed does not give out at the same time.
- Wrench on a port steps In and out, Input, Output (ring turquoise, blue, orange); the crosshair readout names it. An Output port ignores an interface's run; an Input port gives nothing.
- Break one glass block: rings go grey, Jade says "Not part of a tank"; place it back: formed again with the same plasma. Break two blocks and put both back: still kept (the plasma lasts until the last block of the old shell is gone). Rebuild one block smaller than a full tank: it holds what fits. Add a layer: it keeps what it had.
- Two tanks joined by a cable, one port Output, the other Input: plasma moves across at 1,000 mB/t.

## Tank building without the screen (2026-10-08)

- Place a Tank Casing, then right-click it with another casing in hand: the second block is placed and no screen opens. Same for Tank Glass and Tank Ports while the tank is unfinished.
- Jade on any unfinished tank block shows "Tank unfinished" in yellow. Once the last block forms the tank it shows the level line instead, and right-click opens the screen as before.
- Break one block of a formed tank: Jade on the rest says "Tank unfinished" again and right-click on them does nothing until the block is back.

## Tank formed look (2026-10-08)

- Place the last block of a 3 x 3 x 3: a band of turquoise light runs over the shell from that block for about a second. Every casing cube becomes glass with a thin dark rail along the tank's edge, a lit turquoise strip on the outer edge of each horizontal rail, and a lit 4-pixel node at each of the eight corners. A casing block placed on a face (not an edge) becomes plain glass. Ports do not change.
- The glass is one sheet: no seams between glass blocks and formed casing. The item in the inventory and a casing in the hand still look like the riveted cube.
- The four vertical edges have no lit strip while the tank is empty (only a stub above the bottom node). Feed plasma in: the uprights light up from the bottom as the level rises, and reach the top node when the tank is full.
- The plasma fills the hollow and half of each shell block: looking through the glass, the plasma is right behind it, not a full block in. The top port's stream and the side port's spout still start at the ports. The tank's screen shows the same wider body.
- Break one block: all the casing goes back to cubes at once, the strips and nodes go out, the rings go grey. Put it back: the sweep plays again and the formed look returns with the same plasma.
- Guide book, tank entry: the scene shows the formed look (glass body with outline) and the "Seeing it" page mentions it. JEI info text mentions it.
- Larger tanks (up to 12 a side): the sweep takes the same second to cross; rails and nodes line up along every edge with no gap or doubled rail at the corners.

## Extractor throughput and the tank's first plasma (2026-10-08)

- Totem at Output 10 (6,000 mB/t), one extractor, interface, one run of Illyrium cable into a Tank Port: the port reads 1,000 mB/t and Jade on the tank climbs by 20,000 mB every second (1,000 x 20). Before, it read 200 and climbed by 4,000.
- Six runs from six faces into six ports: each reads 1,000 and the tank climbs by 120,000 a second. Jade on the extractor still reads its draw (6,000 minus Cloaking).
- Take the totem off the extractor: the runs keep going for a couple of seconds, then stop (the reserve is 4,000 mB, as before).
- Capacity: a 3 x 3 x 3 reads 65,000,000 mB (26 blocks x 2,500,000); the test world's config file already has the new value.
- A cable placed against a Tank Port on any face that is not against the tank draws an arm into the port, like into a base.
- A tank that has just started filling shows a thin layer of plasma across the whole floor (about a tenth of a block) even when the figure is far below one per cent. The stream lands on it. The screen shows the same layer.

## Tanks carry the totem's powers (2026-10-15)

- Feed a tank from a totem with Overclock (say III) through an extractor, interface and cable. Open the tank screen: under In/Out, "Powers in the plasma:" lists "Overclock III, fed now" in turquoise (and Output at its level). Jade on any tank block adds "Carries Overclock III, Output II".
- Run a cable from an Output port to a Plasma Injector on a machine. The injector's gauge and the machine's speed show the Overclock scale, the same as when the injector is fed from the totem's interface directly.
- Break the totem (or its extractor). Within a few seconds the screen line turns gold: "Overclock III: 1,250,000 mB still carry it", falling as the port gives plasma out. The injector keeps its Overclock scale the whole time.
- Feed the tank plain plasma from a totem with no Overclock: the stored figure rises, the "still carry it" figure does not; the port still offers Overclock III until the counted plasma is gone (draining takes a share of both, so the figure falls with every mB out).
- When the figure reaches 0 the line goes, Jade drops "Carries", and the injector's Overclock scale returns to 1.0.
- Break and rebuild the tank one block smaller: what fits is kept, and so is its powers figure, capped at what fits.

## X-ray with ghost blocks (2026-10-08)

- BSP ores (Tetrium, Illyrium, Magnatite, their deepslate and End forms) show bright through the rock like vanilla ores: they are in `forge:ores` now.
- Hold a Wave Emitter with X-ray stamped (or `/bsp totem buff xray 3` on a held totem) and press X underground: the stone, dirt and other solid blocks within range turn to faint glass, fainter the further they are; ores show through them bright even in the dark; chests and other containers get a gold mark, spawners a red mark. Glass, leaves, torches, plants and water stay as they are.
- Walking, jumping and mining work as before: the ghosted blocks still have their shape. Jade names a ghosted block "Ghost Block" while X-ray is on.
- Move: blocks that leave the range go back to normal and new ones fade in as you go; the ring by the crosshair drains.
- Press X again, or let it run out: every block is back as it was, with no holes and no leftover ghosts. Log out and in during X-ray: the world is normal.
- Mine an ore or a ghosted block while on: the server breaks the real block and the drop is right.
- Near a cloaked base that hides from you: its fake terrain stays, X-ray does not reveal it.
- Levels: radius 4 / 6 / 8 / 10 / 12, strength 35 % to 75 % (the shells draw at half of that, so 17 % to 37 %; container marks at 8 % of it, a faint gold tint so the machine underneath can be read; spawner marks at the full figure), 25 to 45 s, recharge 120 to 80 s (`effects.xray*` config).

## Cloaking: generated land and hidden players (2026-10-08)

- As an operator run `/bsp cloak see off` first: operators normally see through every cloak. The reply confirms it; `/bsp cloak see` shows the state and `/bsp cloak see on` puts it back. The choice survives relogging.
- Totem with Cloaking (`/bsp totem buff cloaking 2` on a placed totem) and a base built around it. Viewed from outside by a player not on the access list (or an operator after `see off`): the cube shows the land as the world generated it, not a copy of the base: ground, stone, water, trees, plants, ores, and in a cold biome snow on the ground and ice on the water, matching the surroundings; any village or other structure that stood there shows too. Caves are not made. The land matches the real ground outside the cube at the edges. Making it takes a little longer now (one chunk a tick, up to a few seconds) and may give a short stutter. The owner, operators and friends with Machines access see the base.
- The snapshot is made over a couple of seconds (one chunk a tick) without a server stall; until it is ready the old snapshot, or nothing, shows. `/bsp totem recloak` makes it again. A snapshot made by an older build (a copy of the base, or the bare land without snow, ice and trees) is thrown away and made again by itself the first time the totem ticks; `/bsp totem recloak` forces it.
- Stand outside the green aura grid: inside it everything is always shown. The totem itself is hidden too, with its orbs and aura grid. After `/bsp cloak see on`, walking in, or the cloak ending, every machine and the tank come back whole (size, plasma, work in progress), because the server resends the chunks; it takes up to two seconds.
- The totem's panel keeps its owner throughout (open it as the owner after `see on`): the earlier "unclaimed" came from the client swapping the totem block itself.
- Walk into the cube as an outsider (or with `see off`): the base does not pop in. The fake land stays and the real blocks fade in over it as see-through shells that turn solid over `effects.cloakFadeSeconds` (7 by default; the test world's config file has it), then the real blocks take over, machines' moving parts, the tank's plasma and the players inside appearing at that moment. Walk back out: the fake land is back at once and the base fades out over it in `effects.cloakFadeOutSeconds` (3 by default); step out mid-fade-in or back in mid-fade-out and the fade carries on from where it is. Both react the tick you cross the cube's edge. Set either value to 0 for a sudden change.
- Break the totem while an outsider is looking at the cloak: within two seconds the outsider sees the real base. Remove the Cloaking upgrade: same.
- A player or mob standing inside the cube is invisible to an outsider: no model, no name tag; the owner and friends with Machines access are hidden like anyone else. During the fade in or out they are drawn see-through at the same strength as the blocks (armour and held items included); name tags appear only once the fade is over. Footsteps, sounds, arrows and the shadow blob under a player are not hidden. Walk in: everything appears.
- The Nether and the End work the same way with their own land.

# Chunk loading

## Chunk loading (Anchor, Survey, CHUNKS tab, projector screen)

- [ ] The totem tree shows a sixth path with Anchor (Tier II ring) and Survey (Tier III ring). Anchor has 3 levels, Survey 2; Survey opens once Anchor is level 2. The projector's POWERS tab lists Anchor as a seventh power.
- [ ] Buy Anchor 1 on a placed totem: a CHUNKS tab appears in the header (owner and admins only). It shows a terrain map, the totem's chunk framed in turquoise, LOADED 1 / 1, RANGE 3 x 3.
- [ ] Anchor 2: LOADED 1 / 3. Click two chunks next to the totem: they frame turquoise and the count rises. A fourth click says no chunks are left. Clicking the totem's own chunk says it is always loaded. Clicking a dark (out of range) chunk says it is out of range.
- [ ] Survey 1 and 2 widen the pickable square to 5 x 5 and 7 x 7. Anchor 3 gives 6 chunks.
- [ ] Walk far away (beyond view distance): a machine in a picked chunk keeps working; one in an unpicked chunk stops. `/forge chunkforce` or F3 are not needed: check the machine's progress on return.
- [ ] Restart the server: the picks are still shown and the chunks still load without anyone visiting.
- [ ] Pick the totem up and place it elsewhere: the same layout appears around the new position. Have another player steal it: all picks are gone except the totem's own chunk, and the thief can choose again.
- [ ] Projector: the CHUNKS tab explains how to get chunk loading there until Anchor is received.
- [ ] Receive Anchor on a fed projector: the CHUNKS tab shows a map centred on the projector. The projector's own chunk is picked automatically (if the totem has one left) and cannot be removed; any other chunk within range can be picked in any order while the totem has chunks left. With the totem's allowance already full the projector map shows nothing picked and clicks say no chunks are left. Picks made here use the totem's allowance: the totem's CHUNKS tab shows them in violet and counts them.
- [ ] Cut the projector's plasma (break the cable) while you are near it: within a few seconds its chunks stop loading (the picks are kept and come back when it is fed again). Break the projector: its picks are freed.
- [ ] Second totem: with two placed totems owned by one player, the one placed later shows "Not your main totem", loads only its own chunk, and refuses Anchor 2 and Survey with a message. Have the first one stolen: the other becomes the main totem and its full allowance returns.
- [ ] Admin panel, Settings: the "Chunks: load always / owner online" button switches. With "owner online", the owner logging out unloads their chunks and logging in loads them again.
- [ ] Config: `chunks.enabled = false` stops all loading and the tab says so; `chunks.maxPerPlayer = 2` limits a player to 2 chunks in total.
- [ ] Long cable run: put a projector several chunks from the totem receiving Anchor, pick the projector's chunk, and leave the area so the cable's chunks unload. On return, a machine beside the projector has kept working. Restart the server while nobody is near: the projector keeps its chunk. Cutting the cable next to the projector stops the projector within a few seconds.
- [ ] Restart the server with nobody near that projector: it is still loaded and projecting after the restart.
- [ ] Guide book: The Shatter Totem has a Chunk Loading entry and a Wave Plasma and Projectors entry.

# JEI, Assembly Guide, guide book, advancements and Jade

## JEI

JEI is loaded in dev runs (`./gradlew runClient`).
- [ ] The game starts with JEI and the item list shows all BSP-Core items.
- [ ] Pressing R on a Tetrium Nugget shows the Tetrium Crucible page (ore in, nuggets and slag out, time, fuel note) and the "9 nuggets from an ingot" crafting recipe.
- [ ] Combination Forge page has three jobs: 9 Tetrium Nuggets to an ingot, 1 Tetrium Ingot to a plate, 9 Illyrium Nuggets to an ingot with the Illyrium Forge Upgrade shown as a fitted part.
- [ ] Illyrium Crucible page has two jobs (ore + slag + lava; Pure Illyrium Dust + Tetrium Dust + lava) and shows the lava amount on hover.
- [ ] Illyrium Refinery page shows Dirty Illyrium Dust, water and the filters cycling as the fitted part.
- [ ] Shatter Coin Factory page has five jobs, one per tier, with real time and RF per coin.
- [ ] Crushing by Hand page shows pickaxe + ingot giving dust and nuggets, each with its chance on hover.
- [ ] Pressing U on a machine block shows what it makes. Pressing R on any multiblock block, the Motivator, the Shatter Totem or a Tetrium Plate shows an Information page.
- [ ] Numbers on the pages match the config after changing it and rejoining the world.
- [ ] Text on every page fits inside the page.

## JEI click area

- [ ] On each of the four machine screens, hovering the progress dial shows "Show Recipes" and clicking it opens that machine's JEI page.

## Assembly Guide

- [ ] Place an Illyrium Crucible controller, empty your hand, sneak + right-click it: the Assembly Guide opens. The same on a Refinery controller and a factory controller.
- [ ] Plain right-click still behaves as before, and its message mentions the guide.
- [ ] The controller in the guide faces you by default, whichever way the real one faces. Dragging turns and tilts the model.
- [ ] Next / Back and the arrow keys change step; Play runs through the steps and stops at the end.
- [ ] Earlier steps are full blocks, the current step pulses, later steps are faint see-through blocks that do not distract.
- [ ] Part names in the list are not cut off; the controller is listed as "Controller".
- [ ] The caption names the layer, the count and the block, with a tip underneath; nothing overlaps or runs off the panel.
- [ ] The parts list shows each block with placed / total; the current block is orange, finished ones turquoise.
- [ ] Positions in the guide match the in-world ghost blocks exactly (left and right not mirrored).
- [ ] Factory guide ends with two optional steps: a second slice beside the first, then Motivators on both.
- [ ] Sneak + right-click on a finished machine does not open the guide.
- [ ] E or Escape closes it.

## Guide book (Patchouli is loaded in dev runs)

- [ ] The game starts with Patchouli and no errors about the book `bsp_core:guide` in the log.
- [ ] A Book plus a Tetrium Nugget crafts the BSP Field Guide. It is also in the BSP creative tab.
- [ ] A brand-new player gets the guide along with the Shatter Totem on first join (where first-join grants are on).
- [ ] The book opens with four chapters: The Shatter Totem, Tetrium and Illyrium, Machines, Shatter Coins. Every entry opens; no page says a recipe is missing.
- [ ] Links between entries work (for example Fortify, Illyrium Crucible, Shatter Coin Factory).
- [ ] Build pages for the Illyrium Crucible, Illyrium Refinery and factory slice show the right blocks, with the Item Hatch left and the Pump right on the Refinery, matching the in-world ghosts. "Visualize" projects the structure in the world.
- [ ] Text fits on every page.
- [ ] In JEI (item list, bookmarks or a recipe page), hovering any multiblock block shows "Hold [Shift] for the Assembly Guide". Holding Shift fills a short bar and opens the guide for that machine; closing it returns to where you were.
- [ ] Casing, Core and Item Hatch open the Illyrium Crucible guide; Tank Glass and Pump the Refinery; factory blocks and the Motivator the factory.
- [ ] Holding Shift over the same blocks in your own inventory or a chest does not open the guide.

## Advancements

- [ ] The advancements screen has a BSP-Core tab whose first entry is earned by holding a Shatter Totem.
- [ ] Picking up or crafting each item in the chain earns its advancement with a toast: Tetrium Ore, Tetrium Crucible, Tetrium Ingot, Slag Brick, Combination Forge, Tetrium Plate, Machine Chassis, Basic Control Circuit, RF Upgrade, both Illyrium controllers, Dirty Illyrium Ingot, Pure Illyrium Dust, Illyrium Ingot, factory controller, first coin, Illyrium coin, Motivator, Totem Compass.
- [ ] Goal and challenge advancements are announced in chat; ordinary ones are not.
- [ ] The tree reads left to right without crossed lines.

## Advancements, guide book and JEI demo (2026-10-08)

- Advancements tab: 41 entries. New ones hang off the totem projector (extractor, interface, cable, base, expander, repeater, valve) and the centrifuge (charged crystal, charger, batteries, Tier IV battery, cells, emitter), plus the wrench under the chassis and raw ore under Tetrium Ore. Each is earned by holding the item.
- Guide book, The Shatter Totem category: "Wave Plasma and Projectors" (with the turnable hook-up scene and the four-interface scene), new "Pressure, Runs and Valves" (runs, reach, sharing, repeater, valve, wrench), "Batteries, Cells and the Emitter" (charged crystal, charger rules, stamping, all four batteries, battery-as-source scene, all three cells, the emitter screen). Every new block and item has a recipe or spotlight page, so its picture is in the book. Check the three scenes turn and show cables with arms, the charger facing south and the totem on the extractor.
- JEI: hover any plasma block, cable or battery in JEI and hold Shift: the Assembly Guide opens with the Wave Plasma hook-up in ten steps (extractor, totem, interface, cables, valve, repeater, base, projector, second run, charger). The interface's JEI info says so.
- docs/GUIDE_BOOK_TEXT.md is regenerated with the new pages for reading outside the game.

## Jade tooltips (needs the Jade mod; it is loaded in `./gradlew runClient`)

- [ ] With Jade installed, looking at any BSP-Core block shows its name and "BSP Core", with no extra description or status lines from BSP-Core. Blocks that hold RF show Jade's RF bar.
- [ ] Decoy Totem, as its owner: reads "Decoy Totem". As another player, while it is powered: reads "Shatter Totem", the same as a real one. Unpowered or broken, it reads "Decoy Totem".
- [ ] An assembled multiblock: looking at any part of it (casing, glass, rotor, ports) reads as the machine's name.
- [ ] Without Jade installed the game starts and plays as before (also on a dedicated server).

## Crushers from other mods (2026-10-08)

- Each of these turns a Tetrium Ingot into Tetrium Dust, a Dirty Illyrium Ingot into Dirty Illyrium Dust and an Illyrium Ingot into Pure Illyrium Dust, one for one: Mekanism Crusher, Create crushing wheels and millstone, Thermal Pulverizer, Ender IO SAG Mill, Railcraft Reborn Crusher, Integrated Dynamics Squeezer (hand-cranked) and Mechanical Squeezer, Electrodynamics Mineral Grinder. JEI shows the recipe under each machine.
- The recipes only load when their mod is present (`forge:mod_loaded`); the formats for Ender IO, Railcraft, Integrated Dynamics and Electrodynamics were read from those mods' sources and could not be loaded in the dev run, so in the pack check the log for a "recipe" error naming `bsp_core:compat/` on first start.
- No machine of any mod turns BSP ore or raw ore into anything: ore goes through the Tetrium Crucible, the Illyrium Crucible and the Magnetic Centrifuge only.

## EMI (2026-10-08)

- With EMI as the recipe viewer (the pack has it beside JEI): each BSP machine has a category named like the block (Tetrium Crucible, Combination Forge, Illyrium Crucible, Illyrium Refinery, Magnetic Centrifuge, Coin Pressing, Crushing by Hand) with the same jobs, times, fuel notes and output tooltips as in JEI; the machine item is the workstation. Every block without a crafting recipe (multiblock parts, plasma blocks, batteries, cells, emitter, wrench, totem, plate) shows its information page.
- EMI has no Shift-hover hook, so the Assembly Guide opens only from the controller (sneak + right-click) or in JEI.
- In dev `./gradlew runClient` now loads EMI too, so EMI is what you see there; JEI still loads underneath for the Jade and guide hooks.

# Network storage and cross-server

## Network storage (needs a MySQL or MariaDB database)

Use an empty test database and an account with CREATE, SELECT, INSERT, UPDATE, DELETE on it.

**Setup on one server**
- [ ] With `storage.mode = "local"`, `/bsp storage status` says records are kept in this world only, and everything behaves as before.
- [ ] Fill in host, port, database, user, password and a `serverId`; restart; `/bsp storage test` reports "Connected" and the four `bsp_` tables exist in the database. With a wrong password it reports that it could not connect, with the reason.
- [ ] `/bsp storage migrate` reports grants added, totems and slices written; the rows are in the database; the world's own records are unchanged. Running it again refuses; `/bsp storage migrate force` runs again.
- [ ] Set `mode = "mysql"`, restart: the log says it connected, and `/bsp storage status` shows MySQL.
- [ ] Place and break a totem and a factory controller: rows appear in and disappear from `bsp_totems` and `bsp_factory_slices` with this server's id.
- [ ] Stop the database while the server runs: the game keeps working, errors appear in the log, and it recovers when the database is back.

**Across two servers sharing the database (different `serverId`)**
- [ ] A new player joins server A and gets a totem and book; joining server B gives nothing. `/bsp totem reset <player>` on either lets them be granted again.
- [ ] A player with slices on server A sees them counted on server B: the screen's "you own" count includes them (after rejoining B), and the limit of 10 is enforced across both.
- [ ] Without logging out of server B, have slices added for the same player on server A (second client or direct database row), then place a controller on B that takes the total over 10: it is removed a moment later, returned to the inventory, and the limit message shows.
- [ ] Migrating server B merges: players already granted in the database are reported as "already in the database".

**Release jar**
- [ ] On a plain Forge server with only `bsp-core-<version>.jar` (not `-slim`), `/bsp storage test` connects: the bundled driver is found.

### Vaults, seasons and prizes across two servers (same database)
- [ ] After a restart on the new build, the four new tables exist: `vault_totals`, `state`, `season_claims`, `pending_items`. The first server to connect fills `state`.
- [ ] Vault limit: place vault blocks on server A, then straight away (no waiting) on server B the same player can only reach the network total of 27: a block over the limit is placed for a moment, then removed and returned with a red message, keeping any lock and alarm it carried. Breaking a block on A frees a place on B at once.
- [ ] The admin panel on either server shows a player's vault coins and block count added up across both.
- [ ] A player with a Netherite coin in a vault on both servers earns the Illyrium Ingot interest on one of them only.
- [ ] Put prizes in on server A: within a refresh, "Prizes and rewards" and a Prizes Score Screen on server B show the same rows. The holder reward hours set on A show on B.
- [ ] End the season on A with a player online on B: within a refresh B announces it, B's totems are gone and that player gets one fresh totem. A player who then moves from B to A does not get a second one.
- [ ] A player who was offline gets exactly one fresh totem at their next login, on whichever server that is.
- [ ] A prize winner who is on server B (or offline) when A ends the season receives the prize on B within a refresh (or at login anywhere).
- [ ] Full reset on A removes coins on B too (vaults, trays, online players; offline players at login).
- [ ] With an automatic holder reward set, each payout happens once, not once per server.
- [ ] A server that joins the network with a lower season number than the database has its totems removed, as if it had missed a season end. Check this is what you want before connecting an old world.

## Cross-server warnings, compass and guide pictures

- [ ] Two servers on one database: with the owner on server B, start stealing their totem on server A. Within a few seconds the owner sees the red warning on B, starting with A's server name in square brackets. The "stolen" and "steal failed" messages arrive the same way.
- [ ] The same for a totem with the Alarm upgrade when an intruder walks in, and for a Coin Vault with an Alarm when its lock is picked.
- [ ] With the owner on the same server, messages arrive instantly and without a server name, as before.
- [ ] Totem Compass: with none of your totems placed on this server (or in this dimension) the needle spins. While tracking rivals with no rival totem on this server it also spins. It never points at a totem on another server.
- [ ] After adding screenshots and running the two commands in `docs/book_screenshots/README.md`, the Illyrium Crucible, Illyrium Refinery and Shatter Coin Factory entries show the picture with a frame instead of the block layout.

# Banking and shops

## Bank account, pieces and commands (2026-10-11)

Setup: a fresh world or a second account that has never joined; operator for the admin commands. Nothing is visual yet: the Bank block, the Portable Banker and the deposit box come next.

- [ ] A player's first join prints the gold welcome line with 500 pieces; `/bank` shows `Balance: 500 pieces` and `No coins in the bank`. Leaving and rejoining does not give another 500.
- [ ] `/bank pay <other> 300` moves 300 pieces at once; the recipient sees the gold "received" line if online, and `/bank` on both sides shows the new balances. `/bank pay <other> 999999` fails with "Not enough in the bank" and nothing moves.
- [ ] `/bank pay <other> 1000` (the confirmation threshold) only sets up the payment and tells you to run it again with `confirm`; the second command pays. Running `confirm` first, or more than a minute later, is refused.
- [ ] The recipient runs `/bank paytoggle`: paying them fails with "is not accepting payments"; after another `/bank paytoggle` it works.
- [ ] Paying an offline player by name works (they must have joined this server before, or be known to the network). At their next login they see "While you were away: 1 payment(s), 300 pieces in all".
- [ ] `/bank log` lists the newest first: `grant`, `paid`, `received` lines with signed amounts in red and green; `/bank log 2` pages when there are more than eight.
- [ ] Admin: `/bsp bank give <player> 1000`, `take`, `set 0` change the balance and print it; each shows in the player's log as `admin`. `/bsp bank remote <player> on` is accepted (it only matters once the Portable Banker exists).
- [ ] Config `bank.startingPieces`, `bank.payConfirmPieces`, `bank.piecesPerCopperCoin` in `serverconfig/bsp_core-server.toml` take effect after a restart.
- [ ] Network (when a database is available, with the MySQL live test): the same balance on two servers; a payment made on A shows on B after `/bank` there; the starting pieces are given on one server only.

## Shatter Bank block and screens (2026-10-11)

- [ ] Run Part 2 of `docs/TESTING_BANKING.md` (placing, facings, light, admin-only, both halves; the account, deposit, withdraw, pay and log screens; the block's idle and in-use screen text).

## Portable Banker (2026-10-11)

- [ ] Run Part 3 of `docs/TESTING_BANKING.md` (recipe, tooltip, the screens anywhere, the coin-paid Shopping Network unlock, the admin reset).

## Safety Deposit Box (2026-10-11)

- [ ] Run Part 4 of `docs/TESTING_BANKING.md` (placing, renting, slots, forbidden items, the second block, expiry with the holding fee, coin payment, guide and JEI).

## Redis live sync (2026-10-11)

- [ ] Run Part 5 of `docs/TESTING_BANKING.md` with the MySQL live test (two servers; status and test commands; payments and boxes with and without Redis; Redis stopped and restarted).

## Shops by command (2026-10-11)

- [ ] Run Part 6 of `docs/TESTING_BANKING.md` (create, add the held item, stock and restock, buying with test mode, no room, too poor, selling full lots, buy-only, who may do what).

## Shop screen (2026-10-11)

- [ ] Run Part 7 of `docs/TESTING_BANKING.md` (the page and its cards, pages, the buy and sell quantity views, shift-right sell all, Sell here, buy-only).

## Shop workbench (2026-10-11)

- [ ] Run Part 8 of `docs/TESTING_BANKING.md` (the list and new shops, moderators read-only, cards and the side panel, hand to slot, the item browser, settings, style, test mode, the Admin key, delete).

## Vendor Post (2026-10-11)

- [ ] Run Part 9 of `docs/TESTING_BANKING.md` (placing, the assignment screen, the figure and its head, the lamp and the redstone beneath, clock and game hours, closed shops, unassigning).

## Shopping Network (2026-10-11)

- [ ] Run Part 10 of `docs/TESTING_BANKING.md` (the remote flag, the locked and unlocked device, the list, opening a shop anywhere, the admin reset).

# Game tests (headless, no client)

## Running the Forge GameTests (2026-10-08)

- `./gradlew runGameTestServer` starts a headless server, runs every test in `src/main/java/com/mrgregles/bsp_core/gametest/`, prints a pass/fail line per test and exits; the Gradle task fails when a test fails. These checks need no screenshots.
- The GameTest server runs ticks flat out (its tick wait only runs pending tasks), so a few hundred ticks can pass in a second, and in 1.20.1 a test's clock starts when its structure is placed, before its chunks may tick. A test whose chunks were still loading could then time out without its blocks ever ticking ("the test's area never started ticking", a link reported MISSING or ASLEEP). `mixin/gametest/GameTestInfoMixin` (config `bsp_core.gametest.mixins.json`, handed only to the `gameTestServer` run and left out of both jars) holds each test, clock and all, until every chunk under its structure ticks blocks and entities, for up to two minutes of real time; a test held 20 ticks or more is logged.
- Each test builds its own blocks inside the empty 24 x 10 x 24 template `bsp_core:empty` (written by `tools/gen_gametest_structures.py`).
- Bank tests (2026-10-11): starting pieces once, pay and shortfall and self-pay, refusing payments, one-way conversion with banked coins by tier and withdrawal, the API charge and credit.
- Tests so far: the tank forms when complete (flags, master, capacity, port), rejects glass on an edge, keeps plasma while a block is missing; `allocate` is max-min fair; plasma reaches a base over 3 Tetrium cables; 15 Tetrium cables reach, 16 do not; an Output 10 totem moves 20,000 mB a second through one Illyrium cable into a tank port.
- Add a test for each new rule or fix where the client is not needed: anything about forming, flow figures, reach, caps and sharing.

# Fix-up rounds (dated)
- [ ] The game test server keeps its own world config in `run/world/serverconfig/bsp_core-server.toml`, which does not follow a changed default. After changing a machine number in `BSPConfig`, edit that file too (or delete it so it regenerates); the crucible test reads its timing from the loaded config and separately asserts the shipped default, so a stale file fails it with a clear message.

## Fix-ups 2026-10-06

- [ ] Mining Tetrium, Illyrium or Magnatite ore drops a raw item (two or three with Fortune III); Silk Touch drops the block. The Tetrium Crucible, Illyrium Crucible and Magnetic Centrifuge take the raw items.
- [ ] Buying Recall level 1 to 7 on a Tier V totem works and charges Illyrium coins.
- [ ] Cables are glass pipes in the cable's colour with dark rails. A run carrying plasma shows the plasma inside: a level that rises with the flow (full at 100 mB/t, low behind repeaters or on a short supply) and bright pulses travelling toward the projector. Break the supply and the pipe empties within a second or two. Jade on a carrying cable reads "Wave Plasma: N mB/t", on an idle one "No plasma flowing".
- [ ] A repeater placed while looking along the cable points that way (lit cap at the front). Plasma passes only front-ways: a repeater placed backwards leaves the projector with NO SIGNAL; right-click it empty-handed and it turns round and works.
- [ ] `/bsp totem buff cloaking 2` while looking at a placed totem gives it Cloaking 2 (and `/bsp totem buff xray 3` while holding a totem gives the held one X-ray 3 for the X-ray test); `/bsp totem tier 5` raises the tier; `/bsp totem recloak` re-takes the cloak copy after building inside it.
- [ ] Repeaters show turquoise arrows on their top and both sides pointing out of the lit front, in every one of the six facings (including up and down). Their five copper rings sit still when idle and swell and nudge forward one after another while plasma passes.
- [ ] Wrench (two Tetrium Ingots over a Tetrium Ingot over a Stick): right-click a repeater steps it east, south, west, north, up, down; sneak + right-click turns it round. On a placed totem or a battery it turns them; on a plain block (stone) it does nothing. The cables re-join after the turn.

## Fix-ups 2026-10-07

- [ ] Cut a cable in a carrying run: the cables on the far side of the cut drain and empty within about three seconds, with no movement left in them; the near side keeps flowing. Take a repeater out: the same on its far side. Put the cable back: the run fills again within two seconds.
- [ ] The plasma inside a pipe looks like a liquid: a level with a rippling surface, the ripples running the way the plasma goes, no cubes. Behind a repeater the level is lower.
- [ ] Repeater rings are shaded copper (lighter on top, darker underneath) and no longer glare; while pumping a warm highlight runs over them.
- [ ] Projector Base: a low tank with a nozzle on each side. Cables join its sides and not the projector. A projector with no base under it, or a base with no cable, reads NO SIGNAL; stood on a fed base it projects, and STATUS shows the base's tank.
- [ ] Aura cubes have hair-thin edges, faint sides, and a one-block grid that breathes slowly on the parts of the cube within 6 blocks of you. Hiding auras removes the lot.
- [ ] The AURAS control in the totem panel's header is a slide switch like the machines' power switch: turquoise with the knob right when on, red with the knob left when off; the AURAS label sits beside it.
- [ ] Projector Base: the plasma level shows through the windows on every side, with a brighter line at its surface and no flicker. Fed by a 100 mB/t run it fills to the top in a few seconds (the projector burns 20 mB/t); cut the cable and it drains over about twelve seconds while the projector keeps projecting ("PROJECTING (on the base's tank)"), then stops.
- [ ] Plasma Interface: right-click opens a screen with the group in 3D: its blocks, the extractors it draws from (gold mB/t), every cable and repeater with the mB/t passing it (blue, a dash for nothing), and the bases and chargers reached. Drag to turn. Refused blocks pulse red. The right side totals supply, blocks joined, extractors, cables, receivers, delivered and spare.
- [ ] An interface touching an extractor shows a glass tube into the extractor's porthole; two touching interfaces show a sleeve and headers running through the seam.

## Fix-ups 2026-10-08 (late)

- X-ray can be bought once Night Sight is at level 1 (its only level) and the totem is Tier V. The tree's "needs Night Sight 2" line is gone. The same rule covers any one-level parent.
- Battery Charger screen: all nine Carried powers fit above the inventory; the "Cells take Carried powers" note sits between the list and the Inventory label. The screen is taller.
- Battery Charger block: a battery stands in the cradle as a small block, a cell as an upright card facing the open front, as soon as it goes in; it vanishes when taken out. The pads still light only while fed.

## Guide book pictures and the Score Screen (2026-10-10, night)

Setup: creative, the guide book, a second account that is not an admin.

- [ ] The book's Plasma Tank entry shows a picture of a formed tank (glass walls, lit rails, plasma inside), not a 3D block scene. The hook-up, the joined interfaces, the battery on an extractor, the four multiblock machines and the injector are pictures too.
- [ ] No page in the book has a Visualize button any more, so nothing can be left floating in the world. (An older visualisation clears when you click Visualize again on the page that started it, or when the game is restarted.)
- [ ] No page title runs off the edge of the page: "Scores and Seasons", "Plasma and Projectors", "Runs and Valves", "Batteries and Cells", "Taking the bait", "The Charged Crystal", "A battery as source".
- [ ] The Scores entry no longer has a Score Screen recipe page; the points, seasons and counting pages are still there.
- [ ] JEI and EMI show no recipe for the Score Screen.
- [ ] The Score Screen is still in the BSP creative tab. An admin places it as before. The second account, holding one from the creative menu, cannot place it and sees the red admin message.

## Plasma Accelerator, part 1: forming (2026-10-16)

Setup: creative, the four new blocks from the BSP tab (Accelerator Intake, Accelerator Frame, Decelerator Core, Decelerator Port). Nothing flows yet: this part is the shapes only. The cube looks are placeholders.

- [ ] Place an Accelerator Intake. It faces you. Put seven Accelerator Frames round it so they make a 3 x 3 standing up across your view (two beside the intake, two above those, three along the top), leaving the middle empty. Within a second the intake and every frame switch to the formed look (lit orange bands on the frames, the intake's porthole lit) and the intake gives light.
- [ ] Put any block in the middle of the ring: within a second the ring un-forms (bands grey). Break that block: it forms again.
- [ ] Break a frame: the ring un-forms at once. Put it back: formed again within a second. Break the intake: the frames un-form at once.
- [ ] A ring built in the wrong plane (frames in front of and behind the intake instead of beside it) never forms.
- [ ] Place a Decelerator Core (it faces you) and a Decelerator Port directly behind it: within a second both show the formed look (the core's arms lit, the port's windows blue). A port in front of or beside the core does nothing. Break either block: the other un-forms at once.
- [ ] Jade shows the block names; nothing more yet.

## Plasma Accelerator, part 2: Link Cards and Link Expanders (2026-10-16)

Setup: creative, a formed accelerator (part 1), Link Cards and Link Expanders from the BSP tab, two or three Decelerators (core with a port behind it), one of them in the Nether if you like. Nothing flows yet.

- [ ] Right-click the Accelerator Intake with a stack of blank Link Cards: one card is written ("Link Card written: Overworld 12, 64, -30"), glints, and its tooltip names the accelerator; the rest of the stack stays blank. Right-click again with the written card: red, "already names".
- [ ] Right-click a Decelerator Core with the written card: "Linked to the accelerator at ...", the card is taken. Right-click the core empty-handed: "Plasma Decelerator, linked to ...". Sneak and right-click it empty-handed: the card comes back and the core says "Unlinked".
- [ ] Link the first core again, then try a second core: red, "no free link". Right-click the intake with a Link Expander: "Link Expander fitted (1 of 2): 2 links now". The second core links. A third expander is refused ("already holds 2").
- [ ] Sneak and right-click the intake empty-handed with every link in use: red "Every link is in use". Unlink a core, try again: an expander comes back.
- [ ] Break a linked core: its card drops and the intake's count (right-click it empty-handed) goes down by one. Break the intake: fitted expanders drop.
- [ ] A core in the Nether linked with a card written in the Overworld reports the Overworld accelerator by world and coordinates, and the intake counts it.
- [ ] Leave and rejoin the world: the intake's links and expanders and the cores' cards are still there.

## Plasma Accelerator, part 3: the hop (2026-10-16)

Setup: creative, a totem with Output and Overclock on an extractor, an interface and a cable into a formed Accelerator Intake, a formed Decelerator in the Nether linked with a card, an RF source on both ends (any mod's generator and cable into a Frame and into the Core). Nothing leaves the Decelerator yet: this part is the hop only.

- [ ] Right-click the intake empty-handed: "taking N mB/t" shows the run's pressure, "sending N mB/t" matches it once the far side has RF, "RF x / 200,000" falls while sending. Right-click the core: "N mB/t arriving, RF x / 200,000" falls while receiving.
- [ ] Cut the RF to the core: within a second the intake sends nothing (its line says sending 0) and the core's RF stops falling. Restore it: sending resumes. Cut the RF to the intake: the same from the other side.
- [ ] Link a second Decelerator (fit a Link Expander): the intake's sending figure splits between them. Cut RF to one: the other gets the whole flow.
- [ ] Leave the Nether chunk (walk far away or go to the Overworld with nothing keeping it loaded): the link sleeps and stays asleep; the accelerator never loads the far chunk (`linkWakeSeconds` is gone since 1.28.0, see "Accelerator links never reload far chunks").
- [ ] A stranger (second account) cannot write a Link Card at an intake that has been fed by your totem: red "Only the users of the totem...". A friend with Machines access on the totem can.
- [ ] Leave and rejoin: the intake's and the core's buffers, RF and anchor totem survive.

## Plasma Accelerator, part 4: the far side sends it on (2026-10-16)

Setup: the part 3 setup, plus in the Nether a cable from the Decelerator Port's back into a Projector Base with a Projector on it, and a Plasma Injector on a machine on another cable from the port's side. The totem has Anchor II and Overclock.

- [ ] Cables snap onto the Accelerator Intake and the Decelerator Port on any face (the pipe arms appear).
- [ ] The core's line reads "N mB/t arriving, N mB/t sent on". The base fills, the projector's screen offers the totem's powers (Anchor and the rest); pick Anchor: the projector's chunk loading screen shows the Overworld totem's allowance and the projector's chunk goes in. Leave the Nether and look at the chunk from the Overworld side (Jade on the totem, or a hopper clock in the Nether chunk): it stays loaded.
- [ ] The injector in the Nether speeds its machine, with the Overclock bonus from the Overworld totem (Jade: "Injecting N mB/t: xN speed").
- [ ] Cut the Overworld cable: within a few seconds the base runs dry, the projector stops and the Nether chunks unload (unless something else keeps them). Reconnect: the link stays asleep until the Nether chunk is loaded again (walk there, or press WAKE with `plasma.linkWake` on while something else runs in the Nether); then the projector relights its chunk.
- [ ] A Decelerator Port's cable into another Accelerator Intake (Nether to End) chains: the End decelerator receives, each hop burning its own RF.

## Plasma Accelerator, part 5: the Worlds board and Jade (2026-10-16)

Setup: the part 4 setup with two or three Decelerators linked, in two worlds if you can (one Nether, one Overworld), Jade installed.

- [ ] Right-click the Accelerator Intake empty-handed: the Worlds board opens. One column per world in play (Overworld, Nether, The End in that order, others after), the accelerator a gold pip under "this accelerator", each link a pip in its world's column with its coordinates and state under it, a line from the accelerator to each. A delivering link's line is blue and its state reads "N mB/t" in green; a sleeping one's line is grey and dashed with "Asleep: far side unloaded" in red; no RF there, no port, full and gone each say so.
- [ ] The status line reads "Taking N mB/t, sending N mB/t, RF x / 200,000" and updates every second; top right "N of M links" (red "Ring unfinished" if a frame is missing); the foot lists the powers the plasma carries ("Carries Overclock III, Anchor II") in gold or "Carries no powers yet".
- [ ] Nothing on the board runs past the frame with three links in one column or with a long world name (a mining dimension); long lines shrink.
- [ ] Hover a link pip: a tooltip with the world, the coordinates and the state. Click it: it turns gold and UNLINK lights. UNLINK: the pip goes within a second and the card drops beside that Decelerator Core (go and look). ESC and DONE close the board.
- [ ] WAKE with a link asleep: with `plasma.linkWake` off (the default) the action bar says waking is off; with it on, see "Accelerator links never reload far chunks".
- [ ] A second account without Machines access on the totem can open the board but UNLINK and WAKE do nothing for them.
- [ ] Jade on the intake: "Links 2 of 3: taking N mB/t, sending N mB/t" and "RF x / 200,000"; on an unfinished ring "Ring unfinished: N frame(s) missing" (or "the middle must be empty"). On a frame: "Part of a Plasma Accelerator" or "Not part of a ring yet". On a core: "Linked to Overworld 12, 64, -30: N mB/t arriving, N mB/t sent on" and the RF line, or "No Link Card in it", or "No Decelerator Port behind it". On a port: "Sending N mB/t into its cables", "Nothing to send" or "No Decelerator Core in front of it".

## Plasma Accelerator, part 6: the look (2026-10-16)

Setup: the part 4 setup. The looks were built from the round-2 mock-up (`tools/preview/plasma_accelerator_concepts_2.html`, C1) without a client run, so check sizes, overlaps and directions first.

- [ ] Place the eight blocks: cubes until the ring forms, then they vanish and the octagon appears in their place, flats at the top and bottom, the intake's window at the front (the side you placed it from) on the bottom segment, nothing poking out of the 3 x 3 x 1 space; the hole shows the black sphere in a still brass cage. The ring draws from far away (96 blocks) and when only its corner is on screen.
- [ ] Break any frame: the cubes come back at once. Replace it: the octagon again within a second.
- [ ] Connect RF with no link delivering: within a second the heads light one after another round the ring, the window brightens, the cage turns slowly, the intake gives light 3 (F3 light level) and hums every three seconds.
- [ ] A link delivering: pulses race round the copper track, arcs flicker from the heads, the blue inner cage turns against the brass one, the disc spins, the hole gives light 7, portal particles drift, the portal murmur plays now and then. Cut the RF: everything stops within a second and the heads go dark.
- [ ] The Decelerator: core and port cubes until formed, then the barrel with its three copper hoops and the port block behind with a band and portholes. With RF the hoops glow copper; while plasma arrives the small hole's blue halo and the cage's second ring show; while plasma leaves, the portholes glow blue. Break the port: cubes again.
- [ ] Both machines from four facings: the window and the port stay on the right sides; nothing is mirrored.
- [ ] Performance: with three rings and six decelerators in view the frame rate holds.

## Plasma Accelerator, part 7: recipes, JEI, EMI and the guide (2026-10-16)

Setup: survival or creative with JEI (or EMI) and the guide book.

- [ ] JEI shows a crafting recipe for each of the six: Accelerator Frame (makes 2), Accelerator Intake (with a Nether Star), Decelerator Core, Decelerator Port, Link Card, Link Expander; every ingredient is a known item (no missing-texture squares).
- [ ] JEI's information page on the intake, a frame, a card and an expander reads the accelerator text; on the core and the port, the decelerator text. EMI shows the same two pages.
- [ ] The guide book's Totems category has "Plasma Across Worlds" after "The Plasma Injector": nine pages, three recipe pages showing two recipes each, no page title running off the edge, nothing that reads like a change log.
- [ ] Crafting in survival: the frame recipe gives two.

## Totems in transit and creative deletion (2026-10-18)

Setup: two servers on one database with BSP-Teleport, or one server for the creative part.

- [ ] Carry a totem, teleport to the other server, teleport back: one gold line each way ("stored for the transfer", "arrived with you"), never "came back to you", never the red "spent" line, and one totem in your hand, not two.
- [ ] Stall the proxy (or stand still for ten seconds after a transfer is announced without leaving): the totem comes back once with "the transfer did not happen" and is not reissued.
- [ ] Lose a totem on server B (drop it into a hopper), get it reissued there, then teleport to server A: the reissued totem arrives whole and the old copy, if any is lying about on A, turns to a husk; no loop of "came back" and "spent".
- [ ] In creative mode, drag a spare totem onto the creative inventory's bin, or into the item browser: a grey "destroyed" line a second or so later, and it does not come back. In survival, drop a totem into a hopper: it still comes back after a minute as before.
- [ ] Fly up twenty blocks over flat ground (creative flight, an elytra glide or levitation) and log out: the totem stands on the ground straight below, not in the air. The same over water: it stands on the surface. Standing on the ground, nothing changes.

## Integrated Dynamics squeezer recipes (2026-10-18)

Setup: the pack with Integrated Dynamics 1.20.1-1.31.x and JEI.

- [ ] `latest.log` has no "Parsing error loading recipe bsp_core:compat/integrateddynamics_..." line on world load.
- [ ] JEI shows Tetrium Ingot, Dirty Illyrium Ingot and Illyrium Ingot to their dusts under the Mechanical Squeezer (40 ticks) and under the hand-cranked Squeezer.
- [ ] The other compat machines (Create, Electrodynamics, Ender IO, Mekanism, Railcraft, Thermal) still load their three recipes each.

## A logout's totem comes back (2026-10-18)

Setup: survival, a carried totem, a second account for the steal.

- [ ] Log out (or kill the client) carrying the totem, log back in: a gold line "back with you, it stood at x, y, z" and the totem is in your hand; the block is gone from the ground.
- [ ] Log out, have the second account break the placed totem (or carry it off), log back in: a red "no longer stands at ..." line and no totem.
- [ ] Log out, have the second account start stealing it, log back in during the steal: a red "being stolen right now" line, the totem stays in the world and the steal goes on.
- [ ] Die carrying the totem, respawn: it stays where you fell, as before (death placements do not come back).
- [ ] Set `logoutReturnMinutes` to 1, log out, wait two minutes, log in: "stands at ..." in gold and the totem stays placed.

## Teams, part 1: the team record and the admin commands (2026-10-18)

Setup: two or three accounts, one an operator. Players have no screen yet, so this part is checked through the admin commands and the API; the screen, popup and chat come in later parts.

- [ ] `/bsp team list` on a fresh world: "No teams yet."
- [ ] From a game test or a scratch command, make a team and invite the second account; `/bsp team info "<name>"` lists the members with the leader marked and who is online.
- [ ] `/bsp team rename "<name>" New Name` renames it (quotes round a name with spaces); a name shorter than 3 or longer than 16, with odd characters, or already used (any case) is refused with the reason.
- [ ] `/bsp team lead "<name>" <player>` moves the lead; `/bsp team kick <player>` removes a member (the leader is refused until the lead moves); `/bsp team disband "<name>"` removes it and tells every member online.
- [ ] Stop and start the server: the teams are still there (`world/data/bsp_core_teams.dat`).
- [ ] Set `team.maxMembers` to 2 in `serverconfig/bsp_core-server.toml`: a third invite is refused as full.

## Teams, part 2: access through the team (2026-10-18)

Setup: two accounts in one team (made through a game test or a scratch command until the Team screen arrives), a third outside it, a placed totem of the first with Ward or Alarm and a plasma machine fed by it.

- [ ] The teammate opens the totem's panel: the buy keys are live, "A teammate's totem" in aqua on the status line, no STEAL key; buying a level takes the teammate's coins and XP and the level goes onto the totem; with Anchor the CHUNKS tab is there and chunks can be picked.
- [ ] The teammate walks through the Ward and Alarm without setting them off; opens the projector or charger screen; sees through the cloak.
- [ ] The third account sees the old panel (no buy keys, STEAL key), is weakened by the Ward, sets the Alarm off, cannot open the machine.
- [ ] The teammate tries to steal (right-click, STEAL): "You cannot steal from your own team" and no steal starts. Set `team.teammatesSteal` true: the steal starts.
- [ ] A Totem Compass on the rivals setting in the teammate's hand ignores the teammate's totem and points at the third account's; `team.compassIgnoresTeam` false points at the nearest again.
- [ ] The teammate leaves the team (`/bsp team kick` for now): the panel they have open or reopen is the stranger's panel within a second, with no relog.

## Teams, part 3: the Team screen (2026-10-18)

Setup: two or three accounts, each with a totem; Controls > BSP-Core > "Open the Team screen" bound on one of them.

- [ ] No team: the key, the TEAM button above the inventory (survival and creative; it follows the panel when the recipe book opens; `teamButton = false` in `config/bsp_core-client.toml` hides it), the TEAM tab in the held totem screen's header (left of the tier, clear of the Raise box) and the TEAM tab on your placed totem all open the same board with "no team" top right, the name box, sixteen swatches and CREATE. A two-letter name, a name with punctuation or a name another team has is refused with a red line in chat; a good name makes the team and the board shows MEMBERS with you as LEAD, "1 of 5 members".
- [ ] INVITE lists the other accounts online here; invite one: its row says "waiting 60 s" and counts down; the invited account sees "X invites you to join Y" in chat (the popup is part 4) and joins with a game test or `/bsp team` for now; both boards show two members within two seconds; the inviter's row disappears when the invite is answered or runs out.
- [ ] MESSAGES: type a line and press Enter or SEND; the line appears at the bottom with your name in violet and the time; the other member's MESSAGES key carries a "1" badge until they open the view, where the line has a green mark; closing the screen or switching views clears the badge. Post more than fits: the mouse wheel scrolls back.
- [ ] The leader's SETTINGS: rename and recolour (the name's colour changes on both boards); PIN a note: it shows above the board for everyone and the key reads TAKE DOWN when the box is empty; HAND OVER asks SURE? first, then the other member is LEAD and your keys lose SETTINGS and DISBAND and gain LEAVE; REMOVE a member: they drop off the list and their board goes back to "no team".
- [ ] DISBAND asks SURE?; a leader with members has DISBAND, a lone leader LEAVE; a member's LEAVE works at once after SURE?.
- [ ] TEAM CHAT lights and says "on"; a chat line confirms; press again to switch back (the team channel itself comes with part 5).
- [ ] Every label fits its key at GUI scale 2 and 3; long names are cut with an ellipsis, never drawn over the state column.
- [ ] With another mod's key bound to a letter (the minimap's G, the Curios key, the inventory key E), type that letter into the name box, the message line and the pin box, and press it in the MEMBERS view with nothing focused: the screen stays, the letter lands in the box, and the other mod does nothing. Escape still closes. The same in the totem panel's ACCESS name box, the bank's boxes and the accelerator's Worlds board.

## Teams, part 4: the invite card (2026-10-18)

Setup: two accounts, one in a team.

- [ ] Invite the other: a card appears top right on their screen with your face, "you · Team" in the team's colour, "1 of 5 members · leader you", "Y ACCEPT · H DECLINE · 60 S" counting down with the line along the bottom edge shrinking; a chime plays; chat shows "X invited you to join Y [Accept] [Decline]".
- [ ] Press Y: the card goes, "You joined Y" in chat, the inviter sees "X joined the team" and the waiting row on their INVITE view disappears. Repeat with H: "You declined", the inviter sees "X declined your invite".
- [ ] Leave the invite alone for a minute: the card drains and leaves, "The invite to Y ran out" for the invited, "X did not answer your invite" for the inviter.
- [ ] Answer from chat instead: open the inventory (the card stays visible behind it), click [Accept] in chat: joined, and the card is gone. Click [Accept] again on the old line: "No invite is waiting for you", nothing else.
- [ ] The inviter disbands while the invite waits: the card goes at once.
- [ ] Rebind Y and H in Controls: the card shows the new keys.

## Teams, part 5: team chat and the board (2026-10-18)

Setup: two accounts in a team, a third outside it.

- [ ] Press TEAM CHAT on the Team screen: "Your chat goes to the team now" and a "TEAM CHAT" pill in the team's colour above the chat lines, left; type a line: the teammate sees "[Team] you: line" in the colour, the third account sees nothing; the line is on both MESSAGES views. Open the chat box: the pill reads "TEAM CHAT · Name". Press the key again: the pill goes and chat reaches everyone.
- [ ] `/t hello` from an account with the channel off: the team sees the line, the channel stays off.
- [ ] Log the teammate out, post two lines and pin a note, log them in: "2 new team messages" in aqua and "[Team] Pinned by X: note" in the colour; the MESSAGES key carries the 2 until they open it.
- [ ] With the channel on, leave the team (or be removed): the pill goes at once and the next line reaches everyone.
- [ ] Set `team.chatTag` true: a member's ordinary lines start with "[Name]" in the team's colour; off again, they do not.
- [ ] The pill does not overlap the hotbar, the chat lines or the chat box at GUI scales 2 and 3.

## Teams, part 6: across the network (2026-10-18)

Setup: two servers on the same MySQL database with Redis on (the MySQL live test), two accounts, one on each server.

- [ ] Make a team on server A and invite someone on A; on server B, `/bsp team list` shows it within a second or two with its members.
- [ ] The member on B opens the Team screen: the members on A show "on A"; the one on A sees "on B". Log one out: "n min ago" on the other side.
- [ ] Post a line on A with TEAM CHAT on: the member on B sees "[Team] name: line" at once and it is on B's board; the MESSAGES badge counts it; reading it on B clears the count seen from A on the next refresh.
- [ ] Rename, recolour and pin on A: B's screen follows within two seconds. Remove a member on A while they stand at a teammate's totem on B: their panel loses the buy keys at once.
- [ ] Disband on A: everyone on B hears "X was disbanded" and their screens drop to "no team".
- [ ] Restart server A: the teams are still there (read from the database), and nobody is shown "on A" until they log in again.
- [ ] Make a team called "Nightwatch" on A, then try the same name (any case) on B: refused.

## Audit fixes: totems, bank, first join, network sync (2026-11-02)

Covered by GameTests in the default batch:
- `bank_balance_copies_never_empty_the_deposit_box`: a balance copy keeps the box's slots, rent and items.
- `husks_and_stale_copies_never_come_back_as_totems`: a husk drops as a plain item and is never placed; a stale copy on the ground turns into a husk; a forgotten totem's copies are stale; a second stack of the same totem is spent.
- `totems_survive_death_the_crafting_grid_a_kill_and_the_season_end`: the 2x2 grid counts as held and is emptied by removals; a zone death keeps the totem in transit; a dead holder gets nothing reissued; a killed dropped totem is placed; no portals; after `retireAll` nothing counts as lost.
- `owed_items_are_kept_here_when_the_database_cannot_take_them_and_arrivals_adopt_their_instance`.
- `network_records_name_this_server_and_full_reads_drop_teams_gone_elsewhere`: LastMainServer carries the configured id; member copies; full team reads prune only when asked.
- `team_invites_reach_players_on_other_servers`: a late answer to an earlier invite (an older Ref) changes nothing.
- Updated: `creative_player_destroys_a_spare_totem_instead_of_getting_it_back` and `totem_wipe_gives_a_player_a_clean_slate` expect the retired marker.

Not covered by a GameTest (needs MySQL, two servers or a restart). On the network:
- [ ] Rent a deposit box with pieces on a network, put items in, pay someone, rent more days, buy slots, close and reopen on another server: the items, slots and days are all there.
- [ ] Restart a server and join in the first seconds: "the bank is unreachable" until it connects, then the account, starting pieces (new player), first totem and kits arrive without relogging. The log says "connected to MySQL" before anything is granted.
- [ ] Stop MySQL, start a server: the log says it tries again every 30 s; start MySQL: it connects without a restart.
- [ ] Stop a no-totem server with a player holding their totem: they get it back on the next server they join.
- [ ] A brand-new player whose first join is on Spawn with BSP-InventorySync: the totem, the guide book and a logout-placed totem's return all survive the restore.
- [ ] `/bsp storage migrate` on a server: kit counts on the network do not change; no season record is added.
- [ ] End a season (on a test network): wait 5 s; nobody gets their old totem back; an old totem found in a chest is a husk.
- [ ] Die in an Anti Totem zone and wait 10 s on the death screen, respawn: exactly one live totem.
- [ ] `/kill @e[type=bsp_core:shatter_totem_item]` on a dropped totem: it stands as a block where it lay.
- [ ] A Create drill and a Mekanism cardboard box against a placed totem: nothing happens.
- [ ] Two players accept invites to one team with one seat left on two servers at once: one joins, the other is told it filled up.
- [ ] Kill a server (no clean stop): within a minute its players leave the other servers' invite lists.
- [ ] A 1.8.0 client joining an updated server is refused at login with a version mismatch, not kicked later.
- [ ] `/setblock` air over a placed totem (or a WorldEdit `//set air`): its owner, online, gets it back within a second with its upgrades; offline, at their next login.
- [ ] Start season 2 on a test network: an old totem left in a chest, one waiting in a transfer and one dropped on the ground are all husks; the fresh Tier I totem works.
- Covered by `old_season_totems_are_husks_and_removed_placed_totems_go_back_to_their_owner`: the stamp on new totems, an older one spent in an inventory and refused for placement, the stamp carried into the block and back, a removed placed totem counted as lost to its owner.

## Team invites across the network (2026-11-02)

Setup: two servers on the same MySQL database with Redis on, two accounts with no team, one on each server.

- [ ] On A, make a team and open INVITE: the player on B is listed with "on B" within a few seconds of their login, and leaves the list within a few seconds of logging out.
- [ ] Invite them: A says "You invited … (on B) to …"; on B they get the card, the chime and the chat line. Their row on A shows "waiting n s".
- [ ] Accept on B (the key or the chat button): they are in the team on both servers, and the members on A hear "… joined the team".
- [ ] Invite again and decline on B: A hears "… declined your invite" and the seat is free. Invite again and let it run out: A hears "… did not answer your invite", B "The invite to … ran out".
- [ ] Invite, then the player on B logs out before the offer arrives (or is in a team by then): A hears why and the seat is free.
- [ ] Disband on A while an invite waits on B: the card on B goes away.
- [ ] Turn Redis off on A: inviting the player on B says B cannot be reached; players on A are invited as before.

Covered by a GameTest in the default batch: `team_invites_reach_players_on_other_servers` (the messages are caught instead of going over Redis): the offer goes to the invitee's server and the seat is held here; a refusal or a decline from that server frees it, an answer from another server does not; an offer for a player here gives them the invite, accepting it joins them and answers "joined"; an offer for someone not here goes back refused.

## Teams, part 7: the guide (2026-10-18)

- [ ] The guide book's totem category has "Teams" next to "Letting Friends In": six pages, no picture; every page fits without a cut line; "Letting Friends In" ends with the pointer to Teams.
- [ ] Controls > BSP-Core lists "Open the Team screen" (unbound), "Accept a team invite" (Y) and "Decline a team invite" (H) beside the Recall keys.

## Team teleports, BSP-Core's side (2026-10-18)

Setup: two accounts in a team; BSP-Teleport with its T-1 and T-3 rows built (without it, no TELEPORT key appears anywhere, which is the first check).

- [ ] With BSP-Teleport: an online teammate's row in MEMBERS ends with a TELEPORT key; your own row and offline rows have none; the state column sits left of the keys and nothing overlaps.
- [ ] Press it: BSP-Teleport's usual warm-up, price and arrival; its message if refused (cooldown, no money, a zone that forbids arrival).
- [ ] Have the teammate start stealing a totem and teleport to them: refused with BSP-Teleport's line (no landing within 150 blocks of a running steal, any steal on the network); the Teleport Band's row shows RAID.
- [ ] A team teleport costs nothing; BSP-Teleport's cooldown and warm-up still apply.
- [ ] A teammate on the other server shows "on server-2" and still gets a key; pressing it moves you across when BSP-Teleport can, or explains why not.

## Proxy chat relay, VA-C2 (2026-10-18)

Setup: two backends behind the Velocity proxy with BSP-Velocity Additions handling `bsp_core:proxy`; `proxy.relayChat = true` on both; two accounts on different backends, a third on the same backend as the first, in a team with it.

- [ ] With `relayChat` false (the default), nothing on the channel: the proxy plugin's log shows no relay and the other backend sees no lines.
- [ ] `relayChat` true: a plain chat line on backend A arrives on backend B through the proxy, once, with the right name, shown to players exactly as A formatted it (the proxy renders the JSON field; by the plugin's D18 only staff with `bspva.players.servers` see it as `[A] <line>`); players on A see it once (the backend's own broadcast), not twice; the proxy console logs it as `[A] line`.
- [ ] A's `storage.serverId` is the same as its name in the Velocity config; if not, the proxy warns once at the first line and tags with the Velocity name instead.
- [ ] Team chat on A (TEAM CHAT on, or `/t`): the teammate on A sees it, nobody on B does, and the proxy log shows nothing relayed for it.
- [ ] Stand where Region Guard denies `send-chat` and speak: "You can't chat here." and nothing relayed.
- [ ] `/me`, `/say`: not relayed (commands, not chat).
- [ ] With `team.chatTag` on, the relayed text and JSON carry the `[Team]` prefix (the final message after the listeners).
- [ ] Without the proxy plugin and `relayChat` true by mistake: the client logs an unknown-channel line per message and nothing else happens.

## Boards on the Score Screen, R8 (2026-10-18)

Setup: an admin, a Score Screen of at least 4 x 2 panels, BSP-Teleport with its "Home servers" board registered (or any mod calling `BspBoards.register`).

- [ ] Sneak + right-click the screen: the settings show the new rows; without any registered board the Board row says "No boards registered on this client".
- [ ] Show: Board, pick "Home servers", look Ledger: one row per server with the Access Token icon, the name and the value in gold at the right; the title strip reads HOME SERVERS. Switch to Tiles: tiles with the icon over a large value; Side column: the leaderboard on the left two thirds and the board in a column at the right under the screen's own title.
- [ ] Show: Rotate with the default pages: the scoreboard then the board, each for 10 s, a short fade in, dots under the title with the current one lit; -/+ changes the seconds (5 to 120); toggle Rules and Prizes into the rotation and they take their turn with their own titles.
- [ ] Side column while rotating: the leaderboard stays and the column turns through the boards with a "1/2" counter; with one board there is no counter.
- [ ] A board with more lines than fit scrolls at the screen's speed; speed 0 holds still.
- [ ] Log in with a client that lacks the registering mod (or unregister it): the page says "Board ... is not installed here" once, then the rotation goes on without it.
- [ ] Relog: the screen keeps its mode, board, look, pages and seconds (saved on the block and sent with its data).

## Kits, part 1: the kit, its rules and the commands (2026-10-19)

Setup: an admin and a second account. No screens yet: kits are made from the console in this part (the KITS tab comes in part 3), so make one with a data command or wait for the panel; `/bsp kit list` shows what exists. The four game tests cover the rules headlessly (`./gradlew runGameTestServer`, 77 pass).

- [ ] `/bsp kit list` with no kits says to make one in the panel; `/bsp kit info <id>` names the items, the rule and how often it was taken.
- [ ] `/bsp kit give <player> <id>` on an online player with room: the items land at once with "You received the kit ..."; on a full inventory: a chat line says it waits and how many slots to free; on an offline name: "it waits for their next login" (delivery itself is part 5).
- [ ] `/bsp kit test <id>` gives the admin the kit and records nothing (`info` shows the same taken count).
- [ ] `/bsp kit reset <player> [<id>]` forgets the player's cooldown, once and owed records.
- [ ] `/bsp kit delete <id>` removes the kit and every record of it.
- [ ] Config `[kit]` in `bsp_core-server.toml`: `enabled`, `grantDelayTicks`, `showRedeemed`, `maxItems`.

## Kits, part 3: the KITS tab and the editor (2026-10-19)

Setup: an admin (in `[admin] admins` or op), a second account online, a few items in the admin's hand and inventory including an enchanted one. Nothing here has run in a client: the tab, the editor, the browser and the chips are all drawn by hand and need a look.

- [ ] `/bsp admin`: a fourth tab KITS to the right of SETTINGS; the title and the REFRESH key still fit left of the four tabs. `/bsp admin kits` opens the panel straight on it.
- [ ] Empty tab: "No kits yet. NEW KIT makes one." on the left, "Pick a kit on the left." on the right; only NEW KIT is lit.
- [ ] NEW KIT: the panel grows to 310 tall, the title reads "Kit: New kit", the Name box has focus; the id under the name follows what you type (lower-case, underscores). Type a name, add items from the browser (click one, shift-click a stack; the wheel over a kit slot changes its count, shift by eight; a click takes it out), FROM HAND adds the held item with its enchantment, FROM INVENTORY replaces the slots with your inventory. SAVE: "Saved" bottom right, the kit appears in the list and the editor stays open with the title updated; CLOSE returns to the list at the normal height.
- [ ] Browser: the search line narrows by name or id; the mod chips (all, minecraft, bsp_core, then four more per page with ›) filter; the wheel scrolls the grid and the scrollbar moves; hover names the item and its id under the grid; "Nothing matches" for a hopeless search.
- [ ] Icon: "pick…" then click an item in the browser or a kit slot: it shows beside the chips; "first slot" clears it. The list shows the icon.
- [ ] Settings: Given chips (servers… shows the Grant on row with every server / this server's id / +); Browser shown or hidden; Take once hides the number box, every shows it with min / h / d; Price box digits only; Servers chips with + and Enter to type an id; Ranks: with no LuckPerms or RankUp, anyone and + (type one); Enabled on or off. Press Enter in a box to leave it. Every chip state survives SAVE and reopening with EDIT.
- [ ] TEST ON ME: the kit lands in your inventory, "Given to you, nothing recorded"; EDIT again shows the taken count unchanged. With a full inventory the note reads "Refused: see chat" and chat says how many slots.
- [ ] GIVE TO… on the list: the other player's name as a chip; click it: they get the items (or the waiting line) and the note says Given; with nobody online, "Nobody else is online here".
- [ ] DELETE on the list and in the editor: SURE? then gone; the list drops it and the right pane shows the next kit.
- [ ] Moderator (in `[admin] moderators`, not an admin): the tab shows the list and summaries; every key is dim; "read only" beside the title.
- [ ] Other mods' letter keys do nothing while typing in the boxes (ScreenKeys); Escape closes the panel.
- [ ] A kit with an item from a mod not installed on this server (made elsewhere): the summary says "N items this server cannot give" in red.

## Kits, part 4: the kit browser (2026-10-19)

Setup: a few kits made in the panel (one ready and free, one priced above the account, one with a rank the account lacks, one limited to another server id, one once-only, one with a 2 minute cooldown, one with 30 stacks) and a second account. Nothing here has run in a client.

- [ ] A KITS button sits beside TEAM above the inventory (survival and creative) and follows the panel when the recipe book opens; `kitsButton = false` in `bsp_core-client.toml` hides it. A key bound in Controls > BSP-Core and `/kits` open the same screen.
- [ ] The wall: four cards a row, each with its icon drawn large, the name and a chip; the header at the top right reads name · pieces · free slots (with the rank between when LuckPerms knows it). The CLOSE key and the hint line at the bottom.
- [ ] The free kit: Ready chip, REDEEM on the card, "N items" line; REDEEM puts the items in the inventory and the card turns grey with "again in 1 m 59 s" (for the cooldown kit) or "once only" (for the once kit); the grey card brightens on its own when the cooldown ends.
- [ ] The priced kit: the price chip in gold, a bar of your balance against it, "you have N"; after `/bank` gives you enough the card turns Ready on the next refresh.
- [ ] The ranked kit: "reach X" chip; without RankUp "needs the rank X"; with RankUp the ladder steps with your step teal and the needed one gold and "you are A · N to go".
- [ ] The other-server kit: the server chip and "Join X to take this one".
- [ ] The big kit with a full inventory: "N slots short" chip and "Free N more slots, then REDEEM"; freeing them turns it Ready.
- [ ] `/bsp kit give <you> <kit>` with a full inventory: a violet card "Waiting for you" with TAKE IT dim and "needs N slots · you have M"; free the slots: TAKE IT lights and delivers; the card leaves if the kit is kept out of the browser.
- [ ] Click a card's icon: it flips over the wall with the items, the description and rule, the ticked "to get it" lines, the card's key (or LOCKED · reason) and BACK; a click outside the card or Escape goes back; Escape again closes the screen.
- [ ] More than eight kits: the wheel scrolls the wall and the scrollbar moves.
- [ ] Letters bound by other mods do nothing in the screen (ScreenKeys).

## Kits, part 5: first-join kits and delivery after login (2026-10-19)

Setup: a kit set to Given: first join · network, another set to first join · servers… with this server's id, a third set to servers… with another id; a fresh account (or `/bsp kit reset <you>`). With and without BSP-InventorySync on the server.

- [ ] Log in fresh: about two seconds after the world appears (40 ticks), "You received the kit ..." for the network kit and this server's kit; the other server's kit does not come. Log out and in again: nothing more.
- [ ] `/bsp kit reset <you>` and relog: both come again (no record counts as a first join).
- [ ] Log in with a full inventory: the chat line says each kit waits and how many slots to free; the browser shows them violet with TAKE IT; free the slots and TAKE IT (or relog) delivers them.
- [ ] With BSP-InventorySync: the log says "Kits are delivered on BSP-InventorySync's restore event" at server start; on a login that restores a snapshot the kits land after the restore, not before (nothing is wiped); with `kit.deliverOnRestore = false` the tick delay is used instead.
- [ ] A network first-join kit set once-only: after the grant it shows as Redeemed in the browser when it is also shown there; a repeatable one shows its cooldown.
- [ ] `kit.enabled = false`: nothing is granted or delivered at login.

## Kits, part 6: kits across the network (2026-10-19)

Setup: two backends sharing the MySQL database and Redis (`storage.mode = "mysql"`, different `serverId`), an admin on A, a player account that can move between them. Part of the MySQL live test.

- [ ] Start both servers: the log shows the kit tables created (`bsp_kits`, `bsp_kit_items`, `bsp_kit_redeems`); `/bsp storage migrate` on a server with local kits reports "Kits written: N, kit records: M".
- [ ] Make a kit on A's panel (with an enchanted item): within a moment `/bsp kit list` on B shows it with the enchantment; edit it on A: B's panel shows the change; delete it on A: gone on B.
- [ ] A kit's server chips on either panel list both server ids.
- [ ] Redeem a cooldown kit on A, switch to B: B's browser shows it grey with the time left; a once-only kit taken on A is Redeemed on B.
- [ ] `/bsp kit give <player> <kit>` on A while the player is on B: it lands on B within a moment (or waits if it does not fit). Give it while the player is offline: it lands at their next login on either server.
- [ ] A kit set to first join · network: a brand new account gets it on whichever server it logs into first, and never again on the other. A kit set to first join · servers… with both ids: once on each server.
- [ ] A kit limited to server B (Servers chips): on A the card says "Join B to take this one"; on B it redeems.
- [ ] A kit with an item from a mod only A has: B's `/bsp kit info` says "1 items this server cannot give"; the kit still redeems on B without that item? (no: B gives what it has; check the count in chat) and the panel on B shows the warning.
- [ ] Stop Redis: a change on A reaches B at B's next restart (the full load at start); the game goes on.

## Kits, part 7: ranks (2026-10-19)

Setup: a server with LuckPerms (the Bukkit plugin on Mohist, or the Forge mod) and groups `member`, `vip`, `elite`; with and without BSP-RankUp and a ladder set up in it; an account in `member`, another in `vip`.

- [ ] Server start: the log says "LuckPerms reached through the Bukkit edition" (or Forge). Without LuckPerms, the first ranked kit logs "LuckPerms is not reachable; ranked kits stay locked" once.
- [ ] The panel's Ranks row without RankUp: chips of every loaded group plus "anyone" and +; with RankUp's ladder: the steps in ladder order, the chosen step and everything above lit, "X and up" beside them; "anyone" clears.
- [ ] A kit set to vip: the member account's card says "reach vip" with the ladder (member's step teal, vip gold) and "you are member · 1 to go"; the vip account's card is Ready. Promote the member in LuckPerms: on the next refresh (two seconds) their card turns Ready.
- [ ] A kit set to two groups ("vip" and "builder"): a player in either takes it.
- [ ] The header of the browser names the rank (the highest rung the player is on, or any group when there is no ladder).
- [ ] Mohist: the same checks through the Bukkit plugin (no LuckPerms Forge jar on the server).

## Kits, part 8: the guide (2026-10-19)

- [ ] The guide book's Shatter Coins category has a "Kits" entry with a chest icon and four pages; nothing in it reads as history.

## Quiet logout reports and the totem wipe (2026-10-19)

Setup: a creative admin account and a second account.

- [ ] Log out carrying a totem (it is placed), log back in: "back with you" as before.
- [ ] Log out carrying a totem, break the placed block yourself in creative (or delete the totem in the creative inventory), log back in: no red line at all.
- [ ] Log out carrying a totem, have the second account steal it, log back in: the red "no longer stands at ..., someone took it" line, as before.
- [ ] `/bsp totem wipe <you>` while carrying two totems with one placed: both carried ones vanish, the placed block is gone, the chat line counts them, and one fresh Tier I totem is in your inventory; `/bsp totem locate <you>` finds nothing; the leaderboard drops your points within a few seconds; log out and in: no lines about old totems.


## Totem calls for inventory sync mods: `BspTotems.isTotem(ItemStack)` and `giveBack` (2026-10-21)

Covered by GameTests `api_is_totem_knows_a_live_totem_item_from_a_husk` and `api_give_back_keeps_the_totem_even_in_a_full_inventory`. In game they run only through BSP-InventorySync, so these checks need it installed beside BSP-Core 1.4.1 on two servers.

- [ ] InventorySync's start-up log names the BSP-Core api for the totem rule and the hand-back (not "internal").
- [ ] Carry a totem and move to the other server: the totem arrives once, through BSP-Core's transfer, and the restored inventory holds no second copy.
- [ ] Carry a spent husk and move: the husk travels with the inventory like any item.
- [ ] Arrive with a full inventory while a totem is handed back: the totem is in the inventory, and only the stack it displaced lies at your feet.

## Logins wait for the inventory restore (BSP-InventorySync R3, 2026-10-21)

Covered by GameTests `login_waits_for_the_inventory_restore_before_coins_and_owed_items` and `login_wait_ends_by_itself_when_no_restore_comes`. Needs BSP-InventorySync on two servers with BSP-Core 1.4.1.

- [ ] Server start log: "Coins, the season check and owed items wait for BSP-InventorySync's restore event at login".
- [ ] Give an offline player something that waits for them (a season prize or an admin delivery), then log in on another server: it lands in the restored inventory and is not wiped a moment later.
- [ ] Travel between servers with a totem: it arrives once and stays.
- [ ] After a coin wipe, log in with coins in the synced inventory: they are removed after the restore, not brought back by it.
- [ ] Stop BSP-InventorySync on one server (or block its database) and log in: after about 30 seconds the log says no restore came, and what is owed is handed over.
- [ ] Without BSP-InventorySync: owed items arrive at login as before.

## Logging in on the death screen (BSP-InventorySync R4, 2026-10-21)

Covered by GameTests `dead_waiting_player_is_settled_only_after_the_respawn`, `dead_login_without_the_sync_mod_settles_at_the_respawn` and `totem_owed_to_a_dead_player_arrives_after_the_respawn_once`. keepInventory off.

- [ ] With BSP-InventorySync: die and log out on the death screen; while you are away, get something owed (a season prize or an admin delivery; a totem left waiting after a transfer is the case that matters most); log back in, wait more than 30 seconds on the death screen, respawn: it is in your inventory, once, and the server log has no "No inventory restore" line for you before the respawn.
- [ ] The same without BSP-InventorySync: respawn after logging in dead and the owed items arrive then, not before.
- [ ] Die mid-session and stay on the death screen while something is delivered to you: it arrives when you respawn.
- [ ] Returning from the End (the credits) hands nothing over and changes nothing.
- [ ] With `/gamerule keepInventory true` (the only way a dead player still carries a totem): carry a totem, die, log out on the death screen: the totem is placed where you stood. Log back in (still dead): it keeps standing. Respawn: it comes back to your hand. (GameTest `logout_totem_of_a_dead_login_comes_back_at_the_respawn`.)
- [ ] Give yourself a kit with `/bsp kit give` while you are on the death screen: nothing happens until you respawn, then it is in your inventory once. With BSP-InventorySync it arrives after the restore. (GameTest `kit_owed_to_a_dead_player_waits_for_the_respawn`.)

## A kept totem arrives like a transferred one (BSP-InventorySync R5, 2026-10-21)

Covered by GameTests `parked_totem_goes_back_by_the_totem_route_even_into_a_full_inventory` and `network_totem_parked_for_a_waiting_player_arrives_by_the_totem_route_after_release`. Needs two servers with network storage and BSP-InventorySync, BSP-Core 1.4.2 on both.

- [ ] Fill every inventory slot (hotbar included) with ordinary items, carry a totem, and switch servers: on arrival the totem is in your inventory, one ordinary stack lies at your feet, and no totem is on the ground.
- [ ] The totem still works afterwards: it shows its powers, can be placed, and is not turned into a spent husk after a minute.
- [ ] Do the same while dead on arrival (log out on the death screen with keepInventory on, or let an admin delivery wait for you): the totem arrives at the respawn, the same way.
- [ ] Owed ordinary items (a season prize) still arrive as before, dropped at your feet only when there is no room.

## Servers without totem placement, part 1 (2026-10-23)

Covered by GameTests `no_totem_server_bans_placement_but_not_holding_and_keeps_a_logged_out_totem` and `death_on_a_no_totem_server_keeps_the_totem_through_it`. Setup: put the test server's `storage.serverId` in `restrictions.noTotemServers` (server config), restart.

- [ ] The server log at start says "No Shatter Totem placement anywhere on this server" and lists any totem already standing.
- [ ] Holding a totem there: one gold line, "Shatter Totems cannot be placed down anywhere on this server. If you log out, it will be kept for you and given back when you next log in." Once per login, again after a respawn.
- [ ] Right-click to place, or press Q: refused with "No Shatter Totem placement anywhere on this server"; the totem stays in hand.
- [ ] Log out holding it, log back in: nothing was placed; the totem is back in your inventory.
- [ ] Die there holding it: it is not dropped or placed; it is back in hand at the respawn.
- [ ] `/bsp totem give <you>` there: a yellow warning line, and the totem is given.
- [ ] Remove the server from the list and restart: placing works again.

## Servers without totem placement, part 2: back to the previous position (2026-10-23)

Covered by GameTests `no_totem_server_knows_the_previous_spot_and_says_where_a_totem_goes` and `returned_totem_is_placed_at_the_previous_spot_and_other_items_wait`; the SQL (`totem_spots`, `totem_returns`) is untested until the MySQL live test. Setup: two servers on one MySQL (and Redis), server B listed in `restrictions.noTotemServers` on both, server A not.

- [ ] Stand somewhere on A holding a totem for more than 30 seconds, move to B (a teleport or `/server`): the totem is in your inventory on B, and the gold line ends "it will go back to your previous position on a server where totem placement is allowed".
- [ ] Log out on B holding it: within a few seconds (at once with Redis) A's log says it placed the totem back at your last spot there; the block stands there.
- [ ] Log in on A: a line tells you where the totem stands.
- [ ] Log out on B holding a totem and log in on A at once (before A acts): the totem is in your hand and nothing is placed.
- [ ] Stop A, log out on B holding a totem, start A: A places it when it starts.
- [ ] A brand-new player who joins B first: the line ends "it will be kept for you and given back when you next log in"; logging out and back in gives the totem back.

## Guide: logging out (2026-10-23)

- [ ] The guide book's "Your Shatter Totem" entry has three pages; page 3 ("Logging out") fits on its page without being cut off. The book says nothing about servers without totem placement.

## The Land Office with Shatter Coin prices (BSP Region Guard RG-C9, 2026-10-23)

Covered by GameTests `api_coins_count_pay_with_change_and_give_like_the_wallet` and `land_office_sends_coin_prices_only_when_region_guard_prices_in_coins` (Region Guard is not loaded in the test server, so the coin display itself is checked here). Needs Region Guard 0.4.0 with API 6.

- [ ] Region Guard in coin mode (`claims.currency = coins`), a plot priced 3 in gold: the office shows "3 gold coins" for it; the strip at the foot shows the coins you carry ("coins 5 gold, 12 copper"), not the bank balance; no "left after" line.
- [ ] An open area shows its cost per block in coins, and an outline inside it quotes the total in coins.
- [ ] Buy the plot: coins leave the inventory with change back; the bank balance does not move.
- [ ] Region Guard in pieces mode: the office shows pieces, the balance and "left after", as before.

## Inventory buttons in the corner, orbs round the totem (2026-10-23)

Covered by GameTests `corner_buttons_take_the_top_left_and_step_past_other_widgets` and `totem_orbs_are_spaced_evenly_all_round_and_turn_with_the_totem`; the drawing itself needs the client.

- [ ] Survival inventory: TEAM and KITS sit in the window's top left corner, clear of the inventory tabs above the panel, and JEI's bookmarks start below or beside them instead of under them.
- [ ] Creative inventory: the same, clear of the creative tabs.
- [ ] A mod that puts its own button in the top left corner: TEAM and KITS stand beside it, not on it.
- [ ] A small window (GUI scale high): the buttons still find a free place and work.
- [ ] A placed totem with 2, 3 and 4 upgrades: the orbs are evenly spaced round the plinth and none overlap.
- [ ] Place the same totem facing north, east, south and west: the orbs sit the same way round relative to the totem's face each time.

## The X-ray hint (2026-10-23)

Covered by GameTests `xray_hint_shows_whenever_xray_comes_into_the_offhand_with_its_state` and `wave_emitter_gives_its_powers_to_whoever_holds_it_while_its_cell_has_plasma`; the action bar itself needs the client.

- [ ] Put a totem with X-ray in the offhand: "X-ray ready: press X" (or your key). Take it out and put it back: the line shows again.
- [ ] Press X, then swap the totem out and back in while it is on: "X-ray on for N s more". After it ends, swap again: "X-ray recharges in N s, then press X".
- [ ] A running Wave Emitter with an X-ray cell: the same lines when it goes into the offhand, and when you switch it on there.
- [ ] Unbind the X-ray key in Controls and equip again: the line says to bind it.
- [ ] A totem without X-ray, or an emitter that is off: no line.
- [ ] Give a running emitter with an X-ray cell to a player who has no totem: they get the hint and X-ray works for them.

## An admin's totem and the proxy's /server (2026-10-23)

Covered by GameTest `an_admins_logout_takes_their_totem_along_as_a_transfer` (the database path is BspTransfer's own, as for BSP-Teleport's transfers). Needs two servers on MySQL behind Velocity.

- [ ] As an admin carrying your totem, `/server <other>`: the totem is in your inventory on the other server; nothing is placed on the one you left.
- [ ] As an admin, quit the game carrying your totem and log in on any server: the totem is back in your inventory.
- [ ] As a normal player, log out carrying a totem: it is placed where you stood, as always.
- [ ] `restrictions.adminTotemsTravel = false` (restart): an admin's `/server` places the totem on the server left.

## Requests: the driver, the scores, forget, steal lookups, RankUp teams (2026-10-23)

Covered by GameTests `the_storage_api_hands_out_the_mysql_driver_bsp_core_uses`, `the_scores_api_reads_the_board_and_posts_a_change_when_points_move`, `totem_forget_leaves_nothing_and_gives_nothing_back_online_or_offline`, `steal_and_level_lookups_never_load_a_totems_chunk` and `rankup_team_provider_answers_with_bsp_cores_teams`. The rest needs the other mods or a real network.

- [ ] Forge server with the full jar and BSP-Teleport on MySQL: Teleport connects through `BspStorage.jdbcDriver()` (its log names the driver class).
- [ ] With BSP-RankUp: two teammates kill each other; no kill counts towards either's rank. A kill of an outsider counts.
- [ ] With BSP-RankUp reading `BspScores`: place a totem, wait for the board (30 s, or a second on a single server); RankUp's PLAYERS tab shows the new points.
- [ ] `/bsp totem forget <bot>` for a bot that left: its placed totem is gone, nothing is given to anyone, and the bot gets a fresh first-join totem if it joins again.
- [ ] `/bsp totem forget <player>` for an online player: carried and placed totems gone, nothing in their hands afterwards.
- [ ] A player with Extra Homes on a totem whose chunk is unloaded: BSP-Teleport still gives the extra home (the level comes from the ledger). After updating, load each base once so its levels are kept.
- [ ] Portal and teleport use near many unloaded bases: no lag spike (steal checks no longer load chunks).

## UI and performance check (2026-10-23)

The tree is covered by GameTest `every_upgrade_on_the_tree_can_be_clicked_and_has_its_own_label`; everything else is drawing and needs the client. Check at a normal window and again at the smallest: Video Settings, GUI scale at its largest, or a 854 x 480 window.

Small windows
- [ ] At the largest GUI scale, open the admin panel (and the kit editor), the Score Screen settings, the totem screen, the Plasma Tank and Interface screens, the Land Office and the Battery Charger: each shows whole, scaled down, nothing cut at the edges, and every button, box, slot and scroll works where it is drawn (drag items, type in boxes, scroll lists).
- [ ] At a normal GUI scale the same screens look exactly as before.

The tree
- [ ] On the Home path, Sanctuary and Extra Homes are two nodes side by side; click each: the detail panel names the one clicked. Buy Extra Homes, then Swift Travel.
- [ ] Recall reads RC, Recall Block RB, Swift Travel ST.

Text in its box
- [ ] Bank: give yourself a balance of 1,000,000,000 pieces (and more): the number shrinks to fit, with PIECES beside it, inside the screen. A 16-letter player name sits in the header without touching the title.
- [ ] Bank: a long `storage.serverId`: the status strip cuts it before "synced". Hold 1,000,000 coins of a tier in the bank: the count fits its column.
- [ ] Admin panel: a player with a totem far out (coordinates in the millions) in a modded dimension: the line stops before the TP button. Big coin counts shrink under their coin.
- [ ] Kit list: a kit granted on several servers with several ranks: the two rule lines end in "..." inside the panel.
- [ ] Kit editor: every text box sits on its field (name, description, price, cooldown, search). The cooldown box is clear of the "every" chip. A long new kit name: its id stays left of "Icon". Many servers or ranks: the + chip and its box stay inside the panel.
- [ ] Projector with repeaters: the repeater line wraps to two lines on both tabs, nothing past the edge.
- [ ] Plasma Valve: the hint at the foot wraps to two lines under the dial, clear of the "passing" line.
- [ ] Battery Charger empty: the hint wraps in the left column, clear of the power list. With a Power Cell: eleven powers and the note end above the inventory.
- [ ] Team invite card with a 16-letter leader name and long key names: every line inside the card.
- [ ] Recall offer: the card sits above the action bar and the held item's name; "Recall lands you within N blocks" fits.
- [ ] Assembly guide: a step with a long tip shows it in small type above the Back/Play/Next buttons.
- [ ] Totem screen as an operator with five tabs: the title ends in "..." before the AURAS switch.

Nothing drawn over another thing
- [ ] Shop with a special offer: the badge is in the header beside the page, and the first row of cards (stock counts, the instant star) is clear. Buy something: while the message shows, the hint under the cards is gone, not over the last row.
- [ ] Coin Factory: the gauge row reads RF, its cells, PLASMA and its cells, then POWER, none touching. Hover the RF cells: the tooltip has the energy and the intake.
- [ ] Land Office: no plot chosen: the legend is in the side panel, the whole map is clear. Choose an open plot and outline ground: the side panel scrolls with the wheel when the text is longer than the panel and never runs into the strip below. Drag the map: it moves smoothly.
- [ ] Deposit Box rented: a long message hides the rent lines it would cover instead of drawing over them. Lapsed: the terms start with their first line.
- [ ] Totem ACCESS tab with 6 to 8 friends: the help lines step aside, nothing over the rows.
- [ ] Team screen: a leader with a long name: LEAD is clear of the totem count.
- [ ] Plasma Accelerator with three or more links to one world: the pips sit closer, with only their state under them, above the text at the foot; hovering one names its place.
- [ ] Owner with Sentinel, while a thief steals: the steal countdown sits under the Sentinel strip.

Drawing
- [ ] Plasma Tank below full with a side or top port feeding: the streams and ripples look like plasma (see-through, glowing), during the forming sweep as well.
- [ ] Plasma Accelerator and Decelerator: the glowing parts are solid glow and never show through the hull; the black hole's skin is see-through over the core.
- [ ] Projector running on the base's tank: the status reads "PROJECTING (on the base's tank)", not a key.

Performance
- [ ] X-ray on for a few minutes (F3: memory): no steady climb; standing still, no stutter every half second. Switching on in a cave shows the ghosts over a second or so.
- [ ] A cloaked totem under steal, watched by other players: no network spike every second; the cloak stays hidden for them all through the steal; a player who arrives during the steal sees the cloak.
- [ ] A row of working machines: no chunk flicker or stutter once a second; their animations still run.
- [ ] A long flowing cable run: the flow shows within 40 blocks; break the interface: the cables drain within about 6 s.
- [ ] Sentinel level 4 with an intruder: the positions still move smoothly.
- [ ] The Anti Totem outline (admin holding the block) still shows when the block itself is out of view.

## A single-player world stays off the network (BSP-InventorySync R7, 2026-10-25)

Covered by GameTest `a_single_player_world_never_joins_the_network_database` for the dedicated side (the GameTest server cannot be a client's own server); the single-player side needs the client.

- [ ] With the client pack's default configs (`storage.mode = "mysql"`, a `serverId`, the database reachable), create a single-player world: the log says "Network storage stays off in a single-player or LAN world", and no "connected to MySQL" line follows.
- [ ] In that world: `/bsp storage` says storage is off in a single-player or LAN world; `/bsp storage test` and `/bsp storage migrate` refuse with the same line.
- [ ] Deposit coins, place a totem and redeem a kit in that world, then check the database (or the audit queries in the vault note "R7 - Audit of the Test World's Rows"): nothing new under that `serverId`.
- [ ] With the config's `serverId` listed in `restrictions.noTotemServers`: a totem can still be placed in the single-player world.
- [ ] Open the world to LAN: still no connection.
- [ ] A dedicated server with the same config: connects as before ("connected to MySQL" in the log), and a listed no-totem server still refuses placement.

## Placeholders are refused (BSP-InventorySync R6, 2026-10-25)

Covered by GameTest `shops_kits_and_prizes_refuse_inventory_sync_placeholders` (shops buying and selling, sell-all, the kit save, the prize slot). Needs BSP-InventorySync on two servers, one without some mod, to make a real placeholder.

- [ ] Carry an item from a mod the next server lacks; on that server it is a placeholder (a named barrier).
- [ ] Hold it and run `/bsp shop add <shop> <buy> <sell>`: refused, "That is a placeholder for a missing mod's item. Shops never take or sell one."
- [ ] Shop workbench, ADD FROM HAND with it: refused with the workbench's line.
- [ ] Drop it in a shop's Sell Here box with other items and close: the others sell, the placeholder comes back.
- [ ] Kit editor: put it in a kit and SAVE: refused (chat line, "Refused" on the panel); the kit keeps its old contents.
- [ ] Season prizes: it will not go into a prize slot.
- [ ] Put it in a safety deposit box, take it out on a server with the mod: it turns back into the original.

## Herald, the upgrade (Discord steal warnings, part 1, 2026-10-25)

Covered by GameTests `herald_is_one_level_after_alarm_and_locked_where_discord_is_off` (place, price, the switch, the real buy path) and `every_upgrade_on_the_tree_can_be_clicked_and_has_its_own_label` (the new node). Herald sends nothing yet.

- [ ] Open a placed tier II totem's screen with Alarm at level 2: an HR node sits on the tier II ring just above Alarm, gold-outlined, and touches nothing.
- [ ] Click it: the card reads "Herald", Base, tier II, Level 0 / 1, "Next: Your totem calls you on Discord when it is being stolen", the price in Gold Shatter Coins and XP (the same as Sentinel's first level would be at tier II).
- [ ] With `discord.enabled = false` (the default): the Buy button is off and the red line says "This server is not linked to Discord"; clicking it changes nothing.
- [ ] Set `discord.enabled = true` in `serverconfig/bsp_core-server.toml` and restart: Herald can be bought once; its node fills gold; the card says "Now: Your totem calls you on Discord when it is being stolen".
- [ ] In a single-player world with the same config copied in (`enabled = true`): Herald is still locked.
- [ ] With Alarm at level 1, or on a tier I totem: Herald shows the usual "needs Alarm level 2" or "needs tier II" line instead.

## Discord alerts over Redis (Discord steal warnings, part 2, 2026-10-25)

Covered by GameTests `discord_alerts_go_out_when_the_game_warns_once_per_steal` (the real steal start and end, Shroud, Herald or not, the public line's fields) and `discord_alerts_give_a_player_one_warning_at_a_time_and_name_the_server` (the 30 s rule, outcomes and reasons, the server name). Needs network storage with Redis; no bot yet, so read the channel with `redis-cli`.

- [ ] On a server with `storage.mode = "mysql"`, `storage.redis.enabled = true` and `discord.enabled = true`, run `redis-cli -a <password> SUBSCRIBE bsp_core:discord` on the main machine.
- [ ] Steal a totem that has Herald, no Shroud on the thief: at once two lines arrive, `"type":"channel"` (only v, type, server, sentAt) and `"type":"warning"` (owner UUID, place, thief, seconds left).
- [ ] Walk away until the steal fails: one `"type":"saved"` with `"reason":"left"`. Finish a steal instead: one `"type":"stolen"`.
- [ ] A thief with Shroud in the offhand: nothing arrives until the owner's in-game warning appears; then both lines.
- [ ] A totem without Herald: the `channel` line only, and nothing when the steal ends.
- [ ] Raid two of one player's totems within 30 s: two `channel` lines, one `warning`.
- [ ] Set `discord.serverName = "Frostwarf"`: `"server":"Frostwarf"`; empty: the `storage.serverId`.
- [ ] With `discord.enabled = true` but Redis off: one warning in the log ("no Discord alert can reach the bot"), nothing else.
- [ ] `discord.enabled = false` (the default): nothing on the channel.

## Linking a Discord account (Discord steal warnings, part 3, 2026-10-25)

Covered by GameTests `discord_link_codes_work_once_and_hold_no_discord_details` (codes, replacing, five an hour, linked, unlink, Redis away) and `any_player_reaches_bsp_discord_and_nothing_else_under_bsp` (the command tree). No bot yet: stand in for it with `redis-cli`. Needs `discord.enabled = true`, `storage.mode = "mysql"` and `storage.redis.enabled = true`.

- [ ] As a plain player: `/bsp` tab-completes only `discord`; `/bsp totem owner` is refused. As an operator or BSP moderator every branch still works.
- [ ] `/bsp discord link`: a yellow line with the code in gold, "type /link CODE within 10 minutes", and [Copy]; clicking [Copy] puts `/link CODE` on the clipboard. `redis-cli GET bsp_core:discord:code:CODE` shows your UUID, name, server and expiry; `TTL` about 600.
- [ ] Run link again: a new code; the old key is gone. A sixth code within the hour is refused with the five-an-hour line.
- [ ] `/bsp discord status`: "code CODE waits ... (N min left)".
- [ ] Stand in for the bot: `redis-cli GETDEL bsp_core:discord:code:CODE`, then `SET bsp_core:discord:linked:<your uuid> 1`. `/bsp discord status`: "linked".
- [ ] `/bsp discord unlink` while `redis-cli SUBSCRIBE bsp_core:discord` runs: "Your Discord is unlinked"; the channel shows `{"v":1,"type":"unlink",...}`; the `linked` key is gone.
- [ ] Herald's card (any placed totem, Herald selected): "Discord: not linked" with LINK; click LINK: the code and its minutes on the card and the chat line; after the stand-in link above, within about 5 s the card reads "Discord: linked ✓" with UNLINK; UNLINK puts it back to not linked.
- [ ] Herald's card while Buy is off for coins: the reason on one line, the Discord line under it, nothing overlapping the tier box.
- [ ] `discord.enabled = false`: the card shows only "This server is not linked to Discord"; `/bsp discord link` answers the same.
- [ ] Redis stopped: status says the link cannot be checked; link says the code could not be saved.

## No /bsp recall line for an owner elsewhere (2026-10-25)

Covered by GameTest `a_recall_for_an_owner_elsewhere_waits_without_a_chat_line`. Needs two servers on the network.

- [ ] Owner on server A, their totem with Recall on server B; a thief starts a steal on B. On A the owner sees the red steal warning and no "click here to recall" line.
- [ ] Owner on server B away from the totem: the Recall popup ("Totem under attack") appears as before, after the thief's Shroud and Recall Block.
- [ ] As a plain player, `/bsp recall B` is refused; as staff it still runs.

## The undelivered line at login (Discord steal warnings, 2026-10-25)

Covered by GameTest `a_player_whose_discord_message_bounced_is_told_once_at_login`. Needs `discord.enabled = true` and network storage with Redis; stand in for the bot with `redis-cli`.

- [ ] `redis-cli SET bsp_core:discord:undelivered:<your uuid> 1`, then log in: one yellow line, "Your Discord warning could not reach you: allow DMs from the BSP server ...". The key is gone (`EXISTS` answers 0).
- [ ] Log out and in again: no line.
- [ ] With `discord.enabled = false`: no line, and the key stays.

## Herald in the guide book (2026-10-25)

- [ ] The Upgrade Tree entry, "Base: walls" page: the list includes "Herald: calls you on Discord" and the page does not run over.
- [ ] Powers in Detail: the "Herald" and "Linking Discord" pages read in full, nothing cut off at the bottom.

## Orb colours for the five newest upgrades (2026-10-25)

Covered by GameTest `every_upgrade_orb_has_its_own_colour`. Picked from `tools/preview/orb_colour_concepts.html`, option A.

- [ ] A placed totem with Harvest, Sentinel, Extra Homes, Swift Travel and Herald (`/bsp totem buff <power> <level>`): their orbs are yellow-green, violet, sea green, amber and rose, none of them red, each pale at level 1 and deeper at higher levels.
- [ ] The same totem with Lockpick on a held totem nearby: Lockpick's red no longer has a twin.

## Shop limits and refills (spawn shops task 1: SS-2, SS-3, SS-4, 2026-10-25)

Covered by GameTests `shop_per_player_limits_refill_on_their_own_by_countdown_and_fixed_time`, `shop_sell_limits_cap_sales_per_player_and_for_everyone`, `sell_all_and_sell_here_stop_at_sell_limits_and_hand_back_the_rest` and `rotating_shop_trades_only_the_cards_on_show_and_refills_each_rotation`. The card's look was picked from `tools/preview/shop_limit_concepts.html`, look A. Untested in a client: the corner counts, the dark card and the tooltip lines.

Setup: `/bsp shop create lt_test Limits`, hold 16 cobblestone and `/bsp shop add lt_test 100 20` (index 0), hold a lantern and `/bsp shop add lt_test 40 -1` (index 1).
- [ ] `/bsp shop item lt_test 0 sell 5 3`. Open the shop (`/bsp shop open lt_test`): the cobblestone card's top-right corner reads 3/3 in amber (it has no buy limit; with one, the sell count moves to the top left). Hover it: "You can sell 3 more of 3", "The shop takes 5 more from everyone".
- [ ] Hold 80 cobblestone and shift-right-click the card: the message says 3 lots were sold and the rest is still in your inventory; 32 cobblestone are left; the corner reads FULL in red.
- [ ] Right-click again: "The shop takes no more of that for now." The card is not dark (it can still be bought).
- [ ] A second player sells: only 2 lots go (the shop-wide 5 is used up); the card then shows FULL for them too and the tooltip shows the shop-wide count.
- [ ] `/bsp shop item lt_test 1 stock -1 2 0` then `/bsp shop item lt_test 1 refill stockplayer 2m`: the lantern card reads 2/2 in green; buy two: OUT in red, the card dark, the tooltip "None left to buy for now" and "Refills in 2m". Two minutes later, reopen: 2/2 again.
- [ ] `/bsp shop item lt_test 0 refill sell day 00:00`: the tooltip says "Refills every day at 00:00 (in ...)". `refill sell same` is refused (a shop-wide rule cannot be same); `refill sellplayer same` is taken.
- [ ] Sell Here (with the shop not buy-only): drop 5 lots of cobblestone in after a refill; closing sells 3 and hands 2 back, with the yellow line "Some items reached their sell limit".
- [ ] A rotating shop with three sellable cards and 1 on show: Sell all and the Sell Here box take only the card on show; right-clicking a card of the pool is impossible (it is not on screen) and `/bsp shop sell <id> <index> 1` for one not on show says "That item is not on show this rotation."
- [ ] A Market Stall assigned to a shop whose only card is sell-only with `sell 1 -1`: its stock lamp is green; after one sale it turns red.
- [ ] `shop.timeZone = "UTC"` in the server toml: a `day 00:00` rule's countdown follows UTC midnight.
- [ ] The Workbench's stock refill shows as text (`1h`, `day 06:00`) on the Limits tab and takes one typed the same way.

## Workbench Limits tab (spawn shops, 2026-10-25)

Covered by GameTest `workbench_sets_limits_refills_a_card_and_keeps_rotation_to_rotating_shops` (the fields, the refusal, Refill now, the counts reaching the client). Look A from `tools/preview/workbench_limits_concepts.html`. Untested in a client: everything below.

- [ ] Open the Workbench (`/bsp shop`), pick a shop, click a card: the side panel's heading is two tabs, CARD (lit) and LIMITS. CARD lists lot size, buy price, sell price, currency, instant buy, hidden and opens section, with the item's icon; no stock rows.
- [ ] Click LIMITS: a BUY group and a SELL group, each with Everyone, Each player, Refill and Player refill; nothing runs into the Refill now button or past the panel's foot.
- [ ] Click Everyone under SELL, type 5, Enter: it reads 5 with "5 left" in amber beside it. Type `none` in Each player: it reads none.
- [ ] Click Refill under SELL: while typing, a tooltip lists never, 90m, 12h, 2d, day 06:00, monday 00:00, rotation, same. `monday 00:00` saves; `rotation` on a plain shop gives "Only a rotating shop refills each rotation." in red; on a rotating shop it saves.
- [ ] Sell two lots to the card in its shop, reopen the Workbench: "3 left". Refill now: the message "Every count on this card is full again." and "5 left".
- [ ] Switching tabs while a field is open saves what was typed (as clicking elsewhere does).
- [ ] As a moderator: both tabs show; clicking a row opens no field; Refill now is dim and does nothing.

## Shop counts across the network (spawn shops SS-5 part 1, 2026-10-26)

Covered by GameTest `shop_counts_on_a_network_are_held_in_the_shared_store_before_a_trade`, which runs the rules through a stand-in for the database (one shared map). **The SQL itself, the locking and the Redis notices are untested until this live test** (two servers on the same MySQL and Redis).

- [ ] Start both servers with this jar: the log shows the table `bsp_shop_counts` created, and one server logs "this server's shop counts are now the network's", the other "another server's shop counts were moved first; this server's were dropped". `SELECT * FROM bsp_state WHERE k = 'shop_counts_moved'` names the first.
- [ ] A shop on both servers with a card `/bsp shop item <id> 0 stock 3 2 0`. On server A, buy 2: the corner reads 0/2 for you and 1 left for everyone (tooltip). On server B, a second player opens the shop: the tooltip says 1 left for everyone; they buy 2 and get 1.
- [ ] With the shop open on server B, buy on server A: B's page refreshes on its own within a moment (Redis on). With Redis off it refreshes the next time the page is opened.
- [ ] Two players on the two servers click the last lot at the same moment: only one gets it; the other is told it is sold out. `SELECT * FROM bsp_shop_counts WHERE shop = '<id>'` shows left_lots 0 for the everyone row (`who` empty).
- [ ] A sell limit (`/bsp shop item <id> 0 sell 2 -1`): sell 1 on each server; a third sale anywhere says the shop takes no more.
- [ ] The Sell Here box on a network: drop 3 lots in with 2 left; closing puts everything back in the inventory for a moment and then sells 2; the yellow line says some items reached their sell limit.
- [ ] Stop MySQL (or block it) and buy a limited card: "The shop's records cannot be reached right now; nothing was changed." An unlimited card still sells if the bank answers. Start MySQL again: trades work without a restart.
- [ ] A per-player limit with `refill stockplayer 1m`: buy it out, wait a day (or set the server clock), and the player's row is gone from `bsp_shop_counts` after the daily sweep (five minutes after a start, then every 24 hours).
- [ ] In the Workbench, move a card (or add one before others): the rows of every card that changed place are gone from `bsp_shop_counts`, and those cards show full again.
- [ ] Deleting a shop removes its rows.

## A rotating shop's draw across the network (spawn shops SS-5 part 2, 2026-10-26)

Covered by GameTest `a_rotating_shop_has_one_draw_for_the_network` (stand-in database). The SQL and Redis paths are part of the MySQL live test.

- [ ] Start both servers: the log shows `bsp_shop_draws` created. A rotating shop with 6 cards, 2 on show, interval 1 hour (`/bsp shop edit` → Settings).
- [ ] Open it on server A, then on server B: both show the same two cards. `SELECT * FROM bsp_shop_draws` shows them.
- [ ] Set the interval to 1 hour and wait it out (or move `next_at` into the past in the table with Redis on): open it on either server; within a moment both show the same new two cards, and the other server's open screen changes by itself.
- [ ] A shop that had a draw on server A before this version: after the update, the first open on A puts A's draw in the table; B then shows A's cards.
- [ ] A sell limit with `refill sell rotation` on a card of that shop: sell it out on A; after the next draw both servers show it full again, once.
- [ ] Deleting the shop removes its draw row.

## Rotation at fixed times, no repeats, weights, the announcement (spawn shops SS-6, 2026-10-26)

Covered by GameTest `a_rotating_shop_changes_at_its_fixed_time_without_repeats_by_weight_and_says_so` (the fixed time, the cycle, weight 0, the weights' odds, the line's words, once per draw, switching from an interval, the network's cycle). Looks A of `tools/preview/rotation_concepts.html`. Untested in a client: the Settings lines, the Weight line, the chat line and its hover.

- [ ] Workbench, a rotating shop, Settings: one column in three groups with thin rules (Name to Buy only; Slots shown, Interval, Rotate at, No repeats, Announce; Hours, Opens, Closes, Id); nothing overlaps the hint at the foot. A plain shop has no middle group; a special offer has Discount and Ends in.
- [ ] Rotate at: type `monday 00:00`: the line reads monday 00:00 and Interval adds "(unused)"; `12h` is refused; `none` goes back to the interval. The shop screen's header "rotates in" counts to Monday 00:00.
- [ ] No repeats and Announce toggle on a click.
- [ ] A card's Card tab on a rotating shop has Weight under Opens section; 0 keeps it out of every draw; a plain shop shows no Weight line.
- [ ] Set Rotate at a minute or two ahead (`day HH:MM`), Announce on: at the time, without opening the shop, every player gets one line: gold [Shops], "<shop> now buys <cards>." with the names in aqua, and the next change in grey. Hovering a name shows the item's tooltip. It comes once.
- [ ] On a network: both servers' players get the line once, each from their own server; the draw is the same on both.
- [ ] No repeats with 5 cards and 2 on show over three changes: no card comes back before all five have shown (the third draw shows the one left and one from a new cycle).

## Cards matching by item (spawn shops SS-7, 2026-10-26)

Covered by GameTest `a_card_matching_by_item_takes_used_items_but_keeps_what_an_item_is` (exact card wins, renamed and used items, damaged refused, potions and enchanted books keep their kind, a filled shulker box refused, Sell all and the Sell Here box order, the Workbench line). Untested in a client and with modded items: the tooltip line, the Match line, and real used machines.

- [ ] Workbench, a card's Card tab: Match reads exact; a click makes it item. With a Weight line on a rotating shop, nothing reaches the field at the panel's foot.
- [ ] The card's tooltip in the shop: a grey line "Takes any <item>, used or new (not damaged)".
- [ ] A Mekanism machine used and broken (energy and upgrades in it, its slots empty) sells to an item card made from a clean one. The same machine with items left in its slots: "Empty it first: it holds items."
- [ ] A damaged tool: "That one is damaged; this shop only takes it whole."
- [ ] A shop with an exact card and an item card for the same machine: Sell all puts the clean ones on the exact card and the used ones on the item card.
- [ ] A potion card set to item: a different potion is not taken.

## A note on a card (spawn shops SS-10, 2026-10-26)

Covered by GameTest `a_card_note_is_three_short_lines_that_never_reach_the_item` (three lines, 60 characters, blank lines dropped, saved, sent to the screen, not on the bought item, the Workbench line). Look B of `tools/preview/card_note_concepts.html`. Untested in a client: the tooltip and the Workbench line.

- [ ] Workbench, a card's Card tab: a Note line under Match reads "-". Click it, type `The Challenge buys up to 4 each per week.|Used machines welcome; empty them first.`, Enter: it reads the first line and "(+1)". On a rotating shop the Weight line still sits clear of the field at the foot.
- [ ] Open the shop and hover the card: after its price, limit and refill lines, a blank line, then the two note lines in amber.
- [ ] Buy the item: its own tooltip in the inventory shows no note.
- [ ] `/bsp shop item <id> <index> note none` clears it; the tooltip ends at the shop's lines again.

## Shop import (spawn shops SS-1 part 1, 2026-10-26)

Covered by GameTest `shop_import_checks_the_whole_file_then_creates_or_replaces_shops` (test mode and the report, three shops with every kind of key, replacing with counts starting again, an unknown item refusing the file with nothing changed, coin payouts with and without the flag, a rotation refill off a rotating shop, 22 cards on a page, a path with `..`, the format number). The spawn shops file `BSP-Servers/BSP-Shops/spawn_shops.json` was run through `test` on the game test server: no format errors; only the items of mods that server does not load were refused (all those mods are in the pack). Untested on BSP-Spawn itself and on a network.

- [ ] Copy `spawn_shops.json` to BSP-Spawn's `config/bsp_core/shops/`. `/bsp shop import spawn_shops test`: "Test of spawn_shops: clean." with the shop count; `config/bsp_core/shops/spawn_shops-report.txt` lists every shop and its cards. Any error names the shop, page and card.
- [ ] `/bsp shop import spawn_shops`: "Imported ..." The shops show in `/bsp shop list` and in the Workbench with their sections, prices, limits, notes and rotation settings.
- [ ] A Vendor Post assigned to a shop before a second import of that shop still opens it, with the new cards.
- [ ] On a network: the other server lists the imported shops a moment later; a replaced shop's counts are full on both.
- [ ] From the server console (no player): the same command works and prints the report lines.
- [ ] `/bsp shop import ../server` is refused as not a file name.

## Shop export (spawn shops SS-1 part 2, 2026-10-26)

Covered by GameTest `shop_export_then_import_gives_the_same_shops_back` (a shop with a sub-shop and a rotating child using every key, written, changed, imported back and compared key for key; overwrite; an unknown shop; a path out of the folder). Untested on BSP-Spawn.

- [ ] After importing `spawn_shops`, change a card in the Workbench, then `/bsp shop export spawn_decor decor_backup`: "Exported N shop(s) ..." and `config/bsp_core/shops/decor_backup.json` holds Decor and its five sections, with the change.
- [ ] The same command again: refused, "is there already"; with `overwrite` it writes.
- [ ] `/bsp shop export all everything`, then `/bsp shop import everything test`: clean, replacing every shop.

## Requirements on cards and shops (spawn shops SS-8, 2026-10-26)

Covered by GameTest `cards_and_shops_can_need_a_permission_or_playtime_and_lock_or_hide` (a stand-in for LuckPerms; this server's Time Played). Look C of `tools/preview/locked_card_concepts.html`. Untested: the look in a client, LuckPerms (Forge and Mohist), BSP-RankUp's playtime.

- [ ] `/bsp shop item <id> <index> requires permission bsp.shop.gold reason Gold rank and up`. As a player without the node: the card is dark, reads "Gold rank and up" in amber where the price was, with a grey padlock top right; the tooltip has "Locked: needs permission bsp.shop.gold" in red and "(Gold rank and up)". Clicking it says it is locked. `/lp user <name> permission set bsp.shop.gold true`, reopen: the card is normal and buys.
- [ ] `requires playtime 10`: the card reads "10 h play"; the tooltip shows "Played: X h Y m of 10 h". With BSP-RankUp installed the minutes are RankUp's (the same on every server when its storage is shared).
- [ ] `requires playtime 10 hide`: the card is not on the page at all for a newer player.
- [ ] `/bsp shop set <id> requires permission bsp.shop.gold hide`: the shop is gone from the Portable Banker's Shopping Network list for a player without the node; its Vendor Post says "This shop is not open to you."; with `show` it opens with every card locked.
- [ ] On Mohist with the LuckPerms Bukkit plugin: the same node check works.
- [ ] Without LuckPerms: an operator passes, a player does not.

## Search on the shop screen (spawn shops SS-9, 2026-10-26)

Covered by GameTest `shop_search_sends_the_shops_tree_and_finds_a_cards_page` (the box shows only for trees of more than a page; the tree leaves out section cards, hidden cards and rotating cards not on show, keeps locked shown cards marked; each result's section and path; the page holding a card; the packet). Look B of `tools/preview/shop_search_concepts.html`. Untested in a client: everything below.

- [ ] The Decor shop (after importing the spawn file): a boxed field at the right of the header reads "search..."; "page 1 / N" sits to its left. A small shop (one page) has no box.
- [ ] Click the box and type "oak": from the second letter the grid shows oak cards from every section; the hint at the foot says how many; the page count goes. Typing "e" or other letters goes into the box, not the inventory key.
- [ ] Previous and Next step through the results' pages when there are more than 21.
- [ ] "@create" in a mod shop lists Create's cards; "@create shaft" narrows them.
- [ ] Hover a result: its tooltip ends with "In Decor > Woods" and "Click to open Woods". Click it: Woods opens on the page with that card, outlined in amber for a moment.
- [ ] Escape empties the box (the shop's page is back); a second Escape closes the screen.
- [ ] A card locked by a requirement shows with a padlock and "Locked for you" in its tooltip; a hidden one is not found.
- [ ] In another language, names match as the game shows them.

## Shop report (spawn shops SS-11, 2026-10-26)

Covered by GameTest `shop_report_adds_up_the_bank_logs_shop_trades` (rows naming the shop and item, kept when saved; an older row by name; coins apart; the totals; the sellers; the CSV; the Sell Here box's row per card; the 90-day cap). Untested: the MySQL query and the new `bank_log` columns on a live network.

- [ ] After some trades, `/bsp shop report`: a gold head line, a line per shop (out, in, net, items), "Busiest cards", "Sold most", the total, and the CSV's name. Open the CSV in a spreadsheet.
- [ ] `/bsp shop report 30 spawn_challenge`: only the Challenge; its net is the pieces it put into the economy.
- [ ] `/bsp shop report 500`: says the log keeps 90 days (or `bank.logDays`) and reports that far.
- [ ] On a network: the first start with this jar logs no error for `bank_log` (the two columns are added); a report on one server counts trades made on the others.
- [ ] From the server console: the same lines print.


## Trades when a player leaves, and the Sell Here box at logout (shop code audit, task 1, 2026-10-26)

Covered by GameTests `a_trade_answered_after_the_player_left_takes_and_pays_nothing` (a network sale and buy answered after the player disconnected move nothing and give the lots back; Sell all stops; a buy paid after the player left keeps the items for their next login; a refused credit gives the items and the sell room back) and `the_sell_here_box_is_settled_before_its_player_is_saved_at_logout` (alone the box sells at logout; on a network it hands everything back unsold; it takes no Shatter Totem). Untested: the real timing on the network's MySQL, BSP-InventorySync's save, and a `/server` switch through the proxy.

- [ ] On a network, in a shop with a sell limit on a card: hold a stack, click Sell all and at once type `/server` to another server (or quit). Log back in: either the items are gone and the bank log shows the sale, or the items are still there and the bank shows no sale; never both.
- [ ] The same with Buy: either the pieces were taken and the items are in the inventory (or arrive within half a minute of the next login, with "Items from a shop trade that finished after you left."), or neither.
- [ ] Open the Sell Here box, drop in items the shop buys and some it does not, then quit without closing it. Log back in: alone, the shop's items were sold (bank log) and the rest is in the inventory; on a network everything is back in the inventory and nothing was sold.
- [ ] Try to put a Shatter Totem in the Sell Here box: it does not go in (also not with shift-click).

## The rotating draw: imports, Workbench moves, empty pools (shop code audit, task 2, 2026-10-26)

Covered by GameTests `a_rotating_draw_follows_its_cards_and_starts_again_once_after_an_import` (moving, adding and removing cards keep the same cards on show and in the cycle with no new draw; a replaced shop's draw is announced on this server; on a network a server with the old record neither restores its old draw nor draws, and the server with the new record makes the draw for it), `a_rotating_draw_reads_a_copy_of_the_shop_and_waits_when_nothing_can_be_drawn` (an empty draw is made once, alone and on a network; a card that becomes drawable is drawn at once; a draw made while the Workbench empties the record uses the copy), and the updated `a_rotating_shop_has_one_draw_for_the_network` and `a_rotating_shop_changes_at_its_fixed_time_without_repeats_by_weight_and_says_so`. Untested: the MySQL `for_shop` column on the live network.

- [ ] On a network, the first start with this jar logs no error for `shop_draws` (the column is added).
- [ ] With the Challenge shop's cards on show, move a card in the Workbench (drag it to another place): the same four cards stay on show, on every server.
- [ ] Remove a card that is on show: three stay; the fourth place fills at the next change.
- [ ] `/bsp shop import spawn_challenge` with a changed card list while two servers are up: both show the same new draw, announced on both, and it contains only cards of the new list.

## The shop tree and requirements (shop code audit, task 3, 2026-10-26)

Covered by GameTests `a_shops_requirement_covers_its_sub_sections_and_stays_off_stalls` (a hidden section hides its own sub-sections' cards, the section card to it, and its search results, and does not open; TEST opens it; a shown-locked section's card is locked and pressing it opens nothing for a plain player but opens the wing for a Gold one; a stall with only a hidden card has no stock and no counter item) and `shop_parents_never_loop_and_rotation_rules_keep_a_shop_rotating` (the Workbench refuses a parent loop and a shop under itself; walks up a loop end; the import refuses both shops of a loop; a rotating shop keeps its kind while a card refills each rotation). Untested in a client: everything below.

- [ ] In the Workbench, set shop A's Parent to B, then B's Parent to A: the second says the parent would put the shop under itself, and nothing changes.
- [ ] `/bsp shop set <hall> requires permission bsp.shop.gold show`: as a player without the node, the hall's section cards are dark with "Rank" (or the reason) and a padlock; pressing one says it is locked. With the node they open.
- [ ] With `hide` on a section: its card is not on the hall's page; search in the hall finds none of its cards or its sub-sections' cards.
- [ ] As an admin without the node, the Workbench's TEST on that hidden section opens it, cards shown locked; a section key inside it keeps TEST.
- [ ] A Market Stall or Stall Display on a shop whose only card has `requires ... hide`: the counter and the display stay empty; add an ordinary card and it shows that one.
- [ ] In the Workbench, a rotating shop with a card whose sell refill is `rotation`: changing its kind to shop says to change the refill rule first.

## MySQL locks and trade notices (shop code audit, task 4, 2026-10-26)

Covered by GameTest `a_trade_notice_reads_one_card_and_a_lock_failure_is_tried_once_more` (a trade notice names the card side and player and updates only that; a shop notice reads the whole shop and takes the draw without a lock; a deadlock or lock wait is tried once more, another error and a second deadlock are not). Untested: the SQL itself (`ON DUPLICATE KEY UPDATE`, the session lock wait, the two new reads) and Redis, until the MySQL live test.

- [ ] On a network, the first start logs no error about `innodb_lock_wait_timeout` (with `debug` logging on, no "could not shorten the lock wait" line).
- [ ] Two players on two servers press Buy on the same limited card at the same second, several times: both trades go through (or one says sold out when the stock is gone), never "The shop's records cannot be reached"; the server logs show no deadlock.
- [ ] With the Challenge shop open on server B, sell on server A: B's open screen updates the card's counts within a moment.
- [ ] With MySQL's general log on for a minute of trading: a trade on one server makes each other server run one small `SELECT ... WHERE shop = ? AND card = ? AND side = ? AND who IN ('', ?)`, not a read of the whole shop, and no `shop_draws ... FOR UPDATE`.

## Shop speed and the search (shop code audit, task 5, 2026-10-26)

Covered by GameTest `a_page_asks_a_shops_requirement_once_and_a_search_click_is_checked_without_the_tree` (a card by its place across pages; the search box follows a shop's change; a 40-card locked page asks its permission at most twice when it opens; a search click is found for a sub-section's card, refused for a hidden card, a shop outside the tree and a rotating card not on show, and passes for every card the tree holds). Untested: the method caching with BSP-RankUp and with LuckPerms on Mohist (neither on the test server), and everything in the client below.

- [ ] Search in Decor, close the screen, change a card's price in the Workbench, open Decor again and search: the new price shows.
- [ ] On the Challenge shop's search (if it has enough cards), wait for a change of cards with the screen open, then click a result that is no longer on show: "That card is not there any more; search again." Typing again gives the new results.
- [ ] Typing in the search box on the Defence shop (199 cards) stays smooth.
- [ ] On Mohist with LuckPerms: a shop with a permission requirement opens as quickly as one without.

## Edits, re-imports, text limits, the report (shop code audit, task 6, 2026-10-26)

Covered by GameTests `edits_restart_counts_only_when_what_is_counted_changes_and_a_lot_fits_a_stack` (a note, price or switch keeps the counts; a limit and a match rule by command start them again; lots cut to a stack), `a_reimport_keeps_counts_and_draw_while_the_cards_stay_and_odd_files_are_reported` (the same cards keep draw, sold lots and change date, a card with a new limit starts again, the report says kept; a changed card restarts; odd values, long names and reasons are error lines, case-free keys, section card warning; Workbench and command refuse long text; the report's source), and the updated `shop_import_checks_the_whole_file_then_creates_or_replaces_shops`. Untested: the `bank_log` index on the live MySQL, and the Workbench in a client.

- [ ] Sell to a Challenge card, then change its note in the Workbench: the card's corner count stays as it was. Change its sell limit: it is full again.
- [ ] On BSP-Spawn, `/bsp shop import spawn_challenge` again with one price changed: chat says the Challenge kept its counts and draw; the same four cards are on show and players' counts stand. Change one card's item and import: the counts and draw start again.
- [ ] In the Workbench, type a 65-character shop name: "A shop's name holds up to 64 characters."
- [ ] Set a card's lot size to 64 on ender pearls: it shows 16.
- [ ] On a network with the database stopped, `/bsp shop report`: "The database could not be read for the report" (not this server's figures). On a server alone, the report has the grey line about the newest log rows.
- [ ] The first start on the network logs no error for the `bank_log` index.

## Distant Horizons after a Velocity server switch (2026-10-26)

BSP-Core's client mixin `ClientResetServerDataMixin` keeps the server's entry when Forge Client Reset Packet resets the client on a switch, so Distant Horizons no longer takes the next server for a Replay Mod recording. Checked in a dev client with Forge Client Reset Packet 0.3.1 loaded: both injections land (the save at the head of `handleClear`, the hand-back where `handleReset` stores its server entry). A dev client without that mod reaches the title screen (Mixin skips the missing class with one WARN line), and the GameTest server does not apply the mixin. Untested: a real switch through Velocity.

- [ ] In the client's `Distant_Horizons_server_data/`, delete the `REPLAY` folder.
- [ ] Join through Velocity, then switch backend (`/server <name>` or a portal), more than once and back.
- [ ] No "Replay detected" message after any switch, and no new `REPLAY` folder.
- [ ] LODs are written under `Distant_Horizons_server_data/BSP+Official/...` for each backend.
- [ ] The client's `latest.log` has no mixin error naming `bsp_core.mixins.json`.

## Shop screens at 130%, and their overlaps (2026-10-26)

No GameTest can see a screen: everything here is for the client. The fixes were found by reading each screen's layout against its texts; none has been looked at in game yet.

- [ ] Open a shop, the Sell here box, the Shopping Network, the Workbench, a vendor's, a stall's and a Stall Display's settings: each is about 30% bigger than before, centred, nothing cut off. Clicking keys, cards, list lines, slots and the text boxes hits what is under the mouse; dragging items in Sell here works.
- [ ] In `config/bsp_core-client.toml`, set `[shop] screenPercent = 100`: the screens are their old size. Set 200 on a small window or a high GUI scale: they grow only as far as the window allows.
- [ ] Workbench with no shops: "No shops yet." sits under the Name / Kind / Cards / Network headings, not on them.
- [ ] Workbench item browser: all seven columns sit inside the left screen, clear of the side panel.
- [ ] A card with a long section id or a long note: the Card tab shows it cut with "…", inside the side panel.
- [ ] Type a bad id (or one already used) and press New shop: the red message sits above the ID box, which stays clear.
- [ ] Settings of a rotating shop: change a line; the "Saved" message shows at the foot and the hint is gone until the next page, nothing written over the hours or the id.
- [ ] A special-offer shop with more than a page of cards (search box showing): the SPECIAL OFFER badge sits left of the page count, clear of the box.
- [ ] As an admin at a Market Stall of a shop that buys: seven keys, none touching.
- [ ] Sell a capped card (Sold ... the shop takes no more): the message is three lines at most and clear of the last row of cards.
- [ ] Hover a section card (one that shows "> open"): the tooltip starts with the section's name, then "Click to open this section"; not the item's name and mod.

## Molten metals (Totem Forge, task 1, 2026-10-27)

Covered by GameTest `molten_metals_are_fluids_and_bsp_ores_stay_off_material_tags` (each fluid's source and flowing form carry `forge:molten_<metal>`, the bucket holds the fluid, the block places a source; no `bsp_core` item or block is on a `forge:ingots/`, `nuggets/`, `ores/`, `dusts/`, `raw_materials/`, `storage_blocks/`, `gems/` or `plates/` tag, except the four ingots, the Tetrium Plate and the Tetrium, Magnatite and Illyrium blocks). Untested: everything a client draws.

- [ ] Creative tab: the three Molten buckets sit before the filters, each a vanilla bucket with the metal's colour inside, named "Molten Tetrium Bucket" and so on.
- [ ] Empty each bucket on the ground: it spreads a short way like lava, glows, and its still and flowing surfaces move downward in the metal's colours (Tetrium violet, Illyrium turquoise, Magnatite blue-grey). The bucket picks it back up.
- [ ] Walk into it: you catch fire and take damage, as in lava. A fire-immune mob does not.
- [ ] Pump it with a Mekanism Electric Pump or a pipe into a Mekanism, Thermal or Ender IO tank and an AE2 fluid cell: it is accepted and named Molten Tetrium (or the others) in each.
- [ ] With JAOPCA and Almost Unified in the pack, JEI shows no new Tetrium, Illyrium or Magnatite processing recipes from other mods (no dusts, clumps or doubling).

## Tinkers and Thermal melting (Totem Forge, task 2, 2026-10-27)

Covered by GameTests `molten_tetrium_ore_melts_to_the_crucibles_nuggets` (Raw Tetrium and both ores melt to the crucible's default 4 nuggets, 40 mB, read from the recipe files) and `molten_recipes_load_only_with_their_mods`: without Tinkers or Thermal Expansion none of the 39 recipes loads; with them (`./gradlew runGameTestServer -PpackMods=<the pack's mods folder>`, which loads the pack's own Tinkers 3.12.1, Mantle, Thermal Foundation and Expansion 11.0.1, CoFH Core and JEI) all 24 Tinkers and 15 Thermal recipes load. Checked 2026-10-27: 150/150 both ways. Untested: what the machines actually do with them in a client.

- [ ] Melter or smeltery (lava fuel): Raw Tetrium or Tetrium Ore gives 40 mB of Molten Tetrium (the Tetrium Crucible's 4 nuggets); a Tetrium Ingot 90 mB, a nugget 10 mB. Raw Magnatite or Magnatite Ore gives 30 mB of Molten Magnatite.
- [ ] A Foundry: the same ores give the same amounts, with no by-product fluid.
- [ ] Illyrium Ore, Raw Illyrium, a Dirty Illyrium Ingot and a Charged Magnatite Ingot do not melt anywhere (JEI shows no melting recipe for them).
- [ ] Illyrium Ingot or nugget needs a fuel hotter than lava (1400 °C): the melter on lava does not melt it; blazing blood does.
- [ ] Casting table: gold and sand ingot casts give one ingot per 90 mB, nugget casts one nugget per 10 mB, for all three metals.
- [ ] Thermal Magma Crucible: the same amounts as Tinkers for every item above. Fit an augment (an output or a fluid augment) and check the ore still gives 40 mB or 30 mB.
- [ ] Thermal Blast Chiller with the Chiller Ingot Cast: 90 mB gives one ingot.
- [ ] JEI's Tinkers and Thermal pages show these recipes and nothing else for BSP metals.

## Totem Forge structure (Totem Forge, task 3, 2026-10-27)

Covered by GameTests `totem_forge_forms_round_its_hollow` (11 positions round the controller, the four hollow ones the middle layer; forms when every part is in; the hearths take lava, the intake items) and `totem_forge_needs_its_hollow_empty` (stone in the hollow un-forms it and is named as the problem; clearing it forms it again). The forge does nothing yet: its working is task 6, its formed look task 4. Untested: everything a client draws.

- [ ] JEI: recipes for the Totem Forge, Metal Intake, Forge Hearth, Melt Tank, Pour Head and Forge Cap, as in the mock-up's section 4.
- [ ] The six blocks in the creative tab with the other multiblock parts, each with its own face: the controller's screen, lamps and red button; the intake's blue ring; the hearth's vents and gold socket; the tank's window; the Pour Head's nozzle underneath; the Cap's vents on top.
- [ ] Place the Totem Forge: ghost blocks show the intake behind it, the hearths to its right, and the four top blocks one block higher than the hollow (nothing is drawn in the hollow itself).
- [ ] Sneak-right-click the controller: the Assembly Guide lists the controller, the intake and hearths, then the tanks, Pour Head and Cap, with their tips; no step asks for "Air".
- [ ] Put a block in the hollow and right-click the controller: "Clear the Stone at x y z: that space must stay empty." in red. Take it out: the forge forms.
- [ ] Break a part with a pickaxe: it drops itself. A hoe or bare hand drops nothing.

## Totem Forge formed look (Totem Forge, task 4, 2026-10-27)

`TotemForgeRenderer` draws mock-up A over the hidden parts (GameTest `totem_forge_forms_round_its_hollow` now also checks every part hides once formed). The forge does not work yet, so a real forge shows an empty hollow with empty tanks; **demo mode** (an operator's button on the machine screen, as for the other machines) plays pieces, pour, setting and the finished totem on a 30-second loop. Nothing here has been seen in a client.

- [ ] Build a forge facing each of north, east, south and west: the parts vanish and the whole forge is drawn, the front panel always on the controller's front, the item hatch and fluid flange on the intake's outer side, the gold and orange sockets on the hearths' outer side, the chimney over the back hearth.
- [ ] In daylight and in a dark cave the hull is lit like the blocks around it (not black), and the glows stay bright.
- [ ] Turn on demo mode: pieces appear one by one (base, feet, torso, arms, head, the turquoise core), the tank windows and pillar strips fill, then empty as a stream pours from the nozzle and the mould fills from the bottom; the wheels turn while it pours; the cast turns from orange to gold under steam; the shells fade and a gold totem stands in the hollow; then the loop starts again.
- [ ] The lamps: the first lights green with all eight pieces in, the second yellow once the tanks are full, the third turquoise from the pour on. The screen turns green when the totem has set.
- [ ] Put a block in the hollow: the forge un-forms, the cubes come back and the block is boxed in red.
- [ ] The dial's needle on the back corner follows the tank level; the chimney smokes while there is lava in the forge.
- [ ] Fit an RF upgrade: the hearths' lower sockets go from dim to half-bright, and pulse while RF runs it.

## Totem Mould items (Totem Forge, task 5, 2026-10-27)

Covered by GameTest `mould_pieces_last_three_pours_and_have_recipes` (each piece has 3 pours, one left after two, no enchanting or anvil repair; recipes for the five pieces, the core and the shell load, even without Allthemodium, whose ingots are named by tag). The pieces do nothing yet: going into the hollow and cracking come with the forge's working (task 6). Untested: everything a client draws.

- [ ] Creative tab, after the multiblock parts: Mould Shell, Base, Foot, Torso, Arm and Head Mould, Totem Core.
- [ ] In the hotbar, inventory, hand and on the ground each mould piece is the whole totem in pale see-through grey with its own part in solid ceramic with a dark outline: the base plinth, the left knee, the torso, the left arm and hand, the head. The Totem Core shows the orb in turquoise. Turn the item in hand: the solid part is never hidden behind the ghost.
- [ ] Tooltips: "Pours left: 3 of 3"; the Foot and Arm Mould add "Two go into the Totem Forge's mould, left and right"; the core "Becomes the orb of a forged totem. Every pour uses one."
- [ ] A mould piece cannot be enchanted at a table or with a book on an anvil, and the anvil takes no material to repair it.
- [ ] JEI (in the pack, with Allthemodium): the Mould Shell (two from four Tetrium Plates, four Allthemodium Ingots and a Charged Magnatite Ingot) and each piece's recipe as in the mock-up; the Totem Core from four Illyrium Ingots, two Charged Resonance Crystals, a Nether Star, a Totem of Undying and an Illyrium Core.

## Totem Forge melting and mould (Totem Forge, task 6a, 2026-10-27)

Covered by GameTests `totem_forge_melts_ingots_into_its_tanks` (lava through a hearth; the intake refuses an Iron Ingot; three Tetrium Ingots melt to 270 mB in 3 jobs, 75 mB of lava burned, the shown level rises), `totem_forge_takes_molten_metal_through_the_intake` (Molten Tetrium in; Molten Magnatite stops at its 2,880 mB line; no lava, nothing drains out) and `totem_forge_mould_goes_in_in_order` (the torso refused before the base; base, feet, torso, arms, head, then one core; a second core refused; the core comes out first). No pour yet (task 6b).

- [ ] Pipe lava into a hearth and Tetrium Ingots into the intake (hopper or pipe): they melt one every 2 seconds; the tank windows and pillar strips rise; the chimney smokes. With an RF upgrade and power on a hearth, faster and less lava per ingot.
- [ ] An item that is not on the bill (an Iron Ingot) will not go into the intake or the input slot.
- [ ] A Tinkers smeltery's drain or a Mekanism pipe of Molten Tetrium into the intake fills the Tetrium tank, never past 11,520 mB (128 ingots); the drain backs up once it is full.
- [ ] Allthemodium, Vibranium and Unobtainium Ingots (the pack's) are taken by their tags.
- [ ] Right-click the controller, the intake or a hearth with a Torso Mould first: "The mould takes the Base Mould next." in yellow. Put the pieces in in order: each appears in the hollow with a stone click, "Base Mould in the mould (1 of 8)." in green. The Totem Core goes in last.
- [ ] Sneak-right-click with an empty hand: the last piece comes back to your inventory.
- [ ] Break the controller with pieces in: they drop where it stood, with their pours left unchanged.
- [ ] Change `totem_forge.bill` in the server config (say `bsp_core:tetrium_ingot=4` only) and restart: the forge takes only that.

## Totem Forge pour rules (Totem Forge, task 6b, 2026-10-27)

Covered by GameTests `totem_forge_pour_is_free_without_a_totem` (no pour without the mould or the metal; free and 120 h for a player with no totem; a second forge refuses the same player, the pouring forge refuses another pour, the mould locks; the pour runs to the end and empties the tanks; seven pieces left with two pours each, the core used up; breaking frees the claim) and `totem_forge_pour_costs_coins_with_a_totem` (a carried totem counts; 3 Illyrium coins refused with nothing taken; 4 of 5 paid; 360 h). Untested: the network claim (two servers on the same MySQL) and anything a client draws.

- [ ] Open the forge's screen (task 7's own screen; the old machine screen's POUR key is gone). With the mould incomplete: "The mould is not complete: it takes the ... next." With tanks not full: "The tanks are not full yet."
- [ ] As a player with no totem (steal yours away or use a fresh player), with a full forge, press POUR: "The pour has begun. You own no totem, so it is free, and the totem sets in 5 days." The stream pours for half a minute, the windows empty and the mould fills.
- [ ] As a player carrying or owning a totem, with fewer than 4 Illyrium Coins: the cost message, nothing taken. With 4 or more: "Paid 4 Illyrium Shatter Coin...", "sets in 15 days". Owning two totems costs 8.
- [ ] Start a pour, then fill a second forge and press POUR there: "You already have a totem pouring or setting in another forge." On a network, try the second forge on another server: the same.
- [ ] During or after the pour, a mould piece cannot be put in or taken out ("The metal is in the mould: it stays until the totem has set.").
- [ ] Break the controller after pouring: the pieces drop with one pour fewer (a piece that had one left is gone), no Totem Core, and you can pour again elsewhere.

## Totem Forge setting, take-out and steal (Totem Forge, task 6c, 2026-10-27)

Covered by GameTests `totem_forge_pourer_takes_the_set_totem` (nothing to take before it has set; once set the pourer's click gives a forged, tier I totem owned by them, named Forged Shatter Totem; the forge empties with the seven pieces left, the claim freed) and `totem_forge_set_totem_can_be_stolen` (a stranger's click starts a steal; out of range past the grace it fails; staying for the steal time gives the thief the totem; breaking a set forge drops its totem for the pourer). Untested: the warnings on another server and Discord, and what a client draws. A steal in progress is not kept through a server restart.

To try it without waiting 5 days, an operator can set `freeSetHours` and `paidSetHours` to 0 in the server config: the totem sets as soon as the pour ends.

- [ ] Pour, wait out the setting (or set the hours to 0): the cast turns gold, the shells fade, the screen turns green, and the pourer gets "Your forged totem has set in the Totem Forge at x y z." wherever they are.
- [ ] The pourer right-clicks the forge: "You take the Forged Shatter Totem out of the forge. It is yours." with the totem sound; the item is named Forged Shatter Totem, Tier I, owned by them. Place it and pick it up: still Forged.
- [ ] The hollow keeps the seven pieces (each with one pour fewer; a piece that was on its last pour has cracked with a pot-shatter sound); the core is gone; a new core and full tanks pour again.
- [ ] Another player right-clicks a set forge: "Stealing the forged totem: stay within N blocks of the forge for 150 seconds." The pourer sees the red warning (on another server too) and on Discord if set up. The thief's action bar counts down; walking away shows "Too far from the forge!" and, past the grace, the steal fails.
- [ ] The pourer right-clicks during the steal: they take the totem, and the thief is told "... took the totem out first."
- [ ] A thief who stays to the end gets the totem, owned by them; the pourer is told who stole it.
- [ ] Break the controller of a set forge: the totem drops beside it, owned by the pourer, and only they can pick it up.

## Totem Forge screen (Totem Forge, task 7, 2026-10-27)

Covered by GameTest `totem_forge_screen_keys` (the menu reports the viewer's check from the server; TAKE PIECE OUT hands back the core; POUR starts the pour; the lava gauge's size). Nothing here has been seen in a client.

- [ ] Right-click the controller (empty hand, not sneaking): "> Totem Forge" with a gold frame and the state at top right (melting, ready, pouring, setting, set).
- [ ] MOULD (n OF 8): eight places in two rows; empty ones show a dim ghost of the piece they take, the next one with a gold outline; filled ones the piece (as in the hotbar) with a gold outline. Hover: the piece's tooltip, or "Empty: the ... goes here".
- [ ] METAL: one tube per line of the bill, filling as the metal melts, the frame gold when full, the ingot under each (the pack's Allthemodium metals from their tags). Hover: "Tetrium Ingot: 54 of 128 ingots (4,860 of 11,520 mB)".
- [ ] INGOTS, LAVA and RF slots take what they should; shift-click from the inventory sends ingots and a lava bucket in. LAVA n mB with its gauge.
- [ ] The message line follows the forge: the next piece; "Waiting for metal: ..." with the first three short; free or the price for you; red when you lack the coins or have a pour elsewhere; "Pouring: n%"; "Setting: d h min left of N days. Poured by ..."; set: "Your totem has set..." for the pourer, the steal note for anyone else. Two lines at most, inside the frame.
- [ ] The main key: POUR (free), PAY n AND POUR with the coin icon (greyed without the coins; hover tells the price), POURING and SETTING greyed, then TAKE TOTEM for the pourer and STEAL for anyone else. TAKE PIECE OUT works until the pour and is grey after.
- [ ] As an operator, the demo switch left of the inventory plays the forge's demo loop.
- [ ] Nothing overlaps at the default GUI scale and at the largest that fits.

## Totem Forge guide and viewers (Totem Forge, task 8, 2026-10-27)

`tools/gen_guide_book.py` checks the book as it writes it (every crafting page names a real recipe, no changelog words, short titles); 161/161 GameTests. Nothing here has been seen in a client.

- [ ] Field Guide, Machines: "The Totem Forge" (intro, the 3D build with the hollow left empty and the controller facing you, The metal, The mould, Pouring, Setting and stealing, three recipe pages), "The Totem Mould" (text and four recipe pages). Materials: "Molten Metals".
- [ ] The Shatter Totem's first page: "It cannot be destroyed, and the only way to make another is to pour one in a Totem Forge.", the link opening the forge's entry.
- [ ] The 3D build page: switch to the layered view; the middle layer is empty, Melt Tanks on the left above the controller and intake, the Pour Head over the front hearth.
- [ ] JEI (and EMI): press U on each Totem Forge block, a mould piece, the Totem Core and a Molten bucket: an information page. The Shatter Totem's page says more can only be poured in a Totem Forge.


## Totem Forge steal rules (Totem Forge audit, fix task 1, 2026-10-27)

Covered by GameTests `totem_forge_set_totem_can_be_stolen` (start only within the radius; the timer stops outside it while the grace runs down; the grace refills inside; fails past the grace; the thief is shielded on success) and `totem_forge_steal_follows_the_totem_rules` (no creative thief, no teammate, the channel line and the pourer's direct Discord message, the failure outcome on Discord, a second steal at the same forge announced again, the StealStarted and StealEnded events in order). 162/162 GameTests, twice. Nothing here has been seen in a client or against the real Discord.

- [ ] Right-click a set forge from further than the steal radius: "Stand within n blocks of the forge to steal the totem." and no steal.
- [ ] A teammate of the pourer right-clicks: "You cannot steal from your own team". A creative player: "Creative and spectator players cannot steal a forged totem."
- [ ] A stranger starts a steal: both the thief and the online pourer see the steal bar at the top of the screen, as for a totem steal; walking out of the radius shows the "come back" countdown and the timer stops.
- [ ] Discord (with VA-D1 running): the channel line, and the pourer's direct message for every forge steal; the outcome message when the steal fails or succeeds. A second steal at the same forge is announced again.
- [ ] Break the controller during a steal: the thief reads "The Totem Forge was broken. The steal has failed." and the steal bars close.
- [ ] A successful thief gets the shield (Resistance and Fire Resistance) for the usual seconds.
- [ ] On a network, another server's teleport raid rules treat the forge steal as a steal in progress.

## Totem Forge pour claims (Totem Forge audit, fix task 2, 2026-10-27)

Covered by GameTests `totem_forge_stale_claims_heal_or_clear` (a claim on a loaded spot with no forge, or on this forge with nothing poured, frees itself; one in an unloaded chunk is trusted until `/bsp totemforge clear`) and `totem_forge_network_claim_answers_or_times_out` (with a stand-in network: another server's claim refuses the pour; a second click while waiting asks nothing more; no answer in 100 ticks calls it off and a late answer gives back the row; a claim won starts the pour). 164/164 GameTests twice, and with `-PpackMods`. The real MySQL path (`NetworkStorage.claimState`) has not been run.

- [ ] As an operator, look at a forge's controller (or its intake or a hearth): `/bsp totemforge fill` fills the tubes; after a pour, `/bsp totemforge finish` sets the totem.
- [ ] Pour, then remove the forge without breaking it (a world edit tool, or stop the server and delete its region file); stand at another forge with the spot of the old one loaded: POUR works, the old claim freed. With the old spot unloaded: "already pouring" until `/bsp totemforge clear <player>`.
- [ ] Create: a mechanical piston or bearing will not pick up the Totem Forge controller.
- [ ] Two servers with MySQL: pour on server A, switch to B and POUR at a ready forge: "already pouring". Take the totem out on A, then POUR on B works. With the database stopped, POUR shows "Checking the network..." and after 5 seconds "The network did not answer, so nothing was poured."

## Totem Forge intake and bill (Totem Forge audit, fix task 3, 2026-10-27)

Covered by GameTests `totem_forge_intake_takes_only_what_it_needs` (200 mB short: the intake takes 3 of 64 Tetrium Ingots; the last melts though only 20 mB fits; a full tank takes no more and the slot is free for Magnatite, up to its 32; a mould piece with no pours left is refused), `totem_forge_bill_leaves_out_lines_it_cannot_use` (counts of 0 or over 99,999, a missing item and an empty tag left out; good item and tag lines kept) and the bill check in `totem_forge_melts_ingots_into_its_tanks`. 166/166 GameTests twice, and with `-PpackMods`. The Totem Forge tests run in the default batch again (2026-10-28): the plasma and cable tests that failed beside them were tests that started before their chunks ticked, which `GameTestInfoMixin` now prevents (see below). Nothing here has been seen in a client.

- [ ] A hopper over the Metal Intake with 64 Tetrium and 64 Magnatite Ingots: Tetrium goes in only up to what its tube still needs, then Magnatite follows; nothing is left stuck in the INGOTS slot.
- [ ] Shift-click a stack of an ingot whose tube is full into the forge: it stays in your inventory. During a pour or setting, no ingot goes in.
- [ ] Pipe Molten Tetrium until its tube is within 90 mB of full, then put in one ingot: it melts and the tube is full.
- [ ] In a pack without Allthemodium, the screen shows five tubes and the log warns once for each line left out; the forge can pour.
- [ ] After the update, `serverconfig/bsp_core-server.toml`'s `totem_forge.bill` comment is rewritten (Forge may keep a backup of the old file); the values are kept.

## Totem Forge clicks and screen state (Totem Forge audit, fix task 4, 2026-10-27)

Covered by GameTest `totem_forge_set_forge_takes_only_an_empty_hand` (a port's update tag carries its controller; on a set forge a held block on the controller opens the screen and on a port passes on, with no steal; an empty hand on a port starts the steal; TAKE TOTEM works with a block in hand and ends the steal; a set forge with a broken hearth still reads "set" and its totem still comes out). All Totem Forge GameTests now run in their own batch, `totem_forge`: the default batch had grown big enough that its late plasma and cable tests started too late (see the fix task 3 section). 167/167 GameTests twice, and with `-PpackMods`. Nothing here has been seen in a client.

- [ ] Right-click the Metal Intake or a Forge Hearth with a mould piece: it goes in on the one click, the arm swings once, and an off-hand piece does not follow it.
- [ ] On a set forge, right-click a hearth holding a block: the block is placed (not into the hollow, which would break the structure, but on another face); holding a wrench, the wrench works. No steal starts and the pourer is not warned.
- [ ] On a set forge, right-click the controller holding anything: the screen opens; TAKE TOTEM (pourer) or STEAL (anyone else) does what an empty-handed click does.
- [ ] Break a hearth of a set forge: the screen reads "set", the key is TAKE TOTEM or STEAL, and the totem comes out. A pouring or setting forge with a broken part reads "pouring" or "setting", not "unformed".
- [ ] The Field Guide's "Setting and stealing" page says to right-click with an empty hand.

## Totem Forge setting notice and countdown (Totem Forge audit, fix task 5, 2026-10-27)

Covered by GameTests `totem_forge_ledger_tells_the_pourer_once` (the ledger keeps the set time from the end of the pour, tells the pourer of a totem set in an unloaded forge, only once, and forgets the time with a cleared claim; a forge that sees its totem set tells them itself and the ledger knows) and `totem_forge_screen_counts_down_by_the_server_clock` (a screen that has heard nothing reads UNKNOWN, not FREE; the minutes left come from the server and survive the two 15-bit halves menu data needs). `totem_forge.lavaTank` is now at most 32,000 mB (an existing config above that goes back to 8,000 with a warning from Forge). 169/169 GameTests twice, and with `-PpackMods`. Nothing here has been seen in a client.

- [ ] Set `freeSetHours = 1`, pour, walk far enough away that the forge's chunk unloads (or log out). Within a minute of the hour: "Your forged totem has set at x y z" (on another server through the network, or at the next login with network storage on). Come back: no second message.
- [ ] Pour with `freeSetHours = 0`: the message comes once, at the end of the pour.
- [ ] Set the computer's clock an hour wrong, open a setting forge's screen: "Setting: ... left" matches the server, not the computer.
- [ ] Open a ready forge's screen on a slow connection: the POUR key is never lit gold before the forge's own answer arrives (it stays grey, then lights if the pour is free).

## Totem Forge ownership and coins (Totem Forge audit, fix task 6, 2026-10-27)

Covered by GameTests `totem_forge_counts_every_totem_the_player_owns` (a totem on the cursor, owed here, lying dropped and reporting, held for a transfer; a long-silent dropped sighting and a stone do not count; a totem counts once when back), `totem_forge_pour_takes_any_coins_by_value` (seven Netherite Coins are short of four Illyrium Coins' worth; ten pay with eight and leave two) and `totem_forge_network_owed_totems_count_and_never_surprise` (with a stand-in network: a totem waiting in the network turns a free pour into a paid one, so nothing is poured or taken and the row is given back; pressed again at the price shown, it pays and pours). GameTest `totem_forge_pour_costs_coins_with_a_totem` still holds. 172/172 GameTests twice, and with `-PpackMods`. The real MySQL count (`MySqlStore.countPendingTotems`) has not been run.

- [ ] Own one totem, carry 8 Netherite Coins and no Illyrium: the screen offers PAY 4 AND POUR; pressing it takes the 8 Netherite Coins. With 3 Illyrium and 2 Netherite Coins (64 units): it takes them all. With more than enough in mixed coins, the change comes back in coins.
- [ ] Hold your only totem on the cursor in the forge's screen: the pour is not free.
- [ ] Drop-test: with your totem lying on the ground (before it places itself), the pour is not free.
- [ ] Two servers with MySQL: switch servers with a totem and press POUR at a ready forge at once on arrival: if the totem has not been handed back yet, "Counting the totems on their way to you, you own 1: the pour costs 4 Illyrium Shatter Coins now. Press POUR again to pay it." and nothing is taken.

## Molten metals in the world (Totem Forge audit, fix task 7, 2026-10-27)

Covered by GameTest `molten_metals_pour_from_dispensers_and_cool_in_water` (a powered dispenser pours a Molten Tetrium bucket into a source and keeps the empty bucket; a molten source placed against water becomes Obsidian, a flowing block Cobblestone). 173/173 GameTests twice, and with `-PpackMods`. The Thermal augment check (decision D6) is still the owner's, in game. Nothing here has been seen in a client.

- [ ] A dispenser with a Molten Magnatite bucket, powered: a source in front, an empty bucket left; powered again with the empty bucket facing the pool: it fills.
- [ ] Pour water next to a Molten Illyrium pool: the source turns to Obsidian with lava's hiss. Water reaching a flowing edge turns it to Cobblestone. Pour the metal next to standing water: the same.
- [ ] Field Guide, Materials, "Molten Metals": the new "Spills" page.
- [x] (D6) Augments in Thermal's Magma Crucible and Blast Chiller don't multiply molten metal or ingots: settled 2026-12-27 from Thermal's code, no check in game needed.

## Totem Forge efficiency and hygiene (Totem Forge audit, fix task 8, 2026-10-27)

Covered by GameTest `totem_forge_intake_gives_up_empty_buckets` (a lava bucket goes in through the intake and never comes back out full; once emptied, a pipe takes the bucket; no RF bar without an upgrade). The other changes are not rules: the forge sends its data to clients without a block update (mould pieces, tank windows, the pour, the setting's steps), saves once a second while pouring and only at the setting's 0.2 % steps while setting; the renderer's fixed arrays are made once; `CORE` and `PLACES` name the mould's places; `build.gradle` finds the pack's jars by name. 174/174 GameTests twice, and with `-PpackMods` (now found by name); `./gradlew build` rebuilt `build/libs/bsp-core-1.6.2.jar` and the slim jar. Nothing here has been seen in a client.

- [ ] Put mould pieces in and pipe metal into a forge while standing beside it: the pieces and tank windows still update at once, and there is no stutter (the chunk is no longer redrawn each time).
- [ ] The empty INGOTS, LAVA and RF slots show a faint Tetrium Ingot, lava bucket and RF upgrade, with their hints on hover.
- [ ] Fit an RF upgrade and power a hearth: a thin gold bar under the lava gauge fills; hover: "RF buffer: n%".
- [ ] A hopper feeding lava buckets into the Metal Intake and a hopper under it: the forge keeps taking buckets, the empty ones come out.

## Create cannot move a placed totem (2026-10-27)

`data/create/tags/blocks/non_movable.json` now holds the placed Shatter Totem as well as the Totem Forge controller. Covered by GameTest `create_cannot_move_totems_or_the_forge` (both blocks carry the tag). 175/175 GameTests twice. Not seen with Create in a client.

- [ ] Build a mechanical piston or bearing contraption with a placed Shatter Totem glued to it: assembly fails at the totem (Create names the block it cannot move), and the totem stays where it was, owner and upgrades unchanged.
- [ ] The same with a Totem Forge controller.

## Marketplace rules (Trade Post task 1, 2026-10-27)

Written before the Trade Post existed, so these checks use the operator commands (they still work); the same steps on the Trade Post screen are under "The Trade Post screen". Covered by GameTests in batch `trade_post`: `market_listing_charges_the_tax_and_refuses_what_it_must` (totems, Totem Cores and a shulker box holding a core refused and handed back; empty lots, too many stacks and a price of 0 refused; the 5% tax paid into the lottery pot at listing, rounded up; the 10-lot limit; no lot without pieces for the tax), `market_buying_moves_pieces_tax_and_items_once` (own lot refused; too few pieces moves nothing; a purchase pays the seller the price and the pot both taxes; an offline buyer's stacks wait in the Collect box; a second buyer gets nothing; one `MarketEvent.Sold`; a payment that fails after the lot was taken puts it back), `market_cancel_and_expiry_send_the_lot_to_collect` (only the seller cancels; the tax is not refunded; a lot past its end cannot be bought and the sweep moves it to Collect, not a moment early; collecting into a full inventory leaves the rest in the box), `market_ledger_keeps_lots_and_collect_boxes_through_a_save`. 179/179 GameTests twice. Single server only: the network store is task 2. Not seen in a client.

You need two accounts (an operator and a second player, or two operators).

- [ ] Operator A holds 64 Diamonds: `/bsp market sell 1000`. Chat names the lot id and "tax paid 50"; the hand is empty; `/bank` shows a TAX line of -50; `/bsp market pot` has risen by 50.
- [ ] `/bsp market list`: the lot, its id, "ends in 6 d 23 h".
- [ ] Hold a Shatter Totem, then a Totem Core, then a shulker box with a Totem Core inside: `sell 100` is refused each time and the item is back in the inventory; nothing is charged.
- [ ] `/bsp market buy <id>` as A: "That is your own lot."
- [ ] Player B with at least 1,050 pieces (an operator for now): `/bsp market buy <id>`. B's inventory gets the Diamonds; B's bank shows a MARKET line of -1,050; A gets "your lot … sold to B for 1,000 pieces" and a MARKET line of +1,000; the pot has risen by another 50.
- [ ] `buy <id>` again: "That lot is no longer on the market."
- [ ] A lists again and logs out; B buys it; A logs in: "While you were away: 1 market sale(s), … pieces in all."
- [ ] A lists a lot, then `/bsp market cancel <id>`: "its items wait in A's Collect box"; `/bsp market box A` lists them; A's listing tax is not given back; A `/bsp market collect` gets them back. With a full inventory, the rest stays: run `collect` again after making room.
- [ ] Set `market.listingDays` to 1 in the server config, list a lot, wait a day (or move the server clock): within 30 seconds of the end A is told it ran out and it waits in the Collect box.
- [ ] Add `"minecraft:elytra"` to `market.refusedItems`, reload, try to list an Elytra: refused.

## The marketplace across the network (Trade Post task 2, 2026-10-27)

Covered by GameTests in batch `trade_post`, with an in-memory database shared by two market copies standing in for two servers: `market_network_two_servers_share_lots_and_sell_each_once` (a lot listed on A is seen on B; the tax moves in the database and A's bank copy follows; Ari on A and Bea on B buy at the same moment while B has not heard of the sale: the database sells it once, Bea pays nothing and B drops the lot; Ari collects the stacks on the other server; an ended lot swept by both servers reaches the Collect box once) and `market_network_failures_and_late_answers_move_nothing_twice` (database down: a listing charges nothing and hands the stack back, a purchase stays unbought, a collect takes nothing; a late answer decides nothing until it arrives; a Collect box that cannot be written waits on the server, shows in the box, and is written at the next refresh). 181/181 GameTests twice. **The real MySQL transactions and the Redis notices are untested here** (no database on this machine); the in-game checks below need two servers on the network database. Not seen in a client.

- [ ] Start both servers: each log has "connected to MySQL"; the database has the tables `market_lots` and `market_collect` and a `bank_accounts` row named "Lottery pot" with 0 pieces.
- [ ] On server 1, operator A: `/bsp market sell 1000` with 64 Diamonds in hand. On server 2, `/bsp market list` shows the lot within a second with Redis (within a minute without). The `market_lots` table has its row; A's `bank_accounts` row is 50 lower; the pot row is 50 higher.
- [ ] On server 2, player B: `/bsp market buy <id>`. B gets the Diamonds; A (on server 1) gets the "sold" message; the row is gone from `market_lots`; balances in the database: B -1,050, A +1,000, pot +50. `/bank` on both servers shows the new balances.
- [ ] Race: list a lot, then have B on server 2 and C on server 1 run `/bsp market buy <id>` as close together as you can. One gets it; the other is told it is no longer on the market and their balance is unchanged.
- [ ] A cancels a lot on server 1, then on server 2 `/bsp market box A` lists its items and A `/bsp market collect` there gets them.
- [ ] Stop MySQL while both servers run: `/bsp market sell 100` hands the stack back with "The market could not be reached"; `/bsp market buy <id>` leaves the lot listed; nothing is charged. Start MySQL again: everything works without a restart.
- [ ] Set `market.listingDays` to 1 on both servers and let a lot end: the seller's Collect box gets its items once (one row per stack in `market_collect`), not twice.

## Live trades, the rules (Trade Post task 3, 2026-10-27)

Server side; the checks in game are under "The trade screen" (task 8). Covered by GameTests in batch `trade_post` with mock players: `trade_requests_last_30_seconds_one_at_a_time` (only players at a Trade Post ask and are asked; no asking yourself; one request out; declining ends it; it runs out after 30 s; a busy player cannot be asked; the trader list shows the others with busy marks, never yourself; leaving ends the trade), `trade_any_change_drops_both_ready_and_the_countdown_locks` (shift-click into the offer; the other side sees it and cannot take it; totems and Totem Cores refused; pieces checked against the bank at READY; a change of pieces or items turns both lights off; the countdown locks slots and pieces; un-ready stops it; a change forced in during the countdown stops it; chat cleaned of formatting codes and capped at 120), `trade_completes_after_the_countdown_and_moves_items_and_pieces` (not a tick before 5 s; items and 250 pieces cross over; one `TradeEvent.Completed`), `trade_space_is_worked_out_and_nothing_moves_when_short` (stacking onto a part stack counts; a player with room for 1 of 3 stacks: nothing moves, both lights off, the note names the room), `trade_cancel_gives_the_items_back_and_drops_what_does_not_fit` (leaving gives both offers back, what does not fit drops at the feet; more than 8 blocks from the post closes the menu and cancels). 186/186 GameTests twice.

## Live trades across the network (Trade Post task 4, 2026-10-27)

Server side; the checks in game, on two servers, are under "The trade screen" (task 8). Covered by GameTests in batch `trade_post`, with two trade hubs as servers s1 and s2 on a loopback link that can lose messages and an in-memory database: `trade_across_servers_hands_over_once` (Ann on s1 sees Ben on s2, asks, Ben accepts on s2; offers and pieces cross the link; the countdown locks both sides; the hand-over moves 64 Diamonds one way, 3 Emeralds and 200 pieces the other, once; no escrow or pending left), `trade_across_servers_checks_room_on_the_other_server` (Ben's full inventory: nothing goes into escrow, both offers stay, the note names his room), `trade_across_servers_gives_everything_back_when_a_server_goes_quiet` (Ben's offer in escrow, then the link goes down: s1 decides the attempt aborted and gives Ann her Diamonds back; s2 reads the outcome itself and gives Ben his Emeralds back; nothing doubled or lost, no pieces moved), `trade_across_servers_finishes_when_the_done_message_is_lost` (s1 finishes, the "done" message is lost: s2 reads "done" from the database and delivers Ben's Diamonds once; the sweep sends escrow left from an old attempt back to its owner). 190/190 GameTests twice. **The real MySQL transactions and Redis messages are untested here**; the player checks come with the screen (task 8). Known window: if a server stops in the half-second while a one-server trade's pieces are moving on the network, the pieces may move without the items.

## The Trade Post block (Trade Post task 5, 2026-10-27)

Covered by GameTests in batch `trade_post`: `trade_post_stands_as_four_parts_facing_the_placer` (four parts facing the placer, the wing to the clockwise side, each finds the controller, only the controller has a block entity, light 7; a block in the way refuses the place), `trade_post_falls_together_and_lets_its_traders_go` (a player cannot break it; one part removed takes the other three; broken while two players trade at it, the trade ends, the items come back, nobody is left at the post), `trade_post_keys_open_their_page_whichever_way_it_faces` (each key's middle opens its page in all four facings; the screen and the drawer bay open MARKET). 193/193 GameTests twice. The baked model was checked from its JSON in a three.js view (the deck slopes up toward the screen); not seen in a client.

- [ ] Creative, as an admin: the Trade Post is in the BSP tab. Place it facing north, east, south and west: the screen faces you each time, the desk is on the lower two blocks and the monitor above; it stands two wide, with the second column on your left.
- [ ] Try to place it where any of the four places is taken: nothing is placed.
- [ ] Survival (not an admin): it cannot be mined; TNT next to it leaves it standing; a piston cannot push it.
- [ ] As an admin, break the upper left part: all four parts go, nothing drops.
- [ ] Right-click each of the four keys on the sloped deck: the Trade Post screen opens on MARKET, SELL, COLLECT, and the market for TRADE, as they sit left to right. Right-click the screen, the drawer bay or the side: MARKET.
- [ ] At night it gives off a little light; the drawer bay's amber strip, the kick plate stripes and the key lamps are bright.
- [ ] The inventory icon shows the whole desk, not cut off.

## The Trade Post renderer (Trade Post task 6, 2026-10-27)

Covered by GameTest `trade_post_shows_who_uses_it_and_who_trades` (the controller shows two players at the post, then the two names of their trade, the update tag carries both, and everything clears when they leave). The drawing itself cannot be checked headless: **not seen in a client**. 194/194 GameTests twice. Until the screen exists (task 7) a player cannot join a post in game, so the "at this post" and trading states can only be seen once that lands; the idle look can be checked now.

- [ ] An empty post: the screen shows TRADE large and the server's name (or LOCAL) under it with a blinking cursor, in green phosphor, readable from the front (not mirrored), inside the recess.
- [ ] The four key names sit on the sloped keys, lit amber, readable from in front of the desk, MARKET on the left to TRADE on the right, matching what each key opens.
- [ ] The scales stand on the desk in front of the monitor, leaning slightly to one side, a cyan gem in the left pan and two coins in the right; the chains reach the pans.
- [ ] Two round bumpers on the desk's front corners; three coins in the small tray on the left of the desk.
- [ ] The two beacons on the back corners of the hood glow amber and stand still.
- [ ] Place the post facing each of the four ways: every part of the drawing turns with it.
- [ ] At night, the drawing is lit by the air in front of the post (not black), and the screen, key names, gem and beacons glow.

## The Trade Post screen (Trade Post task 7, 2026-10-27)

Covered by GameTests in batch `trade_post`: `trade_post_menu_lists_from_its_slots_and_gives_back_on_close` (shift-click into the lot places, a Totem Core stays out, no price is refused with the stacks back in the places, a listing empties them, closing gives back what is left) and `trade_post_view_searches_sorts_and_shows_traders` (newest, cheapest and dearest first; the search finds item and seller names; the traders and a request with its seconds left reach the view). 196/196 GameTests twice. The screen is **not seen in a client**.

You need two players (an admin to place the post; players need nothing else).

- [ ] Right-click the four keys: the screen opens on MARKET, SELL, COLLECT, and MARKET for TRADE. Anywhere else on the post: MARKET.
- [ ] MARKET with nothing listed: "Nothing is for sale yet." Use SELL to list a lot (below), then MARKET shows its card: the item's picture and count, the price, the name and "0 m", marked YOURS for you.
- [ ] Type in the search box: the cards narrow down as you type (item names, and the seller's name). The sort key cycles NEWEST, CHEAPEST, DEAREST. With more than nine lots, the mouse wheel scrolls.
- [ ] Click a card: the lot page shows every stack (hover for the tooltip), the price, the tax, what you pay and your balance. On someone else's lot BUY buys it and the message line says so; with too few pieces the key is dimmed. On your own lot, CANCEL LOT: the message says its items wait in your Collect box.
- [ ] SELL: the screen grows to show your inventory. Shift-click or drag up to 9 stacks into the lot places; a Shatter Totem or Totem Core will not go in. Type a price: the tax line shows what you pay now and what the buyer pays. LIST LOT lists it; the places empty. Leave stacks in the places and close the screen: they are back in your inventory.
- [ ] COLLECT: the box's stacks (hover for tooltips) and COLLECT ALL; with a full inventory the rest stays and the message says so. The tab shows how many stacks wait.
- [ ] Two players open a Trade Post (the same or another one, or another server): each sees the other at the right, with the server name. Pick the name, press TRADE: the other gets the request card with ACCEPT, DECLINE and the seconds counting down; the asker's key reads TAKE BACK. DECLINE: the asker is told. Let it run out: the asker is told no answer came.
- [ ] Walk more than 8 blocks away with the screen open: it closes.
- [ ] A small window or a high GUI scale: the screen shrinks to fit.

## The trade screen (Trade Post task 8, 2026-10-27)

Covered by GameTests in batch `trade_post`: `trade_screen_state_follows_the_trade` (each side's view: pieces, READY lights, the stage, the 5 s countdown, locked, the balance, chat lines; the menu locks the slots) and `trade_screen_works_on_the_other_server_too` (the other server's menu shows the asker's items, the view names the running server, locks during the countdown). 198/198 GameTests twice; `./gradlew build` rebuilt `build/libs/bsp-core-1.6.2.jar` and the slim jar with this uncommitted work. The screen is **not seen in a client**, and the two-server trade has not run against a real network.

Two players at Trade Posts (one server first, then two servers of the network).

- [ ] A asks B, B presses ACCEPT: both screens switch to the trade screen; the title names the other player and their server.
- [ ] A shift-clicks Diamonds into the left places: they appear at the right of B's screen at once; B cannot take them. A Shatter Totem or a Totem Core will not go in.
- [ ] B types 250 in the pieces box and clicks away (or Enter): A sees PIECES 250 on the right. B types more pieces than B has and presses READY: "does not have the pieces" on the status screen.
- [ ] A presses READY (the key turns green, B's right key says READY), then B changes the pieces: both READY lights go off and the status screen says an offer changed.
- [ ] Both press READY: five pips light and go out one a second, "Trading in n s"; the places are locked. A presses READY again: the countdown stops.
- [ ] Let the countdown run out: the items and pieces cross over; both are back on the Trade Post screen; `/bank` shows the trade lines.
- [ ] Fill B's inventory first: at the end, "B has room for n of m stacks", nothing moved, both lights off.
- [ ] Type in the chat box and press Enter: the line shows on both screens, and in the server log.
- [ ] Press Escape mid-trade: the trade ends for both, the items go back; the other player is back on the Trade Post screen.
- [ ] A small window or a high GUI scale: the screen shrinks to fit.

## The Portable Banker's market (Trade Post task 9, 2026-10-27)

Covered by GameTests in batch `trade_post`: `portable_market_unlock_is_bought_once_with_coins_and_cleared_at_season_end` (no coins or the wrong tier is refused, 12 Netherite are taken once, a second unlock is refused, the Shopping Network stays locked, the flag survives a save and a copy, the season reset clears it alone or with the Shopping Network), `portable_market_opens_only_with_the_unlock_and_keeps_out_of_the_trader_list` (locked, nothing opens; unlocked, the market opens with no post; the player is not listed and cannot be asked; the portable view carries no traders or requests) and `portable_market_keys_are_refused_without_the_unlock_and_work_with_it` (locked, BUY, LIST, COLLECT and CANCEL close the screen, nothing is bought or listed and the lot places go back; unlocked, BUY buys and LIST lists; ASK is refused without a post). 201/201 GameTests twice. The screens are **not seen in a client**; the `remote_market` column has not run against a real MySQL.

One player with a Portable Banker and at least 12 Netherite Shatter Coins; a second player with a lot listed helps.

- [ ] Open the Portable Banker: under PAY PLAYERS and TRANSACTION LOG, after a gap, SHOPPING NETWORK (or UNLOCK NETWORK) and UNLOCK MARKET. The account page says "Shopping Network: ..." and "Market: locked. Unlock with 12 Netherite coins." in place of the coins hint. At a Bank the page still shows the coins hint and no market key.
- [ ] UNLOCK MARKET with fewer than 12 Netherite coins: "Unlocking the market costs 12 Netherite coins. Carry them." Nothing is taken. With them: "Market unlocked...", 12 coins gone, the key reads MARKET, the line "Market: open", and TRANSACTION LOG has a "Market unlocked" line. The Shopping Network is still locked if it was.
- [ ] MARKET: the market screen opens with no traders band, the cards four across over the whole screen, the sort key at the right of the search box. Search, sort, a lot page with BUY, SELL with your inventory and LIST LOT, COLLECT and COLLECT ALL all work as at a Trade Post. The x key closes it.
- [ ] Another player at a Trade Post does not see you in their list while you have the Portable Banker's market open.
- [ ] Log in on another server of the network: the Portable Banker shows MARKET without paying again.
- [ ] With the market open, an operator runs `/bsp bank remote reset`: within a second the screen closes with "The market on your Portable Banker is locked...", anything in the lot places is back in your inventory, and the account page reads UNLOCK MARKET again (on another server of the network, at the next login or account refresh).
- [ ] `/bsp bank remote <player> market on` and `off` switch it for one player, with a line in chat.
- [ ] MySQL: after the first start with this version, `bank_accounts` has the column `remote_market` (0 for everyone); after an unlock it is 1 for that player; after the reset 0 again.

## The Market Board (Trade Post task 10, 2026-10-28)

Covered by GameTests in batch `trade_post`: `market_summary_follows_listings_sales_cancels_and_expiry` (newest first, each lot's first stack, stack count, seller and listing time; a listing, a sale, a cancel and a lot past its end each change it and it is sent once per change; capped at 60 with the newest kept) and `market_board_lines_and_the_board_line_note` (lines made the old ways have no note, `withNote` keeps the rest; the Market Board's lines: the first item as the icon, count and name with "+2 more", the price, an age note). 203/203 GameTests twice. The board is **not seen in a client**; the drawing (the note in all three looks, the Tiles scroll) is untested.

An admin with a Score Screen (best 4 by 3 panels or bigger) and a few lots on the market.

- [ ] Open the screen's settings: the Board row has "Market Board". Pick Show: Board, then Market Board: the look switches to Tiles. The screen shows a tile per lot: the item, the price large, "64 Oak Log +2 more" and "3 h ago" under it, newest first.
- [ ] List a lot at a Trade Post: within a second or two it appears first on the board. Buy one, cancel one: they go. A lot running out goes too.
- [ ] More lots than fit: the tiles scroll up slowly at the screen's speed; speed 0 holds still on the first rows.
- [ ] Switch the look to Ledger: one row a lot, icon, count and name, the age in small grey just before the price. Side: the leaderboard at the left and the Market Board in the column at the right, ages before prices.
- [ ] Rotate with the default pages: the Market Board is one of the pages. A screen with a saved list of pages does not gain it until it is ticked.
- [ ] On a network, list a lot on another server: the board on this one shows it within a second with Redis (within a minute without).
- [ ] Log out and in: the board is filled at once.
- [ ] The shop settings' style chips: the third reads "Market Stall style (comes later, draws as Cash Machine)".

## The guide, the recipe viewers and the line as a whole (Trade Post task 11, 2026-10-28)

No new server rules; 203/203 GameTests twice after the guide and info pages. The book was regenerated with `tools/gen_guide_book.py` (40 entries; `docs/GUIDE_BOOK_TEXT.md` has the text). **Not seen in a client.** The whole Trade Post line (tasks 1 to 11) is the sections from "Marketplace rules" to here; none of it has been seen in a client, and the MySQL tables (`market_lots`, `market_collect`, `trade_escrow`, `trade_outcomes`, the `remote_market` column) and the Redis kinds `market` and `trade` have not run against a real network.

- [ ] Field Guide, Shatter Coins: "The Trade Post" (its 3D page shows the whole desk, turnable; the links to the market and to trading open them), "Trading with Players", "The Market", "Market on the Go". The text matches what the screens do (30 s requests, 12 places, 5 s countdown, 9 stacks, 10 lots, 7 days, 5% each side, 12 Netherite coins).
- [ ] JEI and EMI: the Trade Post's information page (uses, recipe lookup on the item).
- [ ] The Portable Banker's tooltip has a fourth line about the market.

## The connection settings leave the synced config (Trade Post audit, fix task 1, 2026-10-28)

Covered by GameTest `network_settings_move_out_of_the_server_config_and_passwords_never_reach_the_log` (the database settings and the password move to the network file and are cleared in the server config; a value already in the network file wins; the log line names what moved and never a password; a second start moves nothing; the old field names BSP-InventorySync reads still answer, with the moved values). 204/204 GameTests twice. Checked in the dev run: `run/config/bsp_core-network.toml` is written, and the world's `bsp_core-server.toml` shows the moved keys with their defaults. **Not tried on a real network yet.**

On one network server first, then the others:

- [ ] Before updating, note that `serverconfig/bsp_core-server.toml` has the real `[storage]` host, user and password (and `[storage.redis]`).
- [ ] Start with the new jar: the log has "the network connection settings were in bsp_core-server.toml ... They are now in config/bsp_core-network.toml" with what moved and no password. Then "connected to MySQL" and Redis as before.
- [ ] `config/bsp_core-network.toml` holds the host, user and both passwords; in `bsp_core-server.toml` those keys are back to their defaults (password empty).
- [ ] Restart: no "moved" warning this time; it still connects.
- [ ] `/bsp storage test` reports the database and Redis.
- [ ] With BSP-InventorySync (`storage.useBspCoreDatabase = true`): its start line still names BSP-Core's database (its text still says "bsp_core-server.toml"; the values come from the new file), and inventories sync across servers.
- [ ] `defaultconfigs/bsp_core-server.toml`: clear any password left there. Change the database and Redis passwords, since the old file may have reached players.
- [ ] A client joining: its copy of the server config (in memory, or a Forge debug log of the config sync) has no password.

## Market items safe when an answer is lost (Trade Post audit, fix task 2a, 2026-10-28)

Covered by GameTest `market_network_lost_answers_never_dupe_or_lose_items`, on an in-memory database that can commit and then lose the answer:
- A listing whose answer is lost is found listed, and nothing is handed back.
- Lost and not even askable, it waits as "unsure", and the next write drops it.
- A listing the database never saw is handed back at once.
- A commit that failed without going in, and could not be asked about, ends up in the seller's Collect box once.
- A purchase whose answer is lost has paid, and its items wait in the buyer's box, collected once.
- A collect whose answer is lost gives nothing, and the stacks are back in the box.
- A collect delivered whose rows could not be deleted: a second collect gives nothing, and the next refresh deletes the rows.
- A box left half taken goes back after ten minutes, not five.
- A held batch whose answer is lost is not written twice.

The task 2 GameTests pass as before. 205/205 GameTests twice. **Not run against a real MySQL**; the stop handling is not tested by a GameTest.

On a network with MySQL:

- [ ] After the first start with this version: `market_attempts` exists; `market_collect` has the columns `taking` and `taking_ms`.
- [ ] Buy a lot online: the items land in your inventory as before (they pass through your Collect box in the same moment; the box is empty after). Buy with a full inventory: the rest waits in the Collect box.
- [ ] List a lot: `market_attempts` has a row with the lot's id.
- [ ] Stop the MySQL server, list a lot: "could not be reached", the stacks come back. Start MySQL again.
- [ ] Collect from your box: the rows are gone from `market_collect` afterwards, with no row left marked in `taking`.
- [ ] (If you can) kill the database connection while collecting: the stacks are either in your inventory or still in your box, never both; a row left marked goes back by itself within ten minutes.
- [ ] Buy a lot and run `/stop` straight after: after the restart the items are in your inventory or your Collect box.

## Trade items safe when an answer is lost (Trade Post audit, fix task 2b, 2026-10-28)

Covered by GameTests in batch `trade_post`, with the in-memory trade database able to lose an answer after committing, fail at the commit, or be down:
- `trade_escrow_whose_answer_is_lost_comes_back_once`:
  - an escrow that went in, its answer lost: the attempt is aborted, and the Emeralds are back in Ben's offer once while the trade is open again;
  - an escrow that failed at its commit, with the database down: held aside, then back from memory once;
  - an escrow that went in, its answer lost, the database down and Ben gone meanwhile: back in his inventory once.
- `trade_hand_over_whose_answer_is_lost_finishes_once`: the hand-over went in and its answer was lost. The trade finishes, Ann's Diamonds do not come back to her, Ben gets them once, and the pieces move once.
- `trade_one_server_pay_whose_answer_is_lost_pays_once`: a one-server payment went in, its answer was lost and the database went down. The trade goes back to open; at the next READY the old payment is found made and nothing is paid twice.

208/208 GameTests twice. **Not run on two real servers.**

On two servers of the network, with MySQL and Redis:

- [ ] A trade across the servers finishes as before; `market_attempts` has an `e:` row for Ben's escrow.
- [ ] (If you can) drop the database connection on Ben's server just as the countdown ends: the trade goes back to open (or ends) and Ben's offer comes back once; within two minutes nothing more arrives from the escrow sweep.
- [ ] A trade on one server with pieces on a network: finishes, `/bank` shows the payment once.

## The view and the Market Board stay small (Trade Post audit, fix task 5, 2026-10-28)

Covered by GameTests in batch `trade_post`:
- `trade_post_view_and_board_stay_small_with_heavy_lots` uses 12 lots of nine shulker boxes of 27 long written books (one such lot in full is over the packet limit) and 40 light lots:
  - the view is page 1 of 2 with 36 lots, under 60 KB, and a page past the end shows the last;
  - the search finds the boxes by their name, and the pictures carry no contents;
  - the board summary is under 20 KB;
  - the open lot's stacks fit under the limit, the first ones in full and the last as a picture;
  - a gone lot says so, and an ended lot leaves the view.
- `trade_post_view_is_sent_on_change_only_and_actions_are_limited`: the first view goes and a second identical one does not; a listing makes it go once; a message always goes; eight actions at once, then four more half a second later; a search sent over the limit still takes effect.

210/210 GameTests twice. The screen changes are **not seen in a client**.

- [ ] MARKET with more than 36 lots: the foot shows `<  1/2  >`; `>` shows the next page, scrolled to the top; `<` goes back. Searching shows "n of m lots match".
- [ ] Cards: a renamed item shows its name, an enchanted one its glint, a potion its colour, a dyed leather item its colour. Hovering a card's item shows its name (not its contents).
- [ ] Open a lot of a shulker box with items in it: for a moment the stacks show as pictures, then in full; hovering the box lists its contents.
- [ ] Keep a lot page open while another player lists something: it stays open. Buy it: back to the cards with the message.
- [ ] Type a search fast: the cards change once you stop typing, not on every letter.
- [ ] Ages on the cards ("3 m") keep counting while nothing on the market changes.
- [ ] A shulker box full of written books on the market, then opening the Trade Post: no kick, no crash; the server log has no "would be ... bytes" line.

## Items safe in the Trade Post's menus and trades (Trade Post audit, fix task 4, 2026-10-28)

Covered by GameTests in batch `trade_post`:
- `trade_post_lot_places_are_safe_at_logout_death_and_late_answers`:
  - the places go back at logout;
  - a removed player's places, and a dead player's stacks, go to the Collect box;
  - a listing refused after the screen closed comes back to the inventory.
- `trade_items_go_to_the_player_as_they_are_now`: a live player gets the items; a dead one, or an old object with no current player, gets the Collect box.
- `trade_post_closing_while_starting_and_a_broken_post_leave_nothing_behind`:
  - an accepted cross-server request still starting counts as busy, not in a trade, and leaving clears it;
  - the asker's side gives up and is free;
  - a broken post closes the screen, gives the places back and takes the player off the list.
- `trade_offer_put_back_is_told_to_the_running_server`: Ben's 32 and 32 dirt come back merged after a lost escrow answer, the running server learns of the 64, and the next hand-over goes through once.

The menu test now opens its menu as the player's screen, as in game. 214/214 GameTests twice. **Not seen in a client.**

- [ ] Put stacks in the SELL places and quit the game: log back in, they are in your inventory.
- [ ] Put stacks in the SELL places and die (keepInventory off): they drop with the rest; with keepInventory on, they are in your inventory after the respawn.
- [ ] Two servers: Ann asks Ben, Ben accepts and closes the screen at once: Ben is gone from Ann's list within a few seconds.
- [ ] An admin breaks a post while a player has its screen open with stacks in the SELL places: the screen closes, the stacks are back.

## Locks and limits on the network (Trade Post audit, fix task 3, 2026-10-28)

Covered by GameTest `market_network_counts_the_lot_limit_in_the_database_and_needs_the_sellers_account`:
- server B, which has not heard of a seller's 10 lots on A, still has the 11th refused by the database, with nothing charged and the stack handed back;
- a lot whose seller has no bank row is refused with nothing moved;
- the retry still sees error codes 1213 and 1205 through the "nothing changed" marker.

215/215 GameTests twice. **The SQL itself is not exercised by a GameTest** (the tests use an in-memory database). That covers the pot paid with `INSERT ... ON DUPLICATE KEY UPDATE`, the bank rows locked with one `SELECT ... WHERE uuid IN (...) ORDER BY uuid FOR UPDATE`, the retry inside every transaction and around `/bank pay`, and the count after the seller's row lock. All of it needs a real MySQL or MariaDB.

On a network with MySQL:

- [ ] List and buy as usual: the pot's `bank_accounts` row grows by both taxes; nothing in the server logs about deadlocks.
- [ ] As one player, list lots on two servers until the limit: the 11th is refused ("10 lots"), wherever it is listed.
- [ ] Two players buy each other's lots at the same moment (or one buys while the other pays them with `/bank pay`): both go through; if MySQL reports a deadlock in its own log, the servers' logs show no failure (the retry took it).
- [ ] `/bank pay` between two players still works both ways.

## Refresh and the storage thread (Trade Post audit, fix task 6, 2026-10-28)

Covered by GameTest `market_network_refresh_reads_only_new_lots_and_each_server_sweeps_its_own`:
- B reads three lots, then only the fourth, then nothing for a sold one;
- three refresh asks during a read give two reads;
- this server's three ended lots close in one sweep, with one notice and three box notices;
- a lot listed on another server is left alone just past its end, and closed ten minutes later.

216/216 GameTests twice. **Not covered by a GameTest and not tried on a real network:** Redis on its own thread with its 1,000-message limit, the 5-second reply timeout and the subscriber's PING after 45 quiet seconds, the connection checked every 2 seconds and the 5-second fail-fast, the polls not queued twice, and the `mbox` and pot notices.

On a network with MySQL and Redis:

- [ ] List a lot on server A: server B's Trade Post shows it within a second.
- [ ] A lot of yours listed on A runs out while you are on B with your Collect box open: it appears there within a second or two.
- [ ] `/bsp market pot` on B shows the same as on A after a listing on A.
- [ ] Stop Redis for a minute while players use the bank and the market: no server stalls; the logs say the subscriber dropped and later "listening" again; changes show within a minute through the database polling meanwhile.
- [ ] Stop MySQL for a minute: bank and market actions answer "could not be reached" at once (not after a long wait); when MySQL is back, everything works again within seconds.
- [ ] Leave the network quiet for several minutes: Redis stays "listening" (PING keeps it alive), and the next change still arrives at once.

## Client and leftovers (Trade Post audit, fix task 7, 2026-10-28)

Covered by GameTests in batch `trade_post`:
- `board_lines_are_read_once_a_second_unless_the_data_changes`: fifty frames, one read; `invalidate` reads at once.
- `trade_chat_and_pieces_are_limited_and_long_names_never_break_a_packet`:
  - chat four at once, then one every half second;
  - the same pieces again from the other server send nothing, and Ann stays ready;
  - a 100-character server name is cut, not thrown, while encoding.

218/218 GameTests twice. **Not covered by a GameTest:** the animation clock, Score Screens no longer drawn off screen, the Portable Banker key, the server id warning, the trimming of `trade_outcomes`, the `maxStacks` cap and the hub reset in single player.

- [ ] A Score Screen showing the Market Board: turn away and back; it shows at once. Several screens nearby: the frame rate holds.
- [ ] On a world with a high game time (`/time query gametime` over 10,000,000, or `/time add` a lot on a test world): the Trade Post's scales tip smoothly and the Score Screen scrolls smoothly.
- [ ] Portable Banker: UNLOCK MARKET: the key reads MARKET at once, and the message is amber.
- [ ] Trade chat: paste lines fast: after four, "Slow down: that line was not sent."
- [ ] Type the same pieces again and press Enter in a trade across servers: the READY lights stay as they were.
- [ ] Set `storage.serverId` to 40 characters on a test server: the log reports it at start.
- [ ] `market.maxStacks = 20` in the config: Forge resets it to 9 at the next start.


## The lottery: where to start (2026-10-28)

The lottery's checks are in the eight sections below, one per build task. For a first pass on one server, in this order:
1. Buy at a shop and see `/bsp market pot` rise by half the price (Shop purchases pay the lottery pot).
2. `/bsp lottery`: the pot, how many are in and why the others are not (Drawing the lottery).
3. At a Trade Post, the LOTTERY tab: the drum, the pot, your chance, the winners (The Trade Post's LOTTERY page).
4. As an operator, ADMIN on that tab: the table, the days, the rank ticks, ADD and TAKE (The lottery's admin page).
5. A Score Screen showing the Lottery board, and the Portable Banker's account page (the board and Banker sections).
6. DRAW with a second player online and watch everything at once: chat counting 5 to 1 on every screen, the tab's drum, the board, the winner's "You won", the pot at 0 on the card.
7. Repeat 6 on a network with MySQL and Redis, players on two servers.
8. The guide book, Shatter Coins, The Lottery: three pages; the market's tax page links to it (The lottery in the guide book, at the end).

GameTests for all of it: `shop_buy_pays_gives_counts_stock_and_restocks` and the `lottery_` tests (eight; the draw test in its own batch `lottery_draw`, the rest in the default batch).

## Shop purchases pay the lottery pot (2026-10-28)

Covered by a GameTest in the default batch: `shop_buy_pays_gives_counts_stock_and_restocks`:
- a test buy pays nothing into the pot;
- a buy of 240 pieces pays `shop.lotteryPercent` of it (50% by default, rounded down), 120, into the pot;
- a buy refused for too few pieces pays nothing;
- a buy in Gold Coins pays the share of the coins' bank worth.

218/218 GameTests. **Not covered by a GameTest:** a network, where the share is its own write to the pot's `bank_accounts` row after the purchase.

- [ ] `/bsp market pot`, then buy a card of 100 pieces at a spawn shop: the pot has risen by 50. Sell to a shop: the pot does not change.
- [ ] Buy a card priced in coins: the pot rises by half the coins' worth at the bank.
- [ ] `shop.lotteryPercent = 0` in the server config: a purchase leaves the pot as it was.
- [ ] On a network: buy on server A; `/bsp market pot` on B shows the same rise.

## The lottery's record of players (lottery task L1, 2026-10-28)

Covered by a GameTest in the default batch: `lottery_records_players_with_their_ranks_and_operator_status`:
- a sighting records the name, the time and the server;
- ranks are kept lower-cased, and the operator flag follows the server's op list;
- an older sighting never moves the time back, but its ranks and server are the latest;
- a player last seen 10 days ago is not among the past week's;
- the ledger keeps everyone through a save;
- ranks go to text and back.

**Not covered by a GameTest:** the login and logout events themselves, real LuckPerms groups, and the `lottery_players` table on MySQL. Nothing shows in game yet; the draw comes in task L3.

- [ ] On a network with MySQL: log in on server A. `SELECT * FROM <prefix>lottery_players` has your row, `server_id` A, `seen_ms` now, your LuckPerms groups in `ranks`, `op` 1 if you are an operator.
- [ ] Move to server B: `server_id` becomes B and `seen_ms` moves on. Log out: `seen_ms` moves on again.
- [ ] `/lp user <you> parent add vip`, then log out and in: `ranks` now includes `vip`.

## The lottery's settings and who is in (lottery task L2, 2026-10-28)

Covered by a GameTest in the default batch: `lottery_settings_decide_who_is_in_and_why_not`:
- the days stay between 1 and 90, and the ranks left out are tidied (lower case, sorted, once each);
- a rank is left out and let back in;
- the settings go to text and back, and missing or broken text gives the defaults (7 days; admin, mod, moderator, owner, staff);
- an operator is out whatever their rank, a rank left out names itself, and a player seen 8 days ago is out at 7 days but in at 10;
- the world's settings save and read back, the list runs most recently seen first, and only the players who are in are entrants.

**Not covered by a GameTest:** the shared state key on MySQL. There is no screen or command for the settings yet (the admin page is task L4), so nothing to check in game.

## Drawing the lottery (lottery task L3, 2026-10-28)

Covered by GameTests in the default batch:
- `lottery_pick_is_fixed_by_its_seed_and_wins_are_kept`: the same seed picks the same player, one player always wins, every player can win; the ten newest wins are kept and go to text and back.
- `lottery_draw_refuses_an_empty_pot_then_pays_the_whole_pot_to_one_player` (countdown sped up to nothing):
  - an empty pot is refused before any countdown, and nothing can be taken from it;
  - `add` puts pieces in, logged with the admin and the reason;
  - a draw starts and a second one waits;
  - the winner takes the whole pot, which shows in the wins list and as LOTTERY rows on the winner and on the pot with the draw's id.

**Not covered by a GameTest:** the real one-second countdown in chat, a network draw (the claim, the payout transaction, the Redis messages to other servers), the "won while away" line at login, and the commands themselves.

On one server (a test world):
- [ ] `/bsp lottery`: the pot, how many players are in, left out (operators, by rank), the settings (7 days, the staff ranks) and "Nobody has won the lottery yet."
- [ ] `/bsp lottery add 5000 Test prize`: "Added 5,000 pieces"; `/bsp market pot` shows it; `/bsp lottery take 100 test` works, and `take 999999999 test` says the pot holds less.
- [ ] As an operator alone, `/bsp lottery draw`: "Nobody is in the lottery" (operators are left out). From the server console, `deop <you>`, then `bsp lottery draw` there (a draw records everyone online as they are at that moment): the chat says the lottery is being drawn, counts 5, 4, 3, 2, 1 a second apart, then "[Lottery] <you> won 4,900 pieces!" and "You won the lottery".
- [ ] `/bsp lottery draw` again at once: "The lottery pot is empty."
- [ ] With a second player in: have them log off, draw until they win (or empty the pot to a small sum each time), then log them in: "While you were away you won the lottery".
- [ ] `/bsp lottery draw` twice quickly: the second says "A draw is already running."
- [ ] Bank log of the winner (Portable Banker LOG): a "lottery" line with the pieces.

On a network with MySQL and Redis:
- [ ] Draw on A with players on A and B: both see the same countdown and the same winner at about the same time.
- [ ] Draw on A and, during the countdown, on B: B says "A draw is already running."
- [ ] `SELECT v FROM <prefix>state WHERE k IN ('lottery_draw', 'lottery_wins')`: the draw is free again (empty) and the win is listed.

## The lottery's admin page (lottery task L4, 2026-10-28)

Covered by a GameTest in the default batch: `lottery_admin_page_changes_settings_and_the_pot_and_shows_everyone`:
- a player who is not an operator cannot use the page;
- + adds a day, and the days never go below one;
- a ticked rank is left out and an unticked one is in again;
- ADD with no pieces or no reason is refused; ADD and TAKE move the pot; taking more than it holds is refused;
- the view lists a player out by a rank, its counts add up, it shows the settings, and it goes through its packet unchanged (long names and rank lists are cut).

**Not covered by a GameTest:** the page itself in a client (drawing, clicks, the card's typing, scrolling, the five-second refresh), the ADMIN key, and the command. (Since L5 the page opens from the ADMIN key on the LOTTERY page, not from a cog tab.)

- [ ] As an operator at a Trade Post, LOTTERY tab: an ADMIN key at the bottom right. A player who is not an operator does not see it.
- [ ] Press ADMIN: the traders band goes, the page fills the screen: the table of players (yourself among them), the pot, SEEN WITHIN 7 d, LEFT OUT with the staff ranks ticked, ADD, TAKE, DRAW.
- [ ] − and +: the days change and the line at the foot says so; at 1 the − key is dimmed.
- [ ] Tick a rank you hold: you show OUT rank in the table within a moment; untick it: IN again (unless you are an operator: OUT op).
- [ ] ADD: a card with pieces and reason; type 1000 and "test", press Enter: "Added 1,000 pieces to the pot", the pot shows it. Escape closes a card without closing the screen; E types nothing and does not close the screen.
- [ ] TAKE more than the pot holds: "The pot holds less than that."
- [ ] DRAW once: it turns to SURE? DRAW for three seconds; press again: the countdown runs in chat, the key shows DRAWING... until it ends.
- [ ] Click LOTTERY or MARKET: that page and the traders band come back.
- [ ] `/bsp lottery admin` away from any Trade Post: the same page on its own, with LOTTERY ADMIN and a close mark at the top.
- [ ] With more than 11 players or 5 ranks: the mouse wheel scrolls each; ▲ and ▼ move the ranks.

## The Trade Post's LOTTERY page (lottery task L5, 2026-10-28)

Covered by a GameTest in the default batch: `lottery_page_shows_who_is_in_your_chance_and_the_winners`:
- a player seen now is on the drum and in; the names are in order; the count, the winners and the pot are right;
- a player never seen has no standing yet;
- the view goes through its packet unchanged, and a drum of 250 names is cut to 200 with the count kept.

**Not covered by a GameTest:** the page in a client (the drum's turning, spin and stop, the stubs, the tabs' widths), and the one-second asking.

- [ ] At a Trade Post: four tabs, MARKET, SELL, COLLECT and LOTTERY, none running under the traders band; with more than 99 stacks in the Collect box it reads COLLECT 99+ and still fits.
- [ ] LOTTERY: the drum turns slowly with the names of everyone in, the middle one bright between amber arrows; POT, IN THE DRUM and YOUR CHANCE "1 in N"; LAST WINNERS as stubs (name, pieces, date) or "Nobody has won yet."
- [ ] As an operator: YOUR CHANCE reads "None: operators are left out." With a rank left out (tick it on the admin page): "None: your rank (vip) is left out."
- [ ] Draw from another player's screen or the console while you watch the page: the drum spins fast, DRAWING IN counts 5 to 1 with the chat, then the drum slows to a stop on the winner, lit amber, with WINNER and the pieces; the pot reads 0. After about 30 seconds the page is back to YOUR CHANCE, and the new winner is the first stub.
- [ ] On a Portable Banker's market: the LOTTERY tab works too, the page wider and with no traders band.
- [ ] With nobody in: the drum says "Nobody is in yet."

## The Lottery board on the Score Screen (lottery task L6, 2026-10-28)

Covered by a GameTest in the default batch: `lottery_board_summary_carries_the_drum_the_pot_and_three_winners`:
- the summary has the drum's names (a player seen now among them), the count, at most three winners and the pot;
- it goes through its packet unchanged; a drum of 90 names is cut to 60 with the count kept, and long names are cut.

**Not covered by a GameTest:** the board drawn on a Score Screen, the once-a-second sending, the summary at login.

- [ ] A Score Screen of 4 by 2, settings, Show: Board, pick LOTTERY: the drum of names rolls slowly at the left with the middle name gold between ▶ and ◀; at the right POT and the amount, "N players are in", LAST WINNERS with three rows (or "Nobody has won yet").
- [ ] Buy at a shop: the pot on the board rises within a few seconds.
- [ ] `/bsp lottery draw` in front of the board: the drum spins, "Drawing in 5" counts to 1, then the drum stands on the winner and the line reads "<name> won <pieces>!"; the pot reads 0; about 30 seconds later the winner is the first of the last winners.
- [ ] Rotate with LOTTERY among the pages: it fades in like the other pages. Side look with LOTTERY: the right column lists the pot, "In the drum" and the winners with their dates.
- [ ] A 2 by 1 screen: everything still fits (smaller), nothing runs off the edge.
- [ ] Settings with the Market board, BSP-Teleport's board and the Lottery board installed: all three boards can be picked (the board row shows four at most).

## The lottery on the Portable Banker (lottery task L7, 2026-10-28)

Covered by the GameTest `lottery_board_summary_carries_the_drum_the_pot_and_three_winners`: the summary carries the player's own standing (and none for nobody in particular), and a long rank name is cut in its packet.

**Not covered by a GameTest:** the card drawn on the account page, and the one-line fallback.

- [ ] Portable Banker with the Shopping Network and the market unlocked, ACCOUNT: under "Shopping Network: open" and "Market: open", an amber box: LOTTERY and "1 in N" along the top, a gold coin and the pot in amber, "last: <name> <pieces>" small at the bottom right (nothing there before the first draw). Nothing runs off the screen.
- [ ] As an operator: the top right reads "operators are left out" in amber. With a rank left out that you hold: "your rank (vip) is left out".
- [ ] A new player with both locked (the lines take two rows each): one amber line instead, "Lottery pot 48,210 · 1 in N".
- [ ] Buy at a shop with the Banker open: the pot on the card rises within a few seconds.
- [ ] With a message showing at the foot (pay someone): the card gives way to the one line if it no longer fits.

## The lottery in the guide book (lottery task L8, 2026-10-28)

`tools/gen_guide_book.py` builds it (its guard against changelog words passed); `docs/GUIDE_BOOK_TEXT.md` has the text for review.

- [ ] The guide book, Shatter Coins: an entry "The Lottery" with a gold Shatter Coin, after Market on the Go. Three pages: how the pot fills and who is in, "The draw", "Watching the pot". The words fit each page.
- [ ] The Market's "The tax" page: "lottery" is a link that opens The Lottery.

## Lottery audit fixes (2026-10-28)

An audit of the lottery code (two reviewers, server and client) found these, all fixed:
- **Clicks on the LOTTERY page went through to the hidden market page**: two clicks could open a lot and press BUY unseen. The lottery's pages now take every click; the market's tooltips no longer show behind them.
- **The drum's clipping** was in the wrong coordinates (names cut off or missing) and is now done like the bank screen's; a short list of names fills the drum without gaps, on the page and the board.
- **A network server whose database was not connected** drew from its own old copy of the pot (a pot could be paid twice). It now refuses to draw, move the pot, change settings or record players.
- **Players online for a long time on another server** read as away: every server records its online players every five minutes and while stopping.
- **The payout's bank log rows** are written in the payout's own transaction; a lost answer is settled by reading the list of wins.
- **Operators** are checked again on the drawing server at the draw; a failed LuckPerms lookup no longer wipes stored ranks.
- **The pot is locked during a draw** (ADD and TAKE refused); a server stopping mid-draw frees the claim and tells the others.
- Smaller: the share of a huge price cannot overflow, a coin purchase shares what the wallet really took, a broken win in the list is skipped, packet lists are capped when read, rate-limit records are dropped at logout, a rank with a comma stays one rank, the admin page drops a message after 8 seconds and never shows an old one, losing operator closes the admin page, the ADD/TAKE card blocks the tabs and the close mark, `/bsp lottery admin` does nothing for a non-operator and closes an open container first, the lottery views are cleared when leaving a world, the Banker card's last-winner line stays inside its box, the page shows the real pot during a win, and the winner is always on the drum when it stops.

Covered by GameTests: `lottery_keeps_ranks_it_cannot_read_and_shares_never_overflow` (ranks kept, commas, a broken win, the claim's two minutes, the share's overflow) and the draw test (the pot refused during a draw), which runs in its own batch `lottery_draw` so no other test meets the locked pot.

**Left as they are** (noted, not fixed): a shop share that fails to reach the pot is logged, not retried; two admins changing the settings on two servers at the same instant can lose one change; a player made an operator on a server other than the drawing one, or given a staff rank, while offline, counts as they were at their last login.

- [ ] At a Trade Post on the LOTTERY tab: click around the drum, the pot and the foot line: no lot opens and nothing is bought (check `/bank` log).
- [ ] The drum's names show, clipped to the drum, at GUI scale 2, 3 and 4, and in a small window.
- [ ] Open the ADD card on the admin page and click a tab or the close mark: nothing happens until the card is closed.

## Daily login reward (2026-10-28)

Covered by a GameTest in the default batch: `daily_reward_pays_once_a_day_midnight_to_midnight`:
- a day runs from midnight to midnight on the shop clock;
- the first login of the day pays `bank.dailyRewardPieces` (50 by default), with a GRANT "daily reward" row in the bank log;
- a second login the same day pays nothing; a minute past the next midnight pays again; a clock set back never pays a day twice;
- the world keeps the last day paid through a save;
- (after the audit) a day before the last one paid never pays, and a day written far ahead by a clock that ran ahead does not block the real one.

**Audit (2026-10-28), fixed:** a claim that failed (database away at midnight, answer lost, no bank row yet) was lost for the day: it is now tried again every 30 s while the player is online; the network claim takes no locking read on a missing row (no gap-lock deadlocks between servers, no double pay under READ COMMITTED); the day is read when the player arrives, so a login a moment before midnight pays that day; a lost answer re-reads the balance and settles on the next try; the chat line follows the player to another server; the day is taken at server start, so a midnight a second after start is not missed; a warning when a network server has `shop.timeZone` empty. The GameTest skips itself if the reward is 0 or the test server is on a network.

**Not covered by a GameTest:** the login hook and the chat line, the payment at midnight to players online, the retries, the network transaction (`daily_rewards`).

- [ ] On a network, stop MySQL for a minute around a login: no reward, no error for the player; start MySQL: within about 30 seconds the reward comes, with its chat line.

- [ ] Log in on a test server: "Daily reward: 50 pieces went into your bank." in gold; `/bank` shows 50 more and a "grant Shatter Bank, daily reward" line in the log.
- [ ] Log out and in again: no second reward.
- [ ] Set `shop.timeZone` so midnight is a minute away (or wait for midnight) and stay online: at midnight the line comes again, without logging out.
- [ ] A new player: the 500 welcome pieces and then the 50 daily reward, both on the first login.
- [ ] `bank.dailyRewardPieces = 0`: no reward and no line.
- [ ] On a network: log in on A (reward), move to B the same day (no reward); next day, first login on B pays.

## Score Screen settings reach every board (2026-10-28)

Six boards register with BSP-Core 1.8.0 and the sibling mods (Market, Lottery; Server Utilities' Staff Online, Action Log and Players; Teleport's Home Servers). The Board row showed four and the Rotation row three, so some boards could not be picked. Both rows now page with ‹ and ›. Not covered by a GameTest (a client screen).

- [ ] With BSP-Server Utilities and BSP-Teleport installed, open a Score Screen's settings: the Board row shows ‹, four boards and ›, with "1/2" under "Board"; › shows the other two, and › again wraps to the first page.
- [ ] A screen already set to a board on page 2: its settings open on page 2 with that board lit.
- [ ] The Rotation row: ‹, five chips and ›, "1/2" under "Rotation"; every board can be ticked in or out of the rotation.
- [ ] With only BSP-Core's two boards: no arrows, the rows look as they always did.
- [ ] Nothing in either row runs past the right edge of the settings panel; at GUI scale 4 too.

## The admin panel across the network (2026-11-02)

Covered by a GameTest in the default batch: `admin_panel_shows_the_whole_network_with_each_totems_server`: with the network's view given, a player known only to the network is listed by name; their totems on other servers count and name their server; a stale copy of this server's own totems is left out for the live ones; a player with a first-join record and no totems is listed; without the network the panel is this server's alone; the packet keeps the servers and the network flag.

**Not covered by a GameTest:** the `admin_totems` table on MySQL and the panel drawn in a client.

On the network (every server and the client on this version):
- [ ] `/bsp admin` on Spawn and on Moongrove: the same players on both (everyone who has had a first totem), with the same totem counts and points (give it 30 s after a change).
- [ ] On Spawn, a player whose totems are on Moongrove: each line reads "Moongrove · x, y, z  overworld", its TP key dimmed; Reset totems dimmed if they have none on Spawn.
- [ ] On Moongrove, the same player: their Moongrove totems have no server name and TP works; Reset totems says "Reset n totems on this server to Tier I" and their totems elsewhere are untouched.
- [ ] A player carrying a totem on Stormfall: on Spawn's panel it shows as carried, "Stormfall · …", within 30 s.
- [ ] `SELECT server_id, COUNT(*) FROM bsp_admin_totems GROUP BY server_id;`: a row count for every server that has totems.

## Totems on a network: trips, ghosts, shared records, owners (2026-11-02)

Found in the network's logs and saves (BSP-Servers backups): a departure sweep took a totem in flight (Moongrove 25 Oct, Sanctuary and Stormfall 27 Oct); Frostwarf's ledger listed two placed totems with no block (Nether 36, 98, 4 and End 0, 79, -115); InventorySync copies `bsp_core:LogoutPlaced` and `LastMainPos` between servers; BSPAdmin's creative-menu totems had no owner.

Covered by a GameTest in the default batch: `totems_keep_to_their_trip_their_server_and_their_holder`:
- a stored totem matches only its own trip; an unmarked one matches none; the mark comes off;
- this server's logout placements (and untagged old ones) are taken, another server's are left; another server's last main position is not used;
- a ledger entry with no block is forgotten by the check, a standing totem is kept;
- an unowned totem in a player's inventory becomes theirs.

**Not covered by a GameTest:** a real two-server trip with the 48-hour sweep (the database), `/bsp totem check` loading chunks.

Covered by a GameTest in the default batch: `placing_a_totem_never_reissues_it`:
- a survival player sneak-places their owned totem; the ledger has it PLACED at once, before the block's first tick;
- a dropped totem is in the ledger as DROPPED the moment it is added to the world;
- 80 ticks later it is still PLACED and not counted as lost, so it is not reissued.

**Not covered by a GameTest:** placing in a chunk whose entities are still loading after a teleport (the case seen on the network); the test proves the ledger no longer waits for a tick.

On the network:
- [ ] On every server, `/bsp totem check`. Frostwarf should forget 2 (Nether, End); the others 0 or a few. The log names each one.
- [ ] Teleport with a totem from A to B (BSP-Teleport): it arrives with you. On A, `/bsp totem check` changes nothing.
- [ ] With a departure record older than 48 h on A (or `restrictions.transferTotemTimeoutHours = 1` on a test server and an hour's wait), teleport B to C with a totem: it arrives on C, and A's log never says "never arrived after a transfer" for it.
- [ ] Log out on Frostwarf carrying a totem (it is placed), join Stormfall, then Frostwarf again: the totem comes back to you on Frostwarf ("came back to them" in Frostwarf's log).
- [ ] In creative, take a Shatter Totem from the creative menu: its tooltip names you at once, and placed it is yours.

## Scores set by hand (2026-11-03)

Covered by a GameTest in the default batch: `scores_set_by_hand_ride_on_the_totems_points_and_go_with_the_season`:
- set stores the difference from the totems' points; the board, the season standings and the panel row show it, and the panel packet keeps the split;
- add moves it; losing a totem still takes its points away; a score equal to the totems' stores nothing; a score never goes below 0;
- a player with no totems and a score set is listed on the board and the panel; clear removes it; a season end clears them all.

**Not covered by a GameTest:** the network table (MySQL), the panel's look and keys.

In game (single server or network):
- [ ] `/bsp admin`, pick a player with totems: the line under their name reads "Score n, m totems" with a box, SET and CLEAR (CLEAR dimmed). The line below reads "All from totems, nothing set by hand".
- [ ] Type a lower score and press SET (or Enter): chat says their score is now that number; the list shows it with a violet star; the line below reads "x from totems, -y set by hand"; `/bsp score top` agrees.
- [ ] Place or break one of their totems: their score moves by that totem's points.
- [ ] CLEAR: the star goes and the score is their totems' points again.
- [ ] `/bsp score set <offline player> 5` and `/bsp score add <player> -2` answer with the new score. A moderator sees the box and buttons dimmed.
- [ ] End a season on a test server: no player has a star afterwards.
- [ ] On the network: set a score on Spawn; within `scoring.refreshSeconds` (30) Moongrove's panel and Score Screens show it. `SELECT * FROM bsp_score_adjust;` has the row, and `/bsp score clear` removes it.


## Totems deleted in creative mode (2026-11-03)

On a test server, with an op in creative mode and a second player in survival:
- [ ] Break the survival player's placed totem in creative with room in your inventory: it goes into your inventory. Drop it on the creative screen's bin: after 3 seconds the action bar says "Shatter Totem destroyed for good (creative mode)". The survival player gets nothing back, now or after relogging.
- [ ] Have a duplicate copy of that same totem somewhere (for example a copy given with a command before deleting): when it reaches an inventory it says "That totem was destroyed: this copy is a dead husk".
- [ ] Pick a totem up onto the creative cursor, hold it for 5 seconds, then put it back in your inventory: it is still a live totem (not a husk).
- [ ] Fill every inventory slot, then break a placed totem in creative: it drops at the block and is not handed back to its owner.
- [ ] Break a placed duplicate copy left by the old placing bug: the action bar says "That copy is a dead duplicate: the real totem is <name>'s", and the server log names the holder.
- [ ] On a network, after a creative deletion, the totem's copies on another server are husks too (with Redis on).
- [ ] Middle-click a placed totem in creative: you get a plain totem of your own (not a copy of that one), and the placed totem is untouched after you bin the plain one.
- [ ] In creative, carry a totem and switch to another server: it arrives live and is not destroyed while the inventory is being restored.

## Buy orders (2026-11-03)

Two players, A (buyer) and B (seller), each with a bank balance. On one server first, then across two servers of the network.
- [ ] A opens a Trade Post, MARKET, presses WANTED: the + NEW ORDER card is first. It opens NEW ORDER; typing "cact" shows Cactus among the results (hover shows the item); totems and Totem Cores never show.
- [ ] A picks Cactus: HOW MANY fills with 64, "up to 576". Types PAY EACH 12: "Held from your bank now 768". PLACE ORDER: the message says 768 are held, A's balance drops by 768, and the card shows "12 each", "Cactus · 64 to go", YOURS.
- [ ] B carries 37 plain Cactus and 5 renamed: the card says "you have 37" and is lit. B opens it: YOU CARRY 37. SEND -, + and ALL work (shift steps 64), FILL 37: B's balance rises by 444 less the tax, the pot by the tax, B keeps the 5 renamed, and A is told (on any server, or at the next login).
- [ ] A's COLLECT tab shows 37 Cactus; COLLECT ALL takes them.
- [ ] B sends 30 more: only 27 go, 3 stay with B (on a network they go to B's Collect box), and the order leaves the WANTED cards; A hears it is filled.
- [ ] A places an order, B fills part, A opens it (YOUR ORDER) and presses CANCEL ORDER: what was held for the rest comes back.
- [ ] Set `market.listingDays` to 1 and let an order run out: within 30 seconds A is told, with what was sent and the pieces back.
- [ ] Sort cycles NEWEST, BEST PAY, YOU CAN FILL; the search finds by item and by buyer name.
- [ ] Place `market.maxOrdersPerPlayer` orders: NEW ORDER says to cancel one first and PLACE ORDER stays dim.
- [ ] A Score Screen set to WANTED (Board row) shows the orders in the Tiles look, best pay first, "12 each", "24 of 64 to go"; another on MARKET shows the lots.
- [ ] The Portable Banker's market has WANTED too.
- [ ] Network: B on one server and C on another fill the same order at the same moment: the buyer never gets more than ordered, and the one who sent too many finds the rest in their Collect box.
- [ ] `/bsp market orders` lists them; `/bsp market cancelorder <id>` gives back what is held and tells the buyer.
- [ ] A 1.8.3 client joining is refused with the update message.

## Alliances (2026-11-03)

Three teams, each with its leader and one member: A (leader a), B (leader b), C (leader c). On one server first, then with B on a second server of the network.
- [ ] a opens the Team screen: the header shows TEAM and ALLIANCE; the TEAM tab is unchanged. ALLIANCE turns the frame teal and shows the hint, a name box and CREATE; A's member sees "Only your team's leader makes an alliance".
- [ ] a names it and presses CREATE: ALLIES says no other team is in it yet. INVITE TEAM lists B and C with their leaders; "invite" on B: b gets a teal ALLIANCE INVITE card with a chime and the chat line. Y accepts. Both teams hear that B joined.
- [ ] ALLIES on A shows B's players: "online here · Overworld", "on <server> · Nether" for the one elsewhere, "not shared" for coordinates. b switches on Share our coordinates in PERKS: within 5 seconds A sees B's blocks, and they move as B's players walk (also across servers).
- [ ] PERKS: a turns on "They see through our cloaks": b sees the real blocks inside A's cloak, without opening A's machines. "They may use our machines": b opens A's projector and tank. Ward and Alarm leave b alone only once switched on. b never buys an upgrade on A's totem. A's member sees the switches without being able to flip them; WHAT WE GET FROM THEM lists B's.
- [ ] ALLY CHAT on: the teal ALLY CHAT pill shows, lines go to both teams tagged with the team; TEAM CHAT turns it off. /a sends one line. ALLY BOARD keeps the lines; the teal count shows on the ALLIANCE tab and the ALLY BOARD key until read.
- [ ] c joins too (3 of 3); a fourth team cannot be invited.
- [ ] b starts a steal on a's totem: the steal shows 7:30 (450 s) instead of 5:00; a, c and their members get the red ALLIANCE BROKEN card with a sound and the chat lines (on the other server too); b is told it broke the alliance. B's perks on A's totems stop at once (the cloak hides again for b). A and C stay allied.
- [ ] INVITE TEAM on A shows B as "24 h to wait after a break".
- [ ] Ally A, B and C again (B after its wait, or with a fresh team). B's leader presses LEAVE, then a B member starts a steal on A's totem at once: it still takes 7:30, A and C get the red card and the "within 24 h of leaving" line, and B waits 24 h. A second steal by B is an ordinary 5:00.
- [ ] c presses LEAVE twice: the alliance has one team left and ends; ALLIANCE shows CREATE again.
- [ ] Disbanding a team in a two-team alliance ends the alliance.
- [ ] `/bsp team alliances` lists it; `/bsp team dissolve "<name>"` ends it.
- [ ] A 1.9.0 client joining is refused with the update message.


## Totem levels across the network (2026-11-04, BSP-Teleport request R11)

On the network, with BSP-Teleport. Player A has a totem with Extra Homes 2 and Swift Travel 1 placed on a home server, and carries no totem.
- [ ] After the update, each server's log at start shows no storage error; the database's `totems` table has a `levels` column, and A's row reads `extra_homes=2,swift_travel=1` within a few seconds of that server connecting.
- [ ] A goes to the spawn hub: the Teleport Band shows A's 5 home slots (3 + 2), not "Homes 4 of 3"; A's newest home is not locked; A's teleport cooldown is the shortened one.
- [ ] On the home server, A buys Extra Homes 3: within a few seconds the hub band shows 6 slots.
- [ ] B steals A's totem on the home server: within a few seconds on the hub A is back to 3 slots and B (if B has homes) gains the totem's levels.
- [ ] A's totem is broken or removed on the home server: within a few seconds A's slots on the hub drop to 3.
- [ ] A carries a totem with a higher level to the hub: the carried level counts.
- [ ] Single player: the band's slots follow the totems carried and placed, as before.


## Tripwire (2026-11-05)

Task 1 of the line: the rules and the signal. The range key and the lit studs come in later tasks, so for now the range is always the highest one bought. Owner A with a placed totem; B is a player in no team with A; C is A's teammate.
- [ ] A Tier I totem's tree shows TR (Tripwire) on the Tier II ring between Alarm and Sanctuary, locked. At Tier II with Alarm at level 2 it opens; its card reads "Base, from Tier II", "Level 0 of 4 (tier limit 1)", and the price is 2 Gold coins and 6 XP.
- [ ] A buys it: the card reads "Redstone signal while an outsider is within 16 blocks", the tier limit stops a second level until Tier III, and a magenta orb joins the others round the base.
- [ ] Dust from the totem's side to a lamp, and a door against another side. B walks within 16 blocks (any height within 16 too): within a second the lamp lights and the door opens. B steps back out: they stay on about 3 seconds, then go off.
- [ ] C, an ally of A's team, a player on the access list, a creative player and a spectator walk up: nothing lights.
- [ ] A stone block against the totem with dust on its far side: the dust stays dark (weak power).
- [ ] Raise to Tier III and buy the second range: 32 blocks at once, for 2 Diamond coins and 9 XP. On to 64 at Tier IV (Netherite, 12 XP) and 128 at Tier V (Illyrium, 15 XP).
- [ ] B carries a totem with Thief's Step 2 in the offhand: A's Tripwire at 32 or less does not see B; at 64 it does.
- [ ] B starts a steal: the signal stays on through it. Picking the totem up turns the dust off.
- [ ] Leave and come back (chunk unloaded and loaded again) with B standing near: the lamp comes back on within a second.

Task 2: the range key (2026-11-05).
- [ ] With 16 and 32 bought, Tripwire's card shows "Range: 32 blocks" under Buy with a teal NEXT key, and the tier limit reads "Tier III limit. Raise to Tier IV" in one line above it. Nothing overlaps the Raise box.
- [ ] NEXT: "16 blocks"; B at 20 blocks no longer lights the lamp, B at 10 does. NEXT: "off", nothing lights. NEXT: "16 blocks" again.
- [ ] Set to 16, buy 64 at Tier IV: the card jumps to "64 blocks".
- [ ] C (teammate) and a friend with the Upgrades switch see the range line and can press NEXT; a friend without it, an ally and B see Tripwire's card with no range line (only the usual reason under Buy).
- [ ] Set to 16, pick the totem up and place it again: still 16. An admin resets the upgrades and gives Tripwire back: it follows the top range.
- [ ] With 128 in use and B 100 blocks out, NEXT to 16: the lamp goes dark at once, without the 3 s hold.
- [ ] Before any range is bought the card has no range line.
- [ ] A client on the previous version is refused with the update message (protocol 6).

Task 3: the lamp studs (2026-11-05).
- [ ] Any placed totem (owned, unclaimed, being stolen), a held totem and a Decoy Totem show eight studs round the base, two per side: a dark bezel with a dull dark red lens. Nothing flickers or fights where the studs meet the base.
- [ ] B walks into A's Tripwire range: all eight lenses light bright red, full-bright even at night, with a slow shimmer; they go dull when the signal drops (about 3 s after B leaves).
- [ ] The same from all four sides, and on totems placed facing each way.
- [ ] The Base Mould item shows the studs as part of the ceramic piece; the other moulds and the Totem Core show them faintly as ghost.
- [ ] Dust laid beside a Decoy Totem bends towards it exactly as beside a real totem.
- [ ] The lit lenses do not flicker against the dull ones from 40 to 64 blocks away.

Task 4: the guide book (2026-11-05).
- [ ] The Upgrade Tree entry's "Base: walls" page lists "Tripwire: a redstone signal while outsiders are near", and the page still reads at a comfortable size.
- [ ] Powers in Detail has the pages "Tripwire" and "Wiring a Tripwire" after "Linking Discord", and the "Alarm's" link reads properly.
- [ ] The Alliances and Buy Orders entries are still there (the generator was brought back in step with them).


## Scores that keep gone totems (2026-11-05)

A player A on the network who owns one Tier I totem (score 1) but shows a higher score. Run these as an admin on any server once the update is on every server.
- [ ] Each server's log at start shows no storage error; the database's `scores` and `admin_totems` tables have an `updated_at` column.
- [ ] `/bsp score why A` lists the board's line, the totems this server counts (placed with where they stand, and carried), every server's row for A with how long before the read it was written, and "No score set by hand." or the amount set.
- [ ] A server's row older than 30 minutes reads "(not counted: silent for more than 30 min)" and its totems are not in A's score on the board, the Score Screens or the admin panel. If none is listed and the score is still too high, the line "Set by hand" names the cause: `/bsp score clear A` brings it back to the totems' points.
- [ ] Stop one server that has a totem of A's: A's score keeps it for 30 minutes, then drops it on every other server; start it again and it comes back within a refresh (30 s).
- [ ] A totem whose chunk was reset with a region tool (nobody near it): within a few minutes the log says "(an unloaded chunk), but none stands there; the entry is forgotten" and A's score drops. `scoring.ledgerSweepPerMinute = 0` stops it; `/bsp totem check` still does it at once.
- [ ] With a dimension's mod taken out, a totem that stood there no longer counts, and `/bsp score why` says "listed in worlds this server does not have".
- [ ] Single player: scores follow placed and carried totems as before, and `/bsp score why` works without the network lines.
- [ ] Part of the MySQL live test: the GameTests cover the rules, not the SQL. Check the `updated_at` columns after the upgrade, that a stopped server's rows drop out after 30 minutes (board, admin panel and `/bsp score set` alike), and after 7 days that its rows are gone.
- [ ] `/bsp score add A 3`, then `/bsp totem wipe A`: the reply ends with "the score set by hand cleared", and within 30 s A's score is 1 (the fresh Tier I totem) on every server; `/bsp score why A` says "No score set by hand."

Dimensions in the config (2026-11-05):
- [ ] Start a server with a modded dimension in the pack: `world/serverconfig/bsp_core-server.toml` has `activeDimensions` under `[restrictions]`, below `allowedDimensions`, listing every dimension in alphabetical order (the three vanilla ones and the mod's).
- [ ] Copy the mod's name into `allowedDimensions` and restart: a totem can be placed there.
- [ ] Misspell a name in `allowedDimensions` (`minecraft:the_nethr`) and restart: the log warns that the server does not have it.
- [ ] Edit `activeDimensions` by hand and restart: it is written back as it was.


## Kit conditions (2026-11-05)

Task 1: the "owns no totem" condition (one server). Tick "Owns no Shatter Totem anywhere on the network" in the kit editor's Needs line (task 6) to set it.
- [ ] A kit with the `no_totem` condition: a player carrying a Shatter Totem presses REDEEM and chat says "... is only for players who own no Shatter Totem, and you own 1"; nothing is given and nothing is charged.
- [ ] The same with the totem placed on this server, in the ender chest, or in the offhand: still refused.
- [ ] A player whose only totem was stolen (the steal finished) can redeem it; during the steal it is still refused.
- [ ] A husk, or a totem from last season, does not stop the kit.
- [ ] An admin's GIVE TO… delivers the kit to a player who owns a totem.
- [ ] A once-only kit already taken says "You already took ..." rather than the totem reason.

Task 2: across the network (2026-11-05). Part of the MySQL live test.
- [ ] After the first start with this version, the database's `kits` table has a `conditions` column; a kit given the condition on one server shows it on the others after their next read (the editor's tick list is task 6).
- [ ] A player whose only totem is placed on another server is refused here at once after placing it, even before that server's next refresh.
- [ ] Their only totem stolen on another server: REDEEM works here within that server's next score refresh (`scoring.refreshSeconds`), even if the kit card still showed it locked.
- [ ] Stop the server holding their only totem: 30 minutes later (`scoring.serverTimeoutMinutes`) the kit is theirs to take, as the board drops that server.
- [ ] Stop MySQL: REDEEM on a "no totem" kit says "... could not be checked across the network just now; try again shortly", and gives nothing.

Task 3: fresh totems from kits (2026-11-05).
- [ ] As an admin, put your own (upgraded) totem in a kit with FROM HAND and SAVE: the kit's slot shows a plain Shatter Totem, and your own totem is still yours and live.
- [ ] Two players redeem it: each gets a Tier I totem in their own name ("Owner" on the tooltip), neither turns into a husk, and both can place them.
- [ ] A kit made before this version with a totem in it: after the update, the next taker gets a live totem in their name (the stored one was cleaned at load).
- [ ] A player with exactly the free slots the kit needs redeems it: everything lands, the totem included, and nothing is on the ground.
- [ ] TEST ON ME on such a kit gives the admin a new totem of their own; it counts on the board like any other totem.
- [ ] A new player's first-join totem is unchanged: one Tier I totem in their name.

Task 4: the steal-back rule, server side (2026-11-05). The "naughty naughty" screen is task 5; until then a refused attempt shows nothing at all.
- [ ] Player A's totem is stolen by B (the steal finishes). A takes a kit with a totem in it. A tries to steal the old totem back from B: nothing happens, B gets no warning, no Discord message, and the log has "Steal-back refused: A tried to steal totem ... It was stolen from them this season".
- [ ] A's teammate tries the same: also refused; the log names A as the teammate.
- [ ] A, or anyone else, can steal another of B's totems that was never A's.
- [ ] Three hours after the kit (or with `kit.stealBackHours = 0` and a restart), A can steal it back as usual.
- [ ] TEST ON ME on a totem kit does not start the watch.
- [ ] Network, part of the MySQL live test: the tables `totem_losses` and `steal_watch` exist; the steal finished on server 1, the kit taken on server 2, and the steal-back tried on server 3 is refused within a moment (Redis), or within `storage.noticeSeconds` without Redis.

Task 5: "NAUGHTY NAUGHTY" (2026-11-05). Network protocol 7: an older client is turned away at login with a version mismatch.
- [ ] A refused steal-back (as in task 4): the whole screen turns dark red and "NAUGHTY NAUGHTY" lands in huge white letters with a dark red shadow, swells in and shakes for under a second, holds, and fades over the last second; 5 seconds in all.
- [ ] The villager's "hmm-no" sounds once, at the start.
- [ ] Meanwhile the player can walk, jump, fight and open their inventory; the words sit over the hotbar, the crosshair and every other HUD piece (steal timer, team prompts).
- [ ] Clicking the totem again while it shows does not restart it or play the sound again; once it has gone, the next refused click shows it again.
- [ ] Nothing in chat or on the action bar says why; the owner and anyone nearby see nothing.
- [ ] With the GUI scale at 1 and at 4, and in a narrow window, the words stay on the screen (they shrink to fit).

Task 6: the editor's Needs line and the locked card (2026-11-05).
- [ ] `/bsp admin`, KITS, EDIT a kit: under Ranks a "Needs" line shows a tick box and "Owns no Shatter Totem anywhere on the network"; Enabled and the keys sit one row lower and the panel is a row taller. Nothing overlaps at GUI scale 2 and 3.
- [ ] Click the box (or the sentence): a violet tick appears; click again to clear it. SAVE, close and EDIT again: it is still ticked. A NEW kit keeps it too.
- [ ] The kit list's detail pane for that kit reads "Needs no totem" under the rule lines, with the "Taken" line below it.
- [ ] A moderator (read only) sees the tick but cannot change it.
- [ ] A player carrying or owning a totem opens the kit browser: the card is grey with a dimmed icon, a grey "You own a totem" chip and "for players with / no totem" in two lines underneath; no REDEEM key.
- [ ] Click its icon: "To get it" lists "✗ Own no Shatter Totem · you own 1" in gold, and the key at the bottom reads "LOCKED · You own a totem". With no totem it reads "✓ Own no Shatter Totem" in green and REDEEM works.
- [ ] A once-only kit already taken shows "Redeemed" rather than the totem reason.

Task 7: the guide (2026-11-05).
- [ ] The guide's Kits entry has a "No totem" page after "Reading a card": some kits are only for players who own no Shatter Totem, the grey "You own a totem" card, and that a kit's totem is a new one in your name. It reads at a comfortable size (not shrunk).
- [ ] Nothing in the guide mentions stealing a totem back or the red screen.

Audit fixes (2026-11-05).
- [ ] A starts stealing back the totem B stole, then takes a "no totem" kit while the steal runs: when the steal's time is up it fails ("The steal attempt was interrupted"), B keeps the totem, and A sees NAUGHTY NAUGHTY.
- [ ] Network: double-click REDEEM on a priced "no totem" kit: one kit, one payment; the second click says "... is already on its way".
- [ ] A kit with a shulker box holding a Shatter Totem cannot be saved ("A kit cannot hold a Shatter Totem inside another item").
- [ ] The NAUGHTY NAUGHTY tint covers the hotbar's items too; the villager sound is as loud as other game sounds.
- [ ] A big kit (four rows of items, a rank, a price, a condition) turned over: "Own no Shatter Totem" is the first line under "To get it", and the list stops above the keys instead of running into them.
- [ ] Network: stop a server that holds a player's only totem; after `scoring.serverTimeoutMinutes` the kit card turns ready as well as REDEEM working.

## Land Office lists per office and banned blocks (2026-11-05, Region Guard requests RG-C12 to RG-C16)

Needs Region Guard 0.6.0 or later (API 8) on the server and on every client, and the same BSP-Core build on both (network protocol 8 at 1.13.0, 9 after it).

Lists per office (RG-C15):
- [ ] A fresh Land Office block lists every plot for sale and open area in the world, as before.
- [ ] As an admin, choose a few plots for it in OFFICE PLOTS (CHOSEN): after Esc the office lists only those, plus your own claims and other players' claims nearby.
- [ ] A second office block nearby keeps its own list; a plot listed only at the first cannot be bought at the second.
- [ ] Outline ground with the wand: the office that pops up lists every plot and open area in the world, whatever the blocks list.
- [ ] Outline ground in an open area not listed at an office block, then open that block: the outline shows, but no quote is given for it.
- [ ] Break an office block and place it again: it lists every plot again.

ADMIN key (RG-C16):
- [ ] An admin or operator sees ADMIN on an office block's screen, below CENTRE with a wider gap, clear of BUY even when BANNED shows.
- [ ] A player who is neither never sees it; nor does anyone on the wand outline's office.
- [ ] ADMIN opens OFFICE PLOTS for that office; Esc comes back to the Land Office with the map where it was.

Banned blocks (RG-C12):
- [ ] Pick a plot where Region Guard bans items: a red "N BANNED" line shows under the price, and a BANNED key appears under BUY.
- [ ] BANNED opens BANNED HERE for that plot; Esc comes back to the Land Office with the plot still chosen.
- [ ] A plot with nothing banned shows neither the line nor the key.
- [ ] Clicking between plots does not lag, and picking the same plot again does not ask the server again (one count per plot while the screen is open).

Recipe viewers (RG-C13):
- [ ] With JEI, then with EMI: open the inventory where Region Guard's BANNED button shows; the bookmark and item list panels leave TEAM, KITS and BANNED clear.

## Lead-Lined Chest (2026-11-06, BSP-Mod Fixes request R-1)

GameTests (batch `lead_chest`): `lead_chest_is_not_a_container`, `lead_chest_keeps_items_through_a_save`, `lead_chest_hopper_fills_it`, `lead_chest_hopper_empties_it`, `lead_chest_spills_its_contents_when_broken`, `lead_chest_shift_click_moves_both_ways`, `lead_chest_feeds_a_comparator`; double chest: `lead_chests_side_by_side_join`, `lead_chest_sneak_placed_stays_single`, `lead_double_chest_slots_in_vanilla_order`, `lead_double_chest_hopper_spills_into_the_other_half`, `lead_double_chest_splits_when_a_half_breaks`, `lead_double_chest_feeds_a_comparator_for_both_halves`; radiation: `lead_chest_does_not_radiate_where_a_chest_does`, `lead_chest_shielding_entry_is_loaded`; the lid: `lead_chest_lid_follows_its_viewers`, `lead_chest_lid_lets_go_of_a_vanished_viewer`; screen and recipe: `lead_chest_screen_layout_fits_the_menu`, `lead_chest_recipe_is_eight_lead_plates_round_a_chest` (a plain run has no lead plates and checks the recipe is left out; with `-PpackMods`, Thermal's plates make it load and it is checked slot by slot); shielding set: `shielding_blocks_are_as_hard_as_iron`, `shielding_door_opens_by_hand_and_by_redstone`, `shielding_recipes`, `shielding_window_is_a_pane_across_the_view`, `shielding_joins_like_the_mock_up_walls` (the three walls of the mock-up page built in the world, every panel's and window's north and south face checked against the grid), and from the audit: `lead_chest_shift_click_top_up_is_saved`, `lead_chest_cleared_before_replacing_spills_nothing`, `lead_chest_screen_closes_when_its_chest_is_replaced`, `lead_double_chest_comparator_on_the_other_half_updates`, `shielding_door_is_no_wooden_door_to_mobs_and_the_pane_no_path`, `shielding_border_runs_where_a_covered_panel_meets`, `shielding_blocks_cut_voltaics_rays` (with `-PpackMods`: Voltaic's own ray maths across four blocks of air gives 100/16; a panel in the way gives 0, a window a tenth, a shut door 3%, an open door 96%, a lead-lined chest 5%), and `lead_chest_shielding_entry_is_loaded` now reads all four values. The radiation pair only does its real work with the pack's Voltaic and Electrodynamics loaded: `./gradlew runGameTestServer "-PpackMods=<the pack instance's mods folder>"` (a vanilla chest and a lead-lined chest each hold 64 raw uranium; after 41 ticks Voltaic lists the vanilla chest as a radiation source and not the lead-lined one; the chest's shielding reads 0.05). A plain run only checks that the chest is no Container.

In game:
- [ ] The Lead-Lined Chest is in BSP-Core's creative tab; placed, it faces the player. In the hand and in the inventory it shows the whole closed chest.
- [ ] The look, in daylight and at night, facing each of the four ways: lead box on a dark plinth, six padded squares in a sunk bed on the front with the round gauge on the top right one, the rail round the lid with cut corners, the green light line inside it (glowing at night too), the yellow plate with a black radiation sign the right way up for a player at the front. The gauge's needle trembles. Nothing is dark or black when a block sits above the chest.
- [ ] Open it: the lid swings up on its back edge showing its pale lining over a dark well with a pale rim, the light line turns amber, a lower chest sound plays; close it: the lid drops, the line goes green, the closing sound plays. A second player opening it while it is open plays no second sound. The lid stays open until the last player closes it.
- [ ] A double chest: one rail and one light line round the pair, the plate across the join, one gauge (on the right half as you face it), both lids lift together whichever half was clicked.
- [ ] A player who logs out with the chest open does not leave the lid up (it shuts within a second).
- [ ] Right-click opens a 27-slot chest screen titled "Lead-Lined Chest"; items put in are still there after leaving and rejoining.
- [ ] The screen: blue-grey lead with a light top-left edge and a dark bottom-right edge, a rivet in each corner, sunk slots, the title and "Inventory" in pale text with a dark shadow, and a green SHIELDED tag with the radiation sign at the right of the Inventory line, clear of the label and of the slots above and below. Hovering the tag shows "Lead-lined: nothing in this chest gives off radiation, however much is in it."; holding an item, hovering it shows nothing. The same at six rows on a double chest, titled "Large Lead-Lined Chest". At GUI scale 4 on a small window the screen still fits.
- [ ] The recipe (JEI or EMI, and the crafting table): eight lead plates round a wooden chest make one Lead-Lined Chest, with plates from Thermal, AllTheOres, Electrodynamics and Railcraft alike, and any wooden chest (a trapped chest or another mod's wooden chest too, if it carries `forge:chests/wooden`).
- [ ] Two players open it at once and see each other's changes.
- [ ] A hopper above fills it; a hopper below empties it; a Mekanism logistical transporter or an item pipe reaches it from the side.
- [ ] A comparator next to it gives a signal that grows with the contents.
- [ ] Breaking it with a pickaxe drops the chest and spills everything; it can be placed in water and is waterlogged.
- [ ] On a Region Guard claim where chest access is denied, a visitor cannot open it.
- [ ] Radiation, in single player and again on a dedicated server, in survival (creative players are only recorded, never dosed): fill a vanilla chest and a lead-lined chest with 64 raw uranium each (Mekanism's or raw yellorium), five blocks apart. Holding a Nuclear Science Geiger counter, stand against the vanilla chest: it clicks and you get the Radiation effect within two seconds. Stand against the lead-lined chest: silent, no effect, however long. Repeat with a Mekanism plutonium pellet (far stronger). Then join the lead-lined chest into a double and check again.
- [ ] Two placed side by side facing the same way join: either half opens a six-row "Large Lead-Lined Chest". Placed while sneaking, or facing another way, they stay single. Sneak-placing against the side of a single chest joins that one.
- [ ] Items put in the top three rows and the bottom three rows stay where they were put after closing and reopening from the other half.
- [ ] With the double chest open, a second player breaks one half: the screen closes, that half's items spill, and the other half opens as a single chest with its own items.
- [ ] A hopper on either half fills the whole double chest; a comparator on either half reads the whole double chest.

Radiation shielding set (in game, with the pack):
- [ ] The Panel, Window and Door are in BSP-Core's creative tab after the Lead-Lined Chest; the door's item is a flat door icon with a yellow plate.
- [ ] Look: the panel is riveted lead with a raised border and eight studs; the window is a pane six pixels deep in the middle of its block, a lead frame round thick pale-green glass, see-through, light passes; placed facing north or south it runs east to west, facing east or west it runs north to south; windows side by side or stacked in one plane show no glass edge between them and their frames join into one frame round the whole sheet, while a window in front of another or turned the other way keeps its own; you can walk up to it but not through it, and the hitbox is the pane, not the block; the door is lead with two raised panels, the yellow radiation sign the right way up on the upper panel on both sides, and a lever handle on the side away from the hinge. Two doors placed side by side make a double door with the handles in the middle.
- [ ] Mining: a wooden pickaxe breaks them slowly and drops nothing; a stone pickaxe or better drops them; a door drops once. TNT next to them does what it does to an iron block.
- [ ] The door opens and shuts by hand with the iron door's sound, and by a lever or a button; villagers and zombies do not open it.
- [ ] Radiation (survival, Geiger counter): a vanilla chest of 64 raw uranium in a room. Stand outside a wall of panels: nothing. Outside a window: a little. Outside a shut door: very little. Open the door: about as much as with no door at all.
- [ ] Joined panels: build the mock-up's room wall (five wide, three high, a two-wide window and the door in it): one riveted border runs round the outside and round the window and door openings, none between panels; the studs sit only along those borders. The same on the back of the wall, on the top of a floor of panels and on a ceiling seen from below. A stepped wall closes its inside corners with small corner pieces. Break one panel in the middle: the hole gets a border at once; put it back: it goes.
- [ ] Joined windows: a 2 by 2 of windows shows one frame and one sheet of glass, no lines inside; one window turned the other way next to them keeps its own frame. Windows over windows join too.
- [ ] The items in the hand and in the inventory show a single panel and a single window with every edge.- [ ] The guide book has a fifth category, Radiation, with "The Lead-Lined Chest" and "Radiation Shielding": every page fits, the recipe pages show the chest, panel, window and door recipes (with the pack's lead plates), and the links and item names read right. JEI and EMI show an information page on the chest and on each of the three shielding blocks.- [ ] (Audit) With Region Guard: claim a plot with a single Lead-Lined Chest in it facing the claim edge's way; as a player with no chest access, place a lead-lined chest beside it just outside the claim: it stays single and opening it shows 27 empty slots, not the claimed chest's. The owner placing the same chest inside the claim joins it as usual.
- [ ] (Audit) Top up a stack in the chest by shift-clicking (10 stone in the chest, shift-click 32 in), leave the world or restart the server: 42 are there. Shift-click part of a stack out into a nearly full inventory, restart: the chest kept what was left, not the old count.
- [ ] (Audit) On Hard, zombies at a Radiation Shielding Door cannot break it; a villager does not walk through it. The door's gauge dial shows the whole face with its ticks and red zone; an open chest shows the pale lining rim round the dark well; the light line and the needle do not flicker from 40 blocks away; the open lid stays drawn with the chest just off the edge of the screen.
- [ ] (Audit) A wall of panels running down behind a stone floor, and a panel wall meeting a panel floor: the border runs along the line where they meet.

## Overclock speed on machines (2026-11-07, bug fix)

Server side covered by GameTests (batch `overclock`): a Tetrium Crucible fed by an Output III totem with Overclock IV reads x5 and finishes an ore in under a third of its ticks; a Totem Forge with an injector on a top-layer part reads x5; a Coin Factory slice reads x5 and its screen's synced value says x5; a slice presses ten minutes of the clock at x5, and after being reloaded from its saved data counts ten minutes away at x5 too (it was x3); the injector's Jade lookup names the crucible, the Totem Forge, the factory and a vanilla furnace with the right figure, an unassembled slice and Totem Forge as not assembled, and gives a furnace with two injectors the total of both; the reload test also runs the slice's own load order with its injector gone. The checks below need a client or a real server and are unverified.

Set up a totem with Output III (500 mB/t) and Overclock IV, an extractor, an interface and Illyrium cables to Plasma Injectors.
- [ ] Jade on a Tetrium Crucible under a fed injector reads "Plasma 500 mB/t: x5.0 speed", the same as Jade on the injector itself. With an Overclock 0 totem both read x3.0.
- [ ] The same on a formed Totem Forge (injector on any part), an Illyrium Crucible, an Illyrium Refinery and a Magnetic Centrifuge.
- [ ] Coin Factory: an injector in a slice's Motivator cell; hovering that lane in the factory screen reads "Plasma: 500 mB/t (x5.0 press speed)", and Jade on the slice says x5.0. The time left in the same tooltip falls about five times as fast as with no plasma.
- [ ] A 1.13.0 client is refused when joining a server on this version (protocol 9), with the usual mismatch message, not a crash when opening the factory.
- [ ] Jade on a fed injector shows a second line under "Injecting 500 mB/t: x5.0 speed": "Speeding up Tetrium Crucible: x5.0 speed" on a crucible; "Speeding up Totem Forge: ..." with the injector on a top part of a formed forge; "Speeding up Shatter Coin Factory: ..." in a slice's Motivator cell; "Speeding up Furnace: x5.0 speed" on a vanilla furnace. Two injectors on one machine (BSP-Core or vanilla) both show the machine's whole figure (two plain x3 injectors on a furnace: x5.0). An injector on a factory slice or Totem Forge that is not built yet says "... is not assembled yet: no speed-up". For up to a second after plasma starts arriving the second line may still show x1.0 (the machine reads its injectors once a second). An injector pointing at air or a cable says "No machine at the nozzle to speed up"; one on a block listed in `plasma.injectorBlacklist` says "... cannot be sped up by plasma". An unfed injector shows only "No plasma arriving".
- [ ] On the server: a Coin Factory slice with no Motivators and an injector fed by an Overclock III totem (x4.5 at 500 mB/t). Note the lane's time left, walk far enough away for the chunk to unload (or restart the server) for ten minutes and come back: the time left has fallen by about 45 minutes, not 30. The same slice with an Overclock 0 totem falls by about 30.

## Store credit, part 1: kinds and tickets (2026-11-07, Store Credit task 1)

Server side covered by GameTests (batch `store_credit`): kind rules (id, name, value, colour, mark, time limit, repeats dropped), minting once on first sight with the kind's value, copies sharing one record, binding when the kind says so, blank and unknown-kind tickets left unminted, a deleted kind's tickets shown Withdrawn, kits and shop cards keeping tickets blank so each taker's is minted fresh, giving to a player who is away (single server), and voided tickets taken from the inventory and ender chest. The checks below are in game and unverified.

- [ ] `/bsp credit kind donor create 10000 Donor 10,000`, then `/bsp credit kind donor time 30 0`, `bind true`, `colour purple`, `mark D`, `shop add <a shop id>`, `anyplot true`, `teleports true`: each prints the kind's line. `/bsp credit kinds` lists it. A player who is not an admin or operator cannot use `/bsp credit`.
- [ ] `/give @s bsp_core:store_credit{Kind:"donor"}`: within half a second the ticket's name reads "Store Credit: Donor 10,000", the tooltip "10,000 pieces", "Belongs to <you>" (bind on) and a `#XXXX-XXXX` serial. `/bsp credit ticket <serial>` shows 10,000 left, not used yet, bound to you.
- [ ] `/bsp credit give <player> donor 2` while they are online: two tickets, each with its own serial, and the gold "You received store credit" line. With a full inventory they drop at the player's feet already bound to them.
- [ ] `/bsp credit give <player> donor` from the server console while they are offline: "they get it at their next login"; on their next login the ticket arrives with the same gold line and is minted in their name.
- [ ] A ticket copied in creative (middle-click) keeps the same serial.
- [ ] A ticket put in a kit (KITS editor) or on a shop card: redeeming or buying gives each player a ticket with a new serial and the full value.
- [ ] `/bsp credit void <serial>` while the holder is online: the ticket vanishes from their inventory (and ender chest) with the red "voided by an admin" line.
- [ ] `/bsp credit kind donor delete`: existing tickets show "Withdrawn: it spends nothing."
- [ ] On a network (MySQL), tickets are local to each server until Store Credit task 3: a ticket carried to another server shows its last tooltip there and is not minted again.

## Store credit, part 2: spending rules (2026-11-07, Store Credit task 2)

Server side covered by GameTests (batch `store_credit`): credit first and the bank for the rest, all or nothing when the bank is short, places (shop and sub-shops, plot names, any plot for open ground, teleports only), copies counting once, the paying order (soonest end, then least left), binding and the clock on the first purchase, a price spread over two tickets, the day and hour warnings, the end of the time limit (inventory and ender chest, a late copy), and refunds (to the ticket, the item handed back, lost on a voided ticket). Nothing in the game calls the spending rules yet: the shops (task 4), the Land Office (task 5) and BSP-Teleport (task 6) do. Until then these checks need those tasks; listed here so they are not forgotten.

- [ ] (After task 4.) A timed ticket's first purchase prints the gold "time has started ... by <date>" line, with the date in the server's shop time zone.
- [ ] A used-up ticket disappears with "is used up and is gone".
- [ ] With a ticket that has less than a day left (set the kind's time to 0 d 23 h after its first purchase), the yellow "less than a day" line appears once; with less than an hour, the "less than an hour" line once.
- [ ] When the time is up the ticket disappears from the inventory and the ender chest with the red "ran out of time with N pieces unspent" line; logging in after it ran out shows the same line.
- [ ] The bank log (Portable Banker) shows a line per credit spend naming the ticket's kind and serial, with 0 pieces, and the bank's own part as a normal purchase line.


## Lava tanks on the Tetrium Crucible and the Combination Forge (2026-11-07)

Server side covered by GameTests (batch `lava_tank`): pipes fill the tank from every face (output faces too) with lava only, up to 8,000 mB, and cannot drain it; the lava survives a save; a lava bucket used on the block pours 1,000 mB in and leaves an empty bucket, a water bucket does nothing; the crucible smelts an ore on lava with no fuel and the tank pays 100 mB; with lava and coal both in, the lava pays and the coal stays; with 99 mB the coal burns and the tank is untouched; a powered Mk III upgrade takes 70 mB an ore; the forge makes an ingot on lava alone for 200 mB, and on RF leaves its lava alone. The checks below need a client and are unverified.

- [ ] Open a Tetrium Crucible: under HEAT there is a TANK gauge (orange segments), then RF if an upgrade is fitted; the POWER label and switch sit below all three with nothing overlapping. Hovering the TANK row (not the HEAT row, not the fuel slot) shows "x / 8,000 mB".
- [ ] Right-click the crucible with a lava bucket: the bucket empties, the TANK gauge shows 1,000 mB, the screen does not open. With a water bucket, an empty bucket or anything else the screen opens as usual. In creative the bucket stays full.
- [ ] Pipe lava in (a Thermal or Mekanism pipe from a lava tank or pump) on the bottom face, which is set to output: it fills. A pipe set to pull cannot take lava out.
- [ ] Ore in, no fuel, lava in the tank: it runs and the front glows orange as when burning; the status column shows no red coal icon. Empty tank and no fuel: a red-framed coal icon whose tooltip says "Missing fuel or lava". Pull the ore out mid-job: the glow and the coil animation stop within a few seconds.
- [ ] The same on a Combination Forge (nine nuggets, 200 mB an ingot). With an RF upgrade and power the HEAT gauge goes away and the tank is not used; with an empty tank, no fuel and no RF the status says "Missing fuel or lava (or RF with an RF Upgrade)".
- [ ] JEI and EMI: the crucible page reads "Fuel or 100 mB lava", the forge pages "Fuel, 200 mB lava, or RF", each on one line inside the page.
- [ ] The guide book's Tetrium Crucible page says it burns furnace fuel or lava, and the nuggets-to-ingot page says the forge works on fuel or lava, with no overflow.
- [ ] Every other machine screen (Illyrium Crucible, Refinery, Magnetic Centrifuge, a Combination Forge on RF): the POWER key sits 8 px lower than before and clears the gauges, the Inventory label and the demo key.
- [ ] Break a crucible holding lava: the lava is lost (no fluid spills), the items drop as before.

## Store credit, part 3: network storage (2026-11-07, Store Credit task 3)

Covered by GameTests with an in-memory stand-in for the database (batch `store_credit`): kinds, tickets, spends, warnings, voids and deleted kinds written to the network; a spend refused because another server spent the credit first, with this server's copy corrected; a ticket from another server read on sight; the catch-up; nothing minted, spent, voided or saved while the database is away; refunds. Never run against a real MySQL. On a two-server network with MySQL and Redis:

- [ ] Server A: make a kind; server B lists it within a second (`/bsp credit kinds`).
- [ ] Give a ticket on A, carry it to B (InventorySync): its tooltip on B shows the same credit and serial within a second.
- [ ] Spend part of it on B (after task 4, at a shop listed on both); A's `/bsp credit ticket <serial>` shows the new amount.
- [ ] Two copies of one ticket (creative), one on each server, spent at the same moment for more than half the credit each: one purchase goes through, the other says the credit changed and nothing is taken from the bank.
- [ ] Stop MySQL: making a kind and voiding say "The network database is not connected"; a new ticket stays without a serial; credit cannot be spent.
- [ ] `/bsp storage migrate force` on a server with local store credit: the lines report the kinds and tickets copied up.
- [ ] Tables `<prefix>credit_kinds` and `<prefix>credit_tickets` exist after the start.

## Store credit, part 4: shops (2026-11-07, Store Credit task 4)

Covered by GameTests (batch `store_credit`): a ticket for a shop pays in its sub-shop (500 credit, 100 bank), the lottery share on the whole price, the shop report counting the items once, another shop and the switch off paying from the bank, a test buy counting credit, a ticket sold on a card minted fresh for each buyer. In game:

- [ ] `/bsp credit kind donor shop add <shop id>`; with a Donor ticket in the inventory, buy a pieces card in that shop: the bank goes down only by what the ticket did not cover, the ticket's tooltip shows the rest, and the chat has the clock line for a timed kind.
- [ ] The same in one of its sub-shops.
- [ ] A coin-priced card: paid with coins; the ticket is untouched.
- [ ] A shop the kind does not name: the bank pays it all.
- [ ] Portable Banker log: a "store credit for ..." line (0 pieces) and the bank's own line for the rest.
- [ ] `/bsp shop report 1 <shop>`: the purchase's items counted once.

## Store credit, part 5: the Land Office (2026-11-07, Store Credit task 5)

Covered by GameTests (batch `store_credit`), with Region Guard's calls into `BspBank` made by the test: the balance Region Guard sees includes credit only during the office's action and only for a plot the kind names, the charge takes credit first, a paid-back purchase returns the credit to the ticket and its item, a claim's credit share of the refund is taken back once. Region Guard is not loaded in the test server; in game with Region Guard (claims in pieces):

- [ ] `/bsp credit kind sanctuary plot add Sanctuary`; with a Sanctuary ticket and a bank too small for the plot alone, a plot named Sanctuary quotes as affordable and BUY + CONFIRM buys it; the ticket pays first, the bank the rest.
- [ ] A plot with another name: the ticket is not used (quote says the bank is short when it is).
- [ ] An "any plot" ticket (`anyplot true`): buying outlined open ground and ENLARGE both use it.
- [ ] Give up a claim bought with credit: Region Guard's refund arrives, then the gold line says how many pieces stay with the Land Office; the bank keeps only the bank-paid share.
- [ ] With Region Guard's `claims.currency = coins`, tickets are never used at the office.

## Store credit, part 6: the teleport API (2026-11-07, Store Credit task 6)

Covered by a GameTest (batch `store_credit`): `credit` and `spendable` with and without a teleport ticket, a teleport ticket paying nothing at shops, `charge` splitting 400 credit and 50 bank, `refund` putting each part back, a short charge taking nothing, a zero charge. In game only once BSP-Teleport has SC-1:

- [ ] A teleport ticket (`teleports true`) pays a priced warp before the bank; BSP-Teleport's chat line names the ticket and what is left.
- [ ] A player with an empty bank and enough teleport credit is not refused.
- [ ] A warp that fails after paying puts the credit back on the ticket.

## Store credit, part 7: the ticket's look (2026-11-07, Store Credit task 7)

Covered by a GameTest (batch `store_credit`): the colour, mark, places, time limit and end written for the client, the tint and mark property, the look and end following a kind edit, the time wording. The textures were checked in an enlarged tinted composite of the generated layers (`tools/gen_credit_assets.py`). Never seen in Minecraft:

- [ ] A Donor ticket (purple, D) and a Sanctuary ticket (lime, C) in the hotbar: the stub shape, the colour, the black tab with a gold D or white C top left, the gold star on the stub; a kind with no mark shows no tab.
- [ ] All 16 colours readable (`/bsp credit kind <id> colour <dye>`; white and black especially).
- [ ] Tooltip: "Store Credit: <name>", the credit, "Spends at: ..." wrapping onto a second indented line when long, "30 days from the first purchase" before the first purchase, "N days N hours left" after (gold in the last day), "Belongs to <name>", the serial.
- [ ] Changing a kind's colour or mark changes every ticket of it within half a second.

## Store credit, part 8: paying on the screens (2026-11-07, Store Credit task 8, protocol 10)

Covered by a GameTest (batch `store_credit`): the shop's summary (two tickets' total, the first ticket's look and time), the switch, the office's summaries by plot name, the packet's round trip. The screens themselves are client-only and never seen:

- [ ] A shop where a Donor ticket works: the bottom strip is the ticket (purple, the D tab icon at the left, notched ends), "✓ PAY WITH CREDIT · <credit> · <time>" and "bank <balance>" at the right; the words shrink rather than run into the balance.
- [ ] Click the strip: it turns into the plain green strip with "credit off (<credit>): click to use"; a purchase is then paid from the bank; click again to turn it back on.
- [ ] Quantity screen: "2,500 = 2,000 credit + 500 bank" when the ticket does not cover it, "2,500, all store credit" when it does; Max lets you pick as many as bank plus credit afford.
- [ ] A shop where no ticket works: the strip is the usual one.
- [ ] Land Office: choose a Sanctuary plot with a Sanctuary ticket: the strip is the ticket, the card shows "<n> from credit" and "<n> from the bank" in place of "left after"; choose another plot: the plain strip. Open ground with an "any plot" ticket: the outline line is followed by "<n> from credit".
- [ ] With Region Guard pricing in coins, no strip at all.
- [ ] A 1.13.0 client or one with protocol 9 is refused on a server with this version, with the usual mismatch message.

## Store credit, part 9: the stamp (2026-11-07, Store Credit task 9)

Covered by a GameTest (batch `store_credit`): no stamp for a ticket with no time limit, the clock stamp on the first purchase only (colour, mark, pieces left, end), the end stamp with the pieces unspent, the packet's round trip. The overlay is client-only and never seen:

- [ ] First purchase with a timed ticket: the screen washes in the ticket's colour, the ticket drops from above with an anvil-like stamp, "CREDIT CLOCK STARTED" and "<name>: <time> to spend <n> pieces" for about 6 seconds, fading over the last one. You can walk and act meanwhile; it covers the hotbar and chat.
- [ ] A ticket running out (set a kind's time to 0 d 1 h and wait, or after its first purchase edit it shorter): "TICKET EXPIRED", "<name> ran out of time: <n> pieces unspent", the ticket breaks into falling bits with an item-break sound, and it is gone from the inventory.
- [ ] Log out with a ticket about to run out, log in after: the end stamp shows after joining.
- [ ] F1 hides it; a narrow window shrinks the words rather than cutting them.

## Store credit, part 10: the CREDIT tab (2026-11-07, Store Credit task 10)

Covered by a GameTest (batch `store_credit`): a player who is not an admin changes nothing, an admin's save follows the kind rules (a bad value refused), the tab's data (kinds with tickets given, shops, plot names including a saved name this server does not sell), the ticket list, VOID, both packets' round trips. The tab itself is client-only and never seen:

- [ ] `/bsp admin`: five tabs fit (PLAYERS, SEASON, SETTINGS, KITS, CREDIT) and the heading still shows.
- [ ] CREDIT: kinds with their ticket icon (colour and mark) and value; long names cut short before the value.
- [ ] NEW KIND: Id (left empty, it is made from the name), Name, Value, a colour swatch, D, Time 30 days 0 hours, bind ticked; SAVE: the green "Saved ..." line in place of the /give line; the kind appears on the left.
- [ ] A bad value (0) or a duplicate id: the red sentence, and what you typed stays.
- [ ] EDIT ›: the pop-over; SHOPS lists shops with sub-shops indented, ticking a shop shows its sub-shops "with its shop"; LAND OFFICE: "Any plot at the Land Office", plot names with "12 plots" counts, the scroll bar and wheel; type a name + ADD (or Enter); TELEPORTS: one tick and the note; the search line filters; DONE or Esc closes it. The chips under "Spends at" follow.
- [ ] COPY /GIVE: paste in chat gives a ticket of that kind.
- [ ] TICKETS · N: the list with SERIAL, HOLDER, LEFT, TIME LEFT; VOID then SURE? voids it (the holder's ticket disappears); BACK.
- [ ] DELETE, SURE?: the kind goes; its tickets show "Withdrawn".
- [ ] A moderator who is not an admin: the CREDIT tab shows nothing to change (the server ignores it).


## Multiblock tanks follow their configured size (2026-11-07, bug fix)

Server side covered by GameTest `multiblock_tank_follows_the_configured_size` (batch `lava_tank`; it failed before the fix with "took 8000"): an Illyrium Crucible set to 16,000 mB takes 16,000, and lowered to 2,000 it keeps its 16,000 and takes nothing. The checks below need a server and are unverified.

- [ ] Set `illyrium_crucible.lavaTank = 16000` and restart. Pipe lava into a formed Illyrium Crucible's lower pylons: the TANK gauge fills to the top and the tooltip reaches 16,000 / 16,000.
- [ ] With the tank at 15,500, put a lava bucket in its lava slot: it waits (does not pour) until the tank is at 15,000 or less, then pours the whole 1,000 and leaves an empty bucket.
- [ ] Set `refinery.waterTank` and `totem_forge.lavaTank` to sizes other than 8,000: each fills to its own size.
- [ ] Lower a size below what a tank holds and restart: the tank keeps its fluid, takes no more by pipe or bucket, and works it down as usual.

## Store credit, part 11: the guide and JEI (2026-11-07, Store Credit task 11)

- [ ] The guide book has a Store Credit category with the ticket's icon and one entry: the ticket page, "Paying" and "The clock". No page is cut short (Patchouli shrinks text that overflows).
- [ ] JEI and EMI: the ticket's info page.

## Store credit: after the audit (2026-11-07)

GameTests (batch `store_credit`) cover the Land Office marks (a purchase in flight is never taken over, another mod's charge meanwhile is the bank's, a stale mark cannot end a live one), the refund share (credit x Region Guard's refund percent, from the payer, per dimension, once; a bank-bought claim enlarged with credit gives back only the credit's share) and a receipt refunded once. In game:

- [ ] Land Office: BUY twice quickly on a network: the second says "Your last purchase here is still going through".
- [ ] An admin gives up a player's claim bought with credit: the owner's bank, not the admin's, loses the credit's share of the refund.
- [ ] Buy a ticket's first purchase in a shop: the stamp shows after you close the shop screen, not under it.
- [ ] The ticket's print lines and top highlight show clearly in every colour (white and yellow get darker lines).
- [ ] CREDIT tab: the search and plot-name boxes show their text over the pop-over; days "365" and hours "12" fit; a long answer (stop MySQL, then SAVE) shows on two lines; TICKETS shows "Reading the tickets..." until the list arrives; a moderator sees "Store credit is for BSP-Core admins and operators."; REFRESH is the ↻ key and the heading (and "Kit: <name>" in the kit editor) has room.

## Store credit: plot names from the whole network (2026-11-22, 1.21.1, protocol 20)

GameTests (batch `store_credit`) cover the list: names counted across servers and dimensions without case, a plot with no name by its id, saved names nothing sells last, servers named only on a network; each server publishing its plots for sale in every dimension, again when a claim is bought or given up, an unchanged list rewritten only hourly, nothing written while the database is away; the tab answering after the read, with another server's plots and their servers, the packet's round trip, the "could not be read" line keeping the last list, a stopped server's plots kept for a week and then dropped, and without network storage this server's plots only. In game, on a network of two servers with BSP Region Guard (server A with a plot for sale named "Harbour", server B with "Harbour" and "Sanctuary"):

- [ ] On server A, `/bsp admin` → CREDIT → a kind → EDIT › → LAND OFFICE: "Harbour" shows "2 plots · A, B" and "Sanctuary" shows "1 plot · B", though Sanctuary is not on A.
- [ ] Tick "Sanctuary", SAVE, then on server B buy the Sanctuary plot at a Land Office with a ticket of that kind: the credit pays.
- [ ] A plot for sale in the Nether (or another dimension) of server A is listed while you stand in the Overworld.
- [ ] Put a new plot up for sale on server B (Region Guard), wait five minutes, reopen the CREDIT tab on A: it is listed. Buy a plot on B: within a few seconds a reopened tab on A counts one plot fewer.
- [ ] Stop server B: its plots are still listed on A. A saved name nothing sells anywhere says "not for sale on the network".
- [ ] Type a server's name in the search line: its plots are listed. Long server lists end in "..." and never run into the plot's name; a name on more than 16 servers lists 15 and then "+n".
- [ ] Press ↻ and at once change a kind's value and SAVE: the form keeps the saved value and the green "Saved ..." line stays, also when MySQL answers slowly.
- [ ] A plot whose name is longer than 64 characters: tick it in the tab, and a ticket of that kind pays for it at the Land Office.
- [ ] Stop MySQL and reopen the tab: the red "Other servers' plots could not be read; try again shortly." line, with the plots read last.
- [ ] A client of the previous version cannot join a server of this one (protocol 20).


## Crucible Yield Upgrade, part 1: the rules (2026-11-07)

Server side covered by GameTests (batch `yield`): one ore on lava gives 4, 6, 8 and 10 nuggets with 0 to 3 upgrades and slag 1, 1, 1 then 2; the yield slots take only the upgrade, one each, and pipes on every side can neither insert nor extract it; a crucible saved with five slots loads with eight, its items in place; a saved `nuggetsPerOre = 2` moves to 4 once, a 2 set later is kept, and other values are left. The checks below need a client or a real server and are unverified. `/give @s bsp_core:crucible_yield_upgrade 3` gives upgrades to test with.

- [ ] On a server whose `bsp_core-server.toml` still says `nuggetsPerOre = 2`: start it once on this version. The log says the value moved to 4, the file now reads `nuggetsPerOre = 4` and `nuggetsPerOreMoved = true`. Set it back to 2 and restart: it stays 2.
- [ ] An existing crucible from before the update, with ore, nuggets and an RF upgrade in it: everything is still there, the RF upgrade in the RF slot, and the screen shows three more empty violet yield slots in the UPGRADES row.
- [ ] With 0, 1, 2 and 3 upgrades fitted, one ore gives 4, 6, 8 and 10 nuggets; slag is 1 until all three are in, then 2.
- [ ] (Audit) Fit three upgrades while an ore is half done: that ore still gives 4 nuggets; the next gives 10. Take one out mid-ore: that ore gives the lower count.
- [ ] Shift-clicking a stack of upgrades from the inventory fills the empty yield slots, one upgrade in each, and leaves the rest in the inventory; a hopper above or a pipe on any side cannot insert or pull the upgrades.
- [ ] JEI and EMI show 4 nuggets per ore on the crucible page.

## Crucible Yield Upgrade, part 2: the item, recipe and slot row (2026-11-07)

Server side covered by GameTests (batch `yield`): the crucible's yield slots sit at x 196, 214 and 232 and its RF slot at 262 (y 124); the Combination Forge's upgrade slot at 196 and RF at 226; a multiblock with only an RF slot keeps it at 196; four plates, four ingots and a Basic Control Circuit make one upgrade, which stacks to 16. The checks below need a client and are unverified.

- [ ] The upgrade's icon in the inventory and in a crucible slot: the grey chip with red pins, a lavender nugget and a turquoise arrow, crisp at 16 px, matching the Illyrium Forge Upgrade beside it.
- [ ] Its tooltip reads "Crucible Yield Upgrade", "+2 Tetrium Nuggets per ore", "Fits a Tetrium Crucible, up to three" (the same in the main menu's creative search).
- [ ] The crafting table makes it from the recipe. (Like the other BSP upgrades it has no recipe-book unlock, so the book only lists it once crafted; JEI and EMI show it.)
- [ ] Crucible screen: three violet yield slots touching at the left of the UPGRADES row, a gap, then the RF slot; small YIELD under the yield slots and RF under the RF slot, clear of the Inventory label and the inventory slots below; empty yield slots show a faint upgrade icon and the hint "Crucible Yield Upgrade: more nuggets per ore, up to three".
- [ ] Combination Forge screen: its upgrade slot at the left of the UPGRADES row, the RF slot after a gap, no captions; nothing overlaps the STATUS column.
- [ ] Illyrium Refinery: its filter (upgrade) slot at the left of the UPGRADES row and its RF slot after a gap, as on the forge. Illyrium Crucible: its RF slot still at the start of the row. Magnetic Centrifuge: its one upgrade slot at the start of the row.
- [ ] JEI and EMI crucible page: 4 nuggets and 1 slag out, then three lines: the time, "Fuel or 100 mB lava", "+2 per Yield Upgrade, max 3", all inside the page. JEI shows the upgrade's recipe.

## Crucible Yield Upgrade, part 3: guide page (2026-11-07)

Nothing here is server side. Unverified in a client.

- [ ] Guide book, Materials, Tetrium: after the Tetrium Crucible page comes a crafting page for the Crucible Yield Upgrade (plates, ingots, Basic Control Circuit) with "Up to three Crucible Yield Upgrades fit a Tetrium Crucible. Each adds two nuggets per ore; three double the slag." in six lines under the grid, nothing cut off or shrunk.

## Guide book: two-recipe pages split (2026-11-07, bug fix)

Patchouli 84.1 draws no text on a crafting page with two recipes. Every such page in `tools/gen_guide_book.py` is now two single-recipe pages, and the generator refuses text on a two-recipe page. No Java changed; checked by measuring each page's text at 116 px (all within 9 lines). Unverified in a client.

- [ ] Open each entry and check the recipes and the words under them, nothing shrunk or cut off: Blanks and Coins (Shatter Blank, then copper blank with "Each tier's blank..."), The Totem Mould (Mould Shell with its line, then the base mould), Illyrium ("Nine nuggets make an ingot by hand." under the ingot; the forge upgrade sentence under the Illyrium Forge Upgrade; the filter sentence under the Iron Filter, then the Diamond Filter), Tetrium (the ingot line, then the Combination Forge "...on fuel or lava..."), Batteries and Cells (Tier I line, then the Tiers II to IV line; the Power Cell line, then Power Cell II; Power Cell III, then the Wave Emitter line), Decoy Totems (Magnet Core line, then the Decoy Totem; the charges line under the Blast Charge, then the Warp Charge), Plasma and Projectors (stacking extractors under the extractor, the refused interface under the interface; cables under the base, the projector's keys under the projector), The Plasma Tank (the glass line under Tetrium Glass, then Tank Glass; the port's runs under the casing, the wrench and 1,000 mB/t under the port).
- [ ] The page count in each of those entries goes up by one per split page; the entry's last page still ends cleanly.

## Totem Compass cooldown on the player, network-wide (2026-11-07)

Covered by GameTests (batch `compass_cooldown`): `compass_cooldown_follows_the_player_to_a_new_compass` (a second compass cannot start while the first one's tracking and cooldown run and keeps its loaded seconds; its screen value is the player's wait; another player is not held; the wait survives a save and is forgotten once over) and `compass_old_game_time_becomes_real_clock` (an old compass's game-time ticks become real-clock times; one from another server's clock, or already past, is dropped) and `compass_old_wait_becomes_the_players` (an old compass's wait holds a new compass too). **Not covered:** the network claim (`compass_waits`), the login read, the "try again shortly" message, the screen in a client, a server restart.

- [ ] Load a compass with a coin and press START. Craft a second compass, load it and open it: it shows COOLDOWN with the first compass's tracking plus cooldown time, START does nothing, and the coin stays loaded.
- [ ] Throw the first compass away and wait: the second still counts down, and once it reaches zero START works.
- [ ] Log out and back in, or restart the server, during the wait: the second compass still shows the cooldown.
- [ ] Hand the second compass to another player who has not tracked: they can START it.
- [ ] On a network: START on server A, go to server B (the compass comes with you through inventory sync): it still tracks and shows the same time left, and a new compass crafted on B shows COOLDOWN with the same time. Once it ends, START works on B.
- [ ] On a network: stop MySQL and press START on a loaded compass: the chat says the compass could not check the cooldown, and the coins stay loaded.
- [ ] A compass that was tracking or cooling down before the update: after the update it still shows about the same time left on the server where it was started. A new compass crafted then shows the same COOLDOWN.
- [ ] On a network: load a compass, press START and at once drag the compass to another slot: nothing starts, the chat says the compass was moved, the coins are still loaded, and START works straight after.

## Coin Vault interest steps (2026-11-07, 1.14.1)

Covered by GameTests (batch `vault_interest`): `multiplier_steps_up_with_the_hoard` (x1 below 32, x1.5 from 32, x2 from 128, x3 from 512), `daily_rates_match_the_agreed_table` (20 coins of each tier, 24 Diamond + 4 Netherite, the ceilings, the one-coin Illyrium allowance), `a_day_accrues_the_cap_holds_and_redeem_keeps_fractions` and `a_small_hoard_earns_at_x1_and_the_illyrium_allowance`; batch `vault_config`: `old_default_rates_move_once`. **Not covered:** the Redeem button and chat line in a client, a server that already had a `bsp_core-server.toml`, a network.

- [ ] Put 20 Diamond coins in a vault and wait a few minutes: the Storage strip's XP count grows toward 12 a day (about 1 level every 2 hours).
- [ ] Add coins until the hoard passes 128 coin value (32 Diamond coins): the rate doubles against the x1 rate.
- [ ] Store one Netherite coin and redeem after a day or more: Illyrium arrives at about 2 every 3 days.
- [ ] Start a server whose `serverconfig/bsp_core-server.toml` has `coinValuePerUnit = 50` and `tetriumPerDayPerUnit = 0.5` from before: the log says the rates moved, the file now has 10, 3 and `ratesMoved = true`. Set 50 again and restart: it stays 50.
- [ ] Read the guide book's Coin Vault entry: the Interest page and the Bigger hoards page match what the vault pays.

## Vault prize rolls (2026-11-07, 1.14.1)

Covered by GameTests (batch `vault_interest`): `prize_rolls_build_every_12_hours_from_32_coin_value` (2 a day at 128 coin value, 6 at most, none under 32), `prize_table_rolls_by_weight`, `default_prize_table_holds_the_installed_items`, `paying_prizes_gives_items_and_an_empty_table_pays_none` and `prize_table_survives_a_save_with_enchantments`. **Not covered:** the Redeem button and chat lines in a client, the rare-prize sound, a network (the one-server rule, the minimum counted across servers).

- [ ] Keep 32 Diamond coins in a vault, set `vault.prizes.hoursPerRoll` to 0.05 (3 minutes) and wait 10 minutes: Redeem is lit; pressing it gives 3 prizes with a turquoise chat line each.
- [ ] Wait 30 minutes more: only 6 rolls wait, however long you leave it.
- [ ] Win a rare prize (keep redeeming; once the admin editor is in, set every weight but the Nether Star's to 0): the level-up sound plays and the chat line ends "(a 1 in N roll)".
- [ ] With a full inventory, Redeem drops the prizes at your feet.
- [ ] Take coins out until under 32 coin value: no rolls build up meanwhile.
- [ ] On a network: keep coins on two servers; prize rolls build up only on the server whose id sorts first; with 20 coin value on each (40 together) rolls still build up there.
- [ ] Read the guide book's Coin Vault entry: the Prize rolls page matches.

Shared table (2026-11-07): GameTest `shared_prize_table_round_trips_and_keeps_unknown_items` covers the SNBT form, a prize from a missing mod kept aside and written back, and unreadable text changing nothing. **Not covered:** MySQL and Redis themselves.

- [ ] On a network with a fresh database: start server A, then B. The database's `state` row `vault_prizes` holds A's table, and B's table matches it.
- [ ] Change the table on A (the admin editor, once built): B has the change within a second with Redis, or by the next catch-up without it.
- [ ] Give B a table entry from a mod only A has: B never rolls it, and saving the table on B leaves it in place for A.

## Admin panel VAULT tab (2026-11-07, 1.14.1)

Covered by GameTests: `vault_tab_saves_for_admins_and_keeps_unknown_prizes` (batch `vault_admin`: no answer for someone who may not look, a moderator's save refused, an admin's save replacing the table with enchantment and name kept, a missing mod's prize kept, a moderator may ask for the table), `vault_tab_refuses_a_bad_table` and `vault_tab_packets_round_trip` (batch `vault_interest`). **Not covered:** the tab in a client (drawing, clicks, the browser, the search line, Escape), a network save.

- [ ] Open the admin panel: six tabs fit, the heading BSP ADMIN is small and not cut; as a moderator READ ONLY sits under it.
- [ ] Open VAULT: the default prizes are listed with their chances (Diamond 21.0 %, Antimatter Pellet 1.0 % with every mod installed). Pick the Nether Star: count 1, weight 5, "5.0% of rolls, about 1 in 20".
- [ ] Press + on WEIGHT, then shift-click +: 6, then 16; the chances in the list change and "Unsaved changes" shows; SAVE lights.
- [ ] Hold an enchanted, renamed sword and press FROM MY HAND: the prize becomes that sword; the detail says "Enchanted and named".
- [ ] PICK FROM LIST: the browser opens with a search line; type "apple", click the Golden Apple: it replaces the prize. Open it again and press Escape: the browser closes, the panel stays open.
- [ ] NEW PRIZE: pick an item; it is added at the end with weight 1 and chosen. Add prizes until 24: NEW PRIZE greys out.
- [ ] DELETE the chosen prize, then SAVE: "Saved N prizes." in green; REFRESH shows the saved table.
- [ ] As a moderator: every key is grey; the list and the detail still show.
- [ ] Redeem prize rolls after the save: only the saved prizes come up.
- [ ] On a network: SAVE on server A, open VAULT on server B: the same table, with "Every server uses this table." in A's answer.

## Coin Vault INTEREST tab (2026-11-07, 1.14.1)

Covered by GameTests (batch `vault_interest`): `interest_tab_prize_state_and_next_roll` (earning with the minutes to the next roll, full, short) and `interest_tab_synced_values_are_scaled_and_clamped`. **Not covered:** the tab in a client (drawing, the ladder, the fitted text), "paid on another server" and "off".

- [ ] Open a vault: four tabs, STORAGE ACCESS SECURITY INTEREST, every label readable.
- [ ] With 24 Diamond and 4 Netherite coins stored, open INTEREST: YOUR HOARD 128 coin value; the ×2 step lit; "384 more coin value for ×3"; A DAY 25.6 / 76.8 / 2; WAITING counts match the Storage strip.
- [ ] Wait or set `vault.prizes.hoursPerRoll` to 0.05: the pips light as rolls arrive; "next in 0:03" counts down; at 6 the line says "6 waiting: redeem to earn more".
- [ ] Redeem from the INTEREST tab: the counts drop to 0 and the prizes arrive.
- [ ] Take coins out below 32: the line says how much more coin value is needed for prize rolls; the lit step moves down.
- [ ] Set `vault.prizes.hoursPerRoll` to 0: "Prize rolls are off".
- [ ] On a network: with coins on a server whose id sorts first, open INTEREST on the other: "Paid on another server".
- [ ] Storage tab: with prizes waiting the second line reads "76 Tetrium, 2 Illyrium, 2 prizes", shrunk to fit left of Redeem.

## Vault interest audit fixes (2026-11-07, 1.14.1)

Covered by GameTests (batch `vault_interest`): `a_clock_going_back_pays_nothing_twice`, `network_time_waits_until_the_other_servers_are_known`, `unknown_prizes_count_toward_the_limit`. **Not covered:** the network itself (the periodic accrual at each vault sync, "Waiting for the network"), the VAULT tab's size check, the save refused while the database is down.

- [ ] On a network: keep coins on servers A and B (A's id sorts first), redeem the prize rolls on A, move A's coins to a chest, wait 30 s and open B's vault: B shows no backlog of rolls, only what builds from then on.
- [ ] Restart a network server and open a vault within 30 s: INTEREST says "Waiting for the network"; after the first sync the rolls carry on.
- [ ] Stop MySQL and SAVE in the VAULT tab: the answer says the database is not connected; the table is unchanged.
- [ ] Put a written book with many full pages, or a filled shulker box, in the prize table as several prizes and SAVE: past about 32 KB the tab says the table is too big, and the admin stays connected.
- [ ] Empty the prize table, wait for a roll and Redeem: the chat says the rolls keep waiting.

## Main totem remembered (2026-11-08, 1.15.0)

Server-side rules are covered by the GameTests in `MainTotemGameTests` (batch `main_totem`). In game:

- [ ] A player with four placed totems: the first one placed buys Anchor 2 and 3 and Survey; the other three show "Not your main totem" on the CHUNKS tab and refuse Anchor 2 with "Only your main totem can go further".
- [ ] Pick the main totem up and place it somewhere else: it keeps its chunk layout and is still the main totem. While it is carried, another of the player's totems shows as main.
- [ ] Have a second player steal the main totem: one of the owner's other totems (the highest tier) shows as main at once and can buy Anchor 2. The thief's own first totem stays their main totem; the stolen one loads only its own chunk.
- [ ] Restart the server: the same totems are main as before the restart.
- [ ] On the live server where the report came from: the player's main totem buys Anchor again after the update. The log shows any "The chunk ledger listed a Shatter Totem ... the entry is dropped" lines at start; send them if the main totem is still refused.

## Compass range (2026-11-08, 1.15.0)

The reach rules are covered by `CompassRangeGameTests` (batch `compass_range`). From the Compass Tuner on, the levels are bought at a tuner, not on the compass: the WIDER, DEEPER and price lines below apply to 1.15.0 to 1.19.x only (see "Compass Tuner" below).

- [ ] Open a new compass: the screen is taller, with REACH under the cooldown line. The side view shows a small turquoise box, "100 each way" bottom left, "10 up or down" top right, "next" in gold bottom right, and a dotted gold outline a little wider and a little taller than the box.
- [ ] WIDER with 10 Copper Coins: the coins go, the box widens, the label reads "250 each way" and the price under WIDER reads "10 Gold". Hovering over WIDER says "Next level: 500 blocks each way". With too few coins the price is red and the key is grey.
- [ ] DEEPER works the same way for up or down, starting at 10 Copper.
- [ ] Buy both ladders to the top (creative is free, and says "Free" under the keys): both keys read "Maxed", the prices and "next" go, and the box fills most of the panel; the distance labels stay clear of it and "ground" keeps a dark patch behind it.
- [ ] Start tracking where no rival totem is in reach: the needle spins and "No rival totem within range" shows in red beside REACH. Walk into reach without closing the screen: within about a second the line goes; close it and the needle points.
- [ ] Hover over the compass in the inventory: the tooltip has "Reach: 500 blocks around you, 20 up or down" (or the compass's own levels) in aqua.
- [ ] At GUI scale 3 and 4 on a small window the whole screen still fits (it scales down).
- [ ] Hotbar pips: a new compass in the hotbar looks as it does today. After WIDER twice, two turquoise pips sit along its bottom edge from the left; after DEEPER once, one gold pip sits at the bottom of its right edge. At 6 and 6 the bottom shows six turquoise pips and the right edge six gold ones, with the needle still turning. The pips show in the inventory and in a chest too, but not on the compass held in the hand or dropped on the ground.
- [ ] The pips are readable at GUI scale 2 and do not hide the needle's tip at any angle.
- [ ] Guide book, Totem Compass entry: the pages "Reach" and "Reading the compass" follow the first page, and neither is squashed to a smaller font.

- [ ] A new compass, loaded and started 150 blocks from a rival totem on the same level: the needle spins. Walk to within 100 blocks: it points at the totem.
- [ ] A rival totem 30 blocks below you, 20 across: a new compass does not find it; one with Up or down level 2 (35) does.
- [ ] With no coins loaded, the compass points to your own totem from 3,000 blocks away.
- [ ] Carry an upgraded compass to another server of the network: it keeps its levels. A new compass made there starts at 100 / 10.
- [ ] A Decoy Totem still takes over a tracking compass inside the decoy's range.

## Totem radiation (2026-11-08, 1.15.0)

The rules are covered by `TotemRadiationGameTests` (batch `totem_radiation`). The coating, the layer count and the totem's readout come in later steps. In game, with a compass at full reach (creative, or `/data merge` the levels):

- [ ] A rival's Tier I totem with nothing bought: tracking never finds it, even standing next to it.
- [ ] A rival's totem at about level 27 (Tier III, 25 upgrade levels): from 200 blocks the needle spins; from about 60 it points straight at it; from about 100 it points a little to one side, and the spot is the same from another side of the totem.
- [ ] A rival's Tier V totem with most upgrades (level 120 or more): found from 2,000 blocks if the compass reaches that far; the needle leads to a spot up to a few hundred blocks off, and closes in on the totem as you walk.
- [ ] A rival's level-27 totem 100 blocks straight down: found from directly above.
- [ ] `totemRadiation.enabled = false`: every totem in the compass's reach is found again, pointed at exactly.

## Totem Radiation Coating (2026-11-08, 1.15.0)

Applying, doors and drops are covered by `TotemCoatingGameTests` (batch `totem_coating`). In game:

- [ ] Craft: Pure Illyrium Dust in the middle, Lead Plates on the four sides, Tetrium Dust in the corners gives 4 tins. JEI shows the recipe.
- [ ] Right-click a Radiation Shielding Panel with a tin: the wax-on sparkle and sound, the panel takes a turquoise glaze, one tin goes. Again: "This block is already coated" and no tin goes. On stone: "Only Radiation Shielding Panels, Windows and Doors take the coating".
- [ ] A wall of panels, half coated: the riveted border still runs round the whole wall; coated panels show the glaze with the same border.
- [ ] A coated window: lightly turquoise glass, still see-through; joined windows still form one sheet.
- [ ] Right-click a shut door with a tin: both halves turn turquoise, the door stays shut, one tin goes. Without a tin the door opens by hand as before.
- [ ] Break a coated panel, window and door: each drops with the glaze in the inventory and "Coated against totem radiation" in its tooltip; placed again it is coated. They do not stack with plain ones.
- [ ] Creative: the tin is in the BSP tab after the door; using it costs nothing.
- [ ] Old worlds: shielding placed before the update loads plain.
- [ ] Layers: a rival's level-63 totem (seen from 689) inside one closed box of coated shielding within 32 blocks. After 30 seconds a full-reach compass finds it from 551 but not 600; inside two boxes, from 441 but not 500. Open a coated door in the inner box: within 30 seconds the totem counts one layer fewer. A coated roof with plain walls does nothing.
- [ ] A large coated base (a 30 by 30 room, two layers) causes no tick spike when the totem counts (watch `/forge tps` or spark while standing in it for a minute).
- [ ] Raise that totem's tier: the coating still counts at once (no 30-second window where it shows uncoated).

### The radiation strip on the totem's screen
- [ ] Open your own totem (any tab): under the owner lines, a rule, then RADIATION and the level (tier steps plus upgrade levels; a new Tier I totem shows 0 and an empty bar with no notch). The bar's marks read 0, 500, 1,000, 1,500, 2,000, 2,500 and do not touch.
- [ ] A level-63 totem: the bar fills to about a quarter (689 of 2,500) in gold with the notch at its end. Inside 2 coated layers (after up to 30 seconds): it fills to 441 in turquoise, a dim stretch runs on to 689, the notch moves to 441.
- [ ] Hover over the bar: "Seen by tracking compasses from up to 441 blocks away" and "2 coated layers round it: 689 blocks without them".
- [ ] Click **i**: a turquoise box above the strip with the sentence in four short lines, over the status lines and the STEAL button. Click again, click on the box, or move the mouse off the key and the box: it goes. A click on the box never steals, and on the Operator tab never unclaims.
- [ ] A rival's totem (the STEAL view) shows the same strip; the STEAL button is not covered unless the box is open.
- [ ] `totemRadiation.enabled = false`: the strip says "Totem radiation is off on this server" and has no bar and no i key.
- [ ] Operator tab (admin): the second row of keys (Cancel / Finish steal, Reset buffs) sits above the strip's rule, not across it.
- [ ] Hover over the bar of an unclaimed totem: "Unclaimed: no compass tracks it". A Tier I totem with one upgrade level: "Too weak for any compass to see". With one coated layer: "Coated layers round it: 1 (… blocks without them)".
- [ ] Break a plain panel: it stacks with freshly crafted panels.
- [ ] At GUI scale 3 and 4 the taller screen still fits (it scales down).
- [ ] Guide book: Totem Radiation (totem category) has three pages and Totem Radiation Coating (Radiation category) a spotlight, "Layers" and the recipe; none is squashed to a smaller font. The links between them and to the compass open the right entries.
- [ ] JEI and EMI: the tin has an info page and its recipe.

## New-player protection (2026-11-08, 1.15.0)

The rules are covered by `ProtectionGameTests` (batches `protection`, `protection_admin`, `protection_screen`). The settings live in the world's `data/bsp_core_protection.dat` and, on a network, the `state` row `radiation_protection`; they are set on the admin panel's RADIATION tab.

- [ ] With BSP-RankUp and a ladder that has Sentinel: a player below Sentinel places a Tier I or II totem; a rival's tracking compass at full reach never finds it, even next to it. The same player's Tier III totem is found as usual.
- [ ] That player reaches Sentinel (or an admin sets their rank): within a minute their totems are found.
- [ ] On a network: the player reaches Sentinel on server A; their totem on server B is found from B within a minute, without the player visiting B.
- [ ] End a season: everyone's record starts empty for the new season; long-time players stop being protected again once seen (at login or within a minute, from RankUp). On a network, a server that was off during the season's end does not bring last season's record back.
- [ ] Without RankUp: the log has one line saying rank mode protects nobody; every totem radiates as before.
- [ ] MySQL: the table `protection_seen` exists and fills as players are seen.

### The RADIATION tab
- [ ] `/bsp admin`: seven tabs, the last RADIATION (its label a little smaller to fit); the heading reads ADMIN; every tab still opens and works.
- [ ] RADIATION, RANK: RankUp's ladder, lowest first; click Guardian: it lights violet with "protection ends here", the rows above it (the lower ranks) read "protected"; SAVE lights; save: "Saved." (on a network: "...on every server; the numbers on this one.").
- [ ] Change only a number and SAVE: "Saved this server's numbers." The protection is untouched, even if another admin changed it on another server since this tab was opened.
- [ ] A saved rank no longer on RankUp's ladder: no row lights, a red line says it is not on the ladder, and the numbers can still be saved.
- [ ] PLAYTIME: the hours box with − and + (shift for 10); OFF: "Every totem radiates by its level."
- [ ] The numbers: − and + change each, shift takes bigger steps (100 to 1,000 on the furthest distance); the chart's curve and the gold "level N" line move as Full radiation and Furthest change; ON/OFF flattens the curve to the top.
- [ ] SAVE, then reopen the panel: the values stay; the server config's `totemRadiation` section holds them.
- [ ] As a moderator: everything shows, every key is grey, and the heading reads VIEW in gold (on every tab). While editing a kit the heading reads KIT.
- [ ] Without RankUp: RANK shows "BSP-RankUp is not here, or its ladder is empty: rank protection protects nobody."; the numbers still save.
- [ ] Save with the network database down, changing the protection: the answer, on two lines at the bottom, says it could not reach the database; the numbers are saved.
- [ ] After a SAVE that turns radiation off or changes the furthest distance, another player's open totem screen shows the change within a second or two, without reconnecting.
- [ ] On a network: save on server A; server B's tab shows the same protection within seconds (Redis) or at the next catch-up.

### The totem's strip while protected
- [ ] A protected player's Tier I totem: the strip shows the level, an empty bar with "PROTECTED until the owner reaches Sentinel" in turquoise inside it, and "New players' totems give off no totem radiation." under it (no 0 to 2,500 marks). Hover over the bar: the Tier II rule and "This one starts when its owner reaches Sentinel."
- [ ] PLAYTIME mode: "PROTECTED until 24 h of playtime (13 h 20 m played)"; the minutes move on within a minute or so while the owner plays.
- [ ] The owner reaches the rank (or the hours): within about a minute (when they are next seen) the strip shows the bar again.
- [ ] Raise the totem to Tier III: the bar shows at once (Tier III and up are never protected).
- [ ] A visitor (STEAL view) sees the same PROTECTED line.
- [ ] Guide book, Totem Radiation: the "New players" page follows "Finding and hiding" and is not squashed.

## Team factory limit (2026-11-08, 1.15.0)

The rules are covered by `FactoryCapGameTests` (batch `factory_cap`): the number for each team size, the refusal when placing, the newest slice pausing and pressing again, a slice that was unloaded when the team grew, and the ranking with slices on other servers. The screen and the network are not covered.

- [ ] Alone with 10 slices: placing an eleventh is refused with "You already own the maximum of 10 Shatter Coin Factory slices". The factory screen's summary reads "... (owns 10/10) ...".
- [ ] Join a team of 4 (6 each) while owning 8 slices: within a second or two the 2 slices placed last show "Paused: over the owner's factory limit" on their lanes (hover the lane), the heading reads ATTENTION, and their press bars stop. The other 6 keep pressing. The summary reads "Owner: ... Slices: .../10  Owns 8/6 (team of 4)  Motivators: ...". It fits on one line and stays clear of the POWER key, also with a long owner name.
- [ ] A teammate opens the same factory: the summary shows the owner's numbers, not the teammate's.
- [ ] In that team, placing a seventh slice is refused with "Your team of 4 may own 6 Shatter Coin Factory slices each".
- [ ] Break one of the 6 running slices: one paused slice presses again within a second or two (the older of the two).
- [ ] Leave the team: every slice presses again; the summary is back to "(owns 7/10)". The team left behind (now 3) takes 7 each.
- [ ] Save, restart the server: paused slices stay paused and running ones run; no slice catches up time it spent paused.
- [ ] Config: set `factory.maxPerTeamSize` to [10, 9, 8, 7, 6] and reload: the limits follow; `maxPerPlayer` 8 caps everyone at 8.
- [ ] MySQL: `factory_slices` has the column `placed_ms`; new slices get the time they were placed, and older rows get their server's saved times when that server connects.
- [ ] Network: a player with 4 slices on server A and 4 on server B joins a team of 4 (6 each): the 2 newest of the 8 pause (whichever servers they are on), within five minutes on the server they are not on. Leave the team: they press again.

## Coin stamp (2026-11-08, 1.15.0)

The rules are covered by `CoinStampGameTests` (batch `coin_stamp`): stamping and the tray, a teammate's totem, your own totem's spending order, the client's view of which coins pay. The screens are not covered.

- [ ] In a team, press a coin: its tooltip reads "Pressed for team <Name>" (grey, under the value). Alone: "Pressed outside a team". A coin from before the update has no such line.
- [ ] Coins pressed for the team and outside a team sit in separate stacks; old coins stack with neither.
- [ ] Leave the team with team coins on a factory's tray: the slice stops with "Take the coins out: pressed outside the owner's team" on its lane; take them and it presses on.
- [ ] Open a teammate's totem holding only coins pressed outside the team: the wallet row shows 0 of that tier, the card reads "Re-press N Gold coins" (one line, also on the Herald and Tripwire cards), Buy and Raise stay off. Clicking anyway (or through a stale screen) gives "N of your Gold coins were pressed outside this team: re-press them" in the action bar, whole on screen.
- [ ] Add team coins: the wallet counts them, Buy lights, buying takes only those; the outside coins stay.
- [ ] Your own totem with both kinds: buying takes the outside ones first.
- [ ] A friend on the access list of a player in a team: same as a teammate. A friend of a player in no team: any coins pay.
- [ ] Carrying a teammate's totem: the same refusal in the action bar (the carried screen counts all coins; the server decides).
- [ ] Lockpick a vault holding stamped coins: the coins you get keep their tooltips.
- [ ] Bank: put 2 team coins, 2 outside-a-team coins and 1 old coin of one tier in the bank, then take 3 out: the 2 team coins and the old one come back; the last 2 come back still "Pressed outside a team". On a network, do the deposit on one server and the withdrawal on another: the same.
- [ ] MySQL: the table `bank_coin_stamps` exists and has a row per stamp and tier while stamped coins are banked; rows go when they are taken out.
- [ ] Pay a spawn shop 1 Copper with only a Gold coin pressed outside a team: the change carries "Pressed outside a team". Sell to a spawn shop for coins while in a team: the coins read "Pressed for team <Name>".
- [ ] A vault prize that is a coin reads "Pressed for team <Name>" (or outside a team).
- [ ] Have someone else break your vault holding stamped coins; open another vault of yours: the coins come back with their tooltips.

## Re-pressing (2026-11-08, 1.15.0)

Covered by `CoinStampGameTests` (batch `coin_stamp`): half the time and RF, the stamp on the way out, which coins a slot takes, shift-click, a coin left when the owner leaves the team. The screen and the belt are not covered.

- [ ] In a team, shift-click Gold coins pressed outside the team (or another team's) from the inventory: they go into a free lane's blank slot. Coins pressed for the team, and old coins, stay in the inventory.
- [ ] The lane gets a violet frame and a violet bar; hovering says "Re-pressing a Gold coin: ... left" and "Half the time and RF; comes out for the owner's team". The time is half a Gold press (8 h with no upgrades).
- [ ] The belt carries a coin in, not a blank. The RF gauge drops by half a Gold coin's RF when it starts.
- [ ] The finished coin reads "Pressed for team <Name>" and pays on a teammate's totem.
- [ ] Leave the team with coins waiting in the slot: the lane turns red, "No re-press needed for the owner's team now: take it out". Alone, the slot takes no coins at all.
- [ ] Hover the empty blank slot: "Coin blanks, or coins to re-press, go here". All tooltips fit on screen at GUI scale 3 on a 1280 x 720 window.

## Team surcharge (2026-11-08, 1.15.0)

Covered by `TeamSurchargeGameTests` (batch `surcharge`): the percent per team size, the Pieces, a teammate paying from their bank, refusing one Piece short, nothing alone, the carried screen's numbers. The card and network are not covered.

- [ ] Alone: a totem's card and Raise box show no surcharge, and buying takes no Pieces.
- [ ] In a team of 4, open a team member's totem: the card shows "+18% team" over "... Pieces" in violet to the right of the price, on two lines that do not touch the XP; the Raise box shows the same between the price and the (narrower) Raise key, and "Raise" fits in its key.
- [ ] Buy a level: the coins, XP and the Pieces go; the bank's log has "+18% team surcharge: ...". With too few Pieces: "The team surcharge is ... Pieces and your bank holds ..." and nothing is taken.
- [ ] A member leaves: within a moment the card shows +12%. Carry the totem (right-click with it): the upgrade screen shows the same surcharge.
- [ ] Compass upgrades cost the same as before in a team.
- [ ] Creative: prices read "free" and no surcharge shows.
- [ ] Operator tab on the totem: the gate's − / + halves still work in the narrower key.
- [ ] Network: buy on server A with the bank on the database; the Pieces leave the network balance; with the database down, buying in a team says the bank could not take the surcharge.

## Team coin balance audit fixes (2026-11-08, 1.15.0)

Covered by `a_renamed_team_keeps_pressing_and_an_old_tray_takes_the_stamp` and `a_slice_goes_over_at_the_join_that_crossed_the_limit`. The network parts are not covered.

- [ ] A factory with old coins on its tray from before the update: the next coin joins them and the whole tray reads "Pressed for team <Name>" (or outside a team); the press does not stop.
- [ ] Rename the team while coins sit on a tray: the next coin joins them and the tray shows the new name.
- [ ] Network: a player over the limit with paused slices on server B; restart B: the paused slices stay paused (also while the database is unreachable at start).
- [ ] Network, team surcharge: stop the database between clicking Buy and the answer: the buyer is told the bank could not take it, or, if the bank took it and the purchase no longer holds, that it went back (a failed return is logged as an error with the player and amount, and the player is told to ask an admin).

## Market and lottery api (2026-11-08, 1.16.0, BSP-Server Utilities request SU-BC1)

GameTests: `market_api` (lots and orders listed with their items intact, ended ones and a filled order left out, a lot listed until its last millisecond) and `lottery_api` (the summary after an add, the names in, an empty pot refused alike through the api and the command, a draw through the api, "busy" during a draw, the summary's newest win after it). These need a network or Server Utilities:

- [ ] MySQL network, two servers: list a lot and place an order on server A. On server B, `BspMarket.openLots` / `openOrders` (through Server Utilities' panel) show them within a minute, or at once after `BspMarket.refresh`; `lotsReadMs` moves on at each read.
- [ ] Stop MySQL, call `BspMarket.refresh`: its callback still runs, and `lotsReadMs` stays at the last good read.
- [ ] Start a network server with MySQL stopped: `BspMarket.openLots` is empty with `lotsReadMs` 0, and `BspLottery.connected()` is false with an empty summary.
- [ ] MySQL network: draw from the panel on server A. The countdown shows on both servers, the winner is paid once, the wins list on both shows it, and A's log names the staff member as the one who started it. `BspLottery.summary` on server B shows `COUNTING` during the count.
- [ ] Draw from the panel on server A and, during the count, `/bsp lottery draw` on server B: B answers that a draw is already running.
- [ ] MySQL stopped: a draw from the panel answers "unreachable" and nothing shows.

## Totem radiation detected (2026-11-09, 1.16.0)

GameTests (batch `compass_range`): `compass_feels_radiation_from_a_rival_totem_outside_its_reach` (a rival's level-63 totem, seen from 689, detected 400 blocks out by a new compass with no needle target; the screen's state; cleared when nothing is detected; the needle points again once the reach covers the totem; nothing while not tracking, and the state ends with the tracking time) and `compass_detects_radiation_with_the_totem_in_reach_but_unseen`; batch `compass_radiation_off`: `compass_detects_no_radiation_with_radiation_turned_off`. In game, with a rival's Tier IV totem of about level 63 and a new compass loaded with coins and tracking:

- [ ] About 400 blocks from the totem, on any side: the needle turns steadily, once every 4 seconds; "TOTEM RADIATION DETECTED" sits above the hotbar with the compass turning on its left and a gold dot pulsing on its right; the compass screen says "Totem radiation detected" in gold.
- [ ] The chip shows with the compass in the off hand too, and goes when you switch to another item or open F1.
- [ ] With armour and absorption hearts (several rows), and while riding a horse: the chip stays 2 pixels above the game's own action-bar messages (play a music disc or try to sleep in daytime to see one), which stay above the hearts.
- [ ] While a Recall offer card is up (your totem being stolen): the chip sits above the card.
- [ ] Walk away to 900 blocks: within a second the needle wobbles as with nothing in range, the chip goes, and the screen says "No rival totem within range".
- [ ] Buy WIDER until the reach covers the totem, closer than 689 blocks: the needle points again and the chip goes.
- [ ] Let the tracking time run out: the chip goes and the needle points at your own nearest totem.
- [ ] A working Decoy Totem in its range: the needle points at the decoy, no chip.
- [ ] A new player's protected Tier II totem nearby: never detected.
- [ ] `totemRadiation.enabled = false`: never detected.
- [ ] Drop the compass while it turns slowly, or put it in an item frame: it keeps turning until its tracking time is over, then wobbles.

## Machine automation (2026-11-10, 1.16.1)

GameTests (batch `automation`, 13):
- Every tick for 1,000 ticks, these ask for the item handler, push an input in and pull the outputs out. The handler is always there, an input always goes in while its slot has room, and the outputs come out.
  - `automation_tetrium_crucible_every_tick`
  - `automation_combination_forge_every_tick`
  - `automation_illyrium_crucible_hatches_every_tick`
- `automation_every_machine_answers_pipes_alike` covers every machine, every face and every slot, against about thirty items:
  - "valid" matches what an insert takes;
  - a slot shows its contents exactly when the face can fill or empty it;
  - a simulated take-out matches the real one;
  - a controller's faces connect to nothing.
- `automation_valid_follows_the_face`: what each face shows, and that the machine keeps its own copy of a handed stack.
- `automation_slot_limit_is_the_real_cap`: the Totem Forge's limit.
- `automation_hatch_follows_the_structure` and `automation_pylons_follow_the_structure`: one handler that stays, reaching the machine only while it is formed.
- `automation_handlers_come_back_after_revive`.
- `automation_fluid_containers_stay_until_used`: magma, lava and water buckets.
- `automation_leftover_slag_goes_back`, `automation_forge_returns_nuggets_it_cannot_use` and `automation_centrifuge_returns_ingots_it_cannot_use`.

In game, in the pack (right and left hatches are as seen from the front of the controller):

- [ ] **AE2:** an export bus on the right Item Hatch of an alloying Illyrium Crucible pushes Tetrium Dust, and an import bus on the left hatch pulls Illyrium Nuggets. Leave it 10 minutes: dust is topped up as it is used, about one a minute without cards, and the nuggets come out.
- [ ] **AE2 pattern provider in blocking mode** on a Tetrium Crucible's side: it waits while ore is still in the machine, and pushes the next pattern once the ore is used up.
- [ ] **AE2 storage bus** on a crucible's bottom face lists only the nuggets and slag, not the ore or the upgrades.
- [ ] **Tetrium Crucible and Combination Forge:** an export bus on a side, an import bus on the bottom; both keep going for 10 minutes.
- [ ] **Combination Forge, no upgrade:** push Illyrium Nuggets in. The import bus takes them back out, and Tetrium Nuggets go in after. Fit the upgrade: the Illyrium Nuggets stay and become ingots.
- [ ] **Illyrium Crucible, leftover slag:** with Pure Illyrium Dust in the main slot and one Tetrium Slag left in the additive slot, an import bus on the left hatch takes the slag out and dust goes in. With Illyrium Ore in the main slot, the slag stays.
- [ ] **Illyrium Crucible fed Magma Blocks** through the right hatch, with an import bus on the left hatch: the magma stays in and melts; only nuggets come out. The same with Water Buckets into the Illyrium Refinery: the water buckets stay and the empty buckets come out.
- [ ] **Refined Storage:**
  - An Importer under a crucible pulls nuggets and slag at full speed, with ore and upgrades in the machine.
  - An External Storage on its bottom face lists only the outputs.
  - An Exporter on a side feeds ore.
- [ ] **Mekanism:** a Logistical Transporter in pull mode on a crucible's bottom moves the outputs into a chest, and one on a side feeds ore. Put a transporter on the Totem Forge's Metal Intake hatch feeding ingots: no ingots bounce back or sit idle in the pipe once the forge has all it needs.
- [ ] **EnderIO:** item conduits on the right (insert) and left (extract) hatches of an Illyrium Crucible, with a filter in one. Break a casing: the flow stops. Put the casing back: it starts again, with the conduits' settings and the filter still in place.
- [ ] **Industrial Foregoing:** an Item Transporter extracting from a crucible's bottom keeps taking nuggets while ore and upgrades sit in the machine. A conveyor with an Insertion Upgrade into a crucible's top feeds ore.
- [ ] **Create:** a funnel feeds a crucible's side from a belt, and a funnel under it pulls the outputs.
- [ ] **XNet:** an item channel with an extractor on a crucible's bottom and an inserter on its side moves items both ways. Before the Illyrium Crucible is finished, the controller's screen offers an Item connector on a hatch as soon as the hatch is in place.
- [ ] **Integrated Tunnels:** an importer on a crucible's bottom and an exporter on its side, with no part errors.
- [ ] **Sophisticated Storage:** a chest with a Hopper Upgrade below an Item Hatch placed before the structure is finished starts taking outputs once the crucible forms.
- [ ] **Functional Storage:** a drawer with a Pull Upgrade under a crucible takes the outputs.
- [ ] **Vanilla hopper** under a crucible takes the outputs, and one above feeds ore.
- [ ] **A multiblock across two chunks** with pipes on its hatches: fly 20 chunks away and back. The pipes work again without being rebuilt.

## BSP keys in Controls (2026-11-10, 1.16.2)

GameTest (batch `event_names`): `event_handlers_have_names_of_their_own`. It reads the mod's scan data and fails if two `@SubscribeEvent` handlers share a package, class simple name, method name and event (Forge merges those into one listener).

The defaults are Siege on 0, Recall accept and decline on Home and End, team invite accept and decline on Insert and Delete, and X-ray on X. They were chosen against the pack's saved controls, where every letter key is taken. In game, in the pack, with the 1.16.2 client and a fresh `options.txt` (or Controls > Reset All):

- [ ] Options > Controls > Key Binds, BSP Core category:
  - X-ray on/off (X), Siege on/off (0), Accept a Recall (Home), Decline a Recall (End), Accept a team invite (Insert), Decline a team invite (Delete).
  - Open the Team screen, Open the kit browser and Show or hide totem auras are unbound.
  - Each key is listed once, and none shows red (no conflict).
- [ ] X toggles X-ray. 0 toggles Siege with the power; without it, the action bar says so. With Mekanism armour on, V changes the head mode only.
- [ ] A Recall card reads "[HOME] Recall [END] Stay" and fits the card; Home and End answer it (have another player start taking your placed totem).
- [ ] A team invite card reads "INSERT accept · DELETE decline · …" and fits the card; Insert and Delete answer it.
- [ ] Bind the kit browser and the aura key to free keys: each opens the kit browser, or shows and hides totem auras.
- [ ] A game with the old saved controls (six X-ray lines in `options.txt`): it starts, and X-ray stays on X. After leaving Controls, `options.txt` holds one line per BSP key.

## Lava bucket burnt or poured (2026-11-11, 1.17.0)

GameTests (batch `lava_tank`): `a_poured_bucket_goes_further_than_a_burnt_one`, `crucible_fuel_slot_burns_a_lava_bucket_for_its_configured_time`, `forge_fuel_slot_burns_a_lava_bucket_for_its_configured_time`; the shipped-defaults checks in `lava_tank_takes_lava_from_any_side_and_cannot_be_drained` and `forge_runs_on_lava_with_no_fuel` read 40 and 80. Batch `lava_rates`: `old_tank_lava_rates_move_once`.

In game, on a fresh world or a server config with no edits:

- [ ] `config/bsp_core-common.toml` (or the server's copy): `tetrium_crucible.lavaPerOre = 40`, `lavaBucketTicks = 3000`, `lavaRatesMoved = true`; `combination_forge.lavaPerJob = 80`, `lavaBucketTicks = 3000`.
- [ ] A config that still has `lavaPerOre = 100` and `lavaPerJob = 200` from an older version: after one start they read 40 and 80, and the log says the old tank lava rates were moved. Set 100 again and restart: it stays 100.
- [ ] Tetrium Crucible with only a lava bucket in the fuel slot and a stack of Tetrium Ore: 10 ores smelt, the empty bucket stays in the slot, the HEAT gauge empties.
- [ ] The same crucible with the bucket poured in (right-click with it) and no fuel: 25 ores smelt, the tank gauge falls 40 mB an ore.
- [ ] Combination Forge on a lava bucket in the fuel slot: 5 ingots from nuggets. Poured into its tank: 12 ingots, 80 mB each.
- [ ] Coal still burns 1,600 ticks in either fuel slot, as in a furnace: about 5 crucible ores.
- [ ] JEI or EMI on the crucible reads "Fuel or 40 mB lava"; on the forge "Fuel, 80 mB lava, or RF".
- [ ] Guide, Tetrium page, crucible recipe: "A lava bucket poured in lasts 25 ores; burnt as fuel, 10." The page fits without shrinking its text.

## Mob powers as data (2026-11-11, 1.17.0)

GameTests (batch `chamber`): `mob_powers_come_after_every_totem_power`, `no_totem_can_hold_a_mob_power`, `a_mob_power_rides_plasma_and_an_old_save_still_loads`, `the_drop_table_names_each_drop_its_power`, `a_drop_line_must_name_a_mob_power_and_a_worth`; `every_upgrade_on_the_tree_can_be_clicked_and_has_its_own_label` now checks the totem's powers only.

In game:

- [ ] A 1.16.2 client cannot join a server of this version (protocol 13), and the reverse.
- [ ] A world with a filled Plasma Tank, a charged Plasma Battery and a running Projector from 1.16.2 loads with the same plasma and powers.
- [ ] The totem's upgrade tree looks as before: no new nodes, every node clickable, no new orbs round a placed totem.
- [ ] `/bsp buff growth 2` holding a totem says there is no power called growth; the suggestions list only the totem's powers.
- [ ] The config file has a `mob_chamber` section with `dropPowers` (17 lines) and `mbPerWorth = 24000`. A bad line (for example `minecraft:bone=damage,1`) is refused by the config check on load (note what Forge does with the list: drops the line or puts the default back).
- [ ] The Wither Bone is in the BSP creative tab: a black bone with grey knuckles, named "Wither Bone".

## Plasma pools in a tank (2026-11-11, 1.17.0)

GameTests (batch `chamber`, class `TankPoolGameTests`): `plasma_sorts_into_pools_as_it_arrives`, `draining_one_pool_leaves_the_others`, `a_port_drains_plain_and_totem_in_proportion`, `an_old_tank_loads_with_its_powers_in_the_totem_pool`, `a_broken_tank_remembers_every_pool`, `a_smaller_tank_loses_plain_plasma_first`, `an_old_dormant_tank_comes_back_as_plain_plasma`. The older `tank_passes_on_the_powers_its_plasma_carries_until_it_is_used_up` still passes unchanged.

In game:

- [ ] A tank filled by a totem with powers in 1.16.2 opens in this version with the same amount, and its screen still lists the powers. Its ports still pass the powers on to a Projector.
- [ ] The fill bar: plain plasma is blue (#4CB2FA), totem plasma teal (#19D3B0). A tank fed partly from a totem and partly from a plain source shows two bands side by side, widths in proportion.
- [ ] Break one glass block of a tank holding totem-powered plasma and put it back: the plasma and its powers come back (screen and Jade).
- [ ] Rebuild a tank smaller over the old box: what does not fit is lost from plain plasma first.
- [ ] Jade on a tank lists the powers as before.

## Spawn Grate, and no natural spawns in tanks (2026-11-11, 1.17.0)

GameTests (batch `tank_spawn`): `no_mob_spawns_naturally_inside_a_formed_tank`, `a_block_put_inside_still_counts_as_inside`, `an_unformed_box_is_left_to_the_game`, `a_spawn_grate_makes_the_tank_a_chamber`, `a_spawn_grate_goes_on_a_face_not_an_edge`.

In game:

- [ ] Build a 5-wide tank in the dark (or at night, away from light) and leave it for a few minutes: no mob appears inside. Before this version zombies and skeletons could.
- [ ] The Spawn Grate in the creative tab and JEI: crafted from a redstone lamp (top), iron bars either side of a Tank Casing, a Tetrium Plate below.
- [ ] Its look on every face: dark frame round a recess with five light bars, a skull plate with two dark eyes and a red lamp. Mined with an iron pickaxe or better, drops itself.
- [ ] Put a grate on a face of a tank in place of a glass block: the tank forms. On an edge it does not.
- [ ] Jade and the tank screen behave as for any tank (the chamber tab comes later).

## Mob Chamber spawning (2026-11-11, 1.17.0)

GameTests (batch `chamber_spawn`): `the_timer_shrinks_and_the_cap_grows_with_size`, `a_chamber_spawns_from_the_start_mark_with_no_ai`, `the_switch_picks_monsters_or_the_rest`, `only_mobs_that_fit_spawn`, `the_plasma_burns_a_mob_in_about_five_seconds`, `a_mob_put_inside_is_claimed_and_a_broken_tank_wakes_it`, `a_chamber_enderman_does_not_teleport_out`, `a_plain_tank_does_not_spawn`.

In game (the chamber screen and the loot come later; watch through the glass):

- [ ] A 6-wide chamber in the plains, 15% full or more: a mob appears about every 26 seconds, stands still, and dies about 5 seconds later. Below 15% nothing appears.
- [ ] No more than four alive at once in a 6-wide chamber; one at a time in a 4-wide one.
- [ ] Endermen appear only when the inside is 3 blocks tall or more, and do not teleport out when burned.
- [ ] Zombies and skeletons burn in daylight through the glass as well; that is the sun, not the plasma.
- [ ] Break one glass block while a mob stands inside: it starts to move, and later despawns like any mob.
- [ ] Peaceful: no monsters spawn in a chamber; animals still do in ALL mode.
- [ ] In a nether fortress, a chamber spawns blazes and wither skeletons (the structure's list).
- [ ] Death messages read "... burned up in plasma" (seen with a named mob, or in the log).
- [ ] The chamber's mobs give no experience.

## Mob Chamber loot store (2026-11-11, 1.17.0)

GameTests (batch `chamber_loot`): `a_kills_drops_go_into_the_store_and_tag_ten_mb`, `a_wither_skeletons_bones_are_wither_bones`, `a_kill_tag_keeps_a_pools_level_and_needs_plain_plasma`, `others_drops_and_a_full_store`, `a_hopper_under_a_port_empties_the_store`, `a_broken_tank_spills_its_loot`, `a_chicken_burned_in_a_chamber_leaves_its_meat_in_the_store`.

In game:

- [ ] A chamber running at night: no items on its floor; a hopper under a Tank Port fills with bones, rotten flesh, string and gunpowder.
- [ ] A hopper above a Tank Port does not push into it.
- [ ] A pipe from another mod (Mekanism logistical transporter, Pipez item pipe) on a Tank Port pulls the loot.
- [ ] In a nether fortress chamber, wither skeletons leave Wither Bones and coal, not bones.
- [ ] Jade on the tank lists Undead Ward, Growth and the like at level I after a few kills, each a few tens of mB (10 mB a kill).
- [ ] Break a glass block of a chamber with loot in it: the loot falls out there.

## Feeding a power (2026-11-11, 1.17.0)

GameTests (batch `chamber_feed`): `an_item_tags_a_projector_minute_at_level_one_less_at_two_and_three`, `rare_drops_tag_more_and_spider_eyes_far_less`, `feeding_waits_for_plasma_and_stops_when_the_items_run_out`, `the_tab_picks_only_drops_with_a_power`, `a_chamber_feeds_on_its_own_each_second`. Pools by level: `mob_levels_are_saved_and_merged_apart` (batch `chamber`), and `plasma_sorts_into_pools_as_it_arrives` now checks that levels stay apart.

In game: see the CHAMBER tab section below.

## Tank Extractor (2026-11-11, 1.17.0)

GameTests (batch `tank_extractor`): `each_pool_leaves_with_its_own_power`, `the_buttons_step_through_the_pools`, `a_projector_base_by_the_extractor_gets_growth_and_nothing_else`, `a_mob_power_crosses_to_the_nether_through_an_accelerator`.

In game:

- [ ] Place a Tank Extractor against a Tank Port, front facing you: the ◀ and ▶ buttons sit on the ledge under a POOL plate, the drum lies between two end plates with two gold bands.
- [ ] Click ▶: the action bar reads "Sending: Totem powers (... mB)", then each mob power in turn; ◀ steps back. Not against a port: "Set it against a Tank Port".
- [ ] The sight glass (front and top) glows in the pool's colour: blue plain, teal totem, green Growth, and so on. The item in the inventory shows blue.
- [ ] Cables from the extractor to a Projector Base: the base's plasma carries the chosen power (Jade). The tank's other pools stay.
- [ ] Through an Accelerator to another world: a Decelerator there receives the mob power (Jade on the core).
- [ ] The extractor does not push the plasma back into its own tank's ports; another tank's port receives it into that tank's matching pool.
- [ ] Recipe: Tetrium Glass on top, copper ingots either side of a Tank Casing, a Tetrium Plate below. Iron pickaxe, drops itself.

## Mob powers at a Projector: team and area (2026-11-12, 1.17.0)

GameTests (batch `mob_powers`): `mob_powers_arrive_without_a_channel`, `team_powers_reach_the_team_in_reach_only`, `growth_ticks_crops_and_scales_with_the_world`; batches `mob_powers_keep`, `mob_powers_undead`, `mob_powers_lantern`: `keep_holds_items_dropped_in_reach`, `undead_ward_stops_zombies_and_skeletons`, `lantern_stops_every_monster_but_not_animals`.

In game (a Tank Extractor sending a mob pool to a Projector Base and Projector):

- [ ] The Projector still offers its totem powers on two channels; the mob powers apply on top without being chosen.
- [ ] Haste: the owner mines faster within 16 blocks at level I; a friend with Ward access too; a stranger not.
- [ ] Fire Ward: the owner stands in lava without harm within reach. Tide: breathes under water.
- [ ] Mending: a damaged pickaxe in the owner's hand loses its damage bar slowly while in reach.
- [ ] Growth: a wheat field round the Projector grows visibly faster than one outside its reach.
- [ ] Keep: an item thrown down in reach is still there after 6 minutes; one outside is gone at 5.
- [ ] Undead Ward: at night no zombies or skeletons spawn in reach, creepers still do. Lantern: no monsters at all; cows and sheep still spawn.
- [ ] A Mob Chamber inside Lantern's reach still spawns its own mobs.

## Mob powers at a Projector: outsiders (2026-11-12, 1.17.0)

GameTest (batch `mob_powers_outsiders`): `outsider_powers_spare_the_team_allies_and_protected_players`.

In game, a Projector carrying Wither, Snare and Scorch:

- [ ] A stranger walking into reach withers, slows, and catches fire for a second every second; the fire stops a second after they leave.
- [ ] The owner, a teammate, a player with Ward access and an ally with the Ward perk feel nothing.
- [ ] With new-player protection on (admin panel, RADIATION tab), a protected newcomer feels nothing; once past it, they do.
- [ ] A player in creative or spectator feels nothing.
- [ ] Level I reaches 16 blocks, II 24: a stranger at 20 blocks feels a level II power but not a level I one.

## Warp Ward (2026-11-12, 1.17.0)

GameTest (batch `mob_powers_warp`): `warp_ward_holds_outsiders_in_and_keeps_them_out`.

In game, a Projector carrying Warp Ward I (16 blocks):

- [ ] A stranger in reach throws a pearl out: it lands, they stay, "A Warp Ward holds you here". Chorus fruit the same.
- [ ] A stranger outside throws a pearl in: they stay outside, "A Warp Ward keeps you out".
- [ ] The owner, a teammate, a Ward friend and an ally with the Ward perk pearl in and out freely; so does a player in creative.
- [ ] Pearls outside the reach work as usual.
- [ ] With BSP-Teleport built against this version (request WW-1), /home into the reach is refused for a stranger.

## Wireframe (2026-11-12, 1.17.0)

GameTest (batch `mob_powers_wireframe`): `wireframe_shows_outsiders_to_the_team_in_reach_after_shroud` (who is sent to whom). The drawing is client-side and has no GameTest. Look A of `tools/preview/wireframe_concepts.html`, the owner's pick.

In game, two players, a Projector carrying Wireframe I (16 blocks), the owner inside its reach:

- [ ] A stranger walking behind a wall in reach shows as a pink wire figure through the wall: head, body, two arms, two legs.
- [ ] The figure faces where the stranger's body faces, the head turns and tilts with their look, arms and legs swing as they walk, and it shrinks when they crouch.
- [ ] The figure goes when the stranger leaves reach (within about two seconds), and when the owner leaves reach.
- [ ] A teammate or Ward friend in reach shows no figure; the stranger sees no figure of the owner.
- [ ] A raider with a totem carrying Shroud in the offhand shows only after Shroud's seconds; stepping out and straight back in does not hide them again; after a minute away, stepping back in hides them again for that long.
- [ ] Lines stay thin and readable in daylight, at night, and against water and glass.

## The CHAMBER tab and the Spawn Grate's light (2026-11-12, 1.17.0)

GameTest (batch `chamber_spawn`): `the_chamber_tab_gets_what_it_shows` (the view's data, each mob's drop and power, the packet read back whole, the spawn time sent for the lamp). The screen and the grate's light are client-side, with no GameTest.

In game, a 6-wide chamber in the plains with a Spawn Grate:

- [ ] Right-click the tank: TANK and CHAMBER tabs at the top right; a plain tank shows no tabs.
- [ ] CHAMBER: the fill bar across the top with the pool bands and a gold notch at 15% labelled MOBS SPAWN; the percent and mB at the right.
- [ ] Left: "SPAWNS HERE · PLAINS", the ALL / HOSTILE / PASSIVE switch (click: the list and the tank's spawns follow), the status (below the mark / next in N s · alive of max / nothing can spawn / the server's limit), and up to eight mobs with a spawn egg, the name, the chance and the drop's power or "loot only".
- [ ] Right: the 27 loot slots with counts and tooltips; drops with a power can be clicked and get a teal frame; a second click stops feeding.
- [ ] Under the loot: FEED, the power's name in its colour, I / II / III; "N bones in the store", "24,000 mB of Growth I an item", "about 1.0 projector-minutes an item"; with nothing picked, the hint to click a drop.
- [ ] Feeding happens: the loot count falls and the fill bar's Growth band grows while plain plasma lasts.
- [ ] "Mobs up to 3 blocks tall fit" for a 5-tall tank.
- [ ] Nothing spills past the panel at the default GUI scale and at the largest that fits; the text is the tank screen's small type.
- [ ] The Spawn Grate glows soft red on its inside face (seen through the tank glass), and when a mob appears the glow brightens and the lamp under the skull on the outside flashes red for a second.

## Mob Chamber in the guide book and the recipe viewers (2026-11-12, 1.17.0)

GameTest (batch `chamber`): `the_recipe_viewers_get_a_page_per_mob` (the roster: biomes, structures, smallest tank, drop and power; the packet read back whole; a page per mob built from it).

In game:

- [ ] Guide book, The Shatter Totem: "The Mob Chamber" after Chunk Loading, eleven pages with the Spawn Grate and Tank Extractor recipes; every page fits without its text shrinking.
- [ ] The Plasma Tank entry's "Powers in the plasma" and "Breaking and rebuilding" pages read as the tank works (pools kept apart; powers kept on a break).
- [ ] JEI: a Mob Chamber category with the Spawn Grate as its catalyst. Zombie: egg, grate, rotten flesh; "Tank 3x4x3 or bigger", "Hostile, N places", "Gives Undead Ward". The egg's tooltip lists plains and other biomes; the rotten flesh's tooltip says what Undead Ward does.
- [ ] Look up a bone in JEI: the skeleton's chamber page is among its sources. Look up the Spawn Grate: every mob's page.
- [ ] Blaze and wither skeleton pages say "Nether Fortress (structure)".
- [ ] EMI shows the same pages. On a fresh join to a server both viewers have them (the list arrives before they load); after `/reload` the pages are rebuilt.
- [ ] A modded mob from a biome modifier (Tinkers' sky slime) has a page.

## Mob-power plasma kept apart by amount (2026-11-12, 1.17.0)

GameTests: `a_store_keeps_mob_plasma_apart_by_amount`, `a_tank_port_pools_each_kind_by_amount` (batch `mob_powers`), `a_trickle_gives_its_power_only_while_its_own_plasma_lasts` (batch `mob_powers_base`); the extractor and Nether tests read the stores by amount.

In game:

- [ ] A Projector fed by an interface (a totem) and a Tank Extractor sending Haste at once: Haste shows only while the extractor's Haste lasts at 400 mB a second; with the extractor empty, the projector stays on (the totem) and Haste stops.
- [ ] Through an Accelerator with plain plasma and a little Haste mixed: the far tank's Haste pool grows by the Haste sent, not by the whole flow.
- [ ] Jade on a Decelerator core and a Projector Base: the totem powers listed as before.

## A tank passes on who fed it (2026-11-13, 1.17.0)

GameTests (batch `chamber`): `a_tank_remembers_who_fed_it_while_that_plasma_lasts`, `a_projector_base_fed_from_a_tank_knows_the_team`.

In game:

- [ ] Totem with Ward feeds a tank; the tank feeds a Projector Base and Projector choosing Ward. The owner and a teammate stand in reach unharmed; a stranger is weakened. Before this, the owner was weakened too.
- [ ] The owner can change what the Projector receives; a stranger cannot.
- [ ] Break a glass block of the tank and put it back: the same holds.
- [ ] Let the tank run dry, then fill it from another player's totem: that player's team is the team.


## Audit fixes before 1.17.0 (2026-11-13, 1.17.0)

- [ ] Wither I from a Projector hurts an outsider about half a heart every two seconds, not only blackens the hearts.
- [ ] Scorch hurts a raider wearing Fire Protection armour once a second.
- [ ] A Projector Base fed by an interface (with Fortify) and a Tank Extractor (with Haste) gives both, and keeps giving Haste while the interface keeps the base full.
- [ ] Haste III trickling into a base beside plenty of Haste I gives Haste I.
- [ ] Switch the Tank Extractor from a mob pool to Plain: the base's leftover mob plasma runs the Projector as plain plasma instead of blocking it.
- [ ] Restart the server with a Projector running off its base: its owner is still team (no Wither, Ward leaves them alone) and others cannot change what it receives.
- [ ] Another player cables their own interface into your tank's Input port: your tank-fed Projectors still treat them as an outsider.
- [ ] Drain a chamber with mobs in it to empty: the mobs keep burning and their drops still go into the loot store.
- [ ] A blaze chamber (Nether fortress) fills its loot store with blaze rods; a spider chamber with spider eyes. No XP orbs appear.
- [ ] A wither skeleton chamber's CHAMBER tab row says Wither Bone / Wither after every restart.
- [ ] A big slime in a full chamber splits: the extra small slimes vanish instead of crowding the tank.
- [ ] A name-tagged mob trapped while a tank forms keeps its name and stays persistent when the tank is broken.
- [ ] With `/gamerule doTileDrops false`, breaking a chamber still spills its loot store.
- [ ] More than 16 mobs can spawn: the "+N more" line counts every one of them.
- [ ] Open the CHAMBER tab of a chamber feeding at level III: the III button is lit from the first frame.
- [ ] A raider with Shroud steps out of a Wireframe reach and straight back in: they show as soon as their first Shroud time ran out.


## Compact Machines rooms: never a totem (2026-11-15, 1.17.1)

GameTests (batch `compact_rooms`): `a_compact_machines_room_is_never_allowed_whatever_the_config_says`, `in_a_room_a_totem_is_never_placed_dropped_or_left_lying`, `a_totem_standing_in_a_room_goes_back_to_its_owner_and_a_stale_copy_is_just_removed`, and with `-PwithCm=<the pack's mods folder>` `in_the_real_compact_machines_dimension_a_totem_never_stands_or_lies`.

In game, with Compact Machines installed:

- [ ] Add `compactmachines:compact_world` to `restrictions.allowedDimensions` and start the server: one WARN says it is ignored and why.
- [ ] Inside a room, try to place your totem: refused, with "Shatter Totems can never be inside Compact Machines rooms" in red.
- [ ] Inside a room, press Q on your totem: it stays in your inventory, with the same line.
- [ ] Walk into a room carrying your totem, then log out there: the totem stands at your last spot in the Overworld (or Nether, End), not in the room.
- [ ] Die inside a room carrying your totem: it goes to your last spot in an allowed world.
- [ ] Put your totem in a chest inside a room (with the menu open it is pulled back out at once).
- [ ] Build a Totem Forge inside a room, pour a totem and let it set, then break the forge's controller: the totem goes to the pourer (into your inventory, or at your next login).
- [ ] Old world: in a test world, allow the dimension on an older BSP-Core, place a totem in a room, leave the room so its chunk unloads, update, start: a second or so after the start the log says it was found and given back; it arrives at your next login (or straight away if you are online).
- [ ] `/setblock` a totem in a room while standing there: within a second it is gone, and no totem appears anywhere (a bare block is no totem).
- [ ] On a network server, the old-world check runs once the database is connected: a totem found in a room for an offline owner arrives at their next login on any server.
- [ ] The guide book's "Your Shatter Totem" first page fits on the page with its new last sentence.

## Stall Displays and shops made of sections (2026-11-18, 1.17.2)

GameTest: `stall_display_shows_the_items_of_a_shop_made_only_of_sections`.

In game, as an admin:

- [ ] Make a shop whose page holds only section cards: section A with two items, and inside A a section B with one item. Link a Stall Display to the shop: it is whole and floats A's two items, then B's, in turn.
- [ ] Open the display's screen: the pin list shows all three items. Pin B's item: only it floats, and the screen marks it as pinned after closing and opening again.
- [ ] Unpin, then sell out (or hide) every item in A and B: the display goes back to its broken look.
- [ ] Give section A's card a requirement with `hide`: A's and B's items leave the display.
- [ ] Put a Market Stall on the same shop: green stock lamp, A's first item on the counter; Jade on the stall and on a Vendor Post for the shop says it is in stock.
- [ ] A display pinned before this version, on a shop with items of its own, still floats the same pinned item.
- [ ] Link a display to the biggest spawn shop (all its sections): the screen opens, and the pin list ends where the screen's data runs out instead of failing.
- [ ] Restart the server with a display pinned to a section item: right after the start the screen marks the same item.

## Bank & Market admin page, part 1: bank log numbers and kept messages (2026-11-18, 1.18.0)

- [ ] Start a world made with 1.17.2 that has bank history: `/bank log` shows every old row as before.
- [ ] On a network server, the bank log reads as before after the restart (the database gains three columns on start; the server log shows no errors).
- [ ] `/bank` balances, payments, coin conversion, deposits and shop buys still log their rows as before.

## Bank & Market admin page, part 2: refund rules (2026-11-18, 1.18.0)

For the network test with two servers, from the EDIT TRANSACTIONS page:
- [ ] On a network, refund the same row from two servers at once: one refund goes through, the other says it was already refunded.
- [ ] Refund a payment on both players while the receiver is on another server: both balances change at once on both servers, both get a chat line.
- [ ] Refund a player who is offline everywhere: the line shows when they next join any server.

## Bank & Market admin page, part 3: staff market cancels (2026-11-18, 1.18.0)

From the Bank & Market page's CANCEL buttons:
- [ ] Cancel a player's lot while they are offline: at their next login they read that an admin took it off, and the items are in their Collect box at a Trade Post.
- [ ] Cancel a player's request: the held pieces are back in their bank at once; they read how many.

## Bank & Market admin page, part 5: who may act (2026-11-18, 1.18.0)

On the Bank & Market page:
- [ ] A 1.17.x client cannot join a server of this version (protocol 14), and the reverse.
- [ ] A moderator (in `admin.moderators`) without `bsp_core.admin.bank` opens the page: everything shows, REFUND and CANCEL are greyed.
- [ ] Give them `/lp user <name> permission set bsp_core.admin.bank true`: after reopening, they can refund and cancel.

## Bank & Market admin page, part 6: the page (2026-11-18, 1.18.0)

- [ ] Admin panel > Players: pick a player; BANK & MARKET sits on the name line, right of "online"/"offline", and does not touch the score box below it, even for a 16-letter name.
- [ ] Click it: the wide page opens with the player's pieces, the five coins in their bank, THIS WEEK (in, out, converted, refunds), the bank log and their lots and requests. ◀ PLAYERS goes back to the Players tab with the same player picked.
- [ ] The log scrolls with the mouse wheel; the lots and requests scroll when the mouse is over them (more than five each). Hovering a log row shows its time, server, other side, detail, amounts and what is refunded; hovering a lot shows its items, price and time left.
- [ ] CANCEL on a lot: it turns into SURE? for four seconds; a second click takes the lot off; "Done." shows at the foot; the seller's Collect box has the items.
- [ ] CANCEL on a request: the held pieces are back in the buyer's bank; the page's pieces go up at once.
- [ ] As a moderator without `bsp_core.admin.bank`: the heading says VIEW ONLY and CANCEL is grey.
- [ ] GUI scale 4 on a small window (or 1080p on Auto): the page shrinks to fit; nothing runs off the panel.
- [ ] On a network: a player on another server shows their bank as the database has it.

## Bank & Market admin page, part 7: EDIT TRANSACTIONS (2026-11-18, 1.18.0)

- [ ] EDIT TRANSACTIONS opens the larger log; ◀ BACK goes back to the Bank & Market page. The wheel scrolls 21 rows at a time; hovering a row shows all of it.
- [ ] Pick a shop purchase: LEFT TO REFUND shows its pieces. FULL REFUND, SURE?, click again: "Done.", the player's pieces go up, a REFUND row appears at the top, the purchase row dims, and the player reads a chat line (or at their next login).
- [ ] Pick a sale: the box says "Pieces to take"; refund part of it; "Refunded so far" shows the part; refund the rest later.
- [ ] Pick a coin conversion: switch off "Take back the pieces it made", REFUND AMOUNT gives only the coins back; switch it on later and take the pieces back.
- [ ] Pick a payment: turn on "Also take it back from:" with the receiver's name; both balances change; the receiver reads a line too. With the receiver short, "The other player no longer has that much. Nothing changed."
- [ ] Type more than is left: the refund uses what is left at most.
- [ ] As a moderator without `bsp_core.admin.bank`: the boxes are hidden and the buttons grey.

## Bounty Board, part 1: the rules (2026-11-18, 1.19.0)

Nothing to see in game yet: the block and its screens come in later parts. On a server with this jar:
- [ ] `<world>/serverconfig/bsp_core-server.toml` has a `[bounty]` section with `maxDays = 30`, `minPieces = 1000`, `maxOpenPerPlayer = 5`, `maxAcceptedPerHunter = 5`, `notesMax = 256`.
- [ ] A world from before starts without errors in the log; `data/bsp_core_bounties.dat` appears in the world after the first bounty (from part 7 on).

## Bounty Board, part 2: the kill (2026-11-18, 1.19.0)

Needs the screens (part 7) to place and accept a bounty; until then these wait. With a bounty on player T accepted by hunter H:
- [ ] H kills T with a sword: H reads that the bounty is claimed, their bank shows a BOUNTY row; the placer and T read a line each (the placer at next login if away).
- [ ] H kills T with a bow from range: claimed.
- [ ] H hits T, a zombie lands the last hit: not claimed; the bounty stays open.
- [ ] H knocks T into lava (or off a cliff) and T dies within 5 seconds: claimed. Wait longer than 5 seconds before T dies: not claimed.
- [ ] H's tamed wolf kills T, or H's TNT does: not claimed.
- [ ] Two hunters each accepted a different bounty on T: H's kill claims only H's; the other stays.
- [ ] A coin bounty: the coins are in H's Collect box (Trade Post COLLECT for now).
- [ ] Put a player with a bounty on them into `admin.moderators`, have them log in: the bounty ends and the placer has everything back, fee included.

## Bounty Board, part 3: across the network (2026-11-18, 1.19.0)

Needs two servers on one MySQL (and Redis), and the screens (part 7). Never run against a real MySQL yet.
- [ ] Start a server on MySQL: the tables `bounties`, `bounty_hunters` and `bounty_closed` appear; nothing in the log about them.
- [ ] Place a bounty on server A: it shows on server B's board within a second or two (Redis) or a minute (without).
- [ ] Accept it on server B, kill the target on server A: the hunter (on A) is paid once; the bounty is gone from both boards.
- [ ] A player with 5 open bounties placed on A cannot place a sixth on B.
- [ ] A coin bounty claimed on A: the coins are in the hunter's Collect box on B too.
- [ ] Stop MySQL for a minute, kill a target with a bounty on them, start MySQL again: within a minute the hunter is paid.

## Bounty Board, part 4: staff, api and protocol (2026-11-18, 1.19.0)

- [ ] A 1.18.0 client cannot join a server of this version (protocol 15), and the reverse.
- [ ] Log in with a few bounties up (once the screens exist): no error in the client log; the summary arrives (the poster screens and the Score Screen board show it, from parts 6 and 9).
- [ ] Through the staff web panel (BSP-Server Utilities, once it calls `BspBounties`): add a staff bounty, extend it, blank its notes, remove one with and one without a refund; the players named read a chat line each.

## Bounty Board, part 5: the block (2026-11-18, 1.19.0)

- [ ] Craft it: top row 3 dark oak slabs; middle glass pane, Basic Control Circuit, glass pane; bottom dark oak log, gold ingot, dark oak log. JEI shows the recipe.
- [ ] Place it facing each way: it stands two wide and two high, the front toward you; with a block in the way of a part it does not place.
- [ ] Look at it: posts, roof, WANTED sign board, four dark screens in brass, shelf with three key plaques, lantern on the right as you face it (lit). Nothing draws twice, nothing flickers, no missing-texture purple.
- [ ] Walk up to it: you can stand in front of the shelf; the outline hugs the board, not the full 2 x 2 cubes.
- [ ] Break any part in survival with an axe: all four parts go, one Bounty Board drops. In creative: nothing drops.
- [ ] Blow it up with TNT: one Bounty Board drops.
- [ ] In a Region Guard claim, a player without build rights cannot break it.
- [ ] Right-clicking it does nothing yet (the screens come in parts 7 and 8).

## Bounty Board, part 6: the posters (2026-11-19, 1.19.0)

Needs bounties to show (place them through the screens from part 8, or the staff api).
- [ ] With no bounties: the four screens say NO BOUNTY with a dim line drifting down; WANTED on the sign, BOARD / PLACE / HUNTS on the shelf, readable, lit like the wood around them (dark at night with no light near).
- [ ] With one to four bounties: a poster each, biggest first, top left first as you face the board. Each shows the target's face in their own skin (an offline target may show Steve or Alex for a moment), WANTED, the name, the reward, a bar and "... left", and "by" the placer ("by Server" for a staff bounty).
- [ ] A coin bounty's reward reads "3 Diamond" in the Diamond colour.
- [ ] A bounty with a running bonus has a red BONUS tag top right; it goes when the bonus window ends.
- [ ] A bounty in its last day has a red bar.
- [ ] With more than four: the screens turn to the next four every six seconds.
- [ ] The lantern flickers gently; the screens stay bright at night.
- [ ] Turn the board each way: the posters, sign and keys read from the front every time.
- [ ] Look closely from the side: no poster text floats in front of the brass bezels or sinks behind the dark recess.

## Bounty Board, part 7: browsing and accepting (2026-11-19, 1.19.0)

- [ ] Right-click the board: the screen opens on WANTED. The shelf's PLACE key opens PLACE A BOUNTY; HUNTS opens MY HUNTS.
- [ ] Posters six at a time, three across; ◀ ▶ and the mouse wheel turn pages; the search box filters names; REWARD / ENDING / NEWEST re-sort.
- [ ] A poster you accepted says HUNTING, one you placed says YOURS; BONUS shows while a bonus runs.
- [ ] Click a poster: its page with the big poster, Reward, Bonus (or "window over"), Ends in, Hunters, Placed, the notes box closed ("Accept this bounty to read the notes.").
- [ ] ACCEPT THIS BOUNTY: "Done.", the poster says HUNTING, the notes show. ABANDON undoes it.
- [ ] On a bounty on yourself, your own, a teammate's or an ally's, the key is grey and says why.
- [ ] Your own bounty with no hunters: CANCEL MY BOUNTY gives the reward and bonus back; with a hunter: the key is grey.
- [ ] Walk away (over 8 blocks) and click ACCEPT: "Stand at the Bounty Board to do that."
- [ ] With coins from a claimed bounty in your Collect box: opening the board shows YOUR COLLECT BOX first with the items (hover for names); CLAIM ALL puts them in your inventory; LATER closes the card until next time; a full inventory leaves the rest in the box.
- [ ] GUI scale 4 / a small window: the screen shrinks to fit.

## Bounty Board, part 8: placing a bounty (2026-11-19, 1.19.0)

- [ ] PLACE A BOUNTY: 1 WHO lists players (online first, green dot); typing filters after a moment; staff, protected new players and you are grey with the reason.
- [ ] Pick a player, type a reward under the minimum: the line under the summary says why and PLACE BOUNTY is grey.
- [ ] COINS: the five tier chips; pick Diamond, type 3: the summary shows 3 Diamond coins and the fee in Copper worth.
- [ ] Quick keys fill Ends in; a typed 31 days (over the limit) is refused; a bonus needs "if within" shorter than the bounty.
- [ ] Notes: type a few lines (the box scrolls); it stops at the limit.
- [ ] PLACE BOUNTY: the screen turns to MY BOUNTIES with the new poster; your bank (or coins) went down by the total shown; the target gets a chat line.

## Bounty Board, part 9: Most Wanted on Score Screens (2026-11-19, 1.19.0)

- [ ] A Score Screen's settings list a Bounties board ("Most Wanted"); picking it sets the Ledger look.
- [ ] Ledger: one row per target with their head (their skin), the name (×2 with two bounties), the total, a grey note "… left · N hunting", BONUS first while a bonus runs.
- [ ] Tiles: a tile per target with the head and the total large.
- [ ] Most Wanted look (the fourth chip): the biggest target as a large card on the left, the rest as rows on the right; with one target, the card alone in the middle. Try it on the Market board too.
- [ ] In the rotation, the Bounties board takes its turn like the others.

## Bounty Board, part 10: the admin BOUNTIES tab (2026-11-19, 1.19.0)

- [ ] The admin panel shows eight tabs; the heading is a violet diamond (VIEW in gold for a moderator); every label is readable.
- [ ] BOUNTIES: the list with face, name, reward and time left (red under a day); ENDING shows only those ending within a day; HISTORY the closed ones with how they ended.
- [ ] Pick one: placed by, hunters, fee, notes; BLANK empties the notes (the hunters see none after).
- [ ] +1 H / +1 D / +7 D: the end moves; at 30 days from now the keys stop it there.
- [ ] REMOVE + REFUND (click twice): the placer has the reward and bonus back and a chat line; REMOVE, NO REFUND: nothing back.
- [ ] ADD: type a player's name, a reward and days: a staff bounty appears ("by Server" on its poster); an unknown name says so.
- [ ] As a moderator without `bsp_core.admin.bounty`: everything shows, the keys are grey, the VIEW ONLY line explains why.

## Bounty Board, part 11: guide and info pages (2026-11-19, 1.19.0)

- [ ] The guide book's coin category has The Bounty Board (with the recipe), Placing a Bounty and Hunting a Bounty; every page's text fits without shrinking.
- [ ] JEI / EMI: the Bounty Board has its recipe and an info page.

## Bounty Board, audit fixes (2026-11-19, 1.19.0)

- [ ] A coin bounty needs that many coins of its own tier (3 Diamond needs 3 Diamond coins); the fee can come from any coins.
- [ ] Place a coin bounty with team-stamped coins, cancel it: the coins in the Collect box carry the same team stamp (tooltip).
- [ ] On a claim edge: a board whose wing would stand in someone else's claim does not place; breaking a part outside the claim does not take the board while its other parts are inside.
- [ ] The bounty page's notes box and the admin tab's notes box sit under their lines at GUI scale 2, 3 and 4 (no dark block over the text).
- [ ] From 20 to 40 blocks away the posters, WANTED and the key names do not flicker.
- [ ] The Most Wanted board's heads show the players' skins.


## Other mods' player data is kept (Waystones) (2026-11-19, 1.19.1)

On a test server with Waystones, BSP-Core and BSP-InventorySync installed; a player has discovered 2 or 3 waystones. After each step, open the player's Waystones list and read `playerdata/<uuid>.dat` with an NBT viewer: `ForgeData.PlayerPersisted.BalmData.WaystonesData.Waystones` holds the same ids, and the `bsp_core:*` keys are right. Run the steps once with BSP-InventorySync and once without it, to tell its restore apart from BSP-Core.

- [ ] Log out and back in.
- [ ] Die and respawn.
- [ ] Change dimension (Nether and back).
- [ ] Leave the End through the exit portal.
- [ ] Switch servers through Velocity and back.
- [ ] Everything BSP-Core does at login: a first-join totem grant (a fresh player on the hub), a kit owed, a season change, items owed, a coin-epoch strip.
- [ ] A player whose file has no `PlayerPersisted` yet: after joining it holds only `bsp_core:*` keys (plus whatever other mods add), and the totem grant, season and last spot work.
- [ ] With the server's `logs/debug.log` open: each BSP-Core write shows a line "BSP-Core persistent data of <name>: wrote <keys> in PlayerPersisted (N other mods' keys kept: [...])", and BalmData stays in that list.
- [ ] Recall: a recall used before the update still waits out its cooldown after it; Siege the same.

## Staff apis for the web panel, SU-BC3 (2026-11-19, 1.19.2)

On a test server with BSP-Server Utilities' staff web panel (mod 0.14.0 / panel 0.4.0 or later, built against these calls), and once on a network with MySQL.

- [ ] Set `bounty.minPieces` to 2,500 and `bounty.maxDays` to 45 in `bsp_core-server.toml` (no restart): `BspBounties.rules` gives the new numbers, and a staff bounty of 2,500 pieces for 45 days is taken (2,499 or 45 days and a minute is refused). Put them back.
- [ ] Search for players on the panel's + ADD form: a staff member and a player under new-player protection come back with their refusal (`staff`, `protected`); others with none.
- [ ] Refund a bank row of an online player and of an offline one: the panel says ok, the player sees the line (now or at their next login). In the server log, no WARN "could not tell".
- [ ] Extend a fresh 2-day bounty by 1 hour: the server log reads "by 1 h 0 m, to end <date> (in 2 d 0 h 5x m)"; the placer's chat line reads "2 d 1 h".

## Bounty extensions on a network (2026-11-19, 1.19.2)

On two servers sharing MySQL, with one open bounty.

- [ ] Extend the bounty by 1 day from server A's admin panel, then at once (within a minute) by 1 hour from server B's. The bounty ends 1 day and 1 hour later than before, on both servers' boards and in the `bounties` table (`ends_ms`).
- [ ] Extend it from server B to the longest (30 days from now), then from server A by an hour before A's board shows the change: A answers "max", and the end stays at the cap.
- [ ] Place a bounty on server A and extend it from server B's panel within a few seconds: it is extended (not "gone").

## Compass Tuner (2026-11-20, 1.20.0)

The rules (prices, who may buy and mine, the drop, the limit, materials, the clock, FE, plasma, stopping, finishing, pipes, the handover, the screen's keys, saving) are covered by `CompassTunerGameTests` (batch `compass_range`). By hand, in a client:

- [ ] Network protocol 16: a client with the 1.19.x jar (protocol 15) is refused by a server with this build, with the usual mismatch message; a client with this build joins.

The block
- [ ] Craft it: iron ingots, a lapis block, a quartz block, a redstone block and a plain compass. It faces you when placed; the recessed front panel holds the screen, the TUNE plate and the red key.
- [ ] The brass and copper rings turn slowly round the pin; nothing pokes through the deck or the corner posts at any angle. The hoppers show lapis, quartz and redstone below their lips; the FE socket is at the back.
- [ ] Put a compass in: it lies on the pin inside the rings, needle swinging. TUNE: the rings turn faster, the needle spins and the screen counts down (H:MM:SS) with a strip filling under it.
- [ ] Plasma through a Plasma Injector against the tuner: the glass bulb on the back-right post fills with breathing plasma; cut the cable and it empties within a few seconds.
- [ ] Lit from the front at night (a torch in front): the front panel and rings are lit, not black. Placed facing each of the four ways, the screen and TUNE label are on the front and read the right way round.
- [ ] A second player (not on your team): right-click says whose it is and opens nothing; mining does nothing at all. A teammate opens and mines it.
- [ ] Mine it with levels bought, once with a pickaxe and once by hand: it drops both times, the item's tooltip lists the levels, and placed again they are back. Try to place a second tuner: refused with a message.
- [ ] A Wither fight next to a tuner, and a Create drill (or another mod's block breaker) pointed at one: the tuner stays.

The screen
- [ ] The dial: ticks round the rim, the compass well in the middle, the material wells at 8, 4 and 6 o'clock with a dim picture of lapis, quartz and redstone and "x16" under or beside each (red when short). Hover an empty well: "A tune takes 16 Lapis Lazuli".
- [ ] Under the dial: "Taken when a tune finishes", the REACH heading and the box with the next level dotted gold, "Dotted gold: the next level" under it, then the inventory with nothing overlapping.
- [ ] Right column: "TUNES INTO A COMPASS" over Across, Up or down and Cooldown, a gap, "THIS TUNER" over Tune speed. Each card: name, value, pips, a + key and the price in the coin's colour (red when short, "Free" in creative, "TOP LEVEL" at the top). Hover a +: "Next level: …".
- [ ] FE and PL bars fill as power and plasma arrive; the plasma factor reads x1.0 without, up to x3.0.
- [ ] TUNE is grey with the reason under it until a compass, the materials and FE are in ("Put a compass in.", "Add the materials.", "Needs FE.", "Already at these levels."), then lit. Pressed: the status reads TUNING, the rim fills with a gold hand, "x left" and "ready about HH:MM" (your clock) in the dial, and the key reads TUNING with "Take it out to stop." under it.
- [ ] Take the compass out mid-tune: the tune is gone, the materials stay. Take the lapis out instead and wait: at the end it reads "Waiting for materials" and NEEDS MATERIALS; put it back and it finishes.
- [ ] No FE mid-tune: the rim turns grey, "Paused · no FE" in red, status NO FE; the block's screen reads NO FE in red.
- [ ] Leave the area for a while (unload the chunk) and come back: the countdown has moved on by the time away.
- [ ] A compass upgraded on its own screen in an older version, put in: the gold banner "Handed over: Across …" shows over the inventory, the status reads HANDED OVER, and the cards jump to the higher levels. Take it out and put it in again: no banner, nothing changes.
- [ ] At GUI scale 3 and 4 on a small window the whole screen fits (it scales down).
- [ ] Hoppers: a hopper above feeds lapis, quartz and redstone into their own slots; a hopper below takes nothing out; a compass in the hopper stays there.
- [ ] Guide book: "The Compass Tuner" entry (spotlight, Tuning, Speed, What a tune gives, the recipe) and the Totem Compass entry's Reach page point to each other. JEI/EMI: the tuner's information page.

## Anchor through tanks, and batteries without Anchor (2026-11-21, 1.20.1)

The rules (a tank keeps the Anchor totem while its plasma carries Anchor, saved, kept through a break and rebuild, not taken over by a stranger's feed, gone with the plasma; a projector fed from a tank listed under that totem; a battery never carrying Anchor) are covered by `TankPoolGameTests` (batch `chamber`) and `TankExtractorGameTests` (batch `tank_extractor`). By hand, in a client:

- [ ] Network protocol 17: a client with the 1.20.0 jar (protocol 16) is refused by a server with this build; a client with this build joins.
- [ ] Totem with Anchor 2 or 3, its interface cabled into a Plasma Tank, a Tank Port cabled on to a Projector Base and Projector. Receive Anchor on the projector: the CHUNKS tab shows the totem's allowance (for example "CHUNKS 2 / 3"), the projector's own chunk is in, and other chunks can be picked. The totem's own CHUNKS tab counts them in violet.
- [ ] The same through a Plasma Accelerator link with a tank on either side (a tank before the Accelerator Intake, or after the Decelerator Port), with the projector in another world: the projector holds chunks under the totem.
- [ ] A tank filled before this build: the projector's CHUNKS tab says in red that the Anchor arrived without its totem. Feed the tank from the totem again: within a few seconds the projector holds chunks.
- [ ] Break one block of the tank and put it back: the projector keeps (or regains within a few seconds) its chunks.
- [ ] Let the tank run dry of Anchor plasma: the projector stops holding chunks.
- [ ] A Tank Extractor on the totem pool, placed by the player who fed the tank, feeding a projector: it holds chunks under the totem. The same extractor placed by a player who never fed the tank: the projector says the Anchor arrived without its totem.
- [ ] Projector offered Anchor but not receiving it: the CHUNKS tab says to receive Anchor on the POWERS tab.
- [ ] The CHUNKS tab's text stays inside the panel at the default GUI scale and at scale 3; the "From the totem's allowance" line is under the wrapped hint, not over it.
- [ ] Battery Charger with a tier IV battery on a run from a totem with Anchor: the screen lists no Anchor row for the battery; a Power Cell lists its Carried powers as before.
- [ ] A battery stamped with Anchor on 1.20.0: its tooltip no longer lists Anchor, it has that power slot free, and on an extractor it gives the projector no Anchor.

## Anchor and who may run the projector (2026-11-21, 1.20.2)

The rules (an Anchor carries its totem's owner and editors; a projector holds chunks only while all its editors, and who chose Anchor there, are among them, the loaded totem still counts them, and the totem has not changed hands; an Anchor saved without them waits for fresh plasma; the Projector Base, Interface group and Accelerator pass on the Anchor that covers everyone feeding; Accelerator and Decelerator drop it with their Anchor plasma; a Ward-only friend's feed leaving a tank's team and Anchor alone) are covered by `BspGameTests` (default batch) and `TankPoolGameTests` (batch `chamber`). By hand, in a client:

- [ ] Network protocol 18: a client with the 1.20.1 jar (protocol 17) is refused by a server with this build; a client with this build joins.
- [ ] A totem with Anchor 2, its interface cabled to a Projector Base and Projector. Receive Anchor: the projector holds chunks as before. A teammate's totem added to the same interface group: it still holds chunks.
- [ ] A second player, not on the team and with no Upgrades on the first totem, joins their totem's plasma to the same run. Within a few seconds the projector stops holding chunks and its CHUNKS tab says in red that someone who may change the projector cannot upgrade the Anchor's totem. Its other powers keep working. Take their plasma off the run: within a few seconds it holds chunks again.
- [ ] The same with the second player's run into the same Accelerator Intake, with the projector beyond the link: no chunks while both feed, chunks again a second or two after their run stops.
- [ ] Give the second player Upgrades on the first totem: the shared run holds chunks.
- [ ] A friend with only Ward on your totem feeds your Plasma Tank from their own totem: your projectors on that tank keep holding chunks, and the tank's team stays yours.
- [ ] Take a friend's Upgrades away (or remove them from the team) while their run feeds the shared projector: within a few seconds it stops holding chunks.
- [ ] A projector whose run changes to another player's totem keeps its other powers, but holds no chunks under that totem until that totem's owner or team chooses Anchor there.
- [ ] A world saved with 1.20.1 and a projector holding chunks through a link or a tank: after the update the CHUNKS tab says the Anchor must come fresh from its totem, then within a few seconds of the totem feeding again it holds chunks.
- [ ] A world saved with 1.20.1 and a projector holding chunks straight from an interface: after the update it holds chunks again within a few seconds, without choosing Anchor again.
- [ ] Two teammates' totems feed one Plasma Tank, one of them with an Upgrades friend the other does not have: the tank's projectors give the same CHUNKS reason every time the screen is opened, also after a restart.
- [ ] Restart the server with a projector holding chunks from a Projector Base fed by two of the owner's totems: its picked chunks are still picked afterwards.
- [ ] The CHUNKS tab's new red lines stay inside the panel at the default GUI scale and at scale 3.

## Cloak fade with and without shaders (2026-11-21, 1.21.0)
Set up as in "Cloaking: generated land and hidden players": a totem with Cloaking and a base around it, viewed by an outsider (or an operator after `/bsp cloak see off`). Walk into the aura and back out for each line.
- [ ] Shaders off: walking in, the real blocks fade in over the fake land from clear to solid over `effects.cloakFadeSeconds`, then the real blocks take over without a jump in brightness. Block sides are shaded about as the real blocks are (tops brightest), and the shading does not change as you turn the camera. Walking out, the base fades out over the fake land.
- [ ] The same with each shader pack in turn: BSL, Complementary Reimagined, Bliss, MakeUp, Sildur's. The blocks are never black or dark at the start; they start clear and turn solid. Note any pack where they look too bright, unlit or a different colour while fading, or flicker.
- [ ] With a shader pack, glass, torches and leaves in the base fade in too, and the players inside fade with the blocks.
- [ ] In the Nether, with shaders off: a cloaked base there fades in with even shading, and its fog matches the land around it; turning your head does not change how fogged the fading blocks are. The same underwater (a base by a lake) and with Blindness (`/effect give @s blindness 30`).
- [ ] Switch shaders on (or off) in the middle of a fade-in: the fade carries on in the right look, with no garbled or flickering blocks.
- [ ] After a fade, with shaders off, mobs, dropped items and players nearby are lit as usual (the fade leaves the world's lighting as it found it).

## X-ray with and without shaders (2026-11-21, 1.21.0)
Hold a Wave Emitter with X-ray stamped (or `/bsp totem buff xray 3` on a held totem) and press X underground.
- [ ] Shaders off: X-ray looks exactly as before: faint glass rock, fainter the further, the furthest band still just visible; ores bright; gold and red marks.
- [ ] The same with each shader pack in turn: BSL, Complementary Reimagined, Bliss, MakeUp, Sildur's. The rock is see-through faint glass, never solid or black. The furthest rock is a little stronger than with shaders off. Ores still show bright through it. Note any pack where the rock is unlit, too bright, flickers or is missing.
- [ ] With each shader pack, near a chest, a machine and a spawner: the gold and red marks show through the walls, full bright even in a dark cave, never solid. A gold mark is faint enough that you can still tell which machine is under it; it is a little stronger than with shaders off. Note any pack where a mark is missing, solid, dark or drawn in front of nearer blocks oddly.
- [ ] Switch shaders on (or off) while X-ray runs: for under half a second the rock is not drawn, then it is back in the right look. No crash, no leftover ghosts once X-ray ends.
- [ ] With shaders off after X-ray, mobs, dropped items and players nearby are lit as usual.
- [ ] With `xrayStrength` set to 0 for the carried level, X-ray shows no rock and no marks, with shaders on or off.

## Totem looks, part 1: the look a totem keeps (2026-11-21, 1.21.0)
Server-side checks. Use an operator.
- [ ] After a start, the server config has a `[looks]` section with `exclusiveHats = []` and the hat ids in its comment.
- [ ] Hold a Shatter Totem and run `/bsp looks show`: it says the held totem is plain. Look at a placed totem with empty hands: it says the same for the placed one. Look at nothing: it asks you to hold or look at a totem.
- [ ] `/bsp looks clear` on a plain totem says it is plain and logs nothing.
- [ ] A moderator who is not an operator can run `/bsp looks show`; a player who is neither cannot see the command.
- [ ] Place, pick up and place a totem again, and restart the server: nothing about the totem changes (no errors in the log about a look).

## Totem looks, part 2: what each owner has (2026-11-21, 1.21.0)
Needs LuckPerms; use two test players, A and B. Use `/bsp looks show <player>` to read the record.
- [ ] `lp user A permission set bsp_core.looks true`, then A logs in: `/bsp looks show A` says dressing yes and lists every hat. The server log says nothing for a first record.
- [ ] B logs in with no permissions: `/bsp looks show B` says B has never had dressing or a hat.
- [ ] `lp user B permission set bsp_core.looks.hat.beanie true` while B is online: within five minutes (or at B's next login) `/bsp looks show B` lists beanie as bought and as the hat on undressed totems. Then add `bsp_core.looks.hat.halo`: halo becomes the hat on undressed totems.
- [ ] `lp user A permission unset bsp_core.looks` while A is online: within five minutes the log says A no longer has totem dressing, and `/bsp looks show A` says dressing no. Set it again: dressing yes again.
- [ ] Network: with two servers on the database and Redis, change B's hats on one server; `/bsp looks show B` on the other server shows the change within a few seconds of the first server's check.
- [ ] `/bsp looks clear A`: the reply counts the looks taken off here; the log names who cleared whom. On the other server, `/bsp looks show A` shows no saved looks.
- [ ] Restart a server: the records are still there.

## Totem looks, part 3: block state and sync (2026-11-21, 1.21.0)
Players need the new client (protocol 19).
- [ ] A plain totem looks exactly as before in every state: owned (gold), unclaimed (turquoise), being stolen (pulsing red). F3 on it shows `looks: false`.
- [ ] Join with an older client: the server refuses it for a mod version mismatch.
- [ ] Restart the server with a placed totem: no errors in the log about the totem's model or block state.

## Totem looks, part 4: the body drawn (2026-11-21, 1.21.0)
Dress a totem from the LOOKS tab (part 7a) as an owner holding `bsp_core.looks`. Check each with shaders off, then with each shader pack (BSL, Complementary Reimagined, Bliss, MakeUp, Sildur's).
- [ ] A dressed totem in one colour: the body and head stand exactly where a plain totem's do (bowed head, kneeling, hands round the orb), with no gaps, no doubled faces and no flicker against the plinth or the orb. Turn the totem to all four facings: the body turns with the plinth and orb.
- [ ] The colour is mottled like the gold totem and fades into the stone toward the knees; the creeper face and the chest crack show.
- [ ] A gradient top to base runs from the top of the head to the knees; side to side runs across the arms.
- [ ] A painted look shows its pixels on the right faces (paint the head's front a different colour and check it is the face side).
- [ ] Lighting: the body darkens at night and in a dark room like a mob, and is never black in daylight. Under a shader pack it is lit and shadowed like a mob, not full bright, not black.
- [ ] Being stolen: the body pulses red about once a second, at the same pace as a plain totem being stolen next to it. The thin band round the plinth's top is gold while owned and pulses red while stolen, and stays clear of the lamp studs.
- [ ] Many dressed totems in view (20 or more): no drop in frame rate compared with plain totems.
- [ ] The owner's VIP lapses (`lp user <name> permission unset bsp_core.looks`, then wait up to five minutes): the totem goes back to the plain gold model without a missing body.

## Totem looks, part 5: the owner's own head (2026-11-21, 1.21.0)
Pick MY HEAD on the LOOKS tab. Use an owner whose skin has a clear face, a hat layer (glasses, a hood or a helmet) and a different back.
- [ ] The owner's face is on the totem's front (where the creeper face was), not on a side or the back, and is not mirrored (a side parting or a badge on one side is on the same side as on the player).
- [ ] The back of the head shows the skin's back; the left and right sides are the skin's sides; the top shows the hair the right way round (the fringe toward the face). Note what the underside shows (it is barely visible under the bow).
- [ ] The hat layer sits half a pixel out all round, bowed with the head, with see-through parts see-through.
- [ ] The owner logged out: after relogging the viewer (new session), the head still shows the owner's skin within a few seconds. Until it arrives the totem shows its own face, never a blank or black head.
- [ ] A player with the default skin (no custom skin) shows a default skin head.
- [ ] With each shader pack: the head is lit like the body, not full bright and not black.
- [ ] Being stolen: the head pulses red with the body.

## Totem looks, part 6: hats (2026-11-21, 1.21.0)
Pick hats on the LOOKS tab; a bought hat (`lp user <name> permission set bsp_core.looks.hat.beanie true`, then relog) shows on a plain totem without it. Check with shaders off, then with each shader pack.
- [ ] Each of the 13 hats sits on the head without floating or sinking, bowed forward with the head, the front of each hat (peaks, badges, the top hat's buckle) toward the totem's face. Turn the totem to all four facings: the hat turns with it.
- [ ] The beer cap's straws run from the cans to the front of the face; the Viking and devil horns curve up and out; the party hat leans to one side; the top hat leans a little.
- [ ] The halo floats above the head, bobs slowly and glows (full bright at night); the wizard hat's stars and moon glow; the propeller spins.
- [ ] Hats are lit by the world (darker at night, in caves), and no face of a hat is black while lit (an inside-out face would show as dark).
- [ ] In the body's colours: a violet body gives a violet beanie with darker violet ribbing and pale violet stripes; a painted body uses its most used colour; metal, cans, horns and glowing parts keep their colours.
- [ ] A plain totem whose owner bought a hat wears it; the owner's VIP lapsing keeps the bought hat on.
- [ ] Shader packs: glowing parts never show through blocks in front of them; hats never flicker against the head.
- [ ] Twenty hatted totems in view: no drop in frame rate compared with plain totems.

## Totem looks, part 7a: the LOOKS tab (2026-11-21, 1.21.0)
Players need the new client. Use an owner with `bsp_core.looks` (VIP) and one without. This is also the way in for the checks in parts 4 to 6.
- [ ] The LOOKS tab shows for the totem's owner only (not for teammates, friends or other players), between the other tabs and TEAM. With six tabs (an operator who owns a totem with Anchor) the header still fits and the title gives way.
- [ ] VIP: the preview turns slowly; dragging it turns it, and letting go carries on from there without a jump; < and > turn it by 45 degrees; SEE STEAL makes it pulse red.
- [ ] SOLID: clicking and dragging on the colour square and the hue strip change the preview at once; a quick colour sets it; the hex shows the colour.
- [ ] GRADIENT: three stops under the bar; clicking a stop picks the colour being edited (the label says top, middle or base); 2 STOPS / 3 STOPS and TOP TO BASE / SIDE TO SIDE change the preview.
- [ ] MY HEAD shows the owner's skin head in the preview. The hat grid shows all 13 hats as small turning-free pictures; the chosen one is outlined; OWN COLOURS / BODY COLOURS repaints it.
- [ ] SAVE puts the look on the totem (it shows in the world at once, for other players too); for 10 seconds SAVE shows WAIT and a second save is refused with a message. RESET makes the totem plain gold.
- [ ] SAVED LOOKS: + keeps the current look (up to five; a sixth is refused); clicking one loads it into the tab; shift-click drops it; on another of the owner's totems the same saved looks are there.
- [ ] Without VIP: the tab says looks come with the VIP rank; the hat grid shows the owner's bought hats lit and the rest dimmed with a lock; clicking a bought hat (or the crossed NO HAT cell) changes the hat on all the owner's undressed totems.
- [ ] Every label fits its key at GUI scale 2, 3 and 4; nothing runs past the panel's right edge.
- [ ] The preview and hat pictures look right with a shader pack on (the GUI is not drawn by shaders, but check nothing turns black).

## Totem looks, part 7b: the paint bench (2026-11-21, 1.21.0)
A VIP owner on the LOOKS tab.
- [ ] PAINT opens the bench starting from the body as it was: the same colours, the creeper face and the chest crack.
- [ ] Each part key (HEAD, BODY, L KNEE, R KNEE, L ARM, R ARM, L HAND, R HAND) shows that part unfolded: top and underside on the first row, then right side, front, left side and back. Hovering a pixel names its face, column and row; with the mirror on, its twin is outlined too.
- [ ] PEN paints a pixel and, dragged, a line; with the mirror on the left arm's front paints the right arm's too, and one eye paints the other. FILL fills the joined pixels of one colour on one face only. PICK takes a pixel's colour slot. UNDO steps back through 40 changes.
- [ ] Clicking a colour slot and dragging on the colour square or hue strip changes that slot everywhere it is used, in the unfolded part and the preview at once.
- [ ] Paint the head's front: it shows on the totem's face (not a side or the back), the right way round. Paint the left arm's outside: it shows on the totem's left arm.
- [ ] START FROM BODY repaints from the tab's colour or gradient; BLANK fills everything with the chosen slot; both can be undone.
- [ ] SAVE puts the painting on the totem: other players see it; the server log names the player and says it was painted. BACK keeps the painting on the tab (PAINT is lit, with a line saying how many colours it uses); SOLID or GRADIENT leaves it.
- [ ] Save a painting in SAVED LOOKS and load it on another totem: the painting comes back whole.
- [ ] `/bsp looks clear <player>` takes a painting off and empties the saved looks.
- [ ] Every label fits at GUI scale 2, 3 and 4.

## Score Leader glow (2026-11-21, 1.21.0)
Use `/bsp score set` (or real totems) to make one player the leader. Check with shaders off, then with each shader pack.
- [ ] The leader's totems wear a thin gold glow round the body and head, slowly brighter and fainter, and gold sparks drift up from the plinth about four a second, fading out about two blocks up. A dressed totem and a hat keep their own look under the glow.
- [ ] Other players' totems do not glow. Make a second player equal on points: within a few seconds of the board updating nobody glows. Give one of them a point more: that one glows.
- [ ] Walk away: past 32 blocks the glow and sparks stop; come back and they return. A wall between you and the totem hides the glow; sparks stay behind blocks too.
- [ ] A cloaked leader's base: from outside the cloak, no glow or sparks show.
- [ ] `config/bsp_core-client.toml` `[looks] leaderSparks = false`: no sparks, the glow stays. Minecraft's Video Settings, Particles: Decreased gives fewer, Minimal gives none.
- [ ] Ten of the leader's totems in view: no more than about 40 sparks in the air at once, and no drop in frame rate.
- [ ] Shader packs: the glow is see-through light, never solid, never black; sparks show and are not doubled.

## Decoy Totems with looks (2026-11-21, 1.21.0)
An owner with a dressed totem and a working decoy a few blocks away; a second player looks at both.
- [ ] The second player sees the decoy with the same look and hat as the owner's totem beside it (a painted look, MY HEAD and a hat in the body's colours included), turned the decoy's way.
- [ ] Change the real totem's look (or take it off): within about two seconds the decoy changes the same way.
- [ ] The owner's VIP lapses: the real totem and the decoy both turn plain gold at the same time, keeping a bought hat.
- [ ] Make the owner the Score Leader: the decoy glows and gives off sparks like the real totem.
- [ ] The owner still sees the hollow idol with its faint ghost.
- [ ] A decoy with none of its owner's totems within about 60 blocks is a plain owned totem.
- [ ] A decoy without power, or broken, shows the bare idol to everyone, with no look, hat or glow.
- [ ] Looking up at a hatted decoy from right below it, the hat does not vanish at the edge of the screen.

## Totem looks: checks from the audit (2026-11-22, 1.21.0)
- [ ] A dressed totem with MY HEAD: the body keeps its own colours (not stripes of the skin) with shaders off and on, and in the LOOKS tab's preview.
- [ ] RESET: the preview turns plain gold at once and stays plain; SAVE then keeps it plain. SAVE never flickers back to the old look.
- [ ] Paint, press BACK, pick SOLID, then PAINT again: the painting is still there.
- [ ] A dressed decoy has the same gold band round its base as the dressed totem beside it.
- [ ] The underside of a MY HEAD head (look from below with F5) matches the skin's chin the right way round.
- [ ] Hats you do not own are dimmed with a lock over their picture in the hat grid.
- [ ] With the LOOKS tab open (and on the bench), the frame rate stays close to the upgrade tree's.
- [ ] On a network: `/bsp looks clear <player>` on one server takes the looks off that player's loaded totems on the other servers within a few seconds, and their saved looks do not come back.


## Totem looks: a new totem's hat (2026-11-22, 1.22.0)
Covered by GameTest `a_placed_totem_of_a_vip_wears_no_hat` (a VIP whose permissions say yes to every hat places a totem: no hat; a chef's-hat buyer without VIP: the chef's hat) and the updated `the_block_state_follows_what_the_totem_shows`. Needs LuckPerms.
- [ ] As an operator with LuckPerms `*` (or a player with `bsp_core.looks.*`), place a new totem: it has no hat, and the LOOKS tab's hat grid has NO HAT picked. `/bsp looks show <you>` says "hat on undressed totems none".
- [ ] Put a look with a hat on, then RESET: the totem is plain with no hat.
- [ ] A player with only `bsp_core.looks.hat.chef` places a totem: it wears the chef's hat.
- [ ] Give a player `bsp_core.looks` and `bsp_core.looks.hat.beanie`; their plain totem has no hat. Unset `bsp_core.looks`: within five minutes (or at their next login) the plain totem wears the beanie, and `/bsp looks show <player>` says "hat on undressed totems beanie".


## VIPs board, part 1: the VIP list (2026-11-22, 1.21.2)
Covered by GameTests `vip_groups_include_the_groups_that_inherit_them` and `the_vip_list_follows_luckperms` (LuckPerms replaced by a test hook). Needs LuckPerms; on the network, LuckPerms with shared storage.
- [ ] With LuckPerms, give two players the group `vip` (one of them offline): `/bsp vips` lists both by name, in alphabetical order, and names the groups (`vip`).
- [ ] `lp creategroup mvp`, `lp group mvp parent add vip`, put a third player in `mvp` only: after `/bsp vips refresh` they are listed too.
- [ ] Remove a player from `vip` and run `/bsp vips refresh`: they are gone. Without the command they are gone within five minutes.
- [ ] Add a player to `vip` while they are offline, then have them log in: `/bsp vips` lists them within a minute of the login.
- [ ] Give a player `vip` with an expiry (`lp user <name> parent addtemp vip 1m`): after it runs out and a refresh, they are gone.
- [ ] On a network: `/bsp vips` on two servers lists the same players.
- [ ] On a Mohist server with the LuckPerms Bukkit plugin: `/bsp vips` lists the same players as on a Forge server.
- [ ] A player who is neither an operator nor a moderator cannot run `/bsp vips`.
- [ ] Set `[vipBoard] groups = []`: `/bsp vips` says "No VIPs found in the LuckPerms groups: (none set)".

## VIPs board, part 2: the list on players' games (2026-11-22, 1.21.2)
Covered by GameTests `the_vip_list_reaches_clients_whole` and `the_vips_board_joins_only_rotations_that_tick_it`. Network protocol 21: the server and every player need this version. The board's own look (banner, sliding heads, SUPPORT key) is part 4; for now it is a plain list.
- [ ] In a Score Screen's settings, SHOW on one board: OUR VIPS is among the boards. Picked, the screen lists the VIPs with their heads, sorted by name.
- [ ] A screen on ROTATE whose pages were never changed does not show OUR VIPS. Tick it in the rotation row: it comes round with the others.
- [ ] Add a player to `vip` and run `/bsp vips refresh`: the screen shows them within a second, without anyone logging out.
- [ ] Log in to a server: the board is filled at once (not empty until the next five-minute refresh).
- [ ] Leave the server and join a single-player world: a Score Screen there shows no VIPs from the server.
- [ ] A 1.21.1 client cannot join a server with this version (protocol mismatch message).

## VIPs board, part 3: the screen's texts (2026-11-22, 1.21.2)
Covered by GameTests `only_web_addresses_may_be_the_support_link` and `a_score_screen_keeps_its_vip_texts`. The rows to type the texts come in part 6 and the drawing in part 4, so for now check only that nothing is lost.
- [ ] Change any Score Screen setting (font, heading, board): the screen works as before, and nothing about it is lost after a server restart.
- [ ] Break and place a Score Screen, then reopen its settings: they open with the defaults and nothing errors in the log.
- [ ] A Score Screen placed before this version loads with no VIP texts and no errors.

## VIPs board, parts 4 to 6: the look, the key and the settings (2026-11-22, 1.21.2)
Covered in part by GameTest `a_click_on_a_screen_finds_its_canvas_point` (where a click lands on the screen, every facing). The drawing and the prompt have not been seen in a client.
- [ ] A 4 by 3 screen on OUR VIPS with a few VIPs: a purple banner with gold edges across the top reading OUR VIPS; the heads in gold frames with names under them, centred and still.
- [ ] With more VIPs than fit across: two rows (on a 3-high screen) slide left slowly, the lower row half a head behind; heads are cut cleanly at the screen's sides and names fade out before the edges. SPEED 0 stops them.
- [ ] Settings: VIP TEXTS appears beside DONE only while the screen shows OUR VIPS (Board) or has it ticked (Rotate). Type a top message with `&6` and `&l`: the banner shows it gold and bold, wrapping onto two lines and shrinking when long. BACK returns to the other settings.
- [ ] A bottom message and a key label "Become a VIP" with a link `https://shop.buildsecureprotect.com/products/vip`: the footer shows the message at the left and a gold key reading "Become a VIP ▸" at the right. Empty label: the key reads "SUPPORT ▸". Empty link: no key, the message is centred.
- [ ] Type `shop.buildsecureprotect.com` (no https://) in Link: the line under it turns red ("Not a web address") and, after BACK, the screen keeps its old link. A good address shows "Saved on Enter, Back or Done" until one of those is pressed; typing it does not change the screen letter by letter.
- [ ] On the texts page Tab moves between the four boxes and Escape goes back to the other settings (saving a good link); Escape again closes.
- [ ] With the Side look, VIP TEXTS is not offered (the Side column shows only the heads and names).
- [ ] A villager or armour stand standing in front of the key: right-clicking it still trades with or opens it, no link prompt.
- [ ] As a player (not an admin), right-click the key from close up and from about 12 blocks away: Minecraft's prompt asks to open the address (YES opens the browser, COPY TO CLIPBOARD, NO). Right-click elsewhere on the screen: nothing.
- [ ] As an admin, right-click the key: the prompt, not the settings. Right-click elsewhere: the settings.
- [ ] On ROTATE with OUR VIPS ticked: the key only answers while the VIPs page is up; the rotation's dots show under the banner.
- [ ] A 2 by 2 screen: one row of smaller heads, the texts shrink to fit. A 1 by 1 screen: the banner and footer only, nothing overlaps.
- [ ] Each of the three fonts (Minecraft, Uniform, Bold): the key still answers where it is drawn.
- [ ] Every facing (north, south, east, west): the key answers where it is drawn, on a screen several panels wide.
- [ ] With shader packs on: the heads and texts show as with them off.
- [ ] Seen from 40 blocks away and more: the banner's gold edges, the key and the head frames do not flicker.
- [ ] The heads are as bright as the rest of the board on screens facing north, south, east and west.
- [ ] The guide book, Scores and Seasons, has a page "The VIPs board".

## Magnetic Centrifuge: a stack of nuggets in the upgrade slot (2026-11-22, 1.21.2)
Covered by GameTest `automation_centrifuge_upgrade_slot_holds_a_stack_of_nuggets` (64 nuggets go in by hand and by shift-click, one coil only, the Item Hatch puts no nuggets anywhere; formed and powered, one job uses one crystal and one nugget).
- [ ] Open a formed centrifuge and put a full stack of Magnatite Nuggets in the upgrade slot by hand: all 64 go in. Shift-click a stack from your inventory into an empty upgrade slot: all 64 go in.
- [ ] With Resonance Crystals in the input slot and the nuggets in the upgrade slot, each Charged Resonance Crystal takes 30 s (20 s with six layers) and uses one nugget: the stack goes 64, 63, 62, ... and the machine keeps going until the crystals or the nuggets run out.
- [ ] A Copper Tetrium Coil still goes in one at a time, and the centrifuge still charges Magnatite Ingots with it and separates Magnatite Ore as before.
- [ ] A hopper or pipe on the Item Hatch still fills only the input slot (ore, ingots, crystals); nuggets piped in are refused.
- [ ] Other machines' upgrade slots (Combination Forge, Illyrium Refinery, the Tetrium Crucible's yield slots) still hold one upgrade each.
- [ ] Hover the empty upgrade slot: the tooltip reads "Copper Tetrium Coil to charge ingots, or Magnatite Nuggets to charge crystals" on one line, inside the window at GUI scale 3 on a 1280 by 720 window.

## Demo Totems, part 1: the block (2026-11-22, 1.22.0)
Covered by GameTests `a_demo_totem_is_no_totem_to_the_rules` (not a totem to the carrying rules, kept through a logout, no admin transfer), `only_admins_place_a_demo_totem`, `only_admins_break_a_demo_totem` (creative included) and `a_demo_totem_keeps_its_look_when_mined`. Not seen in a client. The look is not drawn yet (task 4): a demo placed from an item with a look shows only the plinth until then.
- [ ] As an admin, take a Demo Totem from BSP-Core's creative tab (right after the Shatter Totem): it shines like a totem's item, its name is purple, the tooltip reads "Admins only. For show: it does nothing a Shatter Totem does."
- [ ] Place it beside a real owned totem: the same gold body, the same size, facing you, the same light. Breaking particles are gold.
- [ ] Place it in the Nether, the End and a Compact Machines room: it goes down like any block. Put it in a chest. Log out with it in your inventory and back in: it is still there, nothing was placed.
- [ ] As a player who is not an admin, holding one: right-click a block, nothing is placed and the action bar reads "Only admins can place demo totems". Try to mine a placed one in survival (no cracks) and in creative (it stays, "Only admins can mine demo totems").
- [ ] As an admin in survival, mine it: the item drops. In creative, a plain one mined drops nothing.
- [ ] TNT beside it and a piston pushing it: it stays.
- [ ] Two plain demos stack; a stack holds 64.

## Demo Totems, part 2: the command (2026-11-22, 1.22.0)
Covered by GameTest `the_demo_command_gives_only_to_admins` (refused for a player who is not an admin, the count given, at most 64, plain items). Not seen in a client.
- [ ] As an operator, `/bsp totem demo`: one Demo Totem in your inventory. `/bsp totem demo <your name> 10`: ten more, in one stack. The chat line reads "Gave 10 Demo Totem(s) to <name>".
- [ ] `/bsp totem demo <a player who is not an admin>`: a red line "<name> is not an admin: Demo Totems are for admins only", and they get nothing.
- [ ] With a full inventory, `/bsp totem demo <your name> 5`: the five drop at your feet.
- [ ] A player who is not an operator does not see `/bsp totem` at all (tab completion), as before.
- [ ] From the server console, `/bsp totem demo` without a name: an error that a player is needed; with an admin's name it works.

## Demo Totems, part 3: the look rules (2026-11-22, 1.22.0)
Covered by GameTest `admins_dress_a_demo_totem` (a non-admin refused, too far refused, an admin with no VIP rank or hat dresses a demo with a hat, a look made for someone else refused, no 10 s wait, saving from a demo without VIP, a saved look put on a demo, the tab's record with every hat, a staff clear leaves demos dressed, only admins take a look off, anyone may ask for the data). Nothing to see in a client until the tab (task 5) and the drawing (task 4); check these then.
- [ ] As an admin without the VIP rank, dress a demo, then right away dress it again: no "Wait 10 seconds" message.
- [ ] Right after dressing a demo, dress one of your own totems (as a VIP): no wait carried over from the demo.
- [ ] `/bsp looks clear <admin>`: the admin's demos keep their looks; their own totems go plain.
- [ ] The server log has a line for every look put on or taken off a demo, with the admin's name and the position.

## Demo Totems, part 4: the look drawn (2026-11-22, 1.22.0)
Client drawing only; never seen in a client. Until the tab (task 5), dress a demo by placing a demo item that carries a look: mine a dressed demo, or use `/give @s bsp_core:demo_totem{Look:{...}}` with a look tag copied from a dressed totem's item. The decoy's disguise now draws through the same helper (`TotemDress`): check a disguised decoy too.
- [ ] A demo with a solid colour beside a real totem with the same look: the same body, head, gold band and hat, side by side, facing as placed. Turn round them: nothing missing from any side.
- [ ] Gradient and painted looks on a demo, and a hat drawn in the body's colours.
- [ ] MY HEAD on a demo: the dressing admin's skin, also while that admin is offline (after a relog of the viewer).
- [ ] Mine the dressed demo and place it again: the same look at once, no flash of the bare plinth longer than a moment.
- [ ] A dressed demo seen from 60 blocks: still dressed (drawn as far as a real totem's look, 64 blocks).
- [ ] No orbs, no lit lamp studs, no aura cubes and no leader glow on a demo, even when the admin who dressed it leads the board.
- [ ] With shader packs on and off: the demo's look draws as a real totem's does.
- [ ] A powered decoy seen by a rival, copying a dressed totem's look: unchanged (body, band, hat, leader glow).

## Demo Totems, part 5: the LOOKS screen (2026-11-22, 1.22.0)
Client screen; never seen in a client. The totem screen's LOOKS tab now takes any "dressable" (`looks/Dressable`): check a real totem's LOOKS tab too.
- [ ] As an admin without the VIP rank, right-click a Demo Totem: a screen titled DEMO TOTEM with one LOOKS tab, the same layout as a totem's LOOKS tab. Every hat is lit (exclusive ones too), the saved looks row shows your saved looks.
- [ ] Dress it (SOLID, GRADIENT, PAINT on the bench, MY HEAD, a hat in its own and in the body's colours), press SAVE: the demo in the world changes at once. SAVE again at once: no wait.
- [ ] RESET: the draft goes back to what the demo wears. Keep a look with "+", then put it on another demo from the saved looks row.
- [ ] Walk more than 8 blocks away with the screen open, or have another admin mine the demo: the screen closes.
- [ ] Resize the game window with a draft open: the draft stays.
- [ ] As a player who is not an admin (VIP or not), right-click it: the same screen, the demo turning in the well in its look, the line "A demo totem, for show: it does nothing a Shatter Totem does. Only admins change its look." wrapped inside the panel, the hat grid with the demo's hat lit and named in gold, no saved looks row, no SAVE. Clicking a hat does nothing; dragging the well, < > and SEE STEAL still work.
- [ ] A demo dressed with MY HEAD: the read-only preview shows the dressing admin's head, not the viewer's.
- [ ] At GUI scale 3 on a 1280 by 720 window: the screen fits (shrunk like the totem's) and clicks land where the keys are drawn.
- [ ] A real totem's LOOKS tab: unchanged for a VIP owner (dressing), and for an owner without VIP (locked, bought hats row).

## Demo Totems, part 6: JEI, EMI and Jade (2026-11-22, 1.22.0)
Client only; never seen in a client.
- [ ] JEI: search "demo" or "totem": no Demo Totem in the item list (the Shatter Totem and Decoy Totem are there). After F3+T (resource reload) still none.
- [ ] EMI (with JEI off, or in its own list): no Demo Totem either, with or without a look on a held one.
- [ ] The creative tab still has it, right after the Shatter Totem.
- [ ] Jade on a placed demo: "Demo Totem" and "BSP-Core", no owner line; on a real totem and on a working decoy seen by a rival: "Shatter Totem" as before.

## Demo Totems: checks from the audit (2026-11-22, 1.22.0)
Covered by GameTest `audit_demo_totem_checks` (a fake player is never an admin; the place event refused for a non-admin; a demo loaded with a look gets the matching state on its first tick; an over-long dresser name dropped; a plain demo's update tag is not empty). Not seen in a client.
- [ ] As a player who is not an admin, with a demo in the offhand and a Construction Wand: no demos are placed, "Only admins can place demo totems".
- [ ] A Create drill and a mechanical piston or glued contraption next to a demo: it is not broken or moved. A Mekanism cardboard box on it: refused.
- [ ] A Create deployer of an operator holding a demo: it does not place it and cannot break one.
- [ ] Dress a demo, then RESET or take the look off: a player with the read-only screen open sees it go plain at once; a creative middle-click gives a plain item.
- [ ] A demo dressed with "hat in the body's colours": the read-only preview tints the hat as the world does.
- [ ] `/setblock ~ ~ ~ bsp_core:demo_totem{Look:{...}}` (a look tag copied from a dressed demo's item): it shows the look within a tick.
- [ ] As an admin, open a demo's screen: no locked VIP line or bought-hats row flashes before the controls appear. E closes the screen.

## Demo Totems: a hat on the plain body (2026-11-22, 1.22.0)
Covered by GameTest `a_demo_wears_a_hat_on_its_plain_body` (admins only, unknown hat refused, no look and the baked body, the admin's own hat choice untouched, the tab told the hat, the item keeps it, a look brings its own hat, NO HAT, RESET). Not seen in a client.
- [ ] As an admin, a demo's LOOKS tab: four BODY keys (SOLID, GRADIENT, PAINT, PLAIN), all labels inside their keys. A plain demo opens on PLAIN, with the line "The totem's own gold body, ..." and MY HEAD and "hat in the body's colours" greyed out.
- [ ] PLAIN, pick the top hat, SAVE: the demo in the world is the plain gold totem with the top hat, exactly like a non-VIP's totem wearing a bought top hat beside it. The draft keeps the top hat after the save.
- [ ] SOLID from PLAIN: the colour page comes back; SAVE puts a look on. PLAIN again and SAVE: the look comes off, the hat stays as picked.
- [ ] "+" (keep the look) does nothing on PLAIN. RESET: plain gold, no hat, the tab back on PLAIN.
- [ ] Mine the plain demo with its hat and place it again: the hat is back. A player who is not an admin sees the hat named in the read-only screen.

## Smooth spinning: LOOKS tab and shop displays (2026-11-22, 1.22.0)
Not seen in a client. Check on a world older than ten days of game time (`/time query gametime` over 16,777,216), and on a new one.
- [ ] The totem turning in a LOOKS tab (a real totem's and a demo's): smooth at 60 fps and more, no ticking steps. Drag it and let go: it carries on from where it was left, no jump. The paint bench's turning totem too.
- [ ] A hat that moves (the propeller cap) in the LOOKS preview: smooth.
- [ ] A Market Stall's item and a Stall Display's item: turn and bob smoothly. The Vendor Post's red lamp still blinks once a second when unassigned, and its figure moves as before.
- [ ] Open the game menu in single player: the spins stop and carry on from the same place afterwards.

## Smooth spinning: every other renderer (2026-11-22, 1.22.0)
Not seen in a client. On a world with `/time query gametime` over 16,777,216, at 60 fps or more, each of these should move smoothly (before, in small steps):
- [ ] A Shatter Totem: upgrade orbs bobbing and turning, aura cubes, a propeller cap, the Score Leader's shell, the steal pulse on a dressed totem. A working decoy seen by a rival: the same, in step with a real totem beside it.
- [ ] Machines and multiblocks: Tetrium Crucible, Illyrium Crucible, Illyrium Refinery, Magnetic Centrifuge, Totem Forge, the single machines, the assembly ghost, the Plasma Tank and its mob chamber grate (the flash when a mob appears), the plasma cable, repeater, interface (the refused blink) and injector, the Totem Projector, the Plasma Accelerator and Decelerator.
- [ ] The Coin Factory (and its coin scale pulse), Coin Vault, Bank ATM, Land Office, Lead-Lined Chest, Compass Tuner and Anti Totem.
- [ ] The Cloak: walking into and out of a cloaked base, the real blocks and entities fade in and out smoothly, as long as set (`cloak fadeSeconds`).
- [ ] The Trade Post and the Score Screen were already smooth (their own wrap); unchanged.

## Demo Totems and smooth spinning: checks from the second audit (2026-11-22, 1.22.0)
Covered by `a_demo_wears_a_hat_on_its_plain_body` (the hat saved and sent to clients; from too far, or where the demo was mined, the hat is refused and the admin's own hat choice stays untouched). Not seen in a client.
- [ ] As an admin with your own totems wearing a bought hat: open a demo, pick PLAIN and a hat, step back to the edge of reach and press SAVE. Your own totems keep their hat.
- [ ] Pause single player with a totem's LOOKS tab open behind the menu (a screenshot, F1): the preview stands still, no jitter.
- [ ] Leave the game running for a long session (the clock wraps after 14.4 hours): spins carry on without a jump.

## Player reset: `/bsp player reset <name>` (2026-11-24, 1.23.0)
Covered by GameTests `player_reset_makes_an_online_player_new_and_keeps_other_mods_data`, `player_reset_of_an_offline_player_wipes_them_at_their_next_settle_once`, `player_reset_older_than_this_servers_record_never_touches_the_player`, `player_reset_reaching_a_server_late_spares_a_player_already_wiped_elsewhere`, `player_reset_heard_again_leaves_the_files_of_a_player_who_played_here_since`, `player_reset_of_a_dead_player_wipes_them_at_the_respawn`, `player_reset_passes_a_team_lead_on_before_the_leader_leaves` and `player_reset_confirm_wants_a_fresh_ask_for_that_player` (one server, no database). The network, BSP-RankUp, LuckPerms, Curios and BSP-InventorySync parts are untested.
- [ ] Use a test account with totems placed on two servers, a team with another member, a market lot, a buy order, a bounty on someone, a bank balance with coins, a deposit box, a Coin Vault and some advancements.
- [ ] `/bsp player reset <name>` on Spawn: the list of what it takes. Wait 30 s, then `... confirm`: refused, ask again. Ask again and confirm: one line saying what was done and that every server was told.
- [ ] While they are online on Moongrove: within a second their inventory, ender chest and Curios are empty, XP 0, no effects, health and food full; a fresh Tier I totem and the guide book arrive; the bank shows the starting pieces; the Team screen shows no team, and the other member leads it.
- [ ] Their totems on both servers are gone (`/bsp totem locate` shows none), the admin panel lists none, the board shows them at 0.
- [ ] `/rank <name>`: first rung, 0 points, on every server. `/lp user <name> info`: no award groups; their staff or VIP group is still there.
- [ ] Their market lot and buy order are gone, the bounty they placed is gone with no refund, a bounty on them was refunded to the placer.
- [ ] Reset a player who is offline everywhere, then let them join any server: wiped after BSP-InventorySync's restore, then the first-join totem, kits and starting pieces. Switch servers: nothing old comes back. The world folder of each server they were offline on holds their old files under `bsp_core_player_resets/<uuid>-<time>/`.
- [ ] Stop one server, reset a player, start it again: its log says the reset was applied there. Their totems placed on it are gone.
- [ ] Reset a player who is dead on the respawn screen: after they respawn they are wiped, then get the first totem, kits and starting pieces.
- [ ] A team leader alone in their team: the team is disbanded.
- [ ] Their store credit tickets and Discord link are still there.
- [ ] A Totem Forge with their pour setting (or set): after the reset the forge is empty and nothing is handed to them there.
- [ ] They had a bed: after their next death they respawn at world spawn, not at the bed.
- [ ] With BSP-InventorySync: `/invsync restore <player> <version>` of a snapshot from before the reset puts it back and the next login does not wipe it again.

## Season reset: `/bsp season reset` (2026-11-24, 1.24.2)
Covered by GameTests `season_reset_confirm_wants_the_code_shown_to_the_same_admin`, `season_reset_preview_changes_nothing`, `season_reset_starts_everyone_over_and_keeps_the_deposit_box_and_prizes`, `season_reset_wipe_keeps_this_seasons_totem_and_retires_an_old_one`, `season_reset_only_marks_a_player_who_never_played`, `season_reset_notice_carries_the_reset_and_season_numbers`, `prize_compartment_hands_out_and_never_takes_in`, `prize_drawer_shows_under_a_box_not_rented_and_only_gives`, `prize_group_names_are_checked_and_shown_on_the_prize_screen` and `season_reset_steps_run_as_a_loop_and_a_failing_step_ends_it` (one server, no database). The drawer and the group boxes are not seen in a client. The network (MySQL backups, the shared clear, the Redis notice), LuckPerms, Curios, BSP-InventorySync and the sister mods are untested. Back up every world and the database before trying this on a real network.
- [ ] Set up: two test accounts with totems placed on two servers, items in their inventories and ender chests, a bank balance with banked coins, a rented Safety Deposit Box with items in it, a market lot, a buy order, an open bounty, a kit taken once (the totem kit), a RankUp rung above the first, VIP on one of them, and a bed. Put items in the first-place prize row and type `season_champion` in the group box at the end of the 1ST row (Enter: the action bar confirms it). As a moderator, the group boxes cannot be typed in.
- [ ] `/bsp season reset` on Spawn: the list names the winners, the counts, what is kept, and a code. Nothing changes. Wait 60 s and confirm: refused. Run it again and confirm with the new code.
- [ ] Everyone on every server is sent off with the "new season" message. The server log says how many lots, orders and bounties ended, and the database has `backup_s<N>_*` tables.
- [ ] Log back in: inventory, armour, offhand, ender chest, Curios, XP and effects are empty; one fresh Tier I totem and the guide book arrive, then the first-join kits. The bank shows the starting pieces and no coins.
- [ ] The Safety Deposit Box still holds its items, slots and rent time.
- [ ] The first-place winner: a chat line says the prizes wait in the prize compartment; `/lp user <winner> info` shows `season_champion`.
- [ ] The winner opens any Safety Deposit Box, rented or not: a gold drawer under the screen holds the prizes, edged gold; the tooltip says "Prize for place 1 in season N". Shift-click one out and drag another: both land in the inventory. Try to put an item in the drawer: refused. Close and reopen: what was taken is gone, the rest is still there. On another server, the same.
- [ ] A winner with no prizes left: the drawer is not there and the box screen is its usual size.
- [ ] The totem kit can be taken again, once. A kit that was owed and not delivered still arrives.
- [ ] The market and the bounty board are empty, on every server. The Collect box is empty.
- [ ] `/rank`: first rung, 0 points, on every server; VIP is still there (`/lp user <name> info`).
- [ ] Region Guard on Sanctuary: bought plots are back on sale at their first price; the buildings on them are still there.
- [ ] Teleport: no homes. After a death, they respawn at world spawn, not the bed.
- [ ] Run `/bsp season reset` on a second server within a few seconds of the first: refused, the season was ended elsewhere.
- [ ] Type a group in the prize screen's box and close the screen with Esc (not Enter): `/bsp season prizegroup 1` shows it.
- [ ] Stop one server before the reset, start it afterwards: its log says a season reset was made on another server; its totems are gone and anyone joining it is wiped.
- [ ] With BSP-InventorySync: switch servers after the wipe: nothing old comes back.

## Machine tracking: tags, slots, transmitter, remote operation (2026-11-24, 1.24.0)
Covered by the `tracking_*` GameTests (slots and prices, the unlock, tagging rules, names, broken machines, the reset and season rules, readings of a furnace, a BSP-Core machine and a Mekanism factory, watch lists, layouts, transmitter range and power, the per-player limit, operating refusals). Not seen in a client.
- [ ] With the Machine Tagger, right-click a furnace: "Tagged Furnace (1 of 2)" in the action bar, and the furnace does not open. Right-click it again: "already tagged". Sneak-right-click: "Untagged Furnace".
- [ ] Tag two machines, then a third: refused, with the price of the next slot.
- [ ] In a Region Guard claim you are not a member of: tagging a machine is refused. Another player's private Mekanism machine: refused.
- [ ] Break a tagged machine: a chat line says its tag is removed.
- [ ] Place a Remote Control Transmitter: its screen shows range 16, the map with the range square, no cards, the charge, and your head with a crown. Put 4 range cards in through a hopper: range 80. A fifth transmitter of yours on the same server is refused.
- [ ] Break a transmitter holding cards and FE: the dropped block keeps both when placed again.
- [ ] `/bsp player reset <you>` on a test account: tags, bought slots and the unlock are gone; the Holo Grid's pages and presets stay, their machine boxes saying "Tag this machine again".
- [ ] On the network: a machine tagged on survival-1, watched from survival-2 while an Anchor holds its chunk, updates about once a second. With its chunk unloaded: "Asleep" and the last reading.

## Machine tracking: the screens, marks, popout and pin (2026-11-24, 1.24.0)
Client side; not seen in a client.
- [ ] The tagger (a tablet) in hand, first and third person, on the ground and in an item frame: it sits right. Right-click the air: the Device Screen with TAGS, SLOTS, REMOTE. Rename a tag (pencil, type, Enter), remove one (red cross), buy a slot (click the next one; Copper coins go), unlock Remote Control (4 Diamond coins).
- [ ] Holding the tagger: green corner brackets and the machine's name and distance over each tagged machine within 48 blocks, through a wall. Put it away: gone.
- [ ] Inventory: a HOLO button beside TEAM and KITS (and Region Guard's BANNED, which it steps past). It opens the Holo Grid.
- [ ] BUILD: drag a box, pick a tile from the drawer, move it, resize it from its corner, right-click it away. Overlapping is refused (red). Turn the COLS and ROWS knobs (click a half, or scroll). Add pages with +, rename by clicking the name. Close and reopen: all kept; log in on another server: the same.
- [ ] VIEW: a Mekanism factory box shows its process bars filling, a Fission Reactor its tanks and temperature, a chest its items, a furnace its fuel and progress. Break a watched machine: "The machine is gone", then its tag goes. Fly far away: "Asleep" with the last reading.
- [ ] The map box: your arrow turns with you, tagged machines show green; drag it, zoom with the wheel or + and -, o centres it, J opens JourneyMap's map.
- [ ] Presets: NEW CARTRIDGE, type a name, SAVE. Change the pages, LOAD the cartridge: asked first, then the pages come back. SAVE over one, DELETE one.
- [ ] PIN: pick a box (hover it in VIEW, click its pin), choose a corner and size, PIN IT. In game the box shows on glass in that corner; F1 hides it; its key hides and shows it.
- [ ] POPOUT: a window "BSP Holo Grid" opens. Drag it to another monitor and resize it very wide and very tall: the boxes stretch, then re-stack. Click its page keys. Bind "Move into the popout and back": press it, the popout takes the mouse, the game keeps showing the world (no pause menu); press it again or Esc: back. Alt-tab into it instead: Minecraft's own behaviour. Set `popoutFps` to 60 and back. Watch your GPU use with the popout open and nothing changing: about the same as without it.
- [ ] With the unlock, standing inside your powered transmitter's range: a machine's box says OPERATE; click it: the machine's own screen opens; move items in it. Walk out of range: the screen closes with a message. Empty the transmitter's FE: it closes too. From the popout: the screen opens in the game window and focus goes back.
- [ ] The transmitter's mast: the dish turns; the red light blinks while someone operates through it.
- [ ] (audit) Another player who is not on your team right-clicks your transmitter: "Only its placer and their team can open this transmitter". A hopper under it takes no cards out.
- [ ] (audit) Log in and right-click a machine with the tagger in the first second: "still loading" at most, never a lost layout or lost tags. Walk with W held and press the focus key: you stop walking. Close the popout from its own close button while it has focus and open it again: not shown as focused.

## Harvest fixes (2026-11-24, 1.24.1)
Server side. GameTests `harvest_regrows_a_mined_ore`, `harvest_built_over_spot_draws_no_plasma`, `harvest_overlapping_totems_both_settle`, `harvest_queue_survives_a_reload`, `harvest_waits_without_plasma_to_spare`, `harvest_waits_a_full_interval`, `harvest_waits_while_someone_stands_there`.
- [ ] A placed totem with Harvest 1 and plasma. Point an ME Annihilation Plane at a Tetrium ore 5 blocks away: the ore goes into the network, then grows back within 2 minutes, and the plane takes it again.
- [ ] Mine a BSP ore by hand and place a stone block in the hole: the totem's plasma output stays at its full figure. Break the stone: the ore grows back, and the output drops by 25 mB/t only until it does.
- [ ] Two totems with Harvest a few blocks apart, an ore between them: mine it; once it grows back, both totems' plasma output returns to full.
- [ ] Mine three BSP ores near a Harvest 1 totem, then fly away until the chunk unloads (or restart the server) and come back: the ores still grow back one by one.
- [ ] Set `effects.harvestDraw` to 200 (more than an Output 0 totem gives off), mine a BSP ore near a Harvest totem without Output: it does not grow back and the plasma output stays at its full figure. Set it back to 25: the ore grows.- [ ] Harvest 4 totem, nothing mined for a while: mine a BSP ore and time it: it grows back after 30 s, not at once. Mine two at once: the second comes 30 s after the first. The upgrade tree's Harvest line reads "grow back after 30 s, one at a time".- [ ] (audit) Stand in the spot of a mined ore when it is due: it does not grow inside you; step out: it grows within a second. With the totem screen open while an ore waits on a clear spot, the plasma line drops by 25; build over the spot: it goes back to the full figure within a second.


## Holo Grid: JourneyMap's own map in the map box (2026-11-25, 1.24.3)
Client side; not seen in a client. Compare each step with JourneyMap's J screen side by side.
- [ ] VIEW with a map box: the box shows JourneyMap's full map with its toolbar, status line and key list, as the J screen does. Walk and fly: the map and JourneyMap's player arrow move smoothly, no jumps. Mobs, animals and other players show as JourneyMap's icons.
- [ ] Day, night, topo, biome and cave buttons change the box; night looks dark at night as on the J screen. The chunk grid button shows the grid. Zoom in with the wheel down to single blocks and out to the widest; drag to pan; the follow button (or F) brings it back to you.
- [ ] Over the map: B opens JourneyMap's waypoint editor inside the box (type a name with an E in it: the Holo Grid stays open; Esc closes the editor), C puts the position in JourneyMap's chat (type a message with an E: the Holo Grid stays; Esc closes the chat), right-click opens JourneyMap's menu inside the box (Esc closes it), the arrow keys pan, = and - zoom, [ changes the map type. With none of those open, Holo Grid keys (page keys, the Holo Grid key, E) do their job and Esc closes the Holo Grid.
- [ ] A page with two map boxes of different sizes: both show the map, neither flickers or blanks; drag in one, then scroll in the other: no jump sideways.
- [ ] JourneyMap's close button or J inside the Holo Grid's box: the Holo Grid closes. In the popout (focused): nothing happens; with a chest open in the game window, the chest stays open.
- [ ] A chest open in the game window, the popout focused: press O over the popout's map: JourneyMap's options open in the game window and the chest closes (its items stay in it); close the options: back in the game, not a dead chest screen.
- [ ] Hold a drag on the map and press Esc (Holo Grid) or alt-tab away (popout): open it again: the map does not slide with the mouse.
- [ ] Options button (or O): JourneyMap's options open; close them: back in the Holo Grid, not the J screen. Same for the waypoint manager (N).
- [ ] Open the J screen, change zoom or map type, close it: the box shows the same view.
- [ ] Popout with a map box: the same map, moving smoothly at the popout's frame rate; with focus (the focus key) drag, zoom, the buttons and keys work. Resize the window: the map refits.
- [ ] Pin the map box: the corner shows JourneyMap's map without buttons.
- [ ] `config/bsp_core-client.toml`, `[tracking] mapControls = false`: the box and popout show the map without JourneyMap's buttons; clicks where a button was pan the map instead. The J screen keeps its own buttons. Back to true: buttons back.
- [ ] Remove JourneyMap from the instance: the box shows BSP-Core's own map with its + - o keys, no errors.
- [ ] GUI scale 1, 2, 3 and Auto, and a Retina screen: the map fills the box exactly, the mouse hovers the right spot (the block under the mouse in the status line matches), and the buttons are clickable where drawn.

## Holo Grid: JourneyMap reloading, BSP-Core's map, waypoints through JourneyMap (2026-11-25, 1.24.3)
With JourneyMap installed, BSP-Core's map shows only while JourneyMap's map has failed (or in an instance where JourneyMap's map screen is broken by an update). Compare with JourneyMap's J map side by side.
- [ ] BSP-Core's map: the same land as JourneyMap's day map, in its colours and shading (once JourneyMap has saved its pictures, about a minute in a new world). Night button: JourneyMap's night map. Go into a cave: the cave layer you are in; the Nether: its layers.
- [ ] JourneyMap's blue player marker turns with you; cows, pigs, creepers show as JourneyMap's face icons; other players as their faces with names; mobs in caves far below are not shown.
- [ ] Toolbar: grey keys with JourneyMap's icons, each with its name on hover; monsters, animals and players hide and show; grid hides the chunk lines; zoom in down to single blocks and out to the widest; drag pans, F (or the follow key) comes back. The status line shows you, place, biome and Map Zoom; the bottom line the block under the mouse.
- [ ] B over the map: the waypoint editor at the mouse's block (name "x, z"). Rename it (an E in the name does not close the Holo Grid), pick a colour, Save: "Saved to JourneyMap", the waypoint on the map. Open JourneyMap's own waypoint manager (N on the J map): it is there, the same name, place and colour.
- [ ] N over BSP-Core's map: its manager lists the waypoints and death points of this dimension with distances. Click a name: the map goes there. On/Off, Edit and x (delete) each change JourneyMap's list the same way. Die: JourneyMap's death point shows in both.
- [ ] Make or delete a waypoint on JourneyMap's J map: BSP-Core's map shows the change within a second.
- [ ] Reloading: when JourneyMap's map fails once, the box shows BSP-Core's map with "JourneyMap is reloading…" and JourneyMap's map is back after about 5 seconds. Three failures in 5 minutes: "JourneyMap's map stopped…" until you log in again.
- [ ] Popout and pin show BSP-Core's map the same way when JourneyMap's map is not shown.

## Holo Grid: machine boxes glide between readings (2026-11-25, 1.25.0)
- [ ] A working Mekanism machine (or furnace) in a box on the same server: its progress and power bars move smoothly, as in its own screen.
- [ ] The same machine watched from another server: the bars glide across each second instead of jumping once a second, and reach the true value each time; a finished process starts again from empty (no sliding back). Item counts change exactly.
- [ ] The popout with a machine box: as smooth as the Holo Grid, at the popout's frame rate (30 or 60).
- [ ] A machine left idle for a while then started: its bars jump to the new values (no slow glide from long ago).

## Holo Grid: machines' own screens in their boxes (2026-11-25, 1.25.0)
- [ ] Tag a Mekanism machine, a Thermal machine, a furnace, an AE2 drive and a Refined Storage grid; put each in a box: each shows its mod's own screen (with Mekanism's side tabs), fitted to the box, titled as its own screen ("Crafting Grid", not a raw name).
- [ ] A running machine: its progress arrow and bars move in the box as in its own screen; hovering or clicking the picture does nothing; an operable box still opens the real screen.
- [ ] The same machine in the Holo Grid, the popout and a pin at once: all three show it, each at its own size, without the frame rate dropping.
- [ ] A chest, barrel or shulker box in a box: BSP-Core's panel, and the container never opens (no lid, no sound) while watched.
- [ ] An AE2 charger, tagged and watched: BSP-Core's panel shows, and the charger works as before.
- [ ] Watch 20 busy Mekanism machines for a minute on a server: no lag spike, and `/spark` shows BSP-Core's reading small.
- [ ] Close the Holo Grid on a Mekanism machine and break the machine a minute later: nothing odd (its menu was let go).
- [ ] A dedicated server on the old BSP-Core with a new client (and the other way round): boxes show BSP-Core's panels, nothing breaks.

## Remote Control: the Inventory Link (2026-11-25, 1.25.0, protocol 24)
- [ ] Operate a furnace from the Holo Grid through a transmitter without the upgrade: the screen opens with a dark steel lock plate (turquoise corners, gold padlock, "INVENTORY LINK OFF") over your inventory. Items move between the furnace's slots; the recipe book, shift-click, number keys, Q, double-click and dropping outside do not move anything to or from your inventory.
- [ ] Take the output onto the cursor and close the screen: it goes back into the furnace. Fill the furnace first and do the same: it drops beside the furnace and the action bar says how many.
- [ ] Hover over the plate: no tooltips. Click it: nothing.
- [ ] A Mekanism machine the same way: its on/off button, redstone mode and side configuration work; its upgrades tab moves nothing from your inventory.
- [ ] Refined Storage grid and AE2 terminal operated without the upgrade: items can be taken onto the cursor and put back, but shift-click, scrolling and crafting into the inventory do nothing.
- [ ] Open the transmitter: the INVENTORY LINK panel beside the inventory shows an off lamp and a gold "BUY 1" key with the Illyrium coin. A team member sees "OWNER ONLY". Without the coin: "Not enough Illyrium Shatter Coins". With it: the coin is taken, the lamp lights, the key reads INSTALLED.
- [ ] After buying, operate the furnace again: no plate, items move to and from your inventory.
- [ ] Mine the transmitter and place it again: still INSTALLED. Its range cards are still in it.
- [ ] A client on 1.24.x joining a server with this version (and the other way round) is refused with a version mismatch, not a crash.

## Shops: the on/off switch and delete with sections (2026-11-26, 1.26.0, SU-BC8)
- [ ] `/bsp shop create sw_test Switch Test`: the reply says the shop is off. Add a card, assign a Market Stall, a Vendor Post and a Stall Display to it, and flag it for the Shopping Network (`/bsp shop set sw_test remote on`).
- [ ] As a player (no staff rights): clicking the stall, the post or the display, `/bsp shop open sw_test <player>`, and the Portable Banker's Shopping Network all show "This shop is closed for changes" or leave it out. The stall's lamps are dark with nothing on the counter; the block under the stall and post is unpowered; the display is empty.
- [ ] As staff: `/bsp shop edit sw_test` and the Workbench's TEST open it.
- [ ] `/bsp shop set sw_test enabled on`: within a second or two the lamps light, the counter shows the first card, the display floats a card, and the player can open and buy. `/bsp shop set <a section> enabled off` is refused: only a top shop has the switch.
- [ ] With the player inside the shop, `/bsp shop set sw_test enabled off`: their screen closes with the message. With a "Sell here" box open, the items go back to their inventory unsold.
- [ ] On a network: switch the shop off on one server while a player is in it on another: their screen closes there too, and the other server's stalls go dark.
- [ ] A rotating shop with broadcast on, switched off: its cards still change at the change time but no chat line is sent.
- [ ] Make a section under sw_test with a section card for it, then `/bsp shop delete sw_test`: the reply counts the sections deleted, and `/bsp shop list` shows neither. Delete a section in the Workbench: its card leaves the parent's page.
- [ ] `/bsp shop export sw_test sw` writes `"enabled"`; import a file without `"enabled"`: the shop is on.

## Shops: moving a section, cleaned names (2026-11-26, 1.26.0, SU-BC6)
- [ ] In the Workbench, give a section another parent: its section card leaves the old parent's page and is at the end of the new parent's page with the same picture. Give a top shop a parent: a chest card for it appears on the parent's page.
- [ ] Set a section's parent to nothing in the Workbench: its card leaves the parent's page and it is off (it opens only with TEST).
- [ ] Type a shop name with a § colour code in the Workbench: it saves with a space in place of the code, and the shop screen title shows no colour.
- [ ] `/bsp shop set <id> requires permission bsp/shop`: refused. `/bsp shop item <id> 0 note Hi §cthere`: the tooltip shows "Hi cthere" with no colour.

## Shops: the coin price cap (2026-11-26, 1.26.0, SU-BC6)
- [ ] In the Workbench, set a card's currency to gold and its buy price to 10001: refused with "A price is up to 1,000,000,000,000 pieces, or up to 10,000 coins." 10000 saves.
- [ ] Set a card's buy price to 50000 in pieces, then its currency to gold: refused, and the card stays in pieces.

## Shops: copy (2026-11-26, 1.26.0, SU-BC7)
- [ ] `/bsp shop copy <a shop with sections> spring2 Spring Sale`: the reply counts the sections. `/bsp shop list` shows `spring2`, `spring2_1`, `spring2_2`… The copy opens only with TEST until `/bsp shop set spring2 enabled on`.
- [ ] In the copy, click each section card: it opens the copy's section, never the original's. Buy out a card in the original: the copy's card is still full.
- [ ] `/bsp shop copy <a section> x X`: refused ("That is a section: copy its top shop.").

## Shops: the venue register (2026-11-26, 1.26.0, SU-BC9)
- [ ] With Server Utilities' panel (once SU-165 is built) or a debug call to `BspShops.venues`: a stall, a post and a display placed and assigned on this server are listed with their position, shop, own hours and pin; one broken is gone; a stall placed before this version shows up after its chunk is loaded once.
- [ ] Restart the server: the list is the same (it is saved with the world).

## Shops: the Workbench's switch (2026-11-27, 1.26.0, protocol 25)
- [ ] `/bsp shop edit <a new shop>` then Settings: the first line reads "Open to players  off" in red, with a rule under it. Click it: "on" in green, and the shop opens for players. Click again: off, and a player inside has the screen closed.
- [ ] Open a section's Settings: "off, follows <top shop>" (or "on, follows …"); clicking it changes nothing.
- [ ] A rotating shop's Settings: every line fits on the screen (the hint at the foot hides when there is no room); after a change, the one-line message at the foot does not cover the last line.
- [ ] Shops list: the On column shows yes, a red "off", or a dash for sections; "rotating" fits its column.
- [ ] As a moderator: the line shows, and clicking it changes nothing ("Moderators may look but not change.").
- [ ] A 1.25.0 client joining this server (and the other way round) is refused with a version mismatch, not a crash.

## Kits: the kit api, part 1 (2026-11-27, 1.27.0)
- [ ] Make, change and delete a kit in `/bsp admin`, KITS: each saves and deletes as before, and players' kit browsers show the change.
- [ ] With MySQL: start the server once and check the `kits` table has an `edited_ms` column. Save a kit on one server: its `edited_ms` is the save time, and the other server's copy of the kit matches.
- [ ] Restart a server: kits saved before this version are still there with every item.

## Shops: checks from the second audit (2026-11-27, 1.27.0)
- [ ] Workbench, Settings of a shop with sections: Delete shop reads "Delete all" after one click and the message names the sections; a second click deletes them all. A shop without sections deletes at the first click.
- [ ] Switch a spawn shop off, then `/bsp shop import` its price file (no `"enabled"` key): it stays off.
- [ ] A section whose parent was deleted before 1.26.0: its Settings line reads "off: parent gone"; set Parent shop to nothing, then Open to players turns it on.

## Kits: the kit api, part 2 (2026-11-27, 1.27.1)
- [ ] With Server Utilities' panel (once it uses these calls) or a debug call: make a kit, give it items and an icon, set its price and ranks, and turn it on. `/bsp admin`, KITS shows each change, and a player's kit browser shows the kit once it is on.
- [ ] Change the kit in the KITS tab, then send a change from the panel with the stamp it read before: it is refused as stale, and the kit keeps the KITS tab's change.
- [ ] Copy a kit: the copy is off, has the same items and settings, and shows taken 0.
- [ ] Give a kit to an offline player, then delete it from the panel: the answer counts one owed, and the player gets nothing at their next login.
- [ ] The server log has one "BSP-Core kits:" line per change, with the staff member's name.

## Kits: the kit api, part 3 (2026-11-27, 1.27.1)
- [ ] From the panel (or a debug call), give a kit to a player who is online here: it lands in their inventory and the answer says 0 owed. Give it to an offline player: the answer says 1 owed, and they get it at their next login.
- [ ] Read a player's records on a network after they redeemed a kit on another server: the row is there with its count and time.
- [ ] Reset one kit for a player: they can redeem a once-only kit again. Reset every kit: their browser shows no cooldowns. The log has one line for each, with the staff member's name.

## Kits: the KITS tab's stamp (2026-11-27, 1.27.1, protocol 26)
- [ ] Open a kit in `/bsp admin`, KITS, change its price and SAVE: "Saved". Change it again and SAVE without closing: "Saved" again.
- [ ] Open a kit as admin A. Admin B (or the panel) changes the same kit and saves. Admin A presses SAVE: the note "Changed elsewhere: CLOSE and open it again" in red, and B's change stands. CLOSE, open it again: B's change shows, and A's SAVE works.
- [ ] Open a kit, delete it from another admin's panel, then SAVE in the first: refused with the same note; the kit is not made again.
- [ ] The note fits on one line above the keys, clear of the key row and the editor's fields.
- [ ] A 1.27.0 client joining this server (and the other way round) is refused with a version mismatch, not a crash.

## Kits: the kit api, part 4 (2026-11-27, 1.27.2, SU-BC13)
- [ ] Give a kit to two offline players: Server Utilities' KITS tab (or a debug call to `BspKits.detail`) shows it owed to 2. Delete it: the answer says 2.
- [ ] Set `kit.enabled = false` on a test server and restart it: `BspKits.choices(server).kitsOn()` is false there. Give a kit to a player online there: it is recorded as owed, not delivered; they get it on a server with kits on.
- [ ] With MySQL, stop the database: `BspKits.ready` is false on that server until it reconnects and has read the kits again.

## Shops: ready after connecting (2026-11-27, 1.27.2)
- [ ] With MySQL, restart a server and watch Server Utilities' SHOPS tab on it (or a debug call to `BspShops.ready`): it answers false until the server has read the network's shops, then true, and the shop list is complete from the first true.

## Accelerator links never reload far chunks (2026-11-27, 1.28.0)
Setup: a dedicated test server with BSP-Mod Fixes 0.20.0 or later (its `chunkWatchAreas` tracer) and AllTheLeaks. A formed, fed Plasma Accelerator in the Overworld with two links: one to a Decelerator far out in a modded dimension (the_other, or any world nobody visits), one to a Decelerator inside a Compact Machine room. Then everybody leaves both far worlds; nobody stays near either core.
- [ ] Server log at start: `BSP-Core links: an accelerator never loads a far chunk by itself; the WAKE key is off (plasma.linkWake)`.
- [ ] `/bsp links` (operator) lists the accelerator: its world, position, chunk, owner (the feeding totem's owner), "formed", "2/3 link(s)", and under it both far sides with their world and chunk, each "asleep (not loaded)" once nobody is there. With a player standing at a far core it reads "ticking, not held by BSP-Core"; with a Projector with Anchor there, "held by the Anchor of the totem/projector at ...".
- [ ] `/bsp links held` lists every chunk BSP-Core's Anchor holds, by totem and projector. Use it on BSP-Moongrove to see whether any of the_other's chunks that stay loaded from start are BSP-Core's.
- [ ] With nobody near either far side, run BSP-Mod Fixes' chunk watch over both far areas for 10 minutes: no repeating load/unload pairs, and no `bsp_core_link_wake` tickets.
- [ ] After 30 minutes or more and a `save-all`: AllTheLeaks' cleared-ticker count and leaked `LevelChunk` count near zero for those worlds.
- [ ] Walk to the far core (or let a Projector with Anchor hold its chunk): within a second or two the link delivers again ("N mB/t" on the Worlds board, the core's base fills); walk away and it sleeps again. The link still does its job whenever the far side is loaded normally.
- [ ] A far side held by a Projector with Anchor in another world: put the Decelerator Core in one of the projector's chunks (or a chunk right beside one), feed it, everybody leaves that world. `/bsp links` shows the far side "held by the Anchor of the projector at ..." and the link delivers. Restart the server: it is held and delivering again within a few seconds, with nobody there.
- [ ] The same with the core two or more chunks away from every chunk the projector holds: the link sleeps once nobody is near, and the projector lets its chunks go about 45 s after its base runs dry. Walking there starts it again.
- [ ] Press WAKE on the Worlds board with a link asleep and `plasma.linkWake` off: the action bar says waking is off, and nothing loads.
- [ ] Set `plasma.linkWake = true` and restart: the start line says the key is on. With a player in the far world (or a chunk there held by a totem's Anchor), WAKE says it asked 1 far side to load; `/bsp links` shows it "woken by the WAKE key" for about five seconds, the link delivers, then it sleeps again. Press it again within a minute: "less than a minute ago". With nobody in that world and no Anchor chunks there, WAKE says the far side stays asleep and nothing loads.

GameTests: `accelerator_never_loads_a_sleeping_far_side`, `accelerator_wake_key_wakes_only_where_allowed`.

## Holo Grid: machine boxes show their items (2026-11-29, 1.29.0)
Setup: tag a Mekanism Smelting Factory (any tier), an Enrichment Chamber, an Energy Cube with an item in its charge slot, a vanilla furnace, a Thermal Redstone Furnace and an Iron Furnaces furnace, and put each in a box on one Holo Grid page.
- [ ] Feed the factory several stacks: every input slot shows its item and count, the outputs fill as they smelt, and the progress arrows move. The energy and upgrade slots show what is in them.
- [ ] The Enrichment Chamber's input and output and the Energy Cube's charge slot show their items.
- [ ] The vanilla furnace, the Thermal furnace and the Iron Furnaces furnace show input, fuel and output as before.
- [ ] Take items out at the machine: the box's slot empties at the next reading. Put them back: they show again.
- [ ] Your own inventory under each machine's picture shows your items, never a machine's.
- [ ] The same boxes in the popout and as the pinned box show the items too.

GameTests: `holo_screen_furnace_copies_get_the_saved_items`, `holo_screen_slots_reading_the_machine_keep_its_items`, `holo_screen_list_without_places_is_left_to_the_screen`.

## Holo Grid: machine boxes show only the machine (2026-11-29, 1.29.0)
Setup: the same boxes as "Holo Grid: machine boxes show their items", plus a Thermal machine and an AE2 drive. Have a Remote Control Transmitter in range for some and not for others.
- [ ] Each machine box shows the machine's part of its screen only: no "Inventory" label and none of your own slots. Mekanism's side tabs and Thermal's side panels still show beside it.
- [ ] Under each machine's panel, a dark steel strip as wide as the panel shows the tag's name on the left. A Mekanism factory reads "N/M busy" (green while any line works, grey at 0). A Mekanism machine reads "running" or "idle". Other machines show the name only.
- [ ] A box you may operate shows CLICK TO OPERATE at the strip's right in turquoise, and clicking anywhere on the box opens the full screen with your inventory (and the lock plate without the Inventory Link). A box you may not operate shows no CLICK TO OPERATE.
- [ ] Rename a tag in the Machine Tagger: the strip shows the new name. A long name ends in "…" before the other words.
- [ ] Make a box short (under 44 GUI pixels high) or narrow (under 48): the strip goes and the machine fills the box. Very narrow boxes drop the busy words first, then CLICK TO OPERATE.
- [ ] The same in the popout and in the pinned box.
- [ ] A machine whose screen shows no player inventory (if any) keeps its whole screen with the strip under it.

GameTests: `holo_screen_box_cuts_above_the_player_inventory`.

## Holo Grid: the INVENTORY box (2026-11-29, 1.29.0)
Setup: a survival player with a mixed inventory (stacks, tools, armour worn, a shield in the offhand), the Holo Grid open in VIEW.
- [ ] BUILD: the drawer has an INVENTORY tile after MAP and ALL TAGS (a small grey panel with a figure). Draw a box and pick it: the box reads INVENTORY in BUILD. Save, leave the world and come back: the box is still there.
- [ ] VIEW: the box shows Minecraft's own inventory panel (no recipe-book button) with your armour, model, offhand, crafting grid and 36 slots, centred and as large as fits. In a big box it is drawn at a whole size (sharp items).
- [ ] The model turns to follow the mouse while it is over the box, and looks straight ahead otherwise.
- [ ] Hovering a slot highlights it and shows the item's tooltip. The pin key shows at the box's top right (not over the last hotbar slot).
- [ ] Left-click picks up a stack, right-click half, clicks put down one or all, shift-click moves between hotbar and main inventory (and armour onto you), dragging with a stack spreads it (left evenly, right one each), and a double-click gathers the same items onto the cursor.
- [ ] Over a slot with nothing held: 1 to 9 swap with that hotbar slot; F swaps with the offhand.
- [ ] Crafting: planks in the 2×2 grid give a crafting table in the result slot, and taking it works. Shift-click on the result crafts as many as fit.
- [ ] Holding a stack, click outside the box, on the bezel or on the map: nothing drops and nothing opens; the stack stays on the cursor. (A machine box is a drop: see the next section.)
- [ ] Close the Holo Grid (Esc, the inventory key, the Holo key) with a stack on the cursor and items in the crafting grid: all of it is back in your inventory, nothing on the ground.
- [ ] With items in the crafting grid, click a machine box you may operate: the machine's screen opens, and the crafting grid's items are back in your inventory.
- [ ] Creative: middle-click a slot puts a full stack of it on the cursor.
- [ ] Popout and pinned box: the box shows your inventory live (items change as you pick things up), but clicks in it do nothing.
- [ ] Spectator mode: the box shows but does not move anything.
- [ ] A very small INVENTORY box (1 × 1 cell): only the part of the panel that fits shows, nothing spills over the boxes beside it.
- [ ] The side mouse buttons over a slot do nothing.
- [ ] A 1.28.0 server: the box comes back empty after a re-login; with this version on the server it stays.

GameTests: `holo_inventory_box_is_kept_in_a_saved_layout`, `holo_inventory_panel_fits_and_finds_slots`.

## Holo Grid: dropping a stack onto a machine box (2026-11-29, 1.29.0)
Setup: the INVENTORY box beside a tagged furnace's box (and a Mekanism machine's), Remote Control unlocked, a powered Remote Control Transmitter of yours covering you and the machines, first without and then with its Inventory Link.
- [ ] No Inventory Link: pick up a stack of raw iron in the INVENTORY box and click the furnace's box. The INVENTORY box greys out under the steel lock plate ("INVENTORY LINK OFF", "Ask the transmitter's owner to buy the Inventory Link in its screen.") for about 2½ seconds, and the stack is back in the slot it came from. The furnace is unchanged.
- [ ] Walk out of the transmitter's range (or let it run out of power), then drop again: the plate says "OUT OF RANGE" with its line, and the stack goes back.
- [ ] On a player without Remote Control: the plate says "REMOTE CONTROL LOCKED" with its line.
- [ ] Buy the Inventory Link. Hover the furnace's box holding the stack: the box lights turquoise and reads "Drop: 64 Raw Iron into <tag name>". Click: the furnace's input slot fills (as from a hopper on top), the fuel and output are untouched, and what didn't fit stays on your cursor.
- [ ] Pick a stack up and, without letting go, drag it onto the box and release: the same drop.
- [ ] Drop onto a full machine: the action bar says "Nothing more fits in that machine"; the stack stays on the cursor.
- [ ] A Mekanism machine: the drop goes where its top side's configuration takes items. A side set to take nothing gives "That machine takes no items from above".
- [ ] The transmitter's FE goes down a little per drop that puts something in; a refused or full drop costs nothing.
- [ ] Drops work only in the Holo Grid screen, not in the popout or the pinned box.
- [ ] Hover a box that may not take the drop: no light and no "Drop:" line.
- [ ] A 1.28.0 server: the drop does nothing, and the stack stays on the cursor.

GameTests: `holo_inventory_drop_goes_in_as_a_hopper_above_would`, `holo_inventory_drop_needs_remote_range_power_and_the_link`, `holo_inventory_drop_needs_power_and_no_other_screen`.

## Holo Grid: the CURIOS box (2026-11-29, 1.29.0)
Setup: the pack (Curios installed), a player with a few curios worn (a ring, a necklace, a back item) and some slots empty.
- [ ] BUILD: the drawer has a CURIOS tile after INVENTORY (a grey column of slots). Without Curios (a test instance without it) there is no CURIOS tile.
- [ ] VIEW: the box has a small CURIOS tab on top and a grey panel of slots in Curios' order: worn items as items, empty slots with Curios' faint icon (ring, necklace, belt…). A narrow box shows one column; widen it and the slots spread into more columns.
- [ ] Make the box short: a scroll bar shows on the panel's right, and the mouse wheel over the box moves a row at a time.
- [ ] Hover a worn curio: its tooltip. Hover an empty slot: the slot's kind (for example "Ring"). "CLICK: CURIOS" shows at the bottom while the mouse is over the box.
- [ ] Click the box: Curios' own screen opens. Change a curio there, close it (Esc or E): you are back in the Holo Grid, and the box shows the change.
- [ ] Click the box while holding a stack in the INVENTORY box: the stack is back in your inventory, and Curios' screen opens with nothing on the cursor.
- [ ] From Curios' screen, open JEI's recipe view and come back, then close: still back in the Holo Grid. Die while Curios' screen is open (or let another mod's screen take its place): after respawning the Holo Grid does not open.
- [ ] A slot added or removed by an item or a command (for example `/curios add ring @s 1`) shows in the box within a moment.
- [ ] The popout and the pinned box show the box (no clicks there).
- [ ] A 1.28.0 server: the box comes back empty after a re-login.

GameTests: `holo_inventory_box_is_kept_in_a_saved_layout` (also keeps `curios`).

## Kits: the KITS tab's DELETE names the stamp (2026-11-29, 1.29.1, protocol 26 unchanged)
- [ ] In `/bsp admin`, KITS, pick a kit in the list. Admin B (or Server Utilities' panel) changes that kit and saves. Admin A presses DELETE, then SURE?: the red note "Changed elsewhere: look at it, then DELETE again", and the kit stays with B's change in the summary. DELETE, SURE? again: "Deleted".
- [ ] The same from the editor: open a kit with EDIT, let B change it, press DELETE, SURE?: the red note "Changed elsewhere: CLOSE and open it again", and the kit stays. CLOSE, EDIT again, DELETE, SURE?: "Deleted".
- [ ] In the editor, change something and press SAVE, then DELETE, SURE? at once: a DELETE press before "Saved" comes back does nothing; after it, DELETE, SURE? deletes the kit (it names the SAVE's new stamp).
- [ ] Nobody changes the kit: DELETE, SURE? deletes it as before, from the list and from the editor.
- [ ] Both notes fit on one line above the keys, clear of the kit count under the list.
- [ ] A client on 1.27.1 to 1.29.0 still joins (the protocol is unchanged).

GameTest: `kit_api_the_kits_tab_refuses_a_delete_of_a_newer_kit`.

## Kits: the kit api, part 5 (2026-11-29, 1.29.1, `BspKits.VERSION` 4)
- [ ] From Server Utilities' KITS tab (or a debug call to `BspKits.setItems`), send items with an unknown item id in the third row: the answer is `bad_item` with row 2. A bad icon answers row -1.
- [ ] A player takes a kit with an hour's cooldown: `records` shows `nextMs` an hour after `lastMs`. A once-only kit taken: -1. A kit with no cooldown: 0. A first-login grant row: -1.
- [ ] With MySQL on two servers, open the same kit's stamp on both (read it), then save a change on each within the same second (two debug calls, or two staff panels aimed at different servers): one change stands on both servers. The other server's log says its save "was not written: another server changed it first", and within a moment it shows the winning change too.
- [ ] The same with a delete on one server and a save on the other, the save first: the kit stays, with the save's change, on both; the deleting server's log has the warning.
- [ ] The other way round, the delete first: the kit is gone on both; the saving server's log has the warning.
- [ ] Stop MySQL for a moment, save a kit change (the log says it could not write a kit), start MySQL, and save another change to the same kit: it lands with no "not written" warning, and the other servers show it.
- [ ] A save on one server only, nobody else changing the kit: no warning, and the other servers show it as before.
- [ ] On a server where `/bsp storage migrate` has not run yet, a kit saved there still reaches the database (the check starts after migrate).

GameTests: `kit_api_bad_item_names_the_row`, `kit_api_records_say_when_a_kit_may_be_taken_again`, `kit_api_every_change_names_the_stamp_the_database_should_hold`, `kit_api_a_change_lost_in_the_database_takes_the_networks_copy`. The database's own check (`MySqlStore.kitWriteIf`, `kitDeleteIf`) has no GameTest: GameTests run without MySQL.

## Mob Chamber: HOSTILE and PASSIVE go by the mob's own kind (2026-11-29, 1.29.2)
- [ ] Build a Mob Chamber (at least 6 wide, 5 tall) in a jungle. On HOSTILE, the CHAMBER tab lists no ocelot, and none spawns over a few minutes.
- [ ] Switch to PASSIVE: the ocelot is on the list with the jungle's other animals, and no monster is.
- [ ] Switch to ALL: both lists, ocelot included.
- [ ] Set the difficulty to peaceful: on PASSIVE or ALL the jungle chamber lists and spawns its animals but no ocelot, and no monster.
- [ ] In plains, HOSTILE, PASSIVE and ALL list the same mobs as before.
- [ ] The recipe viewer's Mob Chamber page and the CHAMBER tab agree on which side the ocelot is on.

GameTests: `hostile_and_passive_go_by_the_mobs_own_kind`; `the_chamber_tab_gets_what_it_shows` reads the tab as in plains, so it no longer depends on the biome the test world puts it in.

## Teams: notes in the Team screen, and the invite card over the minimap (2026-12-08, protocol 27)
Setup: two players A and B on one server (and C on another server of the network for the last lines), JourneyMap installed with its minimap at the top right.
- [ ] A old client (protocol 26) is refused at join with the version mismatch message; the new client joins.
- [ ] A makes a team, opens the Team screen, INVITE, presses INVITE on B: a green strip at the foot of the view, "You invited B to <team>", for about 6 seconds. Nothing in A's chat.
- [ ] B accepts with the key: A's screen (still open) shows the amber or green strip "B joined the team" and B's row appears. Nothing in A's chat.
- [ ] B opens the Team screen and presses TEAM CHAT: the strip says team chat is on, and nothing goes to chat. Press it again: the strip says it is off.
- [ ] With the Team screen closed, B is kicked by A: B gets the removal as a chat line.
- [ ] A presses INVITE on a player who logs out first: a red strip (not online). A click on the strip makes it go away, and the INVITE key under it is not pressed.
- [ ] On MESSAGES and the ALLIANCE board the strip sits above the typing box; on SETTINGS above the pinned note; the typing box stays usable.
- [ ] Two notes quickly one after the other (A invites B, B declines at once): the newer replaces the older in the strip, and the older is in chat.
- [ ] A note that had its 6 seconds is not added to chat afterwards.
- [ ] A makes a team with a name already taken: a red strip above the CREATE key (the key fully visible and clickable).
- [ ] A removes B in SETTINGS: A's strip says "You removed B from the team" (no second "B was removed" line in chat or the strip). A hands the lead to C: A sees only the answer; other members get the news.
- [ ] With A's Team screen closed: B leaves, and A gets "B left the team" as a chat line.
- [ ] Team chat lines (`/t hello`, or with TEAM CHAT on) are chat lines whether the screen is open or not; the invite line with Accept and Decline is a chat line for the invited player.
- [ ] C (another server) is invited by A: A's strip says the invite went to C's server; C declines: A's open screen shows "C declined your invite".
- [ ] Invite B with JourneyMap's minimap at the top right: the TEAM INVITE card is drawn over the minimap's top left, fully readable, with the countdown and the keys. Answer it: the minimap is whole again.
- [ ] The same with an alliance invite (teal card) and two cards queued: both drawn over the minimap.
- [ ] With an invite card up, trigger NAUGHTY NAUGHTY (a refused steal-back): the card stays visible over the red tint.
- [ ] JourneyMap's minimap moved elsewhere, or JourneyMap removed: the card shows at the top right as before.
- [ ] F1 hides the card; an open screen (inventory) draws over it, as before.

GameTests: `team_screen_answers_and_team_news_come_as_notes_not_chat`, `the_leader_is_told_of_a_join_as_a_note_and_board_lines_stay_chat` (the HUD order and the strip are client-only and have no GameTest).

## Raid kits, extraction packs and the Raid Kit Shop (2026-12-09, Region Guard RG-C18, protocol 28)
Admin panel, KITS tab (the owner's pick 1A):
- [ ] Three chips sit over the list: KITS, RAID KITS, PACKS. KITS shows the normal kits as before (one row fewer in the list).
- [ ] RAID KITS, NEW RAID KIT: the kit editor opens with only Name, Icon, Description, Price with PIECES or COINS, and ON/OFF (no Given, Browser, Take, Servers, Ranks or Needs rows). FROM INVENTORY and FROM HAND fill the slots. SAVE: "Saved", and the kit is in the list with its price ("400 p" or "900 c").
- [ ] A raid kit holding a Shatter Coin, a totem or store credit is refused with a chat line saying why. So is one switched ON with no items; one switched OFF with no items saves.
- [ ] Pick a raid kit: its items, price with the currency chip, ON, and "Waiting for a raid now: N". EDIT, change the price, SAVE. DELETE asks SURE? first.
- [ ] PACKS: NEW PACK, type a name, set the slots with the arrows (shift: 5 at a time; it stops at 14 and 64), a price, SAVE. Pick another pack in the list: its fields fill in. DELETE asks SURE?.
- [ ] A moderator sees the lists but every key is greyed.
- [ ] On two servers with MySQL: a raid kit or pack saved on one shows on the other within a moment.

The Raid Kit Shop (the "Kit Vendor", owner's pick 2C):
- [ ] An admin places it from BSP-Core's creative tab: two blocks tall, facing the admin. A player can't break it; an admin breaking either half removes both.
- [ ] The words read crisp and the right way round from the front: RAID KIT SHOP on the crown, RAID / KITS on the side screen, BUY and CANCEL on the key strip, PACKS by the pickup bay. None is stretched or blurry, near or from a few blocks away, by day and night.
- [ ] Behind the window, the icons of the first six switched-on raid kits stand on the coils, the first kit top left; saving or switching off a kit changes them within a moment. The bottom half shows the pickup bay with its half-open flap, a pack crate and a duffel, the PACKS plate and three amber lamps, the vent grille and the feet.
- [ ] The item in the inventory and the hand looks like the machine.

The shop's screen (the owner's pick 19A):
- [ ] Right-click either half: the WAITING line, three kit cards (arrows top right for more), the pack strip with NONE (13 slots) first, and your pieces and coins at the bottom.
- [ ] Hovering a kit's item shows its tooltip and the amber "Raid kit: can't be extracted".
- [ ] BUY on a kit: the confirm panel names the kit and price, shows its items, and the red warning that leaving the server during the raid loses the kit and what it cost. BACK changes nothing. BUY again: the note says it waits, the card turns to BOUGHT · CANCEL, the WAITING line names it, and the pieces (or coins) drop.
- [ ] BUY a second kit: the panel says the first is paid back. After it, only the second is BOUGHT and the first kit's price is back.
- [ ] BOUGHT · CANCEL: the full price comes back (coins into the inventory, what doesn't fit at your feet).
- [ ] The same for packs. A kit you can't afford: a red note, nothing taken.
- [ ] Walk more than 8 blocks away with the screen open, press BUY: nothing happens.
- [ ] Switch servers on the network: the WAITING line still names your kit and pack.

With Region Guard's extraction mode (BSP-Core's side):
- [ ] At the raid's start the kit's items arrive with the amber tooltip line; the shop's WAITING line is empty afterwards.
- [ ] Try to put kit gear into a chest, a furnace, a crafting table, your 2x2 crafting grid, an ender chest, a machine, a Lead-Lined Chest, the safety deposit box, a trade or the Trade Post, a shop's Sell Here box: it stays with you each time, and the action bar says it goes into no container.
- [ ] Kit gear in a Curios slot stays worn.
- [ ] Leave the server during the raid: on any server you join next, no kit gear is in your inventory, armour, offhand, ender chest or Curios, and nothing is paid back.
- [ ] A season reset or a player reset: waiting raid gear is gone, with nothing paid back.

GameTests (batch `raid_kits`): `raid_kit_bought_with_pieces_waits_with_its_items_and_is_charged`, `raid_kit_bought_again_replaces_the_waiting_one_and_pays_it_back`, `raid_kit_cancel_pays_back_in_full_and_short_money_is_refused`, `raid_kit_in_coins_takes_coins_and_pays_them_back`, `raid_pack_bought_replaced_and_cancelled_with_refunds`, `raid_kit_free_and_switched_off_ones`, `raid_take_uses_up_kit_and_pack_together_with_marked_items`, `raid_put_back_over_a_new_purchase_pays_the_old_one_back`, `raid_put_back_twice_changes_nothing_and_pays_nothing`, `raid_kit_bought_keeps_its_items_when_the_admin_edits_or_deletes_it`, `raid_kit_lists_refuse_bad_kits_and_packs`, `raid_mark_is_read_from_the_tag_alone_and_inside_containers`, `raid_kit_items_are_removed_from_every_inventory`, `raid_kit_gear_goes_into_no_container_or_crafting_slot`, `raid_kit_gear_is_refused_by_every_sink`, `raid_gear_is_forgotten_by_a_player_reset_with_no_refund`, `raid_gear_saves_and_loads_unchanged`. Not covered by GameTests: MySQL and Redis (the `raid_waiting` table, the shared lists), Curios (not in the test setup), the screens and the renderer.

## Raid kits for staff tools (2026-12-09, 1.31.0, Region Guard RG-C19, protocol 28 unchanged)
Through BSP-Server Utilities' staff panel once it uses `BspRaidKits` VERSION 2 (BSP-Core's side):
- [ ] A raid kit made in the panel shows in the KITS tab's RAID KITS list, switched off and empty; the tab opens it in the editor and can fill it, switch it on and save.
- [ ] Edit a raid kit in the KITS tab, then save an older copy from the panel: the panel is told it changed meanwhile and nothing is overwritten. The same the other way round.
- [ ] Give a player a raid kit: if they are on that server, a gold chat line says staff gave it; the shop's WAITING line names it; BOUGHT · CANCEL pays nothing back for it.
- [ ] Give a raid kit to a player who already bought one: the bought one's price comes back (a gold line says so), and the gift waits.
- [ ] Cancel a player's kit with a refund, then a pack without: the first is paid back, the second not; each gives a gold chat line on that server.
- [ ] A player on another server of the network: the panel reads their kit and pack; a gift or cancel shows on their shop screen there within a moment.
- [ ] Set the base slots to 20 in the panel: every Raid Kit Shop's NONE card on every server says 20, and Region Guard lets 20 stacks out of a raid without a pack. Put it back: each server's config number again.
- [ ] The server log has one line for each change, naming the staff member.

GameTests (batch `raid_staff`): `raid_staff_kit_is_created_off_and_empty_and_named_by_the_rules`, `raid_staff_kit_fields_change_with_the_stamp_and_refuse_bad_values`, `raid_staff_kit_items_follow_the_raid_kit_rules_and_name_the_bad_row`, `raid_staff_kit_delete_names_the_stamp_and_bought_gear_still_waits`, `raid_staff_kit_with_items_this_server_cant_read_is_left_alone`, `raid_staff_pack_is_created_off_and_changed_within_its_slot_range`, `raid_staff_base_slots_are_set_for_the_network_and_put_back_to_the_config`, `raid_staff_list_events_tell_of_changes_here_and_heard_from_the_network`, `raid_staff_reads_a_players_gear_with_prices_stamps_and_items`, `raid_staff_cancel_with_or_without_a_refund_names_the_bought_stamp`, `raid_staff_cancel_of_a_coin_kit_owes_the_coins_until_the_settle`, `raid_staff_gift_is_free_replaces_with_a_refund_and_pays_nothing_back_later`, `raid_staff_gift_of_a_switched_off_kit_or_a_pack_and_what_cant_be_given`, `raid_staff_actions_wait_while_the_player_is_buying`. Not covered by GameTests: MySQL and Redis (a player on another server, the base slots on every server), the chat lines on screen, the staff panel itself.

## Raid kit gear in backpacks and danks (2026-12-10, 1.31.1, BSP-InventorySync RK-IS1, protocol 28 unchanged)
On a raid server with Region Guard's extraction mode, Sophisticated Backpacks, Dank Storage and BSP-InventorySync (BSP-Core's side):
- [ ] A raider with a backpack that has a pickup upgrade walks over raid kit gear dropped on a death: within a second it is in their inventory, not the backpack, and the action bar says it goes into no container. The same with a dank in pickup mode.
- [ ] With a full inventory, the gear the backpack picked up is dropped at the raider's feet within a second, still with its amber "Raid kit" line.
- [ ] A raider whose backpack holds raid kit gear leaves for a main server: the backpack arrives without it, and the server log says how many stacks were taken "(N from backpacks and danks)".
- [ ] The same with a dank in the inventory, a backpack in the ender chest, a backpack inside another backpack and a backpack in a shulker box: on the next server, none of them holds raid kit gear; your own things in them are all there.
- [ ] A raider who logs out during a raid with a backpack in their inventory (not the ender chest) and comes back within 10 minutes gets their raid inventory back with that backpack's contents as they were, kit gear included.
- [ ] A main server without Sophisticated Backpacks or Dank Storage: logins and logouts work as before, with no warning in the log.

GameTests (batch `raid_kits`): `raid_storage_removal_empties_kit_gear_in_every_carried_storage`, `raid_storage_logout_and_settle_remove_stored_kit_gear`, `raid_storage_kit_gear_is_pulled_out_of_held_storage`, `raid_storage_a_slot_that_refuses_the_change_yields_no_copy`, `raid_storage_upgrades_lose_kit_gear_and_pictures_are_no_gear` (on a stand-in storage, every run), `raid_storage_real_backpacks`, `raid_storage_real_danks` (against the real mods with `./gradlew runGameTestServer -PwithStorage=<the pack's mods folder>`, which uses its own world `run/world_storage`; skipped otherwise). Not covered by GameTests: Region Guard's held raid inventory, BSP-InventorySync's save and restore, pickup upgrades and dank pickup modes themselves, Curios (not in the test setup).

## Storage blocks (2026-12-12, 1.32.0, protocol 28 unchanged)
- [ ] In the creative tab, the nine storage blocks follow the raw ores. Each shows its own texture in the hand and placed, the same on every face: the three metal blocks as bevelled plates with a pressed panel and four rivets, the raw blocks as rounded lumps, Dirty Illyrium rust-flecked, Slag a dark grain with orange flecks, Carbon a near-black grain in a bevelled edge.
- [ ] Nine Tetrium Ingots in a crafting table make a Block of Tetrium; the block alone gives nine ingots back. Do the same for one other block of each kind (a raw block, Dirty Illyrium, Slag, Carbon). JEI shows both recipes on each block.
- [ ] A stone pickaxe breaks a Block of Tetrium without a drop; an iron pickaxe drops it. A Block of Illyrium drops only to a diamond pickaxe.
- [ ] A Block of Illyrium lights the area around it a little in a dark room (level 6, under a torch's 14).
- [ ] A beacon on a 3 x 3 base of Blocks of Tetrium (or Illyrium, or Magnatite) lights up; a base of Raw Tetrium blocks does not.
- [ ] Drop some items 4 blocks from a Block of Magnatite: within a few seconds they slide up against it. Items 7 blocks away do not move. A wall between the items and the block stops them.
- [ ] A Tetrium Crucible, Illyrium Crucible and Magnetic Centrifuge refuse their raw block, by hand and through a hopper.
- [ ] With Tinkers: a Block of Tetrium melts to 810 mB of Molten Tetrium in the smeltery, and a casting basin under 810 mB gives the block back. A Block of Raw Illyrium does not melt.

GameTests (class `StorageBlockGameTests`): `storage_blocks_craft_from_nine_and_back`, `machines_refuse_storage_blocks`, `storage_blocks_tags_and_light`, `storage_blocks_melt_to_nine_items_worth`, `magnatite_block_pulls_items_within_five_blocks`, `magnatite_block_without_a_tick_arms_one_on_a_random_tick`; `molten_recipes_load_only_with_their_mods` now counts 32 Tinkers and 20 Thermal recipes. Not covered by GameTests: textures, the beacon itself, the smeltery and casting basin (read from the recipe files only), hoppers into the machines.

## Filters stack (2026-12-16, 1.33.0, protocol 28 unchanged)
- [ ] Craft or take 16 Iron, 12 Diamond, 8 Netherite and 4 Illyrium Filters: each tier fills one slot to that number and no further.
- [ ] Put 12 Diamond Filters in an Illyrium Refinery's filter slot by hand: all twelve go in. Shift-click and a hopper or pipe into the Item Hatch do the same.
- [ ] Run the Refinery for 20 dust (default `filterUses`): the slot shows 11 filters, and their tooltip reads "Refinements left: 20 / 20" with "10 more behind it" under it. The refinery's filter lamps follow the top filter's wear.
- [ ] Take a part-worn stack out and put it next to fresh Diamond Filters in your inventory: they stay in separate slots. Two single filters worn the same amount also stay apart. A single fresh filter shows only the single-filter line ("Refinements left: 20 / 20").
- [ ] Lower Diamond in `refinery.filterUses` below a loaded stack's wear and reload: the top filter comes off and the Refinery carries on with the rest.
- [ ] The guide book's Illyrium entry has a "Stacks of filters" page after the Diamond Filter recipe, and the pages after it still fit.

GameTests (class `FilterGameTests`, batch `filters`): `filters_stack_to_16_12_8_and_4`, `a_stack_in_the_refinery_wears_only_its_top_filter`, `an_illyrium_stack_wears_one_filter_at_a_time`, `worn_filters_never_stack_with_another_filter`, `a_top_filter_past_its_uses_comes_off_so_the_rest_carry_on`. Not covered by GameTests: the tooltip, the refinery's lamps, hand and hopper insertion into a formed refinery.

## Dimensional Core and Teleport Core (2026-12-16, 1.33.0, protocol 28 unchanged)
- [ ] In the creative tab, the Dimensional Core and Teleport Core follow the Illyrium Processor. The Dimensional Core is a teal eye-like sphere with a dark pupil in a purple rim; the Teleport Core is the same with a pale blue ring round it.
- [ ] Craft a Dimensional Core: Illyrium Ingots in the corners, Eyes of Ender on the edges, an Illyrium Processor in the middle. JEI shows the recipe.
- [ ] Craft a Teleport Core: Charged Magnatite Ingots in the corners, Charged Resonance Crystals top and bottom, Shulker Shells left and right, a Dimensional Core in the middle.
- [ ] The guide's Machine Parts entry has a "Cores" page and both recipes after it, and nothing overflows.

GameTests (class `RiftChestGameTests`, batch `rift_i`): `dimensional_and_teleport_cores_craft_from_their_recipes`. Not covered: the textures, JEI, the guide.

## Rift Chest, part 1: the chest and the team store (2026-12-16, 1.33.0)
- [ ] In the creative tab the Rift Chest follows the Lead-Lined Chest, then Rift Slot Upgrades I to III. Placed, the chest is the Core Panel look: a Magnatite frame with dark ender-textured panels (pale studs, dashed lines), a stepped lid with a glass dome, hinge barrels at the back, a latch with a teal eye, and three lights under the latch.
- [ ] In the dome the Dimensional Core turns and bobs with a ring of lilac motes; a teal seam glows under the shut lid; at night these glow while the rest is lit like a normal block.
- [ ] Open it on a team: the lid lifts with the ender chest's sound, the screen reads "Rift Chest · <team>" with 27 slots and the inventory below. Close it: the lid lowers.
- [ ] A teammate opens another Rift Chest on the same server: both screens show the same items, and a change on one shows on the other at once.
- [ ] With no team, right-click: "Make a team to use a Rift Chest. A team of one is fine." and nothing opens.
- [ ] A Shatter Coin, a Shatter Totem and a raid kit item will not go into a slot by click or shift-click, nor a shulker box holding one.
- [ ] A hopper under the chest pulls nothing; a comparator next to it reads 0; Jade shows no inventory.
- [ ] Break the chest with items in the store: only the chest (and any fitted adapters) drops. Place it again: the items are there.
- [ ] Use Rift Slot Upgrade II first: "Use Rift Slot Upgrade I first." and it is kept. Use I, then II, then III: each adds a row (36, 45, 54) and is used up; an open screen closes and reopens with the new rows.
- [ ] Leave a screen open without clicking for 5 minutes: it closes.
- [ ] Disband the team with items in the store, make a new team with the same leader: the items are there.
- [ ] The left light is lit while the server is connected to the database; the middle light is amber while anyone on the team has the store open.
- [ ] **Network (MySQL live test):** open the store on one server; a teammate on another server gets "in use on <server> by <name>"; close it, and the other server opens it with the same items. Stop a server with the store open: after at most `holdSeconds` (60) the store opens elsewhere.
- [ ] Raid spill: with a teammate's totem being stolen, break a team chest: one stack of the store drops; break four: three stacks drop in all.

GameTests (class `RiftChestGameTests`, batches `rift_a` to `rift_m`): the store, holds, queue, disband wait and season reset (EC-1); the cores' recipes (EC-2); `rift_chest_offers_nothing_to_pipes_or_comparators`, `rift_chest_screen_shows_the_live_store_and_refuses_forbidden_items`, `rift_slot_upgrades_go_in_order`, `rift_chest_broken_in_a_steal_spills_a_stack_three_at_most` (with a simulated steal). Not covered by GameTests: the model, renderer and screen, the lid, the lights, the MySQL path, a real steal.

## Rift Chest, part 2: the log (2026-12-16, 1.33.0, protocol 29)
- [ ] The screen has ITEMS and LOG keys on the right, ITEMS lit. Put a stack in and take some out, then press LOG: the store's slots give way to lines, newest first: a teal "+" with the item's icon, how many and what, then your name and "now"; an amber "-" for the take.
- [ ] A teammate on the same server with LOG open sees your put appear without reopening. Lines get older: "2m", "1h", "3d".
- [ ] With more lines than fit, the ▲ ▼ keys page through them ("1 / 3" under them). ITEMS brings the slots back.
- [ ] A raid spill (part 1) shows as a red "!" line with "Raid".
- [ ] The log survives closing, the server restarting, and (network) opening on another server.

GameTests: `rift_log_records_puts_and_takes_from_the_screen` (`rift_n`), `rift_log_keeps_the_last_hundred_and_survives_saving` (`rift_o`); the spill test checks three SPILL lines. Not covered: the LOG view's drawing and paging.

## Rift Chest, part 3: item ports (2026-12-16, 1.33.0, protocol 29)
- [ ] Right-click a Rift Chest's left side with a Rift Item Adapter: a square Coupling Socket port appears on that face (Magnatite flange, teal collar, four teeth), and the adapter is used up. On the top or the front the adapter is kept and a line says ports go on the left, right, back or bottom. On the bottom the port sits centred under the chest.
- [ ] Place a Mekanism logistical transporter (or an XNet connector, an Ender IO conduit, a hopper) against the port yourself: it connects, the strip turns green, and items it pushes go into the team store. The LOG shows "+ 64 Iron Ingot  <you>'s pipe".
- [ ] Set the same pipe to pull from the port: nothing comes out. An AE2 storage bus or RS external storage on the port lists nothing.
- [ ] A player off your team places a pipe against a port: its strip turns red and nothing goes in. Replace your own pipe with a gadget or by a machine: red.
- [ ] Sneak-right-click a port with an empty hand: the adapter comes back. Break the chest with ports fitted: the adapters drop with it.
- [ ] (Network) open the store on another server, then pipe items in here: the right light blinks; close the store there: within 5 seconds the items are in the store and the light stops.

GameTests: `rift_item_port_takes_only_a_teammates_pipe_and_gives_nothing` (`rift_p`), `rift_ports_go_on_the_sides_and_come_back` (`rift_q`). Not covered: the port model and strip. Real pipe mods: part 7.

## Rift Chest, part 4: tanks (2026-12-17, 1.33.0, protocol 29)
- [ ] Use a Rift Capacity Upgrade I before any tank: "Your team's store has no tank yet" and it is kept. Use Rift Tank Upgrade II before I: "Use Rift Tank Upgrade I first."
- [ ] Use Tank Upgrade I, then open the chest: a tank shows to the right of the store (the keys move right), with a bucket slot and two small icons (an arrow pointing up, a padlock) under it. The upgrade closes any open screens of the team. Upgrades II and III add the second and third tank.
- [ ] Put a water bucket in tank 1's slot: the tank fills by a bucket (blue, with the water texture) and the slot holds an empty bucket. Hover the tank: "Water", "1,000 / 32,000 mB".
- [ ] Click the arrow (it turns amber and points down, OUT) and put an empty bucket in: it comes back full. A stack of empty buckets puts only one in the slot. A Mekanism tank or a Portable Tank works the same.
- [ ] Fill tank 2 with lava while tank 1 holds water. Lock tank 1 (padlock amber), empty it with OUT, switch to IN and try a lava bucket: refused, the bucket stays in the slot.
- [ ] Capacity Upgrades I to III: hover shows 64,000, 128,000 and 256,000 mB.
- [ ] Close the screen with a bucket in a slot: it comes back to your inventory. Log out with one in a slot: it drops where you stood. A teammate's open screen shows your fluid changes at once.

GameTests: `rift_tank_and_capacity_upgrades_go_in_order` (`rift_t`), `rift_bucket_slots_pour_in_and_out_and_lock_keeps_the_fluid` (`rift_u`). Not covered: the tank column's drawing and tooltips. Fluid moves are not in the LOG.

## Rift Chest, part 5: Fluid Adapter and Wave Plasma (2026-12-17, 1.33.0, protocol 29)
- [ ] Craft a Rift Fluid Adapter (the Item Adapter's recipe with two Buckets for the Hoppers). Fit it on a chest's side: a blue square port. On the top or front: refused with the usual message.
- [ ] With Tank Upgrades I, II and III used (tank 3 stays empty for the plasma steps), place a Mekanism mechanical pipe (or a Thermal fluid duct) against the Fluid Adapter and pump water into it: tank 1 fills (an open screen shows it within a second). Pump lava too: it goes to tank 2. Pull from the pipe instead: nothing comes out, and the pipe shows no tank contents.
- [ ] A friend not on your team places a pipe against another Fluid Adapter: nothing goes in; its strip is red.
- [ ] Right-click the Fluid Adapter: a small screen with six cells and your inventory. Pick up a water bucket and click cell 1: the cell shows water. Now pump lava: refused. Click the cell with an empty hand: cleared, lava goes in again. Hover a cell: what it holds and what a click does. A player off the team clicking it opens their own team's store, as from any side.
- [ ] Sneak and right-click the Fluid Adapter with an empty hand: it comes back; fit it again and its filters are empty.
- [ ] A Plasma Cable from a totem's Plasma Interface run to the Fluid Adapter: the cable joins the port (it does not join an Item Adapter or a bare side). A Plasma Interface, repeater or valve pressed straight against the Fluid Adapter feeds nothing. Plasma fills the first empty tank; hover shows "Wave Plasma". Tank Extractors, other mods' pipes and an OUT bucket get none of it.
- [ ] Put a Power Cell in the plasma tank's slot with the arrow on OUT: it charges at once (its bar fills) and the tank drops by as much. With IN, or in a tank of water, the cell just waits in the slot. Hover the arrow on a plasma tank: the OUT and IN lines speak of Power Cells and Plasma Cables. A cell with stamped powers keeps them.
- [ ] Two servers: open the store on server A, pump water and run plasma into a chest on server B: the right light on B blinks. Close the screen on A: within seconds the water and plasma arrive in the tanks, at most 32 buckets of each fluid having waited.

GameTests: `rift_fluid_port_takes_a_teammates_pipe_through_its_filters_and_gives_nothing` (`rift_v`), `rift_fluids_and_plasma_wait_while_the_store_is_held_elsewhere` (`rift_w`), `rift_plasma_goes_out_only_into_a_power_cell` (`rift_x`), `rift_plasma_cable_run_fills_a_fluid_adapter` (`rift_y`), `rift_fluid_port_needs_a_cable_and_room_and_its_own_kind` (`rift_z`). Not covered: the filter screen's drawing, the two-server queue with MySQL. Real pipe mods: part 7.

## Rift Chest, part 6: final looks and Jade (2026-12-17, 1.33.0, protocol 29)
The page `tools/preview/rift_chest_final.html` (written by `tools/gen_rift_chest_preview.py` from the mod's own model and texture files) shows what to expect.
- [ ] Place a chest facing each of the four ways, in daylight and in a dark room. The body: a Magnatite frame with dark ender-textured panels on the front and both sides (pale studs, dashed lines), a base slab, two round grey-blue hinge barrels on a purple pin at the back, centred on the lid's hinge, lighter along the top with two groove rings. Nothing is black with a block above the chest, a wall behind it, or both a block above and a wall in front. The outline when you look at it takes in the glass dome; a block placed on top of the chest covers the top of the dome, and the lid swings up into it (expected, as the dome stands above the block).
- [ ] The lid: a stepped lid with a latch across the seam (purple, with a teal eye), a teal seam glowing under it while shut. On the upper step a round dark base with a purple lip, a teal ring glowing on it, and a glass dome in three steps with the Dimensional Core turning and bobbing inside it, ten lilac motes circling it. In the dark room only the teal parts, the core, the motes, a lit team light and the port strips glow.
- [ ] The three round lights under the latch, as you face the chest: the left steady teal while the chest reaches the store, the middle amber while anyone on the team has the store open, the right blinking while piped items or fluids wait on this server. Unlit, they are dark teal.
- [ ] Open the chest: the lid swings up on its hinge with the dome, the inside stays dark with dark teal specks and a bright teal rift glows across it; the eye and the dome's ring turn pale. Close it: the rift goes out and the seam lights again.
- [ ] Fit an Item Adapter on the left and a Fluid Adapter on the right, one on the back and one on the bottom: each is a square socket (Magnatite flange, stepped collar teal for items and blue for fluids, four purple teeth), the fluid one with a blue membrane in the socket, two pale square ripples on it; a strip under each is green while it takes and red while it refuses. The bottom port hangs centred under the base.
- [ ] In the inventory and creative tab the chest shows its dome with the core in it, inside the slot. The upgrade and adapter icons are the purple-rimmed cards; the two cores are the Illyrium eyes.
- [ ] With Jade, look at a teammate's chest: "Team: <name>", "Store: 27 slots" (or "Store: open the chest to show it here" while this server knows nothing of the store yet: nobody has had it open here and nothing was delivered to it here since the server started), a line per tank ("Tank 1: Water, 2,000 / 32,000 mB", "(locked)" when locked, "Tank 2: empty, 32,000 mB", or "Tank 2: empty, locked to Water, 32,000 mB"). Once nobody on this server has the store open, the line reads "Store: 27 slots, as last seen on this server", and "Items or fluids wait on this server to go in" while the right light blinks. Look at a port: "Item port: taking (placed by a teammate)" (or "nothing attached", or "refusing (not placed by a teammate)"); on a Fluid Adapter also "Filters: Water" or "Filters: none, any fluid".
- [ ] A player off the team looking at the same chest sees only the team and the port line, never the store, tanks, queue or filters. A chest whose team was disbanded says "No team".

GameTests: `rift_jade_shows_the_store_only_to_its_team` (`rift_jade`). Not covered: the model, renderer and icons in a game client (see the page above), Jade's own drawing.

## Rift Chest, part 7: the pack's pipes and networks (2026-12-17, 1.33.0, protocol 29)
`./gradlew runGameTestServer "-PwithPipes=<the pack instance's mods folder>"` loads the pack's own Thermal Dynamics (with CoFH Core and Thermal Foundation unless `-PpackMods` loads them), Ender IO, AE2 (with GuideME), Refined Storage, XNet (with McJtyLib and RFTools Base), Integrated Tunnels (with Integrated Dynamics, Cyclops Core and Common Capabilities), Entangled (with SuperMartijn642's Core and Config libraries) and Create, in a world of its own (`run/world_pipes`). Mekanism is loaded in every dev run. `-PpackMods` also loads the pack's Mezz Config, which the pack's JEI (15.75 and later) needs; without it `-PpackMods` did not start. The two flags work together (`-PpackMods` then supplies CoFH Core and Thermal Foundation). Without `-PwithPipes` the tests below that need those mods pass as skipped and say so in the log.

Most tests build the mod's own blocks against a Rift Chest's ports (pipes, ducts, conduits, buses and connectors placed by a teammate the way a player places them; controllers, energy cells and the Entangled Block set directly) and set them to pull out, with the same build beside it against a vanilla chest (or a Mekanism tank for fluids). The beside build must move something first, so a test never passes because the mod did nothing; then the store must still hold all of its 64 iron, 20 diamonds and 8,000 mB of water, with no take in its log, and nothing of it anywhere else.

- [ ] In the pack, bind an Entangled Block to a Rift Chest with the binder: it says the block is bound, but Jade shows "Invalid block" and a hopper under it gets nothing. Bound to a vanilla chest, it passes the chest's items through.
- [ ] A Mekanism logistical transporter set to pull from an Item Adapter (configurator) moves nothing; a mechanical pipe set to pull from a Fluid Adapter moves nothing. A transporter pulling from another chest into an Item Adapter fills the store.
- [ ] An AE2 storage bus, and Refined Storage external storages (one set to fluids on the Fluid Adapter), you placed on an Item Adapter and a Fluid Adapter: the terminal lists nothing of the store, and asking for the store's items or fluids gets none. Items put into the network may go into the store through the bus (it is your own block on the port); none come back out.
- [ ] An XNet item channel with an extract connector on an Item Adapter moves nothing. An Ender IO item or fluid conduit set to extract on a port, with redstone control on always active, moves nothing. A Thermal fluid duct with a servo on a Fluid Adapter drains nothing.
- [ ] A Create andesite funnel on an Item Adapter set to pull, and a chute under a bottom Item Adapter, take nothing. A contraption carrying a Rift Chest past a Portable Storage Interface: the interface moves nothing out of it.
- [ ] Integrated Tunnels: an item or fluid importer part on a port takes nothing.

GameTests (class `RiftPipeGameTests`, one batch each): `rift_chest_is_not_an_entangled_target` (`rift_pipes_tag`, no mods needed), `rift_entangled_block_cannot_reach_the_chest` (`rift_pipes_entangled`), `rift_mekanism_transporters_put_in_and_pull_nothing_out` (`rift_pipes_mek`, every dev run: a transporter fills the store with dirt, with a pipe line in the log), `rift_mekanism_pipes_fill_and_drain_nothing` (`rift_pipes_mek_fluid`, every dev run), `rift_create_funnels_chutes_and_contraptions_take_nothing` (`rift_pipes_create`), `rift_refined_storage_external_storage_sees_and_takes_nothing` (`rift_pipes_rs`), `rift_ae2_storage_bus_sees_and_takes_nothing` (`rift_pipes_ae2`), `rift_xnet_extract_channel_gets_nothing` (`rift_pipes_xnet`), `rift_thermal_servo_drains_nothing` (`rift_pipes_thermal`), `rift_ender_io_conduits_extract_nothing` (`rift_pipes_enderio`), `rift_integrated_tunnels_storage_view_is_empty` (`rift_pipes_tunnels`). Not covered: Integrated Tunnels is checked through the storage view its parts read (Common Capabilities over the port's handler), not a placed importer part (those need variable cards); XNet checks items only; the Entangled Block is bound by a direct call, not with the binder; Create contraptions are checked through Create's own mount call for the chest, not a moving contraption; PneumaticCraft, Industrial Foregoing, Cable Tiers, Functional Storage, Sophisticated Storage and Laser Bridges are not loaded by `-PwithPipes`. 820/820 GameTests twice with `-PwithPipes`, and once without (the tests of the mods it loads pass as skipped). Nothing here has been seen in a client.

## Rift Chest, part 8: JEI and EMI pages, the guide (2026-12-17, 1.33.0, protocol 29)
- [ ] In JEI, press U (uses) or R (recipe) on the Rift Chest: an information page describes the team store, what it refuses, ports, raids and the log. The Rift Item Adapter and Fluid Adapter share one page; all nine Slot, Tank and Capacity Upgrades share one; the Dimensional and Teleport Cores share one. EMI shows the same pages.
- [ ] Open the guide book's "The Rift Chest" entry: the pages read Sharing, What it keeps, More slots, The log, Lights, Tanks, IN, OUT and LOCK, Ports, Taking a port off (with the Entangled line), Fluid ports, Fluid filters, Wave Plasma, When a team ends, then the recipes. No page runs over.

GameTests: `rift_info_pages_name_real_items_and_have_text` (`rift_info`: every JEI/EMI information page has its text and names items that exist, and every Rift Chest item and both cores have a page). 821/821 GameTests with `-PwithPipes` and without. Not covered: JEI's and EMI's own drawing of the pages.

## Rift Chest, part 9: after the line audit (2026-12-17, 1.33.0, protocol 29)
- [ ] Put a Shatter Coin (or a raid kit sword) in a Sophisticated Backpack, then try the backpack in a Rift Chest by click, shift-click and a pipe: refused each way. A backpack of bread goes in. The same with a dank holding a coin.
- [ ] Open the LOG view while a pipe feeds the store: the newest pipe line appears within a second. Names and item names that are too long end in "..." at full size; the age stays in its own column at the right.
- [ ] Look at the chest: the outline takes in the glass dome, and clicking the dome opens the chest. Stand on the chest: you stand on the lid, not on the dome.
- [ ] Light: a chest with a block on top and a wall in front is not drawn black.
- [ ] **Network (MySQL live test):** keep a pipe feeding a team's store with a screen open for three minutes: the screen stays open and the store keeps everything (the hold is renewed while writes keep coming). Stop the database for two minutes with a screen open, take items out, start it again: the screen stays open and the store keeps what you left in it (nothing taken comes back).
- [ ] **Network:** a teammate on server B has the store open; the leader on server A disbands and makes a new team at once: B's screen closes, and the new team's store holds what B left in it (it may take a few seconds to arrive).

GameTests: `rift_hold_is_renewed_while_a_write_is_under_way` (`rift_audit_a`), `rift_hold_past_its_time_is_its_holders_until_another_server_takes_it` (`rift_audit_b`), `rift_disband_writes_an_open_store_and_reclaim_waits_for_a_hold` (`rift_audit_c`), `rift_store_refuses_forbidden_items_kept_in_a_backpack` (`rift_audit_d`, with a stand-in storage item). Each failed with its fix undone. 825/825 GameTests twice (once with `-PwithPipes`). Not covered: the MySQL path (no database in GameTests), the screen and outline in a client.

## Rift Chest, part 10: the staff api (2026-12-17, 1.33.0, protocol 29)
These need BSP-Server Utilities' staff panel tab (not built yet; see the vault note "BSP-Core - Handoff for BSP-Server Utilities (Rift Chest)"). Until then the GameTests below are the check.
- [ ] The panel lists every team's Rift Chest: slots used of slots, tanks, "open on <server> by <name>" while a teammate has it open, and a disbanded team's waiting store with its old leader and the end of the wait.
- [ ] Open one team's chest in the panel: the slots match the chest in game (counts, names, enchantments), the tanks and upgrades match.
- [ ] Give a team 5 apples while nobody has the chest open: they appear in the chest; the LOG shows a +, the apple icon, "5 Apple", then "<staff> (staff)" in amber at the right. Try while a teammate has it open: refused, naming them.
- [ ] Take items out to a player: they leave the chest and reach the player at their next login (any server). Delete a stack: it is gone.
- [ ] Change the chest in game after the panel read it, close it, wait two seconds, then try a change from the panel: refused as out of date; re-read and it works.
- [ ] Raise the Tank Upgrade to 1, set tank 1 to 5 buckets of water, then empty it. Raise and lower the upgrades: lowering below filled rows, past a tank with fluid, or below what a tank holds is refused.
- [ ] **Network:** cut one server off from the database for a minute with a player in the chest there; a staff change from the panel on another server is refused as in use by that server.

GameTests: `rift_staff_lists_and_reads_every_store` (`rift_staff_a`), `rift_staff_change_is_refused_while_open_or_stale` (`rift_staff_b`), `rift_staff_puts_and_takes_items_with_staff_log_lines` (`rift_staff_c`), `rift_staff_sets_tanks_and_upgrades` (`rift_staff_d`), `rift_staff_take_owes_nothing_unless_written_and_holds_past_their_time_refuse` (`rift_staff_e`), `rift_staff_change_waiting_behind_a_take_is_answered_on_a_reset` (`rift_staff_f`). Not covered: the MySQL list query (`MySqlStore.riftList`), the panel, the amber LOG line's drawing.

## Relocation, part 1: the move engine (2026-12-17, 1.34.0, protocol 29)
An admin command drives the engine on its own: `/bsp relocation test <x1 y1 z1> <x2 y2 z2> <dx> <dy> <dz>`. Vanilla blocks only.
- [ ] Build a small base: a double chest and a chest full of items, a furnace smelting, a hopper feeding a chest, a water source spreading in a basin and lava in a glass cell, a door, a bed, a piston held out by a redstone block, tall grass, a sign with text, a banner with a pattern, a lever powering dust, a repeater and a lamp, an item frame with an item, a pig and an armour stand. Drop an item on the floor. Move the whole box 20 blocks away with the command. Everything arrives as it was: chests full, the furnace still smelting from where it was, the hopper still feeding, the water settles in its basin, the pairs whole, the sign and banner unchanged, the lamp lit, the frame on its wall with its item, the pig and stand moved. The dropped item stays where it was. The old place is air and nothing lies on the ground.
- [ ] The landing and the old place light correctly: no dark patches inside the moved base, no glowing air where it was. Watch from outside both places, and walk in: the blocks you see are the real ones (break one, open a chest).
- [ ] Stand inside the box when you run the command: you go with it, facing the same way.
- [ ] Set `relocation.blocksPerTick` to 64 and move a box of about 20 by 10 by 20: while it runs, breaking a block, placing one, opening a chest or pressing a button in either place does nothing; TNT lit beside the box leaves the box whole; a piston outside pushing into it does not move. Afterwards the same things work again.
- [ ] Refusals: a box holding a modded block or bedrock; a landing with stone or a chest in it (grass and water are fine); a landing that overlaps the box; a box over 256 a side; a landing in chunks nobody is near. Each says why and changes nothing.
- [ ] A big move: 64 by 64 by 64 of mixed blocks with chests, `blocksPerTick` at 8192. Watch `/forge tps` (or spark) while it runs: the server stays near 20 TPS. The finishing message gives the slowest whole server tick.
- [ ] Stop the server while a move with a small budget is running: the log says it finishes the move at once; after the restart the base is whole at the landing and the old place is air.

GameTests (class `RelocationMoveGameTests`, batch `relocation_move`): `relocation_chest_arrives_full`, `relocation_furnace_keeps_progress`, `relocation_hopper_keeps_cooldown_and_items`, `relocation_fluids_move_and_settle`, `relocation_pairs_stay_whole` (door, bed, extended piston, tall grass), `relocation_sign_and_banner_keep_their_looks`, `relocation_redstone_keeps_power_and_ticks`, `relocation_entities_go_drops_stay`, `relocation_frozen_box_cannot_be_broken` (a player's break in both places, an explosion, a piston); and `relocation_big_box_keeps_to_the_budget` (batch `relocation_timing`: 64 x 64 x 64 with 512 chests, no tick over the budget, the timing in the log as "RL-1 timing"). 841/841 GameTests twice. Not covered: anything a player's client shows (block and light updates reaching players, frames redrawn at the new place), players moving (test players are not in the world), the server stopping mid-move, and other mods' blocks.

## Relocation, part 2: backups, journal and restore (2026-12-17, 1.34.0, protocol 29)
Moves are still driven by `/bsp relocation test`. Backups are in `<world>/bsp_core/relocations/<id>/` (`origin.nbt.gz`, `landing.nbt.gz`, `journal.json`).
- [ ] Move a small base (a chest with items, a furnace, a door, a pig) onto a landing with grass on it. `/bsp relocation list` shows the move as DONE with its id; `/bsp relocation info <id>` shows who, from where to where, the blocks counted, the most common blocks and the steps. The folder holds the three files.
- [ ] `/bsp relocation restore <id>`: the base is back where it stood with its chest full, the pig back, the landing's grass back, nothing on the ground. A second restore of the same id is refused ("already restored").
- [ ] Move again, then: place a block at the landing where the move left air, swap one moved block for another, mine one moved block, take some items out of the moved chest, and build a block at the old place where a moved block stood. Restore: your new blocks stay, the swapped and mined places stay as they are, the block at the old place stays and its moved block stays at the landing, the chest comes back with what was left in it, and the restore message lists the places it left alone.
- [ ] With `blocksPerTick` at 64, start a move of about 20 by 10 by 20 and kill the server process partway (not `/stop`). After the restart: the log warns that the move did not finish; an admin joining is told in red; both places can't be broken or used; `list` shows the move in red. `restore` puts the base back whole at the old place and the landing clear, with no copy of anything; the places work again afterwards.
- [ ] Do the same, but `/bsp relocation forget <id>` it: refused without `confirm`; with `confirm` the backup is deleted and both places are free as they are.
- [ ] `/stop` during a move: the move finishes first (log line), and after the restart nothing is frozen.
- [ ] A moderator who is not an admin can use `list` and `info` but not `restore`, `forget` or `test`.
- [ ] A restore refuses while a move holds either place, and a new move into a place a stopped move holds is refused.

GameTests (class `RelocationBackupGameTests`, batch `relocation_backup`): the engine is stopped as a dead server would leave it, then the start-up check runs and a restore from the files alone puts both places back exactly, the chest and furnace full, one pig, nothing on the ground, the journal RESTORED and a second restore refused: `relocation_restore_after_captured`, `relocation_restore_partway_through_place`, `relocation_restore_after_placed`, `relocation_restore_after_entities`, `relocation_restore_partway_through_clear`, `relocation_restore_after_cleared`, `relocation_restore_after_done`, `relocation_restore_after_an_error` (the engine throws partway through building). Also `relocation_restore_keeps_later_changes`, `relocation_failed_backup_changes_nothing`, `relocation_backup_files_hold_both_places`, `relocation_running_move_refuses_restore`, `relocation_old_backups_are_deleted` (and a journal stopped mid-write is marked failed). The RL-1 tests delete their backups when they pass, since the test world is kept between runs. 854/854 GameTests twice. Not covered: a real crash (the tests stop the engine in place instead), a restore that is itself stopped partway (it is run again from the world as it stands), the admin join message, and the commands' permissions.

## Relocation, part 3: BSP-Core's own blocks (2026-12-17, 1.34.0, protocol 29)
Moves are still driven by `/bsp relocation test`, which now takes BSP-Core blocks as well as vanilla ones.
- [ ] Build a working base round an owned Shatter Totem with Output, Harvest and Anchor upgrades, a look and a friend on its access list: an extractor under it, an interface, a run of cables to a projector base and a Totem Projector with chunks picked, a formed Plasma Tank with plasma in it, a Decoy Totem on a power base, a Compass Tuner, a Coin Vault with coins, a Remote Transmitter, a crucible or refinery, a Coin Factory, a Rift Chest with an adapter and a pipe, and a chest tagged with the Machine Tagger. Mine a BSP ore near the totem so Harvest waits on it, and note the owner's score. Move it all 40 blocks. Everything works at the landing as before: the totem's screen shows the same owner, tier, upgrades, look, access and coating; the projector base fills; the tank is formed with the same plasma; the projector's chunks are held round the new place, laid out as before (the chunk screen); the decoy fools a compass at the new place; the tuner, vault (coins and interest), transmitter, machines and factory work; the Rift Chest's pipe still feeds the store; the Holo Grid shows the tagged chest at its new place; Harvest regrows the mined ore at the landing's spot; the score is unchanged. Nothing is left in the ledgers at the old place (`/bsp totem` lists, the chunk screen, the tracker grid).
- [ ] Ores that moved with the box do not show up as mined for Harvest.
- [ ] An Accelerator linked to a Decelerator far away: move the Accelerator's base alone. The Decelerator still receives plasma, and its Link Card names the new place. Then move the Decelerator alone: the Accelerator still lists it.
- [ ] Refusals, each with its reason and nothing changed: a box with a Market Stall, Bank, Trade Post, Anti Totem or Demo Totem in it; a box that cuts a formed Plasma Tank, a crucible or the Accelerator's ring; a box or landing within 150 blocks of a totem being stolen (and the stolen totem's own box).
- [ ] Restore the move (`/bsp relocation restore <id>`): the totem's ledger row, chunk holds, decoy, tuner, vault, transmitter, forge pour and tracker tag are back at the old place and none is left at the landing; the score is unchanged.
- [ ] Kill the server partway through a move of a base with a totem and a projector (small `blocksPerTick`); after the restart, restore it: the totem's chunk picks are still there and the totem is listed once, at the old place.

GameTests (class `RelocationBspGameTests`, batch `relocation_bsp`): `relocation_totem_keeps_owner_upgrades_score_and_harvest` (owner, tier, upgrades, ledger row, score, the chunk ledger, a Harvest spot moved, an ore in the box not counted, `TotemEvent.Moved`), `relocation_plasma_run_still_delivers`, `relocation_formed_tank_arrives_formed_and_full`, `relocation_chunk_holds_follow_totem_and_projector`, `relocation_ledgers_follow_and_come_back` (decoy, tuner, vault, transmitter, factory, forge pour, tracker tag; then a restore), `relocation_stopped_before_building_keeps_ledgers_home`, `relocation_link_left_behind_follows`, `relocation_refuses_admin_blocks_and_cut_multiblocks`; and `relocation_refuses_near_a_steal` (batch `relocation_steal`). 863/863 GameTests twice. Not covered: crucibles, refineries, the Coin Factory and the Rift Chest working after a move (they go as ordinary block entities, untested), the Coin Factory and Totem Forge ledgers with the real multiblocks (the test stands a block in for them), an Accelerator linked to a Decelerator in another world, a moved Decelerator with its Accelerator left behind, and anything a player's client shows.

## Relocation, part 4: Refined Storage (2026-12-17, 1.34.0, protocol 29)
- [ ] Build a Refined Storage network: a controller with power, cables, a disk drive with two disks, a 4k storage block, an importer and an exporter with filters, a crafter with a pattern, a grid. Put items in. Move it all 40 blocks with `/bsp relocation test`. At the landing the grid lists the same items, the controller has the same energy, the importer and exporter keep their filters and work, the crafter crafts. Nothing is at the old place, and placing a new Refined Storage block there gives an empty one (nothing of the old network comes back).
- [ ] Start an autocrafting job, move the base while it runs: it carries on at the landing.
- [ ] A Network Transmitter and Receiver linked by a Network Card, both in the box: still linked after the move. With only the transmitter in the box: the card still names the receiver where it stands.
- [ ] A network whose cable leaves the box: the part outside keeps working on its own controller, the moved part on its own (or goes dark without one); no item is listed twice.
- [ ] Restore the move: everything is back at the old place, the grid lists the same items, nothing is left at the landing.
- [ ] Kill the server partway through a move of the network (small `blocksPerTick`); after the restart restore it: the items are all there, listed once.
- [ ] Open a door, and place a cable beside a moved cable, at the landing; restore: the door comes back open, the moved cable comes back, the new cable stays.

GameTests (class `RelocationRsGameTests`, batch `relocation_rs`, against the pack's Refined Storage with `-PwithPipes=<the pack's mods folder>`; without it they pass as skipped): `relocation_refined_storage_keeps_its_items_and_comes_back` (a creative controller, a cable and a 1k storage block with 40 diamonds placed as a player: moved, the landing's network lists the 40 diamonds from the same storage with the block's priority, no network or node is left at the old place; restored, the same at the old place and nothing at the landing), `relocation_refined_storage_stopped_before_its_handler_keeps_its_items_home` (the move stops after the blocks are built at the landing, where they made empty nodes; the restore keeps the old place's storage and drops the landing's). `relocation_restore_keeps_later_changes` also opens the moved door at the landing and expects it back open. 865/865 GameTests twice plain and twice with `-PwithPipes`. Not covered: disk drives, crafters, importers and exporters, network cards and crafting tasks (they go the same way as the storage block's node, untested), a network cut by the box, and anything a player's client shows.

## Relocation, part 5: Create (2026-12-17, 1.34.0, protocol 29)
- [ ] Build a working Create line: a water wheel or steam engine (with its boiler and tanks), shafts, gears and a gearbox, a belt carrying items, a mechanical press and a mixer with a basin, a 2 by 2 fluid tank half full, an item vault with items, a deployer, funnels and a display link with its board. Move it 40 blocks. At the landing it all turns at the same speeds, the belt keeps its items, the tank and vault are whole with the same contents, the boiler keeps its heat level, the display link still shows on its board. Nothing is left at the old place.
- [ ] A windmill (sails on a bearing, turning): the move is refused, naming the contraption. Stop the bearing (disassemble), move, start it again at the landing.
- [ ] A box with a train track, station, signal or a Steam 'n' Rails block in it: refused, naming the block.
- [ ] Restore the move: everything is back and turning at the old place.

GameTests (class `RelocationCreateGameTests`, batch `relocation_create`, against the pack's Create with `-PwithPipes=<the pack's mods folder>`; without it they pass as skipped): `relocation_create_tank_arrives_formed_with_its_fluid` (two stacked tanks, 8 buckets of water: whole and full at the landing 60 ticks later), `relocation_create_shafts_keep_turning` (a creative motor and two shafts: same speed at the landing 100 ticks later), `relocation_create_refuses_trains` (a track in the box). 868/868 GameTests twice plain and twice with `-PwithPipes`. Not covered: belts, vaults, steam engines, the add-ons' blocks and contraption refusals (untested), and anything a player's client shows.

## Relocation, part 6: Mekanism (2026-12-17, 1.34.0, protocol 29)
- [ ] Build a Mekanism base: a dynamic tank half full, a thermoelectric boiler running from a heater, an induction matrix holding energy, a Digital Miner mid-run, a teleporter on a frequency, a QIO drive array and dashboard with items, universal cables, mechanical pipes and logistical transporters linking machines, a chemical tank. Move it 40 blocks. At the landing: the tank, boiler and matrix are formed with the same contents; the miner goes on from where it was (its whole body works: power and output on its ports); cables, pipes and transporters carry again; the teleporter keeps its frequency and players can teleport to it; QIO lists the same items. Nothing is left at the old place.
- [ ] Pour water into the dynamic tank from a pump and start the move while it fills: nothing poured in is lost.
- [ ] Restore the move: all of it is back and working at the old place.

GameTests (class `RelocationMekanismGameTests`, batch `relocation_mekanism`; Mekanism is loaded in every dev run): `relocation_mekanism_dynamic_tank_arrives_formed_with_its_water` (10 buckets poured in the same tick the move starts; formed and full at the landing), `relocation_mekanism_cables_form_their_network` (three universal cables, one network of three at the landing), `relocation_mekanism_bounding_blocks_know_their_machine` (a Digital Miner's bounding blocks name the miner at the landing). 871/871 GameTests twice, and once with `-PwithPipes` (the Refined Storage and Create tests beside them). Not covered: boilers, matrices, fission and fusion reactors, SPS, teleporters, QIO, the miner running after the move, and anything a player's client shows.

## Relocation, part 7: Applied Energistics 2 and Extended AE (2026-12-17, 1.34.0, protocol 29)
- [ ] Build an AE2 network: a controller with power, drives full of cells, a terminal, interfaces, pattern providers with patterns, a molecular assembler, import and export buses, a storage bus on a chest, P2P tunnels, a quantum bridge to another base, and an Extended AE wireless connector linked to one outside the box. Put items in and start an autocrafting job. Move it 40 blocks. At the landing the terminal lists the same items, the job carries on, buses and storage bus work, P2P and the quantum bridge connect, the wireless link holds. Nothing is left at the old place.
- [ ] A spatial anchor in the box keeps its chunks loaded at the landing, not at the old place.
- [ ] Restore the move: all of it is back and working.

GameTests (class `RelocationAe2GameTests`, batch `relocation_ae2`, against the pack's AE2 and Extended AE with `-PwithPipes=<the pack's mods folder>`; without it they pass as skipped): `relocation_ae2_drive_keeps_its_items` (an ME Drive with a 1k cell of 40 diamonds on a creative energy cell: the grid at the landing lists them), `relocation_extended_ae_wireless_stays_connected` (one connector moved, its partner left: still linked both ways). No handler needed. 873/873 GameTests twice plain and twice with `-PwithPipes` (which now also loads Extended AE and Glodium). Not covered: controllers, crafting CPUs and jobs, pattern providers, P2P, quantum bridges, spatial IO and anchors, and anything a player's client shows.

## Relocation, part 8: Ender IO (2026-12-17, 1.34.0, protocol 29)
- [ ] Build with Ender IO: machines fed by energy, item and fluid conduits (with filters and extract/insert settings on their ends), a capacitor bank, and a named travel anchor with an icon. Run a conduit out of the box to a machine outside. Move it 40 blocks. At the landing the conduits carry again with the same filters and settings; the conduit outside keeps working with what is still beside it and moves nothing to the old place; the travel staff lists the anchor under its name at the landing and nothing at the old place.
- [ ] Restore the move: the conduits join the one outside again, the anchor is back with its name.

GameTests (class `RelocationEnderIoGameTests`, batch `relocation_enderio`, against the pack's Ender IO with `-PwithPipes=<the pack's mods folder>`; without it they pass as skipped): `relocation_ender_io_conduits_leave_no_ghosts` (three energy conduits placed as a player, two moved: the two form one graph at the landing, the one left is alone), `relocation_ender_io_travel_anchor_keeps_its_name`. 875/875 GameTests twice plain and twice with `-PwithPipes`. Not covered: item and fluid conduits with filters, conduits carrying after the move, Ender IO machines, the travel staff itself, and anything a player's client shows.

## Relocation, part 9: Sophisticated Storage and Functional Storage (2026-12-17, 1.34.0, protocol 29)
- [ ] A Sophisticated Storage controller joined to barrels and chests (directly, through connectors, and a storage link a few blocks away) with items, and a storage I/O block; a Functional Storage controller linked to drawers with the Linking Tool, with an extension. Move it all 40 blocks. At the landing each controller lists the same items, puts new items into its storages, and its screen shows them; nothing is listed twice and nothing is left at the old place.
- [ ] A controller whose storages are partly outside the box: it reaches only those that came with it (the others name where it was).
- [ ] Restore the move: both controllers reach their storages again at the old place.

GameTests (class `RelocationStorageGameTests`, batch `relocation_storage`, against the pack's Sophisticated Storage and Functional Storage with `-PwithStorage=<the pack's mods folder>`, which now also loads those and Titanium; without it they pass as skipped): `relocation_sophisticated_controller_keeps_its_storage` (controller and barrel placed as a player, 32 diamonds), `relocation_functional_controller_keeps_its_drawer` (controller linked to an oak drawer, 32 diamonds): each controller at the landing reaches the 32 and puts 8 more into its storage. 877/877 GameTests twice with `-PwithStorage`, three times plain, once more with `-PwithPipes`. The relocation GameTests now count only what their own run made (their own pig, items dropped since the test began, and a block round the places, inside the test's own space), so what an earlier failed run left in a test world does not fail them. Not covered: connectors, storage links, I/O blocks, extensions, a controller split by the box, and anything a player's client shows.

## Relocation, part 10: XNet (2026-12-17, 1.34.0, protocol 29)
- [ ] Build an XNet network: a controller with item, fluid and energy channels, coloured cables of two colours, normal and advanced connectors on chests, tanks and machines, a router linking two controllers. Move it 40 blocks. At the landing every channel works as before (same connectors, same settings, same colours), and nothing is left at the old place: placing a cable there joins nothing.
- [ ] A network whose cable leaves the box: the part outside keeps its own controller; the moved part works with its own.
- [ ] A wireless router in the box: the move is refused, naming it.
- [ ] Restore the move: the channels work again at the old place.

GameTests (class `RelocationXNetGameTests`, batch `relocation_xnet`, against the pack's XNet with `-PwithPipes=<the pack's mods folder>`; without it they pass as skipped): `relocation_xnet_channel_still_moves_items` (a controller's item channel between two chests: 8 more cobblestone put in at the landing reach the other chest), `relocation_xnet_refuses_a_wireless_router`. 879/879 GameTests twice plain and twice with `-PwithPipes`. Not covered: fluid and energy channels, cables of several colours, advanced connectors, routers, a network cut by the box, and anything a player's client shows.

## Relocation, part 11: Waystones (2026-12-17, 1.34.0, protocol 29)
- [ ] Place a waystone, name it, make it global; have a second player activate it. Move it 40 blocks. Both players still list it under its name; teleporting to it (from another waystone, a warp stone, a scroll) arrives beside it at the landing; the old place is no destination. A sharestone and a warp plate in the box behave the same.
- [ ] Restore the move: teleports arrive at the old place again.

GameTests (class `RelocationWaystonesGameTests`, batch `relocation_waystones`, against the pack's Waystones with `-PwithPipes=<the pack's mods folder>`, which now also loads Waystones and Balm; without it they pass as skipped): `relocation_waystone_record_follows` (a waystone placed as a player and named: same id and name at the landing, its record names the landing). 880/880 GameTests twice plain and twice with `-PwithPipes`. Not covered: an actual teleport, sharestones, warp plates, portstones, and anything a player's client shows (its list of waystones refreshes when the player next opens it).

## Relocation, part 12: the api for other mods (2026-12-17, 1.34.0, protocol 29)
- [ ] With BSP-Teleport installed (before it handles relocation): a box with a Portal Core or an Access Shop is refused, naming the block and BSP-Teleport. The same for a BSP-Region Guard, BSP-Server Utilities or BSP-InventorySync block.
- [ ] Once a sister mod handles its blocks (its own changelog says so), its blocks move and its own checks apply.

GameTests (class `RelocationBspGameTests`, batch `relocation_bsp`): `relocation_event_tells_where_blocks_went` (a move posts `RelocationEvent.Moved` with the box, the offset, which positions went, not a restore, old entries win; its restore posts one going back), `relocation_check_event_can_refuse`, `relocation_sister_mod_blocks_wait_for_their_mod`. `totems_survive_death_the_crafting_grid_a_kill_and_the_season_end` moved to the `lottery_draw` batch: it retires every totem on the test server and retired those of tests beside it in the default batch. 883/883 GameTests twice plain and twice with `-PwithPipes`. Not covered: a sister mod's own handling (its own tests).

## Relocation, part 13: Thermal, Powah, Flux Networks, Industrial Foregoing (2026-12-18, 1.34.0, protocol 29)
- [ ] Thermal: machines fed by energy ducts and fluid ducts (with servos and filters), a duct run leaving the box to a machine outside. Move it 40 blocks: at the landing the ducts carry again with their servos and filters; the run outside works with what is beside it; breaking a duct outside afterwards does not crash or log grid errors.
- [ ] Powah: a reactor (multiblock) running, energy cells, cables, an ender cell on a channel. Move: the reactor is formed and running at the landing, cells keep their energy, cables carry, the ender cell keeps its channel.
- [ ] Flux Networks: a controller, plugs and points on one network, one point left outside the box. Move: the network carries between the moved and the left devices; the network screen lists them at their new places.
- [ ] Industrial Foregoing: machines with their items, fluids and upgrades, Black Hole Units and Tanks. Move: all keep their contents and settings and work.

GameTests (class `RelocationMachineGameTests`, batch `relocation_machines`, against the pack's mods with `-PwithPipes=<the pack's mods folder>`, which now also loads Thermal Expansion, Powah with Architectury and Cloth Config, Industrial Foregoing with Titanium, and Flux Networks; without it they pass as skipped): `relocation_powah_cables_keep_feeding`, `relocation_thermal_ducts_keep_feeding`, `relocation_flux_plug_and_point_keep_feeding` (each: a Powah creative cell feeds a Powah cell through two of them; the flow is proved before the move and again at the landing), `relocation_industrial_foregoing_black_hole_keeps_its_items` (1024 cobblestone). 887/887 GameTests twice plain and twice with `-PwithPipes`. Not covered: fluid ducts, servos and filters, a duct run cut by the box, Powah reactors and ender cells, Flux controllers and a network split by the box, other Industrial Foregoing machines, and anything a player's client shows.

## Relocation, part 14: Compact Machines (2026-12-18, 1.34.0, protocol 29)
- [ ] A Compact Machine with a room holding a chest and a furnace, item, fluid and energy tunnels on several sides, fed and emptied by pipes outside the machine. Move it with the pipes 40 blocks. Right-clicking the machine with the Personal Shrinking Device enters the same room; the tunnels carry to and from the pipes at the landing; leaving the room puts you beside the machine at the landing.
- [ ] Be inside the room during the move: leaving afterwards puts you at the machine's new place (or say where it puts you).
- [ ] Restore the move: the machine opens into its room at the old place, tunnels work there.

GameTests (class `RelocationCompactMachinesGameTests`, batch `relocation_cm`, against the pack's Compact Machines with `-PwithCm=<the pack's mods folder>`; without it they pass as skipped): `relocation_compact_machine_keeps_its_room_and_tunnels` (a machine linked to a room of the test's own with an item tunnel bound to it: at the landing the machine is linked to the room and the tunnel bound to it only; a restore puts both back). The RL-1 move tests now put a barrier roof at the top of their test space (gravel above fell into an old place in the Compact Machines test world). 888/888 GameTests twice plain and twice with `-PwithCm`. Not covered: a real room entered and left, tunnels carrying, a player inside the room during the move, and anything a player's client shows.

## Relocation, part 15: Travel Anchors, RFTools teleporters, Botania Force Relay, Railcraft (2026-12-18, 1.34.0, protocol 29)
- [ ] A named Travel Anchor in a base: move it 40 blocks. The anchor list (travel staff) shows the name at the new place, and nothing at the old place. Restore: the name is back at home only.
- [ ] An RFTools matter receiver named "Vault", set to private with one allowed player, dialled from a transmitter outside the base: move the base. The dialling device lists "Vault" at the new place, still private (a player not allowed cannot use it), and the transmitter teleports there.
- [ ] A transmitter and receiver both inside the base, dialled to each other: move; the beam still teleports between them at the new place.
- [ ] A Botania Force Relay bound to a block, both in the base: move; pushing the relay with a piston at the new place moves the bound block. A relay bound to a block outside the base keeps that binding.
- [ ] A charged Railcraft battery feeding an electric track or machine: move; the battery's charge is the same at the new place and it still feeds. A Railcraft signal, signal box or switch motor in the base stops the move with a message.

GameTests (class `RelocationByPositionGameTests`, batch `relocation_bypos`, against the pack's mods with `-PwithPipes=<the pack's mods folder>`; without it they pass as skipped): `relocation_travel_anchor_keeps_its_name` (and a restore), `relocation_rftools_receiver_keeps_its_id_name_and_privacy`, `relocation_force_relay_keeps_its_binding`, `relocation_railcraft_battery_keeps_its_charge`, `relocation_railcraft_refuses_a_signal`. With the handlers switched off all five fail. 893/893 twice plain and three times with `-PwithPipes`. Not covered: an actual teleport or travel, dialling devices, a piston pushing a relay, charge feeding a track, Railcraft's other charge blocks (feeders, electric tracks) and anything a player's client shows.

## Relocation, part 16: PneumaticCraft, Entangled, Botania links, Electrodynamics (2026-12-18, 1.34.0, protocol 29)
- [ ] A working PneumaticCraft pressure chamber (any size, with a second valve) under pressure, mid-recipe: move it 40 blocks. It is still formed, keeps its pressure and items, and finishes the recipe.
- [ ] An Entangled block bound to a chest in the base, and one bound to a chest outside it: move. The first reaches the moved chest; the second still reaches the chest left behind.
- [ ] A chain of Botania Luminizers, an Endoflame bound to a spreader, and a Hydroangeas or functional flower bound to a pool, all in the base: move. Luminizers still carry an item along the chain; the flowers still feed the spreader and draw from the pool (the wand shows the bindings).
- [ ] An Electrodynamics quarry with its frame, or a gas compressor with its side blocks, in the base: the move is refused with a message naming the block.

GameTests (class `RelocationLinksGameTests`, batch `relocation_links`, with `-PwithPipes`, which now also loads PneumaticCraft, Entangled with its two libraries, Voltaic and Electrodynamics; without it they pass as skipped): `relocation_pressure_chamber_stays_formed`, `relocation_entangled_block_stays_bound`, `relocation_botania_bindings_follow`, `relocation_electrodynamics_refuses_a_quarry`. With the handler switched off the three link tests fail. 897/897 twice plain and twice with `-PwithPipes`. Not covered: a chamber cut by the box, a chamber working after the move, Entangled across worlds, an item actually carried by Luminizers, and anything a player's client shows.

## Relocation, part 17: Integrated Dynamics, Extreme Reactors, Crafts & Additions, the rest (2026-12-18, 1.34.0, protocol 29)
- [ ] An Integrated Dynamics network (cables, a variable store with cards, a display panel, an importer and exporter between two chests): move it. Every part is in one network at the landing, the display still shows its value, and items still flow.
- [ ] A running Extreme Reactors reactor (and a turbine, if built) with fuel: move. It is assembled at the landing, keeps its fuel and waste, and still makes power.
- [ ] A Create Crafts & Additions modular accumulator (2 by 2 by 2) holding energy: move. It is one accumulator at the landing with the same energy.
- [ ] Tinkers' smeltery (controller, tank, drains, with molten metal), Deep Resonance tanks and crystals, XyCraft machines, Create Big Cannons (an unassembled cannon): move each. They work at the landing, or say what broke. (Not loaded by the GameTests.)

GameTests (class `RelocationRestGameTests`, batch `relocation_rest`, with `-PwithPipes`, which now also loads Common Capabilities, Cyclops Core, Integrated Dynamics, ZeroCore, Extreme Reactors, Create Connected, Crafts & Additions, Ritchie's Projectile Library, Create Big Cannons and Deep Resonance; without it they pass as skipped): `relocation_integrated_dynamics_network_rejoins`, `relocation_extreme_reactor_stays_assembled`, `relocation_modular_accumulator_stays_whole`. All pass with no new handler (the accumulator through the Create handler's controller keys). 900/900 twice plain and twice with `-PwithPipes`. Not loaded: Tinkers' Construct (needs a newer JEI than the dev run's), XyCraft (its jar names have spaces the dev loader cannot map).



## Relocation, part 18: the Base Teleporter's parts (2026-12-18, 1.34.0, protocol 29)
- [ ] Place a Relocation Core: it stands two blocks high and needs the space above; breaking either half breaks both and drops one core.
- [ ] Every part (Core, Energy Cell, Plasma Reservoir, Stability Anchor, Warp Coil, Trigger, Upgrade Bay, Display Panel, Conduit, Frame, and the six chips) shows its name and tooltip, and has a texture (no purple and black). Pickaxe mines them.
- [ ] Upgrade Bay: right-click with a Range Upgrade puts it in; a second Range Upgrade does not go in; an Overwrite Upgrade goes in beside it; right-click with an empty hand takes the last one out; breaking the bay drops its chips.
- [ ] Energy and plasma come in through a Relocation Input Port only: see part 60.
- [ ] Move a base with a core and its parts (`/bsp relocation test`): the parts still join the core at the landing (no visible sign yet: check with the GameTests' rules, or after RL-11 on the core's screen).

GameTests (class `RelocationMultiblockGameTests`, batches `relocation_machine` and `relocation_machine_far`): cells joined through a conduit count and a lone cell does not; cells touching each other bank up; coils count only touching the core (either half); a mirrored layout gets the bonus and an extra part breaks it; anchors on all four sides; breaking a conduit drops the parts behind it; of two cores the nearer owns a part and a tie owns it for neither; cells and reservoirs store and the core sees it; the bay holds one chip of each kind; far parts count half. 910/910 twice. Not covered: models and textures in a real client (the test server loads none), a chunk edge cutting a machine, and a machine of thousands of parts (the walk's per-tick share).

## Relocation, part 19: the region and Teleport Pylons (2026-12-18, 1.34.0, protocol 29)
- [ ] Place a Teleport Pylon: it has a name, a tooltip and a texture; a pickaxe mines it.
- [ ] (Until the core's screen exists, RL-11, the region can only be read in a GameTest or with a debugger.) A new core's region is a 16 by 16 by 16 box from one block under the core upwards; it counts the blocks inside within a few seconds, and the count follows blocks placed, broken, exploded and grown inside.
- [ ] Moving a base with `/bsp relocation test`: the core at the landing counts its region again.

GameTests (class `RelocationRegionGameTests`, batch `relocation_region`): every shape's volume and surface against numbers worked out cell by cell; a lying box runs back from the core's facing; pylons needed for a 32 box (23) and a 32 sphere (11), at least 4 for a small region; the count matches a build and follows blocks placed and broken inside but not outside; five pylons near the surface stand and can lose one, a stacked one counts once, one deep inside and one outside do not, two broken leave the region short with two empty quarters; a part outside the region and a region moved off the core refuse. 915/915 twice. Not covered: a region crossing unloaded chunks (the count waits), a region the size of the caps (the per-tick share), and a move's own writes, which other cores' counts do not see until those cores load again.

## Relocation, part 20: Landing Beacons and the landing check (2026-12-18, 1.34.0, protocol 30)
- [ ] Right-click a Landing Beacon you placed: a name screen opens with its name; type a new one and press Enter or Done. A teammate can do the same; another player gets "Only the team that placed this beacon can rename it" and no screen. An item renamed in an anvil keeps that name when placed. Breaking it removes it from the list (seen in the core's list once the screen exists, RL-11).
- [ ] A client with an older BSP-Core is refused by a server with this one (network protocol 30).
- [ ] (Until the core's screen, RL-11, the check runs from code.) A landing far into land nobody has visited is refused without the land being made: fly there afterwards and the terrain generates only then, with no hole or seam.
- [ ] A landing in the Nether: the distance counts the Nether place's x and z times 8.

GameTests (class `RelocationLandingGameTests`, batch `relocation_landing`): a clear landing passes (a snow layer counts as clear) and the core lists only its owner's beacon; a stone in the way refuses until an Overwrite Upgrade sits in a bay; a chest refuses even with Overwrite; another player's totem 37 blocks off refuses, the owner's own does not count; a beacon 3,000,000 blocks away refuses as land never made and out of range, and the check neither loads nor makes that chunk; two Range Upgrades give 1,500, and a Nether place counts times 8; a beacon is renamed by its placer (trimmed, and the list follows) but not by a stranger, from more than 8 blocks or to a blank name. 922/922 twice. Not covered: the name screen itself in a client, a zone that blocks teleporting in (the zone code has its own tests), Region Guard claims (RL-14), a landing whose chunks are saved on disk but not loaded (the check loads them and waits), and the beacon being broken during a check.

## Relocation, part 21: the jump (2026-12-18, 1.34.0, protocol 30)
(Until the core's screen exists, RL-11, a jump is started by a Relocation Trigger: set the core's target with a debugger or a GameTest, or wait for RL-11.)
- [ ] A box-shaped machine with filled cells and reservoirs, enough anchors and pylons, and a clear beacon: a redstone pulse into a Trigger starts the charge; the energy and plasma drop at once; after the charge time the base appears where the beacon stood, the beacon is gone (held by the core), and a second pulse is refused until 30 minutes pass.
- [ ] Break a pylon while charging so fewer stand than needed: the charge stops, half the energy and plasma come back, and some blocks in the base break and drop (containers spill; totems never break). With a Shock Dampener III fitted, far fewer break.
- [ ] Break the beacon while charging: the charge stops, half back, nothing breaks.
- [ ] Restart the server while charging: after the restart all the energy and plasma are back.
- [ ] On a server listed in `relocation.disabledServers` nothing starts.

GameTests (class `RelocationRunGameTests`, batch `relocation_run`): too little energy refuses with the 10,000 FE shortfall; costs paid at the start and half back on a cancel; charge time with 0 and 3 coils, the 15 s floor and 5 min cap, anchors per 5,000 blocks, the damage roll with Shock Dampener III and four-side anchors, double costs between worlds; a pylon broken while charging cancels with half back; seeded damage breaks exactly the rolled number and never the core or a totem; a pulse trigger starts it; a level trigger starts it and losing the signal cancels; a player outside the team, a cooldown and a sphere refuse; a whole charge ends in a jump through the move engine (core at the beacon, cooldown set, beacon held, the paid cell moved along). 931/931 twice. Not covered: ALL triggers, a steal starting mid-charge, a landing that stops being clear mid-charge, the restart refund, and anything a player sees (screen, boss bar, shimmer: RL-11, RL-12).

## Relocation, part 22: shaped regions and other worlds (2026-12-18, 1.34.0, protocol 30)
- [ ] A sphere-shaped region round a base: after the jump, the corners of its box (outside the sphere) are still at the old place, and the landing's own blocks outside the sphere are untouched.
- [ ] A jump to a beacon in the Nether (inside range: Nether places count their x and z times 8): it costs twice the energy and plasma; the base, its chests' contents, players and mobs inside arrive in the Nether.
- [ ] A base with a Refined Storage, Mekanism, Create or other modded machine jumping to another world is refused, naming the block.
- [ ] `/bsp relocation restore` of a jump to another world brings the base back from there.

GameTests (class `RelocationEngineShapesGameTests`, batch `relocation_engine_shapes`): only a sphere moves out of its box, the landing's corner is untouched, and a restore puts back just the sphere; a box with a chest of 7 diamonds, a stone and a pig moves to the Nether above its roof and a restore brings it all back; a Plasma Tank refuses another world but may move within one. 934/934 twice plain and twice with `-PwithPipes`. Not covered: a whole charge through the Base Teleporter to another world (its landing check needs generated Nether land near the test), a player crossing, and modded machines crossing (refused until their handlers learn).

## Relocation, part 23: who goes with the base (2026-12-18, 1.34.0, protocol 30)
- [ ] Without the Allegiance Filter: players, mobs, villagers and pets inside the region go, and so do item frames (with their items), paintings, armour stands, minecarts and boats; dropped items, experience orbs and arrows stay.
- [ ] With an Allegiance Filter in a bay: a teammate and the team's tamed wolf go; a player from another team and a wild cow stay, floating down with Slow Falling for 10 seconds; a stranger riding the team's horse is put off and stays.
- [ ] A leashed animal whose fence knot is inside goes with its lead.

GameTests (class `RelocationEntityGameTests`, batch `relocation_entities`): a pig and an item frame go, a dropped apple stays; the filter lets the owner, their tamed wolf and an armour stand through and holds a stranger and a wild cow back, and leaving behind gives 10 seconds of Slow Falling; a real move with the filter takes the pet and leaves the wild pig, floating. 937/937 twice. Not covered: real players crossing with the filter (mock players are not in the world's lists), a leashed animal, and riders.

## Relocation, part 24: the core's screen (2026-12-18, 1.34.0, protocol 30)
- [ ] Right-click a Relocation Core you placed: the screen opens on its last tab. A player from another team gets "Only the core's team can use it" and no screen.
- [ ] REGION: each shape key changes the shape and the size rows (Box: width, height, depth; Cylinder: diameter, length; Sphere: diameter; Hexagon: across flats, length); minus and plus change sizes and offsets by 1 (by 8 with Shift); the map on the right redraws; blocks show "counting..." then the number; pylons and can-lose update as pylons are placed and broken; problems are listed in red. Nothing changes while charging.
- [ ] SHOW OUTLINE closes the screen and draws the region's box in turquoise, each counted pylon, and (on LANDING, after a check) the landing's box in gold and its blocked spots in red, for a minute.
- [ ] NEEDS: energy and plasma bars with a gold mark at what the jump needs; anchors, charge time and coils; "costs twice as much" for a beacon in another world; the two bonuses ON or OFF.
- [ ] LANDING: the team's beacons with distance and world; clicking one picks it (outlined) and checks the landing; the result shows "clear" or the reasons; TAKE BEACON hands back a beacon the core took on a jump.
- [ ] UPGRADES: each joined bay with its chips drawn in four slots; range, Overwrite, Allegiance and Shock Dampener totals.
- [ ] STATUS: PULSE/LEVEL, strength, ANY/ALL and CANCEL ON SIGNAL LOSS toggle; after a refused START the reason shows in red; during a charge the charge bar fills with the phase (Charging, Anchoring, Jumping), time left and percent.
- [ ] Every text stays inside its panel at GUI scales 2, 3 and 4 and in a small window; keys are grouped (the view's keys, a gap, START and CANCEL, CLOSE at the foot).
- [ ] Jade on the core: state, and the time left while charging, for anyone; blocks and pylons only for its team. On a cell, reservoir or bay: "Joined to the core at ..." or "Not joined to a core", with its FE or mB.

GameTests (class `RelocationScreenGameTests`, batch `relocation_screen`): the view reports the region, the count, pylons needed and standing, the beacon list, the state, the range and the cost; the actions change shape, size, offset, the beacon and the trigger settings and hand back a held beacon for the owner close by, and do nothing for a stranger or from 20 blocks away. 939/939 twice. Not covered: anything drawn (the screen, the map, the outline, Jade): it compiles, and has not been seen in a client.

## Relocation, part 25: the countdown and the public screen (2026-12-18, 1.34.0, protocol 30)
- [ ] An idle core's front shows a dark violet screen with a slowly breathing glow, a ring of runes and a diamond glyph; it reads the right way round from in front, from every facing.
- [ ] Place Display Panels beside and above the core in the plane of its front: the screen spreads over them (up to 5 wide, 3 high); panels behind or in front of that plane are not part of it.
- [ ] Start a charge: the screen shows the time left in large glyphs and the rune ring closes in; violet motes rise off every block of the region, more and faster as it goes, with a haze in the last quarter; a hum repeats, rising in pitch; at 10 seconds everyone near the base or the landing reads the warning in chat.
- [ ] A teammate near the base or the landing has the purple boss bar (Charging, then Anchoring, then Jumping, with the time); a player from another team standing beside them has none, but sees the screen, the motes and hears the hum.
- [ ] At the jump the screen shows the empty set; at the landing a flash, sparks and a boom.
- [ ] Cancel: the bar goes, the motes stop, the screen shows the diamond again.

GameTests (class `RelocationCountdownGameTests`, batch `relocation_countdown`): the boss bar's viewers are the owner near the region and not a stranger beside them, nor the owner 77 blocks away, but the owner near the landing; Display Panels west of and above a north-facing core make a screen 2 wide and 3 high (a panel behind it does not count), and the core's update tells clients the charge's state, length and end. 941/941 twice. Not covered: anything drawn or heard (screen, motes, boss bar on screen, sounds, flash): not yet seen in a client.

## Relocation, part 26: recipes (2026-12-19, 1.34.0)
- [ ] JEI lists a crafting recipe for the Relocation Core, Energy Cell, Plasma Reservoir, Stability Anchor, Warp Coil, Trigger, Upgrade Bay, Display Panel (4), Conduit (8), Frame (8), Teleport Pylon (2), Landing Beacon and the six chips.
- [ ] Craft one of each by hand in survival; the Allegiance Filter takes a banner of any colour.
- [ ] Shock Dampener II is made from a Shock Dampener I, III from a II.

GameTest (class `RelocationRecipeGameTests`, batch `relocation_recipes`): each of the 18 recipes loads, takes exactly the agreed parts and gives the agreed count, and its parts laid in a real 3 by 3 grid match only that recipe and make it. 942/942 twice plain and once with `-PwithPipes` (the pack's mods' recipes loaded, so no clash there either). The Relocation Armour's recipe comes with its block (RL-13c).

## Relocation, part 27: the parts' shapes and the shared casing (2026-12-19, 1.34.0)
- [ ] Place each part alone: it shows its casing all round (plinth and turquoise line at the foot, cornice, posts with bolts on all four corners) and its own body: the core's containment glass, pillars and monitor; the cell's glass, port rings (blue west, orange east) and struts; the reservoir's raised hexagons with a column of portholes; the anchor's braces; the coil's violet rings wound with copper; the trigger's channels and lamp; the bay's slope with four slots; the conduit's open lit ports; the frame's girders and braces; the pylon's foot and needle; the beacon's pad with rim lights and arrows.
- [ ] Place two parts side by side: the casing between them disappears and the posts remain only on the outer corners; with a part above, the cornice and the top plates go; with one below, the plinth and line go.
- [ ] Two cells side by side show a red bridge between their middles; a 2 by 2 by 2 reservoir shows one honeycomb with no band at the joins; two anchors east and west of each other share a belt; a conduit between two parts bolts a plate on each; three conduit lines meeting make a junction box; three pylons stacked make one needle with one foot; four beacons in a square make one pad with its projector at the middle.
- [ ] The Upgrade Bay's low front faces the player who placed it, in all four directions; the core's public screen is on its monitor, and spreads over Display Panels placed beside it.
- [ ] The items in the hand and inventory show each part standing alone; the core's item is the whole core at half size.
- [ ] Glass is see-through from all sides, glowing parts stay bright in the dark, and nothing flickers or shows through other blocks. Frame rate near a 4 by 4 by 4 reservoir stays normal.

GameTest: `relocation_parts_know_what_touches_each_side` (batch `relocation_machine`): a core touching a cell and a conduit and with a frame above its top, two cells, two stacked pylons beside the core: each side reads part, same kind or nothing as it should, both halves of the core read alike, pylons join only pylons. 943/943 twice. The shapes themselves were exported outside the game and looked at from several sides; they have not been seen in a client. Moving and lit parts (core rings and void orb, cell energy core, gyro, pylon cap, pad hologram, bay chips, trigger signal, plasma) come in RL-13b2.

## Relocation, part 28: moving and lit parts (2026-12-19, 1.34.0)
- [ ] Core: three geared rings turn at the foot on different axes; the void orb turns behind the glass, its violet halo breathes and arcs flicker; the engine faces the same way as the monitor for each facing.
- [ ] Energy Cell: the orange core tumbles with a red and an orange ring. Plasma Reservoir: empty shows no plasma; fill it and the plasma rises (a 2 by 2 by 2 tank shows its plasma running through the joins, each block filling to its own level). Stability Anchor: the gyro spins. Warp Coil: a brighter band runs up the rings. Teleport Pylon: only the top of a stack wears the floating crystal and its flickering beam. Landing Beacon: a turning hologram, one bigger one at the middle of a 2 by 2 pad.
- [ ] Upgrade Bay: insert each chip: it stands upright in its family's slot as glowing glass with its own picture, and the light beside it comes on; take it out and both go.
- [ ] Trigger: a redstone signal lights the channels a row per three strengths, the lamp at 13 and above; the wire notch glows with any signal.
- [ ] In the inventory, the core shows its rings and orb, the cell its core, the anchor its gyro, the pylon its cap.
- [ ] Frame rate stays normal with a full machine and 30 pylons in view; nothing drawn through walls.

GameTest: `relocation_parts_show_their_state_to_clients` (batch `relocation_machine`): a trigger reads 0, 15 beside a redstone block, 0 again once it goes; anchors, coils and pylons have their renderer block entity; a reservoir filled a quarter tells clients so. 944/944 twice. The moving pieces were exported and looked at outside the game; nothing has been seen in a client.

## Relocation, part 29: Relocation Armour (2026-12-19, 1.34.0)
- [ ] Place armour beside one part on the ground: a low (half-high) slope rising to the part, with a turquoise line at its low edge and three bolts. Beside parts on two sides that meet: an inner corner. Only on a part's diagonal: an outer corner. Between two opposite parts, or with nothing near: a plain block with glowing top edges.
- [ ] Place armour on top of a part: full-height shapes, so a stepped machine gets ramps up each step.
- [ ] Place or break a part on the armour's diagonal: the corner reshapes at once. Break the part beside a slope: it becomes a plain block.
- [ ] Walk up a slope: it climbs in quarter-block steps without jumping; its outline and hitbox follow the shape.
- [ ] Parts beside armour keep their own casing; armour does not join a core (the core screen's part counts do not change).
- [ ] Crafting: 3 Tetrium Plates and 3 Slag Bricks in a stair shape make 8.

GameTest: `relocation_armour_shapes_itself_from_the_parts_beside_it` (batch `relocation_machine`): a low slope facing the cell beside it, no more than half a block high; an outer corner at a diagonal part that turns when a second diagonal part is placed; an inner corner once parts stand on two meeting sides; a full block on top of a part. The recipe test now covers 19 recipes. 945/945 twice. The shapes were exported and looked at round a small stepped machine; not seen in a client.

## Relocation, part 30: Region Guard claims and the relocation flag (2026-12-19, 1.34.0; needs BSP Region Guard 0.11.0 or later)
- [ ] Region Guard's admin screen lists a `relocation` flag under BSP-Core, allow by default.
- [ ] A Landing Beacon inside another player's claim (not a teammate's): the LANDING view says "It touches 1 claims of other teams." and a charge will not start. Inside the owner's or a teammate's claim: no problem.
- [ ] A landing outside every claim of the team: the LANDING view shows the gold warning that claims stay behind; inside a team claim holding the whole landing: no warning.
- [ ] Set `relocation deny` on a region round a beacon: the landing says a region does not allow bases to land. Set it on a region touching the base's region: the REGION view says bases may not leave, and a charge will not start. Deny on the world's global region with allow on a region holding the base: the base may leave.
- [ ] Without Region Guard on the server: no claim or flag problem ever shows, and no warning.

GameTests (with a stand-in for Region Guard): `relocation_claims_and_regions_stop_a_landing` (batch `relocation_claims_landing`: a stranger's claim refuses, the owner's own claim never does and holding the whole landing needs no warning, a denying region refuses the landing), `relocation_a_region_denying_relocation_holds_the_base` (batch `relocation_landing`: the region check refuses to leave while denied, and not once the rule goes). 947/947 in the checkout and the copy, one run after the other. Region Guard's own calls are not tested (it is not loaded in the tests).

## Relocation, part 31: Base Teleporter settings on the admin panel (2026-12-19, 1.34.0, protocol 30)
- [ ] `/bsp admin`, SETTINGS: a GENERAL / BASE TELEPORTER switch at the top right; GENERAL shows the old settings as before.
- [ ] BASE TELEPORTER: six sections on the rail (SIZE, COSTS, CHARGE, RANGE, AFTER A JUMP, SERVERS, MODS); each number has a help line, − and + step it, Shift steps further; defaults gold, changes violet; SAVE greys to SAVED with nothing changed; DEFAULTS puts every default in the draft.
- [ ] Change the blocks per anchor and save: the core's NEEDS view asks for the new number of anchors. Change the cooldown and jump: the new cooldown holds.
- [ ] SERVERS, MODS: × takes an entry out; + ADD opens a box, Enter adds, Escape closes. Add `minecraft:chest` to NOT SAFE YET and save: a base holding a chest is refused ("... is marked not safe to move yet."). Take it out and save: it may jump.
- [ ] A moderator sees the page with every key greyed; a save from a modified client says "Only admins can change these settings."
- [ ] On a network: save on one server; another server's page (REFRESH) shows the new values within moments, and its config file has them.
- [ ] Every text fits the 344 by 210 panel (help lines, the two list labels, the answer line).

GameTests (class `RelocationSettingsGameTests`, batch `relocation_landing`): only staff get the page and only admins save; a shortest charge over the longest and a list entry that is no id are refused and change nothing; saved numbers reach energy, plasma, anchors, charge time and range; a listed block or mod id refuses a base, another mod's id does not; the network's copy applies when valid and is ignored when broken or out of range. Each test puts the settings back. 951/951 in the checkout and the copy, one after the other. The page itself has not been seen in a client.

## Relocation, part 32: the guide book and JEI/EMI (2026-12-19, 1.34.0)
- (Replaced: the chapter is in the Base Teleporter Guide. See "Base Teleporter Guide and its 3D demos" at the end.)
- [ ] Building the Machine ends with a turnable 3D layout, "Both bonuses": the core with an anchor on each side at its foot, coils left and right and cells front and back of its top half.
- [ ] Teleporter Recipes shows all 19 recipes, two to a page.
- [ ] JEI and EMI: the core, the parts, the armour, the pylon, the beacon and the six chips each show an information page.

No GameTest (the book and JEI are client-side); the guide generator checks every recipe page names a real recipe, no page reads like a changelog, and no title is too long. 951/951 GameTests after the change.

## Relocation, part 33: backups for a staff panel (2026-12-19, 1.34.0)
- [ ] Jump a base with a Base Teleporter: `/bsp relocation info <id>` still reads as before; the api's `backups(server)` (Server Utilities' tab once built) lists it with the core's owner, their team, both places, counts and the ten commonest blocks.
- [ ] `/bsp relocation restore <id>` and `forget <id> [confirm]` answer as before (they share the api's steps).
- [ ] From the staff panel (once Server Utilities builds its tab): restore and forget act and name the staff member in the server log.

GameTest `relocation_staff_api_lists_and_manages_backups` (batch `relocation_backup`): a finished move with an owner is listed with its owner, both boxes, world, counts and commonest blocks; someone not an admin may not restore or forget through the player calls; the panel's restore runs and the backup then shows restored; forgetting takes it off the list. 952/952 in the checkout and the copy, one after the other.

## Relocation, part 34: rules tightened (2026-12-19, 1.34.0)
- [ ] Stretch a region into another team's claim, or over another player's totem: the REGION view says so and START refuses. A region over 2,097,152 places says it is too big.
- [ ] A beacon placed by a player who has since left the team, and one above or below the world's height: the landing is refused.
- [ ] Add blocks to the region during a charge: at the jump the extra energy and plasma are taken; with too little, the charge cancels with half back.
- [ ] Break the core during a charge: the charge ends; the server carries on. Break and place a new core after a jump: it still waits out the cooldown, and TAKE BEACON still hands the held beacon back.
- [ ] With no one of the team online, a powered trigger starts nothing; with a PULSE trigger and cancel-on-loss, a button's pulse does not cancel the charge.
- [ ] While a jump holds a place: water poured beside it does not flow in, sand above does not fall, leaves do not decay, an enderman beside it takes nothing, an arrow at TNT inside does nothing, and an open chest screen in the box closes as the jump reads it.
- [ ] Jump a sphere-shaped region beside a hill: torches and water at the sphere's real edge update.
- [ ] A restore after a finished jump brings back only the animals and players the jump carried, not strangers standing at the landing.

GameTests (batches `relocation_run`, `relocation_backup`): the core broken mid-charge ends it; another player's totem in the region refuses; blocks added during the charge are paid for; a beacon listed under a stranger refuses; the cooldown survives a new core; a 200 by 60 by 200 region is too big; a trigger with its team away starts nothing; frozen places refuse a block set by code and water from beside them, and after a simulated crash that lost the pig from the landing, the restore makes it again. 960/960 twice in the copy; the checkout's own test world fails the old admin-panel listing test (its world has gathered more than 200 test players with totems), unrelated to the Base Teleporter.

## Relocation, part 35: screens and looks (2026-12-19, 1.34.0)
- [ ] Core screen: with two region problems, a landing in another world, no beacons, or no bays, every line after a wrapped one stays inside the panel; on STATUS the trigger keys sit under the last reason and work.
- [ ] START and CANCEL sit side by side; CLOSE is below them and closes without cancelling.
- [ ] Close the screen with Esc during a charge: it stays closed (the once-a-second update does not reopen it).
- [ ] PULSE and LEVEL, ANY and ALL: clicking the lit one keeps it; clicking the other switches.
- [ ] The map's red quarters match the REGION view's empty quarters for a core facing each way and for a region with an offset; a long thin region is drawn long and thin; pylons just outside sit on the map's edge.
- [ ] LANDING with nine beacons: the wheel scrolls the list; picking one after a teammate removed an earlier one picks the one clicked.
- [ ] The charge bar says NOT READY until a beacon is picked and its landing is clear.
- [ ] The countdown on the core's front reads from the front, the right way round, for every facing; with Display Panels the big screen stands in front of the monitor and the casing.
- [ ] After F3+T, the core's rings, the orb, plasma, chips and holograms still show their textures.
- [ ] Jade on an anchor or a coil names its core; on the core's upper half it shows nothing wrong; Jade's settings list "Base Teleporter"; the pylons line is red while a quarter is empty.
- [ ] Admin page: change a number, resize the window: the change is still there; + ADD then type: the letters go in the box; long values (10,000+) fit their box; the answers read in the game's language.
- [ ] Beacon name screen: type a name, resize the window: the name stays.

No new GameTests (screens and looks are client side); the settings and screen tests follow the new answers (lang keys; choices). The admin-panel listing test no longer depends on how many test players a world has gathered. 960/960 in the checkout and in the copy.


## Relocation, part 36: exact copies (2026-12-19, 1.34.0)
- [ ] Build a repeater clock beside a few blocks, let a jump carry it, then restore it with `/bsp relocation restore <id>` while the clock runs: at home it keeps the beat it had at the landing (no skipped or doubled pulse).

The exact-copy record (`relocation/ExactCopy`) is for GameTests and admin checks; it has no in-game screen. GameTests (batch `relocation_move`):
- a record of a box reads the same twice, and the same for the same build at another place;
- it names a changed block, block entity data, contents, a compass pointing out of its box, a sign's text, a scheduled tick, a taken bed, an entity's name and a saved-data record;
- a vanilla base (double chest, barrel, furnace fed by a hopper, brewing stand and campfire at work, sign written on both sides and waxed, banner, lectern with a book, jukebox playing, water cauldron, waterlogged slab, bed, lever, wire, repeater with a tick in flight, lamp, door, wheat, item frame, armour stand, named cow), moved and restored, each in a single tick: the landing is the base exactly, the old place is empty, the old place after the restore is exactly what stood at the landing, and the landing is as before.

## Relocation, part 37: exact jumps for every vanilla kind (2026-12-19, 1.34.0)
- [ ] Jump a base with a furnace mid-smelt beside a repeater clock: at the landing the furnace and the clock are where they were in their work (the clock's beat unbroken).
- [ ] A librarian at work in the base: after the jump it walks to the same lectern at the landing and sleeps in the same bed; another villager nearby cannot take either.
- [ ] Sleep in a bed in the base, jump, die: you respawn at the landing's bed. Log out before a jump, log in after it: you respawn there too.
- [ ] A lodestone compass in a chest in the base points at the lodestone at the landing.
- [ ] End crystals, a text display and an armour stand in the base arrive with it.
- [ ] Run a piston farm at the landing for a while, then restore the jump: the farm comes home as it stands at the landing.
- [ ] Try a jump with a command block or a Lootr chest in the region: it is refused.

GameTests (batch `relocation_move`), each a move and a restore through the exact-copy record: machines at work (furnaces, blast furnace, smoker, a hopper chain, brewing, campfires, a beehive with bees, a beacon with its power, a conduit), the same through a jump's normal pace, storage and looks (trapped chest, shulker box, dispenser, dropper, lectern with its page, chiseled bookshelf, decorated pot, hanging sign, banner, head, enchanting table, spawner, suspicious sand, jukebox, ender chest, barrel, potted flower, sculk blocks, bell, anvil, portal frame), redstone (power, a repeater's delay, a comparator's output, observer, button, torch, pistons extended, pushing and told to push, a note block played), parts and levels (cauldrons, candles, turtle eggs, a closed pool with sea pickles, respawn anchor, snow, amethyst, double plants, dripleaf, pitcher plant, crops at every age, berries, sapling, an open door, scaffolding), mobs that remember places (villager with job site, home and bell, bee, turtle, allay), entities (carts, boats with a rider, painting, frames, armour stand, a leashed horse, a sitting wolf, a named zombie, a skeleton riding a spider, end crystal, displays, interaction, marker), compasses, spawn points (there and, after the restore, home), light and heightmaps, a jump to the Nether and back, a sphere-shaped region, and the blocks that never move.

## Team Map, part 1: who shows on JourneyMap (2026-12-19, 1.34.0; JourneyMap on the server and the clients)
Three players: A and B in one team, C in another team (or in none), none of them operators; and an operator D.
- [ ] Start the dedicated server, then look at its log: "Team Map: JourneyMap's player radar now shows each player their team", then "set JourneyMap's Expanded Radar to ALL (was OPS)", "Hide Ops to off (was on)" and the other changes; on the next start "JourneyMap's server options left as they are". `journeymap/server/6.0/journeymap.server.global.config` now has `"worldPlayerRadar": "ALL"`, `"seeUndergroundPlayers": "ALL"` and `"hideOps": "false"`, and `config/bsp_core-team_map-journeymap.json` holds the old values.
- [ ] A and B far apart (500+ blocks) in the same world: each sees the other on the fullscreen map, moving; on the minimap B is pinned to its edge in the team colour, and shows as the team marker once within its view.
- [ ] C walks right up to A: C is not on A's minimap or fullscreen map, and A is not on C's. C at 500 blocks: still not shown.
- [ ] B goes down a mine: A still sees B.
- [ ] B goes to the Nether: B leaves A's map; back in the overworld, B is shown again.
- [ ] C joins A's team (invite, accept): within a second C shows on A's and B's maps. C leaves: gone within a second.
- [ ] Alliance with C's team: C stays hidden from A until C's team turns on coordinate sharing on the ALLIES page; then C shows on A's map (A shows on C's map only if A's team shares too).
- [ ] D (operator, in no team) sees A, B and C. D is on nobody's map. D joins A's team: still not on A's or B's map. With `[team.map] hideOperators = false` and a restart, D shows on A's and B's maps.
- [ ] With `[team.map] staffSeeEveryone = false` and a restart, D (in A's team) sees A and B only; D in no team sees nobody.
- [ ] B sneaks: B drops off A's map.
- [ ] `[team] enabled = false` and restart: A, B and C see nobody on the map; D sees everyone.
- [ ] `[team.map] enabled = false` and restart: the log lists the options put back (Expanded Radar back to OPS, Hide Ops back to on); A sees no far players at all; the record file is gone. The same with `setJourneyMapOptions = false` instead.
- [ ] Set Expanded Radar to OPS by hand in JourneyMap's options while Team Map is on, then switch Team Map off and restart: BSP-Core puts back only what it set and is still set; it never turns OPS into ALL while Team Map is off.

GameTests (`TeamMapGameTests`, default batch): teammates shown, other teams and players in no team hidden both ways, a team change counts at once; allies only while their team shares its coordinates, one way, and not after leaving the alliance; operators see everyone unless the switch is off (and then still their own team); operators hidden from players, teammates included, unless `hideOperators` is off (the operator list decides who is an operator); with teams off nobody shows but operators see everyone; with Team Map off everyone may be shown and JourneyMap's options are put back instead of set. With `-PwithJourneyMap` (see part 2) the hook and the options are checked against the real JourneyMap too.

## Team Map, part 2: the team look on JourneyMap (2026-12-19, 1.34.0; JourneyMap on the server and the clients)
Same players: A and B in a gold team, C in an aqua team allied with it (sharing). The look is B in the mock-ups (`tools/preview/team_map_concepts.html`).
- [ ] On A's minimap and fullscreen map, B is their skin's face (with its hat layer) in a round frame with a solid gold ring; JourneyMap's own marker for B is gone.
- [ ] B turns round on the spot: the gold notch on the ring points the way B faces (north up, east right), in steps, on the fullscreen map and the minimap. If A's minimap is set to turn with the player, note whether the notch still points the right way (a known risk); the ring itself should stay in place as the map turns.
- [ ] The fullscreen map shows B's name under the ring in gold (under the arrow when B is under cover); the minimap shows no name.
- [ ] Hover over B on the fullscreen map: the lines say B's name, "Team ...", how many metres away, and "Under cover" when B is under cover.
- [ ] B goes down a mine, into a roofed house or under a tree: B's face turns grey and a small down-arrow shows under the ring; back under the open sky, the face has its colours again within a second.
- [ ] C shows on A's map with a dashed aqua ring; the hover line says "Ally, team ...".
- [ ] A team with the colour black: its ring has a light edge, and the notch and name are a light grey, readable on the map.
- [ ] B walks out of the minimap's view: B is pinned to the minimap's edge in gold (JourneyMap's own pin); walks back in: the team marker again.
- [ ] B stands still for a minute with JourneyMap's Render Delay set high: B's marker does not blink.
- [ ] B sneaks, or turns to spectator: B leaves A's map.
- [ ] An operator in no team: everyone shows, as JourneyMap draws them.
- [ ] On a server with `[team.map] setJourneyMapOptions = false` and Expanded Radar on OPS: C standing next to A is not on A's minimap; B next to A is, with the gold ring.
- [ ] A leaves the server and joins again: within a second B's marker is back. Change B's skin and rejoin: the marker shows the new face. Through the proxy, go from a server with Team Map on to one with it off: other players show as JourneyMap draws them there.
- [ ] A server admin sets `[team.map] enabled = false` and restarts: everyone shows as JourneyMap draws them, by the options BSP-Core put back.

GameTests (`TeamMapGameTests`): the roster lists the team (not the player), in the team's colour, and allies only while their team shares; a player in no team has nobody; operators see everyone; the packet round trip; a roster is sent the first time, when it changes and only then, and when Team Map is switched off; under cover means no sky above (checked under a stone roof and in the open) and never in a world without a sky; the marker art (square, face three pixels to one and clipped to the circle, solid and dashed rings in the right colours, a light edge and lifted colour for black, grey face and down-arrow under cover only, the notch above the ring, the face read from a skin with its hat only where drawn). The drawing on JourneyMap is client side and checked by the list above.

With the real JourneyMap: `./gradlew runGameTestServer -PwithJourneyMap="<the pack instance's mods folder>"` also runs `team_map_against_the_real_journeymap` for real: JourneyMap made and started BSP-Core's server plugin; through JourneyMap's own events a teammate is kept, an outsider hidden, an operator sees everyone, a player JourneyMap hid stays hidden, and an outsider's leaving is not told; JourneyMap's options go from OPS / OPS / off / Hide Ops on to ALL / ALL / on / off, are saved with the old values recorded, a second start changes nothing, and putting back restores them except one the admin changed since. Without the option the test logs that it was skipped; with the option it fails if JourneyMap did not load.
## Relocation, part 38: exact jumps for BSP-Core's blocks (2026-12-19, 1.34.0)
- [ ] Jump a base with a Coin Factory pressing, a Totem Forge mid-pour, a running Illyrium Crucible and a Magnetic Centrifuge: each carries on at the landing where it was; the forge's pour stays yours.
- [ ] A Link Card in a chest (also a plain chest) and one in an item frame, written for an Accelerator in the base: after the jump both read the Accelerator's new place, and plugging one into a Decelerator links to it.
- [ ] A Totem Compass in a chest, aimed at a totem in the base: after the jump it points at the totem's new place.
- [ ] A Landing Beacon in the base: after the jump the beacon list shows it once, at its new place, with its name.
- [ ] A Base Teleporter whose chosen beacon stands in its own region: after the jump the LANDING view still has that beacon chosen.

GameTests (batch `relocation_bsp`), each a move and a restore through the exact-copy record: machines at work (Tetrium Crucible, Combination Forge, Illyrium Crucible and Magnetic Centrifuge formed, an injector); the Coin Factory pressing, the Totem Forge mid-pour and the Illyrium Refinery formed with water and dust; plasma (a totem feeding a line to a base, a formed tank with plasma carrying powers, a mob chamber, battery charger, repeater, valve, battery); a totem with upgrades, coating and a harvest spot with its projector holding chunks, a decoy, tuner, vault, transmitter, Lead-Lined Chest with a Link Card and a Totem Compass, shielding, a Link Card in a plain chest, a Landing Beacon; an Accelerator ring linked to a Decelerator; a Base Teleporter with every part, a chip in a bay, charged, its target a beacon in its own region.

## Illyrium yield: 3 nuggets per alloy (2026-12-19, 1.34.0)
- [ ] On a server whose `bsp_core-server.toml` still says `alloyNuggets = 1`, start it once: the log says "illyrium_crucible.alloyNuggets was the old default of 1 and is now 3", and the file now says `alloyNuggets = 3` and `alloyNuggetsMoved = true`.
- [ ] Put Pure Illyrium Dust and Tetrium Dust in a formed Illyrium Crucible with lava: each job gives 3 Illyrium Nuggets.
- [ ] JEI (or EMI): the Illyrium Crucible's alloy page shows 3 Illyrium Nuggets.
- [ ] Set `alloyNuggets = 1` by hand and restart: it stays 1.

GameTest (`CrucibleYieldGameTests`, batch `yield_config`): the default is 3; a saved 1 moves to 3 once and is marked; a 1 set after that stays; another value is left alone. `docs/BALANCE.md` is regenerated: an Illyrium Ingot costs 3 raw Illyrium and about 7 raw Tetrium.

## Illyrium yield modules (2026-12-19, 1.34.0)
Look A in the mock-ups (`tools/preview/illyrium_yield_module_concepts.html`).
- [ ] Craft an Alloy Yield Module (4 Illyrium Ingots, 4 Tetrium Plates, an Illyrium Processor) and a Refining Yield Module (4 Illyrium Ingots, 4 Diamonds, an Illyrium Filter). Their icons are circuit boards like the Crucible Yield Upgrade: violet nuggets under a teal crown, and a teal drop over pale dust. Tooltips: "+1 Illyrium Nuggets per alloy job" and "+17% chance of a second Pure Illyrium Dust per job".
- [ ] Illyrium Crucible screen: UPGRADES row shows three touching slots captioned MODULES, then the RF slot after a gap. Hovering over an empty module slot names the module. Only Alloy Yield Modules go in.
- [ ] Alloy with 0, 1, 2, 3 modules: 3, 4, 5, 6 Illyrium Nuggets a job; the line under the state says "Alloy: N Illyrium Nuggets a job".
- [ ] Take two modules out during an alloy job: that job makes as many as the fewest fitted while it ran; fit a module partway through a job: it counts from the next job.
- [ ] Illyrium Refinery screen: FILTER, a gap, three MODULES slots, a gap, RF. Only Refining Yield Modules go in the module slots.
- [ ] With three Refining modules and a Diamond Filter or better (an Iron Filter lasts 5 jobs), refine 20 Dirty Dust: about 30 Pure Dust come out (about half the jobs give two); the line says "Second Pure Dust: 50% a job".
- [ ] With modules fitted and the output at 63, the Refinery waits (status: output full) instead of making one; with no modules (or `secondDustChancePerModule = 0`) it fills the last space.
- [ ] A crucible and a refinery built before this version keep everything in their slots after the update.
- [ ] JEI (or EMI): the alloy page says "+1 nuggets for each Alloy Yield Module, up to three"; the refinery page says "+17% chance of a second dust for each Refining Yield Module, up to three". The guide book's Illyrium Crucible and Refinery entries end with a page for each module.

GameTests (`IllyriumYieldModuleGameTests`, batch `yield_config`): modules fit only their own slots and add a nugget each (3 to 6); real alloy jobs: a module added mid-job does not count, modules taken out for a moment cost that job, three all through make 6; real refining jobs: modules added mid-job give no second dust, three all through give two, a job waits when the output has room for one only, and fills the last space when no second dust can come; config values are put back even when a test fails; the slots sit where the screens draw them; a five-slot save loads into eight slots with its items. `docs/BALANCE.md` notes the modules (the costs are counted without them).

## Relocation, part 39: exact jumps for the pack's blocks (2026-12-19, 1.34.0)
- [ ] An Integrated Dynamics network in a base (cables, an Energy Battery, a Coal Generator, a Variable Store and a part on a cable): jump it. At the landing the network works at once (the parts read and write as before) and nothing at the old place belongs to it any more. Restore it: the same at home.
- [ ] A fuelled Railcraft World Spike and a powered AE2 Spatial Anchor in a base, no player near: after the jump the chunks round their new place stay loaded and the old place's unload. Break the moved Spatial Anchor: its chunks unload.
- [ ] A dark room lit by an Ender IO Powered Light hung on a capacitor bank: after the jump the room at the landing is lit as before, and the old place is dark (no light left hanging in the air).
- [ ] A block of raw uranium in a base, checked with a Geiger counter: after the jump the radiation is at the landing and none is left at the old place. An Electrodynamics machine of several blocks (a windmill) in a base: after the jump it works and breaking any of its blocks breaks the whole machine at the landing.
- [ ] Powah Energizing Rods round an orb, a Create water wheel turning a line of shafts, Railcraft batteries holding charge, an RFTools Matter Receiver nobody has set up: after the jump each works as before (the rods charge, the shafts turn, the batteries keep their charge, transmitters still reach the receiver).
- [ ] Blocks that only exist as part of another, or that need a neighbour: a flower pot with a Botania flower, a Botania double flower, Railcraft track kits on their rails, a Create Large Water Wheel, Create Connected's Kinetic Bridge. Jump a base holding each: each stands and works at the landing as it did.

GameTests: the every-block sweep (`relocation_every_loaded_mod_block_moves_exactly`, batch `relocation_rest`, report `relocation-sweep.txt` in the test world) places every block of every loaded mod with its default data, as a player would, and moves and restores it through the exact-copy record; every block is exact, refused by a rule, or skipped with a reason: blocks with no item of their own, blocks that do not stay where placed or cannot stand alone (the checks above), Create's Large Water Wheel and Kinetic Bridge (above), the Ender IO lights, Black Hole Units and Powah's creative cell (their own tests), and creative-only debug blocks (AE2's, Titanium's test block). Runs: plain 181, `-PwithStorage` 304, `-PwithCm` 190, `-PwithPipes` 4,642 blocks. Targeted tests, each a move and a restore through the exact-copy record: `relocation_integrated_dynamics_network_moves_exactly`, `relocation_rftools_bare_receiver_moves_exactly` (batch `relocation_exact_mods`), `relocation_a_blocks_chunk_tickets_go_with_it`, `relocation_chunk_loaders_keep_their_chunks` (batch `relocation_tickets`), `relocation_ender_io_lit_light_and_its_nodes_move_exactly` (batch `relocation_enderio`).

## Relocation, part 40: blocks no one can break stay (2026-12-20, 1.34.0)
- [ ] A Base Teleporter whose region holds a block of bedrock (or a barrier, or an end portal frame): START is refused, naming the block and where it is. Shape the region so the block is outside it: START is allowed.

GameTest `relocation_operator_blocks_and_the_never_list_refuse` (batch `relocation_move`): bedrock, a barrier and an end portal frame each refuse a move; a Shatter Totem and obsidian are not unbreakable; a shaped move that leaves the bedrock out is not refused.

## Relocation, part 41: rules that guard blocks and totems (2026-12-20, 1.34.0)
- [ ] A Base Teleporter with an Overwrite chip and a Shatter Totem, a Decoy, a Decoy Power Base or an Anti-Totem in the landing box: the landing is refused (the screen counts it), whatever the chip.
- [ ] A region whose box reaches into another team's Region Guard claim: START is refused; the same box in the team's own claim is allowed.
- [ ] During a charge, build a block in the landing box: within 10 seconds the charge ends for the landing and nothing moves.

GameTests: `relocation_overwrite_never_replaces_totems_decoys_or_anti_totems`, `relocation_a_region_reaching_another_teams_claim_refuses` (batch `relocation_claims_region`), `relocation_the_owners_own_totem_in_the_region_is_no_problem`, `relocation_a_landing_blocked_during_the_charge_cancels_it`, `relocation_the_landing_is_checked_again_as_the_jump_happens` (batch `relocation_run`), `relocation_a_restore_leaves_strangers_at_the_landing`, `relocation_a_block_entity_that_fails_to_load_comes_home_from_the_backup`, `relocation_held_places_stop_endermen_projectiles_and_random_ticks` (batch `relocation_backup`), and the shaped-edge part of `relocation_refuses_admin_blocks_and_cut_multiblocks`.

## Relocation, part 42: costs, refunds, damage and caps (2026-12-20, 1.34.0)
- [ ] A machine with a full Energy Cell and an empty Plasma Reservoir: START names the plasma it is short; with plasma but no Stability Anchor (a 5,000-block region needs one), it names the anchors short. Nothing is taken either time.
- [ ] During a charge, break the Landing Beacon: the charge ends, half the energy and plasma come back, nothing in the base breaks.
- [ ] During a charge, add blocks to the region and empty the Energy Cell: at the jump it is cancelled (half back) and nothing moves.
- [ ] Break pylons during a well-advanced charge of a large base with chests and stone: some blocks break and drop as if mined; chests break less often and spill their contents; bedrock and water never break.

GameTests (batch `relocation_run` unless named): `relocation_too_little_plasma_or_too_few_anchors_refuses`, `relocation_a_region_problem_or_an_engine_refusal_stops_the_start_before_paying`, `relocation_a_refusal_at_the_jump_gives_half_back_and_the_beacon_back`, `relocation_a_jump_the_machine_cannot_pay_for_is_cancelled`, `relocation_a_restart_mid_charge_gives_everything_back`, `relocation_a_broken_beacon_cancels_with_no_damage`, `relocation_a_steal_starting_near_cancels_the_charge_with_no_damage` (batch `relocation_run_steal`), `relocation_damage_drops_as_mined_and_spares_containers`, `relocation_damage_never_breaks_unbreakable_blocks_or_fluids`, `relocation_shock_dampeners_cut_damage_and_the_best_counts` (batch `relocation_damage`), `relocation_size_caps_refuse_too_many_blocks_or_too_wide_a_region` (batch `relocation_caps`), `relocation_a_steal_near_the_landing_refuses_it` (batch `relocation_landing_steal`); the plasma part of `relocation_blocks_added_during_the_charge_are_paid_for`.

## Relocation, part 43: landing, who may operate, the Allegiance Filter, where it works, cooldown (2026-12-20, 1.34.0)
- [ ] Place a Landing Beacon 2 blocks from the core: CHECK refuses it (the landing overlaps the region). Place one at the top of the world: CHECK refuses it (above the world).
- [ ] With a view distance of 2, walk to the edge of land never visited and place a Landing Beacon there: CHECK refuses it as land never visited, and no new land appears beyond it. Two chunks further in, CHECK passes.
- [ ] Add a TELEPORT_IN rule to an Anti Totem zone over the landing: CHECK refuses it; a zone with only TELEPORT_OUT or SET_HOME does not.
- [ ] A landing with tall grass, a water source and a lava source in it passes CHECK; a stone block in it is counted.
- [ ] With an Overwrite chip, land on a hillside: the hill's blocks inside the landing box are gone, nothing lies on the ground, and the base stands whole.
- [ ] With ten Range Upgrades the screen shows a range of 5,000.
- [ ] A teammate's Landing Beacon is listed on the core's screen and the base can land on it; a stranger's beacon is not listed.
- [ ] Right-click a core of another team: the action bar says it is not yours and no screen opens.
- [ ] A teammate with Machines access on one of the owner's totems opens the screen and can start a charge; switch off their Machines access and they cannot; a player on the totem's list who is not in the team cannot either. An admin always can.
- [ ] During a charge, the screen's shape, size, offset and beacon buttons change nothing; after CANCEL they work again.
- [ ] Press CHECK several times quickly: one landing check runs a second.
- [ ] With an Allegiance Filter in a bay, jump with a teammate, a teammate's dog, a villager and a stranger's dog in the region: the teammate and the teammate's dog go; the villager and the stranger's dog stay and float down. A villager riding the team's horse is put off and stays; the horse goes.
- [ ] Without the filter, the villager goes too. Experience orbs and arrows in the region stay behind either way.
- [ ] Players standing in the region go with the base (without the filter, strangers too): checked in-game only.
- [ ] After a jump START says the cooldown has 30 minutes left; with cooldownMinutes set to 45 on the admin page, 45 minutes.
- [ ] A Base Teleporter in a world not on the totem's allowed list, or on a server listed in disabledServers (Spawn), refuses START.

GameTests: `relocation_a_landing_over_the_region_or_off_the_top_of_the_world_refuses`, `relocation_a_beacon_off_the_list_or_gone_from_the_world_refuses`, `relocation_a_zone_keeping_teleports_out_refuses_the_landing`, `relocation_range_stops_at_the_cap`, `relocation_the_margin_round_the_landing_must_be_made_land_too`, `relocation_grass_water_and_lava_at_the_landing_count_as_clear`, `relocation_a_teammates_beacon_is_listed_and_may_be_landed_on` (batch `relocation_landing`), `relocation_a_beacon_in_a_world_without_totems_is_not_listed_and_refuses` (batch `relocation_wrong_world`); `relocation_overwrite_clears_the_landing_at_the_jump_with_no_drops`, `relocation_the_allegiance_chip_turns_the_filter_on_at_the_jump`, `relocation_the_region_and_beacon_are_locked_while_charging`, the 30-minute part of `relocation_a_charge_ends_in_a_jump` (batch `relocation_run`), `relocation_the_beacons_chunks_are_held_while_charging` (batch `relocation_landing_hold`), `relocation_the_cooldown_setting_sets_the_cooldown` (batch `relocation_cooldown_setting`), `relocation_it_works_only_in_totem_worlds_and_not_on_disabled_servers` (batch `relocation_where`); `relocation_enemies_cannot_open_the_core`, `relocation_the_action_packet_is_checked_before_it_acts`, `relocation_a_core_checks_its_landing_at_most_once_a_second`, `relocation_target_finds_the_beacon_by_its_place` (batch `relocation_screen`), `relocation_teammates_with_machines_access_and_admins_may_operate` (batch `relocation_operators`); `relocation_the_filter_lets_teammates_and_their_pets_go`, `relocation_a_refused_rider_is_put_off_the_teams_horse`, `relocation_experience_orbs_and_arrows_stay` (batch `relocation_entities`).

## Relocation, part 44: triggers, charge time, settings, shapes, the machine, the screen, backups and the api (2026-12-20, 1.34.0)
- [ ] A LEVEL trigger at level 15 fed a signal of 14 (two redstone dust from a redstone block): nothing starts; set the level to 14: it starts. CANCEL with the signal still on: it does not start again until the signal goes and comes back.
- [ ] A PULSE trigger with "cancel on loss" on: a button's pulse starts the charge and its ending does not cancel it.
- [ ] Two triggers on ALL (LEVEL): one on starts nothing, both on start it; on ANY one is enough. On ALL with PULSE: pulses 2 s apart start it, pulses 3 s apart do not.
- [ ] A trigger with no beacon chosen: the screen says no target; nothing is paid.
- [ ] With only a stranger online a trigger starts nothing; with an admin (or a teammate with Machines access) online it starts.
- [ ] One Warp Coil on top of the core: the screen's time and the boss bar's countdown match (30 s + 1 s per 1,000 blocks, less 10%).
- [ ] Ten seconds before the jump, players within 64 blocks of the region or the landing get the warning in chat; a player far off does not.
- [ ] On the admin page, a value outside its range, a base range over the cap, a server name with spaces or a list of 51 entries is refused with its message. keepDays 5 deletes a finished backup older than 5 days at the next start.
- [ ] rangePerUpgrade 200 and two Range Upgrades: range 900. rangeCap 900 holds it there with a bigger step.
- [ ] A lying cylinder or hexagon runs along the way the core faces; turn the core and the right/up/back offsets turn with it.
- [ ] A Frame or Armour between the core and an Energy Cell: the cell is not joined. An Upgrade Bay behind a conduit is joined.
- [ ] Anchors on all four sides: the screen shows both bonuses; take one away and neither shows.
- [ ] A wall of Display Panels bigger than 5 × 3 in front of the core: the public screen stops at 5 wide and 3 high.
- [ ] ANY/ALL clicked twice stays on the choice; size and offset steps never jump more than 64, and sizes stop at the side cap.
- [ ] A teammate and an admin can rename a beacon; a stranger cannot; a name longer than 32 is cut.
- [ ] Break a core that holds a taken beacon and place a new one: TAKE BEACON hands it back once, then nothing.
- [ ] A teammate's Region Guard claim at the landing is no problem; another team's totem 48 blocks from the landing refuses it, one 49 blocks off does not; the team's own totems never do.
- [ ] An Anti-Totem or a Demo Totem in the region refuses START.
- [ ] An admin joining while a move is unfinished is told; `/bsp relocation forget <id>` on it asks for `confirm`. Moderators may use list and info, not restore, forget or test.

GameTests: `relocation_a_level_trigger_needs_its_level_and_fires_once_while_held`, `relocation_a_pulse_charge_goes_on_when_the_pulse_ends`, `relocation_all_level_triggers_must_be_on_any_needs_one`, `relocation_all_pulse_triggers_must_pulse_within_two_seconds`, `relocation_a_trigger_with_no_beacon_chosen_refuses`, `relocation_charge_time_mirror_longest_and_shortest`, `relocation_the_charge_lasts_the_worked_out_time_with_its_coils` (batch `relocation_run`), `relocation_a_trigger_starts_while_an_operator_is_really_online` (batch `relocation_player_list`), `relocation_the_ten_second_warning_reaches_everyone_near` (batch `relocation_warning`); `relocation_offsets_and_lying_shapes_turn_with_the_core`, `relocation_pylons_needed_for_cylinders_and_hexagons`, `relocation_round_shapes_count_pylons_in_their_outer_two_layers`, `relocation_water_and_lava_are_counted` (batch `relocation_region`); `relocation_frames_and_armour_join_nothing_a_bay_joins_through_a_conduit`, `relocation_the_screen_view_shows_the_layout_bonuses` (batch `relocation_machine`); `relocation_the_public_screen_stops_at_five_by_three` (batch `relocation_countdown`); `relocation_any_all_is_a_choice_and_steps_are_clamped`, `relocation_the_beacon_name_packet_is_checked_on_the_server`, `relocation_held_beacons_follow_the_owner_to_a_new_core` (batch `relocation_screen`); `relocation_a_teammates_claim_never_refuses_and_no_claims_system_refuses_nothing`, `relocation_only_another_teams_totem_within_48_refuses_the_landing`, `relocation_range_settings_reach_the_range`, `relocation_settings_check_every_range_the_cap_and_the_lists` (batch `relocation_landing`); `relocation_the_keep_days_setting_reaches_the_prune`, `relocation_forgetting_an_unfinished_move_needs_confirm`, `relocation_admins_hear_of_unfinished_moves_when_they_join`, `relocation_staff_commands_ask_for_the_right_rank`, `relocation_the_api_says_where_places_are_frozen` (batch `relocation_backup`); `relocation_anti_totems_and_demo_totems_refuse_like_admin_blocks`, `relocation_the_event_names_the_landing_world` (batch `relocation_bsp`).

## Relocation, part 45: anchors kept, a jump to another world, far parts, damage, the steal edge, shaped faces (2026-12-20, 1.34.0)
- [ ] After a jump the Stability Anchors stand at the landing and the screen still counts them.
- [ ] A Landing Beacon in the Nether (above the roof, within range): START pays twice the energy and plasma the screen shows for the same base in this world; the base lands in the Nether.
- [ ] An Energy Cell joined through more than farConduit conduits (32): a jump takes twice the cost out of it.
- [ ] Break a pylon late in the charge of a base of a hundred blocks or so: a block or two of the region break, as the damage numbers say.
- [ ] A steal running 150 blocks from the landing refuses START; at 151 blocks it does not.
- [ ] A sphere-shaped region with a torch hanging just outside its edge (inside the square around it): after the jump the torch drops.

GameTests: the anchor part of `relocation_a_charge_ends_in_a_jump` (batch `relocation_run`), `relocation_a_pylon_lost_late_in_a_real_charge_breaks_the_worked_out_number` (batch `relocation_damage_run`), `relocation_a_far_cell_pays_double` (batch `relocation_far_pay`), `relocation_a_charge_to_the_nether_costs_double_and_lands_there` (batch `relocation_other_world`), `relocation_a_steal_150_blocks_from_the_landing_refuses_151_does_not` (batch `relocation_bsp`), `relocation_a_shaped_move_wakes_its_inner_faces` (batch `relocation_engine_shapes`).

## Relocation, part 46: restores of a move that stopped partway (2026-12-20, 1.34.0)
- [ ] Stop a jump of a base with a furnace mid-smelt, a brewing stand, a campfire, a hopper, a double chest, a sign, a lectern, a jukebox, beds, a door, redstone, a cow, an armour stand and an item frame by stopping the server partway (or `/bsp relocation test` on a big box and stop the server while it runs). After the restart both places are frozen; `/bsp relocation restore <id>` puts the base back exactly as it stood (contents, progress, the armour stand standing on its floor) and the landing exactly as it was.
- [ ] Do the same with players standing on the base when the server stops after they went to the landing: after the restore they stand at home where they stood, not in or under the floor.

GameTests (batch `relocation_move`): `relocation_exact_back_after_a_stop_once_captured`, `relocation_exact_back_after_a_stop_partway_through_place`, `relocation_exact_back_after_a_stop_once_placed`, `relocation_exact_back_after_a_stop_once_the_entities_went`, `relocation_exact_back_after_a_stop_partway_through_clear`, `relocation_exact_back_after_a_stop_once_cleared`, `relocation_exact_back_after_an_error_partway_through_place`.

## Relocation, part 47: restores of stopped moves, every vanilla kind (2026-12-20, 1.34.0)
- [ ] Put two villagers with a bed and a workstation each, and a bell, on a base. Stop the server while a jump of it runs, after the villagers went to the landing (or `/bsp relocation test` on a big box and stop the server partway). After the restart, `/bsp relocation restore <id>`: each villager walks back to its own workstation and sleeps in its own bed; a third villager let loose nearby takes neither.
- [ ] On a base with a piston powered in the very tick the jump starts (a button pressed just before the charge ends), stop the server right as the move starts. After the restore the piston is extended at home as it would have been.
- [ ] Restore a stopped move of a base with machines at work, chests and barrels, redstone, cauldrons and candles, a horse on a leash, a sitting wolf, item frames, a painting, a minecart, rails and a nether portal: every block, its contents and every entity stand at home as they stood when the move started.

GameTests (batch `relocation_move`): `relocation_exact_vanilla_machines_stopped_partway_through_place`, `relocation_exact_vanilla_machines_stopped_by_an_error`, `relocation_exact_vanilla_storage_stopped_once_cleared`, `relocation_exact_vanilla_redstone_stopped_once_captured`, `relocation_exact_vanilla_parts_and_levels_stopped_partway_through_clear`, `relocation_exact_vanilla_mobs_stopped_once_the_entities_went`, `relocation_exact_vanilla_mobs_stopped_once_cleared`, `relocation_exact_vanilla_entities_stopped_once_placed`, `relocation_exact_vanilla_entities_stopped_partway_through_clear`, `relocation_exact_vanilla_compasses_stopped_once_the_entities_went`, `relocation_exact_vanilla_spawn_points_stopped_once_cleared`, `relocation_exact_vanilla_light_and_heightmaps_stopped_partway_through_place`, `relocation_exact_vanilla_a_sphere_stopped_partway_through_clear`, `relocation_exact_vanilla_rails_portal_and_the_rest_stopped_once_captured`.

## Relocation, part 48: restores of stopped moves, every BSP-Core kind (2026-12-20, 1.34.0)
- [ ] Put a Remote Transmitter and a Compass Tuner on a big base (a jump of several seconds) and jump it, operating another transmitter from afar while it runs. After the jump the remote list shows the base's transmitter at the landing, and the tuner is still yours there.
- [ ] Stop the server partway through a jump of a base with machines at work, a Coin Factory, a Totem Forge mid-pour, a plasma tank and mob chamber, a totem with a projector, a Coin Vault, a Decoy Totem, a transmitter, a tuner, a Landing Beacon, an Accelerator linked to a Decelerator, and a Base Teleporter with all its parts. After the restart, `/bsp relocation restore <id>`: everything stands at home as it stood, with its owner, its chunk loading and its place in each ledger.

GameTests (batch `relocation_bsp`): `relocation_exact_bsp_machines_stopped_partway_through_place`, `relocation_exact_bsp_factory_forge_and_refinery_stopped_once_the_entities_went`, `relocation_exact_bsp_plasma_line_tank_and_chamber_stopped_partway_through_clear`, `relocation_exact_bsp_totem_projector_ledgers_and_storage_stopped_once_placed`, `relocation_exact_bsp_totem_projector_ledgers_and_storage_stopped_once_cleared`, `relocation_exact_bsp_accelerator_and_decelerator_stopped_by_an_error`, `relocation_exact_bsp_base_teleporter_parts_stopped_once_captured`, `relocation_a_held_base_keeps_its_transmitter_and_tuner_rows`.

## Relocation, part 49: restores of stopped moves, the pack mods (2026-12-20, 1.34.0)
- [ ] In the full pack, build a base with an AE2 network and drives, a Refined Storage grid, Mekanism machines at work with pipes, a Create contraption, an Integrated Dynamics network, an RFTools matter receiver, an Ender IO powered light and a Railcraft World Spike. Stop the server while a jump of it runs (partway through building the landing, or partway through clearing the old place). After the restart, `/bsp relocation restore <id>`: every block stands at home with its contents and settings, the networks form again, the receiver is listed, the World Spike and an AE2 Spatial Anchor hold their chunks at home, the Railcraft batteries keep their charge at home and none shows at the landing, and the landing is as it was.

GameTests: `relocation_every_loaded_mod_block_comes_back_from_a_stop_partway_through_place` and `relocation_every_loaded_mod_block_comes_back_from_a_stop_partway_through_clear` (batch `relocation_rest`, every block of the loaded pack mods; reports `relocation-sweep-stopped-place.txt` and `relocation-sweep-stopped-clear.txt` in the test world's folder), `relocation_a_blocks_chunk_tickets_stopped_once_captured`, `relocation_chunk_loaders_stopped_once_cleared`, `relocation_chunk_loaders_stopped_partway_through_place`, `relocation_integrated_dynamics_network_stopped_once_the_entities_went`, `relocation_integrated_dynamics_network_stopped_partway_through_place`, `relocation_rftools_bare_receiver_stopped_partway_through_clear`, `relocation_ender_io_lit_light_and_its_nodes_stopped_once_placed` (the mod tests run in the flag runs that load their mods).

## Relocation, part 50: restores of stopped moves to another world (2026-12-20, 1.34.0)
- [ ] Jump a base with a villager, a pig, a bed, a chest and a furnace to a Landing Beacon in the Nether, and stop the server at different points of the move (several tries). After each restart, `/bsp relocation restore <id>`: the base stands at home as it stood, each mob once, at home; nothing is left in the Nether, and the Nether landing is as it was.
- [ ] Before one such jump, drop an item on the base; during the wait for the restore, let a mob walk onto the Nether landing. After the restore the item still lies at home and the mob is still at the landing: a restore brings home only what the jump took.

GameTests (batch `relocation_move`): `relocation_exact_vanilla_to_the_nether_stopped_once_captured`, `relocation_exact_vanilla_to_the_nether_stopped_partway_through_place`, `relocation_exact_vanilla_to_the_nether_stopped_once_placed`, `relocation_exact_vanilla_to_the_nether_stopped_once_the_entities_went`, `relocation_exact_vanilla_to_the_nether_stopped_partway_through_clear`, `relocation_exact_vanilla_to_the_nether_stopped_once_cleared`, `relocation_exact_vanilla_to_the_nether_stopped_by_an_error`, `relocation_a_crash_between_worlds_keeps_the_home_copy_of_an_entity`, `relocation_a_crash_between_worlds_leaves_what_was_not_carried`.

## Relocation, part 51: held places give nothing away (2026-12-21, 1.34.0)
- [ ] Stop the server partway through a jump (or `/bsp relocation test` on a big box and stop it while it runs) of a base with a lever hung on its outer edge, a chest in its floor with a hopper below it outside the box, a chest minecart, a pig, a lava source and TNT. While the places wait for the restore: break and replace the block the lever hangs on from outside; try to hit, open or ride the minecart and hit the pig; try a bucket and a dispenser with a bucket on the lava; power the TNT. Nothing drops, the hopper takes nothing, the minecart and pig are untouched, the lava stays, the TNT does not light. Then `/bsp relocation restore <id>`: the base stands at home exactly as before.
- [ ] Jump a base holding a Create Redstone Link: nothing is dropped where the base stood.

GameTests (batch `relocation_harness`): `relocation_a_held_block_drops_nothing_when_its_support_outside_goes`, `relocation_held_lava_and_tnt_give_nothing_up`, `relocation_held_entities_cannot_be_hit_used_or_hurt`, `relocation_a_carried_entity_killed_while_held_is_not_made_again`, `relocation_a_hopper_takes_nothing_from_a_held_landing`, `relocation_a_stopped_restore_brings_home_what_the_landing_holds`, `relocation_a_working_move_may_not_change_another_held_place`; the pipes sweep for the Redstone Link.

## Render performance, part 1: machines hidden behind blocks are not drawn (2026-12-21, 1.34.0; best in the pack, with Entity Culling)
- [ ] Build 6 or more Coin Factory slices with Motivators (demo mode on) and stand 15 blocks in front with F3 open. Note the frame rate. Put a solid wall of stone between you and the factories: the frame rate goes back to what it is with no factories, and nothing of them shows round the wall's edges. Turn round: the same.
- [ ] Walk round each machine and look at it with the machine at each edge of the screen in turn (left, right, top, bottom), in every facing: a Coin Factory (one slice and a joined row, with Motivators), a Plasma Accelerator, a Plasma Decelerator, an Illyrium Crucible, an Illyrium Refinery, a Totem Forge, a Magnetic Centrifuge (6 layers), a Bounty Board, a Plasma Tank, a Tetrium Crucible, a Combination Forge, a Remote Transmitter and a Score Screen of 8 by 6 panels. No part of a machine blinks out before it leaves the screen.
- [ ] Walk away from each machine: it disappears at about 64 blocks (the Score Screen at 96); a big Plasma Tank at 64 blocks from its nearest side, not from its corner.
- [ ] A Totem Projector projecting Fortify: stand inside the aura cube with the projector behind a wall; the cube still shows. Switch the projector off and on again while looking at the cube from inside: it shows again at once.
- [ ] As an admin, take an Anti Totem block in your main hand: every zone's outline appears, also for zones whose block is far off or behind hills, up to 512 blocks. Put it away: the outlines go, and the cubes show only up to 64 blocks and not behind walls. A player who is not an admin sees no outline.
- [ ] Underground, build a Coin Factory in a closed cave room and look at it from the room's door and from inside: it shows whole.

No GameTests: drawing is client-side. Checked in a dev client with the pack's Embeddium and Entity Culling. 8 factories behind a wall: 455 fps before, 1,471 after, the same as with none. An automatic check of every vertex drawn by the coin factory (4 facings and a joined pair), Tetrium Crucible, Combination Forge, Remote Transmitter and an 8 by 6 Score Screen found none outside its render box.

## Relocation, part 52: crash safety (2026-12-23, 1.34.0)
- [ ] Jump a base, then kill the server process (not `/stop`) within a few seconds, before an autosave. Start it again: an admin who joins is told the move did not finish, both places are held, and `/bsp relocation restore <id>` puts the base back where it stood, with the landing as it was.
- [ ] Jump a base and wait for an autosave (or `/save-all`), then kill the server: after the restart the move is finished and nothing is held.
- [ ] Try `/bsp relocation forget <id>` on a move that stopped after its landing was built: the warning says blocks may stand at both places.

GameTests (batch `relocation_crash`): `relocation_a_finished_move_says_done_only_once_saved`, `relocation_a_crash_before_the_save_leaves_the_move_to_restore`, `relocation_a_restore_that_cannot_start_lets_go`, `relocation_a_restore_cancelled_before_it_changed_anything_keeps_its_backup`; in `relocation_backup`: `relocation_a_block_entity_that_failed_to_load_comes_home_from_the_backup_even_once_touched`, `relocation_forgetting_an_unfinished_move_needs_confirm`.

### Render performance, part 1: audit fixes (2026-12-23, 1.34.0)
- [ ] As an admin, hold an Anti Totem block so the zone outlines show, then Save and Quit to the title screen while still holding it: no crash. Join again and walk to another world (the Nether): the outlines still come and go with the block in hand.
- [ ] Stand inside a Totem Projector's aura with the projector behind a wall and press the aura key twice (hide, show): the cube comes back at once.
- [ ] On a server with `auraSphereViewDistance` set to 96, walk away from an active Totem Projector: its aura cube shows to 96 blocks.
- [ ] A Tetrium Crucible holding 9 nuggets: turn so the crucible is at each edge of the screen; the nugget pile never blinks out before the crucible leaves the screen. The same for a Plasma Tank's port ring and gauge pillars, and a Magnetic Centrifuge with a wrong block in its bottom layer (the red outline).

Checked in the scratch dev client (Embeddium and Entity Culling) with an automatic check of every vertex drawn: none was outside its block entity's render box for the machines of part 1 (Coin Factory, multiblocks, Accelerator, Decelerator, Plasma Tank, Bounty Board, Tetrium Crucible, Combination Forge, Remote Transmitter, Score Screen, Totem Projector, Anti Totem), in every facing tested; the shop and storage blocks were checked later (part 4). Behind a wall, an Anti Totem and a Totem Projector were not drawn, then drawn while the outline or aura showed, then not drawn again. 1,145 GameTests passed.

### Render performance, part 1: machines across chunk borders (2026-12-23, 1.34.0; best in the pack, with Entity Culling)
- [ ] Build a 12 by 6 by 12 Plasma Tank, fill it, and stand inside it (or right against its far side) facing away from its lowest corner: the plasma, gauges and ports all show. Turn slowly all the way round: nothing of the tank blinks out.
- [ ] Build a Magnetic Centrifuge with 6 layers, stand close and look up at its top layers so its bottom is off screen: the top stays drawn. The same for a Totem Forge's chimney, an Accelerator ring's top and a Score Screen of 8 by 6 panels with its bottom-left panel just off screen.
- [ ] Put each of these machines behind a solid stone wall (Coin Factory row, Accelerator, Magnetic Centrifuge, Plasma Tank): with F3 open, the frame rate is the same as with no machines there.
- [ ] Without Entity Culling (a plain Forge client with only BSP-Core): every machine still shows whole at screen edges; behind a wall they are drawn as before (no culling there).

Checked in the scratch dev client: from inside a 12-wide tank facing away from its lowest corner the tank was drawn every frame (FPS-1 as first built: not at all); 8 factories behind a wall were not drawn (1,034 fps against 427 in view); each of those machines drew inside its render box (the shop and storage blocks: part 4).

## Render performance, part 2: less work per frame (2026-12-23, 1.34.0)
- [ ] Look at a Trade Post up close: it looks as before (its metal grain is a little coarser, like the other machines).
- [ ] Two Vendor Posts with open shops, one showing a zombie and one a villager: both mobs show and turn their heads; the frame rate with both in view is about what it is with one.
- [ ] Join a Coin Factory slice to a row, and take one away: the walls, ribs, podium and Motivator links change at once.
- [ ] Add and remove Plasma Interfaces in a group, panels of a Score Screen, and tank blocks round a Plasma Tank Port: the frame, crosses, joined screen and port rings follow at once.
- [ ] Break a part of a formed Illyrium Crucible, Refinery, Totem Forge or Magnetic Centrifuge: the ghost of the missing part shows within a second; put it back: the machine forms and the ghost goes.
- [ ] A Compass Tuner at work counts down second by second, says "needs materials" or "no FE" when it stalls, and shows TUNE on its plate.
- [ ] Give a placed Shatter Totem a Fortify aura while standing inside where the aura will be, with the totem behind a wall: the aura cube shows at once.

Measured in the scratch dev client (Embeddium and Entity Culling), the same scene before and after: Trade Post 37,734 vertices and 0.65 ms a frame before, 3,494 and 0.11 ms after; 8 Coin Factories 1.05 to 0.80 ms; 27 Plasma Interfaces 0.15 to 0.08 ms; an 8 by 6 Score Screen 0.054 to 0.035 ms; the whole frame 480 to 730 fps with these in view. 1,145 GameTests passed.

## Render performance, part 3: detail by distance and in shader shadows (2026-12-23, 1.34.0)
- [ ] Stand 10 blocks from a Coin Factory row with Motivators and a Magnetic Centrifuge at work: everything moves as before (belts, press, rollers, gears, coins, drums, ribs). Walk back slowly: at about 24 blocks the inside goes still and plain (belts dark bands, the press frame only, no coins), the outside, screen, lit strips, glass and Motivators stay. Walk in again: the workings come back at 24 blocks.
- [ ] `config/bsp_core-client.toml` `[render] machineDetailDistance = 64`: the full workings show to 64 blocks; `= 8`: only up close.
- [ ] With a shader pack (BSL or Complementary): the machines and their shadows look right near and far; a factory's shadow has the shape of the machine.
- [ ] Without Oculus: no change from the above, no errors in the log.

Measured in the scratch dev client (Embeddium and Entity Culling), 8 factories and a 6-layer centrifuge at 40 blocks: factories 59,392 vertices and 0.87 ms a frame in full, 14,592 and 0.27 ms as their outside; centrifuge 30,360 to 9,336; the frame 416 to 717 fps; no change near. Under Oculus with BSL the shadow pass drew the outside only (14,592 vertices for the 8 factories, 1.1 ms, against about 67,800 and 4 ms in full). 1,145 GameTests passed.

## Relocation, part 53: held places, saves and screens (2026-12-23, 1.34.0)
In parts 53 to 59 a ticked step is checked by the GameTests named below it (2026-12-24); the open ones need a look in game.

- [x] While a stopped move waits for a restore, aim a dispenser with an empty bucket at a waterlogged stair and at powder snow in a held place: both stay as they are and the bucket stays empty.
- [x] While a stopped move waits for a restore, let a Create hose pulley down from outside into water in a held place: it draws nothing and the water stays; one filled from outside pours nothing in.
- [x] The same with a Mechanical Bearing against a held chest, a Refined Storage Destructor, an Ender IO Drain, an Industrial Foregoing Fluid Collector and an RFTools Builder reaching into the held place: none takes a block, an item or a fluid, and the place is whole after the restore.
- [ ] The same with a Digital Miner.
- [x] A Tinkers' Construct fluid that pushes or pulls blocks, on a held block and on a loose block beside the held place: neither moves.
- [ ] Open a wireless terminal (AE2, Refined Storage) far from the base and have someone jump the base: the terminal closes as the jump starts.
- [x] Jump a base within a few seconds of an autosave, wait for the next autosave, and kill the server a moment after it: the start-up either holds the move for a restore or finds the base whole at the landing, never half.

The kill step was checked on 2026-12-24 by ending a test server at five moments round a jump and a save and starting it again (11,520 positions, with chests, a villager, an item frame and an armour stand): held for a restore and whole at home, or whole at the landing; the ground at the landing came back exactly.

GameTests: in `relocation_harness` `relocation_a_held_waterlogged_block_and_powder_snow_give_nothing_up`, `relocation_a_carried_entity_killed_while_the_move_runs_is_not_made_again`; in `relocation_menus` `relocation_a_move_closes_screens_that_reach_from_afar`; in `relocation_crash` `relocation_a_finished_move_says_done_only_once_saved`, `relocation_a_restore_that_fails_partway_keeps_the_landings_block_events` (also its scheduled ticks), `relocation_a_loaded_chunk_that_does_not_tick_yet_is_waited_for`; in `relocation_exact_mods` (`-PwithPipes`) `relocation_a_hose_pulley_takes_and_pours_nothing_in_a_held_place`, `relocation_other_mods_machines_take_nothing_from_a_held_place` (Ranged Pumps and RFTools Builder only when loaded with `-PwithMore`).

## Relocation, part 54: mobs and frames during the lift (2026-12-23, 1.34.0)
- [x] Jump a big base (10,000 blocks or more) with a villager at its workstation, an item frame on a chest and an armour stand on a barrel: at the landing the villager keeps its work, the frame hangs, the stand stands on its barrel.
- [ ] Stand on a barrel in the region as the base jumps: you arrive on top of it, not inside.
- [x] Jump a base with item frames to the Nether: each frame hangs on its own block.

GameTests: `relocation_mobs_and_frames_wait_while_the_blocks_are_lifted`, `relocation_a_player_is_not_left_inside_a_landed_block`, `relocation_frames_move_once_to_overlapping_coordinates_in_another_world`; with pipes `relocation_ender_io_light_nodes_alone_in_their_section_are_taken`.

## Relocation, part 55: the rules of a jump (2026-12-23, 1.34.0)
- [x] Place another team's totem right beside the region, more than 48 blocks from the landing: the jump goes ahead and the totem stays. Within 48 blocks of the landing, or placed inside the region: refused. Carried by a player standing in the region (hand or inventory): the jump goes ahead.
- [x] A zone that blocks teleporting out over part of the region: START is refused. A zone that forbids placing totems over the landing: refused.
- [x] A Landing Beacon close to the world border with the region reaching past it: refused.
- [x] With an Overwrite Upgrade, a landing holding bedrock or a barrier: refused.
- [x] After a jump, a teammate breaks the core and places it again: it still rests. A teammate's other core rests too.
- [x] A LEVEL trigger left on, restart the server: no jump until the signal goes off and on.
- [ ] Start and cancel a charge with a cell on a long conduit line: half of what left the cell comes back.

GameTests (`relocation_run`, `relocation_landing`, `relocation_region`, `relocation_screen`): `relocation_a_teammates_core_waits_out_the_teams_cooldown`, `relocation_a_landed_base_cools_down_whoevers_core_it_is`, `relocation_starting_and_cancelling_over_and_over_is_held_to_one_a_second`, `relocation_a_level_left_on_fires_nothing_after_a_restart`, `relocation_a_charging_core_carried_off_gets_half_back`, `relocation_another_players_totem_beside_the_region_is_no_problem`, `relocation_a_totem_a_player_carries_refuses_nothing`, `relocation_a_zone_keeping_teleports_in_holds_the_base`, `relocation_overwrite_never_replaces_what_nothing_can_break`, `relocation_a_landing_past_the_world_border_refuses`, `relocation_a_zone_keeping_a_block_out_keeps_the_base_out`.

## Relocation, part 56: the machine's parts and their owners (2026-12-23, 1.34.0)
- [x] Place a cell touching another team's machine: their core does not show it, and it joins your own core.
- [x] As a stranger, right-click an Upgrade Bay with an empty hand and with a chip: nothing changes and you are told it is not yours. As its owner it works.
- [x] Fill an Energy Cell and a Plasma Reservoir, break them: the items' tooltips say what they hold, and placed again they hold it. Empty ones stack with new ones.
- [x] A cable or a machine beside a full Energy Cell takes nothing out of it.
- [ ] A core with no owner (`/setblock`): a player right-clicks it, reads "It is yours now" and the screen opens; a second player is told it is not theirs. Inside another team's Region Guard claim a stranger cannot take it. An admin in creative opens it without taking it.
- [x] Break and place a conduit while the core charges: the charge goes on and the jump happens.
- [x] Break the core's upper half in creative and with a bare hand: nothing drops. With a pickaxe that can mine it, one core drops from either half.
- [ ] Conduits, Display Panels and Triggers look as before in the world and in hand.
- [x] Pistons do not push them.

GameTests (`relocation_screen`, `relocation_run`): `relocation_a_core_with_no_owner_goes_to_whoever_takes_it`, `relocation_a_charging_core_with_no_owner_is_not_taken`.

GameTests (`relocation_machine`, `relocation_machine_walks`, `relocation_machine_share`, `relocation_region`, `relocation_jump_waits`): `relocation_a_conduit_replaced_mid_charge_does_not_stop_the_jump`, `relocation_parts_stay_put_and_their_items_say_what_they_hold`, `relocation_parts_join_only_their_own_teams_cores`, `relocation_a_placed_part_knows_its_placer`, `relocation_an_upgrade_bays_chips_are_its_teams`, `relocation_a_machine_changed_all_the_time_still_finishes_its_walks`, `relocation_a_long_walk_does_not_hold_up_another_cores`, `relocation_a_walk_goes_on_when_a_chunk_loads`, `relocation_a_broken_cell_or_reservoir_keeps_what_it_holds`, `relocation_the_core_drops_for_the_right_tool_from_either_half`, `relocation_a_strangers_part_outside_the_region_is_no_problem`, `relocation_a_jump_waits_for_the_machines_walk`.

## Relocation, part 57: what follows a base (2026-12-23, 1.34.0)
- [x] Fill a Plasma Tank, take one casing out so it is no longer formed, and jump with all of it in the region: at the landing, put the casing back; the plasma is there.
- [x] A Plasma Tank half inside the region: START is refused and names the tank.
- [x] A sphere region with a chest, a shop stall or a tank in the box's corner outside the sphere: they stay and hold up nothing.
- [x] A bed inside the region: its player respawns at the landing, also one who was offline during the jump. A player whose bed stands elsewhere keeps it.
- [x] A jump to the Nether with a tracker-tagged block inside: the tracker shows it in the Nether.

GameTests (`relocation_follow`, `relocation_follow_fail`, `relocation_follow_shape`, `relocation_bsp`, `relocation_exact_vanilla`): `relocation_an_unformed_tank_goes_whole_with_its_plasma`, `relocation_a_shape_leaving_a_tanks_side_out_refuses`, `relocation_tracker_tags_follow_to_another_world`, `relocation_a_ledger_that_fails_leaves_the_others_following`, `relocation_blocks_beside_the_shape_refuse_nothing`, `relocation_a_restore_moves_only_positions_in_the_shape`, `relocation_a_forgotten_moves_chunk_tickets_are_dropped`.

## Relocation, part 58: other mods' machines and networks (2026-12-23, 1.34.0)
- [x] A Refined Storage network with a cable crossing the region's edge: START is refused and names the network. All inside: the jump goes, and a crafting job under way goes on at the landing.
- [x] A Network Transmitter outside the region linked to a receiver inside: after the jump the remote part still works.
- [ ] Link a wireless grid (and a wireless crafting monitor) to the base's network and put it in a chest far away, jump the base, take it out and use it: it opens the base's network without linking again. The same after a restore, and with a player who was offline during the jump.
- [x] A Network Card linked to a receiver in the base, kept outside during a jump and put in a Network Transmitter afterwards: it reaches the receiver at the landing.
- [x] After a jump, build a new Refined Storage network where the old one stood and link a new wireless grid to it: that grid stays with the new network.
- [ ] An AE2 wireless terminal (and a wireless universal terminal) linked in the base and kept far away during a jump: it opens the base's grid without linking again, also after a restore. One linked to a new access point at the old spot stays with that one.
- [ ] Thermal energy and fluid ducts with something in them: after the jump they hold the same amount, and windowed fluid ducts show it.
- [x] A Ranged Pumps pump that had pumped its old place dry starts again below the landing.
- [x] Ballistix silos at the same coordinates in the overworld and the Nether, on one frequency: after the overworld's jumps away or is broken, a laser designator in the Nether still finds the other.
- [x] With MFFS, a mob spawning in new land gets its answer from an Interdiction Matrix without the server thread.
- [x] A pressed stone button in a base that jumps as the world saves: its timer is part of the next save.
- [ ] The same button after a real restart: it still pops out.
- [x] A Nuclear Science teleporter outside that leads into the base still leads to the old spot after a jump.
- [x] A Create shaft line, belt or fluid tank crossing the edge: refused. The whole line inside: it turns at the landing.
- [x] A Digital Miner or a Dynamic Tank half inside: refused.
- [ ] An XNet network with a Router: channels published through it work at the landing without breaking the Router.
- [x] A Sophisticated Storage or Functional Storage controller inside, one of its storages outside: refused.
- [x] In a Compact Machine's room, the tunnel in the wall names the machine's new place after a jump.
- [x] Land made a moment ago (fly there, come back, start at once): the landing check accepts it.

GameTests (`relocation_edge`, `relocation_cm`, `relocation_landing`): `relocation_create_belt_cut_by_the_edge_refuses`, `relocation_nuclear_science_teleporters_lead_where_they_should`, `relocation_a_ballistix_silo_is_found_at_the_landing`, `relocation_a_silo_in_another_world_stays_on_ballistixs_list`, `mffs_answers_off_the_server_thread_without_waiting` (`-PwithMore`), `relocation_scheduled_ticks_are_saved_after_a_save_just_before`, `relocation_a_mod_whose_handler_cannot_start_stays`, `relocation_a_handler_that_fails_to_look_refuses`, `relocation_refined_storage_network_cut_by_the_edge_refuses`, `relocation_refined_storage_crafting_task_goes_with_its_items`, `relocation_wireless_grids_and_cards_find_the_base`, `relocation_ae2_wireless_terminals_find_the_base`, `relocation_thermal_ducts_keep_what_is_in_them`, `relocation_thermal_ducts_of_a_stopped_move_keep_what_is_in_them`, `relocation_thermal_ducts_cut_by_the_edge_share_what_is_in_them`, `relocation_a_finished_ranged_pump_begins_again`, `relocation_a_network_card_left_outside_follows_the_receiver`, `relocation_create_shafts_cut_by_the_edge_refuse`, `relocation_create_tank_cut_by_the_edge_refuses`, `relocation_create_chain_and_engine_cut_by_the_edge_refuse`, `relocation_create_engine_place_is_not_rewritten`, `relocation_mekanism_machine_cut_by_the_edge_refuses`, `relocation_mekanism_multiblock_cut_by_the_edge_refuses`, `relocation_xnet_router_keeps_its_network`, `relocation_xnet_network_cut_by_the_edge_refuses`, `relocation_integrated_dynamics_network_cut_by_the_edge_refuses`, `relocation_sophisticated_storage_cut_by_the_edge_refuses`, `relocation_functional_storage_cut_by_the_edge_refuses`, `relocation_land_let_go_a_moment_ago_is_made_land` (the mods' need `-PwithPipes` or `-PwithStorage`). Also `relocation_an_items_size_is_not_rewritten` (`relocation_edge`) and, in `relocation_exact_mods` with `-PwithPipes`, `relocation_integrated_dynamics_network_to_the_nether_and_back`, `relocation_integrated_dynamics_network_to_the_nether_stopped_once_the_entities_went`, `relocation_integrated_dynamics_network_to_the_nether_stopped_partway_through_place`.

## Relocation, part 59: entities of other mods (2026-12-23, 1.34.0)
- [ ] Glue two blocks together with Create's super glue, jump, and pull them with a piston contraption at the landing: they move as one.
- [ ] Sit on a Create seat (or a Quark stool) in the region as the base jumps: you arrive still sitting.
- [ ] A Botania pool with a spark, and a chest with a PneumaticCraft logistics frame: both arrive with them on, and the frame keeps its filters.
- [ ] Park an aircraft in the region, with something in its chest: it arrives where it stood, with its load.
- [ ] Die in the region with a Quark Totem of Holding: the totem arrives at the landing and still gives your things back.
- [x] Two Nuclear Science teleporters in the region, one set to the other: after the jump the first still leads to the second. One set to nothing leads nowhere.
- [x] A Ballistix silo with a laser designator on its frequency: the designator finds the silo at the landing.
- [x] A Ranged Pumps pump that was working: at the landing it takes the fluid below its new place.
- [x] A running Nuclear Science machine that gives radiation: a Geiger counter shows it at the landing and nothing where the base stood.
- [x] A Harvest totem of yours beside the region: an ore mined where the base will land grows back only after the base has left.

GameTests (`relocation_mod_entities`, `relocation_harness`): `relocation_glue_seats_sparks_and_frames_go_with_the_base`, `relocation_glue_seats_sparks_and_frames_come_back_from_a_stop` (`-PwithPipes`), `relocation_a_balloon_a_stool_and_an_aircraft_go_with_the_base`, `relocation_a_totem_of_holding_goes_with_the_base` (`-PwithPipes -PwithMore`), `relocation_a_landmine_goes_with_the_base` (`-PwithPipes`), `relocation_the_exact_copy_reads_positions_however_a_mod_writes_them`, `relocation_harvest_waits_for_a_held_place_and_grows_after`, `relocation_a_radioactive_block_takes_its_radiation_along` (`-PwithPipes`), `relocation_a_nuclear_science_loader_keeps_its_chunks` (`-PwithPipes -PwithMore`). The every-block sweep covers more of the pack with `./gradlew runGameTestServer -PwithPipes=<mods folder> -PwithMore=<mods folder> -PmoreMods=<jar names without versions, separated by commas>`.

## Render performance, part 4: shops and storage (2026-12-23, 1.34.0)
- [ ] A Bounty Board with four or more bounties: each poster shows WANTED, the face with its hat layer, the name, the reward, the time bar, the time left and who placed it, BONUS where one runs; the pages turn; a new bounty shows at once; a board with none shows the dim scan line. Text is never behind a panel, near or far.
- [ ] Vendor Posts with different mobs: each shows its own mob, facing front, its head following you within six blocks. Change a post's mob: the new one shows.
- [ ] Put a Vendor Post on the top block of a chunk section (F3: the third "Chunk" number 15) and look up at its mob from close by, so the post itself is off screen: the mob stays. The same for a 3 by 3 by 3 Coin Vault with only its upper part in view.
- [ ] Set a Stall Display's item to its largest size and height: it shows whole at every edge of the screen.
- [ ] Play on a server with Vendor Posts, leave and join another a few times: memory use (F3) does not climb with each join.

Checked in the scratch dev client (Embeddium and Entity Culling) with a stocked market: 4 full Bounty Boards 0.78 to 0.16 ms a frame (152 to 16 changes of drawing type), a close-up of a board the same before and after; from above a chunk border a Vendor Post's mob and a joined vault were not drawn before and are now; nothing any of these blocks drew was outside its render box. Bounties, stock, mobs and icons were set on the test client; a Demo Totem was checked with a hat, not with a full look.

## Render performance, part 5: detail by distance on the other machines (2026-12-23, 1.34.0)
- [ ] Walk back from each of these at work, past 24 blocks and in again: Plasma Accelerator (delivering), Plasma Decelerator, Illyrium Crucible, Illyrium Refinery, Totem Forge (mid-pour), a 3 by 3 by 3 Coin Vault, Tetrium Crucible, Combination Forge, Bounty Board with bounties, Compass Tuner at work. Up close they are as before. Past 24 blocks they keep their shape, colours, screens, tank levels and big moving parts; rivets, small lamps, vault keyholes, poster small print and the tuner's countdown go. The change at 24 blocks does not catch the eye.
- [ ] The Accelerator's and Decelerator's blue glow shows near and far.
- [ ] With a shader pack: these machines' shadows have the right shape.

Measured in the scratch dev client (Embeddium and Entity Culling), one of each at 30 to 38 blocks: 27,362 vertices in full, 15,660 as their outside only; the same vertex counts in full as before the change. With Oculus and BSL every one of them drew its outside only in the shadow pass.

## Render performance, part 6: Coin Factory still parts kept ready (2026-12-23, 1.34.0)
- [ ] **In the full pack first** (it has ImmediatelyFast, which cannot load in a dev client): Coin Factories, single and in joined rows, in all four facings, at work, switched off and with Motivators. Every part is there, in place, lit like the blocks round it, and nothing flickers.
- [ ] The lit strips pulse together as before; belts, press, rollers, pumps, coins and Motivators move.
- [ ] Join and part slices, add and remove Motivators, switch a factory off and on, put a torch beside it and take it away: the machine follows at once.
- [ ] F3+T (reload textures) and switching a resource pack: the factories come back with the right textures.
- [ ] Turn a shader pack on and off with factories in view: right each time.
- [ ] Leave the world and join again, change dimension: no errors in the log.

Measured in the scratch dev client (Embeddium and Entity Culling), 12 slices, the stored parts switched on and off in turn in one run: 1.68 to 0.82 ms a frame at 10 blocks, 0.61 to 0.38 ms at 40; vertices sent 86,520 to 29,280 and 21,144 to 3,696. Pictures before and after with the animation held still differ only in the glass. After a resource reload the factories looked the same. Under Oculus with BSL the vertex counts are as before.

## Render performance, part 7: still parts kept ready on five more machines (2026-12-23, 1.34.0)
- [ ] **In the full pack** (ImmediatelyFast, with part 6): a Magnetic Centrifuge of 6 layers, a 3 by 3 by 3 Coin Vault, an Illyrium Crucible, an Illyrium Refinery and a Totem Forge, in different facings, idle and at work: every part in place, lit like the blocks round it, nothing flickers.
- [ ] They move as before: the drums turn against each other, the crucible's cross and rings, the refinery's agitator and ring, the forge's wheels, dial and pour; lamps, screens, tank levels and progress bars follow.
- [ ] Fit an RF upgrade, change a port's side setting, put in a filter, add a centrifuge layer: the machine shows it at once.

Measured in the scratch dev client (Embeddium and Entity Culling), the stored parts switched on and off in turn in one run, at 10 blocks: centrifuge 0.64 to 0.24 ms a frame and 29,878 to 744 vertices sent; all five together about 0.95 to 0.49 ms. A sharper picture check (part 8) found the clear cover of the Totem Forge's pour button missing and a Refinery lamp flush with a pipe band; both are put right. With it running, 18 meshes were made in 8 seconds (at changes of state), not one a frame. Under Oculus with BSL everything is drawn as before.

## Render performance, part 8: still parts kept ready on the rest of the machines (2026-12-23, 1.34.0)
- [ ] **In the full pack** (ImmediatelyFast, with parts 6 and 7): several Accelerators, Decelerators, Bounty Boards, Tetrium Crucibles and Combination Forges in one place, in different facings, idle and at work: every part in place, lit like the blocks round it, nothing flickers.
- [ ] The metal of the Accelerator and Decelerator is shaded the same from every side as you walk round it, and in the Nether.
- [ ] A bounty posted, raised or run out shows on every board at once; the time bars and the lantern still move.
- [ ] A Tetrium Crucible or Combination Forge standing behind a Refinery's glass tank, a Plasma Tank or a totem's aura is seen through it, tinted.
- [ ] The Totem Forge's red pour button sits under its clear cover (front, bottom right).

Measured in the scratch dev client (Embeddium and Entity Culling), 6 Accelerators, 6 Decelerators, 12 Bounty Boards, 16 Tetrium Crucibles and 16 Combination Forges in one view, the stored parts switched on and off in turn: whole frame 5.01 to 3.70 ms near, 3.58 to 2.54 ms far. Picture check: three shots each way with the animation held still, counting only pixels that differ the same way in all of them. What is left is edges one pixel wide, and the faces on the Bounty Board, which are now lit evenly. Under Oculus with BSL everything is sent in full, as before.

## Render performance, part 9: aura cubes with the grid near you (2026-12-23, 1.34.0)
- [ ] Walk up to the wall of a Fortify cube from outside: from afar only the edges and the faint sides show; the one-block grid fades in from about 6 blocks and is clear at 2 or 3. Nothing pops in or cuts off hard as you walk along the wall, past a corner and through it.
- [ ] Inside a big cube (radius 15), away from every wall: edges and faint sides, no grid. In a corner: the grid on both walls.
- [ ] The grid lines sit on block borders, so you can count blocks along the wall and build up to it.
- [ ] A totem with Fortify and Healing Aura, and a Totem Projector sending both: two cubes in their own colours, both easy to read.
- [ ] A machine, a chest and a mob behind the cube's side are still seen through it.
- [ ] In the full pack (ImmediatelyFast): the same.
- [ ] With a shader pack on: the edges and the grid near you, no tinted sides, and everything inside the cube is seen clearly. Turn the pack off and on again: the sides come back and go.

Measured in the scratch dev client (Embeddium and Entity Culling), the old and the new cube switched in turn, six totems with Fortify and Healing Aura at the top level: whole frame 5.4 to 1.2 ms; under Oculus with BSL, 56 to 5.8 ms. A Projector sending both at level 5: 15,288 to about 1,280 corners a frame beside its wall.

## Render performance, part 10: the Base Teleporter's blocks (2026-12-24, 1.34.0)
- [ ] **In the full pack** (ImmediatelyFast, with parts 6 to 8; shaders off): a teleporter with Energy Cells, Plasma Reservoirs at different fills, Warp Coils, Stability Anchors, an Upgrade Bay with chips, Teleport Pylons and joined and single Landing Beacons. Every moving piece is there, in place, and nothing flickers: the cells' cores and rings, the anchors' gyros, the coils' pulse, the pylons' cap and beam, the core's rings, orb and arcs, the holograms.
- [ ] The plasma in the reservoirs, the core's orb and the cells' cores keep moving on their skin, also with only cells or only the core in view.
- [ ] Fill and drain a reservoir, put in and take out a chip, join and part reservoirs and landing pads, stack a pylon: the block follows at once.
- [ ] Put a torch beside an anchor and take it away: the gyro's light follows. The same metal looks right in the Nether.
- [ ] A core with Display Panels, 5 wide and 3 high, in each facing: walk past it and look along it so that only one end is in view: the screen never vanishes. Add and take away panels: the same.
- [ ] Four joined landing pads: look so that only the middle of the pad is at the edge of the screen: the hologram stays.
- [ ] Walk away from the machine: past 24 blocks nothing visibly changes; past 64 the core's screen and engine are gone (it was 96 blocks).
- [ ] A pylon in front of a wide screen: its beam shows in front of the screen, with shaders on and off.
- [ ] With a shader pack: the machine looks as before; its shadow is that of the frames, without the workings inside.
- [ ] F3+T with the machine in view: it comes back with the right textures.

## Relocation, part 60: the Relocation Input Port (2026-12-24, 1.34.0)
- [ ] Craft one in the pack: 1 Tetrium Ingot in the middle, 4 steel ingots in the corners, 4 bronze ingots on the sides, from any mod. JEI and EMI show the recipe and an information page.
- [ ] A new port: black sockets, the dial on top points at neither sign, Jade says it is not set, and no cable fills the machine through it.
- [ ] Right-click it: the screen shows cable, port and machine. ENERGY turns the sockets and the glass orange, PLASMA blue; the dial turns to the bolt or the drop. The screen follows at once, and a second player sees the block change.
- [ ] Set to energy, with a cable of Mekanism, Thermal, Powah and Flux Networks in turn: the Energy Cells fill, all by the same share; the screen and Jade show about the FE/t the cable brings.
- [ ] Set to plasma, at the end of a Plasma Cable run: the cable reaches into the port and the Plasma Reservoirs fill together. Set it back to energy: the cable lets go.
- [ ] A cable straight on an Energy Cell or a Plasma Reservoir fills nothing.
- [ ] The core's NEEDS view: a gold line while there is no port, or none for energy or for plasma; no line with one of each.
- [ ] A player who may not use the core right-clicks the port: a refusal, no screen.
- [ ] Jump a base with both ports and their cables: at the landing they are set as before and still fill the machine.
- [ ] With a shader pack, and in the full pack: the glass, the glowing sockets and the pulsing rings look right and do not flicker.

Seen in a scratch dev client (no shaders, without the full pack): the three states alone, joined to a machine with a Mekanism cable and a Plasma Cable, the port's screen in each state, and the NEEDS line.

GameTests (class `RelocationPortGameTests`, batches `relocation_port` and `relocation_port_far`): what a port joins and does not; the only way in, and nothing out; even shares with nothing made or lost; far cells last; who may set it, how near, and only to a real type; the screens' numbers and the mirrored bonus; a Mekanism cable laid before the port was set; a Plasma Cable run into two reservoirs. Each of the eight fails with a fault put in on purpose.

## Plasma network, part 1: figures and shares (2026-12-25, 1.34.0)
- [ ] Your line of 18 coin factories: with Jade, every cable that feeds a factory shows its mB/t, and the Plasma Interface's map gives every injector the same figure (a factory with two injectors gets two shares; one behind a Plasma Repeater gets a tenth less per repeater).
- [ ] Put a second Plasma Interface, with no extractor, on the same line: the figures stay.
- [ ] Break the first interface: every cable says "No plasma flowing" at once, and repeaters and valves go dark.
- [ ] Two totems on one line: the cable between both and a machine shows the sum.
- [ ] A projector with a full base and injectors on one line: the injectors get nearly all of the plasma, and the projector's powers stay on.
- [ ] A Plasma Tank on the same line as machines: the machines are fed first, and the tank fills with what they leave.

GameTests (class `PlasmaNetworkGameTests`, batch `plasma_network`): fourteen, with part 2; the two 18-machine layouts are a split into branches (even before the fix) and a loop.

## Plasma network, part 2: the map and the scanner (2026-12-25, 1.34.0)
- [ ] Craft the Plasma Network Scanner and look at it in the hand, in the inventory and in JEI.
- [ ] Right-click with it: a cable, repeater, valve, interface, extractor, injector, charger, Tank Port, tank block, projector and its base, and a Coin Factory with an injector on it. Each opens the same map. Sneak + right-click uses the block as usual.
- [ ] On your line of 18 coin factories: red cables and "x/500" on the factories while plasma is short; take factories off until it is enough: blue, then violet with "…spare".
- [ ] Click a cable, a machine and an extractor on the map: the box on the right gives its name and figures. Labels that would cover each other are left out; zooming in shows more.
- [ ] A line fed by two totems shows both and the sum. A line fed by a tank shows the tank as its source.
- [ ] A player who may not use the totem gets "Only players who may use this network can see its map"; a block with no plasma gets "No plasma network runs here".
- [ ] A long line (200 cables or more): the map stays smooth while turning it.
- [ ] Read the map at GUI scale 2, 3 and 4.

## Relocation, part 61: the backup is checked before a jump (2026-12-25, 1.35.0)
- [ ] A jump of a large base (5,000 blocks or more) in the pack: the pause as it starts is no longer than you find acceptable (the log line "BSP-Core relocation: ... moved ..." gives "backup ... ms").
- [ ] On a test server only: make `world/bsp_core/relocations` read-only, charge a jump and let it end. Nothing moves; the core says the backup could not be saved; all energy and plasma, the Landing Beacon and its name are back; there is no cooldown. Make the folder writable again: the next jump goes.

GameTests: `relocation_a_damaged_backup_changes_nothing`, `relocation_a_backup_cut_short_changes_nothing`, `relocation_a_backup_of_something_else_changes_nothing`, `relocation_a_jump_with_a_bad_backup_gives_everything_back`.

## Relocation, part 62: the full rollback, blocks and contents (2026-12-25, 1.35.0)
Nothing to try in game yet: the command that starts it comes with a later part. GameTests (class `RelocationRollbackGameTests`, batches `relocation_rollback` and `relocation_rollback_stopped`): eight.

## Relocation, part 63: the full rollback, mobs, players and cooldown (2026-12-25, 1.35.0)
Nothing to try in game yet, as for part 62. GameTests: `relocation_rollback_brings_the_mobs_back_as_they_were`, `relocation_rollback_brings_players_home_safely`, `relocation_rollback_of_a_jump_ends_its_cooldown`, `relocation_a_damaged_copy_of_the_mobs_changes_nothing`.

## Relocation, part 64: undoing a full rollback (2026-12-25, 1.35.0)
Nothing to try in game yet, as for part 62. GameTests: `relocation_rollback_can_be_undone`, `relocation_undo_leaves_no_second_mob`, `relocation_undo_asks_and_refuses_as_a_rollback`, `relocation_undo_goes_on_after_a_stop`, `relocation_undo_keeps_totems_and_lists_in_step`; the two-worlds and cooldown tests of parts 62 and 63 undo theirs too.

## Relocation, part 65: the rollback commands, preview and lock (2026-12-25, 1.35.0)
Try it on a copy of a real base in the full pack first. All as an admin; `/bsp relocation list` gives the id.
- [ ] Jump a base, then change it at the landing: take items out, put others in, break and add a few blocks, kill a mob. `/bsp relocation rollback <id>` lists what differs and changes nothing.
- [ ] `/bsp relocation rollback <id> confirm`: the base is at its old place as it was just before the jump, the mob too; the landing is as it was before the jump; nothing on the ground.
- [ ] `/bsp relocation undo <id>`, then with `confirm`: the base is at the landing again with your changes in it.
- [ ] Build something at the old place and roll back again: it refuses and says where. `confirm replace` runs it.
- [ ] Stand in the base during a rollback: you end up at a safe spot in it, with your inventory.
- [ ] Jump the base again after an earlier jump: rolling the older one back is refused, naming the newer one.
- [ ] `/bsp relocation lock <id>`: `list` and `info` show it, `forget` is refused; after `unlock` it works.
- [ ] A moderator who is not an admin can use `list` and `info` only.
- [ ] A base with a Compact Machine: the preview lists its room (see part 72).
- [ ] A large base: how long the server pauses for the preview and as the rollback starts.

GameTests: `relocation_rollback_command_previews_then_runs`, `relocation_rollback_api_previews_then_runs`, `relocation_a_locked_backup_is_never_deleted`, `relocation_preview_names_storage_kept_elsewhere`.

## Relocation, part 66: Refined Storage in a full rollback (2026-12-25, 1.35.0)
On a copy of a real base in the full pack.
- [ ] Jump a base with a controller, disk drives (item and fluid disks), storage blocks and autocrafting. At the landing take items out of the network, take one disk out of a drive and break a storage block. `/bsp relocation rollback <id>` counts the items and does not name Refined Storage as not covered.
- [ ] Run it: the network runs at the old place with everything in it that was there before the jump, the settings and patterns too.
- [ ] The disk you took and the broken storage block's item still hold what they held, and using them changes nothing in the base.
- [ ] A wireless grid linked before the jump works again.
- [ ] Undo it: the network at the landing is as you left it.
- [ ] Extra Storage disks and Cable Tiers machines: the same. A portable grid with a disk in it, placed in the base: the same.

GameTests (`-PwithPipes`): `relocation_rollback_brings_refined_storage_contents_back`, `relocation_rollback_reaches_portable_and_wireless_grids`, `relocation_rollback_of_refined_storage_goes_on_after_a_stop`, `relocation_preview_names_an_old_backup_without_stores`.

## Relocation, part 67: Sophisticated Storage in a full rollback (2026-12-26, 1.35.0)
On a copy of a real base in the full pack.
- [ ] Jump a base with barrels, chests, shulker boxes, a storage controller, and a chest with a packed barrel and a full shulker box in it. At the landing take items out, break a shulker box and take the packed ones. `/bsp relocation rollback <id>` counts the items and does not name Sophisticated Storage as not covered.
- [ ] Run it: every storage has at the old place what it had before the jump, with its upgrades and settings, and the controller reaches them. The packed ones in the chest open with what they held.
- [ ] The ones you took still hold what they held, and using them changes nothing in the base.
- [ ] Undo it: the storages at the landing are as you left them.
- [ ] Link a barrel in the base with one outside it (Ender Linker), jump, take items out through the one outside, roll back: the preview says "1 linked storages", both barrels are still linked and show what is left.

GameTests (`-PwithStorage`): `relocation_rollback_brings_sophisticated_storage_contents_back`, `relocation_rollback_reaches_a_box_in_a_packed_barrel`, `relocation_rollback_leaves_linked_storage_as_it_is`.

## Relocation, part 68: Sophisticated Backpacks in a full rollback (2026-12-26, 1.35.0)
On a copy of a real base in the full pack.
- [ ] Jump a base with backpacks placed in it (one with upgrades, one next to a storage controller) and a chest with a full backpack that has another in it. At the landing take items out, pick a placed backpack up and take the one in the chest. `/bsp relocation rollback <id>` counts the items and does not name Sophisticated Backpacks as not covered.
- [ ] Run it: every backpack has at the old place what it had before the jump, with its upgrades, settings and colours. Put items in and take some out, close it and open it again: it shows what you left.
- [ ] The ones you took still hold what they held, and using them changes nothing in the base.
- [ ] Undo it: the backpacks at the landing are as you left them.
- [ ] Link a backpack in the base with one outside it (Ender Linker), jump, take items out through the one outside, roll back: the preview says "1 linked storages", both are still linked and show what is left.

GameTests (`-PwithStorage`): `relocation_rollback_brings_backpack_contents_back`, `relocation_rollback_shares_no_unused_backpack`, `relocation_rollback_leaves_linked_backpacks_as_they_are`.

## Relocation, part 69: Mekanism in a full rollback (2026-12-26, 1.35.0)
On a copy of a real base in the full pack.
- [ ] Jump a base with a filled Dynamic Tank, a charged Induction Matrix, a running boiler, turbine or reactor, a placed personal chest and a chest with a packed one in it. At the landing drain and discharge them, break one multiblock and take the packed chest. `/bsp relocation rollback <id>` does not name Mekanism as not covered.
- [ ] Run it: every multiblock forms at the old place with what it held just before the jump, and works. The chests have their items.
- [ ] The packed chest you took still holds what it held, and using it changes nothing in the base.
- [ ] Undo it: the multiblocks and chests at the landing are as you left them.
- [ ] A QIO drive array in the base: its drives have at the old place what they had before the jump.
- [ ] A Quantum Entangloporter in the base with another outside it on the same frequency: the preview says "1 linked storages", and what is on the frequency is not changed.
- [ ] A larger personal chest of Evolved Mekanism, packed: as the plain one.

GameTests: `relocation_rollback_brings_mekanism_contents_back`, `relocation_rollback_rebuilds_a_broken_mekanism_tank`, `relocation_rollback_of_qio_drives_and_entangloporters`; `relocation_rollback_brings_a_larger_personal_chest_back` only with Evolved Mekanism loaded (skipped in every normal run).

## Relocation, part 70: Dank Storage in a full rollback (2026-12-26, 1.35.0)
On a copy of a real base in the full pack.
- [ ] Jump a base with a filled dank in a dock, one in a chest and one in a backpack. At the landing take items out of all three and put others in. `/bsp relocation rollback <id>` lists the frequency of each and says that other danks on it go back too. It does not name Dank Storage as not covered.
- [ ] Run it: all three hold what they held just before the jump, also stacks far over 64.
- [ ] A dank on the same frequency in a player's pocket shows the same items as the one in the base.
- [ ] With that player's dank screen open while the rollback runs: the screen closes, and opened again it shows the items that came back.
- [ ] A dank upgraded to a higher tier at the landing: it comes back as the tier it was, with what it held.
- [ ] Undo it: the danks hold what they held just before the rollback.

GameTests (`-PwithStorage`): `relocation_rollback_brings_dank_contents_back`, `relocation_rollback_of_a_shared_and_an_unused_dank`.

## Relocation, part 71: RFTools in a full rollback (2026-12-26, 1.35.0)
On a copy of a real base in the full pack.
- [ ] Jump a base with a Modular Storage with items in its module, and a filled storage module in a chest. At the landing take items out of both and put others in. `/bsp relocation rollback <id>` counts the items and names no RFTools block as not covered. Run it: both hold what they held just before the jump.
- [ ] A storage module a player took since the jump keeps what is in it; the one that comes back has its own items, and changing one leaves the other alone.
- [ ] With a player's Modular Storage or Storage Scanner screen open while the rollback runs: the screen closes, and opened again it shows the items that came back.
- [ ] A Dimensional Cell network with every cell in the base: after a jump its screen still shows all its cells and energy. Drain it at the landing and roll back: the energy is back.
- [ ] A Dimensional Cell network with one cell in the base and one elsewhere: the preview names it, and a rollback leaves its energy as it is.
- [ ] A bank of Power Cells drained at the landing holds its old energy after a rollback.
- [ ] Undo it: modules and cells hold what they held just before the rollback.

GameTests (`-PwithPipes`): `relocation_rollback_brings_rftools_modules_back`, `relocation_rollback_brings_rftools_energy_back`.

## Relocation, part 72: Compact Machines in a full rollback (2026-12-26, 1.35.0)
On a copy of a real base in the full pack.
- [ ] Jump a base with a Compact Machine whose room holds chests, machines at work, an animal and tunnels. At the landing go in through the machine: empty a chest, break a wall of blocks, put others down, kill the animal, take a tunnel off. `/bsp relocation rollback <id>` lists the room and counts the items. Run it: the room is as it was just before the jump, and the tunnels carry items again.
- [ ] Break the machine at the landing, then roll back: the machine at home opens into the same room.
- [ ] A machine in the room, leading to a second room: that one is listed and goes back too.
- [ ] A Compact Machine item in a chest of the base: its room is listed and goes back too.
- [ ] A second machine outside the base that leads to the same room: the preview says where it is, and it still opens into the room after the rollback.
- [ ] Stand in the room, where a block that was mined comes back, while the rollback runs: you are moved to a free spot in the room.
- [ ] A Refined Storage or Mekanism setup in the room: its contents are as before the jump.
- [ ] Undo it: base and rooms are as they were just before the rollback.
- [ ] Watch the server's tick time while a base with several large rooms jumps and is rolled back.

GameTests (`-PwithCm`): `relocation_rollback_brings_compact_rooms_back`, `relocation_rollback_of_a_compact_room_doubles_nothing`, `relocation_rollback_brings_other_mods_storage_in_a_compact_room_back`.

## Relocation, part 73: every kind of block in a full rollback (2026-12-26, 1.35.0)
On a copy of a real base in the full pack. Jump it, break the blocks named below at the landing, then `/bsp relocation rollback <id> confirm`.
- [ ] A named waystone is back under its name, and is in the list of a player who had not visited it since. (Breaking it makes players forget it: whoever knew it may have to click it once more.)
- [ ] A Travel Anchor and an Ender IO Travel Anchor are back under their names, and you can travel to them.
- [ ] A Matter Transmitter that dialled the base's Matter Receiver still reaches it, by the same name.
- [ ] An XNet controller with several channels goes on moving items through the same connectors.
- [ ] An Integrated Dynamics network, Thermal ducts with energy and fluid in them, and Railcraft batteries work and hold what they held.
- [ ] An AE2 Things disk in an ME Drive shows its old items in a terminal. One a player took keeps its own, and the two share nothing.
- [ ] An Infinity Backpack in a chest holds what it held; a Deep Resonance tank has its liquid and a generator its energy.
- [ ] An AE2 Spatial Anchor keeps its chunks loaded.
- [ ] A backpack or shulker box nobody had used before the jump, filled at the landing and left in the base, is empty again.
- [ ] The preview counts the items in AE2 cells.
- [ ] Watch the server's tick time in the preview and the rollback of your biggest base (in the dev server: 262,144 positions with 8,192 filled chests, about 0.2 s and 0.4 s at worst).

GameTests: every `_rolled_back` and `_rolled_back_the_other_half` test, the two rollback sweeps `relocation_every_loaded_mod_block_comes_back_by_a_rollback` and `..._once_broken` (reports `relocation-sweep-rolled-back.txt` and `relocation-sweep-rolled-back-broken.txt` in the world folder), `relocation_rollback_tells_what_could_not_be_put_back`; `-PwithPipes`: `RelocationRecordsRollbackGameTests`; `-PwithStorage`: `relocation_rollback_empties_a_backpack_first_used_since`, `relocation_rollback_empties_a_packed_storage_first_used_since`.

## Relocation, part 74: XyCraft, shared storage, away players, pets, spatial cells, rollback after a restore (2026-12-26, 1.35.0)
On a copy of a real base in the full pack.
- [ ] XyCraft (it can't load in the test server, so only this checks it): with a formed XyCraft tank in the region the core refuses and names its valve's place. Empty it and take the valves away: the base jumps.
- [ ] Ender Storage chest and tank, Ender Drawer, Powah Ender Cell, Rift Chest, vanilla Ender Chest: after the jump each opens the same shared storage. Put something in, break one at the landing, roll back: it is home on the same colours or channel, with what is in the storage now. The preview counts them as linked storages.
- [ ] Log out inside the base, let someone jump it, log in: you stand in the base at the landing. The same after a restore, a rollback and an undo. Log out outside the region: you join where you were.
- [ ] Take a pet from the landing far away, go home without it, roll back: it is at home. Go to where you left it: it is not there too.
- [ ] A spatial storage cell with a build, a full chest and an animal in it, in a chest or a Spatial IO Port of the base: jump, let the build out at the landing and put something else in, roll back. The preview lists the cell by its SP number, and the cell holds its first build again. Undo it.
- [ ] `/bsp relocation restore <id>` first, take things out of the base at home, then `/bsp relocation rollback <id>`: the preview says the base is home already. Run it: the base is as it was just before the jump. Undo it: it is as it was just before the rollback.
- [ ] Watch the server's tick time as a base with several 128-block spatial cells jumps (in the dev server: one of them, half full, about 0.2 s at worst, for the jump and for the rollback).

GameTests: `relocation_a_player_away_follows_the_base`, `relocation_rollback_leaves_one_of_a_pet_out_of_reach`, `relocation_rollback_after_a_restore`, `relocation_operator_blocks_and_the_never_list_refuse`, every `_rolled_back_at_home` test, `relocation_exact_back_after_a_raid_at_home_by_a_rollback`, the sweeps `relocation_every_loaded_mod_block_comes_back_by_a_rollback_at_home` and `..._once_broken_at_home` (reports `relocation-sweep-rolled-back-home.txt` and `relocation-sweep-rolled-back-home-broken.txt`); `-PwithPipes`: `relocation_rollback_brings_spatial_cells_back`; `RelocationSharedRollbackGameTests` (Ender Drawer with `-PwithStorage`, Ender Cell with `-PwithPipes`, Ender Storage with `-PwithPipes -PwithMore=<mods folder> -PmoreMods=CodeChickenLib,EnderStorage`).

## Coin Vault access and the coin in the press (2026-12-26, 1.35.0)
Network protocol 31: every server and every player needs the same build.
- [ ] Vault, Access tab: type the name of someone who is offline and has played before. They are on the list with a grey dot, and can open the vault when they join. On a network, also someone who has only joined another server.
- [ ] A mistyped name: "No player called X has joined", and nobody is added.
- [ ] Turn TEAM on: a teammate opens the vault, also one who was offline when you turned it on. Invite someone: they get in. Kick them while they have the vault open: it closes.
- [ ] Leave the team and join it again: the switch is off.
- [ ] A teammate can move coins, but can't add players, turn the switch, buy upgrades or redeem.
- [ ] Pick the lock of a vault with an Alarm while its team is let in: the teammates are warned.
- [ ] Coin Factory: start a press. The blank sits in the middle of its lane, becomes the coin halfway, and its edge fills round. Pointing at the lane says the coin is held there. Look at the controller with Jade.
- [ ] Break the controller mid-press: the blank drops with the rest. The same with a coin being re-pressed: it drops with its old team stamp.
- [ ] Both screens at every GUI scale.

## Totems aboard a construct (BSP-Mobile requests M-R1, M-R2 and MR-B1; 2026-12-25, 1.35.0)
Needs BSP-Mobile and Valkyrien Skies 2. BSP-Mobile's own tests L1 to L8 cover the same ground.
- [ ] A Shatter Totem aboard a construct: its screen opens and stays open beside it, also after the construct has moved; it closes when you are left behind.
- [ ] A second player steals it from beside the construct. The countdown waits while they are out of range, and goes on when they are back.
- [ ] Fortify, Healing, Ward, Alarm and Tripwire work round the construct, also after it has moved. The aura cube is drawn round the construct.
- [ ] A Totem Projector aboard: its powers reach players round the construct.
- [ ] The Totem Compass points at the construct and follows it.
- [ ] Recall brings the owner beside the construct.
- [ ] TNT beside a construct and beside land covered by Fortify: both are spared as often as the level says.
- [ ] A totem with Anchor aboard: its chunk map shows the land under the construct, and a chunk picked there stays loaded (`/bsp links held` lists it, with the chunk the block is stored in as one more).
- [ ] Pick chunks on land, then assemble the construct, and take it apart again: see whether the picks came along or have to be made again.
- [ ] Fly it with nobody near (or watch from another player's place): the construct goes on moving, the land ahead loads and the land behind is let go. Watch the server's tick time at full speed over land nobody has visited.
- [ ] Restart the server with such a construct in the air: after the start its totem still holds the land under it.
- [ ] A friend on a totem's access list may use a locked core of the owner (BSP-Mobile's side of `isFriend`).
- [ ] Without BSP-Mobile: totems, steals, auras and the compass are as before.

GameTests (class `MobileTotemGameTests`, batch `mobile_totems`, and `relocation_a_totem_aboard_a_construct_refuses_a_landing_near_the_construct`): run without BSP-Mobile. A stand-in class with the same two calls plays the construct and is found by name the same way.

## Requests from other mods, and a repeater's reach (2026-12-27, 1.36.0)
In the full pack, with JAOPCA, Tinkers' Construct and Almost Unified.
- [ ] Nine Tetrium, Magnatite or Illyrium Ingots in a crafting table still make BSP-Core's own block, and the block gives nine back.
- [ ] JEI, uses of the Tetrium, Magnatite, Illyrium and Charged Magnatite Ingot: no recipe gives back more metal than it takes, with Tinkers' melting and casting above all (it can't load in the test server).
- [ ] JEI, uses of the raw metals and ores: nothing new, no dusts or doubled ore.
- [ ] A Tetrium run of 15 cables into a repeater, then a cable and a machine: fed, a tenth less. With a 16th cable before the repeater: not fed, and the network map shows the machine out of reach.
- [ ] Your own long runs: every machine behind a repeater is still fed.
- [ ] Mining near an enemy's Fortify is as slow as before, and at full speed under Siege. Ward still weakens strangers only.
- [ ] Near an enemy totem with a high Fortify light TNT: most blocks stay. Press Siege and light it again: they break. A second player's TNT at the same moment is still resisted. The same with BSP-Weapons' Siege Launcher.
- [ ] The Siege power's line in the totem's upgrade tree and its page in the guide book fit their boxes.

GameTests: `ModRequestGameTests`, and in `PlasmaNetworkGameTests` `plasma_repeater_has_to_be_within_reach` and `plasma_way_round_a_loop_keeps_to_its_reach`.

## Small faults, part 1: messages about a totem aboard a construct (2026-12-27, 1.37.0)
With BSP-Mobile, a totem with Alarm, Sentinel and Herald on a construct in the air, and a second player.
- [ ] A steal starts: the chat warning and the Discord message give coordinates beside the construct (compare F3), not numbers in the millions.
- [ ] The second player comes near: the Alarm line gives the same place, and the strip at the top reads TOTEM with the construct's coordinates.
- [ ] Fly while the strip shows: the coordinates follow, and only one strip is there, without flicker.
- [ ] `/bsp totem locate <player>` and the admin panel's list give the construct's place.
- [ ] A totem on land: every message as before.

GameTests: in `MobileTotemGameTests` `alerts_name_the_place_of_the_construct`, `lists_and_the_decoy_name_the_place_of_the_construct`, `mobile_projector_powers_reach_round_the_construct`; in `BspGameTests` `totem_forge_messages_name_the_place_of_the_construct`.

## Small faults, part 2: mod errors during a jump on the core's screen (2026-12-27, 1.37.0)
This needs a jump in which a mod's part fails, so look for it whenever `/bsp relocation info <id>` shows `handler errors` for a jump.
- [ ] The core at the landing, STATUS view: red lines name the mod and the backup's id, and the keys under them are still on the screen, at a small and a large GUI scale.
- [ ] After `/bsp relocation forget <id> confirm`: the lines are gone within a second or two.
- [ ] A jump without errors: the STATUS view is as before.

GameTests: in `RelocationRunGameTests` `relocation_the_screen_names_a_mod_that_failed_in_the_jump`.

## Small faults, part 3: fallen sand and gravel in a rollback (2026-12-27, 1.37.0)
- [ ] A base under a sand or gravel slope jumps and the slope falls in: `/bsp relocation rollback <id>` lists none of it as built, and `confirm` runs without `replace`. The base is whole.
- [ ] One plank among the sand: only the plank is listed, and it asks for `replace`.

GameTests: in `RelocationRollbackGameTests` `relocation_rollback_takes_fallen_sand_for_ground`.

## Small faults, part 4: a plasma network that is too big (2026-12-27, 1.37.0)
- [ ] In creative, `/fill` a block of Illyrium cables of more than 900 beside a running Plasma Interface and open the map: the cables where it stops are red and read "too big", and the box at the side reads "Too big: cut at 900 blocks". The text fits its box.
- [ ] Click a red one: "too big: no plasma past here".
- [ ] Take cables away until it is under 900: a second later the marks are gone.
- [ ] A shut Plasma Valve still reads "shut".

GameTests: in `PlasmaNetworkGameTests` `plasma_map_shows_where_a_network_is_too_big`.

## Small faults, part 5: plasma shares under 1 mB/t (2026-12-27, 1.37.0)
- [ ] A Tank Extractor or valve letting only a few mB/t through to more Battery Chargers than that, each with its back to the cable: every charger's store rises slowly, and Jade shows 1 mB/t on the last cable, not "No plasma flowing".
- [ ] A normal network: the figures are as before.

GameTests: in `PlasmaNetworkGameTests` `plasma_shares_under_one_still_arrive`.

## Small faults, part 6: a longer way of better cable (2026-12-27, 1.37.0)
- [ ] A run of 17 Magnatite cables to a machine with one Tetrium cable in the middle, and three Magnatite cables round that one: the machine is fed, the plasma is seen going round, and the map does not say "out of reach".
- [ ] Break the way round: a second later the machine is out of reach.

GameTests: in `PlasmaNetworkGameTests` `plasma_reaches_by_a_longer_way_of_better_cable`.

## Small faults, part 7: Dimensional Cells put down since a jump (2026-12-27, 1.37.0)
- [ ] Jump a base without RFTools, put a Dimensional Cell with a card down at the landing and another cell with the same card elsewhere, then roll back: the cell at the landing is gone, and the other one still works and shows its network's energy.

GameTests (`-PwithPipes`): in `RelocationRfToolsRollbackGameTests` `relocation_rollback_leaves_no_rftools_cell_listed_that_is_gone`.

## Small faults, part 8: tests and scripts (2026-12-27, 1.37.0)
Nothing to check in game. `harvest_waits_without_plasma_to_spare` and `harvest_waits_while_someone_stands_there` pass in a fresh world run on their own. Tests that move a base have at least 900 ticks, since a move may wait 600 for its chunks. `gen_plasma_assets.py` and `gen_plasma_lang.py` leave the repo's files as they are.

## Small faults, part 9: four finds (2026-12-27, 1.37.0)
- [ ] Aboard a flying construct, let a stranger pick the lock of a Coin Vault with an alarm: the message gives the place the construct is at.
- [ ] Put a command block in a base and start a jump: the core's STATUS view says "The move could not start" and, under it, which block and where. The text fits its box.
- [ ] Jump a base away from under a sand dune, let the sand fall, then `/bsp relocation restore`: the base comes home whole and the sand in its way is gone. Something built there still keeps its block at the landing.

GameTests: in `MobileTotemGameTests` `the_vault_alarm_and_a_refused_jump_name_the_place_of_the_construct`; in `RelocationRollbackGameTests` `relocation_restore_takes_fallen_sand_for_ground` and `relocation_errors_from_before_the_landing_are_told`; in `RelocationRunGameTests` two tests check the reason on the screen.

## Small faults, part 10: water, refunds, errors for staff, tanks (2026-12-27, 1.37.0)
- [ ] Pour water over a run of plasma cable, a Plasma Repeater, a placed Plasma Battery and a Factory Motivator: all stand, and plasma still flows.
- [ ] Start a jump and cancel it during the charge: the core's STATUS view says how much of the FE and plasma it took came back (half). With the cells nearly full, it says the smaller amount that fitted. The line fits its box. Starting again clears it.
- [ ] If a restore or rollback ends with a mod's error, the message in chat, on `/su` BASES and on the web panel names it.
- [ ] Jump a base with a filled Plasma Tank to the Nether and restore it: the plasma is there both times.

GameTests: `plasma_lines_stand_in_running_water` in `PlasmaNetworkGameTests`; `relocation_the_screen_says_what_really_came_back` in `RelocationRunGameTests`; `relocation_errors_from_before_the_landing_are_told` in `RelocationRollbackGameTests`; `relocation_plasma_tanks_go_to_another_world_and_back` in `RelocationEngineShapesGameTests`.

## Base Teleporter Guide and its 3D demos (2026-12-28, 1.37.0)
- [ ] A Book plus an Ender Pearl (a Relocation Conduit up to 1.38.1) crafts the Base Teleporter Guide: a violet book with a base on a teal beam. It is also in the BSP creative tab. A new player is not given one.
- [ ] It has two categories, Moving a Base (8 entries) and The Blocks (14). Every page's text fits, and the links in Your First Jump open their pages. The BSP Field Guide has no Base Teleporter category.
- [ ] Follow Your First Jump with a small base, doing only what it says: the base jumps.
- [ ] JEI: hold Shift over each Base Teleporter block. The machine's blocks open the 11-step tower, a Teleport Pylon and a Landing Beacon the region with its landing, a Display Panel the 3 x 3 screen. Dragging turns it; Esc goes back to JEI. (Try EMI too, if the pack has it.)
- [ ] Build the tower exactly as shown, with an energy and a plasma cable: every part counts on the NEEDS view and both bonuses are on.
- [ ] Sneak and right-click a new Relocation Core with an empty hand: the tower opens and the core still has no owner. A plain click opens the core's screen. Once the machine has all it needs, sneaking opens the screen too.
- [ ] The Assembly Guides of other machines (Coin Factory, Totem Forge, Plasma Tank) look as before.

GameTests: `RelocationGuideGameTests` (8).

## Fixes found with the whole pack (2026-12-28, 1.37.1)
- [ ] With Canary in the pack, on its usual settings: a base with a running redstone clock and working machines jumps, comes back with a restore, and comes back with a rollback. Nothing stays frozen, and the clock and machines go on.
- [ ] With Quark in the pack: a piston pushes a chest, but not a Relocation Conduit, a plasma cable, a Totem Forge or a Relocation Energy Cell. A sticky piston does not pull them either.
- [ ] With Chisels & Bits: carve a few blocks in a base, some of two materials. After a jump, a restore and a rollback each looks the same and can be carved on.
- [ ] With XyCraft: a Hover Pylon, Collector, Light Field and Water Block in a base work at the landing after a jump, and do nothing at the old place. After a restore they work at home again.
- [ ] Place a part on the machine and press a button at a Relocation Trigger at once: the jump still starts.
- [ ] A jump to the Nether, to a place nobody is near, lands.

GameTests: `relocation_waiting_ticks_are_cleared_after_some_have_run` in `RelocationMoveGameTests`; `no_piston_moves_a_block_of_ours_that_holds_data` in `RelocationMultiblockGameTests`. `relocation_chiseled_blocks_keep_their_bits` and `relocation_xycraft_fields_go_with_their_blocks` (with their rolled back and stopped forms) in `RelocationExactModsGameTests`; `relocation_a_signal_during_a_walk_is_not_lost` in `RelocationRunGameTests`. All but the last only show the faults with those mods loaded.

## Plasma Port (Illyrium Crucible, Illyrium Refinery, Magnetic Centrifuge) (2026-12-28, 1.38.0)

- [ ] Craft one from a Plasma Injector and an Illyrium Casing.
- [ ] On a finished machine of each kind, swap the casing in the middle of the back edge of the bottom layer for the port. Within a second the machine shows a violet socket at the back with a glass gauge on either side.
- [ ] Join a plasma cable to the socket. The gauges fill: to the violet mark at 300 mB/t (twice as fast), to the top at 500 (three times). Jade on the machine shows the rate and the speed.
- [ ] Take the cable away: the gauges empty.
- [ ] Add a Plasma Injector against the same machine: the speeds add up, and stop at three times.
- [ ] A machine built with plain casing there works as before.
- [ ] The Plasma Interface's map and the handheld scanner show the port in its own place, with its machine's name.
- [ ] Break the controller: the port is an ordinary block again, takes no plasma, and drops itself when broken.
- [ ] A centrifuge of two or more layers has the port on the bottom layer only.
- [ ] JEI: hold Shift over the port and over each controller. The last step, "Optional: a Plasma Port", puts it in the casing's place. The information pages are not cut off.
- [ ] With shaders on, and from more than 24 blocks away, the back of each machine still looks right.

## Plasma Injector's barrel (2026-12-28, 1.38.0)

- [ ] Feed an injector at a steady rate for a minute: the plasma stays in the glass barrel, and slugs of it run down the feed tubes.
- [ ] Cut the cable: the barrel empties within a few seconds, and you can see through the empty glass.
- [ ] Look at an injector from every side, in the hand and in JEI, and with shaders on: no part is missing.

## Plasma network map: short and spare (2026-12-29, 1.38.1)

GameTests (batch of `PlasmaNetworkGameTests`): `plasma_map_calls_nothing_spare_while_machines_are_short`, `plasma_map_tells_held_back_from_spare`.

- [ ] Join two totems worth more than 1,000 mB/t together to one interface with one cable, and more machines than they can feed: the map shows "short" and "can't get through", never "spare".
- [ ] Click the first cable: "full: no more fits". Run a second cable from another face of the interface to some of the machines: "can't get through" goes down.
- [ ] With Plasma Repeaters on the line, "lost on the way" shows. What arrives, that figure, "can't get through" and "spare" add up to the mB/t at the top.
- [ ] Two totems side by side show one figure for both, such as "1100 from 2". Zoom in, or click one, for its own.
- [ ] A line with more plasma than it needs is still violet, with "spare".

## Finding the guide books (2026-12-31, 1.38.2)

GameTests (`RelocationGuideGameTests`): `relocation_guide_book_is_crafted`, `relocation_recipe_pages_name_the_guide`.

- [ ] Type `@bsp guide` in the item list's search: the BSP Field Guide and the Base Teleporter Guide are both there, once each. Clicking one shows its recipe.
- [ ] Add each book to EMI's favourites and restart the game: both are still there and still open their recipes.
- [ ] A Book and an Ender Pearl in the inventory's crafting grid make the Base Teleporter Guide. A Book and a Relocation Conduit make nothing.
- [ ] The information page of each Base Teleporter block and upgrade chip ends with the guide and its recipe, and no page is cut off.
