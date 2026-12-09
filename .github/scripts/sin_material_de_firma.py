"""
Fails if signing material was ever committed, in the current tree or in any commit of
the history (every branch, merge commits included):

- by name: the Android upload or app signing key, its export for Play, Apple keys and
  profiles, signing properties files, and Play service account keys with a telling name;
- by content: any JSON file, current or historical, that is a Google service account
  key (`"type": "service_account"` with a `private_key`), whatever its name. The key
  Google Cloud downloads is called something like `api-6481-abc.json`.

Whoever has one of them can publish updates as Comeback Golf: if one shows up here,
rotate it first, then remove it. Path names are read raw (NUL-delimited), so unusual
characters cannot hide a file, and a failing git fails the check instead of passing it.

Usage: python3 .github/scripts/sin_material_de_firma.py   (from the root, full history)
Exit: 0 nothing found · 1 signing material found (listed) · 2 git failed
"""

import json
import re
import subprocess
import sys

PATRON = re.compile(
    r"\.(jks|keystore|p8|p12|pepk|pem|mobileprovision)$"
    r"|(^|/)(keystore|key|signing)\.properties$"
    r"|(^|/)[^/]*service[-_]account[^/]*\.json$"
    r"|(^|/)play[^/]*credentials[^/]*\.json$"
    r"|(^|/)fastlane/[^/]*\.json$",
    re.IGNORECASE,
)
SIN_BLOB = "0" * 40


class GitFallo(Exception):
    pass


def git(*argumentos: str) -> bytes:
    resultado = subprocess.run(["git", *argumentos], capture_output=True)
    if resultado.returncode != 0:
        raise GitFallo(f"git {' '.join(argumentos)}: {resultado.stderr.decode(errors='replace').strip()}")
    return resultado.stdout


def rutas_del_arbol_y_del_historial() -> set[str]:
    rutas = set(git("ls-files", "-z").split(b"\0"))
    rutas |= set(git("log", "--all", "-m", "--name-only", "-z", "--format=").split(b"\0"))
    return {r.decode("utf-8", errors="surrogateescape") for r in rutas if r.strip(b"\0\n")}


def blobs_json() -> dict[str, str]:
    """{blob: path} of every JSON file in the tree and in the history."""
    blobs: dict[str, str] = {}
    # Current tree: "<mode> <blob> <stage>\t<path>\0"
    for entrada in git("ls-files", "-z", "-s").split(b"\0"):
        if b"\t" in entrada:
            cabecera, ruta = entrada.split(b"\t", 1)
            if ruta.lower().endswith(b".json"):
                blobs[cabecera.split()[1].decode()] = ruta.decode(errors="surrogateescape")
    # History: raw diffs, ":<mode> <mode> <blob> <blob> <status>\0<path>\0[<path>\0]"
    trozos = git("log", "--all", "-m", "--raw", "-z", "--no-abbrev", "--format=").split(b"\0")
    i = 0
    while i < len(trozos):
        trozo = trozos[i].lstrip(b"\n")
        if not trozo.startswith(b":"):
            i += 1
            continue
        campos = trozo[1:].split()
        estado = campos[4].decode()
        rutas = trozos[i + 1 : i + (3 if estado[0] in "RC" else 2)]
        i += 3 if estado[0] in "RC" else 2
        # The new content is enough: with -m every blob is new in the commit that adds
        # it, deletions included (they were added before)
        blob = campos[3].decode()
        for ruta in rutas:
            if blob != SIN_BLOB and ruta.lower().endswith(b".json"):
                blobs[blob] = ruta.decode(errors="surrogateescape")
    return blobs


def es_clave_de_cuenta_de_servicio(contenido: bytes) -> bool:
    try:
        datos = json.loads(contenido)
    except (ValueError, UnicodeDecodeError):
        return False
    return isinstance(datos, dict) and datos.get("type") == "service_account" and bool(datos.get("private_key"))


def encontrados() -> list[str]:
    hallados = {ruta for ruta in rutas_del_arbol_y_del_historial() if PATRON.search(ruta)}
    for blob, ruta in blobs_json().items():
        if es_clave_de_cuenta_de_servicio(git("cat-file", "blob", blob)):
            hallados.add(f"{ruta} (service account key, blob {blob[:12]})")
    return sorted(hallados)


def main() -> int:
    try:
        hallados = encontrados()
    except GitFallo as error:
        print(f"::error::The signing material guard could not read the repository: {error}")
        return 2
    if hallados:
        print("::error::Signing material is or was tracked by git. Rotate the key, then remove it:")
        print("\n".join(hallados))
        return 1
    print("No signing material in the tree or the history")
    return 0


if __name__ == "__main__":
    sys.exit(main())
