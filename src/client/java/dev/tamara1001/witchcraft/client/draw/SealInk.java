package dev.tamara1001.witchcraft.client.draw;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

/** Render type of the glowing ink. The shader is in {@code assets/witchcraft/shaders/core/seal_ink}. */
public final class SealInk {
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
		.withLocation(WitchCraft.id("pipeline/seal_ink"))
		.withVertexShader(WitchCraft.id("core/seal_ink"))
		.withFragmentShader(WitchCraft.id("core/seal_ink"))
		.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
		.withVertexBinding(0, DefaultVertexFormat.ENTITY)
		.withPrimitiveTopology(PrimitiveTopology.QUADS)
		.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
		.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
		.withCull(false)
		.build();

	/** {@code texture} is the ink mask of a canvas. */
	public static final Function<Identifier, RenderType> GLOW = Util.memoize(texture ->
		RenderType.create("witchcraft_seal_ink", RenderSetup.builder(PIPELINE).withTexture("Sampler0", texture).createRenderSetup()));

	private SealInk() {}
}
