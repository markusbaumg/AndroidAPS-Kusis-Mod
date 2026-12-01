# README showcase: how the images are made

The images in [`docs/kusi/img`](../img) are made in two steps. First the app's real code draws Calm home, the
widgets, the watch faces and the watch confirm screen off-device, with [Robolectric](https://robolectric.org/)
(Android's framework code running on a computer). Then small Python scripts put those renders on one shared stage:
wallpapers, device frames, captions and callouts. Nothing in the images comes from a phone, a watch or an emulator.
Calm home is shown like a phone screenshot: each render sits on a drawn phone screen with a generic status bar (a
clock, signal, wi-fi and battery; no names, no apps, no carrier) and the gesture pill or the three navigation
buttons below; the app's own pixels are not changed.

**All data is synthetic.** Every value comes from the story below and is set explicitly in the render code; the
profile is called "Default". The render tests reuse no fixture of the other tests. Calm home has its own render test
and fixtures (below): a 14:32 moment with 7,1 in range, and 03:12 for the night. For the hero at the top of the README
the same test also renders Calm home (Halo) at the story's moment below, S1 at 14:27 with the watch's 3-hour history,
so Calm home, the two widgets and the watch faces in it show the same values. That render adds a few treatments the
story does not list, set in the same test: the last bolus, 1,0 U 42 min ago, and on the 3-hour curve 50 g carbs at
−125 min, boluses of 4,2 U at −122 min and 1,0 U at −42 min, and SMBs of 0,3, 0,4 and 0,2 U at −105, −98 and
−25 min; pod and sensor (1d 4h and 9d left) come from Calm home's own S1 fixture.

## The synthetic story

One calm afternoon, the same moment on every surface: Thursday 26 November 2026, 14:27, mmol/L. The phone widgets
always show a decimal comma. The watch shows numbers as the phone formats them: a phone with a comma locale sends
`6,4`, an English one `6.4`.

| Setting | Value |
|---|---|
| Profile | "Default", target 5,5, basal 0,75 U/h, ISF 3,5, IC 10 g/U |
| AutoISF ISF of the last loop run | 3,2, shown as `ISF 3,2 ×1,1` |
| Max bolus | 2,0 U; picker amounts 0,5 / 1,0 / 1,5 U |
| Statistics | time in range 94 % (24 h), 92 % (7 d), 88 % (30 d); mean 6,8; HbA1c estimate 5,9 %; TDD 31,6 U |
| Watch battery | 82 % |

| State | Values |
|---|---|
| S1 in range | 6,4 →, +0,1, 1 min; IOB 1,25 U; COB 12 g; loop 1 min ago |
| S2 high and rising | 12,4 ↗, +0,4; IOB 2,10 U; COB 30 g; SMB 0,40 U 3 min ago; temp basal 1,40 U/h |
| S3 low and falling | 3,4 ↓, −0,3; IOB 0,40 U; temp basal 0 U/h for 25 min |
| S4 urgent low | 2,6 ⇊, −0,6; IOB 0,15 U |
| S5 old reading | S1, read 17 min ago |
| S6 no data | last reading 45 min ago |
| S7 loop late | S1, last loop run 23 min ago |
| S8 temp target | S1 and a temp target 8,0, 1 h 05 left |
| S10 loop paused | S1, paused by the user, 1 h 30 left |
| S11 phone out of reach | S1, the watch cannot reach the phone |
| Watch confirm | a 0,50 U bolus: about −1,8 mmol/L, IOB 1,25 → 1,75 U, covers about 5 g |

## The tools

| File | What it does |
|---|---|
| [`tools/kstyle.py`](tools/kstyle.py) | The shared look: stage, type (Roboto), meaning colours, phone and watch frames, the home and lock screens around a widget render, footnote, WebP output without metadata and under 400 KB |
| [`tools/a_widgets.py`](tools/a_widgets.py) | Home widget and lock-screen widget images |
| [`tools/b_watch.py`](tools/b_watch.py) | Watch faces, always-on, language, bolus flow, guards, confirm screen, concept to final |
| [`tools/calm_home_images.py`](tools/calm_home_images.py) | Calm home, from the renders of its real screens: the four designs (`calm-home-designs.webp`), the light rule and the "Carbs needed" OK (`calm-home-lit.webp`), the states that are never hidden (`calm-home-safety.webp`), and night, light and German at font size 1.3 (`calm-home-variants.webp`) |
| [`tools/c_process.py`](tools/c_process.py) | The design-process figures of the [design record](../design-record.md) and the [personas](../personas/README.md): process, personas, judge scores |
| [`tools/d_insulin.py`](tools/d_insulin.py) | The phone's Insulin flow (`phone-insulin-*.webp`) from the Calm home renders; with `--renders` also the review set in `docs/kusi/insulin-flow/renders` |
| [`tools/z_hero.py`](tools/z_hero.py) | The hero at the top of the README (`hero.webp`): Calm home (Halo), the home widget on a home screen, the lock-screen widget on a lock screen and the three watch faces, all at S1, 14:27 |
| [`tools/ux_page_images.py`](tools/ux_page_images.py) | The four Calm home pictures of the [UI/UX page](../UX_IMPROVEMENTS.md), from `CalmShipRenderTest` renders in the default design, Family: the sheets behind the buttons (`ux-calm-home-sheets.webp`), states in words (`ux-calm-home-words.webp`), the views one level away (`ux-calm-home-views.webp`) and the safety guards (`ux-safety-guards.webp`) |

The render code is test-only and is skipped unless its output variable is set, so normal test runs do not change:

- [`ShowcaseRenderTest`](../../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/ShowcaseRenderTest.kt): both
  widgets in every story state, size, language and wallpaper, plus the manifests (lock-widget size, view bounds for
  the anatomy callouts, clip-check findings).
- [`WatchfaceRenderHarness`](../../../wear/src/test/kotlin/app/aaps/wear/watchfaces/render/WatchfaceRenderHarness.kt),
  states `show_*`: Halo, Glass, Orbit and the bolus picker.
- [`KusiConfirmShowcaseRender`](../../../wear/src/test/kotlin/app/aaps/wear/kusi/confirm/KusiConfirmShowcaseRender.kt):
  the watch confirm screen.
- [`CalmRedesignRenderTest`](../../../kusi/calmhome/src/test/kotlin/app/aaps/kusi/calmhome/ui/CalmRedesignRenderTest.kt):
  Calm home in every design, written to
  [`docs/kusi/calm-home/renders/redesign`](../calm-home/renders/redesign/INDEX.md) with an index per design. The test
  also checks every frame (cut text, fit, the safety texts, the light rule); its renders are kept in the repository.
  Its test "README hero" renders the hero's Calm home (Halo, S1 at 14:27) with the same checks, only when
  `KUSI_SHOWCASE_OUT` is set, to `calm_halo_s1_en.png` there.
- [`CalmShipRenderTest`](../../../kusi/calmhome/src/test/kotlin/app/aaps/kusi/calmhome/ui/CalmShipRenderTest.kt):
  Calm home's states and sheets (Insulin, Target, More, Glance, loop status, legend) in the default design, with the
  same clip check, written only with `-Pkusi.calmhome.renderDir`. The UI/UX page's Calm home pictures come from it.
- [`InsulinFlowRenderTest`](../../../kusi/calmhome/src/test/kotlin/app/aaps/kusi/calmhome/ui/insulin/InsulinFlowRenderTest.kt):
  every screen of the phone's Insulin flow inside Calm home, in four sets (English 776 dp, German 745 dp at font 1,3,
  light, night). Its story is its own: profile "Generic ABC", glucose 7,4 ↗ at 14:32, 1,25 U active, max bolus 6,00 U
  (see [its index](../insulin-flow/renders/INDEX.md)).

## Re-running them

Raw renders go to a folder outside the repository (`$RAW` below), the finished images to `docs/kusi/img`. Run the
scripts with `python3 -I` (Pillow needed). Roboto is taken from `KUSI_FONT_DIR`, or from the Robolectric runtime in
the Gradle cache after any Robolectric test has run.

```sh
KUSI_SHOWCASE_OUT=$RAW/A ./gradlew :kusi:widgets:testDebugUnitTest --tests '*ShowcaseRenderTest*'
KUSI_SHOWCASE_OUT=$RAW/H ./gradlew :kusi:calmhome:testDebugUnitTest --tests '*CalmRedesignRenderTest*README hero*'
WATCHFACE_RENDER_OUT=$RAW/B WATCHFACE_RENDER_ONLY=show_ \
  ./gradlew :wear:testFullDebugUnitTest --tests '*WatchfaceRenderHarness*'
JAVA_TOOL_OPTIONS=--add-opens=java.base/java.nio=ALL-UNNAMED WATCHFACE_RENDER_OUT=$RAW/B \
  ./gradlew :wear:testFullDebugUnitTest --tests '*KusiConfirmShowcaseRender*'

python3 -I docs/kusi/showcase/tools/a_widgets.py $RAW/A docs/kusi/img
python3 -I docs/kusi/showcase/tools/b_watch.py $RAW/B docs/kusi/img
python3 -I docs/kusi/showcase/tools/c_process.py $RAW/C docs/kusi/img
python3 -I docs/kusi/showcase/tools/z_hero.py $RAW docs/kusi/img

./gradlew :kusi:calmhome:testDebugUnitTest --tests '*InsulinFlowRenderTest' -Pkusi.calmhome.renderDir=$RAW/D
python3 -I docs/kusi/showcase/tools/d_insulin.py $RAW/D docs/kusi/img --renders docs/kusi/insulin-flow/renders
```

The hero needs `$RAW/H/calm_halo_s1_en.png`, `$RAW/A/home_en_S1_406x207_dusk.png`,
`$RAW/A/lock_en_S1_192x99_dusk.png` and `$RAW/B/{halo,glass,orbit}/show_hero_s1_en.png` (`WATCHFACE_RENDER_ONLY=show_hero` renders only those three). Add
`--rerun` to a Gradle command whose test task is up to date: the output variables are not task inputs.

Calm home renders into the repository, and one command rebuilds the Calm home section's images from there:
`calm-home-designs.webp`, `calm-home-lit.webp`, `calm-home-safety.webp` and `calm-home-variants.webp`. Run it again
whenever the renders change, for example after a design change, and rebuild the hero too (above). Add `--stamp "…"`
for a visible draft note; `--only`, `--designs`, `--lit`, `--safety`, `--variants` or `--dirs` pick other images,
frames or folders, and `--help` lists them. Its captions repeat a few words and values of the renders: read them
again when the fixtures change.

```sh
./gradlew :kusi:calmhome:testDebugUnitTest --tests '*CalmRedesignRenderTest*' \
  -Pkusi.calmhome.renderDir=$PWD/docs/kusi/calm-home/renders/redesign
python3 -I docs/kusi/showcase/tools/calm_home_images.py
```

The UI/UX page's Calm home pictures come from the ship-round render test, rendered on the current code into `$RAW`
(outside the repository; the test's own renders in `docs/kusi/calm-home/renders/ship` show the look before the
29 November redesign and are not used):

```sh
./gradlew :kusi:calmhome:testDebugUnitTest --tests '*CalmShipRenderTest*776 dp English dark font 1,0*' \
  -Pkusi.calmhome.renderDir=$RAW/ship --rerun
python3 -I docs/kusi/showcase/tools/ux_page_images.py $RAW/ship docs/kusi/img
```

Two inputs come from the design records rather than from this repository: the earlier home-widget design
(`$RAW/A/v1_4x2_de.png`) and the first watch-face concepts (`$RAW/B/concepts/`). They were re-rendered with the same
synthetic story and Roboto. Calm home's HTML design mock-ups are kept in
[`docs/kusi/calm-home/html`](../calm-home/html) as part of its design record; the README no longer shows them.
