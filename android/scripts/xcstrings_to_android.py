#!/usr/bin/env python3
"""Genera app/src/main/assets/i18n/en.json desde el catálogo de iOS.

iOS (MonAvi/Resources/Localizable.xcstrings) tiene el español como idioma de
origen: la llave ES el texto en español y "en" su traducción. Android usa las
mismas llaves con tr("…") (core/i18n/L10n.kt), así que basta copiar el mapa
español -> inglés. Los textos que solo existen en Android van a mano en
assets/i18n/en-android.json.

Uso (desde android/):  python3 scripts/xcstrings_to_android.py
"""
import json
import pathlib

here = pathlib.Path(__file__).resolve().parent
src = here.parent.parent / "MonAvi" / "Resources" / "Localizable.xcstrings"
out = here.parent / "app" / "src" / "main" / "assets" / "i18n" / "en.json"

catalog = json.loads(src.read_text(encoding="utf-8"))
table = {}
for key, entry in catalog["strings"].items():
    unit = entry.get("localizations", {}).get("en", {}).get("stringUnit")
    if unit and unit.get("value") is not None:
        table[key] = unit["value"]

out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(table, ensure_ascii=False, indent=1, sort_keys=True) + "\n", encoding="utf-8")
print(f"{len(table)} textos -> {out.relative_to(here.parent)}")
