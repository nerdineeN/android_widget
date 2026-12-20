# android_widget

High fantasy art for Melissa's Android home screen, plus **Moonlit Dragon**, a live wallpaper app.

## Moonlit Dragon live wallpaper

A little dragon flies around the moonlit castle (`images/moonlit-castle-wisteria.png`). The same painting also comes in morning, midday and sunset light (`images/moonlit-castle-morning.png`, `-midday`, `-sunset`), made from the original with a new sky and new light on the land.

- **The dragon** beats its wings, ripples its tail, banks into turns and trails gold sparkles. Tap an empty spot on your home screen and it flies there.
- **The moon** shows tonight's real phase, worked out on the phone (no internet needed). The castle spires stay in front of it.
- **The sky follows your weather**: clouds drift past behind the castle, and there is rain with ripples on the river, snow, fog, or lightning in a storm. Wind speeds up the clouds, slants the rain, and blows wisteria petals and leaves across the screen.
- **Day turns into night**: the four versions follow your real sunrise and sunset, each slowly fading into the next: night, soft morning (from dawn), bright midday (about 3 hours after sunrise), sunset (about 2 hours before sunset), then night again (about an hour after). Because they share one layout, the fades are seamless. The sun rises on the left, arcs over the castle and sets behind it, with pink dawns and rosy dusks. The moon rises and sets on its own real schedule (about 50 minutes later each day), so some nights it is up all night and some days it hangs pale in the daytime sky.
- **Little touches**: castle windows and lanterns flicker, the waterfalls run, the river glints in the moonlight, and fireflies come out on clear nights.
- **Location**: weather is for your phone's location if you allow it, otherwise Las Vegas. Weather comes from [Open-Meteo](https://open-meteo.com) (free, no account).
- **Battery**: it only draws while you can see it (30 frames a second, 15 in battery saver) and checks the weather at most every 30 minutes.

### Install it on your phone

1. On your phone, open this link: **https://github.com/nerdineeN/android_widget/releases/download/dragon-latest/MoonlitDragon.apk**
2. When the download finishes, tap it. If the phone asks, allow your browser to **install unknown apps** (Samsung: Settings › Apps › your browser › Install unknown apps), then go back and tap Install.
3. Open **Moonlit Dragon** from your apps. Tap **Use my location for weather** and allow it, then tap **Set as my wallpaper**, then **Set wallpaper** (choose Home screen, or Home and lock screens).

To update later, do the same steps again. The new version installs over the old one.

### Test the weather and time of day

Open the Moonlit Dragon app and use the **Preview the looks** buttons. Each tap moves to the next choice, then go to your home screen to see it.

- **Weather**: Live, Clear, Partly cloudy, Cloudy, Foggy, Drizzle, Rain, Snow, Thunderstorm
- **Wind**: Live, Calm, Breezy, Very windy
- **Time of day**: Live, Day, Sunrise, Sunset, Night, Fast day (a whole day in 2 minutes)

You can mix them, for example Snow with Very windy at Sunset. Set all three back to **Live** afterwards so the wallpaper follows the real sky.

### How it is built

Kotlin, no extra libraries. `app/src/main/java/com/nerdineen/moonlitdragon/`:

| File | What it does |
| --- | --- |
| `DragonWallpaperService.kt` | The wallpaper itself: draw loop, pausing when hidden, taps |
| `Scene.kt` | Draws the paintings, moon shadow, sky, clouds, weather and ambient effects |
| `Keyframes.kt` | The four versions and where things are in the painting |
| `Dragon.kt` | The dragon's flight path and the mesh that bends its wings and tail |
| `MoonPhase.kt` | Moon phase from the date |
| `Weather.kt`, `Env.kt` | Location, Open-Meteo weather, time of day |
| `SettingsActivity.kt` | The app screen |

`app/src/main/assets/` holds the four versions (`kf_*.jpg`) plus masks made from the original: `sky.png` (where the sky is, so clouds pass behind the castle), `moon_sprite.png` (the painted moon, lifted out so it can travel across the sky) and `lights.png` (windows and lanterns that flicker). `Keyframes.kt` lists where the waterfalls, lanterns and water are.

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
| `images/moonlit-castle-wisteria.png` | The live wallpaper's painting (night) |
| `images/moonlit-castle-morning.png`, `-midday`, `-sunset` | The same painting relit for the live wallpaper's day |
| `images/castle-valley-morning.png`, `-midday`, `-sunset`, `-night` | A matching four-painting set (with a cabin); its skies were used for the relit versions |
