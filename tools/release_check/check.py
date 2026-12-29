"""Checks a built APK against the rules that a machine can check. Prints a table; exits with 1 when something is wrong that is not in known.txt.

    python3 check.py app-debug.apk path/to/aapt2
"""
import os, re, struct, subprocess, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
# Google Play, from 31 August 2026: https://support.google.com/googleplay/android-developer/answer/11926878
TARGET = 36
# Every permission here has a reason that a parent can read in the app. A library that adds one is noticed.
PERMISSIONS = {"RECORD_AUDIO": "answers by voice", "INTERNET": "the optional maths teacher server", "POST_NOTIFICATIONS": "news about assignments"}
MAX_MB = 150
# Other people's work that is in the app needs its credits in the app too.
CREDITED = ["assets/kannada_ear/", "assets/kannada_voice/"]


def page_size_ok(data):
    """Android on phones with 16 KB memory pages loads a 64-bit library only when its parts are aligned to 16 KB."""
    at = struct.unpack_from("<Q", data, 32)[0]; size, count = struct.unpack_from("<HH", data, 54)
    return all(struct.unpack_from("<Q", data, at + i * size + 48)[0] >= 0x4000 for i in range(count) if struct.unpack_from("<I", data, at + i * size)[0] == 1)


def start_ok(z, info):
    """A library that is stored as it is has to begin at a multiple of 16 KB in the APK."""
    if info.compress_type != zipfile.ZIP_STORED: return True
    z.fp.seek(info.header_offset + 26); name, extra = struct.unpack("<HH", z.fp.read(4))
    return (info.header_offset + 30 + name + extra) % 0x4000 == 0


def look(apk, badging):
    found = {}
    get = lambda p: (re.search(p, badging) or [None, ""])[1]
    app, target = get(r"package: name='([^']+)'"), int(get(r"targetSdkVersion:'(\d+)'") or 0)
    if app.startswith("com.example"): found["app-id"] = f"The app ID is {app}. Google Play refuses com.example."
    if target < TARGET: found["target"] = f"The app targets Android API {target}. Google Play wants {TARGET}."
    for p in re.findall(r"uses-permission: name='([^']+)'", badging):
        name = p.rsplit(".", 1)[-1]
        if name not in PERMISSIONS and not p.startswith(app + "."): found["permission " + name] = f"The app asks for {p}, and nobody has said why."
    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
        for n in names:
            if re.match(r"lib/(arm64-v8a|x86_64)/.*\.so$", n) and not (page_size_ok(z.read(n)) and start_ok(z, z.getinfo(n))): found["16kb " + os.path.basename(n)] = f"{n} is not made for phones with 16 KB memory pages."
        for d in CREDITED:
            if any(n.startswith(d) for n in names) and d + "NOTICE.txt" not in names: found["notice " + d] = f"{d} has no NOTICE.txt."
    mb = os.path.getsize(apk) / 1e6
    if mb > MAX_MB: found["size"] = f"The app has {mb:.0f} MB, more than {MAX_MB}."
    return found, f"{app}, target {target}, {mb:.0f} MB"


def main():
    apk, aapt = sys.argv[1:3]
    found, what = look(apk, subprocess.run([aapt, "dump", "badging", apk], capture_output=True, text=True, check=True).stdout)
    known = {l.split("#")[0].strip() for l in open(os.path.join(HERE, "known.txt"), encoding="utf-8")} - {""}
    print(f"## Release check\n\n{what}\n\n| | Check | What |\n|---|---|---|")
    for k, v in sorted(found.items()): print(f"| {'open' if k in known else '**NEW**'} | {k} | {v} |")
    for k in sorted(known - set(found)): print(f"| fixed | {k} | Take it out of known.txt. |")
    new = set(found) - known
    print(f"\nReady for Google Play: {'no' if found else 'this check found nothing against it; see docs/RELEASE_CHECKLIST.md for the rest'}")
    for k in sorted(new): print(f"::error::Release check: {found[k]}", file=sys.stderr)
    sys.exit(1 if new or known - set(found) else 0)


if __name__ == "__main__": main()
