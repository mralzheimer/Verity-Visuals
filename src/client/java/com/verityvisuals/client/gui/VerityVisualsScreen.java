package com.verityvisuals.client.gui;

import com.verityvisuals.client.VerityVisualsClient;
import com.verityvisuals.client.config.AutoSwapController;
import com.verityvisuals.client.config.HudElementConfig;
import com.verityvisuals.client.config.HudModule;
import com.verityvisuals.client.config.VisualSettings;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import com.verityvisuals.client.config.Waypoint;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public final class VerityVisualsScreen extends Screen {
	private static final int PANEL_WIDTH = 640;
	private static final int PANEL_HEIGHT = 420;
	private static final int WAYPOINT_PAGE_SIZE = 9;
	private static final int TEXT = 0xFFF2F2F2;
	private static final int MUTED = 0xFF92969D;
	private static final int PANEL = 0xF018191C;
	private static final int AUTO_SWAP_ERROR_COLOR = 0xFFFF7777;
	private static final int CAT_PHOTO_ACTIVATION_COLOR = 0xFF55D66B;
	private static final int CAT_PHOTO_DEACTIVATION_COLOR = 0xFFFF5555;
	private static final Tab[] TABS = Tab.values();
	private static final @NonNull Identifier CAT_PHOTO_TEXTURE = Identifier
			.fromNamespaceAndPath(VerityVisualsClient.MOD_ID, "textures/gui/cat_photo.png");
	private static final Bounds CAT_PHOTO_IMAGE = new Bounds(77, 266, 96, 128);

	private final Map<String, Float> hoverValues = new HashMap<>();
	private final Map<String, Float> toggleValues = new HashMap<>();
	private final Map<String, Float> sliderValues = new HashMap<>();
	private final Map<String, Bounds> controlBounds = new HashMap<>();
	private final Map<String, SliderBounds> sliderBounds = new HashMap<>();
	private final long openedAt = System.nanoTime();
	private Tab selectedTab = Tab.HUD;
	private HudModule selectedHud = HudModule.INVENTORY;
	private long tabChangedAt = System.nanoTime();
	private long closingAt;
	private String draggingSlider;
	private @Nullable Layout sliderDragLayout;
	private boolean resetConfirmation;
	private @Nullable String notificationKey;
	private @Nullable AutoSwapFeedback autoSwapFeedback;
	private long notificationAt;
	private float cursorGlowX = Float.NaN;
	private float cursorGlowY = Float.NaN;
	private long cursorGlowUpdatedAt;
	private int selectedWaypoint = -1;
	private int waypointPage;
	private @NonNull String waypointName = "";
	private @NonNull String waypointX = "";
	private @NonNull String waypointY = "";
	private @NonNull String waypointZ = "";
	private @Nullable String activeTextField;
	private @NonNull String autoSwapItemDraft = VisualSettings.autoSwapItemId;
	private @Nullable EditBox waypointNameInput;
	private @Nullable EditBox waypointXInput;
	private @Nullable EditBox waypointYInput;
	private @Nullable EditBox waypointZInput;
	private @Nullable EditBox autoSwapItemInput;
	private @Nullable EditBox redInput;
	private @Nullable EditBox greenInput;
	private @Nullable EditBox blueInput;
	private boolean capturingAutoSwapKey;
	private @Nullable String activeRgbField;
	private @Nullable String activeColorId;
	private @Nullable String activeRgbPreset;
	private int rgbRed;
	private int rgbGreen;
	private int rgbBlue;

	public VerityVisualsScreen() {
		super(Component.translatable("verityvisuals.menu.title"));
		try {
			if (VisualSettings.selectedMenuTab == null) {
				throw new IllegalArgumentException("Saved menu tab is missing");
			}
			selectedTab = Tab.valueOf(VisualSettings.selectedMenuTab);
		} catch (IllegalArgumentException exception) {
			selectedTab = Tab.HUD;
			VerityVisualsClient.LOGGER.warn("Ignoring invalid saved menu tab '{}'",
					VisualSettings.selectedMenuTab);
			VisualSettings.selectedMenuTab = Tab.HUD.name();
		}
	}

	@Override
	protected void init() {
		super.init();
		waypointNameInput = createTextInput(318, 112, 280, 24,
				Objects.requireNonNull(Component.translatable("verityvisuals.waypoint.name.placeholder")),
				32, waypointName, (@NonNull String value) -> waypointName = value);
		waypointXInput = createCoordinateInput(318, 146, 86,
				Objects.requireNonNull(Component.translatable("verityvisuals.waypoint.x.placeholder")), waypointX,
				(@NonNull String value) -> waypointX = value);
		waypointYInput = createCoordinateInput(412, 146, 86,
				Objects.requireNonNull(Component.translatable("verityvisuals.waypoint.y.placeholder")), waypointY,
				(@NonNull String value) -> waypointY = value);
		waypointZInput = createCoordinateInput(506, 146, 92,
				Objects.requireNonNull(Component.translatable("verityvisuals.waypoint.z.placeholder")), waypointZ,
				(@NonNull String value) -> waypointZ = value);
		autoSwapItemInput = createTextInput(24, 120, 280, 24,
				Objects.requireNonNull(Component.translatable("verityvisuals.autoswap.item_hint")),
				64, autoSwapItemDraft, (@NonNull String value) -> {
					autoSwapItemDraft = value;
					autoSwapFeedback = null;
				});
		int rgbX = (PANEL_WIDTH - 360) / 2;
		int rgbY = (PANEL_HEIGHT - 260) / 2;
		redInput = createRgbInput(rgbX + 30, rgbY + 128, rgbRed,
				value -> rgbRed = clampRgb(value));
		greenInput = createRgbInput(rgbX + 112, rgbY + 128, rgbGreen,
				value -> rgbGreen = clampRgb(value));
		blueInput = createRgbInput(rgbX + 194, rgbY + 128, rgbBlue,
				value -> rgbBlue = clampRgb(value));
	}

	private EditBox createRgbInput(int x, int y, int value, Consumer<@NonNull String> responder) {
		EditBox input = new EditBox(font, x + 8, y + 2, 48, 20, Component.empty());
		input.setMaxLength(3);
		input.setBordered(false);
		input.setTextColor(TEXT);
		input.setTextColorUneditable(TEXT);
		input.setFilter(rgbValue -> isRgbInput(Objects.requireNonNull(rgbValue)));
		input.setResponder(responder);
		input.setValue(Objects.requireNonNull(Integer.toString(value)));
		return input;
	}

	private EditBox createCoordinateInput(int x, int y, int width, @NonNull Component hint,
			@NonNull String value, @NonNull Consumer<@NonNull String> responder) {
		EditBox input = createTextInput(x, y, width, 24, hint, 16, value, responder);
		input.setFilter(VerityVisualsScreen::isCoordinateInput);
		return input;
	}

	private EditBox createTextInput(int x, int y, int width, int height,
			@NonNull Component hint, int maxLength, @NonNull String value,
			@NonNull Consumer<@NonNull String> responder) {
		EditBox input = new EditBox(font, x + 8, y + 2, width - 16, height - 4,
				Component.empty());
		input.setMaxLength(maxLength);
		input.setBordered(false);
		input.setTextColor(TEXT);
		input.setTextColorUneditable(TEXT);
		input.setHint(hint);
		input.setResponder(responder);
		input.setValue(value);
		return input;
	}

	public void requestClose() {
		if (closingAt == 0L) {
			closingAt = System.nanoTime();
		}
	}

	@Override
	public void render(@NonNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		controlBounds.clear();
		sliderBounds.clear();
		float animation = animationProgress();
		if (closingAt != 0L && animation <= 0.0F) {
			Minecraft.getInstance().setScreen(null);
			return;
		}

		Layout layout = getLayout(animation);
		int backdropAlpha = Math.round(0x88 * animation);
		graphics.fill(0, 0, width, height, backdropAlpha << 24 | 0x0008090B);
		if (VisualSettings.menuGlowEnabled) {
			drawCursorGlow(graphics, mouseX, mouseY);
		}
		float panelX = layout.offsetX;
		float panelY = layout.offsetY;
		float panelMouseX = layout.toPanelX(mouseX);
		float panelMouseY = layout.toPanelY(mouseY);
		float contentTransition = Math.min(1.0F,
				(System.nanoTime() - tabChangedAt) / 180_000_000.0F);
		float transitionOffset = (1.0F - ease(contentTransition)) * 14.0F;
		float contentMouseX = panelMouseX - transitionOffset;

		graphics.pose().pushMatrix();
		graphics.pose().translate(panelX, panelY);
		graphics.pose().scale(layout.scale, layout.scale);
		int panelColor = withOpacity(PANEL,
				VisualSettings.menuTransparency * (0.78F + 0.22F * animation));
		int accent = VisualSettings.menuAccentColor;
		drawRoundedPanel(graphics, 0, 0, PANEL_WIDTH, PANEL_HEIGHT, 12, panelColor);
		graphics.fill(0, 0, PANEL_WIDTH, 3, accent);
		graphics.drawString(font, Component.translatable("verityvisuals.menu.title"),
				18, 15, TEXT, false);
		@NonNull
		String version = Objects.requireNonNull(FabricLoader.getInstance()
				.getModContainer(VerityVisualsClient.MOD_ID)
				.orElseThrow()
				.getMetadata()
				.getVersion()
				.getFriendlyString());
		graphics.drawString(font, version,
				PANEL_WIDTH - font.width(version) - 18, 16, accent, false);
		drawTabs(graphics, panelMouseX, panelMouseY);

		graphics.pose().pushMatrix();
		graphics.pose().translate(transitionOffset, 0.0F);
		switch (selectedTab) {
			case HUD -> drawHudTab(graphics, contentMouseX, panelMouseY);
			case VISUALS -> drawVisualsTab(graphics, contentMouseX, panelMouseY);
			case EFFECTS -> drawEffectsTab(graphics, contentMouseX, panelMouseY);
			case WAYPOINTS -> drawWaypointsTab(graphics, contentMouseX, panelMouseY);
			case AUTO_SWAP -> drawAutoSwapTab(graphics, contentMouseX, panelMouseY);
			case SETTINGS -> drawSettingsTab(graphics, contentMouseX, panelMouseY);
		}
		graphics.pose().popMatrix();

		graphics.fill(16, PANEL_HEIGHT - 20, PANEL_WIDTH - 16, PANEL_HEIGHT - 19, 0xFF34363A);
		Component hint = Component.translatable(
				"verityvisuals.menu.close_hint", VerityVisualsClient.openMenuKeyName());
		Component fittedHint = fitText(hint, PANEL_WIDTH - 36);
		graphics.drawString(font, fittedHint,
				18, PANEL_HEIGHT - 14, MUTED, false);
		String notification = notificationKey;
		if (notification != null && System.nanoTime() - notificationAt < 1_800_000_000L) {
			Component message = Component.translatable(notification);
			Component fittedMessage = fitText(message, 220);
			graphics.drawString(font, fittedMessage,
					PANEL_WIDTH - font.width(fittedMessage) - 20,
					PANEL_HEIGHT - 14, accent, false);
		}
		if (resetConfirmation) {
			drawResetConfirmation(graphics, panelMouseX, panelMouseY);
		}
		if (activeColorId != null) {
			drawRgbEditor(graphics, panelMouseX, panelMouseY);
		}
		graphics.pose().popMatrix();

		Component tooltip = tooltipAt(contentMouseX, panelMouseY);
		if (tooltip != null) {
			graphics.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
		}
	}

	private void drawCursorGlow(GuiGraphics graphics, int mouseX, int mouseY) {
		long now = System.nanoTime();
		float deltaSeconds = cursorGlowUpdatedAt == 0L
				? 0.0F
				: Math.min(0.1F, (now - cursorGlowUpdatedAt) / 1_000_000_000.0F);
		cursorGlowUpdatedAt = now;
		if (Float.isNaN(cursorGlowX) || Float.isNaN(cursorGlowY)) {
			cursorGlowX = mouseX;
			cursorGlowY = mouseY;
		} else {
			float interpolation = 1.0F - (float) Math.exp(-12.0F * deltaSeconds);
			cursorGlowX += (mouseX - cursorGlowX) * interpolation;
			cursorGlowY += (mouseY - cursorGlowY) * interpolation;
		}

		float radius = 92.0F;
		int slices = 48;
		float sliceHeight = radius * 2.0F / slices;
		int color = VisualSettings.cursorGlowColor & 0x00FFFFFF;
		for (int index = 0; index < slices; index++) {
			float normalizedY = -1.0F + (index + 0.5F) * 2.0F / slices;
			float radial = Math.max(0.0F, 1.0F - normalizedY * normalizedY);
			float halfWidth = radius * (float) Math.sqrt(radial);
			int alpha = Math.round(18.0F * radial * radial);
			if (alpha == 0) {
				continue;
			}
			int top = Math.round(cursorGlowY - radius + index * sliceHeight);
			int bottom = Math.round(cursorGlowY - radius + (index + 1) * sliceHeight);
			graphics.fill(Math.round(cursorGlowX - halfWidth), top,
					Math.round(cursorGlowX + halfWidth), bottom, alpha << 24 | color);
		}
	}

	private void drawTabs(GuiGraphics graphics, float mouseX, float mouseY) {
		for (int index = 0; index < TABS.length; index++) {
			Tab tab = TABS[index];
			int x = tabX(index);
			controlBounds.put("tab." + tab.name(), new Bounds(x, 43, 98, 25));
			boolean selected = tab == selectedTab;
			float hover = animate(hoverValues, "tab." + tab.name(),
					inside(mouseX, mouseY, x, 43, 98, 25) ? 1.0F : 0.0F);
			drawRoundedPanel(graphics, x, 43, 98, 25, 7,
					selected ? 0xFF303136 : interpolateColor(0xFF202124, 0xFF292A2E, hover));
			if (selected) {
				graphics.fill(x, 66, x + 98, 68, VisualSettings.menuAccentColor);
			}
			graphics.drawCenteredString(font, fitText(Component.translatable(tab.translationKey), 88),
					x + 49, 51, selected ? TEXT : MUTED);
		}
	}

	private static int tabX(int index) {
		int totalWidth = TABS.length * 98 + (TABS.length - 1) * 4;
		return (PANEL_WIDTH - totalWidth) / 2 + index * 102;
	}

	private void drawHudTab(GuiGraphics graphics, float mouseX, float mouseY) {
		graphics.drawString(font, Component.translatable("verityvisuals.menu.hud_catalog"),
				18, 78, MUTED, false);
		for (int index = 0; index < HudModule.visibleModules().size(); index++) {
			HudModule module = HudModule.visibleModules().get(index);
			int y = 93 + index * 24;
			boolean selected = module == selectedHud;
			float hover = animate(hoverValues, "hud." + module.name(),
					inside(mouseX, mouseY, 18, y, 214, 21) ? 1.0F : 0.0F);
			drawRoundedPanel(graphics, 18, y, 214, 21, 6, selected
					? 0xFF303136
					: interpolateColor(0xFF202124, 0xFF2C2D31, hover));
			graphics.drawString(font,
					fitText(Component.translatable("verityvisuals.hud.module." + module.id()), 152),
					26, y + 6, TEXT, false);
			drawToggle(graphics, "hud." + module.name(), 188, y + 4,
					hudEnabled(module), mouseX, mouseY);
		}
		if (VisualSettings.catPhotoEnabled) {
			drawCatPhoto(graphics, CAT_PHOTO_IMAGE.x(), CAT_PHOTO_IMAGE.y(),
					CAT_PHOTO_IMAGE.width(), CAT_PHOTO_IMAGE.height());
		}

		HudElementConfig config = VisualSettings.hudElement(selectedHud);
		drawRoundedPanel(graphics, 248, 80, 374, 318, 9, 0x77202023);
		graphics.drawString(font,
				Component.translatable("verityvisuals.hud.general_title"),
				262, 90, MUTED, false);
		drawMiniToggle(graphics, "hud.global_scale", 262, 104,
				Component.translatable("verityvisuals.setting.hud_global_scale_enable"),
				VisualSettings.globalHudScaleEnabled, mouseX, mouseY);
		drawSlider(graphics, "hudGlobalScale", 262, 128, 270,
				VisualSettings.hudGlobalScale, 0.40F, 1.00F,
				Component.translatable("verityvisuals.setting.hud_global_scale"));
		drawMiniToggle(graphics, "hud.global_color", 262, 168,
				Component.translatable("verityvisuals.setting.hud_global_color_enable"),
				VisualSettings.globalHudColorEnabled, mouseX, mouseY);
		drawColorButton(graphics, "hudColorAll", 262, 190, 270, 24,
				Component.translatable("verityvisuals.settings.hud_color_all"),
				VisualSettings.hudColor, mouseX, mouseY);
		graphics.fill(262, 220, 608, 221, 0xFF34363A);
		graphics.drawString(font,
				Component.translatable("verityvisuals.hud.module." + selectedHud.id()),
				262, 226, TEXT, false);
		drawSlider(graphics, "elementScale", 262, 238, 270,
				config.scale, 0.40F, 1.00F,
				Component.translatable("verityvisuals.setting.element_scale"));
		int actionY = selectedHud == HudModule.INVENTORY ? 370 : 294;
		if (selectedHud == HudModule.INVENTORY) {
			graphics.drawString(font, Component.translatable("verityvisuals.menu.inventory_components"),
					262, 274, MUTED, false);
			drawMiniToggle(graphics, "legacy.armor", 262, 290,
					Component.translatable("verityvisuals.setting.hud_armor"), VisualSettings.showArmor,
					mouseX, mouseY);
			drawMiniToggle(graphics, "legacy.hotbar", 440, 290,
					Component.translatable("verityvisuals.setting.hud_hotbar"), VisualSettings.showInventory,
					mouseX, mouseY);
			drawMiniToggle(graphics, "legacy.effects", 262, 310,
					Component.translatable("verityvisuals.setting.hud_effects"), VisualSettings.showEffects,
					mouseX, mouseY);
			drawMiniToggle(graphics, "legacy.vitals", 440, 310,
					Component.translatable("verityvisuals.setting.hud_vitals"), VisualSettings.showVitals,
					mouseX, mouseY);
			drawMiniToggle(graphics, "legacy.selected", 262, 330,
					Component.translatable("verityvisuals.setting.hud_selected_item"),
					VisualSettings.showSelectedItem, mouseX, mouseY);
		}
		graphics.drawString(font, Component.translatable("verityvisuals.setting.hud_color"),
				262, actionY - 16, MUTED, false);
		graphics.drawString(font, Component.translatable("verityvisuals.hud.position",
				config.x < 0 ? Component.translatable("verityvisuals.hud.anchor.auto")
						: Component.literal(Objects.requireNonNull(Integer.toString(config.x))),
				config.y),
				412, actionY - 16, MUTED, false);
		drawColorButton(graphics, "hudColor", 262, actionY, 138, 24,
				Component.translatable("verityvisuals.setting.change_color"),
				VisualSettings.hudElement(selectedHud).color, mouseX, mouseY);
		drawButton(graphics, "editHud", 412, actionY, 196, 24,
				Component.translatable("verityvisuals.hud_editor.open"), mouseX, mouseY);
	}

	static void drawCatPhoto(GuiGraphics graphics, int x, int y, int width, int height) {
		graphics.blit(CAT_PHOTO_TEXTURE, x, y, x + width, y + height,
				0.0F, 1.0F, 0.0F, 1.0F);
	}

	private void drawVisualsTab(GuiGraphics graphics, float mouseX, float mouseY) {
		drawSection(graphics, 20, 84, "verityvisuals.feature.block_outline");
		drawMiniToggle(graphics, "visual.outline", 450, 82,
				Component.translatable("verityvisuals.state.enabled"), VisualSettings.blockOutlineEnabled,
				mouseX, mouseY);
		drawSlider(graphics, "outlineThickness", 30, 116, 270,
				VisualSettings.outlineThickness, 1.0F, 6.0F,
				Component.translatable("verityvisuals.setting.outline_thickness"));
		drawColorButton(graphics, "outlineColor", 326, 124, 170, 25,
				Component.translatable("verityvisuals.setting.outline_color"),
				VisualSettings.outlineColor, mouseX, mouseY);

		drawSection(graphics, 20, 164, "verityvisuals.feature.china_hat");
		drawMiniToggle(graphics, "visual.hat", 450, 162,
				Component.translatable("verityvisuals.state.enabled"), VisualSettings.chinaHatEnabled,
				mouseX, mouseY);
		drawSlider(graphics, "hatSize", 30, 196, 270,
				VisualSettings.chinaHatSize, 0.4F, 1.3F,
				Component.translatable("verityvisuals.setting.hat_size"));
		drawSlider(graphics, "hatHeight", 326, 196, 270,
				VisualSettings.chinaHatHeight, 0.25F, 1.0F,
				Component.translatable("verityvisuals.setting.hat_height"));
		drawSlider(graphics, "hatOpacity", 30, 246, 270,
				VisualSettings.chinaHatOpacity, 0.1F, 1.0F,
				Component.translatable("verityvisuals.setting.hat_opacity"));
		drawColorButton(graphics, "hatColor", 326, 254, 170, 25,
				Component.translatable("verityvisuals.setting.hat_color"),
				VisualSettings.chinaHatColor, mouseX, mouseY);

		drawSection(graphics, 20, 296, "verityvisuals.feature.fullbright");
		drawMiniToggle(graphics, "visual.brightness", 450, 294,
				Component.translatable("verityvisuals.state.enabled"), VisualSettings.fullbrightEnabled,
				mouseX, mouseY);
		drawSlider(graphics, "brightness", 326, 334, 270,
				VisualSettings.brightness, 0.6F, 1.0F,
				Component.translatable("verityvisuals.setting.brightness_intensity"));
	}

	private void drawEffectsTab(GuiGraphics graphics, float mouseX, float mouseY) {
		graphics.drawString(font, Component.translatable("verityvisuals.effects.hit"),
				24, 84, TEXT, false);
		drawMiniToggle(graphics, "effect.hit", 450, 82,
				Component.translatable("verityvisuals.state.enabled"), VisualSettings.hitEffectEnabled,
				mouseX, mouseY);
		drawSlider(graphics, "hitDuration", 32, 112, 280,
				VisualSettings.hitEffectDuration, 0.1F, 2.0F,
				Component.translatable("verityvisuals.effects.hit_duration"));
		drawSlider(graphics, "hitParticleCount", 344, 112, 260,
				VisualSettings.hitEffectParticleCount, 6.0F, 80.0F,
				Component.translatable("verityvisuals.effects.particle_count"));
		drawSlider(graphics, "hitParticleSize", 32, 148, 280,
				VisualSettings.hitEffectParticleSize, 0.2F, 2.0F,
				Component.translatable("verityvisuals.effects.particle_size"));
		drawColorButton(graphics, "hitColor", 344, 154, 260, 25,
				Component.translatable("verityvisuals.effects.color"),
				VisualSettings.hitEffectColor, mouseX, mouseY);

		graphics.fill(22, 188, PANEL_WIDTH - 22, 189, 0xFF34363A);
		graphics.drawString(font, Component.translatable("verityvisuals.effects.kill"),
				24, 200, TEXT, false);
		drawMiniToggle(graphics, "effect.kill", 450, 198,
				Component.translatable("verityvisuals.state.enabled"), VisualSettings.killEffectEnabled,
				mouseX, mouseY);
		drawButton(graphics, "killEffectType", 32, 226, 280, 25,
				Component.translatable("verityvisuals.effects.kill_type",
						Component.translatable("verityvisuals.effects.kill."
								+ VisualSettings.killEffectType.toLowerCase(Locale.ROOT))),
				mouseX, mouseY);
		drawSlider(graphics, "killDuration", 344, 218, 260,
				VisualSettings.killEffectDuration, 0.5F, 5.0F,
				Component.translatable("verityvisuals.effects.kill_duration"));
		drawSlider(graphics, "effectCount", 32, 260, 280,
				VisualSettings.effectParticleCount, 6.0F, 80.0F,
				Component.translatable("verityvisuals.effects.particle_count"));
		drawSlider(graphics, "effectSize", 344, 260, 260,
				VisualSettings.effectParticleSize, 0.2F, 2.0F,
				Component.translatable("verityvisuals.effects.particle_size"));
		drawButton(graphics, "effectColorMode", 32, 294, 280, 25,
				Component.translatable("verityvisuals.effects.color_mode",
						Component.translatable("verityvisuals.effects.color."
								+ VisualSettings.effectColorMode.toLowerCase(Locale.ROOT))),
				mouseX, mouseY);
		if ("CUSTOM".equals(VisualSettings.effectColorMode)) {
			drawColorButton(graphics, "effectCustomColor", 344, 294, 260, 25,
					Component.translatable("verityvisuals.effects.custom_color"),
					VisualSettings.effectCustomColor, mouseX, mouseY);
		}
		graphics.drawWordWrap(font,
				Component.translatable("verityvisuals.effects.description"),
				24, 330, PANEL_WIDTH - 48, MUTED);
	}

	private void drawWaypointsTab(GuiGraphics graphics, float mouseX, float mouseY) {
		graphics.drawString(font, Component.translatable("verityvisuals.waypoint.list"), 24, 92, TEXT, false);
		graphics.fill(24, 112, 290, 370, 0x77202023);
		int pageCount = Math.max(1,
				(VisualSettings.waypoints.size() + WAYPOINT_PAGE_SIZE - 1) / WAYPOINT_PAGE_SIZE);
		waypointPage = Math.min(waypointPage, pageCount - 1);
		int start = waypointPage * WAYPOINT_PAGE_SIZE;
		int end = Math.min(VisualSettings.waypoints.size(), start + WAYPOINT_PAGE_SIZE);
		int visible = 0;
		for (int index = start; index < end; index++) {
			Waypoint waypoint = VisualSettings.waypoints.get(index);
			int y = 118 + visible * 24;
			boolean selected = index == selectedWaypoint;
			graphics.fill(28, y, 286, y + 21, selected ? 0xFF303136 : 0xFF242529);
			graphics.fill(32, y + 5, 36, y + 16, waypoint.color);
			Minecraft minecraft = Minecraft.getInstance();
			var player = minecraft.player;
			String distanceText = null;
			if (player != null && minecraft.level != null
					&& currentDimension(minecraft).equals(Waypoint.sanitizeDimension(waypoint.dimension))) {
				double distance = player.position().distanceTo(
						new Vec3(waypoint.x, waypoint.y, waypoint.z));
				distanceText = Math.round(distance) + "m";
			}
			int nameWidth = distanceText == null ? 160 : Math.max(0, 164 - font.width(distanceText));
			graphics.drawString(font, fitText(
					Component.literal(Objects.requireNonNull(Waypoint.normalizeName(waypoint.name))),
					nameWidth), 42, y + 6, TEXT, false);
			if (distanceText != null) {
				graphics.drawString(font, Component.literal(distanceText),
						210 - font.width(distanceText), y + 6, MUTED, false);
			}
			drawToggle(graphics, "waypoint." + index, 250, y + 4, waypoint.enabled, mouseX, mouseY);
			visible++;
		}
		if (pageCount > 1) {
			drawButton(graphics, "waypointPrevious", 28, 340, 36, 22,
					Component.literal("<"), mouseX, mouseY);
			graphics.drawCenteredString(font, Component.literal((waypointPage + 1) + "/" + pageCount),
					157, 347, MUTED);
			drawButton(graphics, "waypointNext", 250, 340, 36, 22,
					Component.literal(">"), mouseX, mouseY);
		}
		graphics.drawString(font, Component.translatable("verityvisuals.waypoint.editor"), 318, 92, TEXT, false);
		drawTextField(graphics, "waypoint.name", 318, 112, 280, 24, mouseX, mouseY);
		drawTextField(graphics, "waypoint.x", 318, 146, 86, 24, mouseX, mouseY);
		drawTextField(graphics, "waypoint.y", 412, 146, 86, 24, mouseX, mouseY);
		drawTextField(graphics, "waypoint.z", 506, 146, 92, 24, mouseX, mouseY);
		drawButton(graphics, "waypointNew", 318, 184, 130, 28,
				Component.translatable("verityvisuals.waypoint.new"), mouseX, mouseY);
		drawButton(graphics, "waypointSave", 456, 184, 142, 28,
				Component.translatable("verityvisuals.waypoint.save"), mouseX, mouseY);
		drawButton(graphics, "waypointDelete", 318, 220, 130, 28,
				Component.translatable("verityvisuals.waypoint.delete"), mouseX, mouseY);
		drawButton(graphics, "waypointCurrent", 456, 220, 142, 28,
				Component.translatable("verityvisuals.waypoint.use_current"), mouseX, mouseY);
		drawColorButton(graphics, "waypointColor", 318, 256, 280, 28,
				Component.translatable("verityvisuals.setting.change_color"),
				selectedWaypoint >= 0 && selectedWaypoint < VisualSettings.waypoints.size()
						? VisualSettings.waypoints.get(selectedWaypoint).color
						: 0xFFFFC900,
				mouseX, mouseY);
		drawMiniToggle(graphics, "waypoint.through_walls", 318, 296,
				Component.translatable("verityvisuals.waypoint.through_walls"),
				VisualSettings.waypointThroughWallsEnabled, mouseX, mouseY);
	}

	private void drawTextField(@NonNull GuiGraphics graphics, @NonNull String id, int x, int y, int width, int height,
			float mouseX, float mouseY) {
		controlBounds.put(id, new Bounds(x, y, width, height));
		EditBox input = textInput(id);
		if (input == null) {
			return;
		}
		boolean focused = id.equals(activeTextField);
		float hover = inside(mouseX, mouseY, x, y, width, height) ? 1.0F : 0.0F;
		drawRoundedPanel(graphics, x, y, width, height, 6,
				interpolateColor(0xFF202124, 0xFF303136, hover));
		if (focused) {
			graphics.fill(x, y, x + width, y + 2, VisualSettings.menuAccentColor);
		}
		input.render(graphics, Math.round(mouseX), Math.round(mouseY), 0.0F);
	}

	private void drawAutoSwapTab(@NonNull GuiGraphics graphics, float mouseX, float mouseY) {
		drawMiniToggle(graphics, "autoswap.enabled", 24, 92,
				Component.translatable("verityvisuals.state.enabled"), VisualSettings.autoSwapEnabled,
				mouseX, mouseY);
		drawTextField(graphics, "autoswap.item", 24, 120, 280, 24, mouseX, mouseY);
		drawButton(graphics, "autoswap.save", 314, 120, 140, 24,
				Component.translatable("verityvisuals.autoswap.save"), mouseX, mouseY);
		AutoSwapFeedback feedback = autoSwapFeedback;
		if (feedback != null) {
			graphics.drawString(font, feedback.message(), 24, 152, feedback.color(), false);
		}
		graphics.drawString(font, Component.translatable("verityvisuals.autoswap.activation_key"),
				24, 170, TEXT, false);
		drawButton(graphics, "autoswap.key", 24, 188, 260, 28,
				capturingAutoSwapKey
						? Component.translatable("verityvisuals.autoswap.press_key")
						: Component.translatable("verityvisuals.autoswap.key_binding",
								AutoSwapController.activationKeyName()),
				mouseX, mouseY);
		if (AutoSwapController.hasHotbarKeyConflict()) {
			graphics.drawString(font, Component.translatable("verityvisuals.autoswap.key_conflict"),
					24, 220, 0xFFFF7777, false);
		}
		graphics.drawWordWrap(font,
				Component.translatable("verityvisuals.autoswap.description"),
				24, 234, 574, MUTED);
	}

	private void drawSettingsTab(GuiGraphics graphics, float mouseX, float mouseY) {
		drawSlider(graphics, "menuScale", 30, 102, 270,
				VisualSettings.menuScale, 0.40F, 0.55F,
				Component.translatable("verityvisuals.settings.menu_scale"));
		drawColorButton(graphics, "menuAccent", 326, 110, 220, 25,
				Component.translatable("verityvisuals.settings.accent"),
				VisualSettings.menuAccentColor, mouseX, mouseY);
		drawSlider(graphics, "menuTransparency", 30, 150, 270,
				VisualSettings.menuTransparency, 0.45F, 1.0F,
				Component.translatable("verityvisuals.settings.transparency"));
		drawSlider(graphics, "animationIntensity", 326, 150, 270,
				VisualSettings.animationIntensity, 0.0F, 1.5F,
				Component.translatable("verityvisuals.settings.animation"));
		drawMiniToggle(graphics, "setting.menu_glow", 30, 198,
				Component.translatable("verityvisuals.settings.menu_glow"), VisualSettings.menuGlowEnabled,
				mouseX, mouseY);
		drawColorButton(graphics, "cursorGlowColor", 30, 234, 220, 25,
				Component.translatable("verityvisuals.settings.cursor_glow"),
				VisualSettings.cursorGlowColor, mouseX, mouseY);
		drawButton(graphics, "reset", 30, 278, 220, 30,
				Component.translatable("verityvisuals.settings.reset"), mouseX, mouseY);
		graphics.drawString(font, Component.translatable("verityvisuals.config.section"),
				326, 244, MUTED, false);
		drawButton(graphics, "configs", 326, 278, 220, 30,
				Component.translatable("verityvisuals.config.open"), mouseX, mouseY);
		graphics.drawWordWrap(font,
				Component.translatable("verityvisuals.settings.reset_hint"),
				30, 342, 270, MUTED);
	}

	private void drawSection(GuiGraphics graphics, int x, int y, @NonNull String translationKey) {
		graphics.drawString(font, fitText(Component.translatable(translationKey), 430), x, y, TEXT, false);
		graphics.fill(x, y + 20, PANEL_WIDTH - 20, y + 21, 0xFF34363A);
	}

	private void drawToggle(GuiGraphics graphics, @NonNull String id, int x, int y, boolean enabled,
			float mouseX, float mouseY) {
		controlBounds.put(id, new Bounds(x - 6, y - 4, 46, 22));
		float progress = animate(toggleValues, id, enabled ? 1.0F : 0.0F);
		float hover = animate(hoverValues, "toggle." + id,
				insideToggle(mouseX, mouseY, x, y) ? 1.0F : 0.0F);
		drawRoundedPanel(graphics, x, y, 34, 14, 7,
				interpolateColor(0xFF505158, VisualSettings.menuAccentColor, progress));
		int knobX = x + Math.round(2 + progress * 18);
		drawRoundedPanel(graphics, knobX, y + 2, 10, 10, 5,
				interpolateColor(0xFFD8D8D8, 0xFFFFFFFF, hover));
	}

	private void drawMiniToggle(GuiGraphics graphics, @NonNull String id, int x, int y,
			@NonNull Component label, boolean enabled, float mouseX, float mouseY) {
		graphics.drawString(font, fitText(label, 128), x, y + 4, enabled ? TEXT : MUTED, false);
		drawToggle(graphics, id, x + 134, y + 2, enabled, mouseX, mouseY);
		controlBounds.put(id, new Bounds(x - 4, y - 2, 176, 18));
	}

	private void drawSlider(GuiGraphics graphics, @NonNull String id, int x, int y, int sliderWidth,
			float value, float minimum, float maximum, @NonNull Component label) {
		sliderBounds.put(id, new SliderBounds(x - 4, y + 14, sliderWidth + 8));
		graphics.drawString(font, fitText(label, Math.max(40, sliderWidth - 54)), x, y, MUTED, false);
		float range = maximum - minimum;
		float fraction = range <= 0.0F ? 0.0F
				: Math.max(0.0F, Math.min(1.0F, (value - minimum) / range));
		float smooth = animate(sliderValues, id, fraction);
		int barY = y + 20;
		int knobX = x + Math.round((sliderWidth - 8) * smooth);
		graphics.fill(x, barY, x + sliderWidth, barY + 3, 0xFF44464B);
		graphics.fill(x, barY, knobX + 4, barY + 3, VisualSettings.menuAccentColor);
		graphics.fill(knobX, barY - 4, knobX + 8, barY + 7, TEXT);
		float displayedValue = minimum + range * fraction;
		graphics.drawString(font, String.format(Locale.ROOT, "%.2f", displayedValue),
				x + sliderWidth - 36, y, TEXT, false);
	}

	private void drawButton(GuiGraphics graphics, @NonNull String id, int x, int y, int buttonWidth,
			int buttonHeight, @NonNull Component label, float mouseX, float mouseY) {
		controlBounds.put(id, new Bounds(x - 4, y - 4, buttonWidth + 8, buttonHeight + 8));
		float hover = animate(hoverValues, "button." + id,
				inside(mouseX, mouseY, x, y, buttonWidth, buttonHeight) ? 1.0F : 0.0F);
		drawRoundedPanel(graphics, x, y, buttonWidth, buttonHeight, 7,
				interpolateColor(0xFF242529, 0xFF34363A, hover));
		graphics.fill(x, y, x + 2, y + buttonHeight, VisualSettings.menuAccentColor);
		graphics.drawCenteredString(font, fitText(label, buttonWidth - 14), x + buttonWidth / 2,
				y + (buttonHeight - 8) / 2, TEXT);
	}

	private void drawColorButton(GuiGraphics graphics, @NonNull String id, int x, int y, int buttonWidth,
			int buttonHeight, @NonNull Component label, int color, float mouseX, float mouseY) {
		controlBounds.put(id, new Bounds(x - 4, y - 4, buttonWidth + 8, buttonHeight + 8));
		float hover = animate(hoverValues, "button." + id,
				inside(mouseX, mouseY, x, y, buttonWidth, buttonHeight) ? 1.0F : 0.0F);
		drawRoundedPanel(graphics, x, y, buttonWidth, buttonHeight, 7,
				interpolateColor(0xFF242529, 0xFF34363A, hover));
		graphics.fill(x, y, x + 2, y + buttonHeight, VisualSettings.menuAccentColor);
		int swatchX = x + 8;
		int swatchY = y + (buttonHeight - 16) / 2;
		graphics.fill(swatchX, swatchY, swatchX + 16, swatchY + 16, color);
		graphics.fill(swatchX + 2, swatchY + 2, swatchX + 14, swatchY + 14, 0xFF202124);
		graphics.fill(swatchX + 4, swatchY + 4, swatchX + 12, swatchY + 12, color);
		int labelStart = swatchX + 24;
		int labelWidth = Math.max(0, x + buttonWidth - labelStart - 6);
		graphics.drawCenteredString(font, fitText(label, labelWidth),
				labelStart + labelWidth / 2, y + (buttonHeight - 8) / 2, TEXT);
	}

	private @NonNull Component fitText(@NonNull Component component, int maxWidth) {
		String text = component.getString();
		if (font.width(component) <= maxWidth) {
			return component;
		}
		String ellipsis = "...";
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end) + ellipsis) > maxWidth) {
			end = previousOffset(text, end);
		}
		return Component.literal(text.substring(0, end) + ellipsis);
	}

	private static int previousOffset(String value, int offset) {
		return offset <= 0 ? 0 : offset - Character.charCount(value.codePointBefore(offset));
	}

	private @Nullable EditBox textInput(String id) {
		return switch (id) {
			case "waypoint.name" -> waypointNameInput;
			case "waypoint.x" -> waypointXInput;
			case "waypoint.y" -> waypointYInput;
			case "waypoint.z" -> waypointZInput;
			case "autoswap.item" -> autoSwapItemInput;
			default -> null;
		};
	}

	private @Nullable EditBox rgbInput(@Nullable String id) {
		if (id == null) {
			return null;
		}
		return switch (id) {
			case "rgb.red" -> redInput;
			case "rgb.green" -> greenInput;
			case "rgb.blue" -> blueInput;
			default -> null;
		};
	}

	private void setRgbInputFocus() {
		if (redInput != null) {
			redInput.setFocused("rgb.red".equals(activeRgbField));
		}
		if (greenInput != null) {
			greenInput.setFocused("rgb.green".equals(activeRgbField));
		}
		if (blueInput != null) {
			blueInput.setFocused("rgb.blue".equals(activeRgbField));
		}
	}

	private @Nullable EditBox activeTextInput() {
		return activeTextField == null ? null : textInput(activeTextField);
	}

	private void setActiveTextField(@Nullable String id) {
		activeTextField = id;
		if (waypointNameInput != null) {
			waypointNameInput.setFocused("waypoint.name".equals(id));
		}
		if (waypointXInput != null) {
			waypointXInput.setFocused("waypoint.x".equals(id));
		}
		if (waypointYInput != null) {
			waypointYInput.setFocused("waypoint.y".equals(id));
		}
		if (waypointZInput != null) {
			waypointZInput.setFocused("waypoint.z".equals(id));
		}
		if (autoSwapItemInput != null) {
			autoSwapItemInput.setFocused("autoswap.item".equals(id));
		}
	}

	private @Nullable String textFieldAt(float mouseX, float mouseY) {
		if (selectedTab == Tab.WAYPOINTS) {
			if (inside(mouseX, mouseY, 318, 112, 280, 24)) {
				return "waypoint.name";
			}
			if (inside(mouseX, mouseY, 318, 146, 86, 24)) {
				return "waypoint.x";
			}
			if (inside(mouseX, mouseY, 412, 146, 86, 24)) {
				return "waypoint.y";
			}
			if (inside(mouseX, mouseY, 506, 146, 92, 24)) {
				return "waypoint.z";
			}
		} else if (selectedTab == Tab.AUTO_SWAP
				&& inside(mouseX, mouseY, 24, 120, 280, 24)) {
			return "autoswap.item";
		}
		return null;
	}

	private static boolean isCoordinateInput(String value) {
		return value.codePoints().allMatch(codePoint -> Character.isDigit(codePoint)
				|| codePoint == '-' || codePoint == '.' || codePoint == ',');
	}

	private void updateWaypointInputs() {
		if (waypointNameInput != null) {
			waypointNameInput.setValue(waypointName);
		}
		if (waypointXInput != null) {
			waypointXInput.setValue(waypointX);
		}
		if (waypointYInput != null) {
			waypointYInput.setValue(waypointY);
		}
		if (waypointZInput != null) {
			waypointZInput.setValue(waypointZ);
		}
	}

	private void drawResetConfirmation(GuiGraphics graphics, float mouseX, float mouseY) {
		int x = (PANEL_WIDTH - 330) / 2;
		int y = (PANEL_HEIGHT - 130) / 2;
		graphics.fill(0, 0, PANEL_WIDTH, PANEL_HEIGHT, 0xAA000000);
		drawRoundedPanel(graphics, x, y, 330, 130, 10, 0xFF202124);
		graphics.fill(x, y, x + 330, y + 3, VisualSettings.menuAccentColor);
		graphics.drawCenteredString(font,
				Component.translatable("verityvisuals.settings.reset_confirm"), PANEL_WIDTH / 2, y + 22, TEXT);
		drawButton(graphics, "resetYes", x + 28, y + 69, 126, 28,
				Component.translatable("verityvisuals.settings.confirm"), mouseX, mouseY);
		drawButton(graphics, "resetNo", x + 176, y + 69, 126, 28,
				Component.translatable("verityvisuals.menu.cancel"), mouseX, mouseY);
	}

	private void drawRgbEditor(GuiGraphics graphics, float mouseX, float mouseY) {
		int x = (PANEL_WIDTH - 360) / 2;
		int y = (PANEL_HEIGHT - 260) / 2;
		graphics.fill(0, 0, PANEL_WIDTH, PANEL_HEIGHT, 0xAA000000);
		drawRoundedPanel(graphics, x, y, 360, 260, 10, 0xFF202124);
		graphics.fill(x, y, x + 360, y + 3, VisualSettings.menuAccentColor);
		graphics.drawCenteredString(font,
				Component.translatable("verityvisuals.color.custom_title"),
				PANEL_WIDTH / 2, y + 18, TEXT);

		graphics.drawString(font,
				Component.translatable("verityvisuals.color.presets"),
				x + 30, y + 42, MUTED, false);
		int presetX = x + 30;
		for (int index = 0; index < VisualSettings.ColorPreset.values().length; index++) {
			VisualSettings.ColorPreset preset = VisualSettings.ColorPreset.values()[index];
			int presetButtonX = presetX + index * 74;
			boolean selected = preset.id().equals(activeRgbPreset);
			drawRoundedPanel(graphics, presetButtonX, y + 54, 64, 44, 7,
					selected ? 0xFF3A3C41 : 0xFF292A2E);
			drawRoundedPanel(graphics, presetButtonX + 23, y + 59, 18, 18, 6, preset.color());
			graphics.drawCenteredString(font,
					Component.translatable("verityvisuals.color.preset."
							+ preset.id().toLowerCase(Locale.ROOT)),
					presetButtonX + 32, y + 81, selected ? TEXT : MUTED);
			controlBounds.put("rgb.preset." + preset.id(),
					new Bounds(presetButtonX - 3, y + 51, 70, 48));
		}

		int previewX = x + 278;
		int previewY = y + 112;
		int previewColor = 0xFF000000 | (rgbRed << 16) | (rgbGreen << 8) | rgbBlue;
		drawRoundedPanel(graphics, previewX, previewY, 52, 52, 8, previewColor);
		graphics.drawCenteredString(font,
				Component.translatable("verityvisuals.color.preview"),
				previewX + 26, previewY + 58, MUTED);

		drawRgbInput(graphics, "rgb.red", redInput, x + 30, y + 128,
				"verityvisuals.color.red", mouseX, mouseY);
		drawRgbInput(graphics, "rgb.green", greenInput, x + 112, y + 128,
				"verityvisuals.color.green", mouseX, mouseY);
		drawRgbInput(graphics, "rgb.blue", blueInput, x + 194, y + 128,
				"verityvisuals.color.blue", mouseX, mouseY);

		drawButton(graphics, "rgbApply", x + 30, y + 204, 144, 28,
				Component.translatable("verityvisuals.color.apply"), mouseX, mouseY);
		drawButton(graphics, "rgbCancel", x + 186, y + 204, 144, 28,
				Component.translatable("verityvisuals.menu.cancel"), mouseX, mouseY);
	}

	private void drawRgbInput(GuiGraphics graphics, @NonNull String id, @Nullable EditBox input,
			int x, int y, @NonNull String labelKey, float mouseX, float mouseY) {
		controlBounds.put(id, new Bounds(x - 4, y - 4, 72, 32));
		graphics.drawCenteredString(font, Component.translatable(labelKey), x + 32, y - 16, MUTED);
		graphics.fill(x, y, x + 64, y + 24,
				inside(mouseX, mouseY, x, y, 64, 24) ? 0xFF303136 : 0xFF242529);
		if (id.equals(activeRgbField)) {
			graphics.fill(x, y, x + 64, y + 2, VisualSettings.menuAccentColor);
		}
		if (input != null) {
			input.render(graphics, Math.round(mouseX), Math.round(mouseY), 0.0F);
		}
	}

	private void drawRoundedPanel(GuiGraphics graphics, int x, int y, int width, int height,
			int radius, int color) {
		int r = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
		if (r == 0) {
			graphics.fill(x, y, x + width, y + height, color);
			return;
		}
		graphics.fill(x + r, y, x + width - r, y + height, color);
		graphics.fill(x, y + r, x + width, y + height - r, color);
		for (int dy = 1; dy <= r; dy++) {
			float normalized = (r - dy + 0.5F) / r;
			int inset = Math.max(0, r - (int) Math.ceil(r * Math.sqrt(Math.max(0.0F,
					1.0F - normalized * normalized))));
			graphics.fill(x + inset, y + dy - 1, x + r, y + dy, color);
			graphics.fill(x + width - r, y + dy - 1, x + width - inset, y + dy, color);
			graphics.fill(x + inset, y + height - dy, x + r, y + height - dy + 1, color);
			graphics.fill(x + width - r, y + height - dy,
					x + width - inset, y + height - dy + 1, color);
		}
	}

	private boolean selectTab(float mouseX, float mouseY) {
		for (int index = 0; index < TABS.length; index++) {
			if (inside(mouseX, mouseY, tabX(index), 43, 98, 25)) {
				Tab next = TABS[index];
				setActiveTextField(null);
				capturingAutoSwapKey = false;
				if (selectedTab != next) {
					selectedTab = next;
					VisualSettings.selectedMenuTab = selectedTab.name();
					VisualSettings.save();
					tabChangedAt = System.nanoTime();
				}
				return true;
			}
		}
		return false;
	}

	private boolean beginSliderDrag(float mouseX, float mouseY) {
		for (Map.Entry<String, SliderBounds> entry : sliderBounds.entrySet()) {
			if (entry.getValue().contains(mouseX, mouseY)) {
				draggingSlider = entry.getKey();
				applySlider(mouseX);
				return true;
			}
		}
		return false;
	}

	private void applySlider(float mouseX) {
		SliderBounds bounds = draggingSlider == null ? null : sliderBounds.get(draggingSlider);
		if (bounds == null) {
			return;
		}
		int x = bounds.x();
		int width = bounds.width();
		float fraction = Math.max(0.0F, Math.min(1.0F, (mouseX - x) / width));
		switch (draggingSlider) {
			case "hudGlobalScale" -> VisualSettings.hudGlobalScale = lerp(0.40F, 1.00F, fraction);
			case "elementScale" -> VisualSettings.hudElement(selectedHud).scale = lerp(0.40F, 1.00F, fraction);
			case "outlineThickness" -> VisualSettings.outlineThickness = lerp(1.0F, 6.0F, fraction);
			case "hatSize" -> VisualSettings.chinaHatSize = lerp(0.4F, 1.3F, fraction);
			case "hatHeight" -> VisualSettings.chinaHatHeight = lerp(0.25F, 1.0F, fraction);
			case "hatOpacity" -> VisualSettings.chinaHatOpacity = lerp(0.1F, 1.0F, fraction);
			case "brightness" -> VisualSettings.brightness = lerp(0.6F, 1.0F, fraction);
			case "hitDuration" -> VisualSettings.hitEffectDuration = lerp(0.1F, 2.0F, fraction);
			case "hitParticleCount" -> VisualSettings.hitEffectParticleCount = Math.round(lerp(6.0F, 80.0F, fraction));
			case "hitParticleSize" -> VisualSettings.hitEffectParticleSize = lerp(0.2F, 2.0F, fraction);
			case "effectCount" -> VisualSettings.effectParticleCount = Math.round(lerp(6.0F, 80.0F, fraction));
			case "effectSize" -> VisualSettings.effectParticleSize = lerp(0.2F, 2.0F, fraction);
			case "killDuration" -> VisualSettings.killEffectDuration = lerp(0.5F, 5.0F, fraction);
			case "menuScale" -> VisualSettings.menuScale = lerp(0.40F, 0.55F, fraction);
			case "menuTransparency" -> VisualSettings.menuTransparency = lerp(0.45F, 1.0F, fraction);
			case "animationIntensity" -> VisualSettings.animationIntensity = lerp(0.0F, 1.5F, fraction);
			default -> {
			}
		}
	}

	private @Nullable String controlIdAt(float mouseX, float mouseY) {
		for (Map.Entry<String, Bounds> entry : controlBounds.entrySet()) {
			if (entry.getValue().contains(mouseX, mouseY)) {
				return entry.getKey();
			}
		}
		return null;
	}

	private boolean handleControlClick(@NonNull String id) {
		switch (id) {
			case "hud.global_scale" -> VisualSettings.globalHudScaleEnabled = !VisualSettings.globalHudScaleEnabled;
			case "hud.global_color" -> VisualSettings.globalHudColorEnabled = !VisualSettings.globalHudColorEnabled;
			case "hudColorAll" -> {
				openRgbEditor(id, VisualSettings.hudColor);
			}
			case "hudColor" -> openRgbEditor(id,
					VisualSettings.hudElement(selectedHud).color);
			case "editHud" -> {
				Minecraft.getInstance().setScreen(new HudEditorScreen());
				return true;
			}
			case "configs" -> {
				Minecraft.getInstance().setScreen(new ConfigManagerScreen(this));
				return true;
			}
			case "legacy.armor" -> VisualSettings.showArmor = !VisualSettings.showArmor;
			case "legacy.hotbar" -> VisualSettings.showInventory = !VisualSettings.showInventory;
			case "legacy.effects" -> VisualSettings.showEffects = !VisualSettings.showEffects;
			case "legacy.vitals" -> VisualSettings.showVitals = !VisualSettings.showVitals;
			case "legacy.selected" -> VisualSettings.showSelectedItem = !VisualSettings.showSelectedItem;
			case "outlineColor" -> openRgbEditor(id, VisualSettings.outlineColor);
			case "hatColor" -> openRgbEditor(id, VisualSettings.chinaHatColor);
			case "visual.outline" -> VisualSettings.blockOutlineEnabled = !VisualSettings.blockOutlineEnabled;
			case "visual.hat" -> VisualSettings.chinaHatEnabled = !VisualSettings.chinaHatEnabled;
			case "visual.brightness" -> VisualSettings.fullbrightEnabled = !VisualSettings.fullbrightEnabled;
			case "effect.hit" -> VisualSettings.hitEffectEnabled = !VisualSettings.hitEffectEnabled;
			case "hitColor" -> openRgbEditor(id, VisualSettings.hitEffectColor);
			case "effect.kill" -> VisualSettings.killEffectEnabled = !VisualSettings.killEffectEnabled;
			case "killEffectType" -> VisualSettings.killEffectType = switch (VisualSettings.killEffectType) {
				case "EXPLOSION" -> "BEAM";
				case "BEAM" -> "RING";
				case "RING" -> "SPARKLES";
				default -> "EXPLOSION";
			};
			case "effectColorMode" -> VisualSettings.effectColorMode = switch (VisualSettings.effectColorMode) {
				case "THEME" -> "WHITE";
				case "WHITE" -> "CUSTOM";
				default -> "THEME";
			};
			case "effectCustomColor" -> openRgbEditor(id, VisualSettings.effectCustomColor);
			case "menuAccent" -> openRgbEditor(id, VisualSettings.menuAccentColor);
			case "cursorGlowColor" -> openRgbEditor(id, VisualSettings.cursorGlowColor);
			case "waypointColor" -> {
				if (selectedWaypoint >= 0 && selectedWaypoint < VisualSettings.waypoints.size()) {
					openRgbEditor(id, VisualSettings.waypoints.get(selectedWaypoint).color);
				}
			}
			case "setting.menu_glow" -> VisualSettings.menuGlowEnabled = !VisualSettings.menuGlowEnabled;
			case "reset" -> resetConfirmation = true;
			case "waypoint.through_walls" ->
				VisualSettings.waypointThroughWallsEnabled = !VisualSettings.waypointThroughWallsEnabled;
			case "autoswap.enabled" -> VisualSettings.autoSwapEnabled = !VisualSettings.autoSwapEnabled;
			default -> {
				if (id.startsWith("hud.")) {
					String moduleName = id.substring("hud.".length());
					for (HudModule module : HudModule.visibleModules()) {
						if (module.name().equals(moduleName)) {
							toggleHud(module);
							return true;
						}
					}
				}
				return false;
			}
		}
		return true;
	}

	private boolean handleClick(float mouseX, float mouseY) {
		if (resetConfirmation) {
			int left = (PANEL_WIDTH - 330) / 2;
			int top = (PANEL_HEIGHT - 130) / 2;
			if (inside(mouseX, mouseY, left + 28, top + 69, 126, 28)) {
				VisualSettings.resetToDefaults();
				AutoSwapController.setActivationKeyCode(VisualSettings.autoSwapKeyCode);
				VisualSettings.save();
				selectedTab = Tab.HUD;
				selectedHud = HudModule.INVENTORY;
				resetConfirmation = false;
				notify("verityvisuals.notification.reset");
			} else if (inside(mouseX, mouseY, left + 176, top + 69, 126, 28)
					|| !inside(mouseX, mouseY, left, top, 330, 130)) {
				resetConfirmation = false;
			}
			return true;
		}

		String controlId = controlIdAt(mouseX, mouseY);
		if (controlId != null && handleControlClick(controlId)) {
			VisualSettings.save();
			notify("verityvisuals.notification.saved");
			return true;
		}

		switch (selectedTab) {
			case HUD -> {
				if (inside(mouseX, mouseY, 18, 93,
						214, HudModule.visibleModules().size() * 24)) {
					int index = ((int) mouseY - 93) / 24;
					if (index >= 0 && index < HudModule.visibleModules().size()) {
						HudModule module = HudModule.visibleModules().get(index);
						if (mouseX >= 188) {
							toggleHud(module);
						} else {
							selectedHud = module;
						}
					}
				} else {
					return false;
				}
			}
			case VISUALS -> {
				if (insideToggle(mouseX, mouseY, 584, 84)) {
					VisualSettings.blockOutlineEnabled = !VisualSettings.blockOutlineEnabled;
				} else if (inside(mouseX, mouseY, 326, 124, 170, 25)) {
					openRgbEditor("outlineColor", VisualSettings.outlineColor);
				} else if (insideToggle(mouseX, mouseY, 584, 166)) {
					VisualSettings.chinaHatEnabled = !VisualSettings.chinaHatEnabled;
				} else if (inside(mouseX, mouseY, 326, 254, 170, 25)) {
					openRgbEditor("hatColor", VisualSettings.chinaHatColor);
				} else if (insideToggle(mouseX, mouseY, 584, 296)) {
					VisualSettings.fullbrightEnabled = !VisualSettings.fullbrightEnabled;
				} else {
					return false;
				}
			}
			case EFFECTS -> {
				if (insideToggle(mouseX, mouseY, 584, 84)) {
					VisualSettings.hitEffectEnabled = !VisualSettings.hitEffectEnabled;
				} else if (inside(mouseX, mouseY, 344, 154, 260, 25)) {
					openRgbEditor("hitColor", VisualSettings.hitEffectColor);
				} else if (insideToggle(mouseX, mouseY, 584, 200)) {
					VisualSettings.killEffectEnabled = !VisualSettings.killEffectEnabled;
				} else if (inside(mouseX, mouseY, 32, 226, 280, 25)) {
					VisualSettings.killEffectType = switch (VisualSettings.killEffectType) {
						case "EXPLOSION" -> "BEAM";
						case "BEAM" -> "RING";
						case "RING" -> "SPARKLES";
						default -> "EXPLOSION";
					};
				} else if (inside(mouseX, mouseY, 32, 294, 280, 25)) {
					VisualSettings.effectColorMode = switch (VisualSettings.effectColorMode) {
						case "THEME" -> "WHITE";
						case "WHITE" -> "CUSTOM";
						default -> "THEME";
					};
				} else if ("CUSTOM".equals(VisualSettings.effectColorMode)
						&& inside(mouseX, mouseY, 344, 294, 260, 25)) {
					openRgbEditor("effectCustomColor", VisualSettings.effectCustomColor);
				} else {
					return false;
				}
			}
			case SETTINGS -> {
				if (inside(mouseX, mouseY, 326, 110, 220, 25)) {
					openRgbEditor("menuAccent", VisualSettings.menuAccentColor);
				} else if (insideToggle(mouseX, mouseY, 164, 200)) {
					VisualSettings.menuGlowEnabled = !VisualSettings.menuGlowEnabled;
				} else if (inside(mouseX, mouseY, 30, 234, 220, 25)) {
					openRgbEditor("cursorGlowColor", VisualSettings.cursorGlowColor);
				} else if (inside(mouseX, mouseY, 30, 278, 220, 30)) {
					resetConfirmation = true;
					return true;
				} else {
					return false;
				}
			}
			case WAYPOINTS -> {
				if (insideToggle(mouseX, mouseY, 452, 298)) {
					VisualSettings.waypointThroughWallsEnabled = !VisualSettings.waypointThroughWallsEnabled;
				} else if (inside(mouseX, mouseY, 318, 184, 130, 28)) {
					selectedWaypoint = -1;
					waypointName = "";
					waypointX = "";
					waypointY = "";
					waypointZ = "";
					updateWaypointInputs();
					setActiveTextField(null);
				} else if (inside(mouseX, mouseY, 456, 184, 142, 28)) {
					saveWaypoint();
				} else if (inside(mouseX, mouseY, 318, 256, 280, 28) && selectedWaypoint >= 0
						&& selectedWaypoint < VisualSettings.waypoints.size()) {
					Waypoint waypoint = VisualSettings.waypoints.get(selectedWaypoint);
					openRgbEditor("waypointColor", waypoint.color);
				} else if (inside(mouseX, mouseY, 318, 220, 130, 28)) {
					if (selectedWaypoint >= 0 && selectedWaypoint < VisualSettings.waypoints.size()) {
						VisualSettings.waypoints.remove(selectedWaypoint);
						selectedWaypoint = -1;
						waypointName = "";
						waypointX = "";
						waypointY = "";
						waypointZ = "";
						updateWaypointInputs();
						setActiveTextField(null);
					}
				} else if (inside(mouseX, mouseY, 456, 220, 142, 28)) {
					useCurrentPosition();
				} else {
					int pageCount = Math.max(1,
							(VisualSettings.waypoints.size() + WAYPOINT_PAGE_SIZE - 1) / WAYPOINT_PAGE_SIZE);
					if (pageCount > 1 && inside(mouseX, mouseY, 28, 340, 36, 22)) {
						waypointPage = Math.max(0, waypointPage - 1);
						return true;
					}
					if (pageCount > 1 && inside(mouseX, mouseY, 250, 340, 36, 22)) {
						waypointPage = Math.min(pageCount - 1, waypointPage + 1);
						return true;
					}
					int start = waypointPage * WAYPOINT_PAGE_SIZE;
					int end = Math.min(VisualSettings.waypoints.size(), start + WAYPOINT_PAGE_SIZE);
					for (int index = start; index < end; index++) {
						int y = 118 + (index - start) * 24;
						if (inside(mouseX, mouseY, 28, y, 258, 21)) {
							selectedWaypoint = index;
							Waypoint selected = VisualSettings.waypoints.get(index);
							waypointName = Objects.requireNonNull(selected.name);
							waypointX = Objects.requireNonNull(Double.toString(selected.x));
							waypointY = Objects.requireNonNull(Double.toString(selected.y));
							waypointZ = Objects.requireNonNull(Double.toString(selected.z));
							updateWaypointInputs();
							if (insideToggle(mouseX, mouseY, 250, y + 4)) {
								Waypoint waypoint = VisualSettings.waypoints.get(index);
								waypoint.enabled = !waypoint.enabled;
							}
							break;
						}
					}
				}
			}
			case AUTO_SWAP -> {
				if (insideToggle(mouseX, mouseY, 158, 94)) {
					VisualSettings.autoSwapEnabled = !VisualSettings.autoSwapEnabled;
				} else if (inside(mouseX, mouseY, 314, 120, 140, 24)) {
					String itemIdText = autoSwapItemDraft;
					if (processCatPhotoCommand(itemIdText)) {
						return true;
					}
					if (itemIdText.isBlank()) {
						autoSwapFeedback = new AutoSwapFeedback(
								Component.translatable("verityvisuals.autoswap.item_required"),
								AUTO_SWAP_ERROR_COLOR);
						notify("verityvisuals.autoswap.item_required");
						return true;
					}
					Identifier itemId = Identifier.tryParse(
							Objects.requireNonNull(itemIdText.strip()));
					if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
						autoSwapFeedback = new AutoSwapFeedback(
								Component.translatable("verityvisuals.autoswap.invalid_item"),
								AUTO_SWAP_ERROR_COLOR);
						notify("verityvisuals.autoswap.invalid_item");
						return true;
					}
					VisualSettings.autoSwapItemId = itemId.toString();
					autoSwapItemDraft = VisualSettings.autoSwapItemId;
					if (autoSwapItemInput != null) {
						autoSwapItemInput.setValue(autoSwapItemDraft);
					}
					autoSwapFeedback = null;
					notify("verityvisuals.notification.saved");
				} else if (inside(mouseX, mouseY, 24, 188, 260, 28)) {
					setActiveTextField(null);
					capturingAutoSwapKey = true;
				}
			}
		}
		VisualSettings.save();
		notify("verityvisuals.notification.saved");
		return true;
	}

	private boolean processCatPhotoCommand(@NonNull String command) {
		boolean activate;
		if ("vv.cat/hud/activate".equals(command)) {
			activate = true;
		} else if ("vv.cat/hud/deactivate".equals(command)) {
			activate = false;
		} else {
			return false;
		}

		VisualSettings.catPhotoEnabled = activate;
		autoSwapItemDraft = "";
		if (autoSwapItemInput != null) {
			autoSwapItemInput.setValue("");
		}
		autoSwapFeedback = new AutoSwapFeedback(
				Component.literal(activate ? "Что-то активируется..." : "Что-то деактивируется..."),
				activate ? CAT_PHOTO_ACTIVATION_COLOR : CAT_PHOTO_DEACTIVATION_COLOR);
		VisualSettings.save();
		return true;
	}

	private Component tooltipAt(float mouseX, float mouseY) {
		if (selectedTab == Tab.HUD && inside(mouseX, mouseY, 18, 93,
				214, HudModule.visibleModules().size() * 24)) {
			int index = ((int) mouseY - 93) / 24;
			if (index >= 0 && index < HudModule.visibleModules().size()) {
				return Component.translatable("verityvisuals.hud.module."
						+ HudModule.visibleModules().get(index).id() + ".description");
			}
		}
		if (selectedTab == Tab.HUD && inside(mouseX, mouseY, 262, 146, 270, 12)) {
			return Component.translatable("verityvisuals.setting.hud_global_scale.tooltip");
		}
		if (selectedTab == Tab.HUD && inside(mouseX, mouseY, 262, 256, 270, 12)) {
			return Component.translatable("verityvisuals.setting.element_scale.tooltip");
		}
		if (selectedTab == Tab.VISUALS) {
			if (inside(mouseX, mouseY, 18, 78, 620, 30)) {
				return Component.translatable("verityvisuals.feature.block_outline.description");
			}
			if (inside(mouseX, mouseY, 18, 158, 620, 30)) {
				return Component.translatable("verityvisuals.feature.china_hat.description");
			}
			if (inside(mouseX, mouseY, 18, 290, 620, 30)) {
				return Component.translatable("verityvisuals.feature.fullbright.description");
			}
			if (inside(mouseX, mouseY, 30, 128, 270, 12)) {
				return Component.translatable("verityvisuals.setting.outline_thickness.tooltip");
			}
			if (inside(mouseX, mouseY, 30, 208, 270, 12)) {
				return Component.translatable("verityvisuals.setting.hat_size.tooltip");
			}
			if (inside(mouseX, mouseY, 326, 208, 270, 12)) {
				return Component.translatable("verityvisuals.setting.hat_height.tooltip");
			}
			if (inside(mouseX, mouseY, 30, 258, 270, 12)) {
				return Component.translatable("verityvisuals.setting.hat_opacity.tooltip");
			}
			if (inside(mouseX, mouseY, 326, 346, 270, 12)) {
				return Component.translatable("verityvisuals.setting.brightness_intensity.tooltip");
			}
		}
		if (selectedTab == Tab.EFFECTS) {
			if (inside(mouseX, mouseY, 32, 130, 280, 12)
					|| inside(mouseX, mouseY, 344, 236, 260, 12)) {
				return Component.translatable("verityvisuals.effects.duration.tooltip");
			}
			if (inside(mouseX, mouseY, 344, 130, 260, 12)
					|| inside(mouseX, mouseY, 32, 278, 280, 12)) {
				return Component.translatable("verityvisuals.effects.particle_count");
			}
			if (inside(mouseX, mouseY, 32, 166, 280, 12)
					|| inside(mouseX, mouseY, 344, 278, 260, 12)) {
				return Component.translatable("verityvisuals.effects.particle_size");
			}
		}
		if (selectedTab == Tab.SETTINGS) {
			if (inside(mouseX, mouseY, 30, 120, 270, 12)) {
				return Component.translatable("verityvisuals.settings.menu_scale.tooltip");
			}
			if (inside(mouseX, mouseY, 30, 168, 270, 12)) {
				return Component.translatable("verityvisuals.settings.transparency.tooltip");
			}
			if (inside(mouseX, mouseY, 326, 168, 270, 12)) {
				return Component.translatable("verityvisuals.settings.animation.tooltip");
			}
		}
		return null;
	}

	private boolean hudEnabled(HudModule module) {
		if (module == HudModule.INVENTORY) {
			return VisualSettings.inventoryHudEnabled
					&& VisualSettings.hudElement(HudModule.INVENTORY).enabled;
		}
		return VisualSettings.hudElement(module).enabled;
	}

	private void toggleHud(HudModule module) {
		HudElementConfig config = VisualSettings.hudElement(module);
		config.enabled = !config.enabled;
		if (module == HudModule.INVENTORY) {
			VisualSettings.inventoryHudEnabled = config.enabled;
		}
	}

	private void notify(@NonNull String key) {
		notificationKey = key;
		notificationAt = System.nanoTime();
	}

	private static String currentDimension(Minecraft minecraft) {
		if (minecraft.level == null) {
			return "overworld";
		}
		return Waypoint.sanitizeDimension(minecraft.level.dimension().identifier().toString());
	}

	private boolean isAutoSwapKeyButton(float mouseX, float mouseY) {
		return selectedTab == Tab.AUTO_SWAP && inside(mouseX, mouseY, 24, 188, 260, 28);
	}

	private void saveWaypoint() {
		try {
			double x = Double.parseDouble(waypointX.replace(',', '.'));
			double y = Double.parseDouble(waypointY.replace(',', '.'));
			double z = Double.parseDouble(waypointZ.replace(',', '.'));
			if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
					|| x < -30_000_000 || x > 30_000_000
					|| y < -2048 || y > 2048
					|| z < -30_000_000 || z > 30_000_000) {
				notify("verityvisuals.waypoint.invalid");
				return;
			}
			String dimension = "overworld";
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.level != null) {
				dimension = Waypoint.sanitizeDimension(minecraft.level.dimension().identifier().toString());
			}
			if (selectedWaypoint >= 0 && selectedWaypoint < VisualSettings.waypoints.size()) {
				Waypoint waypoint = VisualSettings.waypoints.get(selectedWaypoint);
				waypoint.name = Waypoint.normalizeName(waypointName);
				waypoint.x = x;
				waypoint.y = y;
				waypoint.z = z;
				waypoint.dimension = dimension;
			} else {
				Waypoint waypoint = new Waypoint(Waypoint.normalizeName(waypointName), x, y, z, dimension,
						nextColor(0xFFFFC900));
				VisualSettings.waypoints.add(waypoint);
				selectedWaypoint = VisualSettings.waypoints.size() - 1;
				waypointPage = selectedWaypoint / WAYPOINT_PAGE_SIZE;
			}
			VisualSettings.save();
			notify("verityvisuals.notification.saved");
		} catch (NumberFormatException exception) {
			notify("verityvisuals.waypoint.invalid");
		}
	}

	private void useCurrentPosition() {
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 position = minecraft.player == null ? null : minecraft.player.position();
		if (position == null) {
			notify("verityvisuals.waypoint.invalid");
			return;
		}
		waypointX = Objects.requireNonNull(String.format(Locale.ROOT, "%.1f", position.x));
		waypointY = Objects.requireNonNull(String.format(Locale.ROOT, "%.1f", position.y));
		waypointZ = Objects.requireNonNull(String.format(Locale.ROOT, "%.1f", position.z));
		updateWaypointInputs();
		notify("verityvisuals.waypoint.current");
	}

	private float animationProgress() {
		long now = System.nanoTime();
		float duration = VisualSettings.animationIntensity <= 0.0F
				? 0.0F
				: 220_000_000.0F / VisualSettings.animationIntensity;
		if (duration == 0.0F) {
			return closingAt == 0L ? 1.0F : 0.0F;
		}
		float progress = Math.min(1.0F, (now - (closingAt == 0L ? openedAt : closingAt)) / duration);
		return closingAt == 0L ? ease(progress) : 1.0F - ease(progress);
	}

	private Layout getLayout(float animation) {
		float desiredScale = effectiveMenuScale();
		float scale = Math.min(fitScale(), desiredScale);
		return new Layout(scale, (width - PANEL_WIDTH * scale) / 2.0F,
				(height - PANEL_HEIGHT * scale) / 2.0F);
	}

	private float fitScale() {
		float horizontalMargin = Math.min(32.0F, width * 0.1F);
		float verticalMargin = Math.min(32.0F, height * 0.1F);
		float widthScale = Math.max(0.001F, (width - horizontalMargin) / PANEL_WIDTH);
		float heightScale = Math.max(0.001F, (height - verticalMargin) / PANEL_HEIGHT);
		return Math.min(widthScale, heightScale);
	}

	private float effectiveMenuScale() {
		float clamped = Math.max(0.40F, Math.min(0.55F, VisualSettings.menuScale));
		return Math.min(clamped, fitScale());
	}

	private float animate(Map<String, Float> values, String key, float target) {
		float previous = values.getOrDefault(key, target);
		float next = previous + (target - previous) * 0.22F;
		if (Math.abs(target - next) < 0.002F) {
			next = target;
		}
		values.put(key, next);
		return next;
	}

	private static float ease(float value) {
		return 1.0F - (float) Math.pow(1.0F - Math.max(0.0F, Math.min(1.0F, value)), 3.0);
	}

	private static float lerp(float minimum, float maximum, float fraction) {
		return minimum + (maximum - minimum) * fraction;
	}

	private static int nextColor(int current) {
		if (current == 0xFFFFC900) {
			return 0xFF55D6FF;
		}
		if (current == 0xFF55D6FF) {
			return 0xFFFF66CC;
		}
		if (current == 0xFFFF66CC) {
			return 0xFFFFFFFF;
		}
		return 0xFFFFC900;
	}

	private void openRgbEditor(@NonNull String id, int color) {
		activeColorId = id;
		activeRgbField = null;
		activeRgbPreset = "menuAccent".equals(id) && "PRESET".equals(VisualSettings.menuAccentColorMode)
				? VisualSettings.menuAccentPreset
				: "menuAccent".equals(id) ? null : presetIdForColor(color);
		rgbRed = (color >>> 16) & 255;
		rgbGreen = (color >>> 8) & 255;
		rgbBlue = color & 255;
		if (redInput != null) {
			redInput.setValue(Objects.requireNonNull(Integer.toString(rgbRed)));
		}
		if (greenInput != null) {
			greenInput.setValue(Objects.requireNonNull(Integer.toString(rgbGreen)));
		}
		if (blueInput != null) {
			blueInput.setValue(Objects.requireNonNull(Integer.toString(rgbBlue)));
		}
	}

	private static int clampRgb(@Nullable String value) {
		if (value == null || value.isBlank()) {
			return 0;
		}
		try {
			return Math.max(0, Math.min(255, Integer.parseInt(value)));
		} catch (NumberFormatException exception) {
			return 0;
		}
	}

	private static boolean isRgbInput(@NonNull String value) {
		return value.isEmpty()
				|| (value.codePoints().allMatch(Character::isDigit)
						&& value.length() <= 3);
	}

	private int selectedRgbColor() {
		return 0xFF000000 | (rgbRed << 16) | (rgbGreen << 8) | rgbBlue;
	}

	private static @Nullable String presetIdForColor(int color) {
		int opaqueColor = color | 0xFF000000;
		for (VisualSettings.ColorPreset preset : VisualSettings.ColorPreset.values()) {
			if ((preset.color() | 0xFF000000) == opaqueColor) {
				return preset.id();
			}
		}
		return null;
	}

	private void applyRgbEditor() {
		int color = selectedRgbColor();
		if (activeRgbPreset != null) {
			VisualSettings.ColorPreset preset = VisualSettings.presetById(activeRgbPreset);
			color = preset.color();
		}
		String id = activeColorId;
		if ("hudColorAll".equals(id)) {
			VisualSettings.hudColor = color;
			for (HudModule module : HudModule.values()) {
				VisualSettings.hudElement(module).color = color;
			}
		} else if ("hudColor".equals(id)) {
			VisualSettings.hudElement(selectedHud).color = color;
		} else if ("outlineColor".equals(id)) {
			VisualSettings.outlineColor = color;
		} else if ("hatColor".equals(id)) {
			VisualSettings.chinaHatColor = color;
		} else if ("hitColor".equals(id)) {
			VisualSettings.hitEffectColor = color;
		} else if ("effectCustomColor".equals(id)) {
			VisualSettings.effectCustomColor = color;
		} else if ("menuAccent".equals(id)) {
			VisualSettings.menuAccentColor = color;
			if (activeRgbPreset != null) {
				VisualSettings.menuAccentColorMode = "PRESET";
				VisualSettings.menuAccentPreset = activeRgbPreset;
			} else {
				VisualSettings.menuAccentColorMode = "CUSTOM";
				VisualSettings.menuAccentCustomColor = color;
			}
		} else if ("cursorGlowColor".equals(id)) {
			VisualSettings.cursorGlowColor = color;
		} else if ("waypointColor".equals(id)
				&& selectedWaypoint >= 0
				&& selectedWaypoint < VisualSettings.waypoints.size()) {
			VisualSettings.waypoints.get(selectedWaypoint).color = color;
		}
		activeColorId = null;
		activeRgbField = null;
		activeRgbPreset = null;
		VisualSettings.save();
		notify("verityvisuals.notification.saved");
	}

	private static int withOpacity(int argb, float opacity) {
		int alpha = Math.max(0, Math.min(255, Math.round((argb >>> 24) * opacity)));
		return (argb & 0x00FFFFFF) | alpha << 24;
	}

	private static int interpolateColor(int from, int to, float amount) {
		int red = Math.round(((from >> 16) & 255) * (1.0F - amount) + ((to >> 16) & 255) * amount);
		int green = Math.round(((from >> 8) & 255) * (1.0F - amount) + ((to >> 8) & 255) * amount);
		int blue = Math.round((from & 255) * (1.0F - amount) + (to & 255) * amount);
		return (from & 0xFF000000) | red << 16 | green << 8 | blue;
	}

	private static boolean inside(float x, float y, int left, int top, int boxWidth, int boxHeight) {
		return x >= left && x <= left + boxWidth && y >= top && y <= top + boxHeight;
	}

	private static boolean insideToggle(float mouseX, float mouseY, int x, int y) {
		return inside(mouseX, mouseY, x - 4, y - 2, 42, 18);
	}

	@Override
	public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != 0) {
			return super.mouseClicked(event, doubleClick);
		}
		Layout layout = getLayout(animationProgress());
		float mouseX = layout.toPanelX(event.x());
		float mouseY = layout.toPanelY(event.y());
		if (activeColorId != null) {
			int x = (PANEL_WIDTH - 360) / 2;
			int y = (PANEL_HEIGHT - 260) / 2;
			for (int index = 0; index < VisualSettings.ColorPreset.values().length; index++) {
				VisualSettings.ColorPreset preset = VisualSettings.ColorPreset.values()[index];
				int presetButtonX = x + 30 + index * 74;
				if (inside(mouseX, mouseY, presetButtonX - 3, y + 51, 70, 48)) {
					activeRgbPreset = preset.id();
					rgbRed = (preset.color() >>> 16) & 255;
					rgbGreen = (preset.color() >>> 8) & 255;
					rgbBlue = preset.color() & 255;
					if (redInput != null)
						redInput.setValue(Objects.requireNonNull(Integer.toString(rgbRed)));
					if (greenInput != null)
						greenInput.setValue(Objects.requireNonNull(Integer.toString(rgbGreen)));
					if (blueInput != null)
						blueInput.setValue(Objects.requireNonNull(Integer.toString(rgbBlue)));
					return true;
				}
			}
			if (inside(mouseX, mouseY, x + 30, y + 128, 64, 24)) {
				activeRgbField = "rgb.red";
				activeRgbPreset = null;
				setRgbInputFocus();
				if (redInput != null) {
					redInput.setFocused(true);
				}
				return true;
			}
			if (inside(mouseX, mouseY, x + 112, y + 128, 64, 24)) {
				activeRgbField = "rgb.green";
				activeRgbPreset = null;
				setRgbInputFocus();
				if (greenInput != null) {
					greenInput.setFocused(true);
				}
				return true;
			}
			if (inside(mouseX, mouseY, x + 194, y + 128, 64, 24)) {
				activeRgbField = "rgb.blue";
				activeRgbPreset = null;
				setRgbInputFocus();
				if (blueInput != null) {
					blueInput.setFocused(true);
				}
				return true;
			}
			if (inside(mouseX, mouseY, x + 30, y + 204, 144, 28)) {
				applyRgbEditor();
				return true;
			}
			if (inside(mouseX, mouseY, x + 186, y + 204, 144, 28)) {
				activeColorId = null;
				activeRgbField = null;
				activeRgbPreset = null;
				return true;
			}
			return true;
		}
		if (resetConfirmation) {
			return handleClick(mouseX, mouseY);
		}
		if (selectTab(mouseX, mouseY)) {
			return true;
		}
		float contentMouseX = mouseX - tabTransitionOffset();
		if (selectedTab == Tab.HUD && VisualSettings.catPhotoEnabled
				&& CAT_PHOTO_IMAGE.contains(contentMouseX, mouseY)) {
			Minecraft.getInstance().setScreen(new AutoSwapFix(this));
			return true;
		}
		String textField = textFieldAt(contentMouseX, mouseY);
		if (textField != null) {
			setActiveTextField(textField);
			if ("autoswap.item".equals(textField)) {
				autoSwapFeedback = null;
			}
			EditBox input = textInput(textField);
			if (input != null) {
				double inputMouseX = Math.max(input.getX(),
						Math.min(contentMouseX, input.getX() + input.getWidth()));
				double inputMouseY = Math.max(input.getY(),
						Math.min(mouseY, input.getY() + input.getHeight()));
				@NonNull
				MouseButtonEvent panelEvent = Objects.requireNonNull(
						new MouseButtonEvent(inputMouseX, inputMouseY,
								Objects.requireNonNull(event.buttonInfo())));
				input.mouseClicked(Objects.requireNonNull(panelEvent), doubleClick);
			}
			return true;
		}
		if (activeTextField != null) {
			setActiveTextField(null);
		}
		if (capturingAutoSwapKey && !isAutoSwapKeyButton(contentMouseX, mouseY)) {
			capturingAutoSwapKey = false;
		}
		if (beginSliderDrag(contentMouseX, mouseY)) {
			if ("menuScale".equals(draggingSlider)) {
				sliderDragLayout = layout;
			}
			return true;
		}
		if (handleClick(contentMouseX, mouseY)) {
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(@NonNull MouseButtonEvent event, double deltaX, double deltaY) {
		if (activeColorId != null) {
			EditBox input = rgbInput(activeRgbField);
			if (input != null) {
				Layout layout = getLayout(animationProgress());
				MouseButtonEvent panelEvent = new MouseButtonEvent(
						layout.toPanelX(event.x()), layout.toPanelY(event.y()), event.buttonInfo());
				return input.mouseDragged(panelEvent,
						deltaX / layout.scale, deltaY / layout.scale);
			}
		}
		if (draggingSlider == null) {
			EditBox input = activeTextInput();
			if (input != null) {
				Layout layout = getLayout(animationProgress());
				MouseButtonEvent panelEvent = new MouseButtonEvent(
						layout.toPanelX(event.x()) - tabTransitionOffset(),
						layout.toPanelY(event.y()), event.buttonInfo());
				return input.mouseDragged(panelEvent,
						deltaX / layout.scale, deltaY / layout.scale);
			}
			return super.mouseDragged(event, deltaX, deltaY);
		}
		Layout layout = "menuScale".equals(draggingSlider) && sliderDragLayout != null
				? sliderDragLayout
				: getLayout(animationProgress());
		applySlider(layout.toPanelX(event.x()) - tabTransitionOffset());
		return true;
	}

	private float tabTransitionOffset() {
		float progress = Math.min(1.0F, (System.nanoTime() - tabChangedAt) / 180_000_000.0F);
		return (1.0F - ease(progress)) * 14.0F;
	}

	@Override
	public boolean mouseReleased(@NonNull MouseButtonEvent event) {
		if (draggingSlider != null) {
			draggingSlider = null;
			sliderDragLayout = null;
			VisualSettings.save();
			notify("verityvisuals.notification.saved");
			return true;
		}
		if (activeColorId != null) {
			EditBox input = rgbInput(activeRgbField);
			if (input != null) {
				Layout layout = getLayout(animationProgress());
				MouseButtonEvent panelEvent = new MouseButtonEvent(
						layout.toPanelX(event.x()), layout.toPanelY(event.y()), event.buttonInfo());
				input.mouseReleased(panelEvent);
				return true;
			}
		}
		EditBox input = activeTextInput();
		if (input != null) {
			Layout layout = getLayout(animationProgress());
			MouseButtonEvent panelEvent = new MouseButtonEvent(
					layout.toPanelX(event.x()) - tabTransitionOffset(),
					layout.toPanelY(event.y()), event.buttonInfo());
			input.mouseReleased(panelEvent);
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean keyPressed(@NonNull KeyEvent event) {
		if (activeColorId != null) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
				activeColorId = null;
				activeRgbField = null;
				activeRgbPreset = null;
				return true;
			}
			EditBox input = rgbInput(activeRgbField);
			if (input != null) {
				return input.keyPressed(event);
			}
			return true;
		}
		if (capturingAutoSwapKey) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
				capturingAutoSwapKey = false;
				return true;
			}
			for (var hotbarKey : Minecraft.getInstance().options.keyHotbarSlots) {
				if (hotbarKey.matches(event)) {
					notify("verityvisuals.autoswap.key_conflict");
					return true;
				}
			}
			AutoSwapController.setActivationKeyCode(event.key());
			if (event.key() >= GLFW.GLFW_KEY_SPACE && event.key() <= GLFW.GLFW_KEY_LAST) {
				VisualSettings.save();
				capturingAutoSwapKey = false;
				notify("verityvisuals.notification.saved");
			}
			return true;
		}
		if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
			if (activeTextField != null) {
				setActiveTextField(null);
			} else if (resetConfirmation) {
				resetConfirmation = false;
			} else {
				requestClose();
			}
			return true;
		}
		EditBox input = activeTextInput();
		if (input != null) {
			input.keyPressed(event);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(@NonNull CharacterEvent event) {
		if (activeColorId != null) {
			EditBox input = rgbInput(activeRgbField);
			if (input != null) {
				return input.charTyped(event);
			}
			return true;
		}
		EditBox input = activeTextInput();
		if (input != null) {
			return input.charTyped(event);
		}
		return super.charTyped(event);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public void onClose() {
		VisualSettings.save();
		super.onClose();
	}

	@Override
	public void removed() {
		if (draggingSlider != null) {
			draggingSlider = null;
			sliderDragLayout = null;
			VisualSettings.save();
		}
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private record Bounds(int x, int y, int width, int height) {
		private boolean contains(float mouseX, float mouseY) {
			return inside(mouseX, mouseY, x, y, width, height);
		}
	}

	private record SliderBounds(int x, int y, int width) {
		private boolean contains(float mouseX, float mouseY) {
			return inside(mouseX, mouseY, x, y, width, 18);
		}
	}

	private record AutoSwapFeedback(@NonNull Component message, int color) {
	}

	private enum Tab {
		HUD("verityvisuals.tab.hud"),
		VISUALS("verityvisuals.tab.visuals"),
		EFFECTS("verityvisuals.tab.effects"),
		WAYPOINTS("verityvisuals.tab.waypoints"),
		AUTO_SWAP("verityvisuals.tab.auto_swap"),
		SETTINGS("verityvisuals.tab.general");

		private final @NonNull String translationKey;

		Tab(@NonNull String translationKey) {
			this.translationKey = translationKey;
		}
	}

	private record Layout(float scale, float offsetX, float offsetY) {
		private float toPanelX(double x) {
			return (float) ((x - offsetX) / scale);
		}

		private float toPanelY(double y) {
			return (float) ((y - offsetY) / scale);
		}
	}
}
