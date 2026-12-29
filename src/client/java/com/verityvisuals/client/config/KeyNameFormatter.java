package com.verityvisuals.client.config;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;

import java.util.Locale;
import java.util.Objects;

public final class KeyNameFormatter {
	private KeyNameFormatter() {
	}

	public static @NonNull Component format(InputConstants.@NonNull Key key) {
		String id = Objects.requireNonNull(key.getName());
		if (id.startsWith("key.mouse.")) {
			return Component.literal("MOUSE " + (key.getValue() + 1));
		}

		String name;
		if (id.startsWith("key.keyboard.")) {
			name = id.substring("key.keyboard.".length());
		} else if (id.startsWith("key.scancode.")) {
			name = "SCANCODE " + id.substring("key.scancode.".length()).replace('.', ' ');
		} else {
			name = id.startsWith("key.") ? id.substring("key.".length()) : id;
		}

		name = name.replace("keypad.", "numpad ")
				.replace("kp.", "numpad ")
				.replace("control", "ctrl")
				.replace('.', ' ')
				.replace('_', ' ')
				.strip()
				.toUpperCase(Locale.ROOT);
		return Component.literal(Objects.requireNonNull(name));
	}

	public static @NonNull Component formatKeyCode(int keyCode) {
		return format(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
	}
}
