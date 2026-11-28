package com.verityvisuals.client.config;

import java.util.List;

public enum HudModule {
	INVENTORY("inventory", 8),
	COORDINATES("coordinates", 8),
	PERFORMANCE("performance", 38),
	KEYSTROKES("keystrokes", 62),
	CPS("cps", 112),
	// Retain these enum values so saved HUD settings remain deserializable.
	ARMOR_STATUS("armor_status", 144),
	POTION_EFFECTS("potion_effects", 210),
	HEALTH_FOOD("health_food", 278),
	TARGET_INFO("target_info", 308),
	DIRECTION("direction", 354);

	private final String id;
	private final int defaultY;
	private static final List<HudModule> VISIBLE_MODULES = List.of(
			INVENTORY, COORDINATES, PERFORMANCE, KEYSTROKES, CPS, TARGET_INFO, DIRECTION);

	HudModule(String id, int defaultY) {
		this.id = id;
		this.defaultY = defaultY;
	}

	public String id() {
		return id;
	}

	public int defaultY() {
		return defaultY;
	}

	public static List<HudModule> visibleModules() {
		return VISIBLE_MODULES;
	}
}
