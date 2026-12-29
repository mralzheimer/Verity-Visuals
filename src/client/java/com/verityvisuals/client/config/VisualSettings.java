package com.verityvisuals.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.verityvisuals.client.VerityVisualsClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class VisualSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("verityvisuals.json");
	public static final Map<HudModule, HudElementConfig> hudElements = createHudElements();

	public static boolean blockOutlineEnabled;
	public static boolean chinaHatEnabled;
	public static boolean inventoryHudEnabled = true;
	public static boolean fullbrightEnabled;
	public static float outlineThickness = 2.0F;
	public static int outlineColor = 0xFFFFC900;
	public static float chinaHatSize = 0.7F;
	public static float chinaHatHeight = 0.3F;
	public static float chinaHatOpacity = 0.8F;
	public static int chinaHatColor = 0xFFFFC900;
	public static boolean showArmor = true;
	public static boolean showInventory = true;
	public static boolean showEffects = true;
	public static boolean showVitals = true;
	public static boolean showSelectedItem = true;
	public static int hudColor = 0xFFFFFFFF;
	public static boolean globalHudColorEnabled;
	public static boolean globalHudScaleEnabled;
	public static float brightness = 0.9F;
	public static boolean deathEffectEnabled;
	public static float deathEffectDuration = 2.5F;
	public static int deathEffectColor = 0xFFFF3344;
	public static boolean hitEffectEnabled;
	public static float hitEffectDuration = 0.35F;
	public static float hitEffectIntensity = 0.65F;
	public static int hitEffectColor = 0xFFFFC900;
	public static int hitEffectParticleCount = 12;
	public static float hitEffectParticleSize = 0.8F;
	public static boolean killEffectEnabled = true;
	public static String killEffectType = "EXPLOSION";
	public static int effectParticleCount = 18;
	public static float effectParticleSize = 0.8F;
	public static float killEffectDuration = 1.8F;
	public static String effectColorMode = "THEME";
	public static int effectCustomColor = 0xFFFFC900;
	public static float hudGlobalScale = 0.50F;
	public static float menuScale = 0.50F;
	public static int menuAccentColor = 0xFFFFC900;
	public static String menuAccentColorMode = "PRESET";
	public static String menuAccentPreset = "GOLD";
	public static int menuAccentCustomColor = 0xFFFFC900;
	public static float menuTransparency = 0.94F;
	public static float animationIntensity = 1.0F;
	public static String selectedMenuTab = "HUD";
	public static boolean menuGlowEnabled = true;
	public static int cursorGlowColor = 0xFFFFC900;
	public static final List<Waypoint> waypoints = new ArrayList<>();
	public static boolean waypointThroughWallsEnabled = true;
	public static boolean autoSwapEnabled;
	public static @NonNull String autoSwapItemId = "";
	public static int autoSwapKeyCode = GLFW.GLFW_KEY_G;
	public static String autoSwapCondition = "ALWAYS";
	public static boolean catPhotoEnabled;

	private VisualSettings() {
	}

	public static void load() {
		if (!Files.exists(FILE)) {
			return;
		}

		try {
			SettingsData saved = GSON.fromJson(Files.readString(FILE), SettingsData.class);
			if (saved != null) {
				copyFrom(saved);
			}
		} catch (IOException | RuntimeException exception) {
			VerityVisualsClient.LOGGER.error("Could not load Verity Visuals settings from {}", FILE, exception);
		}
	}

	public static void save() {
		Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(temporary, GSON.toJson(toData()));
			try {
				Files.move(temporary, FILE, StandardCopyOption.ATOMIC_MOVE,
						StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException exception) {
				Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException exception) {
			VerityVisualsClient.LOGGER.error("Could not save Verity Visuals settings to {}", FILE, exception);
		}
	}

	private static void copyFrom(SettingsData saved) {
		blockOutlineEnabled = saved.blockOutlineEnabled;
		chinaHatEnabled = saved.chinaHatEnabled;
		inventoryHudEnabled = saved.inventoryHudEnabled;
		fullbrightEnabled = saved.fullbrightEnabled;
		outlineThickness = clamp(saved.outlineThickness, 1.0F, 6.0F, 2.0F);
		outlineColor = saved.outlineColor;
		chinaHatSize = clamp(saved.chinaHatSize, 0.4F, 1.3F, 0.7F);
		chinaHatHeight = clamp(saved.chinaHatHeight, 0.25F, 1.0F, 0.3F);
		chinaHatOpacity = clamp(saved.chinaHatOpacity, 0.1F, 1.0F, 0.8F);
		chinaHatColor = saved.chinaHatColor;
		showArmor = saved.showArmor;
		showInventory = saved.showInventory;
		showEffects = saved.showEffects;
		showVitals = saved.showVitals;
		showSelectedItem = saved.showSelectedItem;
		hudColor = saved.hudColor;
		globalHudColorEnabled = saved.globalHudColorEnabled;
		globalHudScaleEnabled = saved.globalHudScaleEnabled;
		brightness = clamp(saved.brightness, 0.6F, 1.0F, 0.9F);
		if (saved.hudElements != null) {
			for (HudModule module : HudModule.values()) {
				HudElementConfig element = saved.hudElements.get(module);
				if (element != null) {
					hudElements.put(module, element.copy());
				}
			}
		} else {
			hudElement(HudModule.INVENTORY).color = hudColor;
		}
		deathEffectEnabled = saved.deathEffectEnabled;
		deathEffectDuration = clamp(saved.deathEffectDuration, 0.5F, 8.0F, 2.5F);
		deathEffectColor = saved.deathEffectColor;
		hitEffectEnabled = saved.hitEffectEnabled;
		hitEffectDuration = clamp(saved.hitEffectDuration, 0.1F, 2.0F, 0.35F);
		hitEffectIntensity = clamp(saved.hitEffectIntensity, 0.1F, 1.0F, 0.65F);
		hitEffectColor = saved.hitEffectColor;
		hitEffectParticleCount = clamp(saved.hitEffectParticleCount, 6, 80, 12);
		hitEffectParticleSize = clamp(saved.hitEffectParticleSize, 0.2F, 2.0F, 0.8F);
		killEffectEnabled = saved.killEffectEnabled;
		killEffectType = switch (saved.killEffectType == null ? "" : saved.killEffectType) {
			case "BEAM", "RING", "SPARKLES" -> saved.killEffectType;
			default -> "EXPLOSION";
		};
		effectParticleCount = clamp(saved.effectParticleCount, 6, 80, 18);
		effectParticleSize = clamp(saved.effectParticleSize, 0.2F, 2.0F, 0.8F);
		killEffectDuration = clamp(saved.killEffectDuration, 0.5F, 5.0F, 1.8F);
		effectColorMode = switch (saved.effectColorMode == null ? "" : saved.effectColorMode) {
			case "WHITE", "CUSTOM" -> saved.effectColorMode;
			default -> "THEME";
		};
		effectCustomColor = saved.effectCustomColor == 0 ? 0xFFFFC900 : saved.effectCustomColor;
		hudGlobalScale = clamp(saved.hudGlobalScale, 0.40F, 1.00F, 0.50F);
		menuScale = clamp(saved.menuScale, 0.40F, 0.55F, 0.50F);
		menuAccentColor = saved.menuAccentColor;
		menuAccentColorMode = switch (saved.menuAccentColorMode == null ? "" : saved.menuAccentColorMode) {
			case "CUSTOM" -> "CUSTOM";
			default -> "PRESET";
		};
		menuAccentPreset = switch (saved.menuAccentPreset == null ? "" : saved.menuAccentPreset) {
			case "CYAN", "PINK", "WHITE" -> saved.menuAccentPreset;
			default -> "GOLD";
		};
		menuAccentCustomColor = saved.menuAccentCustomColor == 0
				? 0xFFFFC900 : saved.menuAccentCustomColor;
		if ("CUSTOM".equals(menuAccentColorMode)) {
			menuAccentColor = menuAccentCustomColor;
		} else {
			menuAccentColor = presetById(menuAccentPreset).color();
		}
		menuTransparency = clamp(saved.menuTransparency, 0.45F, 1.0F, 0.94F);
		animationIntensity = clamp(saved.animationIntensity, 0.0F, 1.5F, 1.0F);
		menuGlowEnabled = saved.menuGlowEnabled;
		cursorGlowColor = saved.cursorGlowColor == 0 ? 0xFFFFC900 : saved.cursorGlowColor;
		if (saved.selectedMenuTab != null && !saved.selectedMenuTab.isBlank()) {
			selectedMenuTab = saved.selectedMenuTab;
		}
		waypoints.clear();
		waypointThroughWallsEnabled = saved.waypointThroughWallsEnabled;
		if (saved.waypoints != null) {
			for (Waypoint waypoint : saved.waypoints) {
				if (waypoint != null) {
					waypoint.name = Waypoint.normalizeName(waypoint.name);
					waypoint.dimension = Waypoint.sanitizeDimension(waypoint.dimension);
					if (Double.isFinite(waypoint.x) && Double.isFinite(waypoint.y)
							&& Double.isFinite(waypoint.z)
							&& waypoint.x >= -30_000_000.0 && waypoint.x <= 30_000_000.0
							&& waypoint.y >= -2048.0 && waypoint.y <= 2048.0
							&& waypoint.z >= -30_000_000.0 && waypoint.z <= 30_000_000.0) {
						waypoints.add(waypoint);
					}
				}
			}
		}
		autoSwapEnabled = saved.autoSwapEnabled;
		autoSwapItemId = saved.autoSwapItemId == null
				? ""
				: Objects.requireNonNull(saved.autoSwapItemId.strip());
		autoSwapKeyCode = saved.autoSwapKeyCode >= GLFW.GLFW_KEY_SPACE
				&& saved.autoSwapKeyCode <= GLFW.GLFW_KEY_LAST
				? saved.autoSwapKeyCode : GLFW.GLFW_KEY_G;
		autoSwapCondition = switch (saved.autoSwapCondition == null ? "" : saved.autoSwapCondition) {
			case "LOW_HEALTH", "IN_NETHER", "IN_END" -> saved.autoSwapCondition;
			default -> "ALWAYS";
		};
		catPhotoEnabled = saved.catPhotoEnabled;
	}

	private static float clamp(float value, float minimum, float maximum, float fallback) {
		return Float.isFinite(value) ? Math.max(minimum, Math.min(maximum, value)) : fallback;
	}

	private static int clamp(int value, int minimum, int maximum, int fallback) {
		return value == 0 ? fallback : Math.max(minimum, Math.min(maximum, value));
	}

	private static SettingsData toData() {
		SettingsData data = new SettingsData();
		data.blockOutlineEnabled = blockOutlineEnabled;
		data.chinaHatEnabled = chinaHatEnabled;
		data.inventoryHudEnabled = inventoryHudEnabled;
		data.fullbrightEnabled = fullbrightEnabled;
		data.outlineThickness = outlineThickness;
		data.outlineColor = outlineColor;
		data.chinaHatSize = chinaHatSize;
		data.chinaHatHeight = chinaHatHeight;
		data.chinaHatOpacity = chinaHatOpacity;
		data.chinaHatColor = chinaHatColor;
		data.showArmor = showArmor;
		data.showInventory = showInventory;
		data.showEffects = showEffects;
		data.showVitals = showVitals;
		data.showSelectedItem = showSelectedItem;
		data.hudColor = hudColor;
		data.globalHudColorEnabled = globalHudColorEnabled;
		data.globalHudScaleEnabled = globalHudScaleEnabled;
		data.brightness = brightness;
		data.hudElements = new EnumMap<>(hudElements);
		data.deathEffectEnabled = deathEffectEnabled;
		data.deathEffectDuration = deathEffectDuration;
		data.deathEffectColor = deathEffectColor;
		data.hitEffectEnabled = hitEffectEnabled;
		data.hitEffectDuration = hitEffectDuration;
		data.hitEffectIntensity = hitEffectIntensity;
		data.hitEffectColor = hitEffectColor;
		data.hitEffectParticleCount = hitEffectParticleCount;
		data.hitEffectParticleSize = hitEffectParticleSize;
		data.killEffectEnabled = killEffectEnabled;
		data.killEffectType = killEffectType;
		data.effectParticleCount = effectParticleCount;
		data.effectParticleSize = effectParticleSize;
		data.killEffectDuration = killEffectDuration;
		data.effectColorMode = effectColorMode;
		data.effectCustomColor = effectCustomColor;
		data.hudGlobalScale = hudGlobalScale;
		data.menuScale = menuScale;
		data.menuAccentColor = menuAccentColor;
		data.menuAccentColorMode = menuAccentColorMode;
		data.menuAccentPreset = menuAccentPreset;
		data.menuAccentCustomColor = menuAccentCustomColor;
		data.menuTransparency = menuTransparency;
		data.animationIntensity = animationIntensity;
		data.menuGlowEnabled = menuGlowEnabled;
		data.cursorGlowColor = cursorGlowColor;
		data.selectedMenuTab = selectedMenuTab;
		data.waypoints = new ArrayList<>(waypoints);
		data.waypointThroughWallsEnabled = waypointThroughWallsEnabled;
		data.autoSwapEnabled = autoSwapEnabled;
		data.autoSwapItemId = autoSwapItemId;
		data.autoSwapKeyCode = autoSwapKeyCode;
		data.autoSwapCondition = autoSwapCondition;
		data.catPhotoEnabled = catPhotoEnabled;
		return data;
	}

	public static JsonObject exportConfiguration() {
		JsonObject configuration = GSON.toJsonTree(toData()).getAsJsonObject();
		configuration.remove("catPhotoEnabled");
		return configuration;
	}

	public static boolean isValidConfiguration(JsonObject configuration) {
		JsonObject currentShape = exportConfiguration();
		for (String key : currentShape.keySet()) {
			if (!configuration.has(key)
					|| !hasMatchingJsonType(currentShape.get(key), configuration.get(key))) {
				return false;
			}
		}
		if (!configuration.has("hudElements")
				|| !configuration.get("hudElements").isJsonObject()
				|| !configuration.has("waypoints")
				|| !configuration.get("waypoints").isJsonArray()) {
			return false;
		}
		JsonObject savedHudElements = configuration.getAsJsonObject("hudElements");
		for (HudModule module : HudModule.values()) {
			if (!savedHudElements.has(module.name())
					|| !savedHudElements.get(module.name()).isJsonObject()) {
				return false;
			}
			JsonObject element = savedHudElements.getAsJsonObject(module.name());
			if (!hasPrimitiveType(element, "enabled", PrimitiveType.BOOLEAN)
					|| !hasPrimitiveType(element, "x", PrimitiveType.NUMBER)
					|| !hasPrimitiveType(element, "y", PrimitiveType.NUMBER)
					|| !hasPrimitiveType(element, "scale", PrimitiveType.NUMBER)
					|| !hasPrimitiveType(element, "color", PrimitiveType.NUMBER)) {
				return false;
			}
		}
		JsonArray savedWaypoints = configuration.getAsJsonArray("waypoints");
		for (int index = 0; index < savedWaypoints.size(); index++) {
			if (!savedWaypoints.get(index).isJsonObject()) {
				return false;
			}
			JsonObject waypoint = savedWaypoints.get(index).getAsJsonObject();
			if (!hasPrimitiveType(waypoint, "id", PrimitiveType.STRING)
					|| !hasPrimitiveType(waypoint, "name", PrimitiveType.STRING)
					|| !hasPrimitiveType(waypoint, "x", PrimitiveType.NUMBER)
					|| !hasPrimitiveType(waypoint, "y", PrimitiveType.NUMBER)
					|| !hasPrimitiveType(waypoint, "z", PrimitiveType.NUMBER)
					|| !hasPrimitiveType(waypoint, "dimension", PrimitiveType.STRING)
					|| !hasPrimitiveType(waypoint, "color", PrimitiveType.NUMBER)
					|| !hasPrimitiveType(waypoint, "enabled", PrimitiveType.BOOLEAN)) {
				return false;
			}
		}

		return true;
	}

	public static boolean applyConfiguration(JsonObject configuration) {
		if (!isValidConfiguration(configuration)) {
			return false;
		}
		SettingsData saved = GSON.fromJson(configuration, SettingsData.class);
		if (saved == null || saved.hudElements == null || saved.waypoints == null) {
			return false;
		}
		saved.catPhotoEnabled = false;
		copyFrom(saved);
		return true;
	}

	private static boolean hasMatchingJsonType(JsonElement expected, JsonElement actual) {
		if (expected == null || actual == null || expected.isJsonNull() || actual.isJsonNull()) {
			return expected != null && actual != null && expected.isJsonNull() && actual.isJsonNull();
		}
		if (expected.isJsonPrimitive()) {
			if (!actual.isJsonPrimitive()) {
				return false;
			}
			JsonPrimitive expectedPrimitive = expected.getAsJsonPrimitive();
			JsonPrimitive actualPrimitive = actual.getAsJsonPrimitive();
			return expectedPrimitive.isBoolean() && actualPrimitive.isBoolean()
					|| expectedPrimitive.isNumber() && actualPrimitive.isNumber()
					|| expectedPrimitive.isString() && actualPrimitive.isString();
		}
		return expected.isJsonArray() && actual.isJsonArray()
				|| expected.isJsonObject() && actual.isJsonObject();
	}

	private static boolean hasPrimitiveType(JsonObject object, String key, PrimitiveType type) {
		if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
			return false;
		}
		JsonPrimitive primitive = object.getAsJsonPrimitive(key);
		return switch (type) {
			case BOOLEAN -> primitive.isBoolean();
			case NUMBER -> primitive.isNumber();
			case STRING -> primitive.isString();
		};
	}

	private enum PrimitiveType {
		BOOLEAN,
		NUMBER,
		STRING
	}

	private static Map<HudModule, HudElementConfig> createHudElements() {
		Map<HudModule, HudElementConfig> elements = new EnumMap<>(HudModule.class);
		for (HudModule module : HudModule.values()) {
			elements.put(module, new HudElementConfig(
					module == HudModule.INVENTORY, -1, module.defaultY(), 0.50F, 0xFFFFFFFF));
		}
		return elements;
	}

	public static HudElementConfig hudElement(HudModule module) {
		return hudElements.computeIfAbsent(module, key -> new HudElementConfig(
				key == HudModule.INVENTORY, -1, key.defaultY(), 0.50F, 0xFFFFFFFF));
	}

	public static int effectiveHudColor(HudModule module) {
		return globalHudColorEnabled ? hudColor : hudElement(module).color;
	}

	public static float effectiveHudScale(HudModule module) {
		HudElementConfig config = hudElement(module);
		float scale = globalHudScaleEnabled ? hudGlobalScale : config.scale;
		return clamp(scale, 0.40F, 1.00F, 0.50F);
	}

	public enum ColorPreset {
		GOLD("GOLD", 0xFFFFC900),
		CYAN("CYAN", 0xFF55D6FF),
		PINK("PINK", 0xFFFF66CC),
		WHITE("WHITE", 0xFFFFFFFF);

		private final String id;
		private final int color;

		ColorPreset(String id, int color) {
			this.id = id;
			this.color = color;
		}

		public String id() {
			return id;
		}

		public int color() {
			return color;
		}
	}

	public static ColorPreset presetById(@Nullable String id) {
		if (id == null) {
			return ColorPreset.GOLD;
		}
		for (ColorPreset preset : ColorPreset.values()) {
			if (preset.id().equals(id)) {
				return preset;
			}
		}
		return ColorPreset.GOLD;
	}

	public static void resetToDefaults() {
		hudElements.clear();
		hudElements.putAll(createHudElements());
		blockOutlineEnabled = false;
		chinaHatEnabled = false;
		inventoryHudEnabled = true;
		fullbrightEnabled = false;
		outlineThickness = 2.0F;
		outlineColor = 0xFFFFC900;
		chinaHatSize = 0.7F;
		chinaHatHeight = 0.3F;
		chinaHatOpacity = 0.8F;
		chinaHatColor = 0xFFFFC900;
		showArmor = true;
		showInventory = true;
		showEffects = true;
		showVitals = true;
		showSelectedItem = true;
		hudColor = 0xFFFFFFFF;
		globalHudColorEnabled = false;
		globalHudScaleEnabled = false;
		brightness = 0.9F;
		deathEffectEnabled = false;
		deathEffectDuration = 2.5F;
		deathEffectColor = 0xFFFF3344;
		hitEffectEnabled = false;
		hitEffectDuration = 0.35F;
		hitEffectIntensity = 0.65F;
		hitEffectColor = 0xFFFFC900;
		hitEffectParticleCount = 12;
		hitEffectParticleSize = 0.8F;
		killEffectEnabled = true;
		killEffectType = "EXPLOSION";
		effectParticleCount = 18;
		effectParticleSize = 0.8F;
		killEffectDuration = 1.8F;
		effectColorMode = "THEME";
		effectCustomColor = 0xFFFFC900;
		hudGlobalScale = 0.50F;
		menuScale = 0.50F;
		menuAccentColor = 0xFFFFC900;
		menuAccentColorMode = "PRESET";
		menuAccentPreset = "GOLD";
		menuAccentCustomColor = 0xFFFFC900;
		menuTransparency = 0.94F;
		animationIntensity = 1.0F;
		menuGlowEnabled = true;
		cursorGlowColor = 0xFFFFC900;
		selectedMenuTab = "HUD";
		waypoints.clear();
		waypointThroughWallsEnabled = true;
		autoSwapEnabled = false;
		autoSwapItemId = "";
		autoSwapKeyCode = GLFW.GLFW_KEY_G;
		autoSwapCondition = "ALWAYS";
		catPhotoEnabled = false;
	}

	private static final class SettingsData {
		private boolean blockOutlineEnabled;
		private boolean chinaHatEnabled;
		private boolean inventoryHudEnabled = true;
		private boolean fullbrightEnabled;
		private float outlineThickness = 2.0F;
		private int outlineColor = 0xFFFFC900;
		private float chinaHatSize = 0.7F;
		private float chinaHatHeight = 0.3F;
		private float chinaHatOpacity = 0.8F;
		private int chinaHatColor = 0xFFFFC900;
		private boolean showArmor = true;
		private boolean showInventory = true;
		private boolean showEffects = true;
		private boolean showVitals = true;
		private boolean showSelectedItem = true;
		private int hudColor = 0xFFFFFFFF;
		private boolean globalHudColorEnabled;
		private boolean globalHudScaleEnabled;
		private float brightness = 0.9F;
		private Map<HudModule, HudElementConfig> hudElements;
		private boolean deathEffectEnabled;
		private float deathEffectDuration = 2.5F;
		private int deathEffectColor = 0xFFFF3344;
		private boolean hitEffectEnabled;
		private float hitEffectDuration = 0.35F;
		private float hitEffectIntensity = 0.65F;
		private int hitEffectColor = 0xFFFFC900;
		private int hitEffectParticleCount = 12;
		private float hitEffectParticleSize = 0.8F;
		private boolean killEffectEnabled = true;
		private String killEffectType = "EXPLOSION";
		private int effectParticleCount = 18;
		private float effectParticleSize = 0.8F;
		private float killEffectDuration = 1.8F;
		private String effectColorMode = "THEME";
		private int effectCustomColor = 0xFFFFC900;
		private float hudGlobalScale = 0.50F;
		private float menuScale = 0.50F;
		private int menuAccentColor = 0xFFFFC900;
		private String menuAccentColorMode = "PRESET";
		private String menuAccentPreset = "GOLD";
		private int menuAccentCustomColor = 0xFFFFC900;
		private float menuTransparency = 0.94F;
		private float animationIntensity = 1.0F;
		private boolean menuGlowEnabled = true;
		private int cursorGlowColor = 0xFFFFC900;
		private String selectedMenuTab = "HUD";
		private List<Waypoint> waypoints = new ArrayList<>();
		private boolean waypointThroughWallsEnabled = true;
		private boolean autoSwapEnabled;
		private String autoSwapItemId = "";
		private int autoSwapKeyCode = GLFW.GLFW_KEY_G;
		private String autoSwapCondition = "ALWAYS";
		private boolean catPhotoEnabled;
	}
}
