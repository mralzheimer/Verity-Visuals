package com.verityvisuals.client.gui;

import com.verityvisuals.client.VerityVisualsClient;
import com.verityvisuals.client.config.LocalConfigManager;
import com.verityvisuals.client.config.LocalConfigManager.ConfigurationInfo;
import com.verityvisuals.client.config.VisualSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class ConfigurationDetailsScreen extends Screen {
	private static final int MAX_PANEL_WIDTH = 600;
	private static final int MAX_PANEL_HEIGHT = 440;
	private static final int MARGIN = 12;
	private static final int PANEL = 0xF018191C;
	private static final int TEXT = 0xFFF2F2F2;
	private static final int MUTED = 0xFF92969D;
	private static final int ROW_HEIGHT = 12;

	private final Screen parent;
	private final String configurationName;
	private List<Component> details = List.of();
	private String errorKey;
	private int scrollOffset;

	public ConfigurationDetailsScreen(Screen parent, String configurationName) {
		super(Component.translatable("verityvisuals.config.details.title"));
		this.parent = parent;
		this.configurationName = configurationName;
	}

	@Override
	protected void init() {
		try {
			ConfigurationInfo info = LocalConfigManager.getInfo(configurationName);
			details = buildDetails(info);
			errorKey = null;
		} catch (java.io.IOException exception) {
			details = List.of();
			errorKey = "verityvisuals.config.details.error";
			VerityVisualsClient.LOGGER.error(
					"Could not read details for local configuration '{}'", configurationName, exception);
		}
		scrollOffset = Math.min(scrollOffset, Math.max(0, details.size() - visibleRows()));
	}

	@Override
	public void render(@NonNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		Panel panel = panel();
		graphics.fill(0, 0, width, height, 0x8808090B);
		graphics.fill(panel.x(), panel.y(), panel.x() + panel.width(),
				panel.y() + panel.height(), PANEL);
		graphics.fill(panel.x(), panel.y(), panel.x() + panel.width(), panel.y() + 3,
				VisualSettings.menuAccentColor);
		graphics.drawString(font, fitText(nonNull(Component.translatable("verityvisuals.config.details.title")),
				panel.width() - 32), panel.x() + 16, panel.y() + 12, TEXT, false);

		int listTop = panel.y() + 38;
		int listBottom = panel.y() + panel.height() - 48;
		graphics.fill(panel.x() + 16, listTop, panel.x() + panel.width() - 16,
				listBottom, 0x66202023);
		graphics.enableScissor(panel.x() + 16, listTop, panel.x() + panel.width() - 16, listBottom);
		if (errorKey != null) {
			graphics.drawString(font, fitText(nonNull(Component.translatable(nonNullText(errorKey))),
					panel.width() - 40),
					panel.x() + 24, listTop + 8, 0xFFFF7777, false);
		} else {
			for (int index = scrollOffset; index < Math.min(details.size(), scrollOffset + visibleRows() + 1);
					index++) {
				int y = listTop + (index - scrollOffset) * ROW_HEIGHT;
				graphics.drawString(font, fitText(nonNull(details.get(index)), panel.width() - 48),
						panel.x() + 24, y + 2, index < 7 ? TEXT : MUTED, false);
			}
		}
		graphics.disableScissor();
		if (details.size() > visibleRows()) {
			drawScrollbar(graphics, panel.x() + panel.width() - 10, listTop,
					listBottom - listTop);
		}

		int buttonWidth = Math.min(180, panel.width() - 32);
		int buttonX = panel.x() + (panel.width() - buttonWidth) / 2;
		int buttonY = panel.y() + panel.height() - 34;
		boolean hovered = inside(mouseX, mouseY, buttonX, buttonY, buttonWidth, 22);
		graphics.fill(buttonX, buttonY, buttonX + buttonWidth, buttonY + 22,
				hovered ? 0xFF34363A : 0xFF292A2E);
		graphics.fill(buttonX, buttonY, buttonX + 2, buttonY + 22, VisualSettings.menuAccentColor);
		graphics.drawCenteredString(font, fitText(
				nonNull(Component.translatable("verityvisuals.config.back")), buttonWidth - 12),
				buttonX + buttonWidth / 2, buttonY + 7, TEXT);
		super.render(graphics, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
		Panel panel = panel();
		int buttonWidth = Math.min(180, panel.width() - 32);
		int buttonX = panel.x() + (panel.width() - buttonWidth) / 2;
		int buttonY = panel.y() + panel.height() - 34;
		if (event.button() == 0 && inside((int) event.x(), (int) event.y(),
				buttonX, buttonY, buttonWidth, 22)) {
			Minecraft.getInstance().setScreen(parent);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount,
			double verticalAmount) {
		if (verticalAmount != 0.0) {
			scrollOffset = Math.max(0, Math.min(Math.max(0, details.size() - visibleRows()),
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

	private List<Component> buildDetails(ConfigurationInfo info) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("verityvisuals.config.details.filename", info.fileName()));
		lines.add(Component.translatable("verityvisuals.config.details.created", formatDate(info.createdAt())));
		lines.add(Component.translatable("verityvisuals.config.details.modified", formatDate(info.modifiedAt())));
		lines.add(Component.translatable("verityvisuals.config.details.size", formatSize(info.fileSize())));
		lines.add(Component.translatable("verityvisuals.config.details.format_version", info.formatVersion()));
		lines.add(Component.translatable("verityvisuals.config.details.mod_version", info.modVersion()));
		lines.add(Component.translatable("verityvisuals.config.details.setting_count", info.settingCount()));
		lines.add(Component.translatable("verityvisuals.config.details.enabled", info.enabledModules().size()));
		for (String enabledModule : info.enabledModules()) {
			lines.add(Component.literal("  - ")
					.append(nonNull(Component.translatable(nonNullText(enabledModule)))));
		}
		lines.add(Component.translatable("verityvisuals.config.details.disabled", info.disabledModules().size()));
		for (String disabledModule : info.disabledModules()) {
			lines.add(Component.literal("  - ")
					.append(nonNull(Component.translatable(nonNullText(disabledModule)))));
		}
		return List.copyOf(lines);
	}

	private String formatDate(String value) {
		if (value == null || value.isBlank()) {
			return nonNull(Component.translatable("verityvisuals.config.details.unknown")).getString();
		}
		try {
			return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
					.withLocale(Locale.getDefault())
					.withZone(ZoneId.systemDefault())
					.format(Instant.parse(value));
		} catch (DateTimeParseException exception) {
			return value;
		}
	}

	private String formatSize(long bytes) {
		return bytes < 1024 ? bytes + " B"
				: String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
	}

	private Panel panel() {
		int panelWidth = Math.max(1, Math.min(MAX_PANEL_WIDTH, width - MARGIN * 2));
		int panelHeight = Math.max(1, Math.min(MAX_PANEL_HEIGHT, height - MARGIN * 2));
		return new Panel(Math.max(0, (width - panelWidth) / 2),
				Math.max(0, (height - panelHeight) / 2), panelWidth, panelHeight);
	}

	private int visibleRows() {
		Panel panel = panel();
		return Math.max(1, (panel.height() - 86) / ROW_HEIGHT);
	}

	private void drawScrollbar(GuiGraphics graphics, int x, int y, int height) {
		graphics.fill(x, y, x + 3, y + height, 0xFF34363A);
		int thumbHeight = Math.max(12, height * visibleRows() / Math.max(1, details.size()));
		int travel = Math.max(0, height - thumbHeight);
		int maxOffset = Math.max(1, details.size() - visibleRows());
		int thumbY = y + travel * scrollOffset / maxOffset;
		graphics.fill(x, thumbY, x + 3, thumbY + thumbHeight, VisualSettings.menuAccentColor);
	}

	private @NonNull Component fitText(@NonNull Component component, int maxWidth) {
		int available = Math.max(1, maxWidth);
		if (font.width(component) <= available) {
			return component;
		}
		String text = component.getString();
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end) + "...") > available) {
			end -= Character.charCount(text.codePointBefore(end));
		}
		return nonNull(Component.literal(text.substring(0, end) + "..."));
	}

	private static @NonNull Component nonNull(@org.jspecify.annotations.Nullable Component component) {
		return Objects.requireNonNull(component);
	}

	private static @NonNull String nonNullText(@org.jspecify.annotations.Nullable String text) {
		return Objects.requireNonNull(text);
	}

	private static boolean inside(int x, int y, int left, int top, int boxWidth, int boxHeight) {
		return x >= left && x <= left + boxWidth && y >= top && y <= top + boxHeight;
	}

	private record Panel(int x, int y, int width, int height) {
	}
}
