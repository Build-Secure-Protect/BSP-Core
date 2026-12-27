# BSP Field Guide: text for review

Every page of the in-game guide book, in the order it appears. Reword anything you like and send the file back:
the changes are then copied into `tools/gen_guide_book.py`, which builds the book. Keep each page short: a book page
holds roughly 100 words, or about 60 next to a recipe or picture.

*Italics* are item names (shown in colour in the book) and **bold** is bold. Lines marked `[recipe]`, `[picture]` or
`[3D structure]` show what else is on that page and are not text you need to edit.

---

# The Shatter Totem

Your totem is the heart of BSP: build around it, protect it, and take other players' totems if you can.

## Your Shatter Totem

**Page 1**

Every player is given one *Shatter Totem* the first time they join. It cannot be destroyed, and the only way to make another is to pour one in a Totem Forge.

Carry it, or place it in your base. A placed totem is where your upgrades and auras work from, so most players build their base around it.

A totem can never be placed or dropped inside a Compact Machines room.

**Page 2: Keeping it**

Only one totem is ever yours by right, but you can hold others: any totem you steal becomes yours.

If you die to another player while carrying your totem, it is placed where you fell. A totem dropped on the ground places itself after a short while.

**Page 3: Logging out**

A totem never goes offline with you. When you log out, every totem you carry is placed where you stood, so it can still be stolen; if it is still there, untouched, when you come back, it returns to you.

## Stealing and Defending

**Page 1**

Right-click another player's placed totem and choose to steal it. A timer starts, and the owner is warned.

Stay close to the totem until the timer runs out and it is yours, with every upgrade on it.

**Page 2: Stopping a thief**

The steal is cancelled if the thief is killed, or stays too far from the totem for too long.

So defend in person, and make the room around your totem hard to stand in. The Fortify upgrade helps your walls survive explosions.

## The Upgrade Tree

**Page 1**

Right-click with the totem in your hand, or right-click your placed totem, to open its upgrade tree. Upgrades belong to the totem, so they move with it if it is stolen.

Your totem has five tiers, I to V. Each tier has its own Shatter Coin: Copper, Gold, Diamond, Netherite, Illyrium.

**Page 2: Tiers and paths**

Raising the totem a tier costs coins of the tier you are leaving, plus XP levels. A new tier opens new upgrades and two more levels on the ones you have.

Upgrades sit on paths. The next one opens when the one before it reaches level 2. Every level costs the coin of the tier it is bought at, plus XP.

**Page 3: Carried**

Work while the totem is in your **offhand**. Paid in experience levels.


- Damage, Resistance, Mining Speed
- Swiftness: move faster
- Vitality: extra hearts
- Featherfall: less fall damage
- Night Sight: see in the dark
- Bouncy: bounce back up from a fall
- X-ray: see ores through the walls for a while
- Extra Homes, Swift Travel: more homes and quicker teleports with the pack's teleport mod

Bouncy and X-ray are described under Powers in Detail.

**Page 4: Base: walls**

Work only while the totem is **placed**. Paid in Shatter Coins.


- Fortify: blocks nearby resist explosions and intruders mine slower
- Alarm: outlines intruders and warns you
- Sentinel: tells you who is inside, from anywhere
- Herald: calls you on Discord
- Tripwire: redstone when outsiders near
- Ward: weakens intruders
- Deadlock: your totem takes longer to steal
- Cloaking: outsiders see untouched land

**Page 5: Base: aura and plasma**

- Healing Aura: heals you nearby
- Sanctuary: no hostile spawns
- Overclock: every injector fed by this totem's plasma speeds its machine up more
- Recall: teleport to the totem while it is being stolen
- Output: more Wave Plasma
- Anchor and Survey: keep chunks loaded, see Chunk Loading
- Harvest: mined ores grow back

**Page 6: Raid**

Help you take other totems. They count when the totem that has them is in your offhand as you start a steal. Paid in Shatter Coins.


- Lockpick: your steals take less time
- Shroud: the owner is warned late
- Recall Block: delays the owner's Recall
- Thief's Step: silent steps, hidden from weak Alarms
- Siege: mine and blast through Fortify for a while

No upgrade can make a totem impossible to steal: blocks can always be mined, and a steal always has a time limit.

## The Totem Compass

**Page 1**  `[item shown] totem_compass`

Points to your own nearest totem, however far. Load it with Shatter Coins and start tracking, and for a while it points to the nearest rival totem within its reach instead.

After tracking it needs to cool down: 10 minutes on an untuned compass.

**Page 2: Reach**

A compass finds rival totems only within its **reach**: 100 blocks from you across the ground and 10 above or below, untuned.

A Compass Tuner tunes more into it, up to 2,500 and 150, and a cooldown down to 3 minutes. Its screen says whether it is tuned.

**Page 3: Reading the compass**

While tracking, the needle points to a rival totem in your reach whose radiation reaches you.

With none, but a rival's radiation detected, the needle turns slowly and **Totem radiation detected** shows above your hotbar.

Otherwise it wobbles.

**Page 4: Level pips**

Pips on the compass in your hotbar count its tuned levels: turquoise along the bottom for across, gold up the side for up or down.

**Page 5**  `[recipe] totem_compass`

## The Compass Tuner

**Page 1**  `[item shown] compass_tuner`

Keeps your compass upgrades, so a lost compass does not take them with it. Buy **Across**, **Up or down** and **Cooldown** on the tuner, then tune any Totem Compass to them.

Only you and your team can open it or mine it. Mined, it keeps its upgrades. You may have one placed.

**Page 2: Tuning**

Put a compass in the middle of the dial and fill the slots on the dial: 16 lapis, 16 nether quartz and 16 redstone. Give it FE and press **TUNE**.

A tune takes 2 hours and keeps counting while you are away, even with the area unloaded. The materials are used when it finishes.

**Page 3: Speed**

**Tune speed** brings a tune down to 30 minutes. A Plasma Injector against the tuner speeds it up further, up to three times, and it draws more FE as it does.

Taking the compass out stops the tune and spends nothing.

**Page 4: What a tune gives**

Each level ends at the higher of the compass's and the tuner's. Levels bought during a tune need another tune.

An upgraded compass that was never tuned hands its upgrades to the first tuner it goes into, once, and keeps them as well.

**Page 5**  `[recipe] compass_tuner`

## Scores and Seasons

**Page 1**

Every totem you own scores points by its tier:


- Tier I: 1 point
- Tier II: 2 points
- Tier III: 4 points
- Tier IV: 7 points
- Tier V: 10 points

Your score is the total for all your totems, so stealing totems and upgrading them both move you up.

**Page 2: Seasons and Prizes**

The server runs in seasons. When a season ends, the top three players receive that season's prizes, every totem is removed, and every player gets one fresh Tier I totem.

The screens the admins put up show what first, second and third place will win. If you are offline when the season ends, your prizes and your new totem are waiting when you next log in.

**Page 3: How it is counted**

A placed totem counts for its owner. A carried totem counts for whoever is carrying it.

Ties go to the player with more totems, then to the higher tier. The leaderboard screens at spawn show the standings, and on a network they cover every server. A screen can also show other boards, such as which servers players call home, and turn through its pages.

**Page 4: The VIPs board**

A screen may show the server's **VIPs**: the head and name of everyone with the VIP rank, sliding past between two messages from the admins.

Right-click the gold key at its foot to open the server's support page. The game asks before it opens anything.

## Totem Radiation

**Page 1**

Every placed totem gives off **totem radiation**. It is harmless: it is what lets a rival's Totem Compass find the totem.

Its level is one for each tier above Tier I plus every upgrade level. A Tier I totem with nothing bought gives off none.

**Page 2: How far**

The higher the level, the further away a compass sees the totem:

- Level 7: 9 blocks
- Level 27: 127
- Level 63: 689
- Level 120 and up: 2,500

Depth counts; ordinary blocks in between do not hide it.

**Page 3: Finding and hiding**

Far from a totem the needle points beside it, and closes in as you get nearer, so two bearings do not cross on the totem.

Your totem's screen shows its radiation along the bottom. Totem Radiation Coating on shielding round it weakens it.

**Page 4: New players**

A new player's totems up to Tier II give off no totem radiation at all, so no compass finds them, until the player reaches the rank or the hours of play the server has chosen.

The bottom of the totem's screen says what ends it.

## Decoy Totems

**Page 1**  `[item shown] decoy_totem`

A fake totem. While it has power, rival Totem Compasses within its range point at it instead of a real totem, and everyone but you sees an ordinary Shatter Totem, dressed like your nearest totem. You see the idol with a ghost of the totem around it.

You may have five placed.

**Page 2**  `[recipe] magnet_core`

The *Magnet Core* is the hard part: six Charged Magnatite Ingots around an Illyrium Processor.

**Page 3**  `[recipe] decoy_totem`

**Page 4**  `[recipe] decoy_power_base`

A decoy must stand on a *Decoy Power Base*, fed with RF from its sides or from below. It draws 100 RF every tick. Without power the disguise drops and everyone sees the bare idol.

**Page 5: Taking the bait**

An enemy who tries to steal a decoy finds out it is fake. Its traps go off and it takes a hit. When it has taken more hits than it has casings it breaks, and does nothing until you repair it with Magnatite Ingots.

Only you can mine a working decoy. Anyone can mine a broken or unpowered one.

**Page 6: Sockets**

Right-click your decoy to fit parts. A socket opens when the one before it is filled.


- **Range**: Range Coils Mk I, II, III widen the compass range from 24 blocks to 40, 64 and 96.
- **Traps**: a charge, then a Trap Amplifier, then a second charge.
- **Casing**: each Reinforced Casing survives one more attempt.

**Page 7: Trap charges**

Each charge is used up when it goes off.


- Blast: an explosion that hurts the thief and breaks nothing.
- Hex: Slowness, Weakness and Glowing.
- Poison.
- Fatigue: Mining Fatigue.
- Warp: throws the thief up to 30 blocks away.

**Page 8**  `[recipe] range_coil_mk1, range_coil_mk2`

**Page 9**  `[recipe] range_coil_mk3, trap_amplifier`

**Page 10**  `[recipe] blast_charge`

The other charges swap the middle item: Fermented Spider Eye, Spider Eye or Prismarine Shard.

**Page 11**  `[recipe] warp_charge`

**Page 12**  `[recipe] reinforced_casing`

## Totem Looks

**Page 1**

Your totems can be dressed. Open a placed totem of yours and choose **LOOKS**.

With the VIP rank you choose the body: one colour, a gradient of two or three, or paint it pixel by pixel. Then the head, the totem's own or yours, and a hat.

Each totem has its own look. **SAVED LOOKS** keeps five to put on your other totems.

**Page 2: Hats**

Thirteen hats, from a top hat and a halo to a beer cap and a propeller cap. VIP has them all; a hat can also be bought on its own.

Without VIP, a hat you bought is worn by all your totems, and the LOOKS tab picks which. With VIP, a totem wears the hat its look gives it. A hat can take the body's colours.

**Page 3: Who sees what**

A look belongs to its owner: a stolen totem is plain for its thief. When the VIP rank ends, your totems are plain gold until it returns, and then their looks come back.

A totem being stolen still pulses red, and a gold band round its base shows whatever its colours.

**Page 4: The leader's glow**

The player with the most points glows. All their totems wear a thin gold glow and give off gold sparks.

If two players share the most points, nobody glows. The sparks can be switched off in the client settings.

## Plasma and Projectors

**Page 1**

A placed totem gives off **Wave Plasma**: 100 mB every tick, up to 6,000 with the ten levels of the **Output** upgrade. The totem panel shows the figure. Drawn out and piped to a *Projector*, it recreates the totem's base powers as a second aura somewhere else: over a mine, a farm, or a second wall.

The projector works for whoever owns the totem. If your totem is stolen, so is the aura.

**Page 2**  `[picture] The hook-up`

Totem on extractor, interfaces beside it, a run through a valve and a repeater to a base and its projector, and a second run into the back of a charger.

**Page 3: How it joins up**

The chain, in order:

- *Plasma Extractor* directly under the totem. More stack below; the flow is split between them.
- *Plasma Interface* touching an open face of an extractor. Cables plug into its outer faces.
- *Plasma Cable* from the interface onward.
- *Projector Base* at the end of the cable, holding what arrives.
- *Projector* standing on the base.

**Page 4**  `[recipe] plasma_extractor`

Stack extractors under the totem to split the flow between several interfaces.

**Page 5**  `[recipe] plasma_interface`

An interface touching an extractor another group already serves is refused: its lit parts turn red and it does nothing.

**Page 6**  `[picture] Interfaces joined`

Touching interfaces become one body: the faces between them vanish and the frame runs round the outside. Up to twelve, any shape. A cable on any outer face is fed by the whole group, and each face sends up to 1,000 mB/t: a 6,000 mB/t totem needs six runs. The red one touches an extractor another group holds.

**Page 7: Seeing the flow**

Right-click any interface for the **network map**: the whole line in 3D. **Blue** cables bring enough, **violet** ones more than is used, **red** ones too little; "600, 100 spare" means the machines behind take 500. Click a block for its figures.

Jade shows a cable's flow, a valve's limit and a base's tank block by block.

**Page 8**  `[recipe] projector_base`

Cables plug into the base's four sides; the projector on top draws from it.

**Page 9**  `[recipe] totem_projector`

A projector needs 100 mB/t arriving. Right-click it: POWERS lists what the interface offers with a RECEIVE switch each; CHUNKS is the chunk picker; STATUS shows the pressure.

**Page 10: The base's tank**

The base holds 5,000 mB and the projector burns 20 mB/t of it, so a base that was full keeps its projector going for about four minutes after a cable is cut. A base with nothing feeding it and no projector drains by itself.

A projector runs on plasma alone: no RF. With less than 100 mB/t arriving and a dry base it shows no aura.

**Page 11**  `[recipe] channel_expander`

A projector receives two powers at once, three with a *Channel Expander* fitted by right-clicking the projector with it; sneak and right-click empty-handed takes it out.

**Page 12: Powers and auras**

What a projector can receive: Fortify, Healing Aura, Alarm, Ward, Sanctuary, Cloaking, Recall and Anchor, at the highest level any totem on the interface has.

Auras are cubes: a power with radius 5 covers 11 by 11 by 11 blocks around the totem or projector, so you can measure and build to the edge.

## Runs and Valves

**Page 1**

Plasma moves in **runs**: a line of cables from an interface to whatever is at its end. Every cable in a run carries the same figure, the run's **pressure**, in mB/t. Nothing is lost along a cable, however long, up to its reach.

Each kind of cable has a longest run:

- Tetrium: 15 blocks, 250 mB/t
- Magnatite: 25 blocks, 500 mB/t
- Illyrium: 40 blocks, 1,000 mB/t
- Charged Illyrium: 80 blocks, 1,000 mB/t

A mixed run goes as far, and carries as much, as its weakest cable.

**Page 2**  `[recipe] tetrium_core_cable, magnatite_core_cable`

**Page 3**  `[recipe] illyrium_core_cable, charged_illyrium_core_cable`

**Page 4: Sharing**

An interface feeds every machine **as much as it can use**. With too little for all they get equal amounts, and what one does not need, or a valve holds back, goes to those that want more.

So with 900 mB/t, three injectors get 300 each; if one can only use 100, the other two get 400. Each run gives no more than its weakest cable carries. Tanks and Rift Chests fill with what the machines leave.

**Page 5**  `[recipe] plasma_repeater`

A *Plasma Repeater* ends one run and starts a fresh one, so the reach count begins again. Plasma goes in its dark back and out its lit front; placed pointing the way you look, the wrench turns it. It costs a tenth of the pressure, and a projector behind it receives one power at full level, or two or more each one level lower per repeater.

**Page 6**  `[recipe] plasma_valve`

A *Plasma Valve* sets the most that may pass it, from 0 to 1,000 mB/t. Right-click it and drag the dial, type a number, or use the buttons. A lever on it or any redstone signal shuts it, unless you switch redstone control off on its screen. Powers pass unchanged; it counts as one cable of reach and does not start a fresh run.

**Page 7: What you see**

The valve's hand wheel turns as far as the limit is set. Its windows show plasma arriving on one side and leaving on the other at the limited rate; the lamp by the gauge is blue while open and red while shut.

Each extractor also keeps a reserve of 4,000 mB. Take the totem away and the runs keep drinking from it for a short while, then stop.

**Page 8**  `[recipe] plasma_network_scanner`

The *Plasma Network Scanner* opens the network map from any cable or machine on the line, or from a machine with an injector on it, so you need not walk back to the interface. Only players who may use the network can read it.

**Page 9**  `[recipe] wrench`

The *Wrench* turns blocks in place: repeaters, valves, chargers, batteries and placed totems. Sneak and right-click turns the other way, or turns a repeater round.

**Page 10**  `[recipe] blue_illyrium_core_cable`

Magnatite, Illyrium and Charged Illyrium cables take any of the sixteen dyes: eight cables round a dye, and a coloured cable can be dyed again. A coloured cable joins only cables of its own colour, a plain one only plain ones, so two runs can cross without mixing. Machines take any colour.

**Page 11: Cable ends**

Point the wrench at an end of a cable and right-click to set what that end does:

- **Normal**: plasma flows either way.
- **Output**: plasma may only leave the cable here.
- **Input**: plasma may only enter here.
- **Off**: not joined.

Where another colour meets the end, the first click **Links** them. Sneak and right-click puts an end back to Normal.

**Page 12: What you see**

While you hold the wrench a line above the crosshair names the end you point at and its setting. Output ends wear a copper collar with an arrow pointing out, Input ends an arrow pointing in, Off ends a dark plate, and Links a copper and white collar.

Sneak and right-click the **core** of a cable to pick it up with its settings kept on the item.

## The Plasma Tank

**Page 1**

Wave Plasma can be kept in bulk. A *Plasma Tank* is a hollow box you build from three blocks: *Tank Casing* on every edge, *Tank Glass* or casing on the faces, and *Tank Ports* wherever a cable should meet it. Three to twelve blocks a side, nothing inside. It forms by itself when the last block goes in.

Every block of the shell holds 2,500,000 mB.

**Page 2**  `[picture] A 5 x 4 x 5 tank, formed`

Casing on the twelve edges, glass on the faces, a port on the top and one on a side. Once formed, the casing turns to glass with a lit outline along the edges and the uprights glow as high as the plasma stands. Any box from 3 x 3 x 3 up to 12 x 12 x 12 works the same way.

**Page 3**  `[recipe] tetrium_glass`

Tetrium Glass is ordinary glass round a Tetrium Nugget; Tank Glass is Tetrium Glass round a Tetrium Plate. A wall of Tank Glass draws as one sheet.

**Page 4**  `[recipe] tank_glass`

**Page 5**  `[recipe] tank_casing`

A port takes plasma from a run that comes from an interface, and gives plasma to a run that only leads to bases, chargers or other tanks.

**Page 6**  `[recipe] tank_port`

Point the wrench at it to set Input or Output only. Each port gives up to 1,000 mB/t, like an interface face.

**Page 7: Seeing it**

Right-click any block of the tank: the screen shows the tank in 3D with its plasma at the level it holds, each port with its setting and what passes, and the first few cables out of each port. Jade reads the level on any block.

When the tank forms, a sweep of light runs over it and the casing turns to glass with a lit outline along the edges; the four uprights glow as high as the plasma stands, so the level can be read from outside. Plasma coming in through a port above the surface pours down to it; the level rises evenly through the whole tank.

**Page 8: Powers in the plasma**

Plasma fed in from a totem keeps that totem's powers: Overclock, Output and the rest, apart from plain plasma and from a Mob Chamber's powers. Its ports give out plain and totem plasma together, passing the totem's powers on with every mB until that plasma is used up, totem or no totem.

The tank remembers who fed it, so a Projector fed from it knows the totem's owner, team and friends. The tank screen's fill bar shows each kind in its own colour.

**Page 9: Breaking and rebuilding**

Break one block by accident and the tank goes dormant but keeps its plasma and its powers: put the block back and it is whole again. Rebuild it smaller and it keeps what fits, plain plasma going first; bigger and it keeps what it had. Take the last block away and the plasma is gone.

## The Mob Chamber

**Page 1**

Fit a *Spawn Grate* into a face of a Plasma Tank, in place of a glass or casing block, and the tank is a **Mob Chamber**. Once it is 15% full, mobs appear inside on their own, stand still and burn away in the plasma, four health a second.

What they drop goes into the tank's loot store, and their drops turn plasma into **mob powers** a Projector gives out.

**Page 2**  `[recipe] spawn_grate`

The grate goes on a face, never an edge. It glows red on the inside, and its lamp flashes when a mob appears. No mob ever spawns in a tank without one.

**Page 3: What spawns**

A chamber spawns what its biome would spawn, and what a structure it stands in would (a fortress's blazes, a swamp hut's witches), as long as the mob fits inside. Light and floor do not matter.

A 4-wide chamber spawns every 30 seconds, 2 seconds sooner for each block wider: 14 seconds at 12 wide. It holds one mob for each 2 x 2 of inside floor, 16 at most.

**Page 4: The CHAMBER tab**

The switch on the tank screen's **CHAMBER** tab chooses **ALL**, **HOSTILE** or **PASSIVE** mobs. The tab lists every mob that can spawn in this chamber, how likely each is, and what its drop gives; it shows when the next comes and how many are alive.

Break the tank and the mobs inside wake up and walk away.

**Page 5: The loot**

The loot store holds 27 stacks. A hopper or pipe on a Tank Port takes the loot out; nothing goes in that way. When the store is full, the rest is lost.

A wither skeleton's bones come out as *Wither Bones*. Breaking the tank spills the loot where the block broke.

Each kill also turns 10 mB of plain plasma into its drops' powers.

**Page 6: Feeding a power**

On the CHAMBER tab, click a drop that gives a power and pick level I, II or III. The chamber takes those items from the loot store, one at a time, and turns plain plasma into that power.

A bone, rotten flesh or string tags 24,000 mB at level I, a minute of a Projector; a stack, about an hour. Level II takes twice the items for the same plasma, level III four times. Rare drops tag five times as much; a spider eye a twentieth.

**Page 7: Sending it out**

Each power's plasma, and each level, is kept apart in the tank. To send one out, set a *Tank Extractor* against a Tank Port that gives plasma out (not one set to Input). Its **<** and **>** buttons pick plain, the totem's, or one mob power; it sends that into the cables touching it, highest level first, never back into its own tank. Projectors it feeds count its placer, their team and allies as the team. An Accelerator carries the power to another world.

**Page 8**  `[recipe] tank_extractor`

The sight glass shows the colour of the plasma it sends.

**Page 9: At a Projector**

A Projector fed with mob-power plasma gives out every mob power it brings, without using a channel, round itself: 16 blocks at level I, 24 at II, 32 at III. Each power burns its own plasma and stops when that runs out; plain plasma beside it keeps the Projector going but carries no power.

Team powers reach the owner, their team, friends with Ward access and allies with the Ward perk. Outsider powers reach everyone else, except new players under protection and players in creative.

**Page 10: Team powers**

**Haste**, from gunpowder: the team mines faster.

**Fire Ward**, from magma cream: fire and lava do not hurt the team.

**Mending**, from ghast tears: the team's held tools slowly mend.

**Tide**, from prismarine: the team breathes under water.

**Page 11: Area powers**

**Growth**, from bones: crops, saplings and cane grow faster.

**Keep**, from slime balls: dropped items last 20 minutes.

**Undead Ward**, from rotten flesh: no zombies or skeletons spawn.

**Lantern**, from glowstone dust: no monsters spawn.

**Page 12: Outsider powers**

**Wither**, from Wither Bones.

**Snare**, from string: outsiders move slowly.

**Scorch**, from blaze rods and coal: outsiders catch fire.

**Warp Ward**, from ender pearls: outsiders cannot pearl in or out.

**Wireframe**, from spider eyes: you see outsiders through walls.

## Chunk Loading

**Page 1**

A placed totem can keep the land around it running while you are away: machines work and crops grow as if you were standing there.

Two base upgrades on the totem's tree do it. **Anchor** sets how many chunks stay loaded. **Survey** sets how far from the totem they can be.

**Page 2: Anchor and Survey**

**Anchor**, from Tier II:

- Level 1: 1 chunk
- Level 2: 3 chunks
- Level 3: 6 chunks

**Survey**, from Tier III, once Anchor is level 2:

- Without it: pick within 3 by 3 chunks
- Level 1: 5 by 5
- Level 2: 7 by 7

The chunk the totem stands in is always loaded and counts as one.

**Page 3: Choosing chunks**

Once Anchor has a level, your totem's panel gains a **CHUNKS** tab. It shows a map of the ground around the totem, one square for each chunk, north at the top.

Click a square to load that chunk. Click it again to let it go. Turquoise squares are loaded from here, violet ones from a projector, dark ones are out of range.

**Page 4: Through a projector**

Receive **Anchor** on a Projector and it gets a chunk map of its own, centred on the projector.

A projector adds no chunks. It lets you spend whatever is left of the totem's chunks further away: click any chunks within range of the projector. The projector's own chunk is always one of them, so it keeps running and keeps drawing plasma. Its chunks stay loaded while plasma reaches it.

**Page 5: More than one totem**

Only your main totem, the first you placed, gets the full allowance. Your other totems load the chunk they stand in and no more, and cannot take Anchor past level 1.

Moved, it stays your main totem. Stolen, your next totem takes its place: most Anchor first, then highest tier.

**Page 6: Stolen and moved totems**

When a totem is stolen, every chunk chosen for it is let go, at the totem and at its projectors. The thief keeps the upgrades and chooses again.

If you pick your own totem up and place it somewhere else, it remembers the layout.

The server may be set to load chunks only while you are online.

## Batteries and Cells

**Page 1**

Wave Plasma can be bottled. A *Battery Charger* with a Plasma Cable into its back fills a *Plasma Battery* or *Power Cell* standing in it, and **stamps** powers from the interface into it, chosen on the charger's screen.

Every battery and cell is built around a *Charged Resonance Crystal*.

**Page 2: The Charged Crystal**  `[item shown] charged_resonance_crystal`

A Resonance Crystal magnetised in the Magnetic Centrifuge, with a Magnatite Nugget in the upgrade slot. Ten seconds a crystal, faster with the centrifuge at full speed.

**Page 3**  `[recipe] battery_charger`

Place the charger facing you: the cable goes into its **back**, and only there. The wrench turns it. Pipes and hoppers may put an empty battery or cell in from any other side and take it out once it is full. Its screen shows the tank, what is arriving, the item filling, and one row per power with a STAMP button. Only players with Machines access on the totem may open it.

**Page 4: What gets stamped**

Stamping copies a power at the level the totem has. While the item sits in a fed charger, a stamped power follows the totem's level if it changes. Take the item out and the levels are fixed.

**Batteries** take Base powers: the ones a projector can receive, all but Anchor. Chunk loading belongs to a placed totem, so Anchor travels only in the totem's own plasma, through cables, tanks and links. **Cells** take Carried powers: the ones that work from your offhand.

**Page 5**  `[recipe] plasma_battery_1`

Tier I holds 40,000 mB and no powers.

**Page 6**  `[recipe] plasma_battery_2`

Tiers II, III and IV hold 200,000, 1,000,000 and 5,000,000 mB and two, three and four Base powers. Each tier is built around the one below.

**Page 7**  `[recipe] plasma_battery_3, plasma_battery_4`

**Page 8**  `[picture] A battery as source`

The four tiers, and a charged battery standing on an extractor: it feeds at 100 mB/t with the powers stamped into it, until it runs dry. The projector gets those powers as if a totem stood there.

**Page 9: Batteries as a source**

A battery on an extractor feeds it at 100 mB/t with its stamped powers until it runs dry, so projectors and chargers keep working while your totem is away or stolen. The battery lies along an axis; the wrench turns it. A battery keeps its charge and powers when mined.

**Page 10**  `[recipe] power_cell_1`

A *Power Cell* holds Carried powers: 8,000 mB and one power for Tier I, 24,000 and two for II, 60,000 and three for III.

**Page 11**  `[recipe] power_cell_2`

**Page 12**  `[recipe] power_cell_3`

**Page 13**  `[recipe] wave_emitter`

The *Wave Emitter* runs on one cell. Its hover text and the cell's own show the charge and the powers stamped in.

**Page 14: The Wave Emitter**

Right-click the emitter at the air (no block within four blocks) to open it: put a Power Cell in the slot, press ON, and read the cell's powers and how long it will last. Put the emitter in your **offhand**: you get the cell's powers as if you carried the totem, while it draws 20 mB/t. It switches off when the cell runs dry.

Right-click at a nearby block to switch it without opening the screen; sneak there to take the cell out.

**Page 15: Out and about**

So the totem can stay safe at home while you go out: a Tier III cell at 20 mB/t lasts 50 minutes.

Carried powers from the emitter: Damage, Resistance, Mining Speed, Swiftness, Vitality, Featherfall, Night Sight, Bouncy and X-ray, at the stamped level.

## The Plasma Injector

**Page 1**  `[item shown] plasma_injector`

Wave Plasma can drive machines. A *Plasma Injector* stands against a machine, with its port on the far end for the cable (the only face a cable connects to), and the machine runs faster the more plasma arrives: twice as fast at 300 mB/t, three times at 500. Only what is arriving counts, so a cut cable or a stolen totem slows the machine back down within a second or two.

**Page 2**

It works on every BSP-Core machine: against any block of the Illyrium Crucible, Refinery or Magnetic Centrifuge, or against a Tetrium Crucible or Combination Forge. On a *Shatter Coin Factory* it stands in one of the three Motivator cells and speeds that slice only, on top of what the Motivators do.

It also works on most machines from other mods, which it ticks extra; a few that keep their own clock will ignore it.

**Page 3**  `[recipe] plasma_injector`

**Page 4**  `[picture] Injector on a crucible`

The cable comes in at the far end, the nozzle end touches the machine. The barrel fills as high as the rate, and a slug of plasma runs down each feed tube while it works.

**Page 5: Overclock**

**Overclock** on a totem travels with the plasma. Every injector fed from that totem's extractors, however far the cables run, is stronger: the speed-up above normal is multiplied by 1.25, 1.5, 1.75 or 2 by level, so a run that gives a machine twice its speed gives three times at Overclock IV. Plasma from a tank keeps the Overclock of the totem that filled it, and a projector cannot send it.

## Letting Friends In

**Page 1**

Your placed totem's panel has an **ACCESS** tab. Type an online player's name and Add: they get four switches.


- **Upgrades**: may buy upgrades and change chunks and projector settings.
- **Alarm**: does not set it off.
- **Ward**: is not weakened by it.
- **Machines**: may open the totem's chargers and see through its Cloaking.

**Page 2: Rules**

Up to eight people. The list stays with the totem when you pick it up, and is wiped when the totem is stolen. Friends still cannot pick the totem up, and they do not get its Carried powers. Teammates have all four switches without being listed: see Teams.

## Teams

**Page 1**

Friends who build together can form a **team**. Every member counts as a friend with all four switches on every teammate's totem: they open its panel, buy its upgrades, pass its Ward and Alarm, use its machines and see through its Cloaking. Teammates cannot steal from each other, and the Totem Compass leaves teammates' totems alone.

**Page 2: Making one**

Open the Team screen from the **TEAM** button above your inventory, the TEAM tab on your placed totem, the TEAM tab on your carried totem's screen, or a key of your choice in Controls. Name the team, pick its colour and press CREATE. Invite players online on any server from the INVITE view; a seat is held for a minute while they decide.

**Page 3: The invite**

An invited player sees a card at the top right with your face and the team's name, hears a chime, and finds the same offer in chat with Accept and Decline. Two keys answer the card (Y and H unless rebound); the chat buttons work from inside any screen.

**Page 4: Members and the lead**

A team holds up to five. The leader renames, recolours, removes members, hands the lead over and disbands; everyone may invite. Leaving, being removed or a disband takes the shared access away at once, and a totem stolen by an outsider is out of the team's reach by itself. The leader hands the lead over before leaving.

**Page 5: Talking**

Press **TEAM CHAT** on the Team screen and what you type goes to the team until you press it again; a pill above the chat shows while it is on. **/t message** sends one line without switching. The team's board keeps the last fifty lines for members who were away, counts the unread ones at login, and the leader can pin one note above it.

**Page 6: Upgrading together**

Any member may buy upgrades on a teammate's placed totem and raise its tier; the one buying pays, with coins and experience as for their own. The upgrade belongs to the totem and stays with it whoever leaves the team.

**Page 7: Allies**

A team's leader can also ally the team with up to two other teams: a shared chat, each other's whereabouts and the perks each team chooses to give. See Alliances. An alliance, unlike a team, breaks when an ally starts a steal on an ally's totem.

## The Rift Chest

**Page 1**  `[item shown] rift_chest`

Every *Rift Chest* opens your team's store: the same store from any Rift Chest, on any server of the network. A team of one has one too. With no team the chest stays shut.

**Page 2: Sharing**

Every member may put items in and take them out.

One server holds the store open at a time. If a teammate has it open elsewhere, you are told where and by whom. A screen left alone for a few minutes closes itself.

**Page 3: What it keeps**

Shatter Totems, Decoy Totems, Shatter Coins and raid kit gear never go in, not even inside a shulker box.

Breaking the chest drops it and its ports, never the store. Broken during a steal on your team's totem, it spills one stack, three at most a steal.

**Page 4: More slots**

A *Rift Slot Upgrade* used on any of your team's chests adds a row of nine slots to the store, up to 54. Use I, then II, then III.

Upgrades stay with the store and are used up.

**Page 5: The log**

The **LOG** key lists the store's last hundred puts, takes and spills: what, how many, who and how long ago. A raid's spills are marked with a red !

**Page 6: Lights**

Under the latch, the left light shows the chest can reach your team's store. The middle light turns amber while anyone on your team has the store open. The right light blinks while piped items or fluids wait to go in.

**Page 7: Tanks**

A *Rift Tank Upgrade* gives the store a tank, up to three, each holding one fluid. *Rift Capacity Upgrades* take every tank from 32 buckets to 64, 128 and 256, in order, once there is a tank.

**Page 8: IN, OUT and LOCK**

Under each tank is a slot for a bucket or other fluid container. Click the arrow to switch IN (emptied into the tank) and OUT (filled from it).

The padlock is LOCK: set on a tank holding a fluid, it keeps that fluid when the tank runs dry.

**Page 9: Ports**

A *Rift Item Adapter* fits on a chest's left, right, back or bottom as a port. A pipe on it puts items in and never takes any out.

It takes only from a block a teammate placed: its strip is green when it takes, red when it refuses.

**Page 10: Taking a port off**

Sneak and right-click a port with an empty hand to take the adapter back.

An *Entangled Block* does not work on a Rift Chest: bound to one, it passes nothing through.

**Page 11: Fluid ports**

A *Rift Fluid Adapter* is the port for fluids. A pipe a teammate placed on it fills the store's tanks: the tank holding that fluid first, else the first empty one. Nothing drains out of it.

**Page 12: Fluid filters**

Right-click a Fluid Adapter to set its six filters: click a cell with a bucket or tank holding a fluid, or with an empty hand to clear it.

With any filter set, only those fluids come in. With none set, any fluid does.

**Page 13: Wave Plasma**

A *Plasma Cable* a teammate placed on a Fluid Adapter brings Wave Plasma into a tank, with the powers it carries.

Only a *Power Cell* takes it out: put one in a plasma tank's slot, set to OUT. The cell's stamped powers stay as they are.

**Page 14: When a team ends**

If your team is disbanded, its store waits a month for the old leader's next team, then its items go to the old leader and its fluids are lost.

**Page 15**  `[recipe] rift_chest`

**Page 16**  `[recipe] rift_slot_upgrade_1, rift_slot_upgrade_2`

**Page 17**  `[recipe] rift_slot_upgrade_3`

**Page 18**  `[recipe] rift_item_adapter, rift_fluid_adapter`

**Page 19**  `[recipe] rift_tank_upgrade_1, rift_tank_upgrade_2`

**Page 20**  `[recipe] rift_tank_upgrade_3`

**Page 21**  `[recipe] rift_capacity_upgrade_1, rift_capacity_upgrade_2`

**Page 22**  `[recipe] rift_capacity_upgrade_3`

## Alliances

**Page 1**

Teams can form an **alliance**. Allies talk on their own chat, see where each other's players are, and each team chooses which of its totem perks its allies get. Unlike a team, an alliance can break: an ally who starts a steal on an ally's totem breaks it for their own team.

**Page 2: Making one**

Your team's leader opens the Team screen, picks the **ALLIANCE** tab at the top, names the alliance and presses CREATE. From INVITE TEAM they invite teams in no alliance; the invite goes to the other team's leader, who answers with the same card and keys as a team invite. An alliance holds up to three teams, and a team is in one alliance at a time.

**Page 3: Where allies are**

**ALLIES** lists every player of the other teams: online here or on which server, and in which dimension. A team that switches on Share our coordinates also shows each of its players' blocks. Offline allies show when they were last seen.

**Page 4: Perks**

**PERKS** holds four switches, all off to start: allies see through our cloaks, our Ward leaves them alone, our Alarm stays quiet for them, and they may use our machines and plasma. Only the leader sets them; every member sees what the team gives and gets. Allies never upgrade, pick up or recall another team's totems.

**Page 5: Talking**

**ALLY BOARD** keeps the alliance's lines, each tagged with the speaker's team. **ALLY CHAT** sends what you type to the alliance until you press it again, and **/a message** sends one line. Team chat and ally chat are never on together.

**Page 6: Breaking it**

An ally who starts a steal on an ally's totem throws their own team out of the alliance at once, and its perks stop. The steal goes ahead but takes half as long again, and everyone in the alliance sees a red card. The thief's team waits a day before allying with any of those teams again. An alliance left with one team ends.

**Page 7: Leaving first**

Leaving does not dodge the rule. For a day after a team leaves, a steal between it and the teams it left counts as breaking the alliance all the same: the longer steal, the red card and the wait. An admin ending an alliance frees everyone at once.

## Plasma Across Worlds

**Page 1**  `[item shown] accelerator_intake`

Wave Plasma can cross into another world on the same server, the Nether, the End or a mining world, so a *Projector* there keeps chunks loaded with **Anchor** from a totem that stays safe at home. The *Plasma Accelerator* sends it; a *Plasma Decelerator* receives it. Plasma goes one way only, and every power it carried arrives with it.

**Page 2: The ring**

The accelerator is a ring, three blocks high and wide, one deep: an *Accelerator Intake* at the bottom middle, placed facing you, and seven *Accelerator Frames* round it with the middle left empty. It forms within a second, the blocks vanish and the ring takes their place. Run a plasma cable into the intake (any face) and RF into any frame. It takes up to 3,000 mB/t over every run feeding it.

**Page 3**  `[recipe] accelerator_intake, accelerator_frame`

**Page 4**  `[picture] A formed accelerator`

The ring stands across the intake's facing, the cable in at the intake's socket, the black hole in its cage in the middle. With RF the coil heads light in turn round the ring; while a link delivers, pulses race round the copper track and arcs jump to the cage.

**Page 5: The far end**

The decelerator is two blocks: a *Decelerator Core*, placed facing you, with a *Decelerator Port* directly behind it. RF goes into the core; cables leave the port's free faces, carrying the plasma on to bases, chargers, injectors, tanks or another accelerator.

**Page 6**  `[recipe] decelerator_core, decelerator_port`

**Page 7**  `[picture] Port into a projector`

The core's barrel holds the small black hole; the port behind it has a socket on every free face. Here a cable leaves its back into a Projector Base, so the projector keeps its chunks with the far totem's Anchor.

**Page 8: Linking**

A blank *Link Card* right-clicked on an intake takes that accelerator's world and position. Right-click a Decelerator Core with it and the two are linked, in whatever world the core stands. Sneak and right-click the core empty-handed to take the card out.

An accelerator holds one link. Each *Link Expander* right-clicked onto the intake adds one, two at most, and the flow is shared equally between the links that can take it.

**Page 9**  `[recipe] link_card, link_expander`

**Page 10: RF and powers**

Both ends burn RF: 1,000 RF/t at the intake while any link delivers, 100 RF/t at a core while it receives, from pools of 200,000. Without RF on either side nothing crosses and the plasma stays with the source.

Once the plasma arrives it is ordinary plasma: an Overworld totem's **Overclock** speeds a Nether injector, its **Anchor** holds a Nether projector's chunks. Only the users of the totem feeding an intake may write cards there.

**Page 11: Sleeping and waking**

A far side sleeps while its chunk is not loaded, and its share goes to the other links. It runs while a player is near it, or while a Projector with Anchor behind it holds its chunk; then the link runs on its own.

Right-click the intake empty-handed for the **Worlds board**: a column per world, every link as a pip with its state, UNLINK for the one you pick and WAKE, which asks every sleeping far side to load for a moment where the server allows it.

## Powers in Detail

**Page 1**

The higher-tier powers, one by one. Auras are cubes: a radius of 5 covers 11 by 11 by 11 blocks, so the edge can be measured and built to. Hide the cube drawings for yourself with the AURAS switch in the totem panel's header or the keybind.

**Page 2: Carried**

**Bouncy** (Carried, Dig path after Featherfall, Tier III): less fall damage, and landing from three blocks or more throws you back up with part of your landing speed, so a bigger fall means a bigger bounce. Sneak to land flat.

**X-ray** (Carried, after Night Sight, Tier V): press its key and the solid blocks around you turn to faint glass, fainter the deeper they are, for a while; ores show through them bright, containers and spawners are marked. The level sets how far it reaches and how long it lasts; then it recharges.

**Page 3: Base**

**Cloaking** (Base, Walls path after Deadlock, Tier IV): outsiders see the land as the world generated it, with its trees, plants, snow and ice but no caves, in place of everything inside the cube, and the players and mobs inside are hidden from them too. Uses 50 mB/t of the totem's plasma output.

**Recall** (Base, Home path after Overclock, Tier V): when your totem is being stolen, a card above the hotbar offers to bring you back to within its distance of the totem. Twenty seconds to decide, ten minutes' rest after.

**Page 4: Raid**

**Recall Block** (Raid, after Shroud, Tier IV): with it on the totem in your offhand while you steal, the owner's Recall offer comes later, on top of Shroud.

**Thief's Step** (Raid, beside Recall Block, Tier IV): your footsteps make no sound, and an Alarm up to the level shown does not see you.

**Siege** (Raid, after Thief's Step, Tier V): press its key and for a while Fortify does not slow your mining or resist explosions you set off; then it recharges.

**Page 5: Sentinel and Harvest**

**Sentinel** (Base, Walls path beside Ward after Alarm, Tier III, priced like a Raid power): while anyone is inside your Alarm cube, a strip at the top of your screen tells you, from anywhere on the server: how many (level 1), who (2), how far from the totem (3), and at level 4 where they are right now, with a marker through the walls when they are near you. A steal in progress shows the thief and the seconds left. Friends with the Alarm switch see it too.

**Harvest** (Base, Anchor path after Survey, Tier IV): BSP ores you mine within its reach grow back where they were, one at a time, as long as the totem has plasma to spare for it.

**Page 6: Herald**

**Herald** (Base, Walls path after Alarm, Tier II, one level): when your totem is being stolen, the BSP Discord bot sends you a direct message with the server, the place, the thief and the time left, and another when the steal ends. It comes when the game warns you, so a thief's Shroud delays it too. Where the server has no Discord link, Herald stays locked.

**Page 7: Linking Discord**

Type **/bsp discord link**, or press LINK on Herald's card, for a six-letter code that lasts ten minutes. In the BSP Discord, type **/link** and the code. Only you see the bot's answer.

You never type a Discord name or password in the game. **/bsp discord status** shows the link; **/bsp discord unlink** ends it.

**Page 8: Tripwire**

**Tripwire** (Base, after Alarm, Tier II): your placed totem gives a full redstone signal from every side while an outsider is near: anyone but you, your team, your allies and the friends on its access list.

One range opens with each tier: 16 blocks at II, 32 at III, 64 at IV, 128 at V.

**Page 9: Wiring a Tripwire**

Dust, lamps, doors and pistons touching the totem take the signal, held three seconds after the last outsider goes, and the studs round its base glow red. It watches only while its chunk is loaded.

NEXT on its card picks a shorter range, or off. Thief's Step hides from a Tripwire set to its level or lower.

---

# The Three Metals

Tetrium, Illyrium and Magnatite, from first ore to refined ingot.

## Tetrium

**Page 1**

*Tetrium Ore* is found underground in stone and deepslate. Mine it with an iron pickaxe or better. Without Silk Touch the ore drops *Raw Tetrium*; the crucibles take raw chunks and ore blocks alike, so do not smelt either.

**Page 2**  `[recipe] tetrium_crucible`

The *Tetrium Crucible* burns furnace fuel or lava and turns each ore into Tetrium Nuggets and Tetrium Slag. A lava bucket poured in lasts 25 ores; burnt as fuel, 10.

**Page 3**  `[recipe] crucible_yield_upgrade`

Up to three *Crucible Yield Upgrades* fit a Tetrium Crucible. Each adds two nuggets per ore; three double the slag.

**Page 4**  `[recipe] tetrium_ingot_from_nuggets`

Nine nuggets make an ingot by hand.

**Page 5**  `[recipe] combination_forge`

The *Combination Forge* does the same job for you, on fuel or lava, and also presses plates.

**Page 6**  `[recipe] slag_brick_from_smelting`

Keep your slag. Smelted into *Slag Bricks* it goes into almost every machine part.

**Page 7: Storage blocks**

Nine Tetrium Ingots, nine Raw Tetrium or nine Tetrium Slag pack into a block, and each block crafts back into nine. The crucibles take none of the blocks, so unpack them first.

A *Block of Tetrium* also makes a beacon base.

**Page 8**  `[recipe] tetrium_block, raw_tetrium_block`

**Page 9**  `[recipe] tetrium_slag_block`

## Dust and Crushing

**Page 1**

Several recipes need metal dust. A crusher from another mod turns an ingot into dust every time: Mekanism's Crusher, Create's crushing wheels and millstone, Thermal's Pulverizer, Ender IO's SAG Mill, Railcraft's Crusher, Integrated Dynamics' Squeezer and Mechanical Squeezer, and Electrodynamics' Mineral Grinder.

With no crusher, put any pickaxe and one ingot in a crafting grid. The pickaxe loses a little durability, and you get either dust or a few nuggets back, by chance.

## Illyrium

**Page 1**

*Illyrium Ore* is rarer and needs a diamond pickaxe. Refining it takes four steps:


- Illyrium Crucible: ore and slag become a Dirty Illyrium Ingot.
- Crush it into Dirty Illyrium Dust.
- Illyrium Refinery: dust, water and a filter give Pure Illyrium Dust.
- Back in the Crucible: Pure Illyrium Dust and Tetrium Dust alloy into Illyrium Nuggets.

**Page 2**  `[recipe] illyrium_ingot_from_nuggets`

Nine nuggets make an ingot by hand.

**Page 3**  `[recipe] illyrium_forge_upgrade`

To forge Illyrium in the Combination Forge, fit the *Illyrium Forge Upgrade*.

**Page 4**  `[recipe] iron_filter`

Filters wear out. Better filters refine far more dust before they are used up.

**Page 5**  `[recipe] diamond_filter`

**Page 6: Stacks of filters**

Filters stack: 16 Iron, 12 Diamond, 8 Netherite or 4 Illyrium in one slot.

The Refinery takes the whole stack and wears the top filter. When it is used up, the next starts fresh.

A worn filter never stacks with another filter.

**Page 7: Storage blocks**

Illyrium Ingots, Raw Illyrium and Dirty Illyrium Ingots pack nine to a block, and each block crafts back into nine. No machine takes the blocks.

A *Block of Illyrium* needs a diamond pickaxe, gives off a faint light and makes a beacon base.

**Page 8**  `[recipe] illyrium_block, raw_illyrium_block`

**Page 9**  `[recipe] dirty_illyrium_block`

## Magnatite

**Page 1**

*Magnatite Ore* lies deep underground, mostly in deepslate, and needs a diamond pickaxe. It is a little easier to find than diamond. As with the other ores, keep the ore block: the machine takes it as it is.

The Magnetic Centrifuge spins each ore into Magnatite Nuggets and one *Carbon Dust*.

**Page 2**  `[recipe] magnatite_ingot_from_nuggets`

Nine nuggets make a *Magnatite Ingot* by hand or in the Combination Forge.

**Page 3**  `[recipe] copper_tetrium_coil`

Fit the *Copper Tetrium Coil* to a centrifuge and it can magnetise ingots into *Charged Magnatite Ingots*. Each try may fail; a failed try keeps the ingot.

**Page 4: Storage blocks**

Magnatite Ingots, Raw Magnatite and Carbon Dust pack nine to a block, and each block crafts back into nine. The centrifuge takes none of the blocks.

A *Block of Magnatite* makes a beacon base and works like a weak magnet: dropped items within 5 blocks slowly slide towards it, unless a wall is in the way.

**Page 5**  `[recipe] magnatite_block, raw_magnatite_block`

**Page 6**  `[recipe] carbon_block`

## Molten Metals

**Page 1**

Tetrium, Magnatite and Illyrium melt in a Tinkers' smeltery or a Thermal Magma Crucible, and pipe and store like any fluid. A nugget is 10 mB and an ingot 90 mB, and both cast back one for one.

Ore melts to exactly what the BSP machines make from it: Tetrium ore 40 mB, four nuggets; Magnatite ore 30 mB, three. The slag and the Carbon Dust come only from the BSP machines.

Illyrium ore, Dirty Illyrium and Charged Magnatite do not melt: the Crucible, the Refinery and the Centrifuge are their only way.

**Page 2: Spills**

Spilled, molten metal burns whatever wades into it, as lava does, and meets water as lava does: a still pool sets to *Obsidian*, a flowing edge to *Cobblestone*, and the metal is gone.

A dispenser pours a molten bucket, and fills an empty one from a pool in front of it.

---

# Machines

The parts every machine is made of, and how to build the multiblocks, the Totem Forge among them.

## Machine Parts

**Page 1**

Every machine block is built from the same few parts. Make these first:


- *Slag Brick*: smelt Tetrium Slag.
- *Tetrium Plate*: put a Tetrium Ingot in the Combination Forge.
- *Machine Chassis*, *Tetrium Coil*, *Drive Motor* and the *Basic Control Circuit*: see the next pages.

**Page 2**  `[recipe] machine_chassis, tetrium_coil`

**Page 3**  `[recipe] drive_motor, circuit_substrate`

**Page 4**  `[recipe] basic_control_circuit`

Each controller needs this circuit upgraded for its job: Crucible, Refinery or Mint.

**Page 5: Cores**

The *Dimensional Core* is an Illyrium Processor sealed in Illyrium with Eyes of Ender. The *Teleport Core* binds one with Charged Magnatite, Charged Resonance Crystals and Shulker Shells.

**Page 6**  `[recipe] dimensional_core, teleport_core`

## Illyrium Crucible

**Page 1**

A 3 x 3 x 3 multiblock that runs on lava. It smelts Illyrium Ore with slag into Dirty Illyrium Ingots, and alloys Pure Illyrium Dust with Tetrium Dust into Illyrium Nuggets.

The lower Lava Pylons (orange sockets) take lava by pipe. The upper ones (yellow sockets) take RF once an RF Upgrade is fitted.

Stuck on a build? Empty your hand and **sneak + right-click** the controller for the step-by-step Assembly Guide.

**Page 2**  `[picture] Illyrium Crucible`

Controller at the bottom front centre. 12 Casing, 8 Lava Pylons, 2 Item Hatches, 1 Core.

**Page 3**  `[recipe] thermal_lining, crucible_control_circuit`

**Page 4**  `[recipe] illyrium_casing, illyrium_core`

**Page 5**  `[recipe] lava_pylon, item_hatch`

**Page 6**  `[recipe] illyrium_crucible`

**Page 7**  `[recipe] alloy_yield_module`

Up to three *Alloy Yield Modules* fit an Illyrium Crucible. Each adds one Illyrium Nugget to every alloy job: three nuggets become six with all three.

## Illyrium Refinery

**Page 1**

Washes Dirty Illyrium Dust into Pure Illyrium Dust using water and a filter.

The Refinery Pump takes water (blue socket) and RF (yellow socket). The Item Hatch takes dust in and gives pure dust out.

Stuck on a build? Empty your hand and **sneak + right-click** the controller for the step-by-step Assembly Guide.

**Page 2**  `[picture] Illyrium Refinery`

Controller at the bottom front centre. 8 Casing, 1 Core, 2 Tank Glass, 1 Item Hatch, 1 Pump.

**Page 3**  `[recipe] refinery_control_circuit, illyrium_glass`

**Page 4**  `[recipe] refinery_pump, illyrium_refinery`

**Page 5**  `[recipe] refining_yield_module`

Up to three *Refining Yield Modules* fit an Illyrium Refinery. Each gives every job a one in six chance of a second Pure Illyrium Dust; three make it one in two.

## RF Upgrades

**Page 1**

Fit an RF Upgrade to a machine and it can take RF. It then runs faster and, on either crucible, uses less lava. Mk I, II and III give 5%, 10% and 30%.

The Combination Forge runs on RF alone with an upgrade, at twice its coal speed.

**Page 2**  `[recipe] rf_upgrade_mk1, rf_upgrade_mk2`

**Page 3**  `[recipe] rf_upgrade_mk3`

## Magnetic Centrifuge

**Page 1**

A multiblock one block high and three by three. It separates Magnatite Ore and, with a Copper Tetrium Coil, charges Magnatite Ingots. It always needs RF, fed into the Power Port (yellow socket); the Item Hatch (blue socket) takes items in and out.

Stuck on a build? Empty your hand and **sneak + right-click** the controller for the step-by-step Assembly Guide.

**Page 2**  `[picture] Magnetic Centrifuge`

Controller front centre, Rotor in the middle, Item Hatch left, Power Port right, 5 Casing.

**Page 3: Stacking**

Put another Rotor on top of the first and ring it with eight Casing to add a layer, up to six layers.


- More layers: more nuggets from each ore, up to 7 to 9 with six.
- More layers: a better chance to charge an ingot, from 1 in 6 up to 1 in 2 with five.
- Six layers: each charging try is much quicker.

Every layer draws power, and charging draws far more than separating.

**Page 4**  `[recipe] centrifuge_casing, centrifuge_rotor`

**Page 5**  `[recipe] centrifuge_power_port, magnetic_centrifuge`

## The Totem Forge

**Page 1**

A 2 x 2 x 3 multiblock that pours a new *Shatter Totem*. It melts a long bill of metals into its tanks, fills a mould of eight pieces standing in its hollow middle, and lets the totem set.

Stuck on a build? Empty your hand and **sneak + right-click** the controller for the step-by-step Assembly Guide.

**Page 2**  `[3D structure] Totem Forge`

Bottom: the Totem Forge front left, the Metal Intake behind it, a Forge Hearth on the right of each. Middle: empty. Top: Melt Tanks left, Pour Head front right, Forge Cap behind it.

**Page 3: The metal**

The tanks must hold the whole metal bill before the forge pours. Its screen shows a tube for each metal; by default 128 Tetrium, 32 Magnatite, 8 Charged Magnatite, 12 Illyrium, 32 Allthemodium, 16 Vibranium, 8 Unobtainium and 2 Netherite Ingots.

Ingots go into the Metal Intake or the screen's slot and melt one at a time, burning lava from the Forge Hearths. An RF Upgrade speeds it up. Molten Tetrium, Magnatite and Illyrium can be piped straight into the intake.

**Page 4: The mould**

The Totem Mould goes into the hollow one piece at a time, in order: the Base, two Feet, the Torso, two Arms, the Head, and the Totem Core last. Right-click the forge with each piece.

**Sneak + right-click** with an empty hand, or TAKE PIECE OUT on the screen, takes the last piece back out, until the metal is poured.

**Page 5: Pouring**

With the mould complete and the tanks full, press **POUR**.

If you own no Shatter Totem, the pour is free and the totem sets in 5 days. If you own any, you pay 4 Illyrium Shatter Coins for each one first (or their worth in any other Shatter Coins, with change), and it sets in 15 days.

You can have one totem pouring or setting at a time, on any server.

**Page 6: Setting and stealing**

The totem sets on real time, even while you are away, and you are told when it is ready. Right-click the forge with an empty hand to take it out: a *Forged Shatter Totem*, tier I, yours.

Anyone else must steal it the same way: they stay by the forge for two and a half minutes while you are warned. Break the forge before the totem has set and the pour is lost.

**Page 7**  `[recipe] forge_hearth, totem_forge`

**Page 8**  `[recipe] metal_intake, melt_tank`

**Page 9**  `[recipe] pour_head, forge_cap`

## The Totem Mould

**Page 1**

Seven mould pieces and a core make one mould. Each piece looks like the totem with its own part picked out: the Base, the Foot and Arm (two of each go in, left and right), the Torso and the Head.

A piece lasts three pours, then cracks. It takes no enchantment and no repair. The *Totem Core* becomes the forged totem's orb, so every pour needs a new one.

**Page 2**  `[recipe] mould_shell`

Mould Shells come two at a time; every piece is built from them.

**Page 3**  `[recipe] base_mould`

**Page 4**  `[recipe] foot_mould, torso_mould`

**Page 5**  `[recipe] arm_mould, head_mould`

**Page 6**  `[recipe] totem_core`

## Tracking Your Machines

**Page 1**  `[item shown] machine_tagger`

**Right-click** a machine with the *Machine Tagger* to track it; **sneak + right-click** to stop. Right-click the air for your list: name each machine, remove tags, and buy more tag slots.

You can tag only machines you could open yourself. Your slots stay yours if the tagger is lost.

**Page 2: Tags and slots**

Holding the tagger, your tracked machines nearby show green corner marks and their names, even through walls.

You start with 2 tag slots. More cost *Copper Shatter Coins*, a little more for each one.

**Page 3: The Holo Grid**

The **HOLO** button in your inventory opens the *Holo Grid*. Flip its lever to **BUILD**, drag on the grid to draw a box, then pick a tracked machine, the map, all tags, **INVENTORY** or **CURIOS** from the drawer.

Up to 9 pages, each with its own grid. Presets keep whole sets of pages.

**Page 4: Watching**

In **VIEW** each box shows its machine's own screen live, minus your inventory, over a strip with its name and how busy it is. Others show items, power, fluids and progress; unloaded ones, their last reading.

**POPOUT** opens the grid in its own window. **PIN** puts one box in a corner of your screen.

**Page 5: Remote Control**

To work a machine from the grid, buy **Remote Control** in the tagger (Diamond Shatter Coins) and stand inside the range of a *Remote Control Transmitter* that covers the machine. A box marked **OPERATE** or **CLICK TO OPERATE** then opens the machine's own screen.

**Page 6**  `[item shown] remote_transmitter`

Reaches 16 blocks each way, plus 16 for every *Range Card* in its three slots, up to 3,072. It uses FE while someone works a machine through it. You and your team can use it.

**Page 7: Inventory Link**

A machine screen opened through a transmitter lets you move items inside the machine and use all its buttons and switches. Your own inventory stays closed off unless the transmitter has the **Inventory Link**: its placer buys it in the transmitter's screen with *Illyrium Shatter Coins*, and it stays in the transmitter when it is mined.

Whatever is on your cursor when such a screen closes goes back into the machine, or drops beside it when the machine is full.

**Page 8: Dropping in**

Holding a stack in the **INVENTORY** box of the Holo Grid, click a machine's box, or let go over it, to put the stack in as a hopper above the machine would. What does not fit stays on your cursor.

It needs **Remote Control**, a powered transmitter covering you and the machine, and its **Inventory Link**.

**Page 9**  `[recipe] machine_tagger`

**Page 10**  `[recipe] range_card`

**Page 11**  `[recipe] remote_transmitter`

---

# Shatter Coins

Coins pay for the strongest totem upgrades. You press them yourself.

## Blanks and Coins

**Page 1**

There are five coins: Copper, Gold, Diamond, Netherite and Illyrium. Each is worth twice the one before.

A coin starts as a *Shatter Blank*, is built up into a tier's coin blank, and is then pressed in the Shatter Coin Factory.

**Page 2**  `[recipe] shatter_blank`

**Page 3**  `[recipe] copper_coin_blank`

Each tier's blank is crafted around the blank of the tier below it.

**Page 4**  `[recipe] gold_coin_blank, diamond_coin_blank`

## The Shatter Coin Factory

**Page 1**

An end-game machine built in slices. One slice is 1 wide, 2 high and 3 long. Put blanks in the Blank Hatch and RF in the Power Port, both at the back.

Pressing takes real time, from hours to days by tier, and carries on while you are offline. The coin being made shows in the middle of its lane. Coins collect in the tray and must be taken by hand.

Stuck on a build? Empty your hand and **sneak + right-click** the controller for the step-by-step Assembly Guide.

**Page 2**  `[picture] Factory slice`

Bottom from the front: Controller, Frame, Blank Hatch. Top: Frame, Press, Power Port.

**Page 3: Joining slices**

Build slices side by side, facing the same way, and they join into one machine with one screen. Alone you may own up to 10 slices; in a team each member owns fewer (see Coins in a Team).

Each slice presses its own blanks. RF is shared, and cabling more Power Ports charges the machine faster.

**Page 4**  `[recipe] mint_control_circuit, conveyor_belt`

**Page 5**  `[recipe] press_die, factory_frame`

**Page 6**  `[recipe] factory_press, factory_blank_hatch`

**Page 7**  `[recipe] factory_power_port, shatter_coin_factory`

## Motivators

**Page 1**  `[item shown] factory_motivator`

Place up to three on top of a complete factory slice. One, two or three cut that slice's press time by 15%, 30% or 50%.

They pulse faster the more a slice has, and link up with their neighbours.

**Page 2**  `[recipe] resonance_crystal, illyrium_processor`

**Page 3**  `[recipe] factory_motivator`

## The Coin Vault

**Page 1**  `[item shown] coin_vault`

A safe that holds only Shatter Coins, 27 stacks of 12 per block. Nothing can pipe coins in or out.

Vault blocks of yours that touch join into one vault, up to 3 x 3 x 3. You may own 27 vault blocks.

**Page 2**  `[recipe] coin_vault`

The block keeps its lock and alarm when you break it and place it again.

**Page 3: Access and Security**

On the **Access** tab, type the name of anyone who has ever joined to let them open the vault, or switch your whole **team** in. They can move coins but cannot change the settings. The team switch follows your team, and goes off if you leave it.

On the **Security** tab, buy up to three lock levels and an Alarm with coins. The Alarm warns everyone with access the moment someone starts picking the lock.

**Page 4: Lockpicking**

Anyone without access can pick the lock: 2 minutes, plus 1 minute for each lock level, staying within 4 blocks. If they finish, they take a quarter of the coins, chosen at random. Illyrium coins are safe while the vault holds 3 or fewer.

Breaking a vault that is not yours gives no coins: they are kept for the owner, who collects them by opening any vault of theirs.

**Page 5: Interest**

Coins in your vaults earn interest every day: XP levels and Tetrium Ingots for the coin value stored, counted across all your vaults on this server. Netherite and Illyrium coins also earn Illyrium Ingots: at least 2 every 3 days while you keep one.

Interest builds up while you are offline, but stops at 3 days' worth. Press **Redeem** on the Storage tab to collect it and start it building again.

**Page 6: Bigger hoards**

The more coin value you keep, the better the rate. From 32 coin value everything pays half as much again, from 128 twice as much, and from 512 three times as much.

Before that, every 10 coin value earns 1 XP level and 3 Tetrium Ingots a day, and every 32 value in Netherite and Illyrium coins earns 1 Illyrium Ingot. A day pays at most 100 levels, 384 Tetrium and 4 Illyrium.

**Page 7: Prize rolls**

While your vaults hold 32 coin value or more, counting every server, you earn a **prize roll** every 12 hours, up to 6 waiting.

Each roll is a random item from the server's prize table, given when you press **Redeem**. The rarer the prize, the less often it comes up; when you win a rare one, the chat tells you the odds.

The vault's **Interest** tab shows your step, what you earn a day, what is waiting and when the next roll comes.

## Coins in a Team

**Page 1: Factories**

Alone you may own 10 factory slices. In a team each member owns fewer: 8 in a team of 2, 7 in a team of 3, 6 in a team of 4 and 5 in a team of 5. The number follows the team as it is, across every server: leave it and you are back to 10.

If you own more than your number (when your team grows), your newest slices pause until you are back within it.

**Page 2: Team stamps**

Every coin a factory presses is stamped with its owner's team, or as pressed outside a team. The tooltip says which, and coins with different stamps do not stack. Banks, vaults and trades keep the stamp.

On your own totem any coin pays. On a teammate's totem only coins pressed for your team pay, and coins with no stamp at all (from loot, or older than stamps).

**Page 3: Re-pressing**

A coin pressed outside your team, or for another team, goes into a slice's blank slot like a blank. It is pressed again in half the time and for half the RF, and comes out for your team.

Coins that pay for your team already are not taken, and nothing is re-pressed while the factory's owner is in no team.

**Page 4: Team surcharge**

Tier raises and upgrades on the totem of a player in a team cost 6% more for each member after the first: +6% in a team of 2, up to +24% in a team of 5. The extra is paid in Shatter Pieces from the buyer's bank, and the totem's card shows how many.

Compass Tuner upgrades cost the same in a team or alone.

## The Shatter Bank

**Page 1**

The *Shatter Bank* is a two-block machine admins place at spawn and in safe zones. Right-click it to open your account.

Your account holds **Shatter Pieces**, the everyday money. Pieces are never an item: they live in the account, and the same balance follows you to every server of the network.

Every player is given 500 pieces on their first join.

**Page 2: Coins and pieces**

The bank also keeps *Shatter Coins* for you, by tier. Coins in the bank are safe from raids but earn **no interest**: a Coin Vault pays interest and can be robbed. Choose.

Deposit coins to keep them, or **convert** them: a Copper coin becomes 1,000 pieces, each higher tier double the one below. Converting is one way. Pieces never turn back into coins.

**Page 3: Paying and the log**

From the account screen you can pay any player on the network, online or not; large payments ask you to confirm, and you can refuse incoming payments.

The transaction log lists what you bought and sold, who you paid and who paid you, with filters and a search. It is kept for 90 days.

Commands are a backup: **/bank**, **/bank pay**, **/bank log**.

**Page 4: Daily reward**

Once a day, the first time you log in on any server of the network, **50 pieces** go into your account, with a line in chat to say so.

If you are online when midnight comes, the new day's reward arrives then. Days run from midnight to midnight.

## Safety Deposit Box

**Page 1**

A *Safety Deposit Box* is a cabinet admins place beside the bank. Right-click it to rent **your own box**: the same box opens from any of these cabinets on the network, and what is inside is safe at all times.

Rent is paid by the day, in pieces or coins, for as long ahead as you like. A box starts with **6 slots**; buy **3 more** at a time, up to 18.

**Page 2: Rent and fees**

When the rent runs out nothing is lost: your slots and their contents are kept, but the drawer is locked until you pay rent again, plus a **holding fee** for every day the box sat unpaid. Leave it long and it costs more to get back.

Shatter Coins and totems cannot be stored in a box. The bank keeps coins; totems belong in the world.

## The Land Office

**Page 1**

The *Land Office* sells land. Right-click it for a map of the plots around you: **amber** plots are for sale at a set price, **dashed** areas are open ground where you mark out your own plot, and **green** plots are yours.

Click a plot to see its size and price, then press **Buy** and confirm. The price comes out of your bank account.

**Page 2: Open ground**

For open ground, mark the corners with the land wand (**/claim tool**); the office opens by itself with the price of what you marked, and shows how near it lies to other plots.

**Enlarge** grows one of your plots to an outline that covers it, paying for the new ground. **Give up** returns part of what you paid and frees the land.

## Kits

**Page 1**

A kit is a bundle of items the server hands out. Open the kit browser with the KITS button above your inventory, a key you bind in Controls, or **/kits**.

Every kit you may see is a card: its picture, its name, and what stands between you and it.

**Page 2: Reading a card**

A green card is ready: press REDEEM on it and the items land in your inventory.

A grey card is one you took lately. It says how long until it is ready again, or that it was once only.

A card with a rank on it needs that rank; the steps show where you stand and how far there is to go. A card naming a server is taken on that server. A price in pieces comes from your bank account. A card counting slots needs that much room in your inventory first.

**Page 3: No totem**

Some kits are only for players who own no Shatter Totem: none carried, placed, put away, or on another server. While you own one, the card is grey and says **You own a totem**.

A totem a kit gives you is a new one, made in your name.

**Page 4: Waiting for you**

A kit given to you as a reward, or at your first login, waits in violet when it did not fit or came while you were away. Free the slots it names and press TAKE IT.

Nothing is lost: a kit that cannot fit stays waiting until it can.

**Page 5: Looking inside**

Click a card's picture to see what is in the kit, with the counts, and every condition ticked or crossed. BACK returns to the wall.

On a network your kits and what you have taken are the same on every server.

## Raid Kits

**Page 1**  `[item shown] raid_kit_shop`

The *Raid Kit Shop* sells gear for extraction raids in PvP arenas. Right-click it to see its raid kits and extraction packs.

What you buy waits for your next raid on any arena, on any server. Sign up for the raid itself at the arena's Raid Gate.

**Page 2: Kits and packs**

A **raid kit** is the gear you take in. Its card shows the items and the price: pieces from your bank, or coins you carry.

An **extraction pack** sets how many stacks you can get out of one raid. Without one, the NONE card says how many.

**Page 3: One of each**

You hold at most one raid kit and one pack. Buying another pays the first back in full, and so does BOUGHT · CANCEL, any time before the raid starts.

The line at the top of the shop names what waits for your next raid. You can also go in with neither.

**Page 4: Raid gear stays in raids**

When the raid starts, the kit's items arrive with an amber line: **Raid kit: can't be extracted**. They go into no container, shop, trade or machine, and none of them leaves the raid.

Leaving the server during the raid takes all of it, and what it cost is not paid back.

## The Trade Post

**Page 1**

The *Trade Post* is a steel trading desk two blocks wide and two high that admins place at spawn and in hubs. It is where players trade with each other, and where the market is.

Its four keys open their pages: **MARKET**, **SELL**, **COLLECT** and **TRADE**. Click anywhere else on the desk for the market.

**Page 2**  `[3D structure] Trade Post`

The Exchange Desk. The scales on the counter tip while a trade runs, and the beacons on the hood turn while anyone uses the post.

**Page 3: Who is here**

At the right of the screen is everyone standing at a Trade Post on any server of the network, with their server's name. A grey mark means they are busy in a trade.

Pick a name and press **TRADE** to ask them. See Trading with Players.

## Trading with Players

**Page 1**

A request lasts 30 seconds and comes up as a card on the other player's screen, with **ACCEPT** and **DECLINE**. You can have one request out at a time; **TAKE BACK** withdraws it.

Accepted, you both get the trade screen: your 12 offer places at the left, theirs at the right, a pieces box under each, and a chat between the two of you.

**Page 2: Ready**

You see what the other player puts in as they do it. Any change to either offer turns both **READY** lights off, so nobody is shown one thing and given another.

When you are both ready, five lights count down 5 seconds and the offers lock. Press READY again to stop. At the end the items and pieces cross over in one go.

**Page 3: Room and leaving**

Before anything moves, the trade checks that both of you have room for what you are getting. If not, nothing moves and you are told who is short of space.

Closing the screen, walking more than 8 blocks from the post, logging out or dying ends the trade, and your offer comes back to you.

Shatter Totems and Totem Cores never go into an offer.

## The Market

**Page 1**

The market is one list for the whole network. On **SELL**, put up to 9 stacks into a lot, type a price in pieces and press **LIST LOT**. A lot stays up for 7 days, and you can have 10 at once.

On **MARKET**, search by item or seller and sort by newest, cheapest or dearest. A card opens the lot: every stack, the price and what you pay.

**Page 2: The tax**

Listing costs a **5% tax** on the price, rounded up, paid when you list and kept if the lot does not sell. The buyer pays the price plus the same 5%. Both taxes go into the network's lottery pot.

A lot is bought whole. The seller is paid at once, with a message, or at their next login.

**Page 3: Collecting**

A lot you cancel, and one whose 7 days run out, waits in your **Collect** box. **COLLECT ALL** fills your inventory and leaves the rest in the box.

Shatter Totems and Totem Cores cannot be sold, not even inside a shulker box.

Score Screens can show the market as the **Market Board**: the newest lots with their prices and how long ago each was listed.

Looking for something nobody sells? Place a buy order.

## Buy Orders

**Page 1**

Want something nobody sells? On **MARKET**, press **WANTED**, then the **+ NEW ORDER** card. Find the item by name, set how many and the price each, and press **PLACE ORDER**.

The whole price leaves your bank at once and is held for the order. You can have 10 open, each for up to 9 stacks of one item.

**Page 2: Filling an order**

On **WANTED** each order is a card: the item, the price each and how many are still wanted. Orders you can fill from your inventory are lit.

Open a card, choose how many to **SEND** and press **FILL**. The items leave your inventory and you are paid at once, less the 5% market tax, which goes to the lottery pot.

**Page 3: Plain items only**

An order takes only the plain item: no enchantments, no damage, no custom name. Shatter Totems and Totem Cores cannot be ordered.

Orders fill a little at a time from anyone on the network. What is sent waits in the buyer's **Collect** box at any Trade Post, and the buyer hears each time.

**Page 4: Closing an order**

An order lasts 7 days. Open your own order to **CANCEL ORDER**. When it is cancelled or runs out, the pieces held for what was not sent go back to your bank.

Score Screens can show the **Wanted Board**: the open orders, best pay first. A second screen on the **Market Board** shows what is for sale.

## Market on the Go

**Page 1**  `[item shown] portable_banker`

The *Portable Banker* has a **MARKET** key under the Shopping Network. The market is its own one-time unlock: **UNLOCK MARKET** takes 12 Netherite Shatter Coins from your inventory, and it stays with your account on every server.

**Page 2: Buying and selling**

MARKET opens the same market as a Trade Post: browse, buy, list lots and collect, wherever you are.

There is no list of traders on the Portable Banker. Trading with another player needs a Trade Post, and nobody can ask you to trade while you are only on the banker.

The unlock lasts the season, like the Shopping Network.

## The Lottery

**Page 1**

The network has one lottery pot. It fills from the market's taxes and from half of what players pay for shop items.

Everyone who has played on the network in the past week is in the lottery, with one equal chance each. There are no tickets to buy or earn. Operators and staff ranks are left out.

**Page 2: The draw**

An admin draws the lottery when they choose. Chat on every server counts down from 5 and then names the winner and what they won.

The winner takes the whole pot, straight into their bank. A winner who is offline is told when they next log in.

After a draw the pot starts again, and everyone who keeps playing is in the next one.

**Page 3: Watching the pot**

The **LOTTERY** tab on a Trade Post turns a drum of the names of everyone in, beside the pot, how many are in and your own chance. The last five winners are along the bottom.

The *Portable Banker* shows the pot and your chance on its account page, and Score Screens can show the **Lottery** board.

## The Bounty Board

**Page 1**  `[item shown] bounty_board`

A *Bounty Board* is an old wanted board with four poster screens. Each poster shows a player with a price on their head: their face, the reward, how long it has left and who offered it, the biggest first.

Its keys open **BOARD**, **PLACE** and **HUNTS**.

**Page 2**  `[recipe] bounty_board`

Dark oak, two glass panes, a Basic Control Circuit and a gold ingot. Place it anywhere; it breaks with an axe.

**Page 3: The screen**

The bounties are the same on every server of the network. **WANTED** shows them all, six at a time, with a search and a sort. **MY HUNTS** shows the bounties you accepted, and **MY BOUNTIES** the ones you put up.

Score Screens can show the **Most Wanted** board.

## Placing a Bounty

**Page 1**

On **PLACE A BOUNTY**, pick the player, then the reward: pieces from your bank, or coins of one tier from your inventory. Staff, new players still under protection and you yourself cannot be targets.

Add notes if you like. Only hunters who accept the bounty read them.

**Page 2: Time and bonus**

Pick how long it runs, from an hour to 30 days. A **bonus** is an extra amount paid only if the kill comes within its own, shorter window; after that it comes back to you.

You pay the reward, the bonus and a 5% fee into the lottery pot when you place it.

**Page 3: When it ends**

If nobody claims it, the reward and bonus come back when it ends; coins wait in your **Collect** box. You may cancel while nobody has accepted it. The fee stays paid either way.

The target hears that there is a price on their head. The posters say who offered it.

## Hunting a Bounty

**Page 1**

Open a poster and press **ACCEPT THIS BOUNTY**. Its notes appear, and the kill is yours to make. You can hold five at once and drop one with **ABANDON**.

You cannot hunt yourself, your own bounty, a teammate or an ally.

**Page 2: The kill**

Your own hit counts, and so do your arrows, tridents and other shots. A fall, lava, fire or the void counts too if you hit them in the 5 seconds before and no mob hit them since.

A mob's blow never counts, nor do your tamed wolf, TNT or a machine.

**Page 3: Your reward**

One kill pays every bounty you accepted on that player, with the bonus if it came in time. Other hunters' bounties on them stay up.

Pieces go straight to your bank. Coins wait in your **Collect** box: a Bounty Board offers them to you as soon as you open it, and a Trade Post's COLLECT has them too.

---

# Radiation

Uranium, pellets and fuel rods give off radiation. Store them safely and wall it in.

## The Lead-Lined Chest

**Page 1**  `[item shown] lead_lined_chest`

Raw uranium and yellorium, yellorite ore, plutonium and polonium pellets, yellow cake and fuel rods give off radiation from an ordinary chest, through walls. A full chest of raw uranium reaches about eighteen blocks.

Nothing in a *Lead-Lined Chest* gives off radiation, however much is in it.

**Page 2: A chest like any other**

Two side by side join into a large chest. Hoppers and pipes reach it from any side, comparators read it, and breaking it spills what is inside.

The light on the lid glows green while it is shut and amber while it is open, and its screen carries a green **SHIELDED** tag.

**Page 3**  `[recipe] lead_lined_chest`

Eight lead plates round a wooden chest. Any mod's lead plates will do.

## Radiation Shielding

**Page 1: How it travels**

Radiation spreads from its source in straight lines and weakens with distance. Each block in its way takes some off: an ordinary wall very little, water a little more, a block of lead nearly all of it.

A Geiger counter clicks when it reaches you, and a dose shows as the Radiation effect.

**Page 2**  `[item shown] radiation_shielding_panel`

A *Radiation Shielding Panel* stops all radiation passing through it. Wall a reactor or a store room with panels and nothing reaches the other side.

Panels side by side join into one riveted wall.

**Page 3**  `[item shown] radiation_shielding_window`

The *Radiation Shielding Window* is a thick lead-framed pane. It lets a tenth of the radiation through and all of the light. Windows side by side join into one sheet of glass.

**Page 4**  `[item shown] radiation_shielding_door`

The *Radiation Shielding Door* blocks nearly all radiation while it is shut and almost none while it is open. Open it by hand or with redstone, and keep it shut.

**Page 5**  `[recipe] radiation_shielding_panel, radiation_shielding_window`

**Page 6**  `[recipe] radiation_shielding_door`

All three are as hard as iron.

## Totem Radiation Coating

**Page 1**  `[item shown] totem_radiation_coating`

Use a *Totem Radiation Coating* on a Radiation Shielding Panel, Window or Door to coat it: one tin per block, one for a whole door. It stays on when the block is broken and placed again.

**Page 2: Layers**

Coated shielding all round a totem, within 32 blocks, weakens its radiation: each coated layer takes a fifth off how far away it is seen, up to four.

A coated roof alone does nothing, and an open door does not count.

**Page 3**  `[recipe] totem_radiation_coating`

Pure Illyrium Dust, Lead Plates and Tetrium Dust make four.

---

# Store Credit

Tickets that pay at chosen shops, at the Land Office or for teleports, before your bank.

## Store Credit Tickets

**Page 1**  `[item shown] store_credit`

A *Store Credit Ticket* holds Shatter Pieces to spend at the places its tooltip names: certain shops and the shops inside them, plots at the Land Office, or teleports. Keep it in your inventory and it pays there before your bank. The server's staff give them out, often as a thank-you for supporting the server.

**Page 2: Paying**

Where a ticket works, the strip along the bottom of the shop or Land Office screen turns into the ticket. Click it to pay from your bank instead, and again to use the ticket.

The ticket pays what it holds and your bank pays the rest. With several tickets, the one that runs out soonest pays first. Your first purchase with a ticket makes it yours alone.

**Page 3: The clock**

Some tickets last a set time from their first purchase. The clock starts with that purchase.

A warning comes a day before the end and an hour before it. When the time is up, whatever is left is gone, and the ticket with it.

---

# The Base Teleporter

Move your whole base, blocks, machines and all, to a Landing Beacon in one jump.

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

*Display Panels* beside the core make its screen bigger. A *Relocation Frame* is structure and joins nothing.

**Page 5: One machine**

Parts placed together share one casing, so the machine reads as one unit.

*Relocation Armour* shapes itself against the parts beside it: a slope against one, a corner where two meet or on a diagonal. On the ground it is a low skirt; on top of parts, a full ramp. It joins nothing.

**Page 6: Bonuses**

Mirror every part round the core, left to right and front to back, and the charge runs 15% faster. A Stability Anchor on each of the core's four sides cuts the damage from falling pylons by a further quarter. The core's NEEDS view shows which bonuses are on.

**Page 7**  `[3D structure] Both bonuses`

Anchors on all four sides at the core's foot; coils and cells mirrored round its top.

## Region and Pylons

**Page 1: The region**

The core moves a region round itself: a box, a cylinder standing or lying, a sphere, or a hexagonal prism standing or lying. Set its shape, size and offset on the core's REGION view; Show outline draws it in the world.

The core and every joined part must be inside, and it may not reach into another team's claim, hold another player's totem or leave a zone that blocks teleporting out. Every block but air counts, fluids too.

**Page 2**  `[item shown] teleport_pylon`

*Teleport Pylons* hold the region together. Stand them within a block of its outer surface: one per 256 blocks of surface, at least four, and one or more in each quarter round the core, seen from above. Stacked pylons count once.

**Page 3: Losing pylons**

The core shows pylons standing, pylons needed and how many can fall. If more fall during a charge, the jump cancels and part of the base breaks, as if mined.

Containers are a quarter as likely to break, and spill. Shock Dampeners and anchors on all four sides make it less.

**Page 4: Whole machines**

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

## Teleporter Recipes

**Page 1**  `[recipe] relocation_core`

**Page 2**  `[recipe] relocation_energy_cell, relocation_plasma_reservoir`

**Page 3**  `[recipe] relocation_input_port`

Steel and bronze from any mod will do.

**Page 4**  `[recipe] stability_anchor, warp_coil`

**Page 5**  `[recipe] relocation_trigger, upgrade_bay`

**Page 6**  `[recipe] display_panel, relocation_conduit`

**Page 7**  `[recipe] relocation_frame, relocation_armour`

**Page 8**  `[recipe] teleport_pylon, landing_beacon`

**Page 9**  `[recipe] range_upgrade, overwrite_upgrade`

**Page 10**  `[recipe] allegiance_filter, shock_dampener_1`

**Page 11**  `[recipe] shock_dampener_2, shock_dampener_3`

