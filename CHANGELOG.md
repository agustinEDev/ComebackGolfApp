# Changelog

All notable changes to the Comeback Golf apps are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the versions follow
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- CI with the same gates as the web and API repositories: signed commits, secret
  scanning (TruffleHog, gitleaks and a guard against signing keys), npm audit, licence
  allow-list, Dependency Review, outdated dependencies, Semgrep (OWASP Top 10, Java,
  JavaScript, MobSF Android rules), lint, tests with coverage, and the debug and
  release builds with checks on the release manifest.
- Dependabot for npm, Gradle and GitHub Actions, with a seven-day cooldown.
- Issue templates and the branch protection documentation.
