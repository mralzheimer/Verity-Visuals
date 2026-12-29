package com.verityvisuals.client.gui;

import com.verityvisuals.client.VerityVisualsClient;
import com.verityvisuals.client.config.LocalConfigManager;
import com.verityvisuals.client.config.VisualSettings;
import com.verityvisuals.client.config.ConfigurationDraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

public final class ConfigManagerScreen extends Screen {
	private static final int MAX_PANEL_WIDTH = 540;
	private static final int MAX_PANEL_HEIGHT = 360;
	private static final int PANEL_MARGIN = 12;
	private static final int LIST_TOP = 88;
	private static final int COMPACT_LIST_TOP = 62;
	private static final int ROW_HEIGHT = 24;
	private static final int ROW_CONTENT_HEIGHT = 22;
	private static final int PANEL = 0xF018191C;
	private static final int TEXT = 0xFFF2F2F2;
	private static final int MUTED = 0xFF92969D;

	private final Screen parent;
	private List<String> configurations = List.of();
	private EditBox nameInput;
	private String selectedConfiguration;
	private String statusKey = "verityvisuals.config.status.ready";
	private @Nullable Component statusMessage;
	private int scrollOffset;
	private boolean confirmDelete;

	public ConfigManagerScreen(Screen parent) {
		super(Component.translatable("verityvisuals.config.title"));
		this.parent = parent;
	}

	private void setStatus(String key, Object... arguments) {
		statusKey = Objects.requireNonNull(key);
		statusMessage = arguments.length == 0
				? null : Component.translatable(Objects.requireNonNull(statusKey), arguments);
	}

	private Component statusComponent() {
		return Objects.requireNonNullElseGet(statusMessage,
				() -> Component.translatable(Objects.requireNonNull(statusKey)));
	}

	@Override
	protected void init() {
		Layout layout = getLayout();
		String previousName = nameInput == null ? "" : nameInput.getValue();
		int createWidth = createButtonWidth(layout);
		int inputWidth = Math.max(1, layout.panelWidth() - 32 - createWidth - 8);
		nameInput = new EditBox(font, layout.left() + 16, layout.top() + layout.inputY(),
				inputWidth, layout.compactHeader() ? 22 : 24,
				Component.translatable("verityvisuals.config.name"));
		nameInput.setMaxLength(64);
		nameInput.setValue(previousName);
		addRenderableWidget(nameInput);
		refreshConfigurations();
	}

	@Override
	public void render(@NonNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		Layout layout = getLayout();
		ActionLayout actions = getActionLayout(layout);
		int left = layout.left();
		int top = layout.top();
		graphics.fill(0, 0, width, height, 0x8808090B);
		graphics.fill(left, top, left + layout.panelWidth(), top + layout.panelHeight(), PANEL);
		graphics.fill(left, top, left + layout.panelWidth(), top + 3, VisualSettings.menuAccentColor);
		graphics.drawString(font, fitText(Component.translatable("verityvisuals.config.title"),
						layout.panelWidth() - 32),
				left + 16, top + (layout.compactHeader() ? 8 : 12), TEXT, false);
		if (layout.compactHeader()) {
			graphics.drawString(font, fitText(Objects.requireNonNull(
							statusComponent()),
							layout.panelWidth() - 32),
					left + 16, top + 25,
					statusKey.endsWith("_error") ? 0xFFFF7777 : MUTED, false);
		} else {
			graphics.drawString(font, fitText(Component.translatable("verityvisuals.config.description"),
							layout.panelWidth() - 32),
					left + 16, top + 31, MUTED, false);
		}
		int createWidth = createButtonWidth(layout);
		drawButton(graphics, left + layout.panelWidth() - 16 - createWidth, top + layout.inputY(),
				createWidth, 24, Component.translatable("verityvisuals.config.create"),
				mouseX, mouseY, true);

		int listHeight = layout.listBottom() - layout.listTop();
		int visibleRows = visibleRows(listHeight);
		int maxScroll = Math.max(0, configurations.size() - visibleRows);
		scrollOffset = Math.min(scrollOffset, maxScroll);
		int listWidth = layout.panelWidth() - 32;
		graphics.fill(left + 16, top + layout.listTop(),
				left + 16 + listWidth, top + layout.listTop() + Math.max(0, listHeight), 0x66202023);
		if (listHeight > 0) {
			graphics.enableScissor(left + 16, top + layout.listTop(),
					left + 16 + listWidth, top + layout.listBottom());
			for (int index = scrollOffset;
					index < Math.min(configurations.size(), scrollOffset + visibleRows + 1);
					index++) {
				int rowTop = top + layout.listTop() + (index - scrollOffset) * ROW_HEIGHT;
				String name = configurations.get(index);
				boolean selected = name.equals(selectedConfiguration);
				graphics.fill(left + 16, rowTop, left + 16 + listWidth,
						rowTop + ROW_CONTENT_HEIGHT, selected ? 0xFF303136 : 0x77202023);
				graphics.fill(left + 16, rowTop, left + 18, rowTop + ROW_CONTENT_HEIGHT,
						selected ? VisualSettings.menuAccentColor : 0xFF34363A);
				graphics.drawString(font,
						fitText(Component.literal(name), listWidth - 24),
						left + 26, rowTop + 7, selected ? TEXT : MUTED, false);
			}
			graphics.disableScissor();
		}
		if (configurations.size() > visibleRows && listHeight > 0) {
			drawScrollbar(graphics, left + layout.panelWidth() - 12, top + layout.listTop(),
					listHeight, visibleRows, configurations.size(), maxScroll);
		}

		drawButton(graphics, actions.loadX(), actions.firstRowY(), actions.buttonWidth(),
				actions.buttonHeight(), Component.translatable("verityvisuals.config.load"),
				mouseX, mouseY, selectedConfiguration != null);
		drawButton(graphics, actions.saveX(), actions.firstRowY(), actions.buttonWidth(),
				actions.buttonHeight(), Component.translatable("verityvisuals.config.save"),
				mouseX, mouseY, selectedConfiguration != null);
		drawButton(graphics, actions.infoX(), actions.firstRowY(), actions.buttonWidth(),
				actions.buttonHeight(), Component.translatable("verityvisuals.config.info"),
				mouseX, mouseY, selectedConfiguration != null);
		drawButton(graphics, actions.editX(), actions.secondRowY(), actions.buttonWidth(),
				actions.buttonHeight(), Component.translatable("verityvisuals.config.edit"),
				mouseX, mouseY, selectedConfiguration != null);
		drawButton(graphics, actions.deleteX(), actions.secondRowY(), actions.buttonWidth(),
				actions.buttonHeight(), Component.translatable(confirmDelete
						? "verityvisuals.config.confirm_delete" : "verityvisuals.config.delete"),
				mouseX, mouseY, selectedConfiguration != null);
		drawButton(graphics, actions.backX(), actions.secondRowY(), actions.buttonWidth(),
				actions.buttonHeight(), Component.translatable("verityvisuals.config.back"),
				mouseX, mouseY, true);

		if (!layout.compactHeader()) {
			graphics.drawString(font, fitText(Objects.requireNonNull(
					statusComponent()), layout.panelWidth() - 32),
					left + 16, top + layout.statusY(),
					statusKey.endsWith("_error") ? 0xFFFF7777 : MUTED, false);
		}
		super.render(graphics, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != 0) {
			return super.mouseClicked(event, doubleClick);
		}
		Layout layout = getLayout();
		ActionLayout actions = getActionLayout(layout);
		int left = layout.left();
		int top = layout.top();
		float mouseX = (float) event.x();
		float mouseY = (float) event.y();

		if (layout.listBottom() > layout.listTop()
				&& inside(mouseX, mouseY, left + 16, top + layout.listTop(),
						layout.panelWidth() - 32, layout.listBottom() - layout.listTop())) {
			int relativeY = (int) mouseY - top - layout.listTop();
			int row = relativeY / ROW_HEIGHT;
			int index = scrollOffset + row;
			if (relativeY % ROW_HEIGHT < ROW_CONTENT_HEIGHT && index < configurations.size()) {
				selectedConfiguration = configurations.get(index);
				confirmDelete = false;
				setStatus("verityvisuals.config.status.ready");
				return true;
			}
			return true;
		} else if (inside(mouseX, mouseY,
				left + layout.panelWidth() - 16 - createButtonWidth(layout),
				top + layout.inputY(),
				createButtonWidth(layout), 24)) {
			createConfiguration();
			return true;
		} else if (inside(mouseX, mouseY, actions.loadX(), actions.firstRowY(),
				actions.buttonWidth(), actions.buttonHeight())) {
			loadSelected();
			return true;
		} else if (inside(mouseX, mouseY, actions.saveX(), actions.firstRowY(),
				actions.buttonWidth(), actions.buttonHeight())) {
			saveSelected();
			return true;
		} else if (inside(mouseX, mouseY, actions.infoX(), actions.firstRowY(),
				actions.buttonWidth(), actions.buttonHeight())) {
			showDetails();
			return true;
		} else if (inside(mouseX, mouseY, actions.editX(), actions.secondRowY(),
				actions.buttonWidth(), actions.buttonHeight())) {
			editSelected();
			return true;
		} else if (inside(mouseX, mouseY, actions.deleteX(), actions.secondRowY(),
				actions.buttonWidth(), actions.buttonHeight())) {
			deleteSelected();
			return true;
		} else if (inside(mouseX, mouseY, actions.backX(), actions.secondRowY(),
				actions.buttonWidth(), actions.buttonHeight())) {
			onClose();
			return true;
		}
		confirmDelete = false;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		Layout layout = getLayout();
		int listHeight = layout.listBottom() - layout.listTop();
		if (listHeight > 0 && verticalAmount != 0.0 && inside((float) mouseX, (float) mouseY,
				layout.left() + 16, layout.top() + layout.listTop(),
				layout.panelWidth() - 32, Math.max(0, listHeight))) {
			int visibleRows = visibleRows(listHeight);
			int maxScroll = Math.max(0, configurations.size() - visibleRows);
			scrollOffset = Math.max(0, Math.min(maxScroll,
					scrollOffset - (int) Math.signum(verticalAmount)));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void createConfiguration() {
		try {
			LocalConfigManager.create(nameInput.getValue());
			selectedConfiguration = nameInput.getValue().strip();
			confirmDelete = false;
			if (refreshConfigurations()) {
				setStatus("verityvisuals.config.status.created");
			}
		} catch (IOException exception) {
			reportFailure("create", exception);
			setStatus("verityvisuals.config.status.create_error");
		}
	}

	private void saveSelected() {
		if (selectedConfiguration == null) {
			return;
		}
		try {
			LocalConfigManager.save(selectedConfiguration);
			setStatus("verityvisuals.config.status.saved");
		} catch (IOException exception) {
			reportFailure("save", exception);
			setStatus("verityvisuals.config.status.save_error");
		}
	}

	private void loadSelected() {
		if (selectedConfiguration == null) {
			return;
		}
		try {
			LocalConfigManager.load(selectedConfiguration);
			setStatus("verityvisuals.config.status.loaded");
		} catch (IOException exception) {
			reportFailure("load", exception);
			setStatus("verityvisuals.config.status.load_error");
		}
	}

	private void showDetails() {
		if (selectedConfiguration == null) {
			return;
		}
		Minecraft.getInstance().setScreen(new ConfigurationDetailsScreen(this, selectedConfiguration));
	}

	private void editSelected() {
		if (selectedConfiguration == null) {
			return;
		}
		try {
			Minecraft.getInstance().setScreen(new ProfessionalConfigEditorScreen(this,
					ConfigurationDraft.load(selectedConfiguration)));
		} catch (IOException exception) {
			reportFailure("open editor for", exception);
			setStatus("verityvisuals.config.status.load_error");
		}
	}

	private void deleteSelected() {
		if (selectedConfiguration == null) {
			return;
		}
		if (!confirmDelete) {
			confirmDelete = true;
			setStatus("verityvisuals.config.status.delete_confirm");
			return;
		}
		try {
			LocalConfigManager.delete(selectedConfiguration);
			selectedConfiguration = null;
			confirmDelete = false;
			if (refreshConfigurations()) {
				setStatus("verityvisuals.config.status.deleted");
			}
		} catch (IOException exception) {
			reportFailure("delete", exception);
			setStatus("verityvisuals.config.status.delete_error");
		}
	}

	private boolean refreshConfigurations() {
		try {
			configurations = LocalConfigManager.list();
			scrollOffset = Math.min(scrollOffset,
					Math.max(0, configurations.size()
							- visibleRows(getLayout().listBottom() - getLayout().listTop())));
			if (!configurations.contains(selectedConfiguration)) {
				selectedConfiguration = null;
			}
			return true;
		} catch (IOException exception) {
			configurations = List.of();
			selectedConfiguration = null;
			setStatus("verityvisuals.config.status.list_error");
			VerityVisualsClient.LOGGER.error("Could not list local Verity Visuals configurations", exception);
			return false;
		}
	}

	private void reportFailure(String operation, IOException exception) {
		String target = operation.equals("create") ? nameInput.getValue() : selectedConfiguration;
		VerityVisualsClient.LOGGER.error(
				"Could not {} local Verity Visuals configuration '{}'", operation,
				target, exception);
	}

	private void drawButton(GuiGraphics graphics, int x, int y, int buttonWidth, int buttonHeight,
			Component label, int mouseX, int mouseY, boolean enabled) {
		boolean hovered = enabled && inside(mouseX, mouseY, x, y, buttonWidth, buttonHeight);
		int color = !enabled ? 0xFF202124 : hovered ? 0xFF34363A : 0xFF292A2E;
		graphics.fill(x, y, x + buttonWidth, y + buttonHeight, color);
		graphics.fill(x, y, x + 2, y + buttonHeight,
				enabled ? VisualSettings.menuAccentColor : 0xFF505158);
		graphics.drawCenteredString(font, fitText(Objects.requireNonNull(label), buttonWidth - 12),
				x + buttonWidth / 2, y + (buttonHeight - 8) / 2,
				enabled ? TEXT : MUTED);
	}

	private void drawScrollbar(GuiGraphics graphics, int x, int y, int height,
			int visibleRows, int totalRows, int maxScroll) {
		graphics.fill(x, y, x + 3, y + height, 0xFF34363A);
		int thumbHeight = Math.max(12, height * visibleRows / totalRows);
		int thumbTravel = Math.max(0, height - thumbHeight);
		int thumbY = y + (maxScroll == 0 ? 0 : thumbTravel * scrollOffset / maxScroll);
		graphics.fill(x, thumbY, x + 3, thumbY + thumbHeight, VisualSettings.menuAccentColor);
	}

	private int createButtonWidth(Layout layout) {
		int availableWidth = Math.max(1, layout.panelWidth() - 32);
		int preferredWidth = Math.min(204, Math.max(96, layout.panelWidth() * 38 / 100));
		return Math.min(preferredWidth, Math.max(1, availableWidth - 9));
	}

	private int visibleRows(int listHeight) {
		return listHeight <= 0 ? 0 : Math.max(1, listHeight / ROW_HEIGHT);
	}

	private Layout getLayout() {
		int panelWidth = Math.max(1, Math.min(MAX_PANEL_WIDTH, width - PANEL_MARGIN * 2));
		int panelHeight = Math.max(1, Math.min(MAX_PANEL_HEIGHT, height - PANEL_MARGIN * 2));
		int left = Math.max(0, (width - panelWidth) / 2);
		int top = Math.max(0, (height - panelHeight) / 2);
		boolean compactHeader = panelHeight < 220;
		int actionsTop = panelHeight - 64;
		int statusY = actionsTop - 14;
		int listTop = compactHeader ? COMPACT_LIST_TOP : LIST_TOP;
		int listBottom = compactHeader ? statusY - 8
				: statusY - 10;
		return new Layout(left, top, panelWidth, panelHeight, compactHeader,
				compactHeader ? 38 : 54, actionsTop, statusY, listTop, Math.max(listTop, listBottom));
	}

	private ActionLayout getActionLayout(Layout layout) {
		int innerWidth = Math.max(1, layout.panelWidth() - 32);
		int buttonWidth = Math.max(1, (innerWidth - 16) / 3);
		int gap = 8;
		int firstX = layout.left() + 16;
		int secondX = firstX + buttonWidth + gap;
		int thirdX = secondX + buttonWidth + gap;
		int firstRowY = layout.top() + layout.actionsTop();
		int secondRowY = firstRowY + 22;
		return new ActionLayout(firstX, secondX, thirdX, firstX, secondX, thirdX,
				firstRowY, secondRowY, buttonWidth, 20);
	}

	private @NonNull Component fitText(@NonNull Component component, int maxWidth) {
		if (font.width(component) <= maxWidth) {
			return component;
		}
		String text = component.getString();
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end) + "...") > maxWidth) {
			end -= Character.charCount(text.codePointBefore(end));
		}
		return Objects.requireNonNull(Component.literal(text.substring(0, end) + "..."));
	}

	private static boolean inside(float x, float y, int left, int top, int buttonWidth, int buttonHeight) {
		return x >= left && x <= left + buttonWidth && y >= top && y <= top + buttonHeight;
	}

	private record Layout(int left, int top, int panelWidth, int panelHeight, boolean compactHeader,
			int inputY, int actionsTop, int statusY, int listTop, int listBottom) {
	}

	private record ActionLayout(int loadX, int saveX, int infoX, int editX, int deleteX, int backX,
			int firstRowY, int secondRowY,
			int buttonWidth, int buttonHeight) {
	}
}
