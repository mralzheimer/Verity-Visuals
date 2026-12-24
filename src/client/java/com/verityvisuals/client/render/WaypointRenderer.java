package com.verityvisuals.client.render;

import com.verityvisuals.client.config.VisualSettings;
import com.verityvisuals.client.config.Waypoint;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.ClipContext;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

public final class WaypointRenderer {
	private static final double MAX_RENDER_DISTANCE = 256.0;
	private static final float MARKER_LINE_WIDTH = 1.5F;
	private static final float BLOCK_HALF_SIZE = 0.2F;
	private static final double SCREEN_MARKER_DISTANCE = 40.0D;
	private static final long OCCLUSION_CACHE_NANOS = 100_000_000L;
	private static final Map<Waypoint, OcclusionCache> OCCLUSION_CACHE = new IdentityHashMap<>();
	private static final @NonNull RenderPipeline NO_DEPTH_LINES_PIPELINE = Objects
			.requireNonNull(RenderPipelines.register(
					RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
							.withLocation("pipeline/verityvisuals/lines_no_depth")
							.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
							.withDepthWrite(false)
							.build()));
	private static final @NonNull RenderType NO_DEPTH_LINES = Objects.requireNonNull(RenderType.create(
			"verityvisuals_lines_no_depth",
			RenderSetup.builder(NO_DEPTH_LINES_PIPELINE)
					.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
					.setOutputTarget(OutputTarget.MAIN_TARGET)
					.createRenderSetup()));

	private WaypointRenderer() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(context -> {
			Minecraft minecraft = Minecraft.getInstance();
			var player = minecraft.player;
			var level = minecraft.level;
			if (player == null || level == null) {
				return;
			}
			String currentDimension = Waypoint.sanitizeDimension(
					level.dimension().identifier().toString());
			Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
			Vec3 playerPosition = player.position();
			for (Waypoint waypoint : VisualSettings.waypoints) {
				if (!waypoint.enabled || !currentDimension.equals(Waypoint.sanitizeDimension(waypoint.dimension))) {
					continue;
				}
				Vec3 waypointPosition = new Vec3(waypoint.x, waypoint.y, waypoint.z);
				if (playerPosition.distanceToSqr(waypointPosition) > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE) {
					continue;
				}
				@NonNull
				RenderType lineType = VisualSettings.waypointThroughWallsEnabled
						? NO_DEPTH_LINES
						: Objects.requireNonNull(RenderTypes.lines());
				ShapeRenderer.renderShape(
						context.matrices(),
						context.consumers().getBuffer(lineType),
						Shapes.box(-BLOCK_HALF_SIZE, 0.0D, -BLOCK_HALF_SIZE,
								BLOCK_HALF_SIZE, BLOCK_HALF_SIZE * 2.0D, BLOCK_HALF_SIZE),
						waypoint.x - camera.x,
						waypoint.y - camera.y,
						waypoint.z - camera.z,
						waypoint.color,
						MARKER_LINE_WIDTH);
				ShapeRenderer.renderShape(
						context.matrices(),
						context.consumers().getBuffer(lineType),
						Shapes.box(0.17D, 0.32D, -0.025D, 0.20D, 0.78D, 0.025D),
						waypoint.x - camera.x,
						waypoint.y - camera.y,
						waypoint.z - camera.z,
						waypoint.color,
						MARKER_LINE_WIDTH);
				ShapeRenderer.renderShape(
						context.matrices(),
						context.consumers().getBuffer(lineType),
						Shapes.box(0.20D, 0.62D, -0.025D, 0.43D, 0.78D, 0.025D),
						waypoint.x - camera.x,
						waypoint.y - camera.y,
						waypoint.z - camera.z,
						waypoint.color,
						MARKER_LINE_WIDTH);
			}
		});
	}

	public static void renderHud(GuiGraphics graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		var player = minecraft.player;
		var level = minecraft.level;
		if (player == null || level == null || minecraft.screen != null) {
			return;
		}
		Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
		long now = System.nanoTime();
		String currentDimension = Waypoint.sanitizeDimension(level.dimension().identifier().toString());
		int screenWidth = minecraft.getWindow().getGuiScaledWidth();
		int screenHeight = minecraft.getWindow().getGuiScaledHeight();
		var projection = minecraft.gameRenderer.getProjectionMatrix(
				minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		Quaternionf cameraInverse = new Quaternionf(
				minecraft.gameRenderer.getMainCamera().rotation()).conjugate();

		for (Waypoint waypoint : VisualSettings.waypoints) {
			if (!waypoint.enabled
					|| !currentDimension.equals(Waypoint.sanitizeDimension(waypoint.dimension))) {
				continue;
			}
			Vec3 target = new Vec3(waypoint.x, waypoint.y + 0.35D, waypoint.z);
			double distanceSquared = camera.distanceToSqr(target);
			if (distanceSquared > MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE) {
				continue;
			}
			OcclusionCache cache = OCCLUSION_CACHE.get(waypoint);
			if (cache == null || now - cache.checkedAt >= OCCLUSION_CACHE_NANOS) {
				BlockHitResult obstruction = level.clip(new ClipContext(
						camera, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
				boolean occluded = obstruction.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
						&& camera.distanceToSqr(obstruction.getLocation()) < distanceSquared;
				cache = new OcclusionCache(now, occluded);
				OCCLUSION_CACHE.put(waypoint, cache);
			}
			if (cache.occluded
					? !VisualSettings.waypointThroughWallsEnabled
					: distanceSquared <= SCREEN_MARKER_DISTANCE * SCREEN_MARKER_DISTANCE) {
				continue;
			}

			Vec3 relative = target.subtract(camera);
			Vector4f viewPosition = new Vector4f(
					(float) relative.x, (float) relative.y, (float) relative.z, 1.0F)
					.rotate(cameraInverse);
			if (viewPosition.z >= 0.0F) {
				continue;
			}
			projection.transform(viewPosition);
			if (viewPosition.w <= 0.0F) {
				continue;
			}
			float screenX = (viewPosition.x / viewPosition.w * 0.5F + 0.5F) * screenWidth;
			float screenY = (0.5F - viewPosition.y / viewPosition.w * 0.5F) * screenHeight;
			if (screenX < 4 || screenX > screenWidth - 12
					|| screenY < 4 || screenY > screenHeight - 12) {
				continue;
			}
			int centerX = Math.round(screenX);
			int centerY = Math.round(screenY);
			graphics.fill(centerX - 5, centerY - 5, centerX + 6, centerY + 6, 0xA0000000);
			graphics.fill(centerX - 3, centerY - 3, centerX + 4, centerY + 4, waypoint.color);
			graphics.fill(centerX + 4, centerY - 10, centerX + 6, centerY - 2, waypoint.color);
			graphics.fill(centerX + 6, centerY - 10, centerX + 12, centerY - 6, waypoint.color);
			graphics.drawString(minecraft.font, Math.round(Math.sqrt(distanceSquared)) + "m",
					centerX + 14, centerY - 4, 0xFFFFFFFF, true);
		}
		if (OCCLUSION_CACHE.size() > VisualSettings.waypoints.size() + 16) {
			OCCLUSION_CACHE.clear();
		}
	}

	private record OcclusionCache(long checkedAt, boolean occluded) {
	}
}
