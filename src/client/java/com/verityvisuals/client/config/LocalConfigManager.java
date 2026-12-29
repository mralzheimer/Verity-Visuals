package com.verityvisuals.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.verityvisuals.client.VerityVisualsClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

public final class LocalConfigManager {
	private static final int FORMAT_VERSION = 1;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path DIRECTORY = FabricLoader.getInstance().getConfigDir()
			.resolve("verityvisuals")
			.resolve("configs");

	private LocalConfigManager() {
	}

	public static List<String> list() throws IOException {
		if (!Files.isDirectory(DIRECTORY)) {
			return List.of();
		}
		try (Stream<Path> files = Files.list(DIRECTORY)) {
			return files
					.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
					.map(path -> path.getFileName().toString())
					.filter(fileName -> fileName.toLowerCase(Locale.ROOT).endsWith(".json"))
					.map(fileName -> fileName.substring(0, fileName.length() - ".json".length()))
					.filter(LocalConfigManager::isValidName)
					.sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
					.toList();
		}
	}

	public static void create(String name) throws IOException {
		String validName = validateName(name);
		if (list().stream().anyMatch(existing -> existing.equalsIgnoreCase(validName))) {
			throw new FileAlreadyExistsException(validName);
		}
		JsonObject document = new JsonObject();
		document.addProperty("formatVersion", FORMAT_VERSION);
		document.add("settings", currentSettings());
		updateMetadata(document, true);
		writeDocument(validName, document, false);
	}

	public static void save(String name) throws IOException {
		String validName = validateName(name);
		JsonObject document = readDocument(validName);
		mergeKnownSettings(document.getAsJsonObject("settings"), currentSettings());
		document.getAsJsonObject("settings").remove("catPhotoEnabled");
		updateMetadata(document, false);
		writeDocument(validName, document, true);
	}

	public static void load(String name) throws IOException {
		applySettings(readDocument(name).getAsJsonObject("settings"));
	}

	public static void delete(String name) throws IOException {
		Path file = fileFor(validateName(name));
		if (!Files.deleteIfExists(file)) {
			throw new IOException("Configuration does not exist: " + name);
		}
	}

	public static JsonObject readDocument(String name) throws IOException {
		Path file = fileFor(validateName(name));
		if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
			throw new IOException("Configuration does not exist: " + name);
		}
		return readDocumentFile(file, name);
	}

	private static JsonObject readDocumentFile(Path file, String displayName) throws IOException {
		try (Reader reader = new InputStreamReader(
				Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS),
				StandardCharsets.UTF_8.newDecoder())) {
			JsonObject document = JsonParser.parseReader(reader).getAsJsonObject();
			validateDocument(document);
			return document;
		} catch (JsonParseException | IllegalStateException | NumberFormatException exception) {
			throw new IOException("Could not parse configuration: " + displayName, exception);
		}
	}

	public static void saveEdited(String name, JsonObject editedDocument) throws IOException {
		String validName = validateName(name);
		validateDocument(editedDocument);
		JsonObject currentDocument = readDocument(validName);
		mergeKnownSettings(currentDocument.getAsJsonObject("settings"),
				editedDocument.getAsJsonObject("settings"));
		currentDocument.getAsJsonObject("settings").remove("catPhotoEnabled");
		updateMetadata(currentDocument, false);
		writeDocument(validName, currentDocument, true);
	}

	public static void applySettings(JsonObject settings) throws IOException {
		validateSettings(settings);
		try {
			if (!VisualSettings.applyConfiguration(settings)) {
				throw new IOException("Incomplete Verity Visuals settings");
			}
			VerityVisualsClient.setOpenMenuKeyId(settings.get("openMenuKey").getAsString());
		} catch (JsonParseException | IllegalStateException | IllegalArgumentException exception) {
			throw new IOException("Could not apply Verity Visuals settings", exception);
		}
		AutoSwapController.setActivationKeyCode(VisualSettings.autoSwapKeyCode);
		VisualSettings.save();
	}

	public static ConfigurationInfo getInfo(String name) throws IOException {
		String validName = validateName(name);
		Path file = fileFor(validName);
		JsonObject document = readDocument(validName);
		BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class,
				LinkOption.NOFOLLOW_LINKS);
		JsonObject metadata = document.has("metadata") && document.get("metadata").isJsonObject()
				? document.getAsJsonObject("metadata")
				: new JsonObject();
		String createdAt = stringValue(metadata, "createdAt");
		if (createdAt == null && attributes.creationTime().toMillis() > 0) {
			createdAt = attributes.creationTime().toInstant().toString();
		}
		String modifiedAt = stringValue(metadata, "modifiedAt");
		if (modifiedAt == null) {
			modifiedAt = attributes.lastModifiedTime().toInstant().toString();
		}
		String modVersion = stringValue(metadata, "modVersion");
		if (modVersion == null) {
			modVersion = "—";
		}

		JsonObject settings = document.getAsJsonObject("settings");
		List<String> enabledModules = new ArrayList<>();
		List<String> disabledModules = new ArrayList<>();
		Map<String, String> moduleLabels = new java.util.LinkedHashMap<>();
		moduleLabels.put("blockOutlineEnabled", "verityvisuals.feature.block_outline");
		moduleLabels.put("chinaHatEnabled", "verityvisuals.feature.china_hat");
		moduleLabels.put("inventoryHudEnabled", "verityvisuals.feature.inventory_hud");
		moduleLabels.put("fullbrightEnabled", "verityvisuals.feature.fullbright");
		moduleLabels.put("deathEffectEnabled", "verityvisuals.effects.death");
		moduleLabels.put("hitEffectEnabled", "verityvisuals.effects.hit");
		moduleLabels.put("killEffectEnabled", "verityvisuals.effects.kill");
		moduleLabels.put("autoSwapEnabled", "key.verityvisuals.auto_swap");
		moduleLabels.put("waypointThroughWallsEnabled", "verityvisuals.waypoint.through_walls");
		for (Map.Entry<String, String> module : moduleLabels.entrySet()) {
			if (settings.get(module.getKey()).getAsBoolean()) {
				enabledModules.add(module.getValue());
			} else {
				disabledModules.add(module.getValue());
			}
		}
		JsonObject hudElements = settings.getAsJsonObject("hudElements");
		for (HudModule hudModule : HudModule.visibleModules()) {
			boolean enabled = hudElements.getAsJsonObject(hudModule.name())
					.get("enabled").getAsBoolean();
			String label = "verityvisuals.hud.module." + hudModule.id();
			(enabled ? enabledModules : disabledModules).add(label);
		}
		return new ConfigurationInfo(validName, file.getFileName().toString(), createdAt,
				modifiedAt, attributes.size(), document.get("formatVersion").getAsInt(),
				modVersion, countConfigurationSettings(settings), List.copyOf(enabledModules),
				List.copyOf(disabledModules));
	}

	private static int countConfigurationSettings(JsonObject settings) {
		JsonObject configurationSettings = settings.deepCopy();
		configurationSettings.remove("catPhotoEnabled");
		return countValues(configurationSettings);
	}

	private static void validateDocument(JsonObject document) throws IOException {
		if (!document.has("formatVersion")
				|| !document.get("formatVersion").isJsonPrimitive()
				|| !document.getAsJsonPrimitive("formatVersion").isNumber()
				|| document.get("formatVersion").getAsDouble() != FORMAT_VERSION
				|| !document.has("settings")
				|| !document.get("settings").isJsonObject()) {
			throw new IOException("Invalid configuration format");
		}
		validateSettings(document.getAsJsonObject("settings"));
	}

	private static void validateSettings(JsonObject settings) throws IOException {
		if (!settings.has("openMenuKey")
				|| !settings.get("openMenuKey").isJsonPrimitive()
				|| !settings.getAsJsonPrimitive("openMenuKey").isString()
				|| !VerityVisualsClient.isValidOpenMenuKeyId(settings.get("openMenuKey").getAsString())
				|| !VisualSettings.isValidConfiguration(settings)) {
			throw new IOException("Invalid or incomplete Verity Visuals settings");
		}
	}

	private static JsonObject currentSettings() {
		JsonObject settings = VisualSettings.exportConfiguration();
		settings.addProperty("openMenuKey", VerityVisualsClient.openMenuKeyId());
		return settings;
	}

	private static void mergeKnownSettings(JsonObject target, JsonObject update) throws IOException {
		for (String key : VisualSettings.exportConfiguration().keySet()) {
			if (!update.has(key)) {
				throw new IOException("Missing setting in edited configuration: " + key);
			}
			if ("hudElements".equals(key)) {
				mergeHudElements(target, update);
			} else if ("waypoints".equals(key)) {
				mergeWaypoints(target, update);
			} else {
				target.add(key, update.get(key).deepCopy());
			}
		}
		if (!update.has("openMenuKey")) {
			throw new IOException("Missing menu key binding in edited configuration");
		}
		target.add("openMenuKey", update.get("openMenuKey").deepCopy());
	}

	private static void mergeHudElements(JsonObject target, JsonObject update) {
		JsonObject targetElements = target.has("hudElements") && target.get("hudElements").isJsonObject()
				? target.getAsJsonObject("hudElements")
				: new JsonObject();
		JsonObject updatedElements = update.getAsJsonObject("hudElements");
		for (HudModule module : HudModule.values()) {
			String moduleName = module.name();
			JsonObject updatedModule = updatedElements.getAsJsonObject(moduleName);
			JsonObject targetModule = targetElements.has(moduleName)
					&& targetElements.get(moduleName).isJsonObject()
					? targetElements.getAsJsonObject(moduleName)
					: new JsonObject();
			for (Map.Entry<String, JsonElement> setting : updatedModule.entrySet()) {
				targetModule.add(setting.getKey(), setting.getValue().deepCopy());
			}
			targetElements.add(moduleName, targetModule);
		}
		target.add("hudElements", targetElements);
	}

	private static void mergeWaypoints(JsonObject target, JsonObject update) {
		JsonArray oldWaypoints = target.has("waypoints") && target.get("waypoints").isJsonArray()
				? target.getAsJsonArray("waypoints")
				: new JsonArray();
		Map<String, JsonObject> oldById = new HashMap<>();
		for (JsonElement element : oldWaypoints) {
			if (element.isJsonObject() && element.getAsJsonObject().has("id")
					&& element.getAsJsonObject().get("id").isJsonPrimitive()) {
				oldById.put(element.getAsJsonObject().get("id").getAsString(),
						element.getAsJsonObject());
			}
		}
		JsonArray updatedWaypoints = update.getAsJsonArray("waypoints");
		JsonArray mergedWaypoints = new JsonArray();
		for (JsonElement element : updatedWaypoints) {
			JsonObject updatedWaypoint = element.getAsJsonObject();
			String id = updatedWaypoint.get("id").getAsString();
			JsonObject mergedWaypoint = oldById.containsKey(id)
					? oldById.get(id).deepCopy()
					: new JsonObject();
			for (Map.Entry<String, JsonElement> field : updatedWaypoint.entrySet()) {
				mergedWaypoint.add(field.getKey(), field.getValue().deepCopy());
			}
			mergedWaypoints.add(mergedWaypoint);
		}
		target.add("waypoints", mergedWaypoints);
	}

	private static int countValues(JsonElement element) {
		if (element.isJsonObject()) {
			int count = 0;
			for (Map.Entry<String, JsonElement> child : element.getAsJsonObject().entrySet()) {
				count += countValues(child.getValue());
			}
			return count;
		}
		if (element.isJsonArray()) {
			int count = 0;
			for (JsonElement child : element.getAsJsonArray()) {
				count += countValues(child);
			}
			return count;
		}
		return 1;
	}

	private static String stringValue(JsonObject object, String key) {
		return object.has(key) && object.get(key).isJsonPrimitive()
				&& object.getAsJsonPrimitive(key).isString()
				? object.get(key).getAsString()
				: null;
	}

	private static void updateMetadata(JsonObject document, boolean create) {
		Instant now = Instant.now();
		JsonObject metadata = document.has("metadata") && document.get("metadata").isJsonObject()
				? document.getAsJsonObject("metadata")
				: new JsonObject();
		if (create) {
			metadata.addProperty("createdAt", now.toString());
		}
		metadata.addProperty("modifiedAt", now.toString());
		FabricLoader.getInstance().getModContainer(VerityVisualsClient.MOD_ID)
				.ifPresent(container -> metadata.addProperty(
						"modVersion", container.getMetadata().getVersion().getFriendlyString()));
		document.add("metadata", metadata);
	}

	private static void writeDocument(String name, JsonObject document, boolean replaceExisting)
			throws IOException {
		validateDocument(document);
		Files.createDirectories(DIRECTORY);
		Path destination = fileFor(name);
		Path temporary = Files.createTempFile(DIRECTORY, ".verityvisuals-", ".tmp");
		try {
			Files.writeString(temporary, GSON.toJson(document),
					StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
			JsonObject written = JsonParser.parseString(Files.readString(temporary)).getAsJsonObject();
			validateDocument(written);
			if (replaceExisting) {
				try {
					Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE,
							StandardCopyOption.REPLACE_EXISTING);
				} catch (AtomicMoveNotSupportedException exception) {
					Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
				}
			} else {
				Files.move(temporary, destination);
			}
		} catch (JsonParseException | IllegalStateException | NumberFormatException exception) {
			throw new IOException("Could not validate configuration before writing: " + name, exception);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	public record ConfigurationInfo(String name, String fileName, String createdAt,
			String modifiedAt, long fileSize, int formatVersion, String modVersion,
			int settingCount, List<String> enabledModules, List<String> disabledModules) {
	}

	public static boolean isValidName(String name) {
		if (name == null || name.isBlank()) {
			return false;
		}
		String normalized = name.strip();
		if (normalized.length() > 64 || normalized.equals(".") || normalized.equals("..")
				|| normalized.endsWith(".") || normalized.endsWith(" ")) {
			return false;
		}
		for (int index = 0; index < normalized.length(); index++) {
			char character = normalized.charAt(index);
			if (Character.isISOControl(character)
					|| "<>:\"/\\|?*".indexOf(character) >= 0) {
				return false;
			}
		}
		String deviceName = normalized.split("\\.", 2)[0].toUpperCase(Locale.ROOT);
		return !deviceName.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]");
	}

	private static String validateName(String name) throws IOException {
		if (!isValidName(name)) {
			throw new IOException("Invalid configuration name");
		}
		return name.strip();
	}

	private static Path fileFor(String name) {
		return DIRECTORY.resolve(name + ".json").normalize();
	}

}
