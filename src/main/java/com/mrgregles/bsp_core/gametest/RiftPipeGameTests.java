package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.riftchest.LocalRiftBackend;
import com.mrgregles.bsp_core.riftchest.RiftChestBlockEntity;
import com.mrgregles.bsp_core.riftchest.RiftStore;
import com.mrgregles.bsp_core.riftchest.RiftStores;
import com.mrgregles.bsp_core.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * The Rift Chest against the pack's real pipes and networks (vault note "Team Ender Chest - Brief", task EC-9). Most tests build the mod's
 * own blocks the way a player places them, set to pull out of the chest through its Item and Fluid Adapter ports, and the same build
 * against a vanilla chest or a Mekanism tank beside it. Once the beside build has moved something (so the mod is running), the chest's
 * store must be whole, nothing of it anywhere else, and no network may list it. Mekanism is loaded in every dev run; the other mods only
 * with {@code -PwithPipes=<the pack's mods folder>}, and without them their tests pass as skipped. BSP-Core never loads these mods' classes:
 * the tests reach them by registry id and reflection. Each test has its own batch.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class RiftPipeGameTests {
    private static final String EMPTY = "empty";
    /** Ticks a test keeps watching after the build beside it moved something. */
    private static final int AFTER = 60;
    private static final int IRON = 64, DIAMONDS = 20, WATER_MB = 8_000;

    // ------------------------------------------------------------------ reflection (the mods are run-time only)

    static final class R {
        private R() {}

        static Class<?> cls(String name) {
            try {
                return Class.forName(name);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("class " + name + " not found", e);
            }
        }

        private static boolean fits(Class<?>[] types, Object[] args) {
            if (types.length != args.length) {
                return false;
            }
            for (int i = 0; i < types.length; i++) {
                Class<?> t = types[i].isPrimitive() ? box(types[i]) : types[i];
                if (args[i] != null && !t.isInstance(args[i])) {
                    return false;
                }
                if (args[i] == null && types[i].isPrimitive()) {
                    return false;
                }
            }
            return true;
        }

        private static Class<?> box(Class<?> p) {
            if (p == int.class) return Integer.class;
            if (p == long.class) return Long.class;
            if (p == boolean.class) return Boolean.class;
            if (p == double.class) return Double.class;
            if (p == float.class) return Float.class;
            if (p == byte.class) return Byte.class;
            if (p == short.class) return Short.class;
            return Character.class;
        }

        /** The first method of that name that takes these arguments, searched through the class, its supers and their interfaces. */
        private static Method find(Class<?> start, String name, Object[] args) {
            Deque<Class<?>> todo = new ArrayDeque<>();
            todo.add(start);
            while (!todo.isEmpty()) {
                Class<?> c = todo.poll();
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getName().equals(name) && fits(m.getParameterTypes(), args)) {
                        m.setAccessible(true);
                        return m;
                    }
                }
                if (c.getSuperclass() != null) {
                    todo.add(c.getSuperclass());
                }
                todo.addAll(List.of(c.getInterfaces()));
            }
            throw new IllegalStateException("no method " + name + " with " + args.length + " arguments on " + start.getName());
        }

        static Object call(Object target, String name, Object... args) {
            try {
                return find(target.getClass(), name, args).invoke(target, args);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(name + " on " + target.getClass().getName() + " failed: " + e.getCause(), e);
            }
        }

        static Object callStatic(Class<?> c, String name, Object... args) {
            try {
                return find(c, name, args).invoke(null, args);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(name + " on " + c.getName() + " failed: " + e.getCause(), e);
            }
        }

        private static Field field(Class<?> start, String name) {
            for (Class<?> c = start; c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException ignored) {
                    // the next super
                }
            }
            throw new IllegalStateException("no field " + name + " on " + start.getName());
        }

        static Object get(Object target, String name) {
            try {
                return field(target.getClass(), name).get(target);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        static Object getStatic(Class<?> c, String name) {
            try {
                return field(c, name).get(null);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        static void set(Object target, String name, Object value) {
            try {
                field(target.getClass(), name).set(target, value);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        static Object enumValue(String cls, String name) {
            return Enum.valueOf((Class) cls(cls), name);
        }
    }

    // ------------------------------------------------------------------ the world

    static boolean loaded(String mod) {
        return ModList.get().isLoaded(mod);
    }

    static Item item(String id) {
        Item i = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        if (i == null || i == Items.AIR) {
            throw new IllegalStateException("no item " + id);
        }
        return i;
    }

    static Block block(String id) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
        if (b == null || b == Blocks.AIR) {
            throw new IllegalStateException("no block " + id);
        }
        return b;
    }

    /** Passes a test whose mods are not loaded, with a line in the log. */
    static boolean skipped(GameTestHelper h, String test, String... mods) {
        for (String m : mods) {
            if (!loaded(m)) {
                BSPCore.LOGGER.info("GameTest {} skipped: {} is not loaded (-PwithPipes)", test, m);
                h.succeed();
                return true;
            }
        }
        return false;
    }

    /**
     * Places {@code stack} at {@code target} as {@code p} would: a click on a face of the first solid neighbour (or {@code against}),
     * with the player standing back and looking at it, through {@link ItemStack#useOn} so the mod's own placement code and Forge's place
     * event both run.
     */
    private static void placeAs(GameTestHelper h, ServerPlayer p, ItemStack stack, BlockPos target, @Nullable BlockPos against) {
        var level = h.getLevel();
        BlockPos on = against;
        if (on == null) {
            for (Direction d : Direction.values()) {
                if (!level.getBlockState(target.relative(d)).isAir()) {
                    on = target.relative(d);
                    break;
                }
            }
        }
        if (on == null) {
            throw new IllegalStateException("nothing to place " + stack + " against at " + target);
        }
        Direction face = null;
        for (Direction d : Direction.values()) {
            if (on.relative(d).equals(target)) {
                face = d;
            }
        }
        if (face == null) {
            throw new IllegalStateException(on + " does not touch " + target);
        }
        Vec3 hitAt = Vec3.atCenterOf(on).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        Vec3 stand = Vec3.atCenterOf(on).add(face.getStepX() * 2.5, face.getStepY() * 2.5 - 1.2, face.getStepZ() * 2.5);
        p.setPos(stand.x, stand.y, stand.z);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, hitAt);
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(hitAt, face, on, false)));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    static void placeAs(GameTestHelper h, ServerPlayer p, String itemId, BlockPos target, @Nullable BlockPos against) {
        placeAs(h, p, new ItemStack(item(itemId)), target, against);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState with(BlockState s, String property, String value) {
        Property prop = s.getBlock().getStateDefinition().getProperty(property);
        if (prop == null) {
            throw new IllegalStateException(s + " has no property " + property);
        }
        java.util.Optional<?> v = prop.getValue(value);
        if (v.isEmpty()) {
            throw new IllegalStateException(property + " has no value " + value);
        }
        return s.setValue(prop, (Comparable) v.get());
    }

    private static BlockPos chestWith(GameTestHelper h, BlockPos abs, Item item, int count) {
        h.getLevel().setBlockAndUpdate(abs, Blocks.CHEST.defaultBlockState());
        ((Container) h.getLevel().getBlockEntity(abs)).setItem(0, new ItemStack(item, count));
        return abs;
    }

    private static int countIn(GameTestHelper h, BlockPos abs, Item item) {
        BlockEntity be = h.getLevel().getBlockEntity(abs);
        if (be instanceof Container c) {
            return c.countItem(item);
        }
        IItemHandler ih = be == null ? null : be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        int n = 0;
        for (int i = 0; ih != null && i < ih.getSlots(); i++) {
            n += ih.getStackInSlot(i).is(item) ? ih.getStackInSlot(i).getCount() : 0;
        }
        return n;
    }

    private static int totalIn(GameTestHelper h, BlockPos abs) {
        Container c = (Container) h.getLevel().getBlockEntity(abs);
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            n += c.getItem(i).getCount();
        }
        return n;
    }

    /** A Mekanism Basic Fluid Tank (loaded in every dev run) holding {@code mB} of water; the fluid source and sink of every build. */
    private static BlockPos tankWith(GameTestHelper h, BlockPos abs, int mB) {
        h.getLevel().setBlockAndUpdate(abs, block("mekanism:basic_fluid_tank").defaultBlockState());
        if (mB > 0) {
            IFluidHandler f = h.getLevel().getBlockEntity(abs).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP)
                    .orElseThrow(() -> new IllegalStateException("the tank takes no fluid"));
            f.fill(new FluidStack(Fluids.WATER, mB), IFluidHandler.FluidAction.EXECUTE);
        }
        return abs;
    }

    private static int waterIn(GameTestHelper h, BlockPos abs) {
        IFluidHandler f = h.getLevel().getBlockEntity(abs).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElse(null);
        int n = 0;
        for (int i = 0; f != null && i < f.getTanks(); i++) {
            n += f.getFluidInTank(i).getFluid().isSame(Fluids.WATER) ? f.getFluidInTank(i).getAmount() : 0;
        }
        return n;
    }

    // ------------------------------------------------------------------ the chest

    /** A team, its Rift Chest with Tank Upgrade I and ports, its store open here with 64 iron, 20 diamonds and 8 buckets of water. */
    private record Rig(ServerPlayer lead, MinecraftServer server, UUID team, BlockPos pos, RiftChestBlockEntity chest) {
        RiftStore store() {
            return RiftStores.live(team);
        }
    }

    private static Rig rig(GameTestHelper h, BlockPos rel, List<Direction> itemPorts, List<Direction> fluidPorts) {
        ServerPlayer lead = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        MinecraftServer server = lead.server;
        RiftStores.useBackend(LocalRiftBackend.inMemory());
        try {
            h.assertTrue(Teams.create(lead, RiftChestGameTests.name("Pipes"), ChatFormatting.AQUA).ok(), "the team is made");
            UUID team = Teams.teamOf(server, lead.getUUID()).id;
            BlockPos pos = h.absolutePos(rel);
            h.getLevel().setBlockAndUpdate(pos, ModBlocks.RIFT_CHEST.get().defaultBlockState());
            lead.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5);
            ModBlocks.RIFT_CHEST.get().setPlacedBy(h.getLevel(), pos, h.getLevel().getBlockState(pos), lead, ItemStack.EMPTY);
            RiftChestGameTests.use(lead, pos, ModItems.RIFT_TANK_UPGRADES, 1);
            for (Direction d : itemPorts) {
                RiftChestGameTests.fit(lead, pos, d, ModItems.RIFT_ITEM_ADAPTER.get());
            }
            for (Direction d : fluidPorts) {
                RiftChestGameTests.fit(lead, pos, d, ModItems.RIFT_FLUID_ADAPTER.get());
            }
            RiftChestGameTests.open(server, lead);
            h.assertTrue(RiftStores.offer(server, team, new ItemStack(Items.IRON_INGOT, IRON), false).isEmpty()
                    && RiftStores.offer(server, team, new ItemStack(Items.DIAMOND, DIAMONDS), false).isEmpty(), "the store takes the iron and diamonds");
            h.assertTrue(RiftStores.offerFluid(server, team, new FluidStack(Fluids.WATER, WATER_MB), false) == WATER_MB, "the store's tank takes the water");
            return new Rig(lead, server, team, pos, (RiftChestBlockEntity) h.getLevel().getBlockEntity(pos));
        } catch (RuntimeException e) {
            RiftChestGameTests.disbandIfIn(lead);
            RiftStores.forgetAllForTest();
            RiftStores.useBackend(null);
            throw e;
        }
    }

    private static void finish(Rig r) {
        RiftStores.viewerLeft(r.server, r.team, r.lead.getUUID());
        RiftChestGameTests.disbandIfIn(r.lead);
        RiftStores.forgetAllForTest();
        RiftStores.useBackend(null);
    }

    /** The store as it was given: all the iron, diamonds and water, and no TAKE line in its log. */
    private static void storeWhole(GameTestHelper h, Rig r, String by) {
        RiftStore s = r.store();
        h.assertTrue(s != null, "the store is still open here");
        int iron = RiftChestGameTests.count(s, Items.IRON_INGOT), diamonds = RiftChestGameTests.count(s, Items.DIAMOND);
        h.assertTrue(iron == IRON && diamonds == DIAMONDS, by + " took items out of the Rift Chest: iron " + iron + "/" + IRON + ", diamonds " + diamonds + "/" + DIAMONDS);
        int water = s.tanks.get(0).getFluid().getFluid().isSame(Fluids.WATER) ? s.tanks.get(0).getFluidAmount() : 0;
        h.assertTrue(water >= WATER_MB, by + " took water out of the Rift Chest: " + water + "/" + WATER_MB + " mB");
        h.assertTrue(s.log.stream().noneMatch(l -> l.kind() == RiftStore.Kind.TAKE), by + ": the log shows a take");
    }

    /** No loose iron or diamonds within the test's own structure, 24 by 10 by 24 (a funnel or a chute drops what it takes). */
    private static void nothingLoose(GameTestHelper h, String by) {
        BlockPos a = h.absolutePos(BlockPos.ZERO), b = h.absolutePos(new BlockPos(24, 10, 24));
        AABB box = new AABB(a, b);
        List<ItemEntity> loose = h.getLevel().getEntitiesOfClass(ItemEntity.class, box,
                e -> e.getItem().is(Items.IRON_INGOT) || e.getItem().is(Items.DIAMOND));
        h.assertTrue(loose.isEmpty(), by + " dropped the store's items: " + loose.size());
    }

    /**
     * Waits until {@code beside} is true (the build beside moved something, so the mod runs), then {@link #AFTER} ticks more, then runs
     * {@code check} and passes. The chest is let go of either way.
     */
    private static void watch(GameTestHelper h, Rig r, int ticks, BooleanSupplier beside, String besideWhat, Runnable check) {
        watch(h, r, ticks, beside, besideWhat, () -> "", check);
    }

    private static void watch(GameTestHelper h, Rig r, int ticks, BooleanSupplier beside, String besideWhat, java.util.function.Supplier<String> state, Runnable check) {
        ready(h, r, ticks, beside, () -> h.runAfterDelay(AFTER, () -> {
            try {
                check.run();
            } finally {
                finish(r);
            }
            h.succeed();
        }), () -> {
            String why;
            try {
                why = state.get();
            } catch (RuntimeException e) {
                why = "(" + e + ")";
            }
            h.fail("the build beside never worked (" + besideWhat + "), so this test proves nothing" + (why.isEmpty() ? "" : ": " + why));
        });
    }

    /**
     * Polls {@code ok} for up to {@code ticks}, then runs {@code then}; on a timeout lets go of the chest and runs {@code timedOut}. An error
     * thrown by {@code ok} lets go of the chest before it fails the test.
     */
    private static void ready(GameTestHelper h, Rig r, int ticks, BooleanSupplier ok, Runnable then, Runnable timedOut) {
        BooleanSupplier guarded = () -> {
            try {
                return ok.getAsBoolean();
            } catch (RuntimeException e) {
                finish(r);
                throw e;
            }
        };
        RiftChestGameTests.poll(h, ticks, guarded, then, () -> {
            finish(r);
            timedOut.run();
        });
    }

    /** Runs the build steps; on an error the chest is let go first. */
    private static void build(Rig r, Runnable steps) {
        try {
            steps.run();
        } catch (RuntimeException e) {
            finish(r);
            throw e;
        }
    }

    // ------------------------------------------------------------------ Entangled (the tag works without the mod)

    @GameTest(template = EMPTY, batch = "rift_pipes_tag")
    public void rift_chest_is_not_an_entangled_target(GameTestHelper h) {
        TagKey<Block> invalid = TagKey.create(net.minecraft.core.registries.Registries.BLOCK, new ResourceLocation("entangled", "invalid_targets"));
        h.assertTrue(ModBlocks.RIFT_CHEST.get().defaultBlockState().is(invalid), "the Rift Chest is in entangled:invalid_targets");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_entangled", timeoutTicks = 200)
    public void rift_entangled_block_cannot_reach_the_chest(GameTestHelper h) {
        if (skipped(h, "rift_entangled_block_cannot_reach_the_chest", "entangled")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(Direction.EAST, Direction.WEST), List.of(Direction.SOUTH));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 3, 12)), toRift = h.absolutePos(new BlockPos(8, 3, 4)), toChest = h.absolutePos(new BlockPos(8, 3, 12));
        build(r, () -> {
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            h.getLevel().setBlockAndUpdate(toRift, block("entangled:block").defaultBlockState());
            h.getLevel().setBlockAndUpdate(toChest, block("entangled:block").defaultBlockState());
            R.call(h.getLevel().getBlockEntity(toRift), "bind", r.pos, h.getLevel().dimension().location());
            R.call(h.getLevel().getBlockEntity(toChest), "bind", chestA, h.getLevel().dimension().location());
        });
        watch(h, r, 100, () -> {
            BlockEntity e = h.getLevel().getBlockEntity(toChest);
            IItemHandler ih = e.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElse(null);
            return (Boolean) R.call(e, "isBoundAndValid") && ih != null && ih.getStackInSlot(0).is(Items.COBBLESTONE);
        }, "an Entangled Block bound to a chest shows the chest", () -> {
            BlockEntity e = h.getLevel().getBlockEntity(toRift);
            h.assertFalse((Boolean) R.call(e, "isBoundAndValid"), "an Entangled Block bound to the Rift Chest is not valid");
            for (Direction d : Direction.values()) {
                h.assertFalse(e.getCapability(ForgeCapabilities.ITEM_HANDLER, d).isPresent(), "Entangled offers no item handler on " + d);
                h.assertFalse(e.getCapability(ForgeCapabilities.FLUID_HANDLER, d).isPresent(), "Entangled offers no fluid handler on " + d);
            }
            h.assertFalse(e.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent(), "Entangled offers no item handler without a side");
            storeWhole(h, r, "Entangled");
        });
    }

    // ------------------------------------------------------------------ Mekanism (every dev run)

    private static void mekPull(GameTestHelper h, BlockPos transmitter, Direction from) {
        Object tr = R.call(h.getLevel().getBlockEntity(transmitter), "getTransmitter");
        R.call(tr, "setConnectionTypeRaw", from, R.enumValue("mekanism.common.lib.transmitter.ConnectionType", "PULL"));
        R.call(tr, "refreshConnections");
    }

    private static int mekTransit(GameTestHelper h, BlockPos transporter) {
        Object tr = R.call(h.getLevel().getBlockEntity(transporter), "getTransmitter");
        return ((Collection<?>) R.call(tr, "getTransit")).size();
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_mek", timeoutTicks = 400)
    public void rift_mekanism_transporters_put_in_and_pull_nothing_out(GameTestHelper h) {
        if (skipped(h, "rift_mekanism_transporters_put_in_and_pull_nothing_out", "mekanism")) {
            return;
        }
        String transporter = "mekanism:basic_logistical_transporter";
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(Direction.EAST, Direction.SOUTH), List.of());
        BlockPos pull = h.absolutePos(new BlockPos(3, 3, 4)), sink = h.absolutePos(new BlockPos(4, 3, 4));
        BlockPos push = h.absolutePos(new BlockPos(2, 3, 5)), source = h.absolutePos(new BlockPos(2, 3, 6));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 3, 12)), besidePipe = h.absolutePos(new BlockPos(3, 3, 12)), chestB = h.absolutePos(new BlockPos(4, 3, 12));
        build(r, () -> {
            h.getLevel().setBlockAndUpdate(sink, Blocks.CHEST.defaultBlockState());
            chestWith(h, source, Items.DIRT, 16);
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            h.getLevel().setBlockAndUpdate(chestB, Blocks.CHEST.defaultBlockState());
            placeAs(h, r.lead, transporter, pull, sink);
            placeAs(h, r.lead, transporter, push, source);
            placeAs(h, r.lead, transporter, besidePipe, chestB);
            mekPull(h, pull, Direction.WEST);         // out of the Rift Chest's Item Adapter
            mekPull(h, push, Direction.SOUTH);        // out of the dirt chest, into the Rift Chest
            mekPull(h, besidePipe, Direction.WEST);   // out of the cobblestone chest
        });
        watch(h, r, 300, () -> countIn(h, chestB, Items.COBBLESTONE) > 0 && RiftChestGameTests.count(r.store(), Items.DIRT) > 0,
                "a transporter pulls from a chest, and one puts dirt into the Rift Chest", () -> {
                    storeWhole(h, r, "A Mekanism transporter set to pull");
                    h.assertTrue(totalIn(h, sink) == 0 && mekTransit(h, pull) == 0, "nothing reached the chest behind the pulling transporter");
                    h.assertTrue(r.store().log.stream().anyMatch(l -> l.kind() == RiftStore.Kind.PIPE && l.item().is(Items.DIRT)), "the dirt has a pipe line in the log");
                });
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_mek_fluid", timeoutTicks = 400)
    public void rift_mekanism_pipes_fill_and_drain_nothing(GameTestHelper h) {
        if (skipped(h, "rift_mekanism_pipes_fill_and_drain_nothing", "mekanism")) {
            return;
        }
        String pipe = "mekanism:basic_mechanical_pipe";
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(), List.of(Direction.EAST, Direction.SOUTH));
        BlockPos pull = h.absolutePos(new BlockPos(3, 3, 4)), sink = h.absolutePos(new BlockPos(4, 3, 4));
        BlockPos push = h.absolutePos(new BlockPos(2, 3, 5)), source = h.absolutePos(new BlockPos(2, 3, 6));
        BlockPos tankA = h.absolutePos(new BlockPos(2, 3, 12)), besidePipe = h.absolutePos(new BlockPos(3, 3, 12)), tankB = h.absolutePos(new BlockPos(4, 3, 12));
        build(r, () -> {
            tankWith(h, sink, 0);
            tankWith(h, source, 4_000);
            tankWith(h, tankA, 8_000);
            tankWith(h, tankB, 0);
            placeAs(h, r.lead, pipe, pull, sink);
            placeAs(h, r.lead, pipe, push, source);
            placeAs(h, r.lead, pipe, besidePipe, tankB);
            mekPull(h, pull, Direction.WEST);
            mekPull(h, push, Direction.SOUTH);
            mekPull(h, besidePipe, Direction.WEST);
        });
        watch(h, r, 300, () -> waterIn(h, tankB) > 0 && r.store().tanks.get(0).getFluidAmount() > WATER_MB,
                "a pipe drains a tank, and one fills the Rift Chest", () -> {
                    storeWhole(h, r, "A Mekanism pipe set to pull");
                    int pushed = 4_000 - waterIn(h, source), in = r.store().tanks.get(0).getFluidAmount();
                    h.assertTrue(in == WATER_MB + pushed, "the store holds its water and exactly what was pushed in: " + in + " mB, " + pushed + " pushed");
                    h.assertTrue(waterIn(h, sink) == 0, "no water reached the tank behind the pulling pipe");
                });
    }

    // ------------------------------------------------------------------ Create

    @GameTest(template = EMPTY, batch = "rift_pipes_create", timeoutTicks = 400)
    public void rift_create_funnels_chutes_and_contraptions_take_nothing(GameTestHelper h) {
        if (skipped(h, "rift_create_funnels_chutes_and_contraptions_take_nothing", "create")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 4, 4), List.of(Direction.EAST, Direction.DOWN), List.of(Direction.WEST));
        BlockPos funnel = h.absolutePos(new BlockPos(3, 4, 4)), chute = h.absolutePos(new BlockPos(2, 3, 4));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 4, 12)), besideFunnel = h.absolutePos(new BlockPos(3, 4, 12));
        BlockPos chestE = h.absolutePos(new BlockPos(8, 4, 12)), besideChute = h.absolutePos(new BlockPos(8, 3, 12));
        build(r, () -> {
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            chestWith(h, chestE, Items.COBBLESTONE, 16);
            for (BlockPos[] fc : new BlockPos[][] {{funnel, r.pos}, {besideFunnel, chestA}}) {
                placeAs(h, r.lead, "create:andesite_funnel", fc[0], fc[1]);
                BlockState s = h.getLevel().getBlockState(fc[0]);
                h.assertTrue(s.is(block("create:andesite_funnel")), "the funnel is placed: " + s);
                h.getLevel().setBlockAndUpdate(fc[0], with(with(s, "facing", "east"), "extracting", "true"));
            }
            placeAs(h, r.lead, "create:chute", chute, r.pos);
            placeAs(h, r.lead, "create:chute", besideChute, chestE);
        });
        watch(h, r, 300, () -> countIn(h, chestA, Items.COBBLESTONE) < 16 && countIn(h, chestE, Items.COBBLESTONE) < 16,
                "a funnel and a chute take from a chest", () -> {
                    storeWhole(h, r, "A Create funnel or chute");
                    nothingLoose(h, "A Create funnel or chute");
                    ItemStack held = (ItemStack) R.call(h.getLevel().getBlockEntity(chute), "getItem");
                    h.assertTrue(held.isEmpty(), "the chute under the Rift Chest holds nothing: " + held);
                    // a contraption carrying the chest mounts no item storage of it: Create's fallback asks for a handler with no side.
                    // (Create has no fallback for fluids: only blocks it knows carry a tank.)
                    Object type = R.call(R.getStatic(R.cls("com.simibubi.create.api.contraption.storage.item.MountedItemStorageType"), "REGISTRY"),
                            "get", ModBlocks.RIFT_CHEST.get());
                    h.assertTrue(type != null, "Create offers its fallback storage type for the Rift Chest");
                    Object mounted = R.call(type, "mount", h.getLevel(), h.getLevel().getBlockState(r.pos), r.pos, r.chest);
                    h.assertTrue(mounted == null, "a contraption mounts no storage of the Rift Chest: " + mounted);
                });
    }

    // ------------------------------------------------------------------ Refined Storage

    private static void rsFacing(GameTestHelper h, BlockPos at, Direction toward) {
        BlockState s = h.getLevel().getBlockState(at);
        BlockState want = with(s, "direction", toward.getSerializedName());
        if (want != s) {
            h.getLevel().setBlockAndUpdate(at, want);
            R.call(R.call(h.getLevel().getBlockEntity(at), "getNode"), "onDirectionChanged", toward);
        }
    }

    @Nullable
    static Object rsNetwork(GameTestHelper h, BlockPos controller) {
        Object manager = R.call(R.callStatic(R.cls("com.refinedmods.refinedstorage.apiimpl.API"), "instance"), "getNetworkManager", h.getLevel());
        return R.call(manager, "getNetwork", controller);
    }

    static List<Object> rsList(Object network, String cache) {
        Collection<?> entries = (Collection<?>) R.call(R.call(R.call(network, cache), "getList"), "getStacks");
        List<Object> out = new ArrayList<>();
        for (Object e : entries) {
            out.add(R.call(e, "getStack"));
        }
        return out;
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_rs", timeoutTicks = 400)
    public void rift_refined_storage_external_storage_sees_and_takes_nothing(GameTestHelper h) {
        if (skipped(h, "rift_refined_storage_external_storage_sees_and_takes_nothing", "refinedstorage")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(Direction.EAST), List.of(Direction.SOUTH));
        BlockPos ext = h.absolutePos(new BlockPos(3, 3, 4)), extF = h.absolutePos(new BlockPos(2, 3, 5)), link = h.absolutePos(new BlockPos(3, 3, 5));
        BlockPos cable = h.absolutePos(new BlockPos(4, 3, 4)), controller = h.absolutePos(new BlockPos(5, 3, 4));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 3, 12)), tankA = h.absolutePos(new BlockPos(2, 3, 13));
        BlockPos extA = h.absolutePos(new BlockPos(3, 3, 12)), extTA = h.absolutePos(new BlockPos(3, 3, 13));
        BlockPos cableA = h.absolutePos(new BlockPos(4, 3, 12)), controllerA = h.absolutePos(new BlockPos(5, 3, 12));
        build(r, () -> {
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            tankWith(h, tankA, 8_000);
            // the controllers first, then cables and external storages each placed against what they face
            h.getLevel().setBlockAndUpdate(controller, block("refinedstorage:creative_controller").defaultBlockState());
            h.getLevel().setBlockAndUpdate(controllerA, block("refinedstorage:creative_controller").defaultBlockState());
            placeAs(h, r.lead, "refinedstorage:cable", cable, controller);
            placeAs(h, r.lead, "refinedstorage:cable", cableA, controllerA);
            placeAs(h, r.lead, "refinedstorage:external_storage", ext, r.pos);
            placeAs(h, r.lead, "refinedstorage:cable", link, ext);
            placeAs(h, r.lead, "refinedstorage:external_storage", extF, r.pos);
            placeAs(h, r.lead, "refinedstorage:external_storage", extA, chestA);
            placeAs(h, r.lead, "refinedstorage:external_storage", extTA, tankA);
            rsFacing(h, ext, Direction.WEST);
            rsFacing(h, extF, Direction.NORTH);
            rsFacing(h, extA, Direction.WEST);
            rsFacing(h, extTA, Direction.WEST);
            R.call(R.call(h.getLevel().getBlockEntity(extF), "getNode"), "setType", 1);  // fluids
            R.call(R.call(h.getLevel().getBlockEntity(extTA), "getNode"), "setType", 1);
        });
        watch(h, r, 300, () -> {
            Object net = rsNetwork(h, controllerA);
            return net != null && rsList(net, "getItemStorageCache").stream().anyMatch(s -> ((ItemStack) s).is(Items.COBBLESTONE))
                    && rsList(net, "getFluidStorageCache").stream().anyMatch(s -> ((FluidStack) s).getFluid().isSame(Fluids.WATER));
        }, "external storage lists a chest's cobblestone and a tank's water", () -> {
            Object net = rsNetwork(h, controller);
            h.assertTrue(net != null && (Boolean) R.call(net, "canRun"), "the Rift Chest's network runs");
            List<Object> items = rsList(net, "getItemStorageCache"), fluids = rsList(net, "getFluidStorageCache");
            h.assertTrue(items.isEmpty() && fluids.isEmpty(), "Refined Storage lists nothing of the Rift Chest: " + items + " " + fluids);
            Object perform = R.enumValue("com.refinedmods.refinedstorage.api.util.Action", "PERFORM");
            ItemStack got = (ItemStack) R.call(net, "extractItem", new ItemStack(Items.IRON_INGOT), 64, perform);
            FluidStack gotF = (FluidStack) R.call(net, "extractFluid", new FluidStack(Fluids.WATER, 1000), 1000, perform);
            h.assertTrue(got.isEmpty() && gotF.isEmpty(), "Refined Storage takes nothing out: " + got + " " + gotF.getAmount());
            storeWhole(h, r, "Refined Storage external storage");
        });
    }

    // ------------------------------------------------------------------ Applied Energistics 2

    private static Object ae2Inventory(GameTestHelper h, BlockPos busHost, Direction side) {
        Object part = R.call(h.getLevel().getBlockEntity(busHost), "getPart", side);
        if (part == null) {
            throw new IllegalStateException("no storage bus on " + side + " of " + busHost);
        }
        Object grid = R.call(R.call(part, "getMainNode"), "getGrid");
        return grid == null ? null : R.call(R.call(grid, "getStorageService"), "getInventory");
    }

    private static long ae2Amount(Object inventory, Object key) {
        return (Long) R.call(R.call(inventory, "getAvailableStacks"), "get", key);
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_ae2", timeoutTicks = 400)
    public void rift_ae2_storage_bus_sees_and_takes_nothing(GameTestHelper h) {
        if (skipped(h, "rift_ae2_storage_bus_sees_and_takes_nothing", "ae2")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(Direction.EAST), List.of(Direction.SOUTH));
        BlockPos bus = h.absolutePos(new BlockPos(3, 3, 4)), busF = h.absolutePos(new BlockPos(2, 3, 5)), link = h.absolutePos(new BlockPos(3, 3, 5));
        BlockPos cell = h.absolutePos(new BlockPos(4, 3, 5));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 3, 12)), tankA = h.absolutePos(new BlockPos(2, 3, 13));
        BlockPos busA = h.absolutePos(new BlockPos(3, 3, 12)), busTA = h.absolutePos(new BlockPos(3, 3, 13)), cellA = h.absolutePos(new BlockPos(4, 3, 13));
        Object[] keys = new Object[2];
        build(r, () -> {
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            tankWith(h, tankA, 8_000);
            h.getLevel().setBlockAndUpdate(cell, block("ae2:creative_energy_cell").defaultBlockState());
            h.getLevel().setBlockAndUpdate(cellA, block("ae2:creative_energy_cell").defaultBlockState());
            String cable = "ae2:fluix_glass_cable", storageBus = "ae2:storage_bus";
            placeAs(h, r.lead, cable, bus, r.pos);
            placeAs(h, r.lead, cable, busF, r.pos);
            placeAs(h, r.lead, cable, link, cell);
            placeAs(h, r.lead, storageBus, bus, r.pos);    // the part goes on the cable's side that faces the chest
            placeAs(h, r.lead, storageBus, busF, r.pos);
            placeAs(h, r.lead, cable, busA, chestA);
            placeAs(h, r.lead, cable, busTA, cellA);
            placeAs(h, r.lead, storageBus, busA, chestA);
            placeAs(h, r.lead, storageBus, busTA, tankA);
            keys[0] = R.callStatic(R.cls("appeng.api.stacks.AEItemKey"), "of", Items.COBBLESTONE);
            keys[1] = R.callStatic(R.cls("appeng.api.stacks.AEFluidKey"), "of", Fluids.WATER);
        });
        Object cobble = keys[0], water = keys[1];
        watch(h, r, 300, () -> {
            Object inv = ae2Inventory(h, busA, Direction.WEST);
            return inv != null && ae2Amount(inv, cobble) > 0 && ae2Amount(inv, water) > 0;
        }, "a storage bus lists a chest's cobblestone and a tank's water", () -> {
            Object inv = ae2Inventory(h, bus, Direction.WEST);
            h.assertTrue(inv != null && inv == ae2Inventory(h, busF, Direction.NORTH), "both buses on the Rift Chest are on one powered grid");
            Object stacks = R.call(inv, "getAvailableStacks");
            h.assertTrue((Boolean) R.call(stacks, "isEmpty"), "AE2 lists nothing of the Rift Chest: " + stacks);
            Object modulate = R.enumValue("appeng.api.config.Actionable", "MODULATE");
            Object source = R.callStatic(R.cls("appeng.api.networking.security.IActionSource"), "empty");
            Object iron = R.callStatic(R.cls("appeng.api.stacks.AEItemKey"), "of", Items.IRON_INGOT);
            long gotI = (Long) R.call(inv, "extract", iron, 64L, modulate, source), gotW = (Long) R.call(inv, "extract", water, 1000L, modulate, source);
            h.assertTrue(gotI == 0 && gotW == 0, "AE2 takes nothing out: " + gotI + " iron, " + gotW + " water");
            storeWhole(h, r, "An AE2 storage bus");
        });
    }

    // ------------------------------------------------------------------ XNet

    /** An item connector on {@code channel} 0 of the controller for the block at {@code block} seen from its connector {@code side} away. */
    static void xnetConnector(BlockEntity controller, BlockPos block, Direction towardConnector, boolean extract) {
        Object sided;
        try {
            Constructor<?> c = R.cls("mcjty.rftoolsbase.api.xnet.keys.SidedPos").getDeclaredConstructor(BlockPos.class, Direction.class);
            sided = c.newInstance(block, towardConnector);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        java.util.Map<?, ?> made = (java.util.Map<?, ?>) R.call(((Object[]) R.call(controller, "getChannels"))[0], "getConnectors");
        java.util.Set<Object> before = new java.util.HashSet<>(made.keySet());
        R.call(controller, "createConnector", 0, sided); // gives the connector back up to XNet 6.1.9, nothing in 6.1.11
        Object info = made.entrySet().stream().filter(e -> !before.contains(e.getKey())).findFirst()
                .orElseThrow(() -> new IllegalStateException("XNet made no connector for " + block.toShortString())).getValue();
        Object settings = R.call(info, "getConnectorSettings");
        R.set(settings, "itemMode", R.enumValue("mcjty.xnet.apiimpl.enums.InsExtMode", extract ? "EXT" : "INS"));
    }

    private static BlockEntity xnetController(GameTestHelper h, BlockPos at, Rig r, BlockPos against) {
        placeAs(h, r.lead, "xnet:controller", at, against);
        BlockEntity c = h.getLevel().getBlockEntity(at);
        c.getCapability(ForgeCapabilities.ENERGY, null).ifPresent(e -> e.receiveEnergy(Integer.MAX_VALUE, false));
        R.call(c, "createChannel", 0, "xnet.item");
        return c;
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_xnet", timeoutTicks = 400)
    public void rift_xnet_extract_channel_gets_nothing(GameTestHelper h) {
        if (skipped(h, "rift_xnet_extract_channel_gets_nothing", "xnet")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(Direction.EAST), List.of());
        BlockPos connector = h.absolutePos(new BlockPos(3, 3, 4)), sink = h.absolutePos(new BlockPos(3, 3, 5)), controller = h.absolutePos(new BlockPos(4, 3, 4));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 3, 12)), connectorA = h.absolutePos(new BlockPos(3, 3, 12)), chestB = h.absolutePos(new BlockPos(3, 3, 13));
        BlockPos controllerA = h.absolutePos(new BlockPos(4, 3, 12));
        build(r, () -> {
            h.getLevel().setBlockAndUpdate(sink, Blocks.CHEST.defaultBlockState());
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            h.getLevel().setBlockAndUpdate(chestB, Blocks.CHEST.defaultBlockState());
            placeAs(h, r.lead, "xnet:connector_red", connector, r.pos);
            placeAs(h, r.lead, "xnet:connector_red", connectorA, chestA);
            BlockEntity c = xnetController(h, controller, r, connector), cA = xnetController(h, controllerA, r, connectorA);
            xnetConnector(c, r.pos, Direction.EAST, true);
            xnetConnector(c, sink, Direction.NORTH, false);
            xnetConnector(cA, chestA, Direction.EAST, true);
            xnetConnector(cA, chestB, Direction.NORTH, false);
            R.call(c, "markAsDirty");
            R.call(cA, "markAsDirty");
        });
        watch(h, r, 300, () -> countIn(h, chestB, Items.COBBLESTONE) > 0, "an extract channel moves a chest's cobblestone", () -> {
            storeWhole(h, r, "An XNet extract channel");
            h.assertTrue(totalIn(h, sink) == 0, "nothing reached the chest on the insert side");
        });
    }

    // ------------------------------------------------------------------ Thermal Dynamics (fluid ducts; it has no item ducts)

    /** Puts a servo on the duct's side, as a player would (true once one is there); polled, so a Thermal version that refuses it for a few ticks still works. */
    private static boolean servo(GameTestHelper h, Rig r, BlockPos duct, Direction side) {
        BlockEntity be = h.getLevel().getBlockEntity(duct);
        Object fitted = be == null ? null : R.call(be, "getAttachment", side);
        if (fitted != null && fitted.getClass().getSimpleName().contains("Servo")) {
            return true;
        }
        ItemStack servo = new ItemStack(item("thermal:servo_attachment"));
        String type = (String) R.call(servo.getItem(), "getAttachmentType", servo);
        return be != null && (Boolean) R.call(be, "attemptAttachmentInstall", side, r.lead, type);
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_thermal", timeoutTicks = 500)
    public void rift_thermal_servo_drains_nothing(GameTestHelper h) {
        if (skipped(h, "rift_thermal_servo_drains_nothing", "thermal_dynamics")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(), List.of(Direction.EAST));
        BlockPos duct = h.absolutePos(new BlockPos(3, 3, 4)), sink = h.absolutePos(new BlockPos(4, 3, 4));
        BlockPos tankA = h.absolutePos(new BlockPos(2, 3, 12)), ductA = h.absolutePos(new BlockPos(3, 3, 12)), tankB = h.absolutePos(new BlockPos(4, 3, 12));
        build(r, () -> {
            tankWith(h, sink, 0);
            tankWith(h, tankA, 8_000);
            tankWith(h, tankB, 0);
            placeAs(h, r.lead, "thermal:fluid_duct", duct, sink);
            placeAs(h, r.lead, "thermal:fluid_duct", ductA, tankB);
        });
        // the servos go on as soon as the ducts take them (at once in Thermal Dynamics 11.0.1)
        ready(h, r, 100, () -> servo(h, r, duct, Direction.WEST) & servo(h, r, ductA, Direction.WEST), () -> {
            watch(h, r, 300, () -> waterIn(h, tankB) > 0, "a servo drains a tank", () -> {
                storeWhole(h, r, "A Thermal servo");
                h.assertTrue(waterIn(h, sink) == 0, "no water reached the tank behind the servo");
            });
        }, () -> h.fail("a servo never went on a duct's west side"));
    }

    // ------------------------------------------------------------------ Ender IO

    /** Sets the conduit's connection on {@code side} to extract only or insert only, always active, as the conduit screen does. */
    private static void eioSide(GameTestHelper h, BlockPos conduit, Direction side, boolean extract) {
        BlockEntity be = h.getLevel().getBlockEntity(conduit);
        Object bundle = R.call(be, "getBundle");
        List<?> types = (List<?>) R.call(bundle, "getTypes");
        h.assertTrue(types.size() == 1, "one conduit type at " + conduit + ": " + types);
        Object type = types.get(0);
        Object state = R.call(bundle, "getConnectionState", side, type);
        Class<?> dyn = R.cls("com.enderio.conduits.common.conduit.connection.DynamicConnectionState");
        h.assertTrue(dyn.isInstance(state), "the conduit joins the block on its " + side + " side: " + state);
        try {
            Constructor<?> make = dyn.getDeclaredConstructors()[0];
            Object fresh = make.newInstance(!extract, R.call(state, "insertChannel"), extract, R.call(state, "extractChannel"),
                    R.enumValue("com.enderio.api.misc.RedstoneControl", "ALWAYS_ACTIVE"), R.call(state, "redstoneChannel"),
                    R.call(state, "filterInsert"), R.call(state, "filterExtract"), R.call(state, "upgradeExtract"));
            R.call(be, "handleConnectionStateUpdate", side, type, fresh);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** True once the conduit at {@code conduit} has joined the block on its {@code side} (a connection the screen could set). */
    private static boolean eioJoined(GameTestHelper h, BlockPos conduit, Direction side) {
        BlockEntity be = h.getLevel().getBlockEntity(conduit);
        if (be == null) {
            return false;
        }
        Object bundle = R.call(be, "getBundle");
        List<?> types = (List<?>) R.call(bundle, "getTypes");
        return types.size() == 1 && R.cls("com.enderio.conduits.common.conduit.connection.DynamicConnectionState")
                .isInstance(R.call(bundle, "getConnectionState", side, types.get(0)));
    }

    private static String eioState(GameTestHelper h, BlockPos conduit) {
        BlockEntity be = h.getLevel().getBlockEntity(conduit);
        if (be == null) {
            return "no conduit at " + conduit + " (" + h.getLevel().getBlockState(conduit) + ")";
        }
        Object bundle = R.call(be, "getBundle");
        StringBuilder b = new StringBuilder("conduit " + R.call(bundle, "getTypes"));
        for (Object type : (List<?>) R.call(bundle, "getTypes")) {
            for (Direction d : Direction.values()) {
                b.append(' ').append(d).append('=').append(R.call(bundle, "getConnectionState", d, type));
            }
        }
        return b.toString();
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_enderio", timeoutTicks = 500)
    public void rift_ender_io_conduits_extract_nothing(GameTestHelper h) {
        if (skipped(h, "rift_ender_io_conduits_extract_nothing", "enderio")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(Direction.EAST), List.of(Direction.SOUTH));
        BlockPos itemC = h.absolutePos(new BlockPos(3, 3, 4)), sink = h.absolutePos(new BlockPos(4, 3, 4));
        BlockPos fluidC = h.absolutePos(new BlockPos(2, 3, 5)), tankSink = h.absolutePos(new BlockPos(2, 3, 6));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 3, 12)), itemA = h.absolutePos(new BlockPos(3, 3, 12)), chestB = h.absolutePos(new BlockPos(4, 3, 12));
        BlockPos tankA = h.absolutePos(new BlockPos(6, 3, 12)), fluidA = h.absolutePos(new BlockPos(7, 3, 12)), tankB = h.absolutePos(new BlockPos(8, 3, 12));
        build(r, () -> {
            h.getLevel().setBlockAndUpdate(sink, Blocks.CHEST.defaultBlockState());
            tankWith(h, tankSink, 0);
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            h.getLevel().setBlockAndUpdate(chestB, Blocks.CHEST.defaultBlockState());
            tankWith(h, tankA, 8_000);
            tankWith(h, tankB, 0);
            placeAs(h, r.lead, "enderio:item_conduit", itemC, sink);
            placeAs(h, r.lead, "enderio:fluid_conduit", fluidC, tankSink);
            placeAs(h, r.lead, "enderio:item_conduit", itemA, chestB);
            placeAs(h, r.lead, "enderio:fluid_conduit", fluidA, tankB);
        });
        ready(h, r, 100, () -> eioJoined(h, itemC, Direction.WEST) && eioJoined(h, itemC, Direction.EAST) && eioJoined(h, fluidC, Direction.NORTH)
                && eioJoined(h, fluidC, Direction.SOUTH) && eioJoined(h, itemA, Direction.WEST) && eioJoined(h, itemA, Direction.EAST)
                && eioJoined(h, fluidA, Direction.WEST) && eioJoined(h, fluidA, Direction.EAST), () -> {
            build(r, () -> {
                // the conduit's own default on a side is extract, held off by redstone: each side set as a player would
                eioSide(h, itemC, Direction.WEST, true);
                eioSide(h, itemC, Direction.EAST, false);
                eioSide(h, fluidC, Direction.NORTH, true);
                eioSide(h, fluidC, Direction.SOUTH, false);
                eioSide(h, itemA, Direction.WEST, true);
                eioSide(h, itemA, Direction.EAST, false);
                eioSide(h, fluidA, Direction.WEST, true);
                eioSide(h, fluidA, Direction.EAST, false);
            });
            watch(h, r, 300, () -> countIn(h, chestB, Items.COBBLESTONE) > 0 && waterIn(h, tankB) > 0, "conduits pull from a chest and a tank",
                    () -> "cobblestone in B " + countIn(h, chestB, Items.COBBLESTONE) + ", water in B " + waterIn(h, tankB) + "; " + eioState(h, itemA) + "; " + eioState(h, fluidA), () -> {
                storeWhole(h, r, "An Ender IO conduit set to extract");
                h.assertTrue(totalIn(h, sink) == 0 && waterIn(h, tankSink) == 0, "nothing reached the chest and tank behind the conduits");
            });
        }, () -> h.fail("the conduits never joined the blocks beside them: " + eioState(h, itemC) + "; " + eioState(h, fluidC) + "; " + eioState(h, itemA) + "; " + eioState(h, fluidA)));
    }

    // ------------------------------------------------------------------ Integrated Tunnels (through Common Capabilities' storage view)

    /** What Integrated Tunnels' parts see of a block side: Common Capabilities' ingredient storage over its item or fluid handler. */
    private static Object storageView(String component, Object capability, BlockEntity be, Direction side) {
        Object comp = R.getStatic(R.cls("org.cyclops.commoncapabilities.api.ingredient.IngredientComponent"), component);
        Object wrapper = R.call(comp, "getStorageWrapperHandler", capability);
        return R.call(wrapper, "getComponentStorage", be, side);
    }

    private static List<Object> viewList(Object storage) {
        List<Object> out = new ArrayList<>();
        for (Iterator<?> it = (Iterator<?>) R.call(storage, "iterator"); it.hasNext(); ) {
            Object o = it.next();
            if (!(o instanceof ItemStack s && s.isEmpty()) && !(o instanceof FluidStack f && f.isEmpty())) {
                out.add(o);
            }
        }
        return out;
    }

    @GameTest(template = EMPTY, batch = "rift_pipes_tunnels", timeoutTicks = 200)
    public void rift_integrated_tunnels_storage_view_is_empty(GameTestHelper h) {
        if (skipped(h, "rift_integrated_tunnels_storage_view_is_empty", "integratedtunnels", "commoncapabilities")) {
            return;
        }
        Rig r = rig(h, new BlockPos(2, 3, 4), List.of(Direction.EAST), List.of(Direction.SOUTH));
        BlockPos chestA = h.absolutePos(new BlockPos(2, 3, 12)), tankA = h.absolutePos(new BlockPos(4, 3, 12));
        build(r, () -> {
            chestWith(h, chestA, Items.COBBLESTONE, 16);
            tankWith(h, tankA, 8_000);
        });
        watch(h, r, 50, () -> {
            Object items = storageView("ITEMSTACK", ForgeCapabilities.ITEM_HANDLER, h.getLevel().getBlockEntity(chestA), Direction.EAST);
            Object fluids = storageView("FLUIDSTACK", ForgeCapabilities.FLUID_HANDLER, h.getLevel().getBlockEntity(tankA), Direction.UP);
            return viewList(items).stream().anyMatch(o -> ((ItemStack) o).is(Items.COBBLESTONE))
                    && viewList(fluids).stream().anyMatch(o -> ((FluidStack) o).getFluid().isSame(Fluids.WATER));
        }, "the view lists a chest's cobblestone and a tank's water", () -> {
            Object items = storageView("ITEMSTACK", ForgeCapabilities.ITEM_HANDLER, r.chest, Direction.EAST);
            Object fluids = storageView("FLUIDSTACK", ForgeCapabilities.FLUID_HANDLER, r.chest, Direction.SOUTH);
            h.assertTrue(viewList(items).isEmpty() && viewList(fluids).isEmpty(), "the view lists nothing of the Rift Chest");
            ItemStack got = (ItemStack) R.call(items, "extract", 64L, false);
            FluidStack gotF = (FluidStack) R.call(fluids, "extract", 1000L, false);
            h.assertTrue(got.isEmpty() && gotF.isEmpty(), "the view takes nothing out: " + got + " " + gotF.getAmount());
            storeWhole(h, r, "Integrated Tunnels' storage view");
        });
    }
}
