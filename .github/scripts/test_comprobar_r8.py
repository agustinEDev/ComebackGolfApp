"""
Tests of comprobar_r8.py: after the release build, R8 kept our plugins with their names
and the bridge's postMessage. Standard library only:

  python3 -m unittest discover -s .github/scripts -p "test_*.py"
"""

import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parent / "comprobar_r8.py"

MAPPING_BUENO = """\
# compiler: R8
com.comebackgolf.app.AvisosDelMovilPlugin -> com.comebackgolf.app.AvisosDelMovilPlugin:
    void pide(com.getcapacitor.PluginCall) -> pide
com.comebackgolf.app.CompartirDelMovilPlugin -> com.comebackgolf.app.CompartirDelMovilPlugin:
com.comebackgolf.app.VueltaAlSitio -> com.comebackgolf.app.d1:
com.getcapacitor.MessageHandler -> com.getcapacitor.x:
    com.getcapacitor.Bridge bridge -> a
    1:11:void callPluginMethod(java.lang.String):148:148 -> a
"""
SEEDS_BUENO = """\
com.comebackgolf.app.AvisosDelMovilPlugin
com.comebackgolf.app.AvisosDelMovilPlugin: void pide(com.getcapacitor.PluginCall)
com.comebackgolf.app.CompartirDelMovilPlugin
com.getcapacitor.MessageHandler: void postMessage(java.lang.String)
"""


def comprueba(mapping: str, seeds: str, plugins=("AvisosDelMovilPlugin", "CompartirDelMovilPlugin")):
    with tempfile.TemporaryDirectory() as carpeta:
        raiz = Path(carpeta)
        salida = raiz / "mapping" / "release"
        salida.mkdir(parents=True)
        if mapping is not None:
            (salida / "mapping.txt").write_text(mapping)
        if seeds is not None:
            (salida / "seeds.txt").write_text(seeds)
        paquete = raiz / "java"
        paquete.mkdir()
        for plugin in plugins:
            (paquete / f"{plugin}.java").write_text("class X {}")
        (paquete / "VueltaAlSitio.java").write_text("class X {}")
        return subprocess.run(
            ["python3", str(SCRIPT), str(salida), str(paquete)], capture_output=True, text=True
        )


class TestComprobarR8(unittest.TestCase):
    def test_passes_when_the_plugins_and_postmessage_are_kept(self):
        r = comprueba(MAPPING_BUENO, SEEDS_BUENO)
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)

    def test_another_class_inlined_into_the_bridge_does_not_count(self):
        inlined = MAPPING_BUENO + (
            "    137:138:void androidx.webkit.internal.JavaScriptReplyProxyImpl.postMessage(java.lang.String):52:52 -> c\n"
        )
        r = comprueba(inlined, SEEDS_BUENO)
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)

    def test_fails_when_a_plugin_is_renamed(self):
        renombrado = MAPPING_BUENO.replace(
            "com.comebackgolf.app.CompartirDelMovilPlugin -> com.comebackgolf.app.CompartirDelMovilPlugin:",
            "com.comebackgolf.app.CompartirDelMovilPlugin -> com.comebackgolf.app.b2:",
        )
        r = comprueba(renombrado, SEEDS_BUENO)
        self.assertNotEqual(r.returncode, 0)
        self.assertIn("CompartirDelMovilPlugin", r.stdout + r.stderr)

    def test_fails_when_a_plugin_is_missing_from_the_build(self):
        sin_el = MAPPING_BUENO.replace(
            "com.comebackgolf.app.CompartirDelMovilPlugin -> com.comebackgolf.app.CompartirDelMovilPlugin:\n", ""
        )
        r = comprueba(sin_el, SEEDS_BUENO)
        self.assertNotEqual(r.returncode, 0)

    def test_fails_when_a_plugin_is_not_kept_by_a_rule(self):
        r = comprueba(MAPPING_BUENO, SEEDS_BUENO.replace("com.comebackgolf.app.CompartirDelMovilPlugin\n", ""))
        self.assertNotEqual(r.returncode, 0)

    def test_fails_when_postmessage_is_not_kept_or_is_renamed(self):
        r = comprueba(MAPPING_BUENO, SEEDS_BUENO.replace(
            "com.getcapacitor.MessageHandler: void postMessage(java.lang.String)\n", ""))
        self.assertNotEqual(r.returncode, 0)
        self.assertIn("postMessage", r.stdout + r.stderr)
        renombrado = MAPPING_BUENO + "    2:3:void postMessage(java.lang.String):60:60 -> b\n"
        r = comprueba(renombrado, SEEDS_BUENO)
        self.assertNotEqual(r.returncode, 0)

    def test_fails_without_the_files_of_r8_or_without_plugins(self):
        self.assertNotEqual(comprueba(None, SEEDS_BUENO).returncode, 0)
        self.assertNotEqual(comprueba(MAPPING_BUENO, None).returncode, 0)
        self.assertNotEqual(comprueba(MAPPING_BUENO, SEEDS_BUENO, plugins=()).returncode, 0)


if __name__ == "__main__":
    unittest.main()
