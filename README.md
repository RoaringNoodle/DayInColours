# Day in Colours

Ride. Stop. Ride again. Each day becomes a painting.

Press start at the beginning of your shift and put the phone away. Day in Colours quietly records your route, and turns the day into an abstract painting: where you went, how fast you rode and where you stopped. Every day hangs on your "wall", so after a month you have a gallery of your work.

## ⬇ Download

**[Download DayInColours.apk](https://github.com/RoaringNoodle/DayInColours/releases/latest/download/DayInColours.apk)** (newest build) and open it on an Android phone. Needs Android 10 or newer.

The first time, Android will ask to allow installs from your browser or Files app. Play Protect may warn about an unknown developer; tap **Install anyway**.

## Styles

- **Ribbons:** your route as glowing strokes, coloured by speed. Roads you ride again and again build up brighter. Stops soak in like ink, bigger the longer you stayed.
- **Weave:** the day as cloth. One row per hour, one thread per minute, taller and warmer when you were quicker. Stops are little knots.
- **Stars:** every stop becomes a star, sized by how long you stayed and coloured by the time of day, joined up into a constellation.

Each comes in three colour sets: **Daylight**, **Night ride** and **Riso**. Save any painting to Photos at full size (2160 × 2700) or share it straight from the app.

No ride yet? Tap **Add a demo day** on the wall to see a made-up delivery day.

## Good to know

- Recording uses GPS all shift, so the battery drains faster than usual.
- Some phones (Samsung, Xiaomi, OnePlus…) close background apps. If recording stops with the screen off, set the app's battery setting to **Unrestricted**.
- Your routes stay on your phone. Nothing is uploaded anywhere.

## How it's built

| File | What it does |
|---|---|
| `Track.java` | Loads a day, works out speeds, stops and distance; makes the demo day |
| `Painter.java` | The three styles and three palettes. Plain Java, so it can draw on a PC too |
| `RecordService.java` | Records GPS in the background into one file per day |
| `MainActivity.java` / `DayActivity.java` | The wall, and the screen for each day |

To add a palette, add a line to `PALETTES` in `Painter.java`: background top and bottom colours, stop colour, text colour, dark or light, then the speed colours from slow to fast.

## Build it yourself

Open the folder in Android Studio and press Run. Every push to `main` also builds the APK on GitHub (Actions tab) and publishes it as the latest release.

---

MIT © RoaringNoodle. See [LICENSE](LICENSE).
