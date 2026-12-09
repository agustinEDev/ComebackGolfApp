# Branch protection and repository settings

The same rules as the web and API repositories. They live in GitHub (Settings →
Branches, Rules, Code security and Actions) and are written down here so a change to
them is reviewed like any other.

## `main` and `develop`

- Changes arrive through a pull request; nobody pushes directly.
- Every commit carries a signature verified by GitHub.
- No force pushes and no deletion.
- The rules apply to administrators too.
- Required checks, from `.github/workflows/ci.yml`: 🔏 Signed commits, 🔐 Secret
  Scanning, 🔒 npm audit, 📜 License Compliance, 🔎 Dependency Review, 📦 Outdated
  deps, 🛡️ OWASP (Semgrep), 🔍 Lint, 🧪 Tests + coverage and 🏗️ Build. On `main` also
  📝 Conventional Commits Check (`.github/workflows/pr-title.yml`). CodeQL is added once its analyses have run on the
  branch: a required check that never reports blocks every pull request.
- On `main` the branch must be up to date with its base before merging, and every
  review conversation must be resolved.

## Tags

The `v*` release tags can be neither deleted nor moved (ruleset «Release tags»): a
published version always points at the same commit.

## Code security and Actions

- Secret scanning with push protection.
- Dependabot alerts and security updates. Gradle dependencies reach the dependency
  graph through the «🐘 Gradle dependency graph» job on every push to `develop` and
  `main`.
- Private vulnerability reporting (see `SECURITY.md`).
- CodeQL default setup, for the languages it finds in `develop`: GitHub Actions once
  these workflows are merged, Java/Kotlin once the Android project is.
- Actions must be pinned to a full-length commit SHA.

## While the app code is not in `develop`

The jobs that need `package.json` or `android/` end green saying so. The guard is
strict (`.github/scripts/hay_codigo.sh`): half a tree, such as a `package.json`
without its lockfile, fails. The pull request that brings the app has to provide what
those jobs run: the `format:check`, `lint` and `test` npm scripts, Robolectric tests
under `android/app/src/test/`, and the `jacocoTestCoverageVerification` task with its
threshold in `android/app/build.gradle`.
