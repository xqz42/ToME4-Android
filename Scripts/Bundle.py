"""Keep the standalone APK limited to the Android runtime, UI and signed inventories."""
from pathlib import Path
from zipfile import ZipFile, ZIP_STORED

work = Path("Build/app")
with ZipFile(work/"base.apk", "a", compression=ZIP_STORED, allowZip64=False) as apk:
    allowed = {"AndroidManifest.xml", "resources.arsc", "res/drawable/mark.xml", "res/raw/controls.txt", "res/raw/controls_en.txt", "res/raw/controls_ja.txt",
               "res/raw/dlc.tsv"}
    if set(apk.namelist()) != allowed or len(apk.namelist()) != len(allowed):
        raise RuntimeError("Unexpected APK resources " + repr(allowed.symmetric_difference(apk.namelist())))
    for file in ("LICENSE.txt","NOTICE.txt"):
        apk.write(work/file,"META-INF/commons-compress/"+file)
    apk.write(work/"classes.dex", "classes.dex")
    for name in ("libGL.so", "libSDL2.so", "libmain.so"):
        apk.write(work/"lib"/name, "lib/arm64-v8a/"+name)
    for name in ("upstream.tsv", "resource-pack.tsv"):
        apk.write(work/name, "assets/"+name)
