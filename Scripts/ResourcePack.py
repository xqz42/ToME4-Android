"""Build one immutable, content-addressed game data ZIP shared by compatible APKs."""
import hashlib
from pathlib import Path
import shutil
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo, ZIP_STORED

ROOT = Path(__file__).resolve().parents[1]
def digest(path):
    with path.open("rb") as f:
        h = hashlib.sha256()
        for b in iter(lambda:f.read(1048576),b""): h.update(b)
        return h.hexdigest()

def assets(original):
    for folder in ("game","bootstrap"):
        for file in sorted((original/folder).rglob("*")):
            name=file.relative_to(original).as_posix()
            if file.is_file() and not name.startswith("game/thirdparty/cef3/"):
                yield name,file

WORK = ROOT / "Build/app"
OUT = ROOT / "Output/Resources"
NAME = "resource-pack.tsv"

VERSION = "1.7.6"


def row(checksum, size, name):
    return f"{checksum}\t{size}\t{name}\n".encode("utf8")


def inputs():
    base = {}
    original = ROOT / "Original" / VERSION / ("t-engine4-src-" + VERSION)
    for name, path in assets(original):
        h = digest(path)
        size = path.stat().st_size
        base[name] = (path, size, h)
    base_index = b"".join(row(h, size, name) for name, (_, size, h) in base.items())
    items = base
    if len({p.casefold() for p in items}) != len(items):
        raise ValueError("Duplicate resource path")
    for name in items:
        if (not (name.startswith(("bootstrap/", "game/"))) or
                name.startswith("game/dlcs/") or name.lower().endswith(".teaac") or
                any(p in ("", ".", "..") for p in name.split("/")) or
                any(c in name for c in "\\:\r\t\n")):
            raise ValueError("Forbidden game resource " + name)
    index = b"".join(row(h, size, name) for name, (_, size, h) in items.items())
    if filename(index) != "ToME4-Resources-1.7.6-4f573460f6eb.zip": raise ValueError("Unexpected upstream game content")
    return base_index, index, items


def filename(index):
    return f"ToME4-Resources-{VERSION}-{hashlib.sha256(index).hexdigest()[:12]}.zip"


def verify(path, items):
    with ZipFile(path) as z:
        if z.namelist() != list(items):
            raise ValueError("Resource names or order differ from the signed inventory")
        for info in z.infolist():
            _, size, expected = items[info.filename]
            if info.compress_type != ZIP_STORED or info.file_size != size or info.flag_bits & 9:
                raise ValueError("Unexpected resource header " + info.filename)
            with z.open(info) as data:
                h = hashlib.sha256()
                for block in iter(lambda: data.read(1048576), b""):
                    h.update(block)
                if h.hexdigest() != expected:
                    raise ValueError("Changed resource " + info.filename)


def build():
    base, index, items = inputs()
    OUT.mkdir(exist_ok=True, parents=True)
    WORK.mkdir(exist_ok=True, parents=True)
    name = filename(index)
    target = OUT / name
    receipt = target.with_suffix(".zip.sha256")
    if target.exists():
        print("Reuse", name)
        verify(target, items)
        h = digest(target)
    else:
        with TemporaryDirectory(dir=OUT) as temp:
            new = Path(temp) / name
            with ZipFile(new, "x", allowZip64=False) as pack:
                for key, (source, size, _) in items.items():
                    entry = ZipInfo(key)
                    entry.create_system = 0
                    entry.external_attr = 32
                    entry.file_size = size
                    src = source.open("rb")
                    with src, pack.open(entry, "w") as dst:
                        shutil.copyfileobj(src, dst, 1048576)
            verify(new, items)
            h = digest(new)
            if receipt.exists() and receipt.read_text("ascii").strip() != f"{h}  {name}":
                raise ValueError("Retained checksum differs")
            new.rename(target)
    if receipt.exists():
        if receipt.read_text("ascii").strip() != f"{h}  {name}":
            raise ValueError("Resource archive mismatch, prior release not overwritten")
    else:
        receipt.write_bytes(f"{h}  {name}\n".encode("ascii"))
    (WORK / NAME).write_bytes(row(h, target.stat().st_size, name) + index)
    (WORK / "upstream.tsv").write_bytes(base)
    print(len(items), "game resources", name, target.stat().st_size, h)


if __name__ == "__main__":
    build()
