package com.mrgregles.bsp_core.shop;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A Stall Display: shows one shop's wares floating above it, one after another, or one item an
 * admin pinned. An admin picks the shop (and the style) from the display's own screen. The server
 * picks the item every few seconds from the lots on show in the shop and its sections, in the
 * order a player browsing meets them ({@link Shops#reachable}, skipping sold-out ones), and sends
 * it to clients; while the shop is closed by its own hours, missing or empty nothing floats and the
 * block shows its neglected look. Admins set the interval, the pin, the size and the hover height
 * from the screen; the style's own item point and scale are the defaults.
 */
public class StallDisplayBlockEntity extends BlockEntity {
    public String shopId = "";
    /** What floats now (client and server), and the shop's name. */
    public ItemStack shown = ItemStack.EMPTY;
    public String shopName = "";
    /** Admin settings: seconds between items (0 = config), the pinned item's index in its shop (-1 = all in turn), size and height in percent (0 = the style's own), the style. */
    public int intervalSec, pinned = -1, scalePct, heightPct, skinIndex = StallSkin.VANILLA.ordinal();
    /** The shop or section holding the pinned item: empty for the linked shop itself (as every pin saved before sections counted). */
    public String pinShop = "";
    /** The pinned item's place in the screen's pin list (-1 none), kept by the server at each refresh: what the screen marks. */
    public int pinSlot = -1;
    private int tick, cursor;
    /** Picks the floating item (and the pin's place in the list) on the first tick after loading, not one interval later. */
    private boolean fresh = true;

    public StallDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STALL_DISPLAY.get(), pos, state);
    }

    public static int defaultIntervalSec() {
        return Math.max(1, BSPConfig.getOr(BSPConfig.DISPLAY_SECONDS, 4));
    }

    public StallSkin skin() {
        return StallSkin.values()[Math.floorMod(skinIndex, StallSkin.values().length)];
    }

    /** The style's own size and height for the floating item, in percent; a setting of 0 means these. */
    public int defaultScalePct() {
        return Math.round(skin().displayScale * 100);
    }

    public int defaultHeightPct() {
        return Math.round(skin().displayItem[1] / 16f * 100);
    }

    public float scale() {
        return (scalePct == 0 ? defaultScalePct() : scalePct) / 100f;
    }

    public float height() {
        return (heightPct == 0 ? defaultHeightPct() : heightPct) / 100f;
    }

    public boolean linked() {
        return !shopId.isEmpty();
    }

    /** Links the display to a shop by id; false if no such shop exists. */
    public boolean linkShop(String id) {
        if (!(level instanceof ServerLevel sl) || Shops.ledger(sl.getServer()).shop(id) == null) {
            return false;
        }
        shopId = id;
        clearPin();
        cursor = 0;
        setChanged();
        refreshNow();
        return true;
    }

    public void unlink() {
        shopId = "";
        clearPin();
        refreshNow();
    }

    public void setSkin(StallSkin skin) {
        skinIndex = skin.ordinal();
        refreshNow();
    }

    /** The shop it shows; null when none is set or it no longer exists. */
    @Nullable
    public Shop shop(ServerLevel level) {
        return shopId.isEmpty() ? null : Shops.ledger(level.getServer()).shop(shopId);
    }

    /** The shop if it is open now by its own hours; null otherwise. */
    @Nullable
    public Shop shopIfOpen(ServerLevel level) {
        Shop shop = shop(level);
        return shop != null && !Shops.off(level.getServer(), shop) && shop.hours.isOpen(level) ? shop : null;
    }

    private void clearPin() {
        pinShop = "";
        pinned = -1;
        pinSlot = -1;
    }

    /** The shop or section the pin points into; null when it is gone. */
    @Nullable
    private Shop pinnedShop(MinecraftServer server, Shop shop) {
        return pinShop.isEmpty() || pinShop.equals(shop.id) ? shop : Shops.ledger(server).shop(pinShop);
    }

    /**
     * What should float now: the pinned item if it still exists (in a section: one still reached from
     * the shop), otherwise the next item card on show in the shop or its sections with stock left, in
     * turn; empty when there is nothing.
     */
    public ItemStack choose(ServerLevel level, Shop shop) {
        MinecraftServer server = level.getServer();
        long now = Shops.now();
        List<Shops.Card> cards = Shops.reachable(server, shop, now);
        if (pinned >= 0) {
            Shop in = pinnedShop(server, shop);
            ShopItem it = in == null ? null : in.item(pinned);
            if (it != null && it.section.isEmpty() && !it.stack.isEmpty() && !Shops.hiddenFromSome(server, in, pinned)
                    && (in == shop || cards.contains(new Shops.Card(in, pinned)))) {
                return it.stack.copy();
            }
        }
        for (int tries = 0; tries < cards.size(); tries++) {
            Shops.Card c = cards.get(Math.floorMod(cursor++, cards.size()));
            if (Shops.live(server, c.shop(), c.index(), now)) {
                return c.shop().item(c.index()).stack.copy();
            }
        }
        return ItemStack.EMPTY;
    }

    /** Pins one card of the shop or its sections (as the screen listed it); null unpins. Its place in the list is set at the next refresh. */
    public void pin(@Nullable Shops.Card card) {
        if (card == null) {
            clearPin();
            return;
        }
        pinShop = card.shop().id.equals(shopId) ? "" : card.shop().id;
        pinned = card.index();
        pinSlot = -1;
    }

    /** The pinned item's place in the pin list now (-1 when nothing is pinned or it is no longer there). */
    private int pinSlotNow(MinecraftServer server, @Nullable Shop shop) {
        Shop in = shop == null || pinned < 0 ? null : pinnedShop(server, shop);
        return in == null ? -1 : Shops.reachable(server, shop, Shops.now()).indexOf(new Shops.Card(in, pinned));
    }

    public static void serverTick(ServerLevel level, BlockPos pos, BlockState state, StallDisplayBlockEntity be) {
        int every = 20 * (be.intervalSec > 0 ? be.intervalSec : defaultIntervalSec());
        if (++be.tick % every != 0 && !be.fresh) {
            return;
        }
        be.fresh = false;
        be.refresh(level);
    }

    /** Re-picks the floating item now (after a settings change). */
    public void refreshNow() {
        if (level instanceof ServerLevel sl) {
            tick = 0;
            fresh = false;
            refresh(sl);
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    private void refresh(ServerLevel level) {
        Shop shop = shopIfOpen(level);
        if (shop == null) {
            show(ItemStack.EMPTY, "");
        } else {
            show(choose(level, shop), shop.name);
        }
        int slot = pinSlotNow(level.getServer(), shop(level));
        if (slot != pinSlot) { // sections edited: the screen marks the pin where it now is
            pinSlot = slot;
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
        // the block state carries the style and the neglected look (while nothing floats) for the model
        boolean broken = shown.isEmpty();
        BlockState st = level.getBlockState(worldPosition);
        if (st.hasProperty(StallDisplayBlock.SKIN) && (st.getValue(StallDisplayBlock.SKIN) != skin() || st.getValue(StallDisplayBlock.BROKEN) != broken)) {
            level.setBlock(worldPosition, st.setValue(StallDisplayBlock.SKIN, skin()).setValue(StallDisplayBlock.BROKEN, broken), 3);
        }
    }

    private void show(ItemStack stack, String name) {
        if (ItemStack.matches(shown, stack) && shopName.equals(name)) {
            return;
        }
        shown = stack;
        shopName = name;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("ShopId", shopId);
        tag.put("Shown", shown.save(new CompoundTag()));
        tag.putString("ShopName", shopName);
        tag.putInt("Interval", intervalSec);
        tag.putInt("Pinned", pinSlot); // the place in the pin list: what a client's screen marks (1.17.x clients read this key too)
        tag.putInt("PinIndex", pinned);
        tag.putString("PinShop", pinShop);
        tag.putInt("Scale", scalePct);
        tag.putInt("Height", heightPct);
        tag.putInt("Skin", skinIndex);
    }

    @Override
    public void load(CompoundTag tag) {
        AABB boxBefore = getRenderBoundingBox();
        super.load(tag);
        shopId = tag.getString("ShopId");
        shown = ItemStack.of(tag.getCompound("Shown"));
        shopName = tag.getString("ShopName");
        intervalSec = tag.getInt("Interval");
        if (tag.contains("PinIndex")) {
            pinned = tag.getInt("PinIndex");
            pinSlot = tag.contains("Pinned") ? tag.getInt("Pinned") : -1;
        } else { // saved before sections counted (or sent by such a server): "Pinned" is the card's index in the linked shop, which was also its place in the list
            pinned = tag.contains("Pinned") ? tag.getInt("Pinned") : -1;
            pinSlot = pinned;
        }
        pinShop = tag.getString("PinShop");
        scalePct = tag.getInt("Scale");
        heightPct = tag.getInt("Height");
        skinIndex = tag.contains("Skin") ? tag.getInt("Skin") : StallSkin.VANILLA.ordinal();
        if (level != null && level.isClientSide && !getRenderBoundingBox().equals(boxBefore)) {
            // a higher or bigger item may now reach into the next chunk section
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.mrgregles.bsp_core.client.RenderLists.recheck(worldPosition));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        // the item turns about its own middle, height() up, and is at most scale() from it any way
        double r = scale(), y = worldPosition.getY() + height();
        return new AABB(worldPosition.getX() + 0.5 - r, y - r, worldPosition.getZ() + 0.5 - r, worldPosition.getX() + 0.5 + r, y + r, worldPosition.getZ() + 0.5 + r);
    }

    // ------------------------------------------------------------------ the venue register (SU-BC9)

    private boolean unloading;

    @Override
    public void onLoad() {
        super.onLoad();
        VenueRegister.later(level, this::noteVenue); // learned as its chunk loads, once the chunk is in place
    }

    @Override
    public void setChanged() {
        super.setChanged();
        noteVenue();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unloading = true;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        VenueRegister.removed(this, unloading);
    }

    private void noteVenue() {
        if (level instanceof net.minecraft.server.level.ServerLevel sl && !isRemoved() && sl.isLoaded(worldPosition) && sl.getBlockEntity(worldPosition) == this) {
            VenueRegister.note(sl, new VenueRegister.Venue("display", VenueRegister.dim(sl), worldPosition, shopId, null, VenueRegister.pinItem(sl.getServer(), shopId, pinShop, pinned)));
        }
    }
}
