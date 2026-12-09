package com.mrgregles.bsp_core.client;

import com.mrgregles.bsp_core.kit.Kit;
import com.mrgregles.bsp_core.kit.KitCondition;
import com.mrgregles.bsp_core.kit.Kits;
import com.mrgregles.bsp_core.network.KitAdminPacket;
import com.mrgregles.bsp_core.network.KitEditPacket;
import com.mrgregles.bsp_core.network.RaidAdminPacket;
import com.mrgregles.bsp_core.network.RaidEditPacket;
import com.mrgregles.bsp_core.raid.RaidKit;
import com.mrgregles.bsp_core.raid.RaidPack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * The admin panel's KITS tab: the kit list beside the chosen kit's summary, and the editor that
 * EDIT or NEW KIT turns the panel into (the kit's slots, the item browser with a search line and mod
 * chips, the settings rows, SAVE / TEST ON ME / DELETE / CLOSE). Drawn by {@link AdminScreen}, which
 * hands it the panel's corner, its clicks, wheel and keys. Everything the tab shows comes from the
 * server's {@link KitAdminPacket}; every change goes back as a {@link KitEditPacket}.
 */
public final class KitAdminTab {
    /** What the tab needs from the screen that hosts it. */
    interface Host {
        Font font();

        void addWidget(EditBox box);

        void send(KitEditPacket packet);

        void sendRaid(RaidEditPacket packet);

        boolean canEdit();
    }

    static final int W = 344;
    /** The "Needs" lines under Ranks: one per {@link KitCondition}, a tick box and its sentence; the first takes the place of a settings row. */
    private static final int NEED_Y = 267, NEED_H = 11;

    /** How much taller the editor is for its Needs lines than before them: a settings row for the first, a line for each more. */
    private static int needsExtra() {
        return 15 + (KitCondition.values().length - 1) * NEED_H;
    }

    /** The editor panel's height. */
    static int editHeight() {
        return 310 + needsExtra();
    }

    private static int editKeyY() {
        return EDIT_KEY_Y + needsExtra();
    }
    private static final int BG = 0xF010151C, SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, VIO = 0xFFB58CFF, TQ = 0xFF19D3B0, BAD = 0xFFD63B2F, GOLD = 0xFFFFD23A,
            MUTED = 0x9AA3B5, TEXT = 0xE6EAF2, HOVER = 0xFF2A2140, OK = 0x58F29A;
    private static final int LIST_X = 10, LIST_Y = 26, LIST_W = 112, ROW_H = 16, ROWS = 9, DX = 130, KEY_Y = 182, KEY_H = 18;
    /** The left list sits under the KITS / RAID KITS / PACKS chips (owner's pick 1A). */
    private static final int L_Y = 39, L_ROWS = 8, CHIP_Y = 25;
    /** The raid kit editor: the kit editor with only a raid kit's rows (name, icon, description, price and currency, on/off). */
    private static final int RAID_EDIT_H = 242, RAID_KEY_Y = 216;
    private static final int SLOT_X = 8, SLOT_Y = 30, BROWSE_X = 180, BROWSE_Y = 56, BROWSE_COLS = 8, BROWSE_ROWS = 4, SET_Y = 146, EDIT_KEY_Y = 284;
    private static final long CONFIRM_MS = 3000, NOTE_MS = 4000;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private enum Adding { NONE, SERVER, GRANT_SERVER, RANK }

    private final Host host;
    private final List<Hit> hits = new ArrayList<>();

    // what the server sent
    private final List<Kit> kits = new ArrayList<>();
    private List<String> servers = List.of(), ranks = List.of();
    private boolean ladder;
    private List<KitAdminPacket.Online> online = List.of();
    private String note = "";
    private long noteUntil;
    /** The draft a SAVE was sent from, until the server answers (a few seconds at most), and a TEST to send once it saved. */
    @Nullable
    private Kit pendingSave;
    private long pendingSince;
    @Nullable
    private String testAfterSave;
    /** True when the last change sent was the list's DELETE, so a stale answer gets the list's note (a SAVE's is the editor's). */
    private boolean askedFromList;

    // the list
    @Nullable
    private String selected;
    private int listScroll;
    private boolean giving;
    private String confirm = "";
    private long confirmUntil;

    // the editor
    private boolean editing, isNew, pickingIcon;
    @Nullable
    private Kit draft;
    private int cdUnit = 1;
    private Adding adding = Adding.NONE;
    private String query = "\u0000", namespace = "";
    private List<Item> found = List.of();
    private List<String> namespaces = List.of();
    private int browseScroll, nsPage;
    @Nullable
    private Item hovered;
    private EditBox search, nameBox, descBox, priceBox, cdBox, addBox;
    private int left, top;

    // raid kits and extraction packs (owner's pick 1A): chips over the list, the lists the server sent, the pack edited in place
    private enum Mode { KITS, RAID, PACKS }

    private Mode mode = Mode.KITS;
    private final List<RaidKit> raidKits = new ArrayList<>();
    private final List<RaidPack> raidPacks = new ArrayList<>();
    private final java.util.Map<String, Integer> raidWaiting = new java.util.HashMap<>();
    @Nullable
    private String selectedRaid, selectedPack;
    private int raidScroll, packScroll;
    /** The kit editor is open on a raid kit (only a raid kit's rows); {@link #raidCoins} is its currency. */
    private boolean raidEditing, raidCoins;
    /** The pack the PACKS list edits in place (a copy), and whether it is a new one. */
    @Nullable
    private RaidPack packDraft;
    private boolean packIsNew;
    private EditBox packNameBox, packPriceBox;
    /** Whether the host shows this tab now. */
    private boolean shown;
    /** What the last raid change sent was about ("kit" or "pack"), so its answer is applied to the right list. */
    private String raidAsked = "";

    KitAdminTab(Host host) {
        this.host = host;
    }

    boolean editing() {
        return editing;
    }

    // ------------------------------------------------------------------ data

    void take(KitAdminPacket msg) {
        kits.clear();
        for (CompoundTag t : msg.kits()) {
            Kit k = Kit.load(t);
            k.missing = t.getInt("Missing");
            kits.add(k);
        }
        servers = msg.servers();
        ranks = msg.ranks();
        ladder = msg.ladder();
        online = msg.online();
        if (!msg.note().isEmpty()) {
            Kit sent = pendingSave;
            String test = testAfterSave;
            pendingSave = null;
            testAfterSave = null;
            note = msg.note();
            noteUntil = System.currentTimeMillis() + NOTE_MS;
            if (note.equals("saved") || note.equals("deleted")) {
                if (note.equals("deleted")) {
                    selected = null;
                }
                // only the draft this SAVE was sent from takes the new stamp: one opened again since was built from the older list
                if (editing && note.equals("saved") && draft != null && draft == sent) {
                    isNew = false;
                    selected = draft.id;
                    for (Kit k : kits) {
                        if (k.id.equals(draft.id)) {
                            draft.edited = k.edited; // the next SAVE names the stamp this one made
                        }
                    }
                    if (test != null && test.equals(draft.id)) {
                        host.send(KitEditPacket.of(KitEditPacket.Action.TEST, test)); // TEST ON ME hands out what was just saved
                    }
                }
                if (note.equals("deleted")) {
                    closeEditor();
                }
            }
        }
        if (selected == null && !kits.isEmpty()) {
            selected = kits.get(0).id;
        }
    }

    void refresh() {
        host.send(KitEditPacket.refresh());
        host.sendRaid(RaidEditPacket.refresh());
    }

    /** The panel's height now: the kit editor's, the shorter raid kit editor's, or the list's. */
    int heightNow(int listHeight) {
        return !editing ? listHeight : raidEditing ? RAID_EDIT_H : editHeight();
    }

    // ------------------------------------------------------------------ raid kits and packs

    void takeRaid(RaidAdminPacket msg) {
        raidKits.clear();
        raidPacks.clear();
        raidWaiting.clear();
        for (CompoundTag t : msg.kits()) {
            RaidKit k = RaidKit.load(t);
            k.missing = t.getInt("Missing");
            raidKits.add(k);
            raidWaiting.put(k.id, t.getInt("Waiting"));
        }
        for (CompoundTag t : msg.packs()) {
            RaidPack p = RaidPack.load(t);
            raidPacks.add(p);
            raidWaiting.put("pack:" + p.id, t.getInt("Waiting"));
        }
        if (!msg.note().isEmpty()) {
            String asked = raidAsked;
            raidAsked = "";
            Kit sent = asked.equals("kit") ? pendingSave : null;
            if (asked.equals("kit")) {
                pendingSave = null;
            }
            note = msg.note().equals("bad") ? "refused" : msg.note();
            noteUntil = System.currentTimeMillis() + NOTE_MS;
            if (note.equals("deleted") && asked.equals("kit")) {
                selectedRaid = null;
            }
            if (note.equals("saved") && asked.equals("kit") && editing && raidEditing && draft != null && draft == sent) {
                isNew = false;
                selectedRaid = draft.id;
                for (RaidKit k : raidKits) {
                    if (k.id.equals(draft.id)) {
                        draft.edited = k.edited;
                    }
                }
            }
            if (note.equals("deleted") && asked.equals("kit") && editing && raidEditing) {
                closeEditor();
            }
            if (asked.equals("pack") && mode == Mode.PACKS && packDraft != null && (note.equals("saved") || note.equals("deleted"))) {
                String keep = note.equals("saved") ? packDraft.id : null;
                selectedPack = keep;
                packDraft = null;
                for (RaidPack p : raidPacks) {
                    if (p.id.equals(keep)) {
                        pickPack(p);
                    }
                }
            }
        }
        if (selectedRaid != null && selectedRaidKit() == null) {
            selectedRaid = null; // gone (deleted here or elsewhere)
        }
        if (selectedRaid == null && !raidKits.isEmpty()) {
            selectedRaid = raidKits.get(0).id;
        }
        if (mode == Mode.PACKS && packDraft == null && !raidPacks.isEmpty()) {
            RaidPack p = selectedRaidPack();
            pickPack(p == null ? raidPacks.get(0) : p);
        }
        setVisible(shown);
    }

    @Nullable
    private RaidKit selectedRaidKit() {
        for (RaidKit k : raidKits) {
            if (k.id.equals(selectedRaid)) {
                return k;
            }
        }
        return null;
    }

    @Nullable
    private RaidPack selectedRaidPack() {
        for (RaidPack p : raidPacks) {
            if (p.id.equals(selectedPack)) {
                return p;
            }
        }
        return null;
    }

    private void setMode(Mode m) {
        mode = m;
        confirm = "";
        giving = false;
        if (m == Mode.PACKS && packDraft == null) {
            RaidPack p = selectedRaidPack();
            if (p == null && !raidPacks.isEmpty()) {
                p = raidPacks.get(0);
            }
            if (p != null) {
                pickPack(p);
            }
        }
        setVisible(shown);
    }

    /** The PACKS list's in-place editor takes pack {@code p} (a copy). */
    private void pickPack(RaidPack p) {
        selectedPack = p.id;
        packDraft = p.copy();
        packIsNew = false;
        packNameBox.setValue(p.name);
        packPriceBox.setValue(p.price > 0 ? Long.toString(p.price) : "");
        confirm = "";
        setVisible(shown);
    }

    private void newPack() {
        packDraft = new RaidPack("", "", System.currentTimeMillis());
        packIsNew = true;
        selectedPack = null;
        packNameBox.setValue("");
        packPriceBox.setValue("");
        confirm = "";
        setVisible(shown);
        packNameBox.setFocused(true);
    }

    private void savePack() {
        RaidPack d = packDraft;
        if (d == null) {
            return;
        }
        String name = packNameBox.getValue().trim();
        RaidPack out = packIsNew ? new RaidPack(slug(name), name, d.createdMs) : d.copy();
        out.name = name;
        out.slots = d.slots;
        out.price = packPriceBox.getValue().isEmpty() ? 0 : Long.parseLong(packPriceBox.getValue());
        out.enabled = d.enabled;
        out.edited = d.edited;
        if (packIsNew) {
            packDraft = out;
        }
        askedFromList = false; // a stale answer is a SAVE's ("look again, then save"), not the list's DELETE note
        raidAsked = "pack";
        host.sendRaid(new RaidEditPacket(RaidEditPacket.Action.SAVE_PACK, out.id, out.save(), packIsNew, out.edited));
    }

    /** Opens the kit editor on a raid kit (null: a new one), with only a raid kit's rows. */
    private void openRaidEditor(@Nullable RaidKit kit) {
        raidEditing = true;
        raidCoins = kit != null && kit.coins;
        openEditor(kit == null ? null : Kit.load(kit.save()));
        place(left, top);
        setVisible(true);
    }

    /** The raid kit the editor's draft stands for, as the server reads it. */
    private CompoundTag raidTag(Kit d) {
        RaidKit r = new RaidKit(d.id, d.name, d.createdMs);
        r.description = d.description;
        r.icon = d.icon.copy();
        r.items.addAll(d.copies());
        r.price = d.price;
        r.coins = raidCoins;
        r.enabled = d.enabled;
        r.edited = d.edited;
        return r.save();
    }

    @Nullable
    private Kit selectedKit() {
        for (Kit k : kits) {
            if (k.id.equals(selected)) {
                return k;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ widgets

    void init(int left, int top) {
        this.left = left;
        this.top = top;
        Font font = host.font();
        String q = search == null ? "" : search.getValue(), n = nameBox == null ? "" : nameBox.getValue(), d = descBox == null ? "" : descBox.getValue(),
                p = priceBox == null ? "" : priceBox.getValue(), c = cdBox == null ? "" : cdBox.getValue(), a = addBox == null ? "" : addBox.getValue();
        search = box(font, 0, 0, 152, 64, tr("search_hint"), q);
        search.setResponder(s -> browseScroll = 0);
        nameBox = box(font, 0, 0, 88, Kit.NAME_MAX, tr("name"), n);
        descBox = box(font, 0, 0, 272, Kit.DESCRIPTION_MAX, tr("describe"), d);
        priceBox = box(font, 0, 0, 42, 9, Component.literal("0"), p);
        priceBox.setFilter(s -> s.matches("\\d{0,9}"));
        cdBox = box(font, 0, 0, 22, 3, Component.literal("1"), c);
        cdBox.setFilter(s -> s.matches("\\d{0,3}"));
        addBox = box(font, left, top, 60, 32, tr("v.add_hint"), a);
        String pn = packNameBox == null ? "" : packNameBox.getValue(), pp = packPriceBox == null ? "" : packPriceBox.getValue();
        packNameBox = box(font, 0, 0, 96, RaidKit.NAME_MAX, tr("name"), pn);
        packPriceBox = box(font, 0, 0, 48, 9, Component.literal("0"), pp);
        packPriceBox.setFilter(v -> v.matches("\\d{0,9}"));
        place(left, top);
        setVisible(false);
    }

    /** Puts the editor's boxes on their fields of a panel whose corner is {@code left, top}: the editor's panel is taller than the list's, so its corner moves. */
    private void place(int left, int top) {
        search.setPosition(left + BROWSE_X + 2, top + 31);
        nameBox.setPosition(left + 58, top + 150);
        descBox.setPosition(left + 58, top + 165);
        priceBox.setPosition(left + 58, top + (raidEditing ? 180 : 225));
        cdBox.setPosition(left + 236, top + 210);
        if (packNameBox != null) {
            packNameBox.setPosition(left + DX + 42, top + LIST_Y + 21);
            packPriceBox.setPosition(left + DX + 42, top + LIST_Y + 83);
        }
    }

    private EditBox box(Font font, int x, int y, int w, int max, Component hint, String value) {
        EditBox b = new EditBox(font, x, y, w, 10, hint);
        b.setMaxLength(max);
        b.setBordered(false);
        b.setHint(hint.copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        b.setValue(value);
        host.addWidget(b);
        return b;
    }

    /** Shows the editor's boxes while the editor is open on this tab, the search box included. */
    void setVisible(boolean on) {
        shown = on;
        boolean packs = on && !editing && mode == Mode.PACKS && packDraft != null;
        for (EditBox b : new EditBox[] {packNameBox, packPriceBox}) {
            if (b != null) {
                b.visible = packs;
                b.active = packs;
                if (!packs) {
                    b.setFocused(false);
                }
            }
        }
        boolean e = on && editing;
        for (EditBox b : new EditBox[] {search, nameBox, descBox, priceBox, cdBox}) {
            if (b != null) {
                b.visible = e;
                b.active = e;
                if (!e) {
                    b.setFocused(false);
                }
            }
        }
        if (cdBox != null && raidEditing) {
            cdBox.visible = false;
            cdBox.active = false;
        }
        if (addBox != null) {
            addBox.visible = e && adding != Adding.NONE && !raidEditing;
            addBox.active = addBox.visible;
            if (!addBox.visible) {
                addBox.setFocused(false);
            }
        }
    }

    // ------------------------------------------------------------------ the editor's draft

    private void openEditor(@Nullable Kit kit) {
        isNew = kit == null;
        draft = kit == null ? new Kit("", tr("new_name").getString(), System.currentTimeMillis()) : kit.copy();
        if (isNew) {
            draft.name = "";
        }
        editing = true;
        pickingIcon = false;
        adding = Adding.NONE;
        confirm = "";
        nameBox.setValue(draft.name);
        descBox.setValue(draft.description);
        priceBox.setValue(draft.price > 0 ? Long.toString(draft.price) : "");
        long cd = draft.cooldownSeconds;
        cdUnit = cd > 0 && cd % 86400 == 0 ? 2 : cd > 0 && cd % 3600 == 0 ? 1 : 0;
        long n = cd <= 0 ? 1 : cd / (cdUnit == 2 ? 86400 : cdUnit == 1 ? 3600 : 60);
        cdBox.setValue(Long.toString(Math.max(1, n)));
        setVisible(true);
        if (isNew) {
            nameBox.setFocused(true);
        }
    }

    private void closeEditor() {
        editing = false;
        boolean wasRaid = raidEditing;
        raidEditing = false;
        if (wasRaid) {
            place(left, top);
        }
        draft = null;
        adding = Adding.NONE;
        pickingIcon = false;
        setVisible(false);
    }

    /** The draft with the boxes read back; the id of a new kit comes from its name. */
    private Kit readDraft() {
        Kit d = draft;
        d.name = nameBox.getValue().trim();
        d.description = descBox.getValue().trim();
        d.price = priceBox.getValue().isEmpty() ? 0 : Long.parseLong(priceBox.getValue());
        long n = cdBox.getValue().isEmpty() ? 0 : Long.parseLong(cdBox.getValue());
        d.cooldownSeconds = d.once ? 0 : n * (cdUnit == 2 ? 86400 : cdUnit == 1 ? 3600 : 60);
        if (isNew) {
            Kit withId = new Kit(slug(d.name), d.name, d.createdMs);
            withId.description = d.description;
            withId.icon = d.icon;
            withId.items.addAll(d.items);
            withId.inBrowser = d.inBrowser;
            withId.once = d.once;
            withId.cooldownSeconds = d.cooldownSeconds;
            withId.price = d.price;
            withId.ranks.addAll(d.ranks);
            withId.servers.addAll(d.servers);
            withId.grant = d.grant;
            withId.grantServers.addAll(d.grantServers);
            withId.enabled = d.enabled;
            withId.conditions.addAll(d.conditions);
            draft = withId;
            return withId;
        }
        return d;
    }

    static String slug(String name) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (s.length() > 24) {
            s = s.substring(0, 24);
        }
        return s.length() < 2 ? "kit_" + s : s;
    }

    private void save() {
        long now = System.currentTimeMillis();
        if (pendingSave != null && now - pendingSince < 5_000) {
            return; // one SAVE at a time: a second click would carry the stamp from before the first
        }
        Kit d = readDraft();
        pendingSave = draft;
        pendingSince = now;
        askedFromList = false;
        if (raidEditing) {
            raidAsked = "kit";
            host.sendRaid(new RaidEditPacket(RaidEditPacket.Action.SAVE_KIT, d.id, raidTag(d), isNew, d.edited));
            return;
        }
        host.send(KitEditPacket.save(d.save(), isNew));
    }

    private void addToDraft(ItemStack stack) {
        if (draft == null || stack.isEmpty()) {
            return;
        }
        if (pickingIcon) {
            draft.icon = stack.copyWithCount(1);
            pickingIcon = false;
            return;
        }
        ItemStack s = stack.copy();
        for (ItemStack have : draft.items) {
            if (ItemStack.isSameItemSameTags(have, s) && have.getCount() < have.getMaxStackSize()) {
                int move = Math.min(s.getCount(), have.getMaxStackSize() - have.getCount());
                have.grow(move);
                s.shrink(move);
                if (s.isEmpty()) {
                    return;
                }
            }
        }
        while (!s.isEmpty() && draft.items.size() < Kits.maxItems()) {
            ItemStack placed = s.copyWithCount(Math.min(s.getCount(), s.getMaxStackSize()));
            draft.items.add(placed);
            s.shrink(placed.getCount());
        }
    }

    // ------------------------------------------------------------------ the browser's items

    private List<Item> results() {
        String q = search.getValue().trim().toLowerCase(Locale.ROOT);
        if (q.equals(query) && found != null && !namespaceChanged) {
            return found;
        }
        query = q;
        namespaceChanged = false;
        List<Item> out = new ArrayList<>();
        for (Item it : ForgeRegistries.ITEMS) {
            if (it == Items.AIR) {
                continue;
            }
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(it);
            if (id == null || (!namespace.isEmpty() && !id.getNamespace().equals(namespace))) {
                continue;
            }
            if (q.isEmpty() || id.toString().contains(q) || new ItemStack(it).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(it);
                if (out.size() >= 2000) {
                    break;
                }
            }
        }
        found = out;
        return out;
    }

    private boolean namespaceChanged;

    private List<String> namespaces() {
        if (namespaces.isEmpty()) {
            TreeSet<String> set = new TreeSet<>();
            for (ResourceLocation id : ForgeRegistries.ITEMS.getKeys()) {
                set.add(id.getNamespace());
            }
            List<String> out = new ArrayList<>();
            if (set.remove("minecraft")) {
                out.add("minecraft");
            }
            if (set.remove("bsp_core")) {
                out.add("bsp_core");
            }
            out.addAll(set);
            namespaces = out;
        }
        return namespaces;
    }

    // ------------------------------------------------------------------ input

    boolean mouseClicked(double mx, double my, int button) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) {
                h.run.run();
                return true;
            }
        }
        return false;
    }

    boolean mouseScrolled(double mx, double my, double delta) {
        int step = (int) Math.signum(delta);
        if (!editing) {
            if (mode == Mode.RAID) {
                raidScroll = Mth.clamp(raidScroll - step, 0, Math.max(0, raidKits.size() - L_ROWS));
            } else if (mode == Mode.PACKS) {
                packScroll = Mth.clamp(packScroll - step, 0, Math.max(0, raidPacks.size() - L_ROWS));
            } else {
                listScroll = Mth.clamp(listScroll - step, 0, Math.max(0, kits.size() - L_ROWS));
            }
            return true;
        }
        if (draft != null && over(mx, my, left + SLOT_X, top + SLOT_Y, 9 * 18, 4 * 18)) {
            int col = (int) ((mx - left - SLOT_X) / 18), row = (int) ((my - top - SLOT_Y) / 18), index = row * 9 + col;
            if (index < draft.items.size()) {
                ItemStack s = draft.items.get(index);
                int by = Screen.hasShiftDown() ? 8 : 1;
                s.setCount(Mth.clamp(s.getCount() + step * by, 1, s.getMaxStackSize()));
            }
            return true;
        }
        if (over(mx, my, left + BROWSE_X, top + BROWSE_Y, BROWSE_COLS * 18 + 6, BROWSE_ROWS * 18)) {
            int total = (results().size() + BROWSE_COLS - 1) / BROWSE_COLS;
            browseScroll = Mth.clamp(browseScroll - step, 0, Math.max(0, total - BROWSE_ROWS));
            return true;
        }
        return false;
    }

    boolean keyPressed(int key, int scan, int mods) {
        if (!editing) {
            for (EditBox b : new EditBox[] {packNameBox, packPriceBox}) {
                if (b != null && b.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
                    b.setFocused(false);
                    return true;
                }
            }
            return false;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (addBox.isFocused() && adding != Adding.NONE) {
                String v = addBox.getValue().trim().toLowerCase(Locale.ROOT);
                if (!v.isEmpty() && draft != null) {
                    List<String> into = adding == Adding.RANK ? draft.ranks : adding == Adding.SERVER ? draft.servers : draft.grantServers;
                    if (!into.contains(v)) {
                        into.add(v);
                    }
                }
                addBox.setValue("");
                adding = Adding.NONE;
                setVisible(true);
                return true;
            }
            for (EditBox b : new EditBox[] {nameBox, descBox, priceBox, cdBox, search}) {
                if (b.isFocused()) {
                    b.setFocused(false);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private boolean confirmed(String id) {
        long now = System.currentTimeMillis();
        if (confirm.equals(id) && now < confirmUntil) {
            confirm = "";
            return true;
        }
        confirm = id;
        confirmUntil = now + CONFIRM_MS;
        return false;
    }

    private boolean arming(String id) {
        return confirm.equals(id) && System.currentTimeMillis() < confirmUntil;
    }

    // ------------------------------------------------------------------ drawing helpers

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.bsp_core.kit." + key, args);
    }

    private void small(GuiGraphics g, Component text, int x, int y, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(host.font(), text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private int smallWidth(Component text) {
        return Math.round(host.font().width(text) * 0.75f);
    }

    private void key(GuiGraphics g, int x, int y, int w, int h, Component label, boolean enabled, int colour, int mx, int my, Runnable run) {
        boolean hover = enabled && over(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, enabled ? colour : DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? HOVER : SLOT);
        int c = enabled ? colour & 0xFFFFFF : 0x6B7385;
        if (h < 14) {
            small(g, label, x + w / 2 - smallWidth(label) / 2, y + (h - 6) / 2, c);
        } else {
            g.drawString(host.font(), label, x + w / 2 - host.font().width(label) / 2, y + (h - 8) / 2, c, false);
        }
        if (enabled) {
            hits.add(new Hit(x, y, w, h, run));
        }
    }

    /** A small chip; returns its width. */
    private int chip(GuiGraphics g, int x, int y, Component label, boolean on, boolean enabled, int mx, int my, Runnable run) {
        int w = smallWidth(label) + 8, h = 11;
        boolean hover = enabled && over(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, on ? VIO : hover ? MUTED | 0xFF000000 : DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, on ? 0xFF2A2140 : SLOT);
        small(g, label, x + 4, y + 3, on ? VIO & 0xFFFFFF : enabled ? TEXT : 0x6B7385);
        if (enabled) {
            hits.add(new Hit(x, y, w, h, run));
        }
        return w + 3;
    }

    private void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SLOT);
    }

    private void slot(GuiGraphics g, int x, int y, boolean hover) {
        g.fill(x, y, x + 18, y + 18, DIM);
        g.fill(x + 1, y + 1, x + 17, y + 17, hover ? HOVER : SLOT);
    }

    private String ruleLine(Kit k) {
        String given = switch (k.grant) {
            case NONE -> tr("v.never").getString();
            case NETWORK -> tr("v.network").getString();
            case SERVERS -> "first join · " + (k.grantServers.isEmpty() ? tr("v.every_server").getString() : String.join(" ", k.grantServers));
        };
        String take = k.once ? tr("v.once").getString() : k.cooldownSeconds > 0 ? tr("v.every").getString() + " " + Kits.span(k.cooldownSeconds) : "any time";
        return tr("given").getString() + " " + given + "   " + tr("take").getString() + " " + take + "   " + tr("browser").getString() + " " + tr(k.inBrowser ? "v.shown" : "v.hidden").getString();
    }

    private String ruleLine2(Kit k) {
        return tr("ranks").getString() + " " + (k.ranks.isEmpty() ? tr("v.anyone").getString() : String.join(", ", k.ranks)) + "   " + tr("servers").getString() + " "
                + (k.servers.isEmpty() ? tr("v.everywhere").getString() : String.join(", ", k.servers)) + "   " + tr("price").getString() + " "
                + (k.price > 0 ? com.mrgregles.bsp_core.api.BspBank.format(k.price) : tr("v.free").getString());
    }

    // ------------------------------------------------------------------ drawing

    /** The tab's title piece, drawn by the host beside the tabs. */
    Component title() {
        return editing && draft != null ? tr("title", isNew ? nameBox.getValue().isEmpty() ? tr("new_name").getString() : nameBox.getValue() : draft.name) : Component.empty();
    }

    void render(GuiGraphics g, int x, int y, int mx, int my) {
        hits.clear();
        if (x != left || y != top) {
            place(x, y);
        }
        left = x;
        top = y;
        if (editing && draft != null) {
            editor(g, x, y, mx, my);
        } else {
            modeChips(g, x, y, mx, my);
            if (mode == Mode.RAID) {
                raidList(g, x, y, mx, my);
            } else if (mode == Mode.PACKS) {
                packList(g, x, y, mx, my);
            } else {
                list(g, x, y, mx, my);
            }
        }
        if (!note.isEmpty() && System.currentTimeMillis() < noteUntil) {
            // in the list the stale reply has already brought the newer kit, so the note asks for a look and DELETE again
            Component n = tr("note." + (note.equals("stale") && askedFromList && !editing ? "stale_list" : note));
            small(g, n, x + W - 10 - smallWidth(n), y + (editing ? raidEditing ? RAID_KEY_Y : editKeyY() : KEY_Y) - 10, note.equals("refused") || note.equals("id_taken") || note.equals("read_only") || note.equals("stale") ? 0xFF8F86 : OK);
        }
    }

    private void list(GuiGraphics g, int x, int y, int mx, int my) {
        boolean edit = host.canEdit();
        Font font = host.font();
        listScroll = Mth.clamp(listScroll, 0, Math.max(0, kits.size() - L_ROWS));
        Kit sel = selectedKit();
        inset(g, x + LIST_X, y + L_Y, LIST_W, L_ROWS * ROW_H + 2);
        for (int i = 0; i < L_ROWS && i + listScroll < kits.size(); i++) {
            Kit k = kits.get(i + listScroll);
            int ry = y + L_Y + 1 + i * ROW_H;
            boolean on = k == sel, hover = over(mx, my, x + LIST_X, ry, LIST_W, ROW_H);
            if (on || hover) {
                g.fill(x + LIST_X + 1, ry, x + LIST_X + LIST_W - 1, ry + ROW_H, on ? 0xFF1B2230 : DIM);
            }
            if (on) {
                g.fill(x + LIST_X + 1, ry, x + LIST_X + 3, ry + ROW_H, VIO);
            }
            ItemStack icon = k.iconOrFirst();
            if (!icon.isEmpty()) {
                g.renderItem(icon, x + LIST_X + 5, ry);
            }
            g.drawString(font, font.plainSubstrByWidth(k.name, LIST_W - 30), x + LIST_X + 24, ry + 4, k.enabled ? TEXT : MUTED, false);
            if (!k.enabled) {
                small(g, tr("v.off"), x + LIST_X + LIST_W - 6 - smallWidth(tr("v.off")), ry + 5, 0xFF8F86);
            }
            final Kit pick = k;
            hits.add(new Hit(x + LIST_X, ry, LIST_W, ROW_H, () -> {
                selected = pick.id;
                giving = false;
                confirm = "";
            }));
        }
        if (kits.size() > L_ROWS) {
            int track = L_ROWS * ROW_H, knob = Math.max(8, track * L_ROWS / kits.size()), ky = (track - knob) * listScroll / (kits.size() - L_ROWS);
            g.fill(x + LIST_X + LIST_W + 2, y + L_Y + ky, x + LIST_X + LIST_W + 4, y + L_Y + ky + knob, DIM);
        }
        int taken = 0;
        for (Kit k : kits) {
            taken += k.taken;
        }
        small(g, kits.isEmpty() ? tr("none") : tr("count", kits.size(), taken), x + LIST_X, y + L_Y + L_ROWS * ROW_H + 5, MUTED);

        inset(g, x + DX, y + LIST_Y, W - 10 - DX, ROWS * ROW_H + 2);
        if (sel == null) {
            small(g, tr("pick"), x + DX + 6, y + LIST_Y + 6, MUTED);
        } else if (giving) {
            g.drawString(font, tr("give_who", sel.name), x + DX + 6, y + LIST_Y + 6, VIO & 0xFFFFFF, false);
            int cx = x + DX + 6, cy = y + LIST_Y + 22;
            if (online.isEmpty()) {
                small(g, tr("nobody_online"), cx, cy, MUTED);
            }
            for (KitAdminPacket.Online o : online) {
                Component name = Component.literal(o.name());
                int w = smallWidth(name) + 8;
                if (cx + w > x + W - 14) {
                    cx = x + DX + 6;
                    cy += 14;
                }
                final KitAdminPacket.Online who = o;
                cx += chip(g, cx, cy, name, false, edit, mx, my, () -> {
                    host.send(KitEditPacket.give(sel.id, who.id()));
                    giving = false;
                });
            }
        } else {
            g.drawString(font, font.plainSubstrByWidth(sel.name, W - 20 - DX), x + DX + 6, y + LIST_Y + 5, VIO & 0xFFFFFF, false);
            small(g, Component.literal(font.plainSubstrByWidth(sel.description, (int) ((W - 20 - DX) / 0.75f))), x + DX + 6, y + LIST_Y + 16, MUTED);
            int gx = x + DX + 6, gy = y + LIST_Y + 26;
            for (int i = 0; i < Math.min(18, sel.items.size()); i++) {
                int sx = gx + (i % 9) * 18, sy = gy + (i / 9) * 18;
                slot(g, sx, sy, false);
                g.renderItem(sel.items.get(i), sx + 1, sy + 1);
                g.renderItemDecorations(font, sel.items.get(i), sx + 1, sy + 1);
            }
            if (sel.items.size() > 18) {
                small(g, Component.literal("+" + (sel.items.size() - 18)), gx + 9 * 18 + 3, gy + 24, MUTED);
            }
            int ruleW = (int) ((W - 22 - DX) / 0.75f);
            small(g, Component.literal(CashMachine.cut(font, ruleLine(sel), ruleW)), x + DX + 6, gy + 40, TEXT);
            small(g, Component.literal(CashMachine.cut(font, ruleLine2(sel), ruleW)), x + DX + 6, gy + 50, TEXT);
            int ty = gy + 64;
            if (!sel.conditions.isEmpty()) {
                List<String> needs = new ArrayList<>();
                for (String key : sel.conditions) {
                    KitCondition c = KitCondition.of(key);
                    needs.add(c == null ? key : tr("cond_short." + c.key).getString());
                }
                small(g, Component.literal(CashMachine.cut(font, tr("needs").getString() + " " + String.join(", ", needs), ruleW)), x + DX + 6, gy + 60, TEXT);
                ty = gy + 72;
            }
            small(g, sel.lastTakenBy.isEmpty() ? tr("taken", sel.taken) : tr("taken_last", sel.taken, sel.lastTakenBy), x + DX + 6, ty, MUTED);
            int cy = y + LIST_Y + ROWS * ROW_H - 12;
            chip(g, x + DX + 6, cy, tr(sel.enabled ? "enabled" : "v.off"), sel.enabled, false, mx, my, () -> {});
            if (sel.missing > 0) {
                small(g, tr("missing", sel.missing), x + DX + 6 + smallWidth(tr(sel.enabled ? "enabled" : "v.off")) + 14, cy + 3, 0xFF8F86);
            }
        }
        int kw = 62;
        key(g, x + LIST_X, y + KEY_Y, kw, KEY_H, tr("k.new"), edit, VIO, mx, my, () -> openEditor(null));
        key(g, x + LIST_X + kw + 4, y + KEY_Y, kw, KEY_H, tr("k.edit"), edit && sel != null, TQ, mx, my, () -> openEditor(sel));
        key(g, x + LIST_X + 2 * (kw + 4), y + KEY_Y, kw, KEY_H, tr("k.give"), edit && sel != null, TQ, mx, my, () -> giving = !giving);
        key(g, x + LIST_X + 3 * (kw + 4) + 4, y + KEY_Y, kw, KEY_H, tr(arming("delete") ? "k.sure" : "k.delete"), edit && sel != null, BAD, mx, my, () -> {
            if (sel != null && confirmed("delete")) {
                askedFromList = true;
                host.send(KitEditPacket.delete(sel.id, sel.edited)); // the stamp of the list this tab read
            }
        });
    }

    private void editor(GuiGraphics g, int x, int y, int mx, int my) {
        Kit d = draft;
        Font font = host.font();
        boolean edit = host.canEdit();
        // the kit's slots
        small(g, tr("items_of", d.items.size(), Kits.maxItems()), x + SLOT_X, y + 22, MUTED);
        for (int i = 0; i < 36; i++) {
            int sx = x + SLOT_X + (i % 9) * 18, sy = y + SLOT_Y + (i / 9) * 18;
            boolean hover = over(mx, my, sx, sy, 18, 18);
            slot(g, sx, sy, hover && i < d.items.size());
            if (i < d.items.size()) {
                ItemStack s = d.items.get(i);
                g.renderItem(s, sx + 1, sy + 1);
                g.renderItemDecorations(font, s, sx + 1, sy + 1);
                final int index = i;
                hits.add(new Hit(sx, sy, 18, 18, () -> {
                    if (pickingIcon) {
                        d.icon = d.items.get(index).copyWithCount(1);
                        pickingIcon = false;
                    } else {
                        d.items.remove(index);
                    }
                }));
            }
        }
        small(g, pickingIcon ? tr("pick_icon") : tr("slot_hint"), x + SLOT_X, y + SLOT_Y + 4 * 18 + 3, pickingIcon ? GOLD & 0xFFFFFF : MUTED);
        key(g, x + SLOT_X, y + 113, 79, 13, tr("k.from_hand"), edit, TQ, mx, my, () -> {
            var mc = Minecraft.getInstance();
            if (mc.player != null) {
                addToDraft(mc.player.getMainHandItem());
            }
        });
        key(g, x + SLOT_X + 83, y + 113, 79, 13, tr("k.from_inventory"), edit, TQ, mx, my, () -> {
            var mc = Minecraft.getInstance();
            if (mc.player != null) {
                d.items.clear();
                for (ItemStack s : mc.player.getInventory().items) {
                    if (!s.isEmpty()) {
                        addToDraft(s);
                    }
                }
            }
        });

        // the browser
        small(g, tr("add_items"), x + BROWSE_X, y + 22, MUTED);
        inset(g, x + BROWSE_X, y + 29, 156, 12);
        int cx = x + BROWSE_X, cy = y + 43;
        List<String> ns = namespaces();
        cx += chip(g, cx, cy, Component.literal("all"), namespace.isEmpty(), true, mx, my, () -> setNamespace(""));
        int perPage = 0, start = nsPage * 4;
        for (int i = start; i < ns.size() && perPage < 4; i++) {
            String n = ns.get(i);
            Component label = Component.literal(n.length() > 10 ? n.substring(0, 9) + "…" : n);
            int w = smallWidth(label) + 11;
            if (cx + w > x + BROWSE_X + 140) {
                break;
            }
            cx += chip(g, cx, cy, label, namespace.equals(n), true, mx, my, () -> setNamespace(n));
            perPage++;
        }
        if (ns.size() > 4) {
            chip(g, x + BROWSE_X + 144, cy, Component.literal("›"), false, true, mx, my, () -> nsPage = (start + 4 >= ns.size()) ? 0 : nsPage + 1);
        }
        List<Item> items = results();
        int total = (items.size() + BROWSE_COLS - 1) / BROWSE_COLS;
        browseScroll = Mth.clamp(browseScroll, 0, Math.max(0, total - BROWSE_ROWS));
        hovered = null;
        for (int i = 0; i < BROWSE_ROWS * BROWSE_COLS; i++) {
            int index = i + browseScroll * BROWSE_COLS;
            int sx = x + BROWSE_X + (i % BROWSE_COLS) * 18, sy = y + BROWSE_Y + (i / BROWSE_COLS) * 18;
            boolean has = index < items.size(), hover = has && over(mx, my, sx, sy, 18, 18);
            slot(g, sx, sy, hover);
            if (!has) {
                continue;
            }
            Item item = items.get(index);
            ItemStack stack = new ItemStack(item);
            g.renderItem(stack, sx + 1, sy + 1);
            if (hover) {
                hovered = item;
            }
            hits.add(new Hit(sx, sy, 18, 18, () -> addToDraft(new ItemStack(item, pickingIcon ? 1 : Screen.hasShiftDown() ? stack.getMaxStackSize() : 1))));
        }
        if (total > BROWSE_ROWS) {
            int track = BROWSE_ROWS * 18, knob = Math.max(8, track * BROWSE_ROWS / total), ky = (track - knob) * browseScroll / (total - BROWSE_ROWS);
            g.fill(x + BROWSE_X + BROWSE_COLS * 18 + 2, y + BROWSE_Y + ky, x + BROWSE_X + BROWSE_COLS * 18 + 4, y + BROWSE_Y + ky + knob, MUTED | 0xFF000000);
        }
        if (items.isEmpty()) {
            small(g, tr("no_match"), x + BROWSE_X + 4, y + BROWSE_Y + 6, MUTED);
        }
        if (hovered != null) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(hovered);
            String line = new ItemStack(hovered).getHoverName().getString() + " · " + id;
            small(g, Component.literal(font.plainSubstrByWidth(line, 204)), x + BROWSE_X, y + BROWSE_Y + BROWSE_ROWS * 18 + 3, TEXT);
        } else {
            small(g, tr("browse_hint"), x + BROWSE_X, y + BROWSE_Y + BROWSE_ROWS * 18 + 3, MUTED);
        }

        if (raidEditing) {
            raidSettings(g, x, y, d, mx, my);
            return;
        }
        // the settings
        inset(g, x + SLOT_X, y + SET_Y, W - 16, 130 + needsExtra());
        int lx = x + 14;
        small(g, tr("name"), lx, y + 151, MUTED);
        inset(g, x + 56, y + 148, 92, 12);
        if (isNew) {
            small(g, Component.literal(CashMachine.cut(font, slug(nameBox.getValue()), (int) (44 / 0.75f))), x + 152, y + 151, 0x6B7385); // clear of "Icon"
        }
        small(g, tr("icon"), x + 200, y + 151, MUTED);
        cx = x + 226;
        cx += chip(g, cx, y + 148, tr("v.first_slot"), d.icon.isEmpty() && !pickingIcon, edit, mx, my, () -> {
            d.icon = ItemStack.EMPTY;
            pickingIcon = false;
        });
        cx += chip(g, cx, y + 148, tr("v.pick"), pickingIcon, edit, mx, my, () -> pickingIcon = !pickingIcon);
        if (!d.icon.isEmpty()) {
            g.renderItem(d.icon, cx + 2, y + 146);
        }
        small(g, tr("describe"), lx, y + 166, MUTED);
        inset(g, x + 56, y + 163, 276, 12);

        small(g, tr("given"), lx, y + 181, MUTED);
        cx = x + 56;
        cx += chip(g, cx, y + 178, tr("v.never"), d.grant == Kit.Grant.NONE, edit, mx, my, () -> d.grant = Kit.Grant.NONE);
        cx += chip(g, cx, y + 178, tr("v.network"), d.grant == Kit.Grant.NETWORK, edit, mx, my, () -> d.grant = Kit.Grant.NETWORK);
        chip(g, cx, y + 178, tr("v.servers"), d.grant == Kit.Grant.SERVERS, edit, mx, my, () -> d.grant = Kit.Grant.SERVERS);

        small(g, tr("grant_on"), lx, y + 196, d.grant == Kit.Grant.SERVERS ? MUTED : 0x4A5160);
        if (d.grant == Kit.Grant.SERVERS) {
            chips(g, x + 56, y + 193, tr("v.every_server"), d.grantServers, servers, Adding.GRANT_SERVER, edit, mx, my);
        }

        small(g, tr("browser"), lx, y + 211, MUTED);
        cx = x + 56;
        cx += chip(g, cx, y + 208, tr("v.shown"), d.inBrowser, edit, mx, my, () -> d.inBrowser = true);
        chip(g, cx, y + 208, tr("v.hidden"), !d.inBrowser, edit, mx, my, () -> d.inBrowser = false);
        small(g, tr("take"), x + 150, y + 211, MUTED);
        cx = x + 172;
        cx += chip(g, cx, y + 208, tr("v.once"), d.once, edit, mx, my, () -> d.once = true);
        chip(g, cx, y + 208, tr("v.every"), !d.once, edit, mx, my, () -> d.once = false);
        inset(g, x + 234, y + 208, 26, 12); // clear of the "every" chip
        cdBox.visible = cdBox.active = !d.once;
        cx = x + 264;
        String[] units = {"v.min", "v.h", "v.d"};
        for (int u = 0; u < 3; u++) {
            final int unit = u;
            cx += chip(g, cx, y + 208, tr(units[u]), !d.once && cdUnit == u, edit && !d.once, mx, my, () -> cdUnit = unit);
        }

        small(g, tr("price"), lx, y + 226, MUTED);
        inset(g, x + 56, y + 223, 46, 12);
        small(g, tr("v.pieces"), x + 106, y + 226, MUTED);
        small(g, tr("servers"), x + 150, y + 226, MUTED);
        chips(g, x + 190, y + 223, tr("v.everywhere"), d.servers, servers, Adding.SERVER, edit, mx, my);

        small(g, tr("ranks"), lx, y + 246, MUTED);
        if (ladder && !ranks.isEmpty()) {
            ladder(g, x + 56, y + 238, d, edit, mx, my);
        } else {
            chips(g, x + 56, y + 243, tr("v.anyone"), d.ranks, ranks, Adding.RANK, edit, mx, my);
        }

        // the Needs lines (the owner's pick B): a tick box and the sentence for each condition, all ticked ones must hold
        small(g, tr("needs"), lx, y + NEED_Y + 2, MUTED);
        KitCondition[] conds = KitCondition.values();
        for (int i = 0; i < conds.length; i++) {
            KitCondition c = conds[i];
            int ny = y + NEED_Y + i * NEED_H;
            boolean on = d.conditions.contains(c.key);
            Component line = tr("cond." + c.key);
            boolean hover = edit && over(mx, my, x + 56, ny - 1, 12 + smallWidth(line), 10);
            g.fill(x + 56, ny, x + 64, ny + 8, on ? VIO : hover ? MUTED | 0xFF000000 : DIM);
            g.fill(x + 57, ny + 1, x + 63, ny + 7, on ? HOVER : SLOT);
            if (on) { // a tick drawn in pixels
                int[][] px = {{1, 3}, {2, 4}, {3, 3}, {4, 2}, {5, 1}};
                for (int[] p : px) {
                    g.fill(x + 57 + p[0] - 1, ny + 1 + p[1], x + 57 + p[0], ny + 2 + p[1], VIO);
                }
            }
            small(g, line, x + 68, ny + 2, on ? TEXT : MUTED);
            if (edit) {
                hits.add(new Hit(x + 56, ny - 1, 12 + smallWidth(line), 10, () -> {
                    if (!d.conditions.remove(c.key)) {
                        d.conditions.add(c.key);
                    }
                }));
            }
        }

        int ey = y + 269 + needsExtra();
        small(g, tr("enabled"), lx, ey, MUTED);
        cx = x + 56;
        cx += chip(g, cx, ey - 3, tr("v.on"), d.enabled, edit, mx, my, () -> d.enabled = true);
        chip(g, cx, ey - 3, tr("v.off"), !d.enabled, edit, mx, my, () -> d.enabled = false);
        if (!isNew) {
            small(g, d.lastTakenBy.isEmpty() ? tr("taken", d.taken) : tr("taken_last", d.taken, d.lastTakenBy), x + 150, ey, MUTED);
        }

        // the keys
        int ky = y + editKeyY();
        key(g, x + SLOT_X, ky, 62, KEY_H, tr("k.save"), edit, VIO, mx, my, this::save);
        key(g, x + SLOT_X + 66, ky, 70, KEY_H, tr("k.test"), edit && !isNew, TQ, mx, my, () -> {
            testAfterSave = d.id; // sent when the SAVE comes back saved; a refused SAVE keeps its note and tests nothing
            save();
        });
        key(g, x + SLOT_X + 140, ky, 62, KEY_H, tr(arming("delete") ? "k.sure" : "k.delete"), edit && !isNew, BAD, mx, my, () -> {
            if (!(pendingSave != null && System.currentTimeMillis() - pendingSince < 5_000) && confirmed("delete")) {
                askedFromList = false;
                host.send(KitEditPacket.delete(d.id, d.edited)); // not while a SAVE is in flight: its new stamp is not here yet
            }
        });
        key(g, x + W - 8 - 62, ky, 62, KEY_H, tr("k.close"), true, MUTED | 0xFF000000, mx, my, this::closeEditor);
    }

    // ------------------------------------------------------------------ raid kits and packs: drawing

    /** KITS, RAID KITS and PACKS over the list. */
    private void modeChips(GuiGraphics g, int x, int y, int mx, int my) {
        int cx = x + LIST_X;
        cx += chip(g, cx, y + CHIP_Y, tr("mode.kits"), mode == Mode.KITS, true, mx, my, () -> setMode(Mode.KITS));
        cx += chip(g, cx, y + CHIP_Y, tr("mode.raid"), mode == Mode.RAID, true, mx, my, () -> setMode(Mode.RAID));
        chip(g, cx, y + CHIP_Y, tr("mode.packs"), mode == Mode.PACKS, true, mx, my, () -> setMode(Mode.PACKS));
    }

    private static String shortPrice(long price, boolean coins) {
        if (price <= 0) {
            return tr("v.free").getString();
        }
        return String.format(java.util.Locale.ROOT, "%,d", price) + (coins ? " c" : " p");
    }

    /** One row of the left list: the icon (may be empty), the name, and a small right-hand text. Returns its top. */
    private int listRow(GuiGraphics g, int x, int y, int i, ItemStack icon, String name, Component right, boolean on, boolean enabled, int mx, int my, Runnable pick) {
        Font font = host.font();
        int ry = y + L_Y + 1 + i * ROW_H;
        boolean hover = over(mx, my, x + LIST_X, ry, LIST_W, ROW_H);
        if (on || hover) {
            g.fill(x + LIST_X + 1, ry, x + LIST_X + LIST_W - 1, ry + ROW_H, on ? 0xFF1B2230 : DIM);
        }
        if (on) {
            g.fill(x + LIST_X + 1, ry, x + LIST_X + 3, ry + ROW_H, VIO);
        }
        int tx = x + LIST_X + 6;
        if (!icon.isEmpty()) {
            g.renderItem(icon, x + LIST_X + 5, ry);
            tx = x + LIST_X + 24;
        }
        int rw = smallWidth(right);
        g.drawString(font, font.plainSubstrByWidth(name, x + LIST_X + LIST_W - 8 - rw - tx), tx, ry + 4, enabled ? TEXT : MUTED, false);
        small(g, right, x + LIST_X + LIST_W - 5 - rw, ry + 5, enabled ? MUTED : 0xFF8F86);
        hits.add(new Hit(x + LIST_X, ry, LIST_W, ROW_H, pick));
        return ry;
    }

    private void raidList(GuiGraphics g, int x, int y, int mx, int my) {
        boolean edit = host.canEdit();
        Font font = host.font();
        raidScroll = Mth.clamp(raidScroll, 0, Math.max(0, raidKits.size() - L_ROWS));
        RaidKit sel = selectedRaidKit();
        inset(g, x + LIST_X, y + L_Y, LIST_W, L_ROWS * ROW_H + 2);
        for (int i = 0; i < L_ROWS && i + raidScroll < raidKits.size(); i++) {
            RaidKit k = raidKits.get(i + raidScroll);
            listRow(g, x, y, i, k.iconOrFirst(), k.name, k.enabled ? Component.literal(shortPrice(k.price, k.coins)) : tr("v.off"), k == sel, k.enabled, mx, my, () -> {
                selectedRaid = k.id;
                confirm = "";
            });
        }
        small(g, raidKits.isEmpty() ? tr("raid.none") : tr("raid.count", raidKits.size()), x + LIST_X, y + L_Y + L_ROWS * ROW_H + 5, MUTED);

        int pw = W - 10 - DX;
        inset(g, x + DX, y + LIST_Y, pw, ROWS * ROW_H + 2);
        if (sel == null) {
            small(g, tr("raid.pick"), x + DX + 6, y + LIST_Y + 6, MUTED);
        } else {
            g.drawString(font, font.plainSubstrByWidth(sel.name, pw - 12), x + DX + 6, y + LIST_Y + 5, VIO & 0xFFFFFF, false);
            String about = sel.id + (sel.description.isEmpty() ? "" : " · " + sel.description);
            small(g, Component.literal(font.plainSubstrByWidth(about, (int) ((pw - 12) / 0.75f))), x + DX + 6, y + LIST_Y + 16, MUTED);
            int gx = x + DX + 6, gy = y + LIST_Y + 26;
            for (int i = 0; i < Math.min(18, sel.items.size()); i++) {
                int sx = gx + (i % 9) * 18, sy = gy + (i / 9) * 18;
                slot(g, sx, sy, false);
                g.renderItem(sel.items.get(i), sx + 1, sy + 1);
                g.renderItemDecorations(font, sel.items.get(i), sx + 1, sy + 1);
            }
            if (sel.items.size() > 18) {
                small(g, Component.literal("+" + (sel.items.size() - 18)), gx + 9 * 18 + 3, gy + 24, MUTED);
            }
            int ry = gy + 42;
            small(g, tr("price"), x + DX + 6, ry + 2, MUTED);
            g.drawString(font, sel.price > 0 ? String.format(java.util.Locale.ROOT, "%,d", sel.price) : tr("v.free").getString(), x + DX + 40, ry, TEXT, false);
            int cx = x + DX + 92;
            cx += chip(g, cx, ry - 1, tr("raid.pieces"), !sel.coins, false, mx, my, () -> {});
            chip(g, cx, ry - 1, tr("raid.coins"), sel.coins, false, mx, my, () -> {});
            chip(g, x + DX + 6, ry + 14, tr(sel.enabled ? "enabled" : "v.off"), sel.enabled, false, mx, my, () -> {});
            small(g, tr("raid.waiting", raidWaiting.getOrDefault(sel.id, 0)), x + DX + 6, ry + 31, MUTED);
            if (sel.missing > 0) {
                small(g, tr("missing", sel.missing), x + DX + 6, ry + 41, 0xFF8F86);
            }
            small(g, tr("raid.hint1"), x + DX + 6, y + LIST_Y + ROWS * ROW_H - 18, 0x6B7385);
            small(g, tr("raid.hint2"), x + DX + 6, y + LIST_Y + ROWS * ROW_H - 9, 0x6B7385);
        }
        int kw = 82;
        key(g, x + LIST_X, y + KEY_Y, kw, KEY_H, tr("raid.k.new"), edit, VIO, mx, my, () -> openRaidEditor(null));
        key(g, x + LIST_X + kw + 4, y + KEY_Y, kw, KEY_H, tr("k.edit"), edit && sel != null, TQ, mx, my, () -> openRaidEditor(sel));
        key(g, x + LIST_X + 2 * (kw + 4) + 4, y + KEY_Y, kw, KEY_H, tr(arming("raid_delete") ? "k.sure" : "k.delete"), edit && sel != null, BAD, mx, my, () -> {
            if (sel != null && confirmed("raid_delete")) {
                askedFromList = true;
                raidAsked = "kit";
                host.sendRaid(new RaidEditPacket(RaidEditPacket.Action.DELETE_KIT, sel.id, null, false, sel.edited));
            }
        });
    }

    private void packList(GuiGraphics g, int x, int y, int mx, int my) {
        boolean edit = host.canEdit();
        Font font = host.font();
        packScroll = Mth.clamp(packScroll, 0, Math.max(0, raidPacks.size() - L_ROWS));
        inset(g, x + LIST_X, y + L_Y, LIST_W, L_ROWS * ROW_H + 2);
        for (int i = 0; i < L_ROWS && i + packScroll < raidPacks.size(); i++) {
            RaidPack p = raidPacks.get(i + packScroll);
            boolean on = !packIsNew && p.id.equals(selectedPack);
            listRow(g, x, y, i, ItemStack.EMPTY, p.name, p.enabled ? Component.literal(p.slots + " · " + shortPrice(p.price, false)) : tr("v.off"), on, p.enabled, mx, my,
                    () -> pickPack(p));
        }
        small(g, raidPacks.isEmpty() ? tr("pack.none") : tr("pack.count", raidPacks.size()), x + LIST_X, y + L_Y + L_ROWS * ROW_H + 5, MUTED);

        int pw = W - 10 - DX, px = x + DX + 6, py = y + LIST_Y;
        inset(g, x + DX, py, pw, ROWS * ROW_H + 2);
        RaidPack d = packDraft;
        if (d == null) {
            small(g, tr("pack.pick"), px, py + 6, MUTED);
        } else {
            small(g, packIsNew ? tr("pack.new") : tr("pack.title"), px, py + 6, GOLD & 0xFFFFFF);
            small(g, tr("name"), px, py + 23, MUTED);
            inset(g, x + DX + 40, py + 19, 100, 12);
            if (packIsNew) {
                small(g, Component.literal(CashMachine.cut(font, slug(packNameBox.getValue()), (int) (56 / 0.75f))), x + DX + 144, py + 23, 0x6B7385);
            }
            // the slots: a big number, a bar from 14 to 64, arrows (shift: 5 at a time)
            small(g, tr("pack.slots"), px, py + 41, MUTED);
            g.pose().pushPose();
            g.pose().translate(x + DX + 40, py + 36, 0);
            g.pose().scale(2f, 2f, 1f);
            g.drawString(font, Integer.toString(d.slots), 0, 0, GOLD & 0xFFFFFF, false);
            g.pose().popPose();
            small(g, tr("pack.slots_hint"), x + DX + 72, py + 41, MUTED);
            int bx = x + DX + 40, bw = pw - 52, by = py + 57;
            g.fill(bx, by, bx + bw, by + 4, DIM);
            int fill = Math.round(bw * (d.slots - RaidPack.MIN_SLOTS) / (float) (RaidPack.MAX_SLOTS - RaidPack.MIN_SLOTS));
            g.fill(bx, by, bx + fill, by + 4, GOLD);
            small(g, Component.literal(Integer.toString(RaidPack.MIN_SLOTS)), bx, by + 7, 0x6B7385);
            small(g, Component.literal(Integer.toString(RaidPack.MAX_SLOTS)), bx + bw - smallWidth(Component.literal("64")), by + 7, 0x6B7385);
            key(g, bx + bw / 2 - 30, by + 6, 14, 11, Component.literal("◀"), edit, TQ, mx, my, () -> d.slots = Math.max(RaidPack.MIN_SLOTS, d.slots - (Screen.hasShiftDown() ? 5 : 1)));
            key(g, bx + bw / 2 + 16, by + 6, 14, 11, Component.literal("▶"), edit, TQ, mx, my, () -> d.slots = Math.min(RaidPack.MAX_SLOTS, d.slots + (Screen.hasShiftDown() ? 5 : 1)));
            small(g, tr("price"), px, py + 85, MUTED);
            inset(g, x + DX + 40, py + 81, 52, 12);
            small(g, tr("pack.pieces"), x + DX + 96, py + 85, MUTED);
            small(g, tr("enabled"), px, py + 103, MUTED);
            int cx = x + DX + 40;
            cx += chip(g, cx, py + 100, tr("v.on"), d.enabled, edit, mx, my, () -> d.enabled = true);
            chip(g, cx, py + 100, tr("v.off"), !d.enabled, edit, mx, my, () -> d.enabled = false);
            if (!packIsNew) {
                small(g, tr("pack.waiting", raidWaiting.getOrDefault("pack:" + d.id, 0)), px, py + 120, MUTED);
            }
            small(g, tr("pack.hint"), px, py + ROWS * ROW_H - 9, 0x6B7385);
        }
        int kw = 82;
        key(g, x + LIST_X, y + KEY_Y, kw, KEY_H, tr("k.save"), edit && d != null, VIO, mx, my, this::savePack);
        key(g, x + LIST_X + kw + 4, y + KEY_Y, kw, KEY_H, tr("pack.k.new"), edit, TQ, mx, my, this::newPack);
        key(g, x + LIST_X + 2 * (kw + 4) + 4, y + KEY_Y, kw, KEY_H, tr(arming("pack_delete") ? "k.sure" : "k.delete"), edit && d != null && !packIsNew, BAD, mx, my, () -> {
            if (d != null && confirmed("pack_delete")) {
                askedFromList = true;
                raidAsked = "pack";
                host.sendRaid(new RaidEditPacket(RaidEditPacket.Action.DELETE_PACK, d.id, null, false, d.edited));
            }
        });
    }

    /** The raid kit editor's rows under the slots and the browser: name and icon, description, price and currency, on/off; its keys. */
    private void raidSettings(GuiGraphics g, int x, int y, Kit d, int mx, int my) {
        Font font = host.font();
        boolean edit = host.canEdit();
        inset(g, x + SLOT_X, y + SET_Y, W - 16, 64);
        int lx = x + 14;
        small(g, tr("name"), lx, y + 151, MUTED);
        inset(g, x + 56, y + 148, 92, 12);
        if (isNew) {
            small(g, Component.literal(CashMachine.cut(font, slug(nameBox.getValue()), (int) (44 / 0.75f))), x + 152, y + 151, 0x6B7385);
        }
        small(g, tr("icon"), x + 200, y + 151, MUTED);
        int cx = x + 226;
        cx += chip(g, cx, y + 148, tr("v.first_slot"), d.icon.isEmpty() && !pickingIcon, edit, mx, my, () -> {
            d.icon = ItemStack.EMPTY;
            pickingIcon = false;
        });
        cx += chip(g, cx, y + 148, tr("v.pick"), pickingIcon, edit, mx, my, () -> pickingIcon = !pickingIcon);
        if (!d.icon.isEmpty()) {
            g.renderItem(d.icon, cx + 2, y + 146);
        }
        small(g, tr("describe"), lx, y + 166, MUTED);
        inset(g, x + 56, y + 163, 276, 12);
        small(g, tr("price"), lx, y + 181, MUTED);
        inset(g, x + 56, y + 178, 46, 12);
        cx = x + 106;
        cx += chip(g, cx, y + 178, tr("raid.pieces"), !raidCoins, edit, mx, my, () -> raidCoins = false);
        chip(g, cx, y + 178, tr("raid.coins"), raidCoins, edit, mx, my, () -> raidCoins = true);
        small(g, tr(raidCoins ? "raid.coins_hint" : "raid.pieces_hint"), x + 190, y + 181, 0x6B7385);
        small(g, tr("enabled"), lx, y + 196, MUTED);
        cx = x + 56;
        cx += chip(g, cx, y + 193, tr("v.on"), d.enabled, edit, mx, my, () -> d.enabled = true);
        chip(g, cx, y + 193, tr("v.off"), !d.enabled, edit, mx, my, () -> d.enabled = false);
        if (!isNew) {
            small(g, tr("raid.waiting", raidWaiting.getOrDefault(d.id, 0)), x + 150, y + 196, MUTED);
        }
        int ky = y + RAID_KEY_Y;
        key(g, x + SLOT_X, ky, 62, KEY_H, tr("k.save"), edit, VIO, mx, my, this::save);
        key(g, x + SLOT_X + 66, ky, 62, KEY_H, tr(arming("delete") ? "k.sure" : "k.delete"), edit && !isNew, BAD, mx, my, () -> {
            if (!(pendingSave != null && System.currentTimeMillis() - pendingSince < 5_000) && confirmed("delete")) {
                askedFromList = false;
                raidAsked = "kit";
                host.sendRaid(new RaidEditPacket(RaidEditPacket.Action.DELETE_KIT, d.id, null, false, d.edited));
            }
        });
        key(g, x + W - 8 - 62, ky, 62, KEY_H, tr("k.close"), true, MUTED | 0xFF000000, mx, my, this::closeEditor);
    }

    private void setNamespace(String n) {
        namespace = n;
        namespaceChanged = true;
        browseScroll = 0;
    }

    /** A row of toggling chips: the "none" chip, every known value, the draft's own extra values, and + for typing one. */
    private void chips(GuiGraphics g, int x, int y, Component noneLabel, List<String> chosen, List<String> known, Adding kind, boolean edit, int mx, int my) {
        int cx = x;
        cx += chip(g, cx, y, noneLabel, chosen.isEmpty(), edit, mx, my, chosen::clear);
        List<String> all = new ArrayList<>(known);
        for (String c : chosen) {
            if (!all.contains(c)) {
                all.add(c);
            }
        }
        int limit = left + W - 12 - 66; // room left for the + chip or the 62-wide box it opens
        for (String v : all) {
            Component label = Component.literal(v.length() > 12 ? v.substring(0, 11) + "…" : v);
            int w = smallWidth(label) + 11;
            if (cx + w > limit) {
                break;
            }
            cx += chip(g, cx, y, label, chosen.contains(v), edit, mx, my, () -> {
                if (!chosen.remove(v)) {
                    chosen.add(v);
                }
            });
        }
        if (adding == kind) {
            inset(g, cx, y, 62, 12);
            addBox.setX(cx + 2);
            addBox.setY(y + 2);
            addBox.visible = addBox.active = true;
        } else {
            chip(g, cx, y, tr("v.add"), false, edit, mx, my, () -> {
                adding = kind;
                addBox.setValue("");
                addBox.visible = addBox.active = true;
                addBox.setFocused(true);
            });
        }
    }

    /** RankUp's ladder as rising steps; the chosen step and every step above it are lit. */
    private void ladder(GuiGraphics g, int x, int y, Kit d, boolean edit, int mx, int my) {
        int n = ranks.size();
        int chosen = -1;
        for (int i = 0; i < n; i++) {
            if (d.ranks.contains(ranks.get(i))) {
                chosen = i;
                break;
            }
        }
        int cx = x;
        cx += chip(g, cx, y + 8, tr("v.anyone"), d.ranks.isEmpty(), edit, mx, my, d.ranks::clear);
        cx += 4;
        int stepW = Math.max(10, Math.min(22, (left + W - 120 - cx) / Math.max(1, n)));
        String hoverName = null;
        for (int i = 0; i < n; i++) {
            int sh = 6 + (14 * (i + 1)) / Math.max(1, n), sx = cx + i * (stepW + 2), sy = y + 20 - sh;
            boolean lit = chosen >= 0 && i >= chosen, hover = over(mx, my, sx, sy, stepW, sh);
            g.fill(sx, sy, sx + stepW, y + 20, lit ? (i == chosen ? GOLD : 0xFFB89A3A) : hover ? MUTED | 0xFF000000 : DIM);
            if (hover) {
                hoverName = ranks.get(i);
            }
            final int step = i;
            if (edit) {
                hits.add(new Hit(sx, sy, stepW, sh, () -> {
                    d.ranks.clear();
                    if (step != chosenIndex(d)) {
                        d.ranks.addAll(ranks.subList(step, ranks.size()));
                    }
                }));
            }
        }
        int tx = cx + n * (stepW + 2) + 6;
        if (hoverName != null) {
            small(g, Component.literal(hoverName), tx, y + 4, TEXT);
        } else if (chosen >= 0) {
            small(g, tr("v.and_up", ranks.get(chosen)), tx, y + 4, GOLD & 0xFFFFFF);
        }
        small(g, tr("ladder_hint"), tx, y + 13, MUTED);
    }

    private int chosenIndex(Kit d) {
        for (int i = 0; i < ranks.size(); i++) {
            if (d.ranks.contains(ranks.get(i))) {
                return i;
            }
        }
        return -1;
    }

}
