package com.mrgregles.bsp_core.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mrgregles.bsp_core.BSPCore;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The still parts of a machine, built once and kept on the graphics card, so a renderer sends only what moves each frame. A mesh is
 * kept per state ({@code K}: everything the still parts depend on, the light included) and shared by every machine in that state.
 * Two meshes a state: the parts that never change, and the lit parts that all pulse together, drawn at the pulse's brightness.
 *
 * <p>Drawn on the spot through the block cutout layer, the one {@link MachineKit} uses, so it looks the same. Only while the world's
 * block entities are being drawn and no shader pack is on ({@link #usable}): a pack replaces the shaders and lays vertices out its own
 * way, and a machine drawn on a screen has its own matrices. Otherwise the renderer draws everything itself, as it always did.
 */
public final class StoredMeshes<K> {
    /** The states kept at most, unless a set says otherwise; the one unused longest goes first. */
    private static final int KEPT = 128;
    private static final List<StoredMeshes<?>> ALL = new ArrayList<>();
    private static BufferBuilder builder;
    private static boolean inWorldPass;
    /** The camera's turn this frame. */
    private static final Matrix4f VIEW = new Matrix4f();

    private record Meshes(@Nullable VertexBuffer still, @Nullable VertexBuffer lit, Map<RenderType, VertexBuffer> layers) {
        Meshes(@Nullable VertexBuffer still, @Nullable VertexBuffer lit) {
            this(still, lit, Map.of());
        }

        void close() {
            layers.values().forEach(VertexBuffer::close);
            if (still != null) {
                still.close();
            }
            if (lit != null) {
                lit.close();
            }
        }
    }

    private final Map<K, Meshes> kept = new LinkedHashMap<>(16, 0.75f, true);
    private final int limit;

    public StoredMeshes() {
        this(KEPT);
    }

    private StoredMeshes(int limit) {
        this.limit = limit;
        ALL.add(this);
    }

    /** Whether meshes may be drawn right now. */
    public static boolean usable() {
        return inWorldPass && !BlockShells.shaderPackInUse();
    }

    /**
     * Draws the meshes of {@code key} at the current pose, first making them if needed: {@code still} and {@code lit} draw into the
     * buffers they are given, in the pose's own units and without a pose. The lit mesh is drawn at {@code brightness} (0 to 1).
     */
    public void draw(K key, PoseStack pose, float brightness, Consumer<MultiBufferSource> still, Consumer<MultiBufferSource> lit) {
        Meshes m = kept.get(key);
        if (m == null) {
            m = new Meshes(build(still), build(lit));
            keep(key, m);
        }
        RenderType layer = RenderType.cutout();
        layer.setupRenderState();
        Matrix4f model = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()), projection = RenderSystem.getProjectionMatrix();
        ShaderInstance shader = RenderSystem.getShader();
        if (m.still != null) {
            m.still.bind();
            m.still.drawWithShader(model, projection, shader);
        }
        if (m.lit != null) {
            RenderSystem.setShaderColor(brightness, brightness, brightness, 1f);
            m.lit.bind();
            m.lit.drawWithShader(model, projection, shader);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
        VertexBuffer.unbind();
        layer.clearRenderState();
    }

    /** One builder a layer while a mesh is made, kept: a BufferBuilder's native memory is never given back. */
    private static final List<BufferBuilder> LAYER_BUILDERS = new ArrayList<>();

    /**
     * Like {@link #draw}, for parts drawn through any layers (skinned metal, glows, faces, words): one mesh a layer, drawn in the order
     * the layers were first asked for. {@code key} must name everything the parts depend on.
     *
     * <p>The entity layers shade a face by the way it looks and measure fog through the camera's turn, both for vertices already turned
     * by the camera. A stored mesh is not turned yet, so while it draws the two lights are turned the other way round, into the
     * machine's own frame, and the camera's turn is left out of the fog (as {@link BlockShells#begin} does).
     */
    public void drawLayers(K key, PoseStack at, Consumer<MultiBufferSource> parts) {
        Meshes m = kept.get(key);
        if (m == null) {
            m = new Meshes(null, null, buildLayers(parts));
            keep(key, m);
        }
        Matrix4f model = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(at.last().pose()), projection = RenderSystem.getProjectionMatrix();
        Matrix3f turn = new Matrix3f(VIEW).transpose().mul(at.last().normal()).transpose();
        Matrix3f fog = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
        BlockShells.setLevelLights(new Matrix4f(turn));
        RenderSystem.setInverseViewRotationMatrix(new Matrix3f());
        m.layers.forEach((layer, mesh) -> {
            layer.setupRenderState();
            mesh.bind();
            mesh.drawWithShader(model, projection, RenderSystem.getShader());
            layer.clearRenderState();
        });
        VertexBuffer.unbind();
        RenderSystem.setInverseViewRotationMatrix(fog);
        BlockShells.setLevelLights(VIEW);
    }

    private static Map<RenderType, VertexBuffer> buildLayers(Consumer<MultiBufferSource> parts) {
        Map<RenderType, BufferBuilder> open = new LinkedHashMap<>();
        parts.accept(layer -> open.computeIfAbsent(layer, l -> {
            if (open.size() == LAYER_BUILDERS.size()) {
                LAYER_BUILDERS.add(new BufferBuilder(1 << 14));
            }
            BufferBuilder b = LAYER_BUILDERS.get(open.size());
            b.begin(l.mode(), l.format());
            return b;
        }));
        Map<RenderType, VertexBuffer> out = new LinkedHashMap<>();
        open.forEach((layer, b) -> {
            VertexBuffer vb = upload(b);
            if (vb != null) {
                out.put(layer, vb);
            }
        });
        return out;
    }

    private void keep(K key, Meshes m) {
        kept.put(key, m);
        if (kept.size() > limit) {
            Iterator<Meshes> oldest = kept.values().iterator();
            oldest.next().close();
            oldest.remove();
        }
    }

    private static final StoredMeshes<Long> BY_CONTENT = new StoredMeshes<>();

    /** Draws the still parts with this fingerprint at a machine's place as the camera sees it, making them if they are new. */
    static void drawByContent(long fingerprint, PoseStack at, Consumer<MultiBufferSource> parts) {
        BY_CONTENT.draw(fingerprint, at, 1f, parts, none -> {});
    }

    /** The places each mesh is wanted at this frame, by mesh. */
    private static final Map<VertexBuffer, List<Matrix4f>> QUEUE = new LinkedHashMap<>();

    /**
     * Like {@link #drawByContent}, but drawn once every block entity has been through, all machines together: the layer is set up once
     * and a mesh is bound once however many machines share it. For a crowd of small machines that set-up is most of the cost. Not for
     * a machine with glass of its own, which has to be drawn over its still parts.
     */
    static void queueByContent(long fingerprint, PoseStack at, Consumer<MultiBufferSource> parts) {
        Meshes m = BY_CONTENT.kept.get(fingerprint);
        if (m == null) {
            m = new Meshes(build(parts), null);
            BY_CONTENT.keep(fingerprint, m);
        }
        if (m.still != null) {
            QUEUE.computeIfAbsent(m.still, k -> new ArrayList<>()).add(new Matrix4f(at.last().pose()));
        }
    }

    /**
     * To be called before anything see-through is sent while block entities draw: what is waiting goes on screen first, or a machine
     * standing behind the glass would be painted over it.
     */
    static void beforeGlass() {
        drawQueue();
        drawPieces(PIECES_WAITING);
    }

    private static void drawQueue() {
        if (QUEUE.isEmpty()) {
            return;
        }
        RenderType layer = RenderType.cutout();
        layer.setupRenderState();
        ShaderInstance shader = RenderSystem.getShader();
        Matrix4f view = RenderSystem.getModelViewMatrix(), projection = RenderSystem.getProjectionMatrix(), model = new Matrix4f();
        QUEUE.forEach((mesh, places) -> {
            if (mesh.isInvalid()) {
                return; // thrown out this very frame to make room: it is made again next frame
            }
            mesh.bind();
            mesh.drawWithShader(model.set(view).mul(places.get(0)), projection, shader);
            if (places.size() > 1 && shader.MODEL_VIEW_MATRIX != null) {
                shader.apply(); // everything else stays as the first draw set it
                for (int i = 1; i < places.size(); i++) {
                    shader.MODEL_VIEW_MATRIX.set(model.set(view).mul(places.get(i)));
                    shader.MODEL_VIEW_MATRIX.upload();
                    mesh.draw();
                }
                shader.clear();
            }
        });
        VertexBuffer.unbind();
        layer.clearRenderState();
        QUEUE.clear();
    }

    /** A piece that turns or slides as a whole (a ring, a gyro, a beam), in one layer and light. {@code piece} is compared as an object. */
    private record PieceKey(Object piece, RenderType layer, int light) {}

    /** Where a piece stands this frame as the camera sees it, the turn its lights are given in, and how strongly it shows. */
    private record Placed(Matrix4f at, Matrix3f turn, float strength) {}

    /** Many small pieces, each in every light it stands in: more are kept than whole machines. */
    private static final StoredMeshes<PieceKey> PIECES = new StoredMeshes<>(1024);
    private static final Map<RenderType, Map<VertexBuffer, List<Placed>>> PIECES_WAITING = new LinkedHashMap<>(), SEE_THROUGH_WAITING = new LinkedHashMap<>();
    private static final Map<RenderType, List<Consumer<MultiBufferSource>>> LAST = new LinkedHashMap<>();

    /**
     * Draws a piece that moves as a whole at the current pose, once every block entity has been through: all pieces of a layer
     * together, each mesh bound once however many stand about. See-through pieces go after everything solid. {@code parts} draws the
     * piece without a pose, once; {@code strength} is multiplied into its colour's alpha. Only while {@link #usable}.
     */
    public static void queuePiece(Object piece, RenderType layer, boolean seeThrough, int light, PoseStack at, float strength, Consumer<MultiBufferSource> parts) {
        PieceKey key = new PieceKey(piece, layer, light);
        Meshes m = PIECES.kept.get(key);
        if (m == null) {
            m = new Meshes(null, null, buildLayers(parts));
            PIECES.keep(key, m);
        }
        VertexBuffer mesh = m.layers.get(layer);
        if (mesh != null) {
            Matrix3f turn = new Matrix3f(VIEW).transpose().mul(at.last().normal()).transpose();
            (seeThrough ? SEE_THROUGH_WAITING : PIECES_WAITING).computeIfAbsent(layer, k -> new LinkedHashMap<>())
                    .computeIfAbsent(mesh, k -> new ArrayList<>()).add(new Placed(new Matrix4f(at.last().pose()), turn, strength));
        }
    }

    /** Whether the world's block entities are being drawn right now, with or without a shader pack (not its shadow pass). */
    public static boolean inWorldPass() {
        return inWorldPass;
    }

    /**
     * Has {@code draw} send see-through faces of {@code layer} once every block entity has been through, after everything solid, or
     * a screen or machine behind them would be painted over them. Only while {@link #inWorldPass}.
     */
    public static void last(RenderType layer, Consumer<MultiBufferSource> draw) {
        LAST.computeIfAbsent(layer, k -> new ArrayList<>()).add(draw);
    }

    /** The lights and the fog are measured in the piece's own frame, as in {@link #drawLayers}. */
    private static void drawPieces(Map<RenderType, Map<VertexBuffer, List<Placed>>> waiting) {
        if (waiting.isEmpty()) {
            return;
        }
        Matrix4f view = RenderSystem.getModelViewMatrix(), projection = RenderSystem.getProjectionMatrix(), model = new Matrix4f();
        Matrix3f fog = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
        RenderSystem.setInverseViewRotationMatrix(new Matrix3f());
        waiting.forEach((layer, meshes) -> {
            layer.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            boolean lit = shader.LIGHT0_DIRECTION != null && shader.LIGHT1_DIRECTION != null;
            meshes.forEach((mesh, places) -> {
                if (mesh.isInvalid()) {
                    return; // thrown out this very frame to make room: it is made again next frame
                }
                mesh.bind();
                for (int i = 0; i < places.size(); i++) {
                    Placed p = places.get(i);
                    if (lit) {
                        BlockShells.setLevelLights(new Matrix4f(p.turn));
                    }
                    model.set(view).mul(p.at);
                    if (i == 0) {
                        RenderSystem.setShaderColor(1f, 1f, 1f, p.strength);
                        mesh.drawWithShader(model, projection, shader);
                        shader.apply(); // everything not set below stays as the first draw set it
                        continue;
                    }
                    if (lit) {
                        RenderSystem.setupShaderLights(shader);
                        shader.LIGHT0_DIRECTION.upload();
                        shader.LIGHT1_DIRECTION.upload();
                    }
                    if (shader.COLOR_MODULATOR != null) {
                        shader.COLOR_MODULATOR.set(1f, 1f, 1f, p.strength);
                        shader.COLOR_MODULATOR.upload();
                    }
                    if (shader.MODEL_VIEW_MATRIX != null) {
                        shader.MODEL_VIEW_MATRIX.set(model);
                        shader.MODEL_VIEW_MATRIX.upload();
                    }
                    mesh.draw();
                }
                shader.clear();
            });
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            layer.clearRenderState();
        });
        VertexBuffer.unbind();
        RenderSystem.setInverseViewRotationMatrix(fog);
        BlockShells.setLevelLights(VIEW);
        waiting.clear();
    }

    private static void drawSeeThrough() {
        drawPieces(SEE_THROUGH_WAITING);
        if (!LAST.isEmpty()) {
            MultiBufferSource.BufferSource buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
            LAST.forEach((layer, draws) -> {
                draws.forEach(d -> d.accept(buffers));
                buffers.endBatch(layer);
            });
            LAST.clear();
        }
    }

    @Nullable
    private static VertexBuffer build(Consumer<MultiBufferSource> parts) {
        if (builder == null) {
            builder = new BufferBuilder(1 << 16); // one, kept: a BufferBuilder's native memory is never given back
        }
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        parts.accept(type -> builder);
        return upload(builder);
    }

    @Nullable
    private static VertexBuffer upload(BufferBuilder from) {
        BufferBuilder.RenderedBuffer rendered = from.end();
        if (rendered.drawState().vertexCount() == 0) {
            rendered.release();
            return null;
        }
        VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vb.bind();
        vb.upload(rendered);
        VertexBuffer.unbind();
        return vb;
    }

    private void clear() {
        kept.values().forEach(Meshes::close);
        kept.clear();
    }

    @Mod.EventBusSubscriber(modid = BSPCore.MODID, value = Dist.CLIENT)
    public static final class WorldPass {
        private WorldPass() {}

        /** The world's block entities are drawn between these two stages. */
        @SubscribeEvent
        public static void onStage(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                inWorldPass = true;
                VIEW.set(event.getPoseStack().last().pose());
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                drawQueue();
                drawPieces(PIECES_WAITING);
                drawSeeThrough();
                inWorldPass = false;
            }
        }
    }

    @Mod.EventBusSubscriber(modid = BSPCore.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Reload {
        private Reload() {}

        /** The textures were put together again (a resource pack): the kept meshes point at the old places. */
        @SubscribeEvent
        public static void onStitched(TextureStitchEvent.Post event) {
            RenderSystem.recordRenderCall(() -> ALL.forEach(StoredMeshes::clear));
        }
    }
}
