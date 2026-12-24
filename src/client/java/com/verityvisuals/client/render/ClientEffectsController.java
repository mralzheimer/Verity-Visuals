package com.verityvisuals.client.render;

import com.verityvisuals.client.config.VisualSettings;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class ClientEffectsController {
	private static final Deque<Long> CLICKS = new ArrayDeque<>();
	private static final Deque<PendingHit> PENDING_HITS = new ArrayDeque<>();
	private static final int MAX_ACTIVE_EFFECTS = 6;
	private static final int MAX_PENDING_HITS = 32;
	private static long deathEffectStarted;
	private static float previousHealth = Float.NaN;
	private static boolean deathHandled;
	private static final List<@NonNull WorldEffect> WORLD_EFFECTS = new ArrayList<>();
	private static final List<@NonNull WorldEffect> HIT_EFFECTS = new ArrayList<>();
	private static @Nullable ClientLevel trackedLevel;

	private ClientEffectsController() {
	}

	public static void register() {
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			Minecraft minecraft = Minecraft.getInstance();
			if (player == minecraft.player && entity instanceof LivingEntity target) {
				boolean alreadyPending = PENDING_HITS.stream().anyMatch(hit -> hit.target == target);
				if (!alreadyPending) {
					if (PENDING_HITS.size() >= MAX_PENDING_HITS) {
						PENDING_HITS.removeFirst();
					}
					Vec3 hitPosition = hitResult == null
						? target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D)
						: hitResult.getLocation();
					PENDING_HITS.addLast(new PendingHit(target, target.hurtTime, hitPosition));
				}
			}
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
			Minecraft minecraft = Minecraft.getInstance();
			if (world == minecraft.level && entity != minecraft.player
					&& entity instanceof LivingEntity living
					&& (living.deathTime > 0 || living.getHealth() <= 0.0F)
					&& VisualSettings.killEffectEnabled) {
				startKillEffect(living.position().add(
						0.0D, living.getBbHeight() * 0.55D, 0.0D), System.nanoTime());
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(ClientEffectsController::tick);
	}

	private static void tick(Minecraft minecraft) {
		long now = System.nanoTime();
		pruneClicks(now);

		ClientLevel level = minecraft.level;
		if (level != trackedLevel) {
			trackedLevel = level;
			PENDING_HITS.clear();
			WORLD_EFFECTS.clear();
			HIT_EFFECTS.clear();
		}
		WORLD_EFFECTS.removeIf(effect -> now - effect.startedAt
				> (long) (Math.max(0.5F, VisualSettings.killEffectDuration) * 1_000_000_000L));
		HIT_EFFECTS.removeIf(effect -> now - effect.startedAt
				> (long) (Math.max(0.1F, VisualSettings.hitEffectDuration) * 1_000_000_000L));
		if (VisualSettings.killEffectEnabled && level != null) {
			for (WorldEffect effect : WORLD_EFFECTS) {
				if (effect.lastSpawnAt == 0L || now - effect.lastSpawnAt >= 50_000_000L) {
					spawnKillEffect(level, effect, now);
					effect.lastSpawnAt = now;
				}
			}
		} else {
			WORLD_EFFECTS.clear();
		}
		if (VisualSettings.hitEffectEnabled && level != null) {
			for (WorldEffect effect : HIT_EFFECTS) {
				if (effect.lastSpawnAt == 0L || now - effect.lastSpawnAt >= 100_000_000L) {
					spawnHitEffect(level, effect);
					effect.lastSpawnAt = now;
				}
			}
		} else {
			HIT_EFFECTS.clear();
		}
		if (!VisualSettings.deathEffectEnabled) {
			deathEffectStarted = 0L;
		}
		LocalPlayer player = minecraft.player;
		if (player == null) {
			previousHealth = Float.NaN;
			deathHandled = false;
			deathEffectStarted = 0L;
			PENDING_HITS.clear();
			CLICKS.clear();
			WORLD_EFFECTS.clear();
			HIT_EFFECTS.clear();
			return;
		}

		Iterator<PendingHit> pendingHits = PENDING_HITS.iterator();
		while (pendingHits.hasNext()) {
			PendingHit pending = pendingHits.next();
			if (pending.target.isRemoved()) {
				pendingHits.remove();
			} else if (pending.target.hurtTime > pending.hurtTime) {
				if (VisualSettings.hitEffectEnabled && level != null) {
					startHitEffect(pending.position, now);
				}
				pendingHits.remove();
			} else if (--pending.ticksRemaining <= 0) {
				pendingHits.remove();
			}
		}

		float health = player.getHealth();
		if (Float.isNaN(previousHealth) || health > 0.0F) {
			deathHandled = false;
		}
		if (!deathHandled && previousHealth > 0.0F && health <= 0.0F) {
			deathEffectStarted = now;
			deathHandled = true;
		}
		previousHealth = health;
	}

	private static void startHitEffect(@NonNull Vec3 position, long now) {
		if (HIT_EFFECTS.size() >= MAX_ACTIVE_EFFECTS) {
			HIT_EFFECTS.remove(0);
		}
		HIT_EFFECTS.add(new WorldEffect(position, now));
	}

	private static void spawnHitEffect(@NonNull ClientLevel level, @NonNull WorldEffect effect) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		float intensity = Math.max(0.1F, Math.min(1.0F, VisualSettings.hitEffectIntensity));
		ParticleOptions particle = new DustParticleOptions(
				VisualSettings.hitEffectColor & 0x00FFFFFF,
				VisualSettings.hitEffectParticleSize);
		int count = VisualSettings.hitEffectParticleCount;
		for (int i = 0; i < count; i++) {
			double dx = (random.nextDouble() - 0.5D) * 0.32D * intensity;
			double dy = (random.nextDouble() - 0.35D) * 0.32D * intensity;
			double dz = (random.nextDouble() - 0.5D) * 0.32D * intensity;
			level.addParticle(particle,
					effect.position.x + (random.nextDouble() - 0.5D) * 0.12D,
					effect.position.y + (random.nextDouble() - 0.5D) * 0.12D,
					effect.position.z + (random.nextDouble() - 0.5D) * 0.12D,
					dx, dy, dz);
		}
	}

	private static void startKillEffect(@NonNull Vec3 position, long now) {
		if (WORLD_EFFECTS.size() >= MAX_ACTIVE_EFFECTS) {
			WORLD_EFFECTS.remove(0);
		}
		WORLD_EFFECTS.add(new WorldEffect(position, now));
	}

	private static void spawnKillEffect(@NonNull ClientLevel level, @NonNull WorldEffect effect, long now) {
		float duration = Math.max(0.5F, VisualSettings.killEffectDuration);
		float progress = (now - effect.startedAt) / 1_000_000_000.0F / duration;
		if (progress < 0.0F || progress > 1.0F) {
			return;
		}
		ThreadLocalRandom random = ThreadLocalRandom.current();
		ParticleOptions particle = dustOptions();
		int count = Math.min(24, Math.max(8, VisualSettings.effectParticleCount));
		switch (VisualSettings.killEffectType) {
			case "BEAM" -> {
				int beamCount = Math.max(18, count);
				double height = easeOut(progress) * 25.0D;
				for (int i = 0; i < beamCount; i++) {
					double y = effect.position.y + random.nextDouble() * height;
					double angle = random.nextDouble() * Math.PI * 2.0D;
					double radius = 0.25D + random.nextDouble() * 0.75D;
					level.addParticle(particle,
							effect.position.x + Math.cos(angle) * radius,
							y,
							effect.position.z + Math.sin(angle) * radius,
							0.0D, 0.08D + random.nextDouble() * 0.12D, 0.0D);
				}
				int coreCount = Math.max(6, count / 3);
				for (int i = 0; i < coreCount; i++) {
					double y = effect.position.y + random.nextDouble() * height;
					level.addParticle(particle,
							effect.position.x + (random.nextDouble() - 0.5D) * 0.20D,
							y,
							effect.position.z + (random.nextDouble() - 0.5D) * 0.20D,
							0.0D, 0.12D + random.nextDouble() * 0.10D, 0.0D);
				}
			}
			case "RING" -> {
				int ringCount = Math.max(8, count);
				double radius = 0.25D + progress * 1.45D;
				for (int i = 0; i < ringCount; i++) {
					double angle = Math.PI * 2.0D * i / ringCount;
					double x = effect.position.x + Math.cos(angle) * radius;
					double z = effect.position.z + Math.sin(angle) * radius;
					level.addParticle(particle, x,
							effect.position.y + 0.12D + random.nextDouble() * 0.08D, z,
							Math.cos(angle) * 0.015D, 0.025D, Math.sin(angle) * 0.015D);
				}
			}
			case "SPARKLES" -> {
				int sparkleCount = Math.max(4, Math.min(8, count / 3));
				for (int i = 0; i < sparkleCount; i++) {
					double angle = random.nextDouble() * Math.PI * 2.0D;
					double radius = 0.8D + random.nextDouble() * 3.5D;
					level.addParticle(particle,
							effect.position.x + Math.cos(angle) * radius,
							effect.position.y + 0.25D + random.nextDouble() * 2.5D,
							effect.position.z + Math.sin(angle) * radius,
							Math.cos(angle) * 0.04D,
							0.10D + random.nextDouble() * 0.16D,
							Math.sin(angle) * 0.04D);
				}
			}
			default -> {
				int rayCount = Math.min(96, Math.max(64, VisualSettings.effectParticleCount * 4));
				for (int i = 0; i < rayCount; i++) {
					double yDirection = 1.0D - 2.0D * (i + 0.5D) / rayCount;
					double radial = Math.sqrt(Math.max(0.0D, 1.0D - yDirection * yDirection));
					double angle = Math.PI * (3.0D - Math.sqrt(5.0D)) * i
							+ random.nextDouble() * 0.12D;
					double speed = 0.35D + random.nextDouble() * 0.55D;
					level.addParticle(particle,
							effect.position.x + (random.nextDouble() - 0.5D) * 0.40D,
							effect.position.y + 0.35D + random.nextDouble() * 0.55D,
							effect.position.z + (random.nextDouble() - 0.5D) * 0.40D,
							Math.cos(angle) * radial * speed,
							yDirection * speed * 0.72D + 0.10D,
							Math.sin(angle) * radial * speed);
				}
				int sparkCount = Math.min(32, Math.max(16, VisualSettings.effectParticleCount));
				for (int i = 0; i < sparkCount; i++) {
					double angle = random.nextDouble() * Math.PI * 2.0D;
					double horizontalSpeed = 0.20D + random.nextDouble() * 0.50D;
					level.addParticle(particle,
							effect.position.x + (random.nextDouble() - 0.5D) * 0.55D,
							effect.position.y + 0.25D + random.nextDouble() * 0.75D,
							effect.position.z + (random.nextDouble() - 0.5D) * 0.55D,
							Math.cos(angle) * horizontalSpeed,
							0.25D + random.nextDouble() * 0.45D,
							Math.sin(angle) * horizontalSpeed);
				}
			}
		}
	}

	private static @NonNull ParticleOptions dustOptions() {
		int rgb = switch (VisualSettings.effectColorMode) {
			case "WHITE" -> 0xFFFFFF;
			case "CUSTOM" -> VisualSettings.effectCustomColor & 0x00FFFFFF;
			default -> VisualSettings.menuAccentColor & 0x00FFFFFF;
		};
		return new DustParticleOptions(rgb, VisualSettings.effectParticleSize);
	}

	private static float easeOut(float progress) {
		return 1.0F - (1.0F - progress) * (1.0F - progress);
	}

	public static int getClicksPerSecond() {
		pruneClicks(System.nanoTime());
		return CLICKS.size();
	}

	public static void recordMouseClick() {
		long now = System.nanoTime();
		CLICKS.addLast(now);
		pruneClicks(now);
	}

	private static void pruneClicks(long now) {
		while (!CLICKS.isEmpty() && now - CLICKS.peekFirst() >= 1_000_000_000L) {
			CLICKS.removeFirst();
		}
	}

	public static void renderEffects(net.minecraft.client.gui.GuiGraphics graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.screen != null || minecraft.player == null) {
			return;
		}
		long now = System.nanoTime();
		if (VisualSettings.deathEffectEnabled && deathEffectStarted != 0L) {
			float duration = VisualSettings.deathEffectDuration;
			float progress = (now - deathEffectStarted) / 1_000_000_000.0F / duration;
			if (progress >= 1.0F) {
				deathEffectStarted = 0L;
			} else {
				float envelope = (float) Math.sin(Math.PI * Math.max(0.0F, progress));
				int alpha = Math.round(envelope * 0.22F * 255.0F);
				graphics.fill(0, 0, minecraft.getWindow().getGuiScaledWidth(),
						minecraft.getWindow().getGuiScaledHeight(),
						(alpha << 24) | (VisualSettings.deathEffectColor & 0x00FFFFFF));
			}
		}
	}

	private static final class WorldEffect {
		private final @NonNull Vec3 position;
		private final long startedAt;
		private long lastSpawnAt;

		private WorldEffect(@NonNull Vec3 position, long startedAt) {
			this.position = position;
			this.startedAt = startedAt;
		}
	}

	private static final class PendingHit {
		private final @NonNull LivingEntity target;
		private final int hurtTime;
		private final @NonNull Vec3 position;
		private int ticksRemaining = 10;

		private PendingHit(@NonNull LivingEntity target, int hurtTime, @NonNull Vec3 position) {
			this.target = target;
			this.hurtTime = hurtTime;
			this.position = position;
		}
	}
}
