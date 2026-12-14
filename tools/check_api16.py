"""Read `dexdump -d` output and list java/javax members that are not in the given android.jar.

A hit is only a crash if that code path runs on an old device: libraries often guard newer calls.
"""
import collections
import functools
import re
import subprocess
import sys
import zipfile

jar = sys.argv[1]
classes = {n[:-6] for n in zipfile.ZipFile(jar).namelist() if n.endswith(".class")}


@functools.lru_cache(maxsize=None)
def members(cls):
    """Names of the fields and methods of cls, including inherited ones."""
    out = subprocess.run(["javap", "-s", "-p", "-classpath", jar, cls.replace("/", ".")],
                         capture_output=True, text=True).stdout
    lines = out.splitlines()
    found = set()
    for decl, desc in zip(lines, lines[1:]):
        desc = desc.strip()
        if desc.startswith("descriptor: "):
            desc = desc[len("descriptor: "):]
            head = decl.split("(")[0].rstrip(";").split()[-1]
            if desc.startswith("(") and head.replace(".", "/") == cls:
                head = "<init>"
            found.add((head, desc))
    header = next((l for l in lines if l.endswith("{")), "")
    header = re.sub(r"<[^<>]*>", "", re.sub(r"<[^<>]*>", "", header))
    for parent in re.findall(r"(?:extends|implements|,)\s+([\w.$]+)", header) + ["java.lang.Object"]:
        parent = parent.replace(".", "/")
        if parent != cls and parent in classes:
            found |= members(parent)
    return frozenset(found)


ref = re.compile(r"L(javax?/[\w/$]+);\.([\w<>$]+):(\S+) // (?:method|field)@")
caller = None
missing = collections.defaultdict(set)
for line in sys.stdin:
    if "|[" in line:
        caller = line.rsplit("] ", 1)[-1].split(":")[0].strip()
    m = ref.search(line)
    if m:
        cls, name, desc = m.groups()
        if cls not in classes:
            missing[cls].add(caller)
        elif (name, desc) not in members(cls):
            missing[f"{cls}.{name}{desc}"].add(caller)

for item, callers in sorted(missing.items()):
    print(f"{item}\n    used by {', '.join(sorted(str(c) for c in callers)[:4])}")
print(f"{len(missing)} references missing on API 16")
