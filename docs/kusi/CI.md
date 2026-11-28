# Kusi CI

`.github/workflows/kusi-ci.yml` runs on every push and pull request to `feature/kusi/4.0.0` (except changes to `*.md`,
`docs/` and `_docs/` only) and by hand ("Run workflow"). All jobs run in parallel on `ubuntu-latest`, JDK 21 from
`.github/jdk-map.json`, Gradle cache from `gradle/actions/setup-gradle@v5` (not v6: its cache is under separate terms).

- **Unit tests**, three shards: the full suites of every module that carries kusi code or a kusi test. `kusi-loop`:
  `:kusi:*`, `:plugins:aps`, `:workflow`, `:core:keys`, `:core:nssdk`, `:shared:impl`, `:database:impl`, `:implementation`
  (also its `jvmTest`), and in a separate Gradle call the test app interlocks `:kusi:testapp` (needs its init script).
  `ui-sync`: `:core:interfaces`, `:core:ui`, `:ui`, `:plugins:sync`, `:plugins:automation`, `:plugins:constraints`,
  `:plugins:smoothing`. `app-wear`: `:app`, `:wear`, `:pump:omnipod:common`, `:pump:omnipod:dash`. Each shard writes a
  per-module table to the run summary.
- **Build debug APKs**: `:app:assembleFullDebug :wear:assembleFullDebug`, signed with the runner's throwaway debug key.

No secrets are used and **no APK is uploaded**: this is a dosing app, and CI must not become a place to download an
installable build from. Releases are built and signed locally (`make build`). Test reports are uploaded only when a job
fails (kept 7 days). Tests that already fail on the base port are excluded by exact name, with the reason, in
`kusi/ci-known-failures.init.gradle` (CI only); never add a test there that kusi code breaks.

The 11 upstream workflows stay unchanged (additive rule) but do not apply to this fork. Recommendation, the owner decides
(Actions tab > workflow > "Disable workflow"):
- `branch-ci`: builds this fork's branch, signs it with the KEYSTORE secrets and uploads the APK to Google Drive, the
  downloadable build the rule above forbids. `cherry-pick-ci` (this repo plus picked commits), `pr-ci` (an upstream PR)
  and `aaps-ci` (an upstream tag) do the same; `keystore-export` exports the keystore. All need those secrets.
- `ios-ci`, `ios-testflight` (iOS), `claude`, `claude-code-review` (upstream's Claude token), `unit-tests` (upstream
  `dev`/`master`, Codecov; Kusi CI replaces it). `ios-ci` and `claude-code-review` still start on kusi pull requests and
  show up as skipped. `cleanup-workflow-runs` is only called by `aaps-ci` and `branch-ci`.
- Never set a repository variable `RUN_CI=true`: it switches on `unit-tests`, `ios-ci`, `claude` and `claude-code-review`.
