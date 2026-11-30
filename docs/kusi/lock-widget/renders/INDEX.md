# Lock widget rules: review renders (30 Nov 2026)

Renders of the lock widget ("AAPS lock screen", Good Lock LockStar) before and after two display changes, drawn by the
real provider (`LockWidget.onUpdate` through `RemoteViews.apply`, Robolectric, GraphicsMode NATIVE). No device, no
emulator, **synthetic data only** (BG 7,1 mmol/L for the fresh states, 9,9 for the old reading and no data for 45
minutes, 5,8 for the no-data dates; IOB 2,95 U; a fixed clock). The PNGs are palette-quantized (256 colours, no
dither) to keep the folder small.

- **LW03, loop age 6 / 15 min:** the loop line is amber from 6 minutes ("Loop seit 6′" / "Loop 6′ ago") and red from
  15 ("Loop steht seit 15′" / "Loop stalled for 15′"), the rule Calm home's status row and the watch faces already
  had. The lock widget kept 3.4's 15 / 30: a loop 6 to 14 minutes late showed nothing, one 15 to 29 minutes late only
  amber. With no data the "Loop steht" after the time now shows from 15 minutes. An old reading names the stalled loop
  from 15 minutes, on its own line above the IOB: at size L, and at size M where the slot is tall enough. In a short,
  wide M slot (280 x 120 here) the loop and the IOB share one line ("Loop steht seit 17′ · IOB 2,95 U", as no data
  does). So M stays M with the loop and the IOB wherever one of the two arrangements fits. No data in M does the
  same the other way round: one line, two where one is too wide.
- **LW04, German small slots:** "KEINE DATEN" keeps "seit gestern 23:39" on the line below. The widget moved the time
  below the pill word only after it had left out items too wide for the line, so in small slots at a larger font only
  "KEINE DATEN" was drawn. It now moves first.

At LockStar's 192 x 99 dp a loop line makes the widget size S (the digits and that one line), as it did before from
15 minutes; now from 6. 192 x 99 at font 1.0 is unchanged for no data.

## Files

- `after/`: every case, 10 states x the sizes below x de/en, with `index.tsv` (tier, pill, the drawn text and colour of
  each line, cuts).
- `before/`: the 36 cases that changed, rendered by the same test on the code before this change, with `index.tsv`.
- `changed.tsv`: those 36 cases side by side.
- `compare.webp`: before and after of the 36 changed cases, at one scale.

File names: `<state>_<width>x<height>_<language>_<font scale>.png`, sizes in dp.

| State | Meaning |
|---|---|
| `loop05`, `loop06`, `loop14`, `loop15`, `loop23`, `loop30` | fresh BG, last loop run 5, 6, 14, 15, 23, 30 min ago |
| `stale17-loop17` | BG 17 min old (OLD), loop 17 min ago |
| `nodata45-loop20` | no BG for 45 min, loop 20 min ago |
| `nodata-yesterday`, `nodata-2days` | no BG since yesterday 23:39, or since 25.11. 23:39 |

Sizes: 192 x 99 (LockStar), 280 x 120 and 359 x 274 at font 1.0 for the loop states; 160 x 110 and 176 x 110 at font
1.15, 192 x 120 at font 1.3 and 192 x 99 at 1.0 for the no-data dates.

What changed (36 of 64):

- `loop06`, `loop14`: amber loop line where there was none (at 192 x 99 size S with that line instead of "jetzt · IOB").
- `loop15`, `loop23`: red "Loop steht seit …" instead of amber "Loop seit …".
- `stale17-loop17` at 280 x 120 and 359 x 274: "Loop steht seit 17′" added (M: on the IOB line).
- `nodata45-loop20` at 280 x 120 and 359 x 274: "seit 23:05 · Loop steht".
- `nodata-yesterday` at 160 x 110 / 1.15, 176 x 110 / 1.15, 192 x 120 / 1.3 and `nodata-2days` at 160 x 110 / 1.15
  (German): the time under "KEINE DATEN".

`loop05`, `loop30` and the no-data dates at 192 x 99 are unchanged. No case has a cut.

Not in these sizes: narrow, tall M slots (for example 210 x 180, 219 x 240, 240 x 150). There one line "Loop steht seit
17′ · IOB 2,95 U" is too wide, so the old reading keeps the loop and the IOB on two lines and stays M. No data there
splits "zuletzt im Ziel 9,9 · IOB 2,95 U" into two lines and stays M where its meta line fits (240 x 150).
`LockWidgetLogicTest` checks every M size, `LockWidgetClipAuditTest` draws these through the real provider.

## Regenerate

```
KUSI_LOCKRULES_OUT=$PWD/out ./gradlew :kusi:widgets:testDebugUnitTest --tests '*LockWidgetClipAuditTest*review renders*'
```

The test `lock widget rules - the real provider draws loop age 6 and 15 minutes and keeps seit gestern (LW03, LW04)`
in `LockWidgetClipAuditTest` checks these cases and the narrow M slots on every run (text, colour, tier, no cut)
without writing files.
