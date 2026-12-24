"""Base relocation coverage list (RL-A1): every block entity and entity class in the pack's jars, how a move treats it, and its test.

Reads every class of every jar in the pack's mods folder (and the jars nested in them) plus the Forge/Minecraft jar for the class
tree, and writes a Markdown appendix with one row per block entity class and one per entity class, by mod. Run it again when the
pack, a handler or a test changes:

    python3 -I tools/relocation_coverage.py "<pack instance>/mods" <forge-1.20.1-...-srg.jar> "<vault>/Claude Notes/Base Relocation - Coverage Appendix (RL-A1).md"

Flags read from the bytecode (a class and its inner classes):
  pos      writes or reads a block position (NbtUtils.writeBlockPos/readBlockPos, BlockPos.asLong/of, GlobalPos.of, the CODECs)
  time     reads the world's game time (a timer kept as a game time)
  caps     hands out Forge capabilities (items, fluids, energy)
  onLoad / setRemoved / unload   overrides the hooks a move runs (onLoad at the landing, setRemoved at the old place)
  uuid     writes a UUID (an owner, a network id)
BSP-Core's own rows come from its source, not from the pack's (older) jar: see the main coverage note.
"""
import collections
import io
import os
import re
import struct
import sys
import zipfile

POS = {('net/minecraft/nbt/NbtUtils', 'm_129224_'), ('net/minecraft/nbt/NbtUtils', 'm_129239_'), ('net/minecraft/core/BlockPos', 'm_121878_'),
       ('net/minecraft/core/BlockPos', 'm_122022_'), ('net/minecraft/core/GlobalPos', 'm_122643_')}
POS_FIELDS = {('net/minecraft/core/BlockPos', 'f_121852_'), ('net/minecraft/core/GlobalPos', 'f_122633_')}
BE = 'net/minecraft/world/level/block/entity/BlockEntity'
ENTITY = 'net/minecraft/world/entity/Entity'
CATS = [('living', 'net/minecraft/world/entity/LivingEntity'), ('hanging', 'net/minecraft/world/entity/decoration/HangingEntity'),
        ('minecart', 'net/minecraft/world/entity/vehicle/AbstractMinecart'), ('boat', 'net/minecraft/world/entity/vehicle/Boat'),
        ('projectile', 'net/minecraft/world/entity/projectile/Projectile'), ('item', 'net/minecraft/world/entity/item/ItemEntity'),
        ('xp', 'net/minecraft/world/entity/ExperienceOrb'), ('falling block', 'net/minecraft/world/entity/item/FallingBlockEntity'),
        ('primed tnt', 'net/minecraft/world/entity/item/PrimedTnt'), ('display', 'net/minecraft/world/entity/Display')]
GOES = {'living', 'hanging', 'minecart', 'boat'}  # BlockMover.goes
STAYS_BY_RULE = {'projectile', 'item', 'xp', 'falling block', 'primed tnt'}

# How a move treats each mod's blocks (RelocationHandlers and its handlers). Mods not named here move as they are.
HANDLERS = {
    'refinedstorage': 'RefinedStorageHandler (nodes and networks follow)', 'cabletiers': 'RefinedStorageHandler (its nodes are RS nodes)',
    'extrastorage': 'RefinedStorageHandler (its nodes are RS nodes)', 'rsrequestify': 'RefinedStorageHandler (its nodes are RS nodes)',
    'create': 'CreateHandler (Controller, LastKnownPos, Source, EnginePos rewritten; train and logistics blocks refused)',
    'create_connected': 'CreateHandler (keys rewritten)', 'createaddition': 'CreateHandler (keys rewritten)',
    'createbigcannons': 'CreateHandler (keys rewritten; cannons once assembled are contraptions: refused)',
    'sliceanddice': 'CreateHandler (keys rewritten)', 'railways': 'refused (CreateHandler: every block)',
    'mekanism': 'MekanismHandler (bounding main rewritten, multiblock cache saved before the lift)',
    'mekanismgenerators': 'MekanismHandler (multiblocks)', 'evolvedmekanism': 'MekanismHandler (multiblocks; not on the one-world list)',
    'mekanism_turrets': 'MekanismHandler', 'enderio': 'EnderIoHandler (conduits, travel anchors); machines as they are',
    'sophisticatedstorage': 'StorageControllersHandler (controller links)', 'functionalstorage': 'StorageControllersHandler (controller links)',
    'xnet': 'XNetHandler (cable blob); wireless router refused', 'waystones': 'WaystonesHandler (record follows)',
    'thermal_dynamics': 'ThermalHandler (duct grids)', 'compactmachines': 'CompactMachinesHandler (room and tunnels)',
    'travelanchors': 'TravelAnchorsHandler', 'rftoolsutility': 'RfToolsTeleporterHandler (receivers, transmitters); rest as they are',
    'botania': 'BotaniaRelayHandler (piston relay) and PositionLinksHandler (luminizer, flower bindings)',
    'railcraft': 'RailcraftHandler (charge); signals, boxes, switch motors and routers refused',
    'pneumaticcraft': 'PositionLinksHandler (pressure chamber)', 'entangled': 'PositionLinksHandler (binding inside the box)',
    'electrodynamics': 'PositionLinksHandler: quarry rig and compressor sides refused; rest as they are',
    'bsp_teleport': 'refused until the mod declares it (SisterModsHandler)', 'bsp_region_guard': 'refused (SisterModsHandler)',
    'bsp_server_utilities': 'refused (SisterModsHandler)', 'bsp_inventorysync': 'refused (SisterModsHandler)',
    'bsp_mod_fixes': 'refused (SisterModsHandler)',
    # RL-4 meant these never to move; no code refuses them yet (RL-A1 gap G1)
    'wormhole': 'MOVES (RL-4 said refuse: no code does; gap G1)', 'createteleporters': 'MOVES (RL-4 said refuse: no code does; gap G1)',
    'mffs': 'MOVES (RL-4 said refuse: no code does; gap G1)',
    'allthemodium': 'as it is; teleport_pad MOVES (RL-4 said refuse: no code does; gap G1)', 'lootr': 'MOVES (RL-4 said refuse: no code does; gap G1)',
}
SKIP_MODS = {'bsp_core'}  # rows from the source (main note)

# Presence tests that place the class with the real mod (RL-5); none is an exact-copy test yet (RL-A2 onward).
PRESENCE = {
    'refinedstorage': {'ControllerBlockEntity': 'relocation_refined_storage_keeps_its_items_and_comes_back', 'CableBlockEntity': 'same',
                       'StorageBlockEntity': 'same; relocation_refined_storage_stopped_before_its_handler_keeps_its_items_home'},
    'create': {'FluidTankBlockEntity': 'relocation_create_tank_arrives_formed_with_its_fluid', 'CreativeMotorBlockEntity': 'relocation_create_shafts_keep_turning',
               'BracketedKineticBlockEntity': 'relocation_create_shafts_keep_turning', 'TrackBlockEntity': 'relocation_create_refuses_trains (refusal)'},
    'mekanism': {'TileEntityDynamicTank': 'relocation_mekanism_dynamic_tank_arrives_formed_with_its_water', 'TileEntityDynamicValve': 'same',
                 'TileEntityUniversalCable': 'relocation_mekanism_cables_form_their_network',
                 'TileEntityBoundingBlock': 'relocation_mekanism_bounding_blocks_know_their_machine', 'TileEntityDigitalMiner': 'same'},
    'ae2': {'DriveBlockEntity': 'relocation_ae2_drive_keeps_its_items', 'CreativeEnergyCellBlockEntity': 'same'},
    'expatternprovider': {'TileWirelessConnector': 'relocation_extended_ae_wireless_stays_connected'},
    'enderio': {'ConduitBlockEntity': 'relocation_ender_io_conduits_leave_no_ghosts', 'TravelAnchorBlockEntity': 'relocation_ender_io_travel_anchor_keeps_its_name'},
    'functionalstorage': {'DrawerControllerTile': 'relocation_functional_controller_keeps_its_drawer', 'DrawerTile': 'same'},
    'sophisticatedstorage': {'ControllerBlockEntity': 'relocation_sophisticated_controller_keeps_its_storage', 'BarrelBlockEntity': 'same'},
    'xnet': {'TileEntityController': 'relocation_xnet_channel_still_moves_items', 'ConnectorTileEntity': 'same',
             'TileEntityWirelessRouter': 'relocation_xnet_refuses_a_wireless_router (refusal)'},
    'waystones': {'WaystoneBlockEntity': 'relocation_waystone_record_follows'},
    'fluxnetworks': {'TileFluxPlug': 'relocation_flux_plug_and_point_keep_feeding', 'TileFluxPoint': 'same'},
    'industrialforegoing': {'BlackHoleUnitTile': 'relocation_industrial_foregoing_black_hole_keeps_its_items'},
    'powah': {'EnergyCellTile': 'relocation_powah_cables_keep_feeding', 'ForgeCableTile': 'same'},
    'thermal_dynamics': {'EnergyDuctBlockEntity': 'relocation_thermal_ducts_keep_feeding'},
    'compactmachines': {'CompactMachineBlockEntity': 'relocation_compact_machine_keeps_its_room_and_tunnels'},
    'botania': {'ManaSpreaderBlockEntity': 'relocation_botania_bindings_follow', 'EndoflameBlockEntity': 'same', 'LuminizerBlockEntity': 'same'},
    'railcraft': {'BatteryBlockEntity': 'relocation_railcraft_battery_keeps_its_charge', 'BlockSignalBlockEntity': 'relocation_railcraft_refuses_a_signal (refusal)'},
    'rftoolsutility': {'MatterReceiverTileEntity': 'relocation_rftools_receiver_keeps_its_id_name_and_privacy'},
    'travelanchors': {'TileTravelAnchor': 'relocation_travel_anchor_keeps_its_name'},
    'pneumaticcraft': {'PressureChamberValveBlockEntity': 'relocation_pressure_chamber_stays_formed', 'PressureChamberWallBlockEntity': 'same'},
    'entangled': {'EntangledBlockEntity': 'relocation_entangled_block_stays_bound'},
    'electrodynamics': {'TileQuarry': 'relocation_electrodynamics_refuses_a_quarry (refusal)'},
    'bigreactors': {'ReactorCasingEntity': 'relocation_extreme_reactor_stays_assembled', 'ReactorControllerEntity': 'same', 'ReactorControlRodEntity': 'same',
                    'ReactorFuelRodEntity': 'same', 'ReactorPowerTapEntity': 'same'},
    'integrateddynamics': {'BlockEntityMultipartTicking': 'relocation_integrated_dynamics_network_rejoins', 'BlockEntityVariablestore': 'same'},
    'createaddition': {'ModularAccumulatorBlockEntity': 'relocation_modular_accumulator_stays_whole'},
}
# Non-living entities that stand for or hang on a block (they stay behind today: gap G2)
ATTACHED = {'SuperGlueEntity', 'SeatEntity', 'Stool', 'SkullPike', 'HeatFrameEntity', 'CropSupportEntity', 'SpawnerAgitatorEntity',
            'LogisticsActiveProviderEntity', 'LogisticsDefaultStorageEntity', 'LogisticsPassiveProviderEntity', 'LogisticsRequesterEntity',
            'LogisticsStorageEntity', 'TransferGadgetEntity', 'ManaSparkEntity', 'CorporeaSparkEntity', 'EntityBalloon', 'MagicLandmineEntity',
            'AirshipEntity', 'BambooHopperEntity', 'BiplaneEntity', 'CargoAirshipEntity', 'GyrodyneEntity', 'QuadrocopterEntity', 'WarshipEntity',
            'CannonCarriageEntity', 'TotemOfHoldingEntity',
            'ForgePlatformHelper$1'}  # Decorative Blocks' seat is an anonymous class


def parse(data):
    if data[:4] != b'\xca\xfe\xba\xbe':
        return None
    p, n = 10, struct.unpack('>H', data[8:10])[0]
    cp, i = [None] * n, 1
    while i < n:
        t = data[p]
        p += 1
        if t == 1:
            ln = struct.unpack('>H', data[p:p + 2])[0]
            cp[i] = ('u', data[p + 2:p + 2 + ln].decode('utf-8', 'replace'))
            p += 2 + ln
        elif t in (3, 4):
            p += 4
        elif t in (5, 6):
            p += 8
            i += 1
        elif t in (7, 8, 16, 19, 20):
            cp[i] = (t, struct.unpack('>H', data[p:p + 2])[0])
            p += 2
        elif t in (9, 10, 11, 12, 17, 18):
            cp[i] = (t,) + struct.unpack('>HH', data[p:p + 4])
            p += 4
        elif t == 15:
            p += 3
        else:
            return None
        i += 1

    def u(k):
        return cp[k][1] if cp[k] and cp[k][0] == 'u' else None

    def cls(k):
        return u(cp[k][1]) if k and cp[k] else None

    flags, this, sup, ni = struct.unpack('>HHHH', data[p:p + 8])
    p += 8
    ifs = [cls(struct.unpack('>H', data[p + 2 * j:p + 2 * j + 2])[0]) for j in range(ni)]
    p += 2 * ni

    def members(p):
        c = struct.unpack('>H', data[p:p + 2])[0]
        p += 2
        out = []
        for _ in range(c):
            _f, nm, _ds, ac = struct.unpack('>HHHH', data[p:p + 8])
            p += 8
            for _ in range(ac):
                p += 6 + struct.unpack('>I', data[p + 2:p + 6])[0]
            out.append(u(nm))
        return p, out

    p, _fields = members(p)
    p, methods = members(p)
    refs, frefs = set(), set()
    for e in cp:
        if e and e[0] in (9, 10, 11):
            nt = cp[e[2]]
            (frefs if e[0] == 9 else refs).add((cls(e[1]), u(nt[1])))
    return dict(name=cls(this), sup=cls(sup), ifs=ifs, abstract=bool(flags & 0x0600), methods=set(methods), refs=refs, frefs=frefs)


def modids(z):
    try:
        return re.findall(r'^\s*modId\s*=\s*"([^"]+)"', z.read('META-INF/mods.toml').decode('utf-8', 'replace'), re.M)
    except KeyError:
        return []


def walk(z, path, classes):
    ids = modids(z)
    mod = ids[0] if ids else 'lib:' + os.path.basename(path)
    for n in z.namelist():
        if n.endswith('.class'):
            try:
                info = parse(z.read(n))
            except Exception:
                info = None
            if info and info['name'] and info['name'] not in classes:
                info['mod'] = mod
                classes[info['name']] = info
        elif n.startswith('META-INF/jarjar/') and n.endswith('.jar'):
            try:
                walk(zipfile.ZipFile(io.BytesIO(z.read(n))), n, classes)
            except Exception:
                pass


def main(mods_dir, forge_jar, out):
    classes, mc = {}, {}
    for f in sorted(os.listdir(mods_dir)):
        if f.endswith('.jar'):
            walk(zipfile.ZipFile(os.path.join(mods_dir, f)), f, classes)
    z = zipfile.ZipFile(forge_jar)
    for n in z.namelist():
        if n.endswith('.class'):
            info = parse(z.read(n))
            if info and info['name']:
                mc[info['name']] = info
    inner = collections.defaultdict(list)
    for k in classes:
        if '$' in k:
            inner[k.split('$')[0]].append(classes[k])
    memo = {}

    def ancestors(name):
        if name in memo:
            return memo[name]
        out, stack, seen = set(), [name], set()
        while stack:
            x = stack.pop()
            if not x or x in seen:
                continue
            seen.add(x)
            i = classes.get(x) or mc.get(x)
            if i:
                out.add(x)
                stack.append(i['sup'])
                stack.extend(i['ifs'])
        memo[name] = out
        return out

    def flags(c):
        group = [c] + inner.get(c['name'], [])
        refs = set().union(*(g['refs'] for g in group))
        frefs = set().union(*(g['frefs'] for g in group))
        f = []
        if refs & POS or frefs & POS_FIELDS:
            f.append('pos')
        if any(r[1] == 'm_46467_' for r in refs):
            f.append('time')
        if any(r[0] == 'net/minecraftforge/common/capabilities/ForgeCapabilities' for r in frefs):
            f.append('caps')
        for m, label in (('onLoad', 'onLoad'), ('m_7651_', 'setRemoved'), ('onChunkUnloaded', 'unload')):
            if m in c['methods']:
                f.append(label)
        if ('net/minecraft/nbt/CompoundTag', 'm_128362_') in refs:
            f.append('uuid')
        return f

    bes, ents = collections.defaultdict(list), collections.defaultdict(list)
    for n, c in classes.items():
        if c['abstract'] or c['mod'] in SKIP_MODS:
            continue
        a = ancestors(n)
        simple = n.rsplit('/', 1)[-1]
        if BE in a:
            bes[c['mod']].append((simple, flags(c)))
        elif ENTITY in a:
            cat = next((k for k, base in CATS if base in a), 'other')
            ents[c['mod']].append((simple, cat, flags(c)))

    lines = ['---', 'tags: [claude, bsp-core, relocation, audit, coverage]', 'generated: by tools/relocation_coverage.py', '---', '',
             '# Base Relocation - Coverage Appendix (RL-A1)', '',
             'Generated from the pack\'s jars; do not edit by hand (re-run the tool). Main note: [[Base Relocation - Coverage (RL-A1)]].',
             'One row per block entity class and per entity class of every pack mod (BSP-Core from its source, in the main note).',
             '**Exact** says whether an exact-copy test (RL-A2 harness) proves the row: none yet. **Presence** names the RL-5 test that places it.', '']
    total_be = sum(len(v) for v in bes.values())
    total_ent = sum(len(v) for v in ents.values())
    lines.append(f'{total_be} block entity classes and {total_ent} entity classes in {len(set(bes) | set(ents))} mods.')
    lines.append('')
    lines.append('## Block entities')
    for mod in sorted(bes):
        rows = sorted(bes[mod])
        lines.append(f'### {mod} ({len(rows)})')
        lines.append(f'Moves: {HANDLERS.get(mod, "as it is (data copied, onLoad at the landing, setRemoved at the old place)")}')
        lines.append('')
        lines.append('| Class | Flags | Presence test | Exact |')
        lines.append('|---|---|---|---|')
        for simple, f in rows:
            lines.append(f'| {simple} | {" ".join(f) or "-"} | {PRESENCE.get(mod, {}).get(simple, "-")} | no test yet |')
        lines.append('')
    lines.append('## Entities')
    lines.append('Goes = carried by a move (`BlockMover.goes`: living, hanging, minecarts, boats). Stays by rule = projectiles, dropped items, '
                 'experience, falling blocks, primed TNT. **Stays: gap** = an entity that stands for or hangs on a block (gap G2).')
    lines.append('')
    for mod in sorted(ents):
        rows = sorted(ents[mod])
        lines.append(f'### {mod} ({len(rows)})')
        lines.append('| Class | Kind | Flags | Move | Exact |')
        lines.append('|---|---|---|---|---|')
        for simple, cat, f in rows:
            move = 'goes' if cat in GOES else 'move refused while one is within a block (CreateHandler)' if 'Contraption' in simple else 'stays by rule' if cat in STAYS_BY_RULE else 'stays: gap G2' if simple in ATTACHED else 'stays'
            lines.append(f'| {simple} | {cat} | {" ".join(f) or "-"} | {move} | no test yet |')
        lines.append('')
    with open(out, 'w') as fh:
        fh.write('\n'.join(lines) + '\n')
    print(f'{total_be} block entity classes, {total_ent} entity classes, {len(set(bes) | set(ents))} mods -> {out}')


if __name__ == '__main__':
    main(*sys.argv[1:4])
