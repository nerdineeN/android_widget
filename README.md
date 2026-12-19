# android_widget

High fantasy art for Melissa's Android home screen, plus **Moonlit Dragon**, a live wallpaper app.

## Moonlit Dragon live wallpaper

A little dragon flies around a moonlit castle (`images/moonlit-castle-wisteria.png`).

- **The dragon** beats its wings, ripples its tail, banks into turns and trails gold sparkles. Tap an empty spot on your home screen and it flies there.
- **The moon** shows tonight's real phase, worked out on the phone (no internet needed). The castle spires stay in front of it.
- **The sky follows your weather**: clouds drift past behind the castle, and there is rain with ripples on the river, snow, fog, or lightning in a storm. By day the sky turns soft lavender, and sunrise and sunset glow warm.
- **Little touches**: castle windows and lanterns flicker, the waterfalls run, the river glints in the moonlight, and fireflies come out on clear nights.
- **Location**: weather is for your phone's location if you allow it, otherwise Las Vegas. Weather comes from [Open-Meteo](https://open-meteo.com) (free, no account).
- **Battery**: it only draws while you can see it (30 frames a second, 15 in battery saver) and checks the weather at most every 30 minutes.

### Install it on your phone

1. On your phone, open this link: **https://github.com/nerdineeN/android_widget/releases/download/dragon-latest/MoonlitDragon.apk**
2. When the download finishes, tap it. If the phone asks, allow your browser to **install unknown apps** (Samsung: Settings › Apps › your browser › Install unknown apps), then go back and tap Install.
3. Open **Moonlit Dragon** from your apps. Tap **Use my location for weather** and allow it, then tap **Set as my wallpaper**, then **Set wallpaper** (choose Home screen, or Home and lock screens).

To update later, do the same steps again. The new version installs over the old one.

The app screen also has **Preview the looks** buttons, so you can see rain, snow, a storm, daytime and sunset without waiting for the weather. Set both back to **Live** afterwards.

### How it is built

Kotlin, no extra libraries. `app/src/main/java/com/nerdineen/moonlitdragon/`:

| File | What it does |
| --- | --- |
| `DragonWallpaperService.kt` | The wallpaper itself: draw loop, pausing when hidden, taps |
| `Scene.kt` | Draws the painting, moon shadow, sky, clouds, weather and ambient effects |
| `Dragon.kt` | The dragon's flight path and the mesh that bends its wings and tail |
| `MoonPhase.kt` | Moon phase from the date |
| `Weather.kt`, `Env.kt` | Location, Open-Meteo weather, time of day |
| `SettingsActivity.kt` | The app screen |

`app/src/main/assets/` holds the painting plus masks made from it: `sky_mask.png` (where the sky is, so clouds pass behind the castle), `moon_mask.png` (the moon without the spires in front) and `lights.png` (windows and lanterns that flicker).

GitHub Actions (`.github/workflows/build-apk.yml`) builds the app on every push and puts the newest APK at the download link above. `app/debug.keystore` is a throwaway, non-secret signing key kept so updates install over earlier versions.

## Images

| File | Planned use |
| --- | --- |
| `images/time-castle-waterfall.png` | Time widget |
| `images/weather-castle-mock.png` | Weather widget (layout reference and castle scene) |
| `images/dragon-castle-wide.png` | Art widget, wide |
| `images/spellbook-magic-circle.png` | Art widget |
| `images/dragons-moon-ring.png` | Art widget |
| `images/castle-clock.png` | Art widget |
| `images/castle-dragons.png` | Art widget (PNG copy of the GIF, since widgets take PNG or JPEG) |
| `images/moon-maiden-stag.jpg` | Extra art |
| `images/moon-maiden-castle.png` | Extra art |
| `images/castle-waterfall-blossoms.png` | Art (moonlit castle, waterfall, blossoms) |
| `images/two-dragons-moon.png` | Art (two dragons by the moon) |
| `images/celestial-clock.png` | Art (celestial clock), good for a time widget |
| `images/armillary-sphere.png` | Art (armillary sphere) |
| `images/dragon-cliff-moon.png` | Art (dragon on a cliff) |
| `images/spellbook-moon-phases.png` | Art (spellbook with moon phases), good for a moon widget |
| `images/knight-castle-cliff.png` | Art (knight overlooking a castle) |
| `images/dragon-sprite-right.png` | Dragon cut out of dragon-castle-wide (transparent), facing right, for the moving dragon widget |
| `images/dragon-sprite-left.png` | Same dragon, facing left |
| `images/moonlit-castle-wisteria.png` | Background of the Moonlit Dragon live wallpaper |
