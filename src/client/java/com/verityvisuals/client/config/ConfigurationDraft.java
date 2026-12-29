package com.verityvisuals.client.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.verityvisuals.client.VerityVisualsClient;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ConfigurationDraft {
	private static final List<Category> CATEGORIES = List.of(
			new Category("modules", "verityvisuals.config.category.modules"),
			new Category("appearance", "verityvisuals.config.category.appearance"),
			new Category("interface", "verityvisuals.config.category.interface"),
			new Category("hud", "verityvisuals.config.category.hud"),
			new Category("effects", "verityvisuals.config.category.effects"),
			new Category("waypoints", "verityvisuals.config.category.waypoints"),
			new Category("auto_swap", "verityvisuals.config.category.auto_swap")
	);

	private final String name;
	private JsonObject originalDocument;
	private JsonObject document;
	private final List<Setting> settings;
	private final Map<String, List<Object>> pathTokens;

	public static ConfigurationDraft load(String name) throws IOException {
		return new ConfigurationDraft(name, LocalConfigManager.readDocument(name));
	}

	private ConfigurationDraft(String name, JsonObject source) {
		this.name = name;
		originalDocument = source.deepCopy();
		document = source.deepCopy();
		settings = createSettings(document.getAsJsonObject("settings"));
		Map<String, List<Object>> tokens = new HashMap<>();
		for (Setting setting : settings) {
			tokens.put(setting.path(), parsePath(setting.path()));
		}
		pathTokens = Map.copyOf(tokens);
	}

	public String name() {
		return name;
	}

	public List<Category> categories() {
		LinkedHashSet<String> present = new LinkedHashSet<>();
		for (Setting setting : settings) {
			present.add(setting.category());
		}
		return CATEGORIES.stream().filter(category -> present.contains(category.id())).toList();
	}

	public List<Setting> settings(String category, String search) {
		String query = search == null ? "" : search.strip().toLowerCase(java.util.Locale.ROOT);
		return settings.stream()
				.filter(setting -> setting.category().equals(category))
				.filter(setting -> query.isEmpty()
						|| setting.label().getString().toLowerCase(java.util.Locale.ROOT).contains(query)
						|| setting.path().toLowerCase(java.util.Locale.ROOT).contains(query))
				.toList();
	}

	public JsonElement value(Setting setting) {
		return readPath(document.getAsJsonObject("settings"), pathTokens.get(setting.path())).deepCopy();
	}

	public boolean hasChanges() {
		return !document.equals(originalDocument);
	}

	public boolean isChanged(Setting setting) {
		JsonElement current = readPath(document.getAsJsonObject("settings"),
				pathTokens.get(setting.path()));
		JsonElement original = readPath(originalDocument.getAsJsonObject("settings"),
				pathTokens.get(setting.path()));
		return !current.equals(original);
	}

	public boolean isCategoryChanged(String category) {
		return settings.stream().anyMatch(setting -> setting.category().equals(category)
				&& isChanged(setting));
	}

	public boolean setValue(Setting setting, JsonElement value) {
		if (!isValidValue(setting, value)) {
			return false;
		}
		JsonObject settingsObject = document.getAsJsonObject("settings");
		writePath(settingsObject, pathTokens.get(setting.path()), value.deepCopy());
		switch (setting.path()) {
			case "menuAccentCustomColor" -> {
				settingsObject.addProperty("menuAccentColorMode", "CUSTOM");
				settingsObject.add("menuAccentColor", value.deepCopy());
			}
			case "menuAccentPreset" -> {
				String preset = value.getAsString();
				int color = switch (preset) {
					case "CYAN" -> 0xFF55D6FF;
					case "PINK" -> 0xFFFF66CC;
					case "WHITE" -> 0xFFFFFFFF;
					default -> 0xFFFFC900;
				};
				settingsObject.addProperty("menuAccentColorMode", "PRESET");
				settingsObject.addProperty("menuAccentColor", color);
			}
			case "menuAccentColorMode" -> {
				if ("CUSTOM".equals(value.getAsString())) {
					settingsObject.add("menuAccentColor",
							settingsObject.get("menuAccentCustomColor").deepCopy());
				} else {
					String preset = settingsObject.get("menuAccentPreset").getAsString();
					int color = switch (preset) {
						case "CYAN" -> 0xFF55D6FF;
						case "PINK" -> 0xFFFF66CC;
						case "WHITE" -> 0xFFFFFFFF;
						default -> 0xFFFFC900;
					};
					settingsObject.addProperty("menuAccentColor", color);
				}
			}
			default -> {
			}
		}
		return true;
	}

	public void reset(Setting setting) {
		writePath(document.getAsJsonObject("settings"), pathTokens.get(setting.path()),
				readPath(originalDocument.getAsJsonObject("settings"),
						pathTokens.get(setting.path())).deepCopy());
		synchronizeAccentColor();
	}

	public void resetCategory(String category) {
		for (Setting setting : settings) {
			if (setting.category().equals(category)) {
				reset(setting);
			}
		}
	}

	public void resetAll() {
		document = originalDocument.deepCopy();
	}

	public void discard() {
		document = originalDocument.deepCopy();
	}

	public void save() throws IOException {
		validateChangedValues();
		LocalConfigManager.saveEdited(name, document.deepCopy());
		originalDocument = document.deepCopy();
	}

	public void applyToGame() throws IOException {
		validateChangedValues();
		LocalConfigManager.applySettings(document.getAsJsonObject("settings").deepCopy());
	}

	public JsonObject document() {
		return document.deepCopy();
	}

	private void validateChangedValues() throws IOException {
		JsonObject editedSettings = document.getAsJsonObject("settings");
		if (!VisualSettings.isValidConfiguration(editedSettings)
				|| !editedSettings.has("openMenuKey")
				|| !editedSettings.get("openMenuKey").isJsonPrimitive()
				|| !editedSettings.getAsJsonPrimitive("openMenuKey").isString()
				|| !VerityVisualsClient.isValidOpenMenuKeyId(
						editedSettings.get("openMenuKey").getAsString())) {
			throw new IOException("The edited configuration has an invalid structure or key binding");
		}
		for (Setting setting : settings) {
			if (isChanged(setting) && !isValidValue(setting, value(setting))) {
				throw new IOException("Invalid value for setting: " + setting.path());
			}
		}
	}

	private boolean isValidValue(Setting setting, JsonElement value) {
		if (value == null || value.isJsonNull() || !value.isJsonPrimitive()) {
			return false;
		}
		JsonPrimitive primitive = value.getAsJsonPrimitive();
		return switch (setting.type()) {
			case BOOLEAN -> primitive.isBoolean();
			case INTEGER -> primitive.isNumber()
					&& isFiniteInRange(value.getAsDouble(), setting.minimum(), setting.maximum())
					&& value.getAsDouble() == Math.rint(value.getAsDouble());
			case INTEGER_INPUT -> primitive.isNumber()
					&& isFiniteInRange(value.getAsDouble(), setting.minimum(), setting.maximum())
					&& value.getAsDouble() == Math.rint(value.getAsDouble());
			case NUMBER -> primitive.isNumber()
					&& isFiniteInRange(value.getAsDouble(), setting.minimum(), setting.maximum());
			case NUMBER_INPUT -> primitive.isNumber()
					&& isFiniteInRange(value.getAsDouble(), setting.minimum(), setting.maximum());
			case COLOR -> primitive.isNumber()
					&& value.getAsDouble() >= Integer.MIN_VALUE
					&& value.getAsDouble() <= Integer.MAX_VALUE
					&& value.getAsDouble() == Math.rint(value.getAsDouble());
			case ENUM -> primitive.isString() && setting.options().contains(value.getAsString());
			case TEXT -> primitive.isString() && value.getAsString().length() <= setting.maxLength();
			case KEYBIND -> setting.path().equals("autoSwapKeyCode")
					? primitive.isNumber() && value.getAsInt() >= GLFW.GLFW_KEY_SPACE
							&& value.getAsInt() <= GLFW.GLFW_KEY_LAST
							&& value.getAsDouble() == Math.rint(value.getAsDouble())
					: primitive.isString()
							&& VerityVisualsClient.isValidOpenMenuKeyId(value.getAsString());
		};
	}

	private static boolean isFiniteInRange(double value, double minimum, double maximum) {
		return Double.isFinite(value) && value >= minimum && value <= maximum;
	}

	private void synchronizeAccentColor() {
		JsonObject settingsObject = document.getAsJsonObject("settings");
		String mode = settingsObject.get("menuAccentColorMode").getAsString();
		if ("CUSTOM".equals(mode)) {
			settingsObject.add("menuAccentColor", settingsObject.get("menuAccentCustomColor").deepCopy());
			return;
		}
		String preset = settingsObject.get("menuAccentPreset").getAsString();
		int color = switch (preset) {
			case "CYAN" -> 0xFF55D6FF;
			case "PINK" -> 0xFFFF66CC;
			case "WHITE" -> 0xFFFFFFFF;
			default -> 0xFFFFC900;
		};
		settingsObject.addProperty("menuAccentColor", color);
	}

	private List<Setting> createSettings(JsonObject data) {
		List<Setting> result = new ArrayList<>();
		add(result, "modules", "verityvisuals.feature.block_outline", "blockOutlineEnabled", Type.BOOLEAN);
		add(result, "modules", "verityvisuals.setting.outline_thickness", "outlineThickness", Type.NUMBER,
				1.0, 6.0, 0.05);
		add(result, "appearance", "verityvisuals.setting.outline_color", "outlineColor", Type.COLOR);
		add(result, "modules", "verityvisuals.feature.china_hat", "chinaHatEnabled", Type.BOOLEAN);
		add(result, "modules", "verityvisuals.setting.hat_size", "chinaHatSize", Type.NUMBER,
				0.4, 1.3, 0.01);
		add(result, "modules", "verityvisuals.setting.hat_height", "chinaHatHeight", Type.NUMBER,
				0.25, 1.0, 0.01);
		add(result, "modules", "verityvisuals.setting.hat_opacity", "chinaHatOpacity", Type.NUMBER,
				0.1, 1.0, 0.01);
		add(result, "appearance", "verityvisuals.setting.hat_color", "chinaHatColor", Type.COLOR);
		add(result, "modules", "verityvisuals.feature.inventory_hud", "inventoryHudEnabled", Type.BOOLEAN);
		add(result, "modules", "verityvisuals.feature.fullbright", "fullbrightEnabled", Type.BOOLEAN);
		add(result, "modules", "verityvisuals.setting.brightness_intensity", "brightness", Type.NUMBER,
				0.6, 1.0, 0.01);
		add(result, "interface", "verityvisuals.settings.menu_scale", "menuScale", Type.NUMBER,
				0.4, 0.55, 0.01);
		add(result, "interface", "verityvisuals.settings.transparency", "menuTransparency", Type.NUMBER,
				0.45, 1.0, 0.01);
		add(result, "interface", "verityvisuals.settings.animation", "animationIntensity", Type.NUMBER,
				0.0, 1.5, 0.01);
		add(result, "interface", "verityvisuals.settings.menu_glow", "menuGlowEnabled", Type.BOOLEAN);
		add(result, "interface", "verityvisuals.settings.accent_mode", "menuAccentColorMode", Type.ENUM,
				"PRESET", "CUSTOM");
		add(result, "interface", "verityvisuals.settings.accent_preset", "menuAccentPreset", Type.ENUM,
				"GOLD", "CYAN", "PINK", "WHITE");
		add(result, "interface", "verityvisuals.settings.accent", "menuAccentCustomColor", Type.COLOR);
		add(result, "interface", "verityvisuals.settings.cursor_glow", "cursorGlowColor", Type.COLOR);
		add(result, "interface", "verityvisuals.config.setting.open_menu_key", "openMenuKey", Type.KEYBIND);
		add(result, "interface", "verityvisuals.config.setting.selected_tab", "selectedMenuTab", Type.ENUM,
				"HUD", "VISUALS", "EFFECTS", "WAYPOINTS", "AUTO_SWAP", "SETTINGS");

		add(result, "hud", "verityvisuals.setting.hud_global_color_enable",
				"globalHudColorEnabled", Type.BOOLEAN);
		add(result, "hud", "verityvisuals.settings.hud_color_all", "hudColor", Type.COLOR);
		add(result, "hud", "verityvisuals.setting.hud_global_scale_enable",
				"globalHudScaleEnabled", Type.BOOLEAN);
		add(result, "hud", "verityvisuals.setting.hud_global_scale", "hudGlobalScale", Type.NUMBER,
				0.4, 1.0, 0.01);
		add(result, "hud", "verityvisuals.setting.hud_armor", "showArmor", Type.BOOLEAN);
		add(result, "hud", "verityvisuals.setting.hud_hotbar", "showInventory", Type.BOOLEAN);
		add(result, "hud", "verityvisuals.setting.hud_effects", "showEffects", Type.BOOLEAN);
		add(result, "hud", "verityvisuals.setting.hud_vitals", "showVitals", Type.BOOLEAN);
		add(result, "hud", "verityvisuals.setting.hud_selected_item", "showSelectedItem", Type.BOOLEAN);
		for (HudModule module : HudModule.visibleModules()) {
			String prefix = "hudElements." + module.name() + ".";
			String moduleLabel = "verityvisuals.hud.module." + module.id();
			add(result, "hud", "verityvisuals.config.setting.hud_enabled", prefix + "enabled",
					Type.BOOLEAN, moduleLabel);
			add(result, "hud", "verityvisuals.config.setting.hud_scale", prefix + "scale",
					Type.NUMBER, 0.4, 1.0, 0.01, moduleLabel);
			add(result, "hud", "verityvisuals.config.setting.hud_x", prefix + "x",
					Type.INTEGER_INPUT, -1, Integer.MAX_VALUE, 1, moduleLabel);
			add(result, "hud", "verityvisuals.config.setting.hud_y", prefix + "y",
					Type.INTEGER_INPUT, 0, Integer.MAX_VALUE, 1, moduleLabel);
			add(result, "hud", "verityvisuals.config.setting.hud_color", prefix + "color",
					Type.COLOR, moduleLabel);
		}

		add(result, "effects", "verityvisuals.effects.death", "deathEffectEnabled", Type.BOOLEAN);
		add(result, "effects", "verityvisuals.effects.hit", "hitEffectEnabled", Type.BOOLEAN);
		add(result, "effects", "verityvisuals.effects.hit_duration", "hitEffectDuration", Type.NUMBER,
				0.1, 2.0, 0.01);
		add(result, "effects", "verityvisuals.effects.intensity", "hitEffectIntensity", Type.NUMBER,
				0.1, 1.0, 0.01);
		add(result, "effects", "verityvisuals.effects.kill", "killEffectEnabled", Type.BOOLEAN);
		add(result, "effects", "verityvisuals.effects.kill_type", "killEffectType", Type.ENUM,
				"EXPLOSION", "BEAM", "RING", "SPARKLES");
		add(result, "effects", "verityvisuals.effects.particle_count", "hitEffectParticleCount", Type.INTEGER,
				6, 80, 1);
		add(result, "effects", "verityvisuals.effects.particle_size", "hitEffectParticleSize", Type.NUMBER,
				0.2, 2.0, 0.01);
		add(result, "effects", "verityvisuals.effects.particle_count", "effectParticleCount", Type.INTEGER,
				6, 80, 1);
		add(result, "effects", "verityvisuals.effects.particle_size", "effectParticleSize", Type.NUMBER,
				0.2, 2.0, 0.01);
		add(result, "effects", "verityvisuals.effects.kill_duration", "killEffectDuration", Type.NUMBER,
				0.5, 5.0, 0.01);
		add(result, "effects", "verityvisuals.effects.color_mode", "effectColorMode", Type.ENUM,
				"THEME", "WHITE", "CUSTOM");
		add(result, "effects", "verityvisuals.effects.custom_color", "effectCustomColor", Type.COLOR);
		add(result, "appearance", "verityvisuals.effects.death", "deathEffectDuration", Type.NUMBER,
				0.5, 8.0, 0.01);
		add(result, "effects", "verityvisuals.effects.color", "deathEffectColor", Type.COLOR);
		add(result, "effects", "verityvisuals.effects.color", "hitEffectColor", Type.COLOR);

		add(result, "waypoints", "verityvisuals.waypoint.through_walls",
				"waypointThroughWallsEnabled", Type.BOOLEAN);
		if (data.has("waypoints") && data.get("waypoints").isJsonArray()) {
			for (int index = 0; index < data.getAsJsonArray("waypoints").size(); index++) {
				JsonElement element = data.getAsJsonArray("waypoints").get(index);
				if (!element.isJsonObject()) {
					continue;
				}
				String prefix = "waypoints[" + index + "].";
				add(result, "waypoints", "verityvisuals.config.setting.waypoint_enabled",
						prefix + "enabled", Type.BOOLEAN, index + 1);
				add(result, "waypoints", "verityvisuals.config.setting.waypoint_name",
						prefix + "name", Type.TEXT, index + 1);
				add(result, "waypoints", "verityvisuals.config.setting.waypoint_x",
						prefix + "x", Type.NUMBER_INPUT, -30_000_000, 30_000_000, 0.01, index + 1);
				add(result, "waypoints", "verityvisuals.config.setting.waypoint_y",
						prefix + "y", Type.NUMBER_INPUT, -2048, 2048, 0.01, index + 1);
				add(result, "waypoints", "verityvisuals.config.setting.waypoint_z",
						prefix + "z", Type.NUMBER_INPUT, -30_000_000, 30_000_000, 0.01, index + 1);
				add(result, "waypoints", "verityvisuals.config.setting.waypoint_dimension",
						prefix + "dimension", Type.TEXT, index + 1);
				add(result, "waypoints", "verityvisuals.config.setting.waypoint_color",
						prefix + "color", Type.COLOR, index + 1);
			}
		}

		add(result, "auto_swap", "verityvisuals.autoswap.enabled", "autoSwapEnabled", Type.BOOLEAN);
		add(result, "auto_swap", "verityvisuals.autoswap.item_hint", "autoSwapItemId", Type.TEXT);
		add(result, "auto_swap", "verityvisuals.autoswap.activation_key",
				"autoSwapKeyCode", Type.KEYBIND);
		return List.copyOf(result);
	}

	private static void add(List<Setting> settings, @NonNull String category, @NonNull String labelKey,
			@NonNull String path, Type type) {
		settings.add(new Setting(category, path, Objects.requireNonNull(Component.translatable(labelKey)), type,
				Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 0.0, List.of(), 0, maxLength(path)));
	}

	private static void add(List<Setting> settings, @NonNull String category, @NonNull String labelKey,
			@NonNull String path, Type type, String... options) {
		settings.add(new Setting(category, path, Objects.requireNonNull(Component.translatable(labelKey)), type,
				Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 0.0, List.of(options), 0, maxLength(path)));
	}

	private static void add(List<Setting> settings, @NonNull String category, @NonNull String labelKey,
			@NonNull String path, Type type, double minimum, double maximum, double step) {
		settings.add(new Setting(category, path, Objects.requireNonNull(Component.translatable(labelKey)), type,
				minimum, maximum, step, List.of(), 0, maxLength(path)));
	}

	private static void add(List<Setting> settings, @NonNull String category, @NonNull String labelKey,
			@NonNull String path, Type type, @NonNull String moduleLabelKey) {
		settings.add(new Setting(category, path, Objects.requireNonNull(Component.translatable(labelKey,
				Objects.requireNonNull(Component.translatable(moduleLabelKey)))), type,
				Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 0.0, List.of(), 0, maxLength(path)));
	}

	private static void add(List<Setting> settings, @NonNull String category, @NonNull String labelKey,
			@NonNull String path, Type type, double minimum, double maximum, double step,
			@NonNull String moduleLabelKey) {
		settings.add(new Setting(category, path, Objects.requireNonNull(Component.translatable(labelKey,
				Objects.requireNonNull(Component.translatable(moduleLabelKey)))), type,
				minimum, maximum, step, List.of(), 0, maxLength(path)));
	}

	private static void add(List<Setting> settings, @NonNull String category, @NonNull String labelKey,
			@NonNull String path, Type type, int waypointIndex) {
		settings.add(new Setting(category, path,
				Objects.requireNonNull(Component.translatable(labelKey, waypointIndex)), type,
				Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 0.0, List.of(),
				waypointIndex, maxLength(path)));
	}

	private static void add(List<Setting> settings, @NonNull String category, @NonNull String labelKey,
			@NonNull String path, Type type, double minimum, double maximum, double step, int waypointIndex) {
		settings.add(new Setting(category, path,
				Objects.requireNonNull(Component.translatable(labelKey, waypointIndex)), type,
				minimum, maximum, step, List.of(), waypointIndex, maxLength(path)));
	}

	private static int maxLength(String path) {
		if (path.endsWith(".name")) {
			return 32;
		}
		if (path.endsWith(".dimension")) {
			return 256;
		}
		return path.equals("autoSwapItemId") ? 128 : 64;
	}

	private static List<Object> parsePath(String path) {
		List<Object> tokens = new ArrayList<>();
		for (String segment : path.split("\\.")) {
			int indexStart = segment.indexOf('[');
			if (indexStart < 0) {
				tokens.add(segment);
			} else {
				tokens.add(segment.substring(0, indexStart));
				tokens.add(Integer.parseInt(segment.substring(indexStart + 1, segment.length() - 1)));
			}
		}
		return List.copyOf(tokens);
	}

	private static JsonElement readPath(JsonObject root, List<Object> tokens) {
		JsonElement current = root;
		for (Object token : tokens) {
			if (token instanceof String key) {
				if (!current.isJsonObject() || !current.getAsJsonObject().has(key)) {
					return JsonNull.INSTANCE;
				}
				current = current.getAsJsonObject().get(key);
			} else {
				int index = (int) token;
				if (!current.isJsonArray() || index < 0 || index >= current.getAsJsonArray().size()) {
					return JsonNull.INSTANCE;
				}
				current = current.getAsJsonArray().get(index);
			}
		}
		return current;
	}

	private static void writePath(JsonObject root, List<Object> tokens, JsonElement value) {
		JsonElement parent = root;
		for (int index = 0; index < tokens.size() - 1; index++) {
			Object token = tokens.get(index);
			if (token instanceof String key) {
				parent = parent.getAsJsonObject().get(key);
			} else {
				parent = parent.getAsJsonArray().get((int) token);
			}
		}
		Object leaf = tokens.get(tokens.size() - 1);
		if (leaf instanceof String key) {
			parent.getAsJsonObject().add(key, value);
		} else {
			parent.getAsJsonArray().set((int) leaf, value);
		}
	}

	public record Category(@NonNull String id, @NonNull String translationKey) {
	}

	public record Setting(@NonNull String category, @NonNull String path, @NonNull Component label,
			Type type, double minimum, double maximum, double step, List<String> options,
			int index, int maxLength) {
	}

	public enum Type {
		BOOLEAN,
		NUMBER,
		INTEGER,
		COLOR,
		ENUM,
		TEXT,
		KEYBIND,
		NUMBER_INPUT,
		INTEGER_INPUT
	}
}
