# Offline 3D & 2D Travel Maps

Plan trips, log past journeys, and attach trip photos directly inside any note — with bundled Natural Earth coastlines and **7,467 built-in cities** so everything works on a plane with zero internet.

::video{light="/assets/clips/maps.mp4?v=5" dark="/assets/clips/maps-dark.mp4?v=5" poster-light="/assets/clips/maps.jpg?v=5" poster-dark="/assets/clips/maps-dark.jpg?v=5" alt="Switching between a 3D travel globe and a 2D route map inside Noteelus." caption="Spin a 3D dotted globe or switch to a crisp 2D route blueprint anytime."}

## Creating Your First Map

Drop a `map-3d` or `map-2d` block into any note and list your stops starting with `-`:

````markdown
```map-3d Asia Trip {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  Evening departure from CDG.

- Tokyo
  date: 2026-04-03
  mode: land
  Yanaka walk & cherry blossoms.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Ryokan overlooking Mt. Fuji.

- Kyoto
  date: 2026-04-07
  mode: land
  Fushimi Inari at sunrise.
```
````

Even a minimal list like `- Paris` and `- Tokyo` works right away: Noteelus looks up city coordinates offline automatically.

## 3D Globe vs 2D Blueprint

::media{light="/assets/comp-map-3d.jpg?v=5" dark="/assets/comp-map-3d-dark.jpg?v=5" alt="3D globe showing stops in Paris, Tokyo, Hakone, Kyoto, and Seoul." caption="3D Globe (`map-3d`) with country highlights, geodesic flight arcs, and distance/duration stats."}

::media{light="/assets/comp-map-2d.jpg?v=5" dark="/assets/comp-map-2d-dark.jpg?v=5" alt="2D travel route map showing stops across Europe." caption="2D Blueprint (`map-2d`) framed cleanly on your itinerary."}

## Step Fields & Photos

Under any `- Stop name` line, indent optional fields with two spaces:

| Field | Example | Notes |
|:------|:--------|:------|
| `date:` | `date: 2026-04-07` | ISO date (`YYYY-MM-DD`) used to compute trip duration |
| `mode:` | `mode: flight` | `auto`, `flight`, `land` (train/car/bus), `boat`, or `walk` |
| `coords:` | `coords: 35.2324, 139.1069` | Exact latitude, longitude for villages, peaks, or landmarks |
| `pays:` / `iso:` | `pays: JP` | Two-letter ISO country code to highlight visited countries |
| Description | `Fushimi Inari at sunrise.` | Plain text shown on the itinerary timeline |
| Photo | `![Torii](photo-uuid.jpg)` | Drag or attach photos; EXIF GPS & timestamps are read locally |

> [!tip] Fast map editing & clean PDF exports
> Hover over a map to reveal the quiet toolbar (**3D | 2D**, **+ Step**, map settings, and fullscreen). When you pan or zoom the globe or 2D map, Noteelus saves `view=lat,lon,zoom` right in the fence header so reopening or exporting to PDF preserves your exact framing — with zero UI buttons cluttering the printed page.

## Map Settings Reference

Add any of these inside `{...}` on the opening line (or toggle them from the map settings popover):

- `height=280..680` (default `440`)
- `style=dots` or `style=wireframe`
- `color=orange|blue|gold|green|violet|pink|teal|red`
- `unit=km` or `unit=mi`
- `timeline=full|minimal|off`
- `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off`
