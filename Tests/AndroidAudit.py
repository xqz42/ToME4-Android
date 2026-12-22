"""Run after Scripts/Env.ps1. Check the actual packaged native code against NDK API 24."""
from pathlib import Path
import os, re, struct, subprocess, sys, tempfile, zipfile

def check(ok, reason):
    if not ok:
        raise SystemExit(reason)

def read(*args):
    return subprocess.check_output(args, encoding="utf8", errors="replace")

apk = sys.argv[1]
meta = read("aapt2", "dump", "badging", apk)
for marker in ("compileSdkVersion='37'", "minSdkVersion:'24'", "targetSdkVersion:'37'"):
    check(marker in meta, marker)
sdk = Path(os.environ["ANDROID_NDK_HOME"])/"toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/lib/aarch64-linux-android/24"
with zipfile.ZipFile(apk) as z, tempfile.TemporaryDirectory() as work:
    libs = {}
    for entry in z.infolist():
        if not entry.filename.endswith(".so"):
            continue
        name = Path(entry.filename).name
        check(entry.filename == "lib/arm64-v8a/"+name and name not in libs, name)
        data = z.read(entry)
        check(data[:6]==b"\x7fELF\x02\x01" and struct.unpack_from("<H",data,18)[0]==183, name)
        off = struct.unpack_from("<Q",data,32)[0]
        size, count = struct.unpack_from("<HH",data,54)
        loads = 0
        for i in range(count):
            kind, _, pos, addr, _, _, _, align = struct.unpack_from("<IIQQQQQQ",data,off+i*size)
            if kind == 1:
                loads += 1
                check(align >= 16384 and (pos-addr)%16384==0, name+" PT_LOAD alignment")
        check(loads, name+" missing PT_LOAD")
        libs[name] = Path(work)/name
        libs[name].write_bytes(data)
        print(name, loads, "LOAD segments aligned")
    check(set(libs)=={"libGL.so","libmain.so","libSDL2.so"}, "native library set")
    for name, path in libs.items():
        deps = re.findall(r"NEEDED.*?\[(.*?)\]",read("llvm-readelf","-d",path))
        files = [libs.get(dep, sdk/dep) for dep in deps]
        def symbols(*args):
            return {l.split()[-1].split("@")[0] for l in read("llvm-nm","-D",*args).splitlines() if l.strip() and not l.endswith(":")}
        required = symbols("--undefined-only","--no-weak",path)
        supplied = symbols("--defined-only",*files)
        check(not required-supplied, name+" API 24 unresolved: "+str(sorted(required-supplied)))
        print(name, len(required), "strong imports covered by direct dependencies")
