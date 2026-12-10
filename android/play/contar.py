#!/usr/bin/env python3
"""Cuenta los caracteres de cada bloque de código de ficha.md (como Play Console:
letras, espacios y saltos de línea; sin el salto final del bloque).

Uso: python3 android/play/contar.py [archivo.md]
"""
import pathlib
import re
import sys

path = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else pathlib.Path(__file__).with_name("ficha.md"))
text = path.read_text(encoding="utf-8")

heading = ""
limit = None
for part in re.split(r"(^```[^\n]*\n.*?^```$)", text, flags=re.S | re.M):
    if part.startswith("```"):
        body = part.split("\n", 1)[1].rsplit("\n```", 1)[0]
        n = len(body)
        warn = "  <-- PASA EL LÍMITE" if limit and n > limit else ""
        first = body.splitlines()[0][:50] if body else ""
        print(f"{n:5d}{' de ' + str(limit) if limit else ''}  [{heading}]  {first}{warn}")
        continue
    for line in part.splitlines():
        if line.startswith("#"):
            heading = line.lstrip("# ").strip()
            m = re.search(r"máx\. (\d+)", heading)
            limit = int(m.group(1)) if m else None
