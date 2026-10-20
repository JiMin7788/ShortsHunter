"""Generate a stub R.kt from app/src/main/res so android-tier sources compile with bare kotlinc.
Usage: python3 gen_r.py <res_dir> <out_file> <package>"""
import os, re, sys

res, out, pkg = sys.argv[1], sys.argv[2], sys.argv[3]
groups = {}
def add(kind, name):
    groups.setdefault(kind, set()).add(re.sub(r"[.\-]", "_", name))

for d in sorted(os.listdir(res)):
    path = os.path.join(res, d)
    kind = d.split("-")[0]
    for f in sorted(os.listdir(path)):
        if kind == "values":
            text = open(os.path.join(path, f), encoding="utf-8").read()
            for tag, name in re.findall(r'<(string|color|dimen|bool|integer|plurals|string-array|style)\s+name="([^"]+)"', text):
                add({"string-array": "array"}.get(tag, tag), name)
        else:
            add(kind, os.path.splitext(f)[0])

n = 0x7f000000
lines = [f"package {pkg}", "", "@Suppress(\"ClassName\")", "object R {"]
for kind in sorted(groups):
    lines.append(f"    object {kind} {{")
    for name in sorted(groups[kind]):
        n += 1
        lines.append(f"        const val {name}: Int = {n}")
    lines.append("    }")
lines.append("}")
os.makedirs(os.path.dirname(out), exist_ok=True)
open(out, "w").write("\n".join(lines) + "\n")
