# Kusi patches to core files (branch kusi/4.0.0-replay-harness)

Every change this branch makes to a file of the port that is not a kusi file. All kusi code of this
branch lives in the test-only module `kusi/replay` (no production sources, nothing depends on it).

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `settings.gradle` | `include ':kusi:replay'` | one include line, marked `// KUSI: replay harness (test-only module)` | makes the test-only replay module part of the build so `:kusi:replay:testAndroidHostTest` runs | `:kusi:replay:testAndroidHostTest` (the module only exists through this line) |

No production source, resource, manifest, DI graph or dosing code is changed by this branch.
