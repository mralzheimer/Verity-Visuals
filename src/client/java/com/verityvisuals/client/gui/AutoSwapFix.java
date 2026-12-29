package com.verityvisuals.client.gui;

import com.verityvisuals.client.config.VisualSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.lwjgl.glfw.GLFW;

public final class AutoSwapFix extends Screen {
	private static final int IMAGE_WIDTH = 768;
	private static final int IMAGE_HEIGHT = 1024;
	private static final int MARGIN = 16;
	private static final int IMAGE_INFO_GAP = 10;
	private static final int INFO_LINE_GAP = 2;
	private static final int BUTTON_GAP = 12;
	private static final int BUTTON_WIDTH = 120;
	private static final int BUTTON_HEIGHT = 26;
	private static final int BACKGROUND = 0xFF08090B;
	private static final int TEXT = 0xFFF2F2F2;
	private static final int MUTED = 0xFFB4B7BD;

	private final Screen previousScreen;

	public AutoSwapFix(@NonNull Screen previousScreen) {
		super(Component.literal("Фото: Миля"));
		this.previousScreen = previousScreen;
	}

	@Override
	public void render(@NonNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		graphics.fill(0, 0, width, height, BACKGROUND);
		ViewLayout layout = viewLayout();
		VerityVisualsScreen.drawCatPhoto(graphics, layout.imageX(), layout.imageY(),
				layout.imageWidth(), layout.imageHeight());
		graphics.drawCenteredString(font, Component.literal("Фото: Миля"), width / 2,
				layout.infoY(), TEXT);
		graphics.drawCenteredString(font, Component.literal("Автор: gdalzheimer"), width / 2,
				layout.infoY() + font.lineHeight + INFO_LINE_GAP, MUTED);

		boolean hovered = contains(mouseX, mouseY, layout.buttonX(), layout.buttonY(),
				layout.buttonWidth(), BUTTON_HEIGHT);
		graphics.fill(layout.buttonX(), layout.buttonY(),
				layout.buttonX() + layout.buttonWidth(), layout.buttonY() + BUTTON_HEIGHT,
				hovered ? 0xFF303136 : 0xFF202124);
		graphics.fill(layout.buttonX(), layout.buttonY(),
				layout.buttonX() + layout.buttonWidth(), layout.buttonY() + 2,
				VisualSettings.menuAccentColor);
		graphics.drawCenteredString(font, Component.literal("Закрыть"),
				width / 2, layout.buttonY() + (BUTTON_HEIGHT - font.lineHeight) / 2, TEXT);
		super.render(graphics, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			ViewLayout layout = viewLayout();
			if (contains(event.x(), event.y(), layout.buttonX(), layout.buttonY(),
					layout.buttonWidth(), BUTTON_HEIGHT)) {
				closeViewer();
			}
		}
		return true;
	}

	@Override
	public boolean keyPressed(@NonNull KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
			closeViewer();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		closeViewer();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void closeViewer() {
		Minecraft.getInstance().setScreen(previousScreen);
	}

	private ViewLayout viewLayout() {
		int infoHeight = 2 * font.lineHeight + INFO_LINE_GAP;
		int layoutBelowImage = IMAGE_INFO_GAP + infoHeight + BUTTON_GAP + BUTTON_HEIGHT;
		float maxImageWidth = Math.max(1, width - MARGIN * 2);
		float maxImageHeight = Math.max(1, height - MARGIN * 2 - layoutBelowImage);
		float scale = Math.min(maxImageWidth / IMAGE_WIDTH, maxImageHeight / IMAGE_HEIGHT);
		int imageWidth = Math.max(1, Math.round(IMAGE_WIDTH * scale));
		int imageHeight = Math.max(1, Math.round(IMAGE_HEIGHT * scale));
		int totalHeight = imageHeight + layoutBelowImage;
		int imageY = Math.max(0, (height - totalHeight) / 2);
		int buttonWidth = Math.min(BUTTON_WIDTH, Math.max(1, width - MARGIN * 2));
		int buttonX = (width - buttonWidth) / 2;
		int infoY = imageY + imageHeight + IMAGE_INFO_GAP;
		int buttonY = infoY + infoHeight + BUTTON_GAP;
		return new ViewLayout((width - imageWidth) / 2, imageY, imageWidth, imageHeight,
				infoY, buttonX, buttonY, buttonWidth);
	}

	private static boolean contains(double x, double y, int left, int top, int boxWidth, int boxHeight) {
		return x >= left && x <= left + boxWidth && y >= top && y <= top + boxHeight;
	}

	private record ViewLayout(int imageX, int imageY, int imageWidth, int imageHeight,
							  int infoY, int buttonX, int buttonY, int buttonWidth) {
	}
}
