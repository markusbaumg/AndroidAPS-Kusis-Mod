# Kusi CI

`.github/workflows/kusi-ci.yml` runs on every push and pull request to `feature/kusi/4.0.0` (except changes to `*.md`,
`docs/` and `_docs/` only) and by hand ("Run workflow"). All jobs run in parallel on `ubuntu-latest`, JDK 21 from
`.github/jdk-map.json`, Gradle cache from `gradle/actions/setup-gradle@v5` (not v6: its cache is under separate terms).

- **Unit tests**, three shards: the full suites of every module that carries kusi code or a kusi test. `kusi-loop`:
  `:kusi:*`, `:plugins:aps`, `:workflow`, `:core:keys`, `:core:nssdk`, `:shared:impl`, `:database:impl`, `:implementation`.
  `ui-sync`: `:core:interfaces`, `:core:ui`, `:ui`, `:plugins:sync`, `:plugins:automation`, `:plugins:constraints`,
  `:plugins:smoothing`. `app-wear`: `:app`, `:wear`, `:pump:omnipod:dash`. Each writes a per-module table to the run summary.
- **Build debug APKs**: `:app:assembleFullDebug :wear:assembleFullDebug`, signed with the runner's throwaway debug key.

No secrets are used and **no APK is uploaded**: this is a dosing app, and CI must not become a place to download an
installable build from. Releases are built and signed locally (`make build`). Test reports are uploaded only when a test
fails (kept 7 days). Tests that already fail on the base port are excluded by exact name, with the reason, in
`kusi/ci-known-failures.init.gradle` (CI only); never add a test there that kusi code breaks.

The 11 upstream workflows stay unchanged (additive rule) but do not apply to this fork. Recommendation, the owner decides
(Actions tab > workflow > "Disable workflow"): disable `aaps-ci`, `branch-ci`, `pr-ci`, `cherry-pick-ci` (signed builds
of upstream code, need keystore and Google Drive secrets), `keystore-export` (exports a keystore), `ios-ci`,
`ios-testflight` (iOS), `claude`, `claude-code-review` (upstream's Claude token), `unit-tests` (upstream `dev`/`master`,
Codecov; Kusi CI replaces it). `cleanup-workflow-runs` is only called by the build workflows.
