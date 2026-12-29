package com.verityvisuals.client.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import com.verityvisuals.client.VerityVisualsClient;
import com.verityvisuals.client.config.ConfigurationDraft;
import com.verityvisuals.client.config.ConfigurationDraft.Category;
import com.verityvisuals.client.config.ConfigurationDraft.Setting;
import com.verityvisuals.client.config.ConfigurationDraft.Type;
import com.verityvisuals.client.config.KeyNameFormatter;
import com.verityvisuals.client.config.VisualSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class ProfessionalConfigEditorScreen extends Screen {
	private static final int MAX_PANEL_WIDTH = 740;
	private static final int MAX_PANEL_HEIGHT = 470;
	private static final int MARGIN = 10;
	private static final int HEADER_HEIGHT = 42;
	private static final int ROW_GAP = 2;
	private static final int PANEL = 0xF018191C;
	private static final int TEXT = 0xFFF2F2F2;
	private static final int MUTED = 0xFF92969D;
	private static final int ROW_HEIGHT = 36;
	private static final int NUMBER_ROW_HEIGHT = 46;

	private final Screen parent;
	private final ConfigurationDraft draft;
	private final List<Category> categories;
	private final Map<String, Bounds> buttons = new HashMap<>();
	private final Map<String, SliderBounds> sliders = new HashMap<>();
	private @Nullable EditBox searchInput;
	private @Nullable EditBox valueInput;
	private @Nullable Setting modalSetting;
	private @Nullable Bounds modalInputBounds;
	private @Nullable Setting draggingSetting;
	private @Nullable Setting capturingSetting;
	private @Nullable String selectedCategory;
	private @Nullable Modal modal;
	private @NonNull String statusKey = "verityvisuals.config.editor.status.ready";
	private String searchDraft = "";
	private int categoryOffset;
	private int settingOffset;
	private List<Setting> filteredSettings = List.of();

	public ProfessionalConfigEditorScreen(Screen parent, ConfigurationDraft draft) {
		super(Component.translatable("verityvisuals.config.editor.title"));
		this.parent = parent;
		this.draft = draft;
		this.categories = draft.categories();
		selectedCategory = categories.isEmpty() ? null : categories.get(0).id();
	}

	@Override
	protected void init() {
		Layout layout = getLayout();
		String previousSearch = searchInput == null ? searchDraft
				: Objects.requireNonNull(searchInput.getValue());
		searchDraft = previousSearch;
		EditBox input = new EditBox(font, layout.contentX(), layout.top() + layout.headerInset(),
				layout.contentWidth(), 18, Component.translatable("verityvisuals.config.editor.search"));
		searchInput = input;
		input.setMaxLength(80);
		input.setValue(Objects.requireNonNull(previousSearch));
		input.setResponder(value -> {
			searchDraft = value;
			settingOffset = 0;
		});
		addRenderableWidget(input);
		if (modal == Modal.EDIT_VALUE && modalSetting != null) {
			Setting setting = modalSetting;
			createValueInput(layout, setting, valueInput == null ? initialValue(setting)
					: Objects.requireNonNull(valueInput.getValue()));
		}
	}

	@Override
	public void render(@NonNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		Layout layout = getLayout();
		buttons.clear();
		sliders.clear();
		graphics.fill(0, 0, width, height, 0x8808090B);
		graphics.fill(layout.left(), layout.top(), layout.left() + layout.panelWidth(),
				layout.top() + layout.panelHeight(), PANEL);
		graphics.fill(layout.left(), layout.top(), layout.left() + layout.panelWidth(),
				layout.top() + 3, VisualSettings.menuAccentColor);

		graphics.drawString(font, fitText(nonNull(Component.literal(
						nonNullText(draft.name()))), layout.navWidth() - 24),
				layout.left() + 12, layout.top() + (layout.compactHeader() ? 7 : 12), TEXT, false);
		Component changeState = Component.translatable(draft.hasChanges()
				? "verityvisuals.config.editor.unsaved" : "verityvisuals.config.editor.saved");
		graphics.drawString(font, fitText(nonNull(changeState), layout.navWidth() - 24),
				layout.left() + 12, layout.top() + (layout.compactHeader() ? 22 : 29),
				draft.hasChanges() ? VisualSettings.menuAccentColor : MUTED, false);
		graphics.drawString(font, fitText(nonNull(
						Component.translatable("verityvisuals.config.editor.title")),
						layout.contentWidth() - 12),
				layout.contentX(), layout.top() + (layout.compactHeader() ? 7 : 12), TEXT, false);

		drawCategories(graphics, layout, mouseX, mouseY);
		drawSettings(graphics, layout, mouseX, mouseY);
		drawActions(graphics, layout, mouseX, mouseY);
		super.render(graphics, mouseX, mouseY, delta);
		if (modal != null) {
			drawModal(graphics, layout, mouseX, mouseY);
		}
	}

	private void drawCategories(GuiGraphics graphics, Layout layout, int mouseX, int mouseY) {
		int top = layout.top() + layout.contentTop();
		int bottom = layout.top() + layout.contentBottom();
		int availableHeight = Math.max(0, bottom - top);
		int rowHeight = layout.compactHeader() ? 23 : 26;
		int visible = Math.max(1, availableHeight / rowHeight);
		categoryOffset = Math.min(categoryOffset, Math.max(0, categories.size() - visible));
		graphics.fill(layout.left() + 8, top, layout.left() + layout.navWidth() - 4,
				bottom, 0x66202023);
		graphics.enableScissor(layout.left() + 8, top,
				layout.left() + layout.navWidth() - 4, bottom);
		for (int index = categoryOffset; index < Math.min(categories.size(), categoryOffset + visible + 1);
				index++) {
			Category category = categories.get(index);
			int rowY = top + (index - categoryOffset) * rowHeight;
			boolean selected = category.id().equals(selectedCategory);
			boolean changed = draft.isCategoryChanged(category.id());
			Bounds bounds = new Bounds(layout.left() + 8, rowY,
					layout.navWidth() - 12, rowHeight - 2);
			buttons.put("category:" + category.id(), bounds);
			graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(),
					bounds.y() + bounds.height(), selected ? 0xFF303136 : 0x77202023);
			if (selected) {
				graphics.fill(bounds.x(), bounds.y(), bounds.x() + 2,
						bounds.y() + bounds.height(), VisualSettings.menuAccentColor);
			}
			String label = nonNull(Component.translatable(category.translationKey())).getString()
					+ (changed ? " *" : "");
			graphics.drawString(font, fitText(nonNull(Component.literal(label)), bounds.width() - 12),
					bounds.x() + 7, bounds.y() + (bounds.height() - 8) / 2,
					selected ? TEXT : changed ? VisualSettings.menuAccentColor : MUTED, false);
		}
		graphics.disableScissor();
		if (categories.size() > visible && availableHeight > 0) {
			drawScrollbar(graphics, layout.left() + layout.navWidth() - 8, top,
					availableHeight, visible, categories.size(), categoryOffset,
					Math.max(0, categories.size() - visible));
		}
	}

	private void drawSettings(GuiGraphics graphics, Layout layout, int mouseX, int mouseY) {
		filteredSettings = selectedCategory == null
				? List.of() : draft.settings(selectedCategory, searchDraft);
		int top = layout.top() + layout.contentTop();
		int bottom = layout.top() + layout.contentBottom();
		int viewportHeight = Math.max(0, bottom - top);
		int maxOffset = maxSettingOffset(filteredSettings, viewportHeight);
		settingOffset = Math.min(settingOffset, maxOffset);
		graphics.fill(layout.contentX(), top, layout.contentX() + layout.contentWidth(),
				bottom, 0x44202023);
		if (viewportHeight > 0) {
			graphics.enableScissor(layout.contentX(), top,
					layout.contentX() + layout.contentWidth(), bottom);
			int y = top;
			for (int index = settingOffset; index < filteredSettings.size(); index++) {
				Setting setting = filteredSettings.get(index);
				int rowHeight = rowHeight(setting);
				if (y >= bottom) {
					break;
				}
				drawSetting(graphics, setting, index, layout, y, rowHeight, mouseX, mouseY);
				y += rowHeight + ROW_GAP;
			}
			graphics.disableScissor();
		}
		if (filteredSettings.isEmpty()) {
			graphics.drawCenteredString(font,
					Component.translatable("verityvisuals.config.editor.no_results"),
					layout.contentX() + layout.contentWidth() / 2, top + 8, MUTED);
		}
		int totalHeight = totalHeight(filteredSettings);
		if (totalHeight > viewportHeight && viewportHeight > 0) {
			int visibleRows = Math.max(1, viewportHeight / 46);
			drawScrollbar(graphics, layout.left() + layout.panelWidth() - 8, top,
					viewportHeight, visibleRows, filteredSettings.size(), settingOffset, maxOffset);
		}
	}

	private void drawSetting(GuiGraphics graphics, Setting setting, int index, Layout layout,
			int y, int rowHeight, int mouseX, int mouseY) {
		int x = layout.contentX() + 6;
		int rowWidth = layout.contentWidth() - 16;
		boolean changed = draft.isChanged(setting);
		graphics.fill(x, y, x + rowWidth, y + rowHeight - 2,
				changed ? 0xFF28292D : index % 2 == 0 ? 0x77202023 : 0x66202023);
		if (changed) {
			graphics.fill(x, y, x + 2, y + rowHeight - 2, VisualSettings.menuAccentColor);
		}
		boolean numeric = setting.type() == Type.NUMBER || setting.type() == Type.INTEGER;
		int labelWidth = Math.max(1, numeric ? rowWidth - 120
				: rowWidth - (changed ? 58 : 12));
		graphics.drawString(font, fitText(nonNull(setting.label()), labelWidth),
				x + 8, y + 5, changed ? TEXT : MUTED, false);
		if (changed) {
			graphics.drawString(font, "*", x + rowWidth - 50, y + 5,
					VisualSettings.menuAccentColor, false);
			Bounds reset = new Bounds(x + rowWidth - 43, y + 3, 38, 17);
			buttons.put("reset:" + setting.path(), reset);
			drawButton(graphics, "reset:" + setting.path(), reset,
					Component.translatable("verityvisuals.config.editor.reset"), mouseX, mouseY, true);
		}

		JsonElement value = draft.value(setting);
		if (setting.type() == Type.NUMBER || setting.type() == Type.INTEGER) {
			drawNumericSlider(graphics, setting, value, x, y, rowWidth, rowHeight, mouseX, mouseY);
		} else {
			drawValueControl(graphics, setting, value, x, y, rowWidth, rowHeight, mouseX, mouseY);
		}
	}

	private void drawNumericSlider(GuiGraphics graphics, Setting setting, JsonElement value,
			int x, int y, int rowWidth, int rowHeight, int mouseX, int mouseY) {
		String formatted = setting.type() == Type.INTEGER
				? Integer.toString(value.getAsInt())
				: String.format(Locale.ROOT, "%.2f", value.getAsDouble());
		Bounds valueBounds = new Bounds(x + rowWidth - 110, y + 4, 58, 18);
		buttons.put("value:" + setting.path(), valueBounds);
		drawButton(graphics, "value:" + setting.path(), valueBounds,
				nonNull(Component.literal(nonNullText(formatted))), mouseX, mouseY, true);
		int sliderX = x + 10;
		int sliderWidth = Math.max(1, rowWidth - 20);
		int sliderY = y + rowHeight - 12;
		sliders.put(setting.path(), new SliderBounds(sliderX, sliderY, sliderWidth));
		float fraction = (float) ((value.getAsDouble() - setting.minimum())
				/ (setting.maximum() - setting.minimum()));
		fraction = Math.max(0.0F, Math.min(1.0F, fraction));
		graphics.fill(sliderX, sliderY, sliderX + sliderWidth, sliderY + 3, 0xFF44464B);
		int knobX = sliderX + Math.round((sliderWidth - 6) * fraction);
		graphics.fill(sliderX, sliderY, knobX + 3, sliderY + 3, VisualSettings.menuAccentColor);
		graphics.fill(knobX, sliderY - 3, knobX + 6, sliderY + 6, TEXT);
	}

	private void drawValueControl(GuiGraphics graphics, Setting setting, JsonElement value,
			int x, int y, int rowWidth, int rowHeight, int mouseX, int mouseY) {
		int controlY = y + rowHeight - 23;
		boolean changed = draft.isChanged(setting);
		int controlRight = changed ? rowWidth - 51 : rowWidth - 8;
		int controlWidth = Math.max(1, controlRight - 10);
		Bounds control = new Bounds(x + 8, controlY, controlWidth, 21);
		String id = "control:" + setting.path();
		buttons.put(id, control);
		Component label;
		switch (setting.type()) {
			case BOOLEAN -> label = Component.translatable(value.getAsBoolean()
					? "verityvisuals.state.enabled" : "verityvisuals.state.disabled");
			case COLOR -> label = nonNull(
					Component.literal(nonNullText(String.format(Locale.ROOT, "#%08X", value.getAsInt()))));
			case ENUM -> label = choiceLabel(setting, value.getAsString());
			case KEYBIND -> label = keyName(setting, value);
			case TEXT, NUMBER_INPUT, INTEGER_INPUT -> label = nonNull(
					Component.literal(nonNullText(value.getAsString())));
			default -> label = Component.empty();
		}
		drawButton(graphics, id, control,
				fitText(nonNull(label), controlWidth - (setting.type() == Type.COLOR ? 24 : 10)),
				mouseX, mouseY, true);
		if (setting.type() == Type.COLOR) {
			graphics.fill(control.x() + 5, control.y() + 5,
					control.x() + 17, control.y() + 17, value.getAsInt());
			graphics.fill(control.x() + 7, control.y() + 7,
					control.x() + 15, control.y() + 15, 0xFF202124);
			graphics.fill(control.x() + 9, control.y() + 9,
					control.x() + 13, control.y() + 13, value.getAsInt());
		}
	}

	private void drawActions(GuiGraphics graphics, Layout layout, int mouseX, int mouseY) {
		ActionLayout actions = getActionLayout(layout);
		drawButton(graphics, "action:save", actions.save(),
				Component.translatable("verityvisuals.config.editor.save"), mouseX, mouseY, true);
		drawButton(graphics, "action:apply", actions.apply(),
				Component.translatable("verityvisuals.config.editor.apply"), mouseX, mouseY, true);
		drawButton(graphics, "action:cancel", actions.cancel(),
				Component.translatable("verityvisuals.config.editor.cancel"), mouseX, mouseY, true);
		drawButton(graphics, "action:reset_category", actions.resetCategory(),
				Component.translatable("verityvisuals.config.editor.reset_category"),
				mouseX, mouseY, selectedCategory != null);
		drawButton(graphics, "action:reset_all", actions.resetAll(),
				Component.translatable("verityvisuals.config.editor.reset_all"),
				mouseX, mouseY, true);
		int statusWidth = layout.panelWidth() - 24;
		graphics.drawString(font, fitText(nonNull(
				Component.translatable(nonNullText(statusKey))), statusWidth),
				layout.left() + 12, layout.top() + layout.statusY(),
				statusKey.endsWith("_error") ? 0xFFFF7777
						: draft.hasChanges() ? VisualSettings.menuAccentColor : MUTED, false);
	}

	private void drawModal(GuiGraphics graphics, Layout layout, int mouseX, int mouseY) {
		graphics.fill(layout.left(), layout.top(), layout.left() + layout.panelWidth(),
				layout.top() + layout.panelHeight(), 0xAA000000);
		int modalWidth = Math.max(1, Math.min(360, layout.panelWidth() - 24));
		int modalHeight = Math.max(1, Math.min(174, layout.panelHeight() - 24));
		int x = layout.left() + (layout.panelWidth() - modalWidth) / 2;
		int y = layout.top() + (layout.panelHeight() - modalHeight) / 2;
		graphics.fill(x, y, x + modalWidth, y + modalHeight, 0xFF202124);
		graphics.fill(x, y, x + modalWidth, y + 3, VisualSettings.menuAccentColor);
		Component title = modalTitle();
		graphics.drawCenteredString(font, fitText(nonNull(title), modalWidth - 24),
				x + modalWidth / 2, y + 12, TEXT);

		if (modal == Modal.EDIT_VALUE && modalSetting != null && modalSetting.type() == Type.COLOR) {
			try {
				graphics.fill(x + 14, y + 43, x + 34, y + 63,
						parseColor(valueInput == null ? "" : valueInput.getValue(),
								draft.value(modalSetting).getAsInt()));
			} catch (IllegalArgumentException ignored) {
				graphics.fill(x + 14, y + 43, x + 34, y + 63, 0xFF555555);
			}
		}
		if (modal != Modal.EDIT_VALUE) {
			graphics.drawWordWrap(font, nonNull(modalMessage()), x + 16, y + 38, modalWidth - 32, MUTED);
		} else if (valueInput != null) {
			valueInput.render(graphics, mouseX, mouseY, 0.0F);
		}

		int buttonY = y + modalHeight - 34;
		int buttonWidth = Math.max(1, (modalWidth - 36) / 2);
		Bounds accept = new Bounds(x + 12, buttonY, buttonWidth, 24);
		Bounds cancel = new Bounds(x + modalWidth - 12 - buttonWidth, buttonY, buttonWidth, 24);
		buttons.put("modal:accept", accept);
		buttons.put("modal:cancel", cancel);
		drawButton(graphics, "modal:accept", accept, nonNull(modalAcceptLabel()),
				mouseX, mouseY, true);
		drawButton(graphics, "modal:cancel", cancel,
				Component.translatable("verityvisuals.config.editor.cancel"), mouseX, mouseY, true);
	}

	@Override
	public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
		if (capturingSetting != null) {
			Setting setting = Objects.requireNonNull(capturingSetting);
			if (setting.path().equals("openMenuKey")) {
				String keyId = InputConstants.Type.MOUSE.getOrCreate(event.button()).getName();
				if (draft.setValue(setting, new JsonPrimitive(keyId))) {
					statusKey = "verityvisuals.config.editor.status.changed";
				}
				capturingSetting = null;
			} else {
				statusKey = "verityvisuals.config.editor.status.key_keyboard_only";
				capturingSetting = null;
			}
			return true;
		}
		if (event.button() != 0) {
			return super.mouseClicked(event, doubleClick);
		}
		float mouseX = (float) event.x();
		float mouseY = (float) event.y();
		if (modal != null) {
			if (hit("modal:accept", mouseX, mouseY)) {
				acceptModal();
				return true;
			}
			if (hit("modal:cancel", mouseX, mouseY)) {
				closeModal();
				return true;
			}
			Bounds inputBounds = modalInputBounds;
			if (inputBounds != null && inputBounds.contains(mouseX, mouseY)) {
				return super.mouseClicked(event, doubleClick);
			}
			return true;
		}

		for (Category category : categories) {
			if (hit("category:" + category.id(), mouseX, mouseY)) {
				selectedCategory = category.id();
				settingOffset = 0;
				capturingSetting = null;
				return true;
			}
		}
		if (hit("action:save", mouseX, mouseY)) {
			saveDraft();
			return true;
		}
		if (hit("action:apply", mouseX, mouseY)) {
			applyDraft();
			return true;
		}
		if (hit("action:cancel", mouseX, mouseY)) {
			cancelEditing();
			return true;
		}
		if (hit("action:reset_category", mouseX, mouseY)) {
			modal = Modal.RESET_CATEGORY;
			setFocused(null);
			return true;
		}
		if (hit("action:reset_all", mouseX, mouseY)) {
			modal = Modal.RESET_ALL;
			setFocused(null);
			return true;
		}
		Layout layout = getLayout();
		if (!inside(mouseX, mouseY, layout.contentX(), layout.top() + layout.contentTop(),
				layout.contentWidth(), layout.contentBottom() - layout.contentTop())) {
			return super.mouseClicked(event, doubleClick);
		}
		for (Setting setting : filteredSettings) {
			if (hit("reset:" + setting.path(), mouseX, mouseY)) {
				draft.reset(setting);
				statusKey = "verityvisuals.config.editor.status.reset";
				return true;
			}
			if (hit("control:" + setting.path(), mouseX, mouseY)) {
				activateControl(setting);
				return true;
			}
			if (hit("value:" + setting.path(), mouseX, mouseY)) {
				openValueModal(setting);
				return true;
			}
			SliderBounds slider = sliders.get(setting.path());
			if (slider != null && slider.contains(mouseX, mouseY)) {
				draggingSetting = setting;
				applySlider(setting, mouseX);
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(@NonNull MouseButtonEvent event, double deltaX, double deltaY) {
		if (draggingSetting == null) {
			return super.mouseDragged(event, deltaX, deltaY);
		}
		applySlider(draggingSetting, (float) event.x());
		return true;
	}

	@Override
	public boolean mouseReleased(@NonNull MouseButtonEvent event) {
		if (draggingSetting != null) {
			draggingSetting = null;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		Layout layout = getLayout();
		if (verticalAmount != 0.0
				&& inside((float) mouseX, (float) mouseY, layout.left() + 8,
						layout.top() + layout.contentTop(), layout.navWidth() - 12,
						layout.contentBottom() - layout.contentTop())) {
			int visible = Math.max(1, (layout.contentBottom() - layout.contentTop()) / 26);
			int max = Math.max(0, categories.size() - visible);
			categoryOffset = clamp(categoryOffset - (int) Math.signum(verticalAmount), 0, max);
			return true;
		}
		if (verticalAmount != 0.0
				&& inside((float) mouseX, (float) mouseY, layout.contentX(),
						layout.top() + layout.contentTop(), layout.contentWidth(),
						layout.contentBottom() - layout.contentTop())) {
			List<Setting> current = selectedCategory == null ? List.of()
					: draft.settings(selectedCategory, searchDraft);
			settingOffset = clamp(settingOffset - (int) Math.signum(verticalAmount), 0,
					maxSettingOffset(current, layout.contentBottom() - layout.contentTop()));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(@NonNull KeyEvent event) {
		if (capturingSetting != null) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
				capturingSetting = null;
				statusKey = "verityvisuals.config.editor.status.ready";
				return true;
			}
			Setting setting = Objects.requireNonNull(capturingSetting);
			if (setting.path().equals("autoSwapKeyCode")) {
				for (var hotbarKey : Minecraft.getInstance().options.keyHotbarSlots) {
					if (hotbarKey.matches(event)) {
						statusKey = "verityvisuals.config.editor.status.key_conflict";
						return true;
					}
				}
				if (event.key() == VisualSettings.autoSwapKeyCode) {
					statusKey = "verityvisuals.config.editor.status.key_conflict";
					return true;
				}
				if (InputConstants.Type.KEYSYM.getOrCreate(event.key()).getName()
						.equals(VerityVisualsClient.openMenuKeyId())) {
					statusKey = "verityvisuals.config.editor.status.key_conflict";
					return true;
				}
				if (event.key() < GLFW.GLFW_KEY_SPACE || event.key() > GLFW.GLFW_KEY_LAST) {
					statusKey = "verityvisuals.config.editor.status.invalid_key";
					return true;
				}
				draft.setValue(setting, new JsonPrimitive(event.key()));
			} else {
				for (var hotbarKey : Minecraft.getInstance().options.keyHotbarSlots) {
					if (hotbarKey.matches(event)) {
						statusKey = "verityvisuals.config.editor.status.key_conflict";
						return true;
					}
				}
				if (event.key() == VisualSettings.autoSwapKeyCode) {
					statusKey = "verityvisuals.config.editor.status.key_conflict";
					return true;
				}
				String keyId = InputConstants.Type.KEYSYM.getOrCreate(event.key()).getName();
				draft.setValue(setting, new JsonPrimitive(keyId));
			}
			capturingSetting = null;
			statusKey = "verityvisuals.config.editor.status.changed";
			return true;
		}
		if (modal != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			closeModal();
			return true;
		}
		if (modal == null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			cancelEditing();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		cancelEditing();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void activateControl(Setting setting) {
		switch (setting.type()) {
			case BOOLEAN -> draft.setValue(setting,
					new JsonPrimitive(!draft.value(setting).getAsBoolean()));
			case ENUM -> {
				List<String> options = setting.options();
				int current = options.indexOf(draft.value(setting).getAsString());
				draft.setValue(setting, new JsonPrimitive(options.get((current + 1) % options.size())));
			}
			case COLOR, TEXT, NUMBER_INPUT, INTEGER_INPUT -> openValueModal(setting);
			case KEYBIND -> {
				capturingSetting = setting;
				statusKey = "verityvisuals.config.editor.status.press_key";
			}
			case NUMBER, INTEGER -> openValueModal(setting);
		}
		if (setting.type() == Type.BOOLEAN || setting.type() == Type.ENUM) {
			statusKey = "verityvisuals.config.editor.status.changed";
		}
	}

	private void applySlider(Setting setting, float mouseX) {
		SliderBounds bounds = sliders.get(setting.path());
		if (bounds == null) {
			return;
		}
		double fraction = Math.max(0.0, Math.min(1.0, (mouseX - bounds.x()) / bounds.width()));
		double raw = setting.minimum() + (setting.maximum() - setting.minimum()) * fraction;
		double steps = Math.rint((raw - setting.minimum()) / setting.step());
		double snapped = Math.max(setting.minimum(),
				Math.min(setting.maximum(), setting.minimum() + steps * setting.step()));
		if (setting.type() == Type.INTEGER) {
			draft.setValue(setting, new JsonPrimitive((int) Math.round(snapped)));
		} else {
			draft.setValue(setting, new JsonPrimitive(snapped));
		}
		statusKey = "verityvisuals.config.editor.status.changed";
	}

	private void openValueModal(Setting setting) {
		modalSetting = setting;
		modal = Modal.EDIT_VALUE;
		createValueInput(getLayout(), setting, initialValue(setting));
	}

	private String initialValue(Setting setting) {
		JsonElement value = draft.value(setting);
		return switch (setting.type()) {
			case COLOR -> String.format(Locale.ROOT, "#%08X", value.getAsInt());
			default -> value.getAsString();
		};
	}

	private void createValueInput(Layout layout, Setting setting, String value) {
		if (valueInput != null) {
			removeWidget(valueInput);
		}
		int modalWidth = Math.max(1, Math.min(360, layout.panelWidth() - 24));
		int x = layout.left() + (layout.panelWidth() - modalWidth) / 2 + 12;
		int y = layout.top() + (layout.panelHeight() - Math.min(174, layout.panelHeight() - 24)) / 2 + 56;
		EditBox input = new EditBox(font, x, y, Math.max(1, modalWidth - 24), 22,
				Component.empty());
		valueInput = input;
		modalInputBounds = new Bounds(x, y, Math.max(1, modalWidth - 24), 22);
		input.setMaxLength(setting.type() == Type.COLOR ? 9 : setting.maxLength() > 0
				? setting.maxLength() : 32);
		input.setValue(Objects.requireNonNull(value));
		input.setFilter(text -> switch (setting.type()) {
			case COLOR -> text.matches("#?[0-9a-fA-F]{0,8}");
			case NUMBER, NUMBER_INPUT -> text.matches("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d*)?");
			case INTEGER, INTEGER_INPUT -> text.matches("[+-]?\\d*");
			case TEXT -> text.chars().noneMatch(Character::isISOControl);
			default -> true;
		});
		addRenderableWidget(input);
		setFocused(input);
	}

	private void acceptModal() {
		Modal activeModal = modal;
		if (activeModal == null) {
			return;
		}
		switch (activeModal) {
			case EDIT_VALUE -> applyValueInput();
			case RESET_CATEGORY -> {
				if (selectedCategory != null) {
					draft.resetCategory(selectedCategory);
					statusKey = "verityvisuals.config.editor.status.reset";
				}
				closeModal();
			}
			case RESET_ALL -> {
				draft.resetAll();
				statusKey = "verityvisuals.config.editor.status.reset";
				closeModal();
			}
			case DISCARD -> {
				draft.discard();
				Minecraft.getInstance().setScreen(parent);
			}
			default -> closeModal();
		}
	}

	private void applyValueInput() {
		Setting setting = modalSetting;
		EditBox input = valueInput;
		if (setting == null || input == null) {
			closeModal();
			return;
		}
		try {
			String text = Objects.requireNonNull(input.getValue());
			JsonPrimitive value = switch (setting.type()) {
				case COLOR -> new JsonPrimitive(parseColor(text, draft.value(setting).getAsInt()));
				case INTEGER, INTEGER_INPUT -> new JsonPrimitive(Integer.parseInt(text));
				case NUMBER, NUMBER_INPUT -> new JsonPrimitive(Double.parseDouble(text));
				case TEXT -> new JsonPrimitive(text);
				default -> throw new IllegalArgumentException("Setting does not accept direct input");
			};
			if (!draft.setValue(setting, value)) {
				statusKey = "verityvisuals.config.editor.status.invalid_value";
				return;
			}
			statusKey = "verityvisuals.config.editor.status.changed";
			closeModal();
		} catch (IllegalArgumentException exception) {
			statusKey = "verityvisuals.config.editor.status.invalid_value";
		}
	}

	private void closeModal() {
		if (valueInput != null) {
			removeWidget(valueInput);
			valueInput = null;
		}
		if (searchInput != null) {
			setFocused(searchInput);
		}
		modal = null;
		modalSetting = null;
		modalInputBounds = null;
	}

	private void saveDraft() {
		try {
			draft.save();
			statusKey = "verityvisuals.config.editor.status.saved_ok";
		} catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException exception) {
			VerityVisualsClient.LOGGER.error(
					"Could not save edited configuration '{}'", draft.name(), exception);
			statusKey = "verityvisuals.config.editor.status.save_error";
		}
	}

	private void applyDraft() {
		try {
			draft.applyToGame();
			statusKey = "verityvisuals.config.editor.status.applied";
		} catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException exception) {
			VerityVisualsClient.LOGGER.error(
					"Could not apply edited configuration '{}'", draft.name(), exception);
			statusKey = "verityvisuals.config.editor.status.apply_error";
		}
	}

	private void cancelEditing() {
		if (modal != null) {
			closeModal();
		}
		if (draft.hasChanges()) {
			modal = Modal.DISCARD;
			setFocused(null);
		} else {
			Minecraft.getInstance().setScreen(parent);
		}
	}

	private Component modalTitle() {
		Modal activeModal = modal;
		if (activeModal == null) {
			return Component.empty();
		}
		return switch (activeModal) {
			case EDIT_VALUE -> Component.translatable("verityvisuals.config.editor.value_title",
					modalSetting == null ? "" : modalSetting.label());
			case RESET_CATEGORY -> Component.translatable("verityvisuals.config.editor.reset_category_title");
			case RESET_ALL -> Component.translatable("verityvisuals.config.editor.reset_all_title");
			case DISCARD -> Component.translatable("verityvisuals.config.editor.discard_title");
			default -> Component.empty();
		};
	}

	private Component modalMessage() {
		Modal activeModal = modal;
		if (activeModal == null) {
			return Component.empty();
		}
		return switch (activeModal) {
			case RESET_CATEGORY -> Component.translatable(
					"verityvisuals.config.editor.reset_category_confirm");
			case RESET_ALL -> Component.translatable("verityvisuals.config.editor.reset_all_confirm");
			case DISCARD -> Component.translatable("verityvisuals.config.editor.discard_confirm");
			default -> Component.empty();
		};
	}

	private @NonNull Component modalAcceptLabel() {
		Modal activeModal = modal;
		if (activeModal == null) {
			return Component.empty();
		}
		return switch (activeModal) {
			case EDIT_VALUE -> Component.translatable("verityvisuals.config.editor.apply");
			case DISCARD -> Component.translatable("verityvisuals.config.editor.discard");
			default -> Component.translatable("verityvisuals.config.editor.confirm");
		};
	}

	private Component choiceLabel(Setting setting, String value) {
		String key = switch (setting.path()) {
			case "killEffectType" -> "verityvisuals.effects.kill." + value.toLowerCase(Locale.ROOT);
			case "effectColorMode" -> "verityvisuals.effects.color." + value.toLowerCase(Locale.ROOT);
			case "menuAccentPreset" -> "verityvisuals.color.preset." + value.toLowerCase(Locale.ROOT);
			case "menuAccentColorMode" -> "CUSTOM".equals(value)
					? "verityvisuals.settings.accent_mode.custom"
					: "verityvisuals.settings.accent_mode.preset";
			case "selectedMenuTab" -> "verityvisuals.tab." + value.toLowerCase(Locale.ROOT);
			default -> null;
		};
		return key == null ? nonNull(Component.literal(nonNullText(value)))
				: nonNull(Component.translatable(key));
	}

	private Component keyName(Setting setting, JsonElement value) {
		if (setting.path().equals("autoSwapKeyCode")) {
			return KeyNameFormatter.formatKeyCode(value.getAsInt());
		}
		return KeyNameFormatter.format(InputConstants.getKey(nonNullText(value.getAsString())));
	}

	private ActionLayout getActionLayout(Layout layout) {
		int innerWidth = Math.max(1, layout.panelWidth() - 24);
		if (layout.compact()) {
			int tripleWidth = Math.max(1, (innerWidth - 16) / 3);
			int pairWidth = Math.max(1, (innerWidth - 8) / 2);
			int firstY = layout.top() + layout.actionTop();
			int secondY = firstY + 22;
			return new ActionLayout(
					new Bounds(layout.left() + 12, firstY, tripleWidth, 20),
					new Bounds(layout.left() + 12 + tripleWidth + 8, firstY, tripleWidth, 20),
					new Bounds(layout.left() + 12 + (tripleWidth + 8) * 2, firstY, tripleWidth, 20),
					new Bounds(layout.left() + 12, secondY, pairWidth, 20),
					new Bounds(layout.left() + 12 + pairWidth + 8, secondY, pairWidth, 20));
		}
		int buttonWidth = Math.max(1, (innerWidth - 32) / 5);
		int x = layout.left() + 12;
		int y = layout.top() + layout.actionTop();
		return new ActionLayout(
				new Bounds(x, y, buttonWidth, 22),
				new Bounds(x + buttonWidth + 8, y, buttonWidth, 22),
				new Bounds(x + (buttonWidth + 8) * 2, y, buttonWidth, 22),
				new Bounds(x + (buttonWidth + 8) * 3, y, buttonWidth, 22),
				new Bounds(x + (buttonWidth + 8) * 4, y, buttonWidth, 22));
	}

	private Layout getLayout() {
		int panelWidth = Math.max(1, Math.min(MAX_PANEL_WIDTH, width - MARGIN * 2));
		int panelHeight = Math.max(1, Math.min(MAX_PANEL_HEIGHT, height - MARGIN * 2));
		int left = Math.max(0, (width - panelWidth) / 2);
		int top = Math.max(0, (height - panelHeight) / 2);
		boolean compact = panelWidth < 520;
		boolean compactHeader = panelHeight < 230;
		int navWidth = Math.min(170, Math.max(76, panelWidth / 4));
		int contentX = left + navWidth + 12;
		int contentWidth = Math.max(1, panelWidth - navWidth - 24);
		int actionTop = panelHeight - (compact ? (compactHeader ? 50 : 56) : 34);
		int contentTop = compactHeader ? 42 : HEADER_HEIGHT + 4;
		int contentBottom = Math.max(contentTop, actionTop - (compactHeader ? 20 : 30));
		int statusY = actionTop - 17;
		return new Layout(left, top, panelWidth, panelHeight, navWidth, contentX, contentWidth,
				contentTop, contentBottom, actionTop, statusY, compactHeader, compact);
	}

	private int rowHeight(Setting setting) {
		return setting.type() == Type.NUMBER || setting.type() == Type.INTEGER
				? NUMBER_ROW_HEIGHT : ROW_HEIGHT;
	}

	private int totalHeight(List<Setting> items) {
		int total = 0;
		for (Setting setting : items) {
			total += rowHeight(setting) + ROW_GAP;
		}
		return total;
	}

	private int maxSettingOffset(List<Setting> items, int viewportHeight) {
		int offset = 0;
		int contentHeight = totalHeight(items);
		while (offset < items.size() - 1 && contentHeight > viewportHeight) {
			contentHeight -= rowHeight(items.get(offset)) + ROW_GAP;
			offset++;
		}
		return offset;
	}

	private void drawScrollbar(GuiGraphics graphics, int x, int y, int height,
			int visibleCount, int totalCount, int offset, int maxOffset) {
		graphics.fill(x, y, x + 3, y + height, 0xFF34363A);
		int thumbHeight = Math.max(12, height * visibleCount / Math.max(1, totalCount));
		int travel = Math.max(0, height - thumbHeight);
		int thumbY = y + (maxOffset == 0 ? 0 : travel * offset / maxOffset);
		graphics.fill(x, thumbY, x + 3, thumbY + thumbHeight, VisualSettings.menuAccentColor);
	}

	private void drawButton(GuiGraphics graphics, String id, Bounds bounds, @NonNull Component label,
			int mouseX, int mouseY, boolean enabled) {
		buttons.put(id, bounds);
		boolean hovered = enabled && bounds.contains(mouseX, mouseY);
		graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(),
				bounds.y() + bounds.height(),
				!enabled ? 0xFF202124 : hovered ? 0xFF34363A : 0xFF292A2E);
		graphics.fill(bounds.x(), bounds.y(), bounds.x() + 2,
				bounds.y() + bounds.height(), enabled ? VisualSettings.menuAccentColor : 0xFF505158);
		graphics.drawCenteredString(font, fitText(nonNull(label), bounds.width() - 10),
				bounds.x() + bounds.width() / 2, bounds.y() + (bounds.height() - 8) / 2,
				enabled ? TEXT : MUTED);
	}

	private boolean hit(String id, float mouseX, float mouseY) {
		Bounds bounds = buttons.get(id);
		return bounds != null && bounds.contains(mouseX, mouseY);
	}

	private static int parseColor(String text, int original) {
		String digits = text.startsWith("#") ? text.substring(1) : text;
		if (digits.length() == 6) {
			return (original & 0xFF000000) | Integer.parseUnsignedInt(digits, 16);
		}
		if (digits.length() == 8) {
			return (int) Long.parseLong(digits, 16);
		}
		throw new IllegalArgumentException("Color must contain 6 or 8 hexadecimal digits");
	}

	private @NonNull Component fitText(@NonNull Component component, int maxWidth) {
		int available = Math.max(1, maxWidth);
		if (font.width(component) <= available) {
			return component;
		}
		String text = nonNullText(component.getString());
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end) + "...") > available) {
			end -= Character.charCount(text.codePointBefore(end));
		}
		return Objects.requireNonNull(Component.literal(text.substring(0, end) + "..."));
	}

	private static int clamp(int value, int minimum, int maximum) {
		return Math.max(minimum, Math.min(maximum, value));
	}

	private static @NonNull Component nonNull(@Nullable Component component) {
		return Objects.requireNonNull(component);
	}

	private static @NonNull String nonNullText(@Nullable String text) {
		return Objects.requireNonNull(text);
	}

	private static boolean inside(float x, float y, int left, int top, int boxWidth, int boxHeight) {
		return x >= left && x <= left + boxWidth && y >= top && y <= top + boxHeight;
	}

	private enum Modal {
		EDIT_VALUE,
		RESET_CATEGORY,
		RESET_ALL,
		DISCARD
	}

	private record Layout(int left, int top, int panelWidth, int panelHeight, int navWidth,
			int contentX, int contentWidth, int contentTop, int contentBottom, int actionTop,
			int statusY, boolean compactHeader, boolean compact) {
		private int headerInset() {
			return compactHeader ? 20 : 21;
		}
	}

	private record ActionLayout(Bounds save, Bounds apply, Bounds cancel,
			Bounds resetCategory, Bounds resetAll) {
	}

	private record Bounds(int x, int y, int width, int height) {
		private boolean contains(float mouseX, float mouseY) {
			return inside(mouseX, mouseY, x, y, width, height);
		}
	}

	private record SliderBounds(int x, int y, int width) {
		private boolean contains(float mouseX, float mouseY) {
			return inside(mouseX, mouseY, x - 4, y - 6, width + 8, 15);
		}
	}
}
