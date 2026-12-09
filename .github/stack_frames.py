"""Lista las funciones con marcos de pila más grandes de un binario arm64.

Lee `otool -tV` (sección de texto con etiquetas) y suma, por función,
los `sub sp, sp, #N` y las sondas `___chkstk_darwin` (x15 * 16).
"""
import re, subprocess, sys

binary = sys.argv[1]
out = subprocess.run(["otool", "-arch", "arm64", "-tV", binary], capture_output=True, text=True).stdout
label = re.compile(r"^(\S+):$")
sub = re.compile(r"\bsub\s+sp, sp, #(0x[0-9a-f]+|\d+)(?:, lsl #12)?")
mov15 = re.compile(r"\bmov\s+x15, #(0x[0-9a-f]+|\d+)")
movk15 = re.compile(r"\bmovk\s+x15, #(0x[0-9a-f]+|\d+), lsl #(\d+)")
sizes = {}
cur, x15 = None, 0
for line in out.splitlines():
    m = label.match(line)
    if m:
        cur, x15 = m.group(1), 0
        sizes[cur] = 0
        continue
    if cur is None:
        continue
    m = sub.search(line)
    if m:
        v = int(m.group(1), 0)
        if "lsl #12" in line:
            v <<= 12
        sizes[cur] += v
        continue
    m = mov15.search(line)
    if m:
        x15 = int(m.group(1), 0)
        continue
    m = movk15.search(line)
    if m:
        x15 |= int(m.group(1), 0) << int(m.group(2))
        continue
    if "___chkstk_darwin" in line and x15:
        sizes[cur] += x15 * 16
        x15 = 0

top = sorted(sizes.items(), key=lambda kv: -kv[1])[:60]
names = [n.lstrip("_") for n, _ in top]
dem = subprocess.run(["xcrun", "swift-demangle", "--simplified", "--compact"], input="\n".join(names), capture_output=True, text=True).stdout.splitlines()
total = sum(sizes.values())
for (n, s), d in zip(top, dem):
    print(f"{s:>9}  {d[:220]}")
print(f"{len(sizes)} funciones")
