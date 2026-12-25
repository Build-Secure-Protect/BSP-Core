package com.mrgregles.bsp_core.client.relocation;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.relocation.machine.PartJoins;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.RenderTypeHelper;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * A Base Teleporter block's look (RL-13b1), built in code ({@link PartShapes}) and wrapped round its block model. What touches each
 * side ({@link PartJoins}) is read where the block is drawn, so placed parts share one casing and same-kind parts join inside; the quads
 * are made once per joins and facing and kept. Glass goes to the translucent layer. The core's two halves each take the quads whose
 * centre lies in them; its item shows the whole core at half size. Items show a part standing alone.
 */
public class RelocationPartModel extends BakedModelWrapper<BakedModel> {
    public enum Half { WHOLE, LOWER, UPPER, ITEM }

    private static final ModelProperty<Integer> JOINS = new ModelProperty<>();
    private static final ChunkRenderTypeSet LAYERS = ChunkRenderTypeSet.of(RenderType.cutout(), RenderType.translucent());

    private final BiConsumer<Geo, PartShapes.Joins> shape;
    private final Half half;
    private final Map<Integer, Geo> cache = new ConcurrentHashMap<>();

    private final boolean item;

    public RelocationPartModel(BakedModel original, BiConsumer<Geo, PartShapes.Joins> shape, Half half) {
        this(original, shape, half, false);
    }

    /** {@code item}: an item's model, which draws the moving parts still in place. */
    public RelocationPartModel(BakedModel original, BiConsumer<Geo, PartShapes.Joins> shape, Half half, boolean item) {
        super(original);
        this.shape = shape;
        this.half = half;
        this.item = item;
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(name.contains(":") ? new ResourceLocation(name) : new ResourceLocation(BSPCore.MODID, "block/relocation/" + name));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data.derive().with(JOINS, PartJoins.of(level, pos)).build();
    }

    /** What else the shape needs from the state: a trigger's signal, an input port's type, the armour's shape (ordinal times two, plus one when low). */
    private static int extra(@Nullable BlockState state) {
        if (state == null) {
            return 0;
        }
        if (state.hasProperty(BlockStateProperties.POWER)) {
            return state.getValue(BlockStateProperties.POWER);
        }
        if (state.hasProperty(com.mrgregles.bsp_core.relocation.machine.InputPortBlock.TYPE)) {
            return state.getValue(com.mrgregles.bsp_core.relocation.machine.InputPortBlock.TYPE).ordinal();
        }
        if (state.hasProperty(com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.SHAPE)) {
            return state.getValue(com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.SHAPE).ordinal() * 2
                    + (state.getValue(com.mrgregles.bsp_core.relocation.machine.RelocationArmourBlock.LOW) ? 1 : 0);
        }
        return 0;
    }

    private static int quarters(@Nullable BlockState state) {
        if (state == null || !state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return 0;
        }
        return switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    private Geo built(int joins, int q, int extra) {
        return cache.computeIfAbsent((joins << 6) | (extra << 2) | q, k -> {
            Geo g = new Geo(RelocationPartModel::sprite);
            switch (half) {
                case LOWER -> g.keep = c -> c[1] < 16;
                case UPPER -> {
                    g.translate(0, -16, 0);
                    g.keep = c -> c[1] >= 0;
                }
                case ITEM -> g.translate(4, 0, 4).scale(.5f);
                default -> {
                }
            }
            g.turn(q);
            shape.accept(g, new PartShapes.Joins(joins, q, extra, half == Half.ITEM || (half == Half.WHOLE && item)));
            return g;
        });
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        if (side != null) {
            return List.of();
        }
        Integer joins = data.get(JOINS);
        Geo g = built(joins == null ? 0 : joins, quarters(state), extra(state));
        if (type == null) {
            List<BakedQuad> all = new ArrayList<>(g.solid);
            all.addAll(g.glass);
            return all;
        }
        return type == RenderType.translucent() ? g.glass : type == RenderType.cutout() ? g.solid : List.of();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        return getQuads(state, side, rand, ModelData.EMPTY, null);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return LAYERS;
    }

    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
        return List.of(RenderTypeHelper.getEntityRenderType(RenderType.translucent(), fabulous));
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return List.of(this);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return false;
    }

    /** Which half of the core a block state draws. */
    public static Half halfOf(BlockState state) {
        return state.getBlock() instanceof RelocationCoreBlock ? (state.getValue(RelocationCoreBlock.HALF) == DoubleBlockHalf.UPPER ? Half.UPPER : Half.LOWER) : Half.WHOLE;
    }
}
