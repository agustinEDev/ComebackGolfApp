"""
Tests of the two guards of the CI: hay_codigo.sh (is there code to check, and is it
whole) and sin_material_de_firma.py (no signing keys in the tree or the history).
Standard library only:

  python3 -m unittest discover -s .github/scripts -p "test_*.py"
"""

import os
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent


def ejecuta(script: str, carpeta: Path) -> subprocess.CompletedProcess:
    interprete = "python3" if script.endswith(".py") else "bash"
    return subprocess.run(
        [interprete, str(SCRIPTS / script)], cwd=carpeta, capture_output=True, text=True,
        env={**os.environ, "GITHUB_OUTPUT": str(carpeta / "salida.txt")},
    )


def crea(carpeta: Path, *rutas: str) -> None:
    for ruta in rutas:
        (carpeta / ruta).parent.mkdir(parents=True, exist_ok=True)
        (carpeta / ruta).write_text("x")


class TestHayCodigo(unittest.TestCase):
    def caso(self, *rutas: str) -> tuple[int, str]:
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            crea(carpeta, *rutas)
            r = ejecuta("hay_codigo.sh", carpeta)
            salida = (carpeta / "salida.txt").read_text() if (carpeta / "salida.txt").exists() else ""
            return r.returncode, salida

    WRAPPER = ("android/gradlew", "android/gradle/wrapper/gradle-wrapper.properties")

    def test_nothing_yet_skips_both(self):
        self.assertEqual(self.caso(), (0, "js=false\nandroid=false\n"))

    def test_the_whole_app_runs_both(self):
        self.assertEqual(self.caso("package.json", "package-lock.json", *self.WRAPPER),
                         (0, "js=true\nandroid=true\n"))

    def test_package_without_lockfile_fails(self):
        self.assertEqual(self.caso("package.json")[0], 1)

    def test_lockfile_without_package_fails(self):
        self.assertEqual(self.caso("package-lock.json")[0], 1)

    def test_android_without_wrapper_fails(self):
        self.assertEqual(self.caso("package.json", "package-lock.json", "android/build.gradle")[0], 1)

    def test_android_without_npm_fails(self):
        self.assertEqual(self.caso(*self.WRAPPER)[0], 1)


class TestSinMaterialDeFirma(unittest.TestCase):
    def repo(self, carpeta: Path) -> None:
        for orden in (["init", "-q"], ["config", "user.email", "t@example.com"], ["config", "user.name", "t"],
                      ["config", "commit.gpgsign", "false"]):
            subprocess.run(["git", *orden], cwd=carpeta, check=True)

    def commit(self, carpeta: Path, ruta: str, borrar: bool = False) -> None:
        if borrar:
            subprocess.run(["git", "rm", "-q", ruta], cwd=carpeta, check=True)
        else:
            crea(carpeta, ruta)
            subprocess.run(["git", "add", ruta], cwd=carpeta, check=True)
        subprocess.run(["git", "commit", "-qm", ruta], cwd=carpeta, check=True)

    def falla_con(self, ruta: str, borrado_despues: bool = False) -> int:
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.commit(carpeta, "README.md")
            self.commit(carpeta, ruta)
            if borrado_despues:
                self.commit(carpeta, ruta, borrar=True)
            return ejecuta("sin_material_de_firma.py", carpeta).returncode

    def test_clean_repository_passes(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.commit(carpeta, "README.md")
            self.assertEqual(ejecuta("sin_material_de_firma.py", carpeta).returncode, 0)

    def test_every_kind_of_key_fails(self):
        for ruta in ("android/upload.jks", "release.keystore", "AuthKey_X.p8", "cert.p12", "output.pepk",
                     "key.pem", "App.mobileprovision", "android/keystore.properties", "android/key.properties",
                     "play-service-account.json", "secrets/my_service_account.json",
                     "play-store-credentials.json", "fastlane/api.json"):
            with self.subTest(ruta=ruta):
                self.assertEqual(self.falla_con(ruta), 1)

    def test_a_key_deleted_later_still_fails(self):
        self.assertEqual(self.falla_con("android/upload.jks", borrado_despues=True), 1)

    def test_a_key_added_in_a_merge_and_deleted_later_fails(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.commit(carpeta, "README.md")
            subprocess.run(["git", "checkout", "-qb", "rama"], cwd=carpeta, check=True)
            self.commit(carpeta, "a.txt")
            subprocess.run(["git", "checkout", "-q", "-"], cwd=carpeta, check=True)
            self.commit(carpeta, "b.txt")
            # The key only enters in the merge commit itself
            subprocess.run(["git", "merge", "-q", "--no-commit", "--no-ff", "rama"], cwd=carpeta, check=True)
            crea(carpeta, "upload.jks")
            subprocess.run(["git", "add", "upload.jks"], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "merge"], cwd=carpeta, check=True)
            # ...and leaves in another merge: no ordinary commit ever names it
            subprocess.run(["git", "checkout", "-qb", "otra"], cwd=carpeta, check=True)
            self.commit(carpeta, "c.txt")
            subprocess.run(["git", "checkout", "-q", "-"], cwd=carpeta, check=True)
            self.commit(carpeta, "d.txt")
            subprocess.run(["git", "merge", "-q", "--no-commit", "--no-ff", "otra"], cwd=carpeta, check=True)
            subprocess.run(["git", "rm", "-q", "upload.jks"], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "merge 2"], cwd=carpeta, check=True)
            self.assertEqual(ejecuta("sin_material_de_firma.py", carpeta).returncode, 1)

    def test_a_service_account_key_with_a_generated_name_fails(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            (carpeta / "api-6481-xyz.json").write_text('{"type": "service_account", "private_key": "x"}')
            subprocess.run(["git", "add", "."], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "clave"], cwd=carpeta, check=True)
            self.assertEqual(ejecuta("sin_material_de_firma.py", carpeta).returncode, 1)

    def test_an_ordinary_json_passes(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            (carpeta / "capacitor.config.json").write_text('{"appId": "com.comebackgolf.app"}')
            subprocess.run(["git", "add", "."], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "config"], cwd=carpeta, check=True)
            self.assertEqual(ejecuta("sin_material_de_firma.py", carpeta).returncode, 0)

    def test_service_account_metadata_without_a_private_key_passes(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            (carpeta / "cuenta.json").write_text('{"type": "service_account", "client_email": "x@example.com"}')
            subprocess.run(["git", "add", "."], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "metadata"], cwd=carpeta, check=True)
            self.assertEqual(ejecuta("sin_material_de_firma.py", carpeta).returncode, 0)

    def test_outside_a_repository_it_fails_instead_of_passing(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertNotEqual(ejecuta("sin_material_de_firma.py", Path(d)).returncode, 0)

    def guarda(self, carpeta: Path) -> int:
        return ejecuta("sin_material_de_firma.py", carpeta).returncode

    def con_fichero(self, carpeta: Path, ruta: str, contenido: str) -> None:
        (carpeta / ruta).parent.mkdir(parents=True, exist_ok=True)
        (carpeta / ruta).write_text(contenido, encoding="utf-8")
        subprocess.run(["git", "add", "--", ruta], cwd=carpeta, check=True)
        subprocess.run(["git", "commit", "-qm", "x"], cwd=carpeta, check=True)

    def test_a_key_with_an_unusual_name_fails(self):
        # git quotes such names unless -z is used: «"clé.jks"» would not end in .jks
        for ruta in ("clé.jks", "dir con espacios/upload.keystore", "a\tb.jks"):
            with self.subTest(ruta=ruta), tempfile.TemporaryDirectory() as d:
                carpeta = Path(d)
                self.repo(carpeta)
                self.con_fichero(carpeta, ruta, "x")
                self.assertEqual(self.guarda(carpeta), 1)

    def test_a_service_account_key_with_spaces_in_its_json_fails(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.con_fichero(carpeta, "api-1.json", '{"type" : "service_account" ,\n "private_key" : "x"}')
            self.assertEqual(self.guarda(carpeta), 1)

    def test_a_deleted_service_account_key_with_a_generated_name_fails(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.con_fichero(carpeta, "android/api-6481-xyz.json", '{"type": "service_account", "private_key": "x"}')
            subprocess.run(["git", "rm", "-q", "android/api-6481-xyz.json"], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "fuera"], cwd=carpeta, check=True)
            self.assertEqual(self.guarda(carpeta), 1)

    def test_a_service_account_key_in_another_branch_fails(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.commit(carpeta, "README.md")
            subprocess.run(["git", "checkout", "-qb", "otra"], cwd=carpeta, check=True)
            self.con_fichero(carpeta, "k.json", '{"type": "service_account", "private_key": "x"}')
            subprocess.run(["git", "checkout", "-q", "-"], cwd=carpeta, check=True)
            self.assertEqual(self.guarda(carpeta), 1)

    def test_a_renamed_service_account_key_fails(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.con_fichero(carpeta, "uno.json", '{"type": "service_account", "private_key": "x"}')
            subprocess.run(["git", "mv", "uno.json", "dos.json"], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "mv"], cwd=carpeta, check=True)
            subprocess.run(["git", "rm", "-q", "dos.json"], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "fuera"], cwd=carpeta, check=True)
            self.assertEqual(self.guarda(carpeta), 1)

    def test_a_staged_key_with_an_unusual_name_fails_before_its_commit(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.commit(carpeta, "README.md")
            crea(carpeta, "clé.jks")
            subprocess.run(["git", "add", "--", "clé.jks"], cwd=carpeta, check=True)
            self.assertEqual(self.guarda(carpeta), 1)

    def test_a_key_renamed_from_txt_to_json_and_deleted_fails(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.con_fichero(carpeta, "notas.txt", '{"type": "service_account", "private_key": "x"}')
            subprocess.run(["git", "mv", "notas.txt", "clave.json"], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "mv"], cwd=carpeta, check=True)
            subprocess.run(["git", "rm", "-q", "clave.json"], cwd=carpeta, check=True)
            subprocess.run(["git", "commit", "-qm", "fuera"], cwd=carpeta, check=True)
            self.assertEqual(self.guarda(carpeta), 1)

    def test_a_private_key_that_is_not_a_service_account_passes_this_check(self):
        # Not a Play key: gitleaks and TruffleHog look at private keys in general
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.con_fichero(carpeta, "otra.json", '{"type": "authorized_user", "private_key": "x"}')
            self.assertEqual(self.guarda(carpeta), 0)

    def test_ordinary_and_invalid_json_pass(self):
        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            self.repo(carpeta)
            self.con_fichero(carpeta, "a.json", '["service_account", "private_key"]')
            self.con_fichero(carpeta, "b.json", "{not json")
            self.con_fichero(carpeta, "c.json", '{"type": "service_account", "private_key": ""}')
            self.assertEqual(self.guarda(carpeta), 0)

    def test_ordinary_files_pass(self):
        for ruta in ("package.json", "android/gradle.properties", "capacitor.config.json"):
            with self.subTest(ruta=ruta):
                self.assertEqual(self.falla_con(ruta), 0)


if __name__ == "__main__":
    unittest.main()
