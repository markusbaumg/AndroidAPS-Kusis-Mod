# Simulated personas

> Every tester on these pages is one of the
> **simulated personas (AI), not real people; not a clinical or usability study.**
> A panel is AI-assisted design critique: it finds misreadings before a design is built or installed. Its scores are
> not evidence that a design is safe.

A persona is an AI role-play of someone who lives with this app, or next to someone who does: from a loop developer
to a 67-year-old with reading glasses, a teen diagnosed four months ago, a night-shift paramedic, a partner with no
diabetes knowledge and a tester with deuteranopia. Each one lives through a day with a design, or walks a set of
tasks, using only the mock-ups or the renders of the real code, and scores it from 1 to 10. A round has a pass gate,
and a critical misreading (a tester who reads a critical state wrong) always fails it. What a panel found is written
down with the change it led to, or the reason nothing changed.

Changes that can affect dosing never rest on a panel: they get their own written review and tests
([dosing reviews](../reviews/README.md)), and each one is merged only on the maintainer's decision.

| Panel | Personas | What they judged | Result |
|---|---|---|---|
| [Calm home: the mock-ups](calm-home-mockups.md) | 15, in three panels of five | The refined HTML mock-ups, a day in seven moments | Mean confidence 7,2, ease 7,8, calm 7,3; 26 changes |
| [Calm home: the build rounds](calm-home-builds.md) | The same panel, rounds of five | Renders of the builds, from the ship round to build 1609 | One round failed on a critical misreading, the fixed build passed at 7,57; the four designs and Orbit like the watch passed |
| [Calm home insulin flow](insulin-flow.md) | 6 | Three design directions, then 30 renders of the built flow | Design: meal-first 7,6; build: mean 8,0, gate passed |
| [Watch faces](watch-faces.md) | Panel rounds per face | Halo, Glass, Orbit and the bolus confirm screen | Glass 8.5, Orbit about 8.5, the confirm 8.6 |

<img src="../img/persona-panel.webp" width="100%"
     alt="The fifteen simulated personas of the Calm home mock-up panel (AI, not real people), each with a first name, age, role, what they look for, and their confidence, ease and calm scores">

The panels are one step of the design process; the others (research, competing designs, judges, render audits and
real use) are in the [design record](../design-record.md).
