# Build times of the desktop edit-and-compile loop

Written by `tools/modularize/measure.sh`, in seconds, second pass of each loop. The load is the
machine's one-minute load average when the row was written: other Gradle builds running at the same
time make a row slower, so compare rows taken under a similar load.

| When | Label | Modules | Load | Nothing changed | Private body, agenda screen | Public function, parser + tests | Parser edit + one test |
|---|---|---|---|---|---|---|---|
| 2026-12-23 20:48 | monolith (before the split) | 2 | 3.48 | 1.6 | 49.5 | 53.9 | 53.9 |
| 2026-12-23 22:18 | stage 1: foundations (8 modules out) | 10 | 4.73 | 1.9 | 35.2 | 9.7 | 7.0 |
| 2026-12-24 01:00 | stage 2: data, the widgets and the shell (23 modules out) | 24 | 3.93 | 2.3 | 21.6 | 8.9 | 7.5 |
| 2026-12-24 03:10 | final: every feature out, composeApp is the app's shell (32 modules out) | 34 | 3.65 | 2.4 | 6.2 | 9.3 | 7.5 |
