# Calm home: pill columns, before | after

The owner, 2 Dec 2026, looking at Family on his phone: "or maybe left full left aligned and right full right
aligned", "the more, target and tt are not in a row", "while the left ones are all x aligned". Each column of the thumb
zone now lines up on its outer edge: the active-insulin pill, Insulin and Full AAPS on the left edge; the target pill,
Target and More on the right edge. [Design §11.26](../../DESIGN_AND_PLAN.md#1126-pill-columns-owner-2-dec-2026-each-column-lines-up-on-its-outer-edge).

One sheet per design. Each frame shows the code before the change on the left and after it on the right, cropped to
the thumb zone (the card frames to the lower part of the screen). The dashed lines mark the two outer edges, the left
edge of Full AAPS and the right edge of More, as the test measured them. Over each frame: whether the left and the right
column share their edge within 1 px ("off" = not), as `PillColumnsTest` checks it.

| Design | Sheet | What moved |
|---|---|---|
| Family | [COMPARE_family.png](COMPARE_family.png) | the right pill, from under Target's left edge to its right edge (a TT 39,5 dp, the quiet label 107 dp at 384 dp) |
| Halo | [COMPARE_halo.png](COMPARE_halo.png) | both pills, from the centre of their column to its outer edge (the IOB pill 23,5 dp to the left) |
| Glass | [COMPARE_glass.png](COMPARE_glass.png) | the right pill, as in Family |
| Orbit | [COMPARE_orbit.png](COMPARE_orbit.png) | both pills, from the centre to the outer edge (the IOB pill 31 dp to the left); Orbit has no quiet label |

The frames, in every sheet:

| Frame | State | Screen |
|---|---|---|
| 01 | IOB only, no target pill | 384 × 776 dp, English |
| 02 | IOB and a running TT | 384 × 776 dp |
| 03 | IOB and a modified profile | 384 × 776 dp |
| 04 | IOB and the quiet target label (Orbit: none) | 384 × 776 dp |
| 05 | the TT card open: its own lit pill keeps the words on the right edge, the fold chevron on the inner edge | 384 × 776 dp |
| 06 | the IOB card open | 384 × 776 dp |
| 07 | the TT card floating above a LOW row, its caret on the pill | 384 × 776 dp |
| 08 | IOB and TT, light palette | 384 × 776 dp |
| 09 | IOB and TT, right to left (the columns mirror; the bottom row keeps Full AAPS left and More right) | 384 × 776 dp |
| 10 | IOB and TT, font 1,3 | 384 × 776 dp |
| 11, 12 | IOB and TT; the quiet label; font 1,3 | 384 × 745 dp, German |
| 13 | the TT card open, font 1,3 (Orbit: the wide panel with its caret) | 384 × 745 dp, German |
| 14 | IOB and TT in the app's text style | 384 × 747 dp at 450 dpi (the S24) |
| 15 | IOB and TT | 412 × 836 dp |
| 16 | IOB and TT | 776 dp wide |
| 17 | IOB and a modified profile | 360 × 776 dp |

Synthetic data only (the ship fixtures). Rendered with Robolectric from the real code, no device:
`PillColumnsTest` with `-Pkusi.calmhome.renderDir=<dir>` writes each frame and its measured edges to
`<dir>/pill-columns/<design>/`. The redesign sets in [`../redesign/`](../redesign/INDEX.md) were not rendered again
and show the pills as before this change.
