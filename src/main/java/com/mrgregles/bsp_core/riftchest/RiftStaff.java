package com.mrgregles.bsp_core.riftchest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.registry.ModItems;
import com.mrgregles.bsp_core.storage.NetworkStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Staff changes to a team's Rift Chest store (task EC-11, owner's answers 78-84), for {@code api/BspRiftChest}. Each runs through
 * {@link RiftStores#staffEdit}: refused while anyone has the store open, or when the store changed since the caller read its stamp;
 * otherwise made under a short hold and written before it is answered. Each change writes an amber STAFF line in the store's log (who,
 * what, how many) and a line in BSP-Core's log. Server thread only; no permission is checked here.
 */
public final class RiftStaff {
    private RiftStaff() {}

    /** A staff member's name as the log keeps it. */
    private static String who(String by) {
        String b = by == null || by.isBlank() ? "Staff" : by.strip();
        return b.length() > 64 ? b.substring(0, 64) : b;
    }

    private static void log(RiftStore store, String by, ItemStack item, int count, boolean put) {
        if (count > 0 && !item.isEmpty()) {
            store.addLog(new RiftStore.LogLine(System.currentTimeMillis(), who(by), item.copyWithCount(1), count,
                    put ? RiftStore.Kind.STAFF_PUT : RiftStore.Kind.STAFF_TAKE));
        }
    }

    /** {@code done}, and BSP-Core's log line once the change is written (never for a change that did not land). */
    private static Consumer<RiftStores.StaffAnswer> logged(String[] line, Consumer<RiftStores.StaffAnswer> done) {
        return a -> {
            if (a.ok() && line[0] != null) {
                BSPCore.LOGGER.info(line[0]);
            }
            done.accept(a);
        };
    }

    private static String id(Item item) {
        return String.valueOf(ForgeRegistries.ITEMS.getKey(item));
    }

    /**
     * Puts {@code items} into the store (82): every one or none. Refused: {@code refused_item} (row: the first item a player could not
     * put in either, 80), {@code no_room} (fit: how many items would have gone in).
     */
    public static void put(MinecraftServer server, UUID team, long stamp, List<ItemStack> given, String by, Consumer<RiftStores.StaffAnswer> done) {
        List<ItemStack> items = given.stream().map(ItemStack::copy).toList(); // checked and put in as they were given
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty() && !RiftRules.allowed(items.get(i))) {
                done.accept(RiftStores.StaffAnswer.no("refused_item").row(i).stamp(stamp));
                return;
            }
        }
        String[] line = {null};
        RiftStores.staffEdit(server, team, stamp, store -> {
            RiftStore trial = store.copy();
            int fit = 0;
            boolean all = true;
            for (ItemStack s : items) {
                if (!s.isEmpty()) {
                    ItemStack left = trial.insert(s.copy(), false);
                    fit += s.getCount() - left.getCount();
                    all &= left.isEmpty();
                }
            }
            if (!all) {
                return RiftStores.StaffAnswer.no("no_room").fit(fit);
            }
            StringBuilder what = new StringBuilder();
            for (ItemStack s : items) {
                if (!s.isEmpty()) {
                    ItemStack left = store.insert(s.copy(), false);
                    if (!left.isEmpty()) { // the trial said it fits: never seen, but nothing is dropped unsaid
                        BSPCore.LOGGER.error("Rift Chest: staff put into team {}'s store left {} {} over", team, left.getCount(), id(left.getItem()));
                    }
                    log(store, by, s, s.getCount(), true);
                    what.append(what.length() == 0 ? "" : ", ").append(s.getCount()).append(' ').append(id(s.getItem()));
                }
            }
            line[0] = "Rift Chest: staff " + who(by) + " put " + what + " into team " + team + "'s store";
            return RiftStores.StaffAnswer.done("put");
        }, logged(line, done));
    }

    /**
     * Takes {@code count} (all, when 0 or less) out of {@code slot} (81): to {@code toPlayer}'s items owed (delivered at their next
     * login on any server; {@code taken}) once the store is written, or deleted when {@code toPlayer} is null ({@code deleted}).
     * Refused: {@code bad_slot}, {@code empty_slot}.
     */
    public static void take(MinecraftServer server, UUID team, long stamp, int slot, int count, @Nullable UUID toPlayer, String by,
                            Consumer<RiftStores.StaffAnswer> done) {
        ItemStack[] out = {ItemStack.EMPTY};
        String[] line = {null};
        RiftStores.staffEdit(server, team, stamp, store -> {
            if (slot < 0 || slot >= store.slots()) {
                return RiftStores.StaffAnswer.no("bad_slot").row(slot);
            }
            ItemStack in = store.items.get(slot);
            if (in.isEmpty()) {
                return RiftStores.StaffAnswer.no("empty_slot").row(slot);
            }
            int n = count <= 0 ? in.getCount() : Math.min(count, in.getCount());
            out[0] = in.copyWithCount(n);
            in.shrink(n);
            if (in.isEmpty()) {
                store.items.set(slot, ItemStack.EMPTY);
            }
            log(store, by, out[0], n, false);
            line[0] = "Rift Chest: staff " + who(by) + " took " + n + " " + id(out[0].getItem()) + " out of team " + team + "'s store"
                    + (toPlayer == null ? " and deleted it" : " for player " + toPlayer);
            return RiftStores.StaffAnswer.done(toPlayer == null ? "deleted" : "taken").row(slot);
        }, toPlayer == null ? null : () -> new RiftStores.StaffOwed(toPlayer, List.of(out[0])), logged(line, done)); // owed in the store's own write
    }

    private static ItemStack bucketOf(Fluid fluid) {
        Item bucket = fluid.getBucket();
        return new ItemStack(bucket == null || bucket == Items.AIR ? Items.BUCKET : bucket);
    }

    /**
     * Sets tank {@code tank} (from 0) to {@code mB} of {@code fluid}, or empties it when {@code fluid} is null or {@code mB} is 0 or less
     * ({@code tank_set}). Wave Plasma is never set by hand ({@code plasma}); a tank holding plasma can be emptied. Refused: {@code no_tank},
     * {@code plasma}, {@code too_much} (over the tank's size), {@code locked} (LOCK keeps another fluid).
     */
    public static void setTank(MinecraftServer server, UUID team, long stamp, int tank, @Nullable Fluid fluid, int mB, String by,
                               Consumer<RiftStores.StaffAnswer> done) {
        // a flowing fluid is kept as its source, as pipes put it in; an empty fluid empties the tank
        Fluid f = fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY ? null
                : fluid instanceof net.minecraft.world.level.material.FlowingFluid flowing ? flowing.getSource() : fluid;
        String[] line = {null};
        RiftStores.staffEdit(server, team, stamp, store -> {
            if (tank < 0 || tank >= store.tanks.size()) {
                return RiftStores.StaffAnswer.no("no_tank").row(tank);
            }
            RiftTank t = store.tanks.get(tank);
            FluidStack old = t.getFluid().copy();
            boolean empty = f == null || mB <= 0;
            if (!empty) {
                if (RiftTank.isPlasma(new FluidStack(f, 1)) || t.holdsPlasma()) {
                    return RiftStores.StaffAnswer.no("plasma").row(tank);
                }
                if (mB > t.getCapacity()) {
                    return RiftStores.StaffAnswer.no("too_much").row(tank);
                }
                if (t.lockedFluid() != null && !t.lockedFluid().isSame(f)) {
                    return RiftStores.StaffAnswer.no("locked").row(tank);
                }
            }
            if (t.holdsPlasma()) {
                t.takePlasma(t.getFluidAmount());
            }
            t.setFluid(empty ? FluidStack.EMPTY : new FluidStack(f, mB));
            FluidStack now = t.getFluid();
            if (!old.isEmpty() && (now.isEmpty() || !now.isFluidEqual(old))) {
                log(store, by, bucketOf(old.getFluid()), Math.max(1, old.getAmount() / 1000), false);
            }
            if (!now.isEmpty()) {
                int before = !old.isEmpty() && now.isFluidEqual(old) ? old.getAmount() : 0;
                int diff = now.getAmount() - before;
                log(store, by, bucketOf(now.getFluid()), Math.max(1, Math.abs(diff) / 1000), diff >= 0);
            }
            line[0] = "Rift Chest: staff " + who(by) + " set team " + team + "'s tank " + (tank + 1) + " from " + old.getAmount() + " mB "
                    + (old.isEmpty() ? "-" : ForgeRegistries.FLUIDS.getKey(old.getFluid())) + " to " + now.getAmount() + " mB " + (now.isEmpty() ? "-" : ForgeRegistries.FLUIDS.getKey(now.getFluid()));
            return RiftStores.StaffAnswer.done("tank_set").row(tank);
        }, logged(line, done));
    }

    /**
     * Sets the store's Slot, Tank and Capacity Upgrade tiers (0 to 3 each; {@code upgrades_set}). Refused: {@code bad_tier} (out of
     * range, or a Capacity Upgrade with no tank), {@code items_in_rows} (row: the first filled slot a lower Slot tier would cut off),
     * {@code tank_not_empty} (row: a tank a lower Tank tier would remove), {@code tank_too_full} (row: a tank holding more than a lower
     * Capacity tier allows). Upgrades taken away are not given back.
     */
    public static void setUpgrades(MinecraftServer server, UUID team, long stamp, int slotTier, int tankTier, int capTier, String by,
                                   Consumer<RiftStores.StaffAnswer> done) {
        if (slotTier < 0 || slotTier > RiftStore.MAX_SLOT_TIER || tankTier < 0 || tankTier > RiftStore.MAX_TANK_TIER
                || capTier < 0 || capTier > RiftStore.MAX_CAP_TIER || capTier > 0 && tankTier == 0) {
            done.accept(RiftStores.StaffAnswer.no("bad_tier").stamp(stamp));
            return;
        }
        String[] line = {null};
        RiftStores.staffEdit(server, team, stamp, store -> {
            int keep = RiftStore.BASE_SLOTS + RiftStore.ROW * slotTier;
            for (int i = keep; i < store.slots(); i++) {
                if (!store.items.get(i).isEmpty()) {
                    return RiftStores.StaffAnswer.no("items_in_rows").row(i);
                }
            }
            for (int i = tankTier; i < store.tanks.size(); i++) {
                if (!store.tanks.get(i).getFluid().isEmpty()) {
                    return RiftStores.StaffAnswer.no("tank_not_empty").row(i);
                }
            }
            int cap = RiftStore.BASE_TANK_MB << capTier;
            for (int i = 0; i < Math.min(tankTier, store.tanks.size()); i++) {
                if (store.tanks.get(i).getFluidAmount() > cap) {
                    return RiftStores.StaffAnswer.no("tank_too_full").row(i);
                }
            }
            logTier(store, by, ModItems.RIFT_SLOT_UPGRADES, store.slotTier, slotTier);
            logTier(store, by, ModItems.RIFT_TANK_UPGRADES, store.tankTier, tankTier);
            logTier(store, by, ModItems.RIFT_CAPACITY_UPGRADES, store.capTier, capTier);
            line[0] = "Rift Chest: staff " + who(by) + " set team " + team + "'s upgrades from slots " + store.slotTier + " tanks " + store.tankTier
                    + " capacity " + store.capTier + " to " + slotTier + " " + tankTier + " " + capTier;
            store.slotTier = slotTier;
            while (store.tanks.size() > tankTier) {
                store.tanks.remove(store.tanks.size() - 1);
            }
            store.tankTier = tankTier;
            store.capTier = capTier;
            store.fitTanks();
            return RiftStores.StaffAnswer.done("upgrades_set");
        }, logged(line, done));
    }

    /** One STAFF line for a changed upgrade line: the highest tier's item, as many as the tiers moved. */
    private static void logTier(RiftStore store, String by, List<net.minecraftforge.registries.RegistryObject<Item>> line, int from, int to) {
        if (from != to) {
            log(store, by, new ItemStack(line.get(Math.max(from, to) - 1).get()), Math.abs(to - from), to > from);
        }
    }
}
