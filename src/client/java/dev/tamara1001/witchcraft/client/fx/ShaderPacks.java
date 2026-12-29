package dev.tamara1001.witchcraft.client.fx;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.tamara1001.witchcraft.WitchCraft;
import net.fabricmc.loader.api.FabricLoader;

import java.util.function.BooleanSupplier;

/** Shader packs replace the programs of the game, and Iris has to be told what kind of thing each of ours draws. */
public final class ShaderPacks {
	private static final BooleanSupplier ACTIVE = active();

	private ShaderPacks() {}

	/** Whether a pack is drawing the world right now. */
	public static boolean inUse() { return ACTIVE.getAsBoolean(); }

	private static BooleanSupplier active() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return () -> false;
		try {
			var type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object api = type.getMethod("getInstance").invoke(null);
			var method = type.getMethod("isShaderPackInUse");
			return () -> {
				try {
					return (boolean) method.invoke(api);
				} catch (ReflectiveOperationException e) {
					return false;
				}
			};
		} catch (ReflectiveOperationException e) {
			return () -> false;
		}
	}

	/** {@code kind} is a constant of IrisProgram. Iris is optional, so it is only reached by name. */
	public static void assign(RenderPipeline pipeline, String kind) {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return;
		try {
			var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			var program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
			api.getMethod("assignPipeline", RenderPipeline.class, program).invoke(api.getMethod("getInstance").invoke(null), pipeline, program.getField(kind).get(null));
		} catch (ReflectiveOperationException e) {
			WitchCraft.LOGGER.warn("This version of Iris doesn't take {}: {}", pipeline.getLocation(), e.toString());
		}
	}
}
