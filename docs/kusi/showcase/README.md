# README showcase: how the images are made

The images in [`docs/kusi/img`](../img) are made in two steps. First the app's real code draws the widgets, the watch
faces and the watch confirm screen off-device, with [Robolectric](https://robolectric.org/) (Android's framework
code running on a computer). Then small Python scripts put those renders on one shared stage: wallpapers, device
frames, captions and callouts. Nothing in the images comes from a phone, a watch or an emulator.

**All data is synthetic.** Every value comes from the story below and is set explicitly in the render code; the
profile is called "Default". The render tests reuse no fixture of the other tests.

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
| [`tools/kstyle.py`](tools/kstyle.py) | The shared look: stage, type (Roboto), meaning colours, phone and watch frames, footnote, WebP output without metadata and under 400 KB |
| [`tools/a_widgets.py`](tools/a_widgets.py) | Home widget and lock-screen widget images |
| [`tools/b_watch.py`](tools/b_watch.py) | Watch faces, always-on, language, bolus flow, guards, confirm screen, concept to final |
| [`tools/c_process.py`](tools/c_process.py) | Calm home screens (HTML mock-ups rendered with headless Chrome) and the design-process figures |
| [`tools/z_hero.py`](tools/z_hero.py) | The hero at the top of the README |

The render code is test-only and is skipped unless its output variable is set, so normal test runs do not change:

- [`ShowcaseRenderTest`](../../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/ShowcaseRenderTest.kt): both
  widgets in every story state, size, language and wallpaper, plus the manifests (lock-widget size, view bounds for
  the anatomy callouts, clip-check findings).
- [`WatchfaceRenderHarness`](../../../wear/src/test/kotlin/app/aaps/wear/watchfaces/render/WatchfaceRenderHarness.kt),
  states `show_*`: Halo, Glass, Orbit and the bolus picker.
- [`KusiConfirmShowcaseRender`](../../../wear/src/test/kotlin/app/aaps/wear/kusi/confirm/KusiConfirmShowcaseRender.kt):
  the watch confirm screen.

## Re-running them

Raw renders go to a folder outside the repository (`$RAW` below), the finished images to `docs/kusi/img`. Run the
scripts with `python3 -I` (Pillow needed). Roboto is taken from `KUSI_FONT_DIR`, or from the Robolectric runtime in
the Gradle cache after any Robolectric test has run.

```sh
KUSI_SHOWCASE_OUT=$RAW/A ./gradlew :kusi:widgets:testDebugUnitTest --tests '*ShowcaseRenderTest*'
WATCHFACE_RENDER_OUT=$RAW/B WATCHFACE_RENDER_ONLY=show_ \
  ./gradlew :wear:testFullDebugUnitTest --tests '*WatchfaceRenderHarness*'
JAVA_TOOL_OPTIONS=--add-opens=java.base/java.nio=ALL-UNNAMED WATCHFACE_RENDER_OUT=$RAW/B \
  ./gradlew :wear:testFullDebugUnitTest --tests '*KusiConfirmShowcaseRender*'

python3 -I docs/kusi/showcase/tools/a_widgets.py $RAW/A docs/kusi/img
python3 -I docs/kusi/showcase/tools/b_watch.py $RAW/B docs/kusi/img
python3 -I docs/kusi/showcase/tools/c_process.py $RAW/C docs/kusi/img --html-src <calm-home html folder>
python3 -I docs/kusi/showcase/tools/z_hero.py $RAW docs/kusi/img
```

Three inputs come from the design records rather than from this repository: the earlier home-widget design
(`$RAW/A/v1_4x2_de.png`), the first watch-face concepts (`$RAW/B/concepts/`), and the Calm home HTML mock-ups, which
are published with Calm home. They were re-rendered with the same synthetic story and Roboto.
