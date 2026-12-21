# :feature-eq

The parametric equalizer of Sonora's engine, its headphone corrections and its profile per output, as a Sonora v3 feature module.

- `installParametricEq(...)` is called by a shell whose engine can play through a curve: the Android shell, while the Sonora engine is the chosen one. It installs `ParametricEqFeature` (from `:core-spi`, package `eq`); with the YMusic engine there is no feature and the equalizer is the ten bands alone.
- The shell hands in the outputs as a flow (`:player-sonora`'s `audioOutputs`) and a sink for the curve (`ParametricEqControl.set`). The feature sends the profile's curve while the profile is parametric and the in-app effects are on, null otherwise.
- A profile (`EqProfile`) is either the ten bands' gains or a parametric curve (`EqCurve`: up to 12 `EqFilter`s, bell or shelf, and a preamp). One is shared by every output; with `AppSettings.eqPerOutput` each output met keeps its own, the first taking the shared one and a later one starting flat. They are kept as JSON in `AppSettings.eqProfiles`.
- A profile also keeps a `Crossfeed` level (off, light, medium, strong), sent to the engine through the shell's second sink whichever the mode, and off while the in-app effects are.
- The ten bands stay in `PlaybackConfig.eqBands`: `:commonUi`'s `bindParametricEq` sets them from the profile taking over and keeps the user's changes with the profile in use.
- `AutoEq` reads the [AutoEq](https://github.com/jaakkopasanen/AutoEq) project's results from `raw.githubusercontent.com`: `INDEX.md` (kept a week under the shell's cache, searched locally) and a model's `ParametricEQ.txt`. Nothing is sent but the request for the file.
- `EqCurve` holds the filter math (RBJ biquads) both the engine's processor and the chart in `:commonUi` (`io.sonora.ui.eq`) use, so the drawn curve is the played one.
- No UI and no strings of its own.
