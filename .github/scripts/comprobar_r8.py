"""
After the release build: R8 kept every plugin of the app with its name, and the
bridge's postMessage (Capacitor's MessageHandler, called from the page by name).

The bridge finds a plugin by its class and calls its methods by the names the web app
sends; a renamed or removed one fails only at run time, in the release build. R8
writes what its rules kept (seeds.txt) and every renaming (mapping.txt); a member it
does not rename has no line of its own in the mapping.

  python3 .github/scripts/comprobar_r8.py <R8 output folder> <folder of the app's Java>
"""

import re
import sys
from pathlib import Path

PAQUETE = "com.comebackgolf.app"
PUENTE = "com.getcapacitor.MessageHandler"
POST_MESSAGE = "void postMessage(java.lang.String)"


def bloque_de(mapping: str, clase: str) -> str:
    """The member lines of a class in the mapping, or '' if it is not there."""
    m = re.search(rf"^{re.escape(clase)} -> [^\n]*:\n((?:[ #][^\n]*\n)*)", mapping, re.M)
    return m.group(1) if m else ""


def problemas(salida: Path, paquete: Path) -> list:
    mapping_txt, seeds_txt = salida / "mapping.txt", salida / "seeds.txt"
    if not mapping_txt.is_file() or not seeds_txt.is_file():
        return [f"No mapping.txt or seeds.txt in {salida}: was the release built with R8?"]
    mapping = mapping_txt.read_text(encoding="utf-8")
    seeds = set(seeds_txt.read_text(encoding="utf-8").splitlines())
    plugins = sorted(p.stem for p in paquete.glob("*Plugin.java"))
    if not plugins:
        return [f"No *Plugin.java in {paquete}"]
    errores = []
    for plugin in plugins:
        clase = f"{PAQUETE}.{plugin}"
        if not re.search(rf"^{re.escape(clase)} -> {re.escape(clase)}:$", mapping, re.M):
            errores.append(f"{clase} was renamed or removed by R8")
        if clase not in seeds:
            errores.append(f"{clase} is not kept by a rule")
    if f"{PUENTE}: {POST_MESSAGE}" not in seeds:
        errores.append(f"{PUENTE}.postMessage is not kept by a rule")
    # Its own method, not another class's inlined into it (written with its class)
    propio = r"^\s+(?:\d+:\d+:)?void postMessage\(java\.lang\.String\)(?::\d+){0,2} -> (?!postMessage$)\S+$"
    if re.search(propio, bloque_de(mapping, PUENTE), re.M):
        errores.append(f"{PUENTE}.postMessage was renamed by R8")
    return errores


def main(argv: list) -> int:
    if len(argv) != 3:
        print(__doc__.strip().splitlines()[-1].strip(), file=sys.stderr)
        return 2
    errores = problemas(Path(argv[1]), Path(argv[2]))
    for error in errores:
        print(f"::error::{error}")
    if not errores:
        print("R8 kept every plugin of the app and the bridge's postMessage")
    return 1 if errores else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
