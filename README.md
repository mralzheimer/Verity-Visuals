# Verity Visuals

Verity Visuals is a client-side visual customization mod for **Minecraft 1.21.11**
using **Fabric**. The first stable release is **1.0.0**.

## Features

- Configurable block outline with independent thickness and color.
- Configurable China Hat cosmetic for third-person view.
- Independent, repositionable HUD modules:
  - Inventory HUD
  - Coordinates
  - FPS and server latency
  - Keystrokes
  - Clicks per second
  - Target information
  - Direction
- Shared HUD scale and shared HUD color options with individual module overrides.
- Inventory HUD controls for armor, hotbar, effects, health and food, and selected item.
- Dedicated HUD position editor.
- Configurable hit and mob-death visual effects.
- Waypoints with optional through-walls markers.
- Auto Swap for selecting an exact item ID from the hotbar.
- Local configuration manager for creating, saving, loading, editing, and deleting profiles.
- Professional configuration editor with categories, search, numeric controls, colors,
  toggles, choices, text values, and key bindings. Changes can be saved to a profile or
  applied to the game separately.
- Independent cursor glow and menu accent color settings.
- Menu scale, transparency, animation, and glow controls.
- English, Russian, Belarusian, Ukrainian, and Spanish localizations.

Settings are saved locally in `config/verityvisuals.json`. Configuration profiles are
stored in `config/verityvisuals/configs`.

## Requirements

- Minecraft 1.21.11
- Java 21 or newer
- Fabric Loader 0.20.1 or newer
- Fabric API for Minecraft 1.21.11

No shader packs or third-party audio assets are required.

## Installation

1. Install Fabric Loader for Minecraft 1.21.11.
2. Add Fabric API to the Minecraft mods directory.
3. Build or obtain `verityvisuals-1.0.0.jar`.
4. Place the jar in the Minecraft mods directory.
5. Launch Minecraft 1.21.11 with the Fabric profile.

## Controls

- **Right Shift**: open or close the Verity Visuals menu.
- **Escape**: close the menu or cancel the current input state.

The menu provides separate tabs for HUD, Visuals, Effects, Waypoints, Auto Swap,
and Settings.

## Building

On Windows:

```bat
.\gradlew.bat build
```

The remapped mod jars are generated in `build/libs`.

## License

Verity Visuals is licensed under the MIT License. See [LICENSE](LICENSE).
