# Branch protection

The same rules as the web and API repositories. They are set in GitHub (Settings →
Branches and Settings → Rules) and listed here so a change to them is reviewed.

## `main` and `develop`

- Changes arrive through a pull request; nobody pushes directly.
- Every commit carries a signature verified by GitHub.
- No force pushes and no deletion.
- The rules apply to administrators too.
- Required checks: 🔏 Signed commits, 🔐 Secret Scanning, 🔒 npm audit,
  📜 License Compliance, 🔎 Dependency Review, 📦 Outdated deps, 🛡️ OWASP (Semgrep),
  🔍 Lint, 🧪 Tests + coverage, 🏗️ Build and CodeQL. On `main` also
  📝 Conventional Commits Check.
- On `main` the branch must be up to date with its base before merging, and every
  review conversation must be resolved.

## Tags

The `v*` release tags can be neither deleted nor moved (ruleset «Release tags»): a
published version always points at the same commit.

## Repository settings

Secret scanning with push protection, Dependabot alerts and security updates, and
CodeQL default setup (Java/Kotlin and Actions).
