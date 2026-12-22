# Minevanced Resource Pack

Optional resource pack for **Minevanced 0.5.0+** on Minecraft/Folia 26.3 (resource pack format 97.1).

It provides:

- a violet/rose recolored chest container background (`assets/minecraft/textures/gui/container/generic_54.png`);
- custom Material 3 Expressive style 64×64 icons for the `/minevanced gui` chest menu, applied via custom `item_model` components (`minevanced:gui_*`);
- a pack icon (`pack.png`).

The pack is optional: players who decline the prompt keep the vanilla fallback items and vanilla chest look. If they accept (or run `/minevanced pack`), the styled icons are shown automatically and an open Minevanced GUI refreshes instantly.

## Sources

- `art/svg/*.svg` — editable vector sources for all menu icons and the pack icon.
- `src/main/resources/assets/minevanced/textures/gui/*.png` — rasterized 64×64 icons used by the pack.
- `src/main/resources/assets/minevanced/models/gui/*.json` — item models (`minecraft:item/generated`).
- `src/main/resources/assets/minevanced/items/gui_*.json` — item model definitions selected by the plugin.
- `src/main/resources/assets/minecraft/textures/gui/container/generic_54.png` — themed chest/container background.
- `src/main/resources/pack.mcmeta` — pack metadata for resource format 97.x.

To regenerate a PNG from an SVG source:

```bash
rsvg-convert resourcepack/art/svg/general.svg \
  -o resourcepack/src/main/resources/assets/minevanced/textures/gui/general.png
```

When adding a new icon, also add the corresponding JSON files under `assets/minevanced/models/gui/` and `assets/minevanced/items/`, and use `gui_<name>` in `MinevancedGui`.

The plugin build zips this directory into `plugin/build/resourcepack/Minevanced-ResourcePack-<version>.zip` and embeds its SHA-1 as `resourcepack.sha1` inside the plugin jar. The release workflow uploads the same zip and `.sha1` to GitHub Releases; the plugin's default `resource-pack.url` points to that asset.
