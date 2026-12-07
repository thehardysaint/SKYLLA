package com.hardysaint.skylla.client.gui;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Batched 2D GUI render types for Minecraft 1.20.1 (which lacks {@code RenderType.guiTextured}).
 *
 * <p>Unlike vanilla {@code GuiGraphics.blit} ({@code POSITION_TEX} + global shader color + immediate
 * draw per sprite) and {@code GuiGraphics.fill} (flushes on every call when unmanaged), these use
 * per-vertex ARGB with bilinear filtering and no back-face culling, so hundreds of tinted glows,
 * rotated halos, lines, beziers, and atlas icons batch into a handful of draw calls without touching
 * {@code RenderSystem.setShaderColor} or flushing {@code GuiGraphics}.</p>
 *
 * <p>Note: {@code RenderStateShard.TRANSLUCENT_TRANSPARENCY} etc. are {@code protected} on
 * {@code RenderType} in 1.20.1, so we construct fresh public state shards with identical GL state.</p>
 */
public final class SkyllaRenderTypes {
    private static final RenderStateShard.TransparencyStateShard TRANSLUCENT =
            new RenderStateShard.TransparencyStateShard("skylla_translucent", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(
                        GlStateManager.SourceFactor.SRC_ALPHA,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            }, () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    private static final RenderStateShard.TransparencyStateShard ADDITIVE =
            new RenderStateShard.TransparencyStateShard("skylla_additive", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(
                        GlStateManager.SourceFactor.SRC_ALPHA,
                        GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ONE,
                        GlStateManager.DestFactor.ONE);
            }, () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    private static final RenderStateShard.DepthTestStateShard LEQUAL_DEPTH =
            new RenderStateShard.DepthTestStateShard("lequal", GL11.GL_LEQUAL);
    private static final RenderStateShard.CullStateShard NO_CULL_SHARD =
            new RenderStateShard.CullStateShard(false);
    /** Match vanilla RenderType.gui()/text(): 2D GUI layers test depth but must never write into the depth buffer. */
    private static final RenderStateShard.WriteMaskStateShard COLOR_WRITE =
            new RenderStateShard.WriteMaskStateShard(true, false);

    private static final RenderStateShard.ShaderStateShard POSITION_COLOR_TEX_SHADER =
            new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorTexShader);

    /**
     * Unculled batched equivalent of {@code RenderType.gui()}. Vanilla {@code GuiGraphics.fill} flushes
     * whenever unmanaged and culls back-facing quads; direct emission into this type never flushes
     * mid-pass and never drops quads regardless of segment direction.
     */
    public static final RenderType SOLID = RenderType.create(
            "skylla_gui_solid",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            4096,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(TRANSLUCENT)
                    .setDepthTestState(LEQUAL_DEPTH)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL_SHARD)
                    .createCompositeState(false));

    private static final Map<ResourceLocation, RenderType> TRANSLUCENT_LINEAR = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, RenderType> ADDITIVE_LINEAR = new ConcurrentHashMap<>();

    private SkyllaRenderTypes() {
    }

    /** Alpha-blended, bilinear-filtered textured GUI quads (icons, discs, rings, veils, vignettes). */
    public static RenderType texturedLinear(final ResourceLocation texture) {
        return TRANSLUCENT_LINEAR.computeIfAbsent(texture, loc -> RenderType.create(
                "skylla_gui_tex_linear",
                DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,
                2048,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(loc, true, false))
                        .setTransparencyState(TRANSLUCENT)
                        .setDepthTestState(LEQUAL_DEPTH)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL_SHARD)
                        .createCompositeState(false)));
    }

    /**
     * Additive (SRC_ALPHA, ONE) bilinear textured quads for luminous stars, comet trails, Nexus coronae,
     * and ready bursts — overlapping light accumulates naturally like real emission in deep space.
     */
    public static RenderType additiveLinear(final ResourceLocation texture) {
        return ADDITIVE_LINEAR.computeIfAbsent(texture, loc -> RenderType.create(
                "skylla_gui_tex_additive",
                DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,
                2048,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(loc, true, false))
                        .setTransparencyState(ADDITIVE)
                        .setDepthTestState(LEQUAL_DEPTH)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL_SHARD)
                        .createCompositeState(false)));
    }

    /** Bounded-cache diagnostic / resource-reload hook (textures are re-resolved by TextureManager). */
    public static void trimCaches() {
        if (TRANSLUCENT_LINEAR.size() > 1024) {
            TRANSLUCENT_LINEAR.clear();
        }
        if (ADDITIVE_LINEAR.size() > 512) {
            ADDITIVE_LINEAR.clear();
        }
    }
}
