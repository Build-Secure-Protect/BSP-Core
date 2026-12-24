package com.mrgregles.bsp_core.score;

import com.mrgregles.bsp_core.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * One Score Screen panel. Every panel can hold settings, but only those of the screen's bottom-left
 * panel are used: it draws the whole joined screen.
 */
public class ScoreScreenBlockEntity extends BlockEntity {
    public static final int MODE_BOARD = 0, MODE_RULES = 1, MODE_PRIZES = 2, MODE_PAGE = 3, MODE_ROTATE = 4, MODES = 5;
    public static final int LAYOUT_LIST = 0, LAYOUT_PODIUM = 1, LAYOUT_SPOTLIGHT = 2, FONTS = 3, TITLE_MAX = 28;
    /**
     * How another mod's board is drawn: rows with icon, text and value; tiles with the value large; a column beside the leaderboard;
     * or Most Wanted, the board's first line large at the left and the rest listed beside it.
     */
    public static final int LOOK_LEDGER = 0, LOOK_TILES = 1, LOOK_SIDE = 2, LOOK_SPOTLIGHT = 3, LOOKS = 4;
    /** Page ids in a rotation, beside a registered board's {@code namespace:path}. */
    public static final String PAGE_SCOREBOARD = "scoreboard", PAGE_RULES = "rules", PAGE_PRIZES = "prizes";
    /** The VIPs board's id. Unlike other boards it is not in the default rotation: it joins a rotation only where an admin ticks it. */
    public static final String PAGE_VIPS = "bsp_core:vips";

    /** Whether a registered board joins the rotation of a screen whose pages were never chosen. */
    public static boolean inDefaultRotation(String boardId) {
        return !PAGE_VIPS.equals(boardId);
    }
    public static final int ROTATE_MIN = 5, ROTATE_MAX = 120, BOARD_ID_MAX = 128;

    /** Longest VIPs board message (top and bottom), link label and link address, in characters. */
    public static final int VIP_TEXT_MAX = 80, LINK_LABEL_MAX = 24, LINK_MAX = 200;

    /**
     * What an admin wrote for the VIPs board on this screen: the message on the banner at the top, the message at the bottom, the
     * support key's label and the address it opens ("" for none). {@code &} colour codes are kept as typed and drawn as colours.
     */
    public record VipTexts(String top, String bottom, String label, String link) {
        public static final VipTexts NONE = new VipTexts("", "", "", "");
    }

    private VipTexts vip = VipTexts.NONE;
    private int mode = MODE_BOARD, layout = LAYOUT_LIST, font, size = 100, speed = 40, look = LOOK_LEDGER, rotateSeconds = 10;
    private String title = "TOTEM LEADERBOARD", boardId = "";
    private List<String> pages = new ArrayList<>();

    public ScoreScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SCORE_SCREEN.get(), pos, state);
    }

    public int mode() {
        return mode;
    }

    public int layout() {
        return layout;
    }

    public int font() {
        return font;
    }

    /** Text size in percent, 60 to 160. */
    public int size() {
        return size;
    }

    /** Scroll speed, 0 (still) to 100. */
    public int speed() {
        return speed;
    }

    public String title() {
        return title;
    }

    /** The registered board shown in the Board mode, as {@code namespace:path}; "" for none. */
    public String boardId() {
        return boardId;
    }

    public int look() {
        return look;
    }

    /** Seconds a page stays in the rotation. */
    public int rotateSeconds() {
        return rotateSeconds;
    }

    /** The pages of the rotation in order; empty means the default: the scoreboard, then every registered board. */
    public List<String> pages() {
        return pages;
    }

    /** The VIPs board texts of this screen. */
    public VipTexts vip() {
        return vip;
    }

    /**
     * Whether {@code link} may be the support key's address: empty (no key), or an {@code http} or {@code https} address with a
     * host, at most {@link #LINK_MAX} plain ASCII characters (no spaces). Checked here when an admin saves and on the client before opening it.
     */
    public static boolean validLink(String link) {
        if (link == null) {
            return false;
        }
        if (link.isEmpty()) {
            return true;
        }
        if (link.length() > LINK_MAX) {
            return false;
        }
        for (int i = 0; i < link.length(); i++) {
            char c = link.charAt(i);
            if (c <= ' ' || c > '~') {
                return false; // plain ASCII only: no spaces, and no invisible or look-alike characters that would disguise the address in the prompt
            }
        }
        try {
            java.net.URI uri = new java.net.URI(link);
            String scheme = uri.getScheme();
            return scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    && uri.getHost() != null && !uri.getHost().isEmpty() && uri.getRawUserInfo() == null;
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    /** A text as stored: no control characters or section signs (colours are written with {@code &}), ends trimmed, cut to {@code max}. */
    public static String cleanText(String s, int max) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 32 && c != 127 && c != '\u00A7') {
                b.append(c);
            }
        }
        String t = b.toString().strip();
        return t.length() > max ? t.substring(0, max).strip() : t;
    }

    /**
     * New VIPs board texts, kept as {@link #cleanText cleaned}. A link that is not {@link #validLink valid} is ignored and the
     * screen keeps the link it had; true when the link was taken.
     */
    private boolean setVip(VipTexts texts) {
        String link = texts.link() == null ? "" : texts.link().strip();
        boolean ok = validLink(link);
        vip = new VipTexts(cleanText(texts.top(), VIP_TEXT_MAX), cleanText(texts.bottom(), VIP_TEXT_MAX), cleanText(texts.label(), LINK_LABEL_MAX),
                ok ? link : vip.link());
        return ok;
    }

    /** All settings at once, the VIPs board texts too; true when the link was taken (see {@link #setVip}). */
    public boolean configure(int mode, int layout, int font, int size, int speed, String title, String boardId, int look, int rotateSeconds, List<String> pages, VipTexts texts) {
        boolean ok = setVip(texts);
        configure(mode, layout, font, size, speed, title, boardId, look, rotateSeconds, pages);
        return ok;
    }

    public void configure(int mode, int layout, int font, int size, int speed, String title) {
        configure(mode, layout, font, size, speed, title, boardId, look, rotateSeconds, pages);
    }

    public void configure(int mode, int layout, int font, int size, int speed, String title, String boardId, int look, int rotateSeconds, List<String> pages) {
        this.mode = Mth.clamp(mode, 0, MODES - 1);
        this.layout = Mth.clamp(layout, 0, 2);
        this.font = Mth.clamp(font, 0, FONTS - 1);
        this.size = Mth.clamp(size, 60, 160);
        this.speed = Mth.clamp(speed, 0, 100);
        this.title = title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX) : title;
        this.boardId = boardId == null ? "" : boardId.length() > BOARD_ID_MAX ? boardId.substring(0, BOARD_ID_MAX) : boardId;
        this.look = Mth.clamp(look, 0, LOOKS - 1);
        this.rotateSeconds = Mth.clamp(rotateSeconds, ROTATE_MIN, ROTATE_MAX);
        List<String> clean = new ArrayList<>();
        for (String p : pages) {
            if (p != null && !p.isEmpty() && p.length() <= BOARD_ID_MAX && !clean.contains(p) && clean.size() < 16) {
                clean.add(p);
            }
        }
        this.pages = clean;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /**
     * The joined screen is drawn by its bottom-left panel (as seen from the front) and reaches up to {@link ScoreScreenBlock#MAX_W}
     * panels to the right and {@link ScoreScreenBlock#MAX_H} up: the largest screen this panel could be the corner of. Kept per
     * facing: it is asked for every frame.
     */
    private AABB renderBox;
    private net.minecraft.core.Direction renderBoxFacing;

    @Override
    public AABB getRenderBoundingBox() {
        net.minecraft.core.Direction facing = getBlockState().hasProperty(ScoreScreenBlock.FACING) ? getBlockState().getValue(ScoreScreenBlock.FACING) : net.minecraft.core.Direction.NORTH;
        if (renderBox == null || renderBoxFacing != facing) {
            renderBoxFacing = facing;
            net.minecraft.core.Direction right = ScoreScreenBlock.right(facing);
            renderBox = new AABB(worldPosition).expandTowards(right.getStepX() * (ScoreScreenBlock.MAX_W - 1), ScoreScreenBlock.MAX_H - 1, right.getStepZ() * (ScoreScreenBlock.MAX_W - 1))
                    .inflate(0.25);
        }
        return renderBox;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Mode", mode);
        tag.putInt("Layout", layout);
        tag.putInt("Font", font);
        tag.putInt("Size", size);
        tag.putInt("Speed", speed);
        tag.putString("Title", title);
        tag.putString("Board", boardId);
        tag.putInt("Look", look);
        tag.putInt("Rotate", rotateSeconds);
        ListTag list = new ListTag();
        for (String p : pages) {
            list.add(StringTag.valueOf(p));
        }
        tag.put("Pages", list);
        tag.putString("VipTop", vip.top());
        tag.putString("VipBottom", vip.bottom());
        tag.putString("VipLabel", vip.label());
        tag.putString("VipLink", vip.link());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Title")) {
            mode = tag.getInt("Mode");
            layout = tag.getInt("Layout");
            font = tag.getInt("Font");
            size = Mth.clamp(tag.getInt("Size"), 60, 160);
            speed = tag.getInt("Speed");
            title = tag.getString("Title");
            boardId = tag.getString("Board");
            look = Mth.clamp(tag.getInt("Look"), 0, LOOKS - 1);
            rotateSeconds = tag.contains("Rotate") ? Mth.clamp(tag.getInt("Rotate"), ROTATE_MIN, ROTATE_MAX) : 10;
            pages = new ArrayList<>();
            for (Tag t : tag.getList("Pages", Tag.TAG_STRING)) {
                pages.add(t.getAsString());
            }
            String link = tag.getString("VipLink");
            vip = new VipTexts(cleanText(tag.getString("VipTop"), VIP_TEXT_MAX), cleanText(tag.getString("VipBottom"), VIP_TEXT_MAX),
                    cleanText(tag.getString("VipLabel"), LINK_LABEL_MAX), validLink(link) ? link : "");
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
