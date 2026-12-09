#!/usr/bin/env python3
"""Lista textos en español que todavía no pasan por tr()/L().

Uso: python3 scripts/find_untranslated.py [carpeta o archivo ...]
Heurística: literales con letras y (espacio, tilde/ñ/¿/¡ o una palabra en
mayúscula inicial) que no están dentro de tr(…)/L(…), ni en logs, claves,
URLs, rutas o anotaciones. Puede dar falsos positivos (claves que se guardan,
textos que van a la IA o al servidor): esos NO se traducen.
"""
import os, re, sys

ROOT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "java", "app", "monavi")
LIT = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
SKIP_LINE = re.compile(r'^\s*(//|\*|/\*|import |package |@)|Log\.[dewiv]\(|println\(|const val [A-Z_]+ = "|Regex\(|\.toRegex|error\(|require\(|check\(|TODO\(')
SPANISH = re.compile(r'[áéíóúñÁÉÍÓÚÑ¿¡]|\b(de|la|el|los|las|tu|tus|que|para|con|por|en|un|una|no|sin|más|ya|se|al|del|lo|es|y|o)\b', re.I)

def wrapped(line, start):
    before = line[:start]
    # dentro de tr( o L( abiertos sin cerrar antes del literal
    for fn in ("tr(", "L("):
        i = before.rfind(fn)
        if i >= 0 and (i == 0 or not before[i-1].isalnum()) and before.count("(", i) > before.count(")", i):
            return True
    return False

def candidates(path):
    out = []
    in_block = False
    with open(path, encoding="utf-8") as f:
        for n, line in enumerate(f, 1):
            s = line.strip()
            if s.startswith("/*"): in_block = True
            if in_block:
                if "*/" in s: in_block = False
                continue
            if SKIP_LINE.search(line): continue
            code = line.split(" //")[0]
            for m in LIT.finditer(code):
                text = m.group(1)
                plain = re.sub(r'\$\{[^}]*\}|\$[a-zA-Z_]\w*|\\.', ' ', text)
                if not re.search(r'[A-Za-zÁÉÍÓÚáéíóúñÑ]{2}', plain): continue
                if re.match(r'^(https?:|monavi:|mailto:|[a-z0-9_.\-/]+$|[A-Z0-9_]+$)', text): continue
                if not (" " in plain.strip() or SPANISH.search(plain) or re.match(r'^[A-ZÁÉÍÓÚ][a-záéíóúñ]+$', plain.strip())):
                    continue
                if wrapped(code, m.start()): continue
                out.append((n, text))
    return out

def main():
    targets = sys.argv[1:] or [ROOT]
    total = 0
    for t in targets:
        files = [t] if t.endswith(".kt") else [os.path.join(d, f) for d, _, fs in os.walk(t) for f in fs if f.endswith(".kt")]
        for p in sorted(files):
            c = candidates(p)
            if not c: continue
            total += len(c)
            print(f"\n{os.path.relpath(p)}  ({len(c)})")
            for n, text in c:
                print(f"  {n}: \"{text}\"")
    print(f"\nTotal: {total}", file=sys.stderr)

if __name__ == "__main__":
    main()
