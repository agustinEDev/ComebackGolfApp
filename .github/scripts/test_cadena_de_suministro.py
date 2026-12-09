"""
Supply-chain guards of the CI, as in the web repository. Standard library only; the
CI runs them in the licences job:

  python3 -m unittest discover -s .github/scripts -p "test_*.py"

- Every action is pinned by a full commit SHA with its version next to it, and the
  TruffleHog image runs the same version as its pinned action (Dependabot bumps the
  SHA, not the image).
- gitleaks loads its default rules, self-tests and scans the history, with the binary
  checked by sha256.
- The licence checker is pinned, with its lockfile and integrity, outside the app tree.
- Every Gradle step validates the wrapper and every npx call refuses to download.
"""

import json
import re
import unittest
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
WORKFLOWS = sorted((RAIZ / ".github" / "workflows").glob("*.y*ml"))
CI = (RAIZ / ".github" / "workflows" / "ci.yml").read_text(encoding="utf-8")
USO = re.compile(r"^\s*-?\s*uses:\s*(\S+)(.*)$")


def usos():
    for fichero in WORKFLOWS:
        for numero, linea in enumerate(fichero.read_text(encoding="utf-8").splitlines(), 1):
            if (m := USO.match(linea)) and not linea.lstrip().startswith("#"):
                yield fichero.name, numero, m.group(1), m.group(2)


class TestAcciones(unittest.TestCase):
    def test_there_are_actions_to_check(self):
        self.assertGreater(len(list(usos())), 10)

    def test_every_action_is_pinned_by_sha_with_its_version(self):
        for fichero, numero, accion, resto in usos():
            with self.subTest(f"{fichero}:{numero} {accion}"):
                self.assertRegex(accion, r"^[\w.-]+/[\w./-]+@[0-9a-f]{40}$")
                self.assertRegex(resto, r"#\s*v\d+(\.\d+)*")

    def test_trufflehog_runs_the_image_of_its_pinned_version(self):
        accion = re.search(r"trufflesecurity/trufflehog@[0-9a-f]{40}\s*#\s*v([\d.]+)", CI)
        imagen = re.search(r"version:\s*([\d.]+)@sha256:[0-9a-f]{64}", CI)
        self.assertIsNotNone(accion)
        self.assertIsNotNone(imagen)
        self.assertEqual(accion.group(1), imagen.group(1))

    def test_no_pull_request_target(self):
        for fichero in WORKFLOWS:
            with self.subTest(fichero.name):
                self.assertNotIn("pull_request_target", fichero.read_text(encoding="utf-8"))

    def test_checkouts_do_not_persist_credentials(self):
        for fichero in WORKFLOWS:
            texto = fichero.read_text(encoding="utf-8")
            for bloque in re.split(r"\n\s*- name:", texto):
                if "actions/checkout@" in bloque:
                    with self.subTest(fichero.name):
                        self.assertIn("persist-credentials: false", bloque)


class TestGitleaks(unittest.TestCase):
    def test_config_loads_the_default_rules(self):
        config = (RAIZ / ".gitleaks.toml").read_text(encoding="utf-8")
        self.assertRegex(config, r"\[extend\]\s*\n\s*useDefault\s*=\s*true")

    def test_ci_verifies_the_binary_self_tests_and_scans_the_history(self):
        paso = CI.split("- name: Gitleaks (generic secrets)", 1)[1].split("\n      - name:", 1)[0]
        self.assertIn("sha256sum --check --strict", paso)
        self.assertRegex(paso, r"GITLEAKS_SHA256: [0-9a-f]{64}")
        self.assertIn("bash .github/scripts/gitleaks_self_test.sh", paso)
        self.assertIn("gitleaks git . --config .gitleaks.toml", paso)
        self.assertLess(paso.index("gitleaks_self_test.sh"), paso.index("gitleaks git ."))


class TestLicenseChecker(unittest.TestCase):
    def test_no_npx_download_of_a_license_tool(self):
        self.assertNotRegex(CI, r"npx\s+license-checker")

    def test_the_license_tool_is_pinned_with_integrity_outside_the_app_tree(self):
        carpeta = RAIZ / ".github" / "license-tool"
        paquete = json.loads((carpeta / "package.json").read_text(encoding="utf-8"))
        version = paquete["devDependencies"].get("license-checker-rseidelsohn")
        self.assertRegex(version or "", r"^\d+\.\d+\.\d+$")
        lock = json.loads((carpeta / "package-lock.json").read_text(encoding="utf-8"))
        entrada = lock["packages"]["node_modules/license-checker-rseidelsohn"]
        self.assertEqual(entrada["version"], version)
        self.assertTrue(entrada["integrity"].startswith("sha512-"))
        app = RAIZ / "package.json"
        if app.exists():
            dependencias = json.loads(app.read_text(encoding="utf-8")).get("devDependencies", {})
            self.assertNotIn("license-checker-rseidelsohn", dependencias)

    def test_dependabot_keeps_the_license_tool_up_to_date(self):
        dependabot = (RAIZ / ".github" / "dependabot.yml").read_text(encoding="utf-8")
        self.assertIn("directory: /.github/license-tool", dependabot)

    def test_ci_runs_the_installed_binary(self):
        self.assertIn("npm ci --prefix .github/license-tool --ignore-scripts", CI)
        self.assertIn(".github/license-tool/node_modules/.bin/license-checker-rseidelsohn --start .", CI)


class TestGradleYNpx(unittest.TestCase):
    def test_every_gradle_run_follows_a_wrapper_validation(self):
        for trabajo in re.split(r"\n  (?=[\w-]+:\n)", CI):
            if "./gradlew" in trabajo:
                with self.subTest(trabajo.split(":", 1)[0].strip()):
                    self.assertRegex(trabajo, r"gradle/actions/(setup-gradle|wrapper-validation|dependency-submission)@")

    def test_npx_never_downloads(self):
        for linea in CI.splitlines():
            if re.search(r"\bnpx\s", linea) and not linea.lstrip().startswith("#"):
                with self.subTest(linea.strip()):
                    self.assertIn("npx --no-install", linea)


if __name__ == "__main__":
    unittest.main()
