"""Apply Coco's MIT-licensed 1.1.9 diff on a disposable Lua 5.1.5 build copy."""
from pathlib import Path
import hashlib, re, sys, zipfile
ROOT=Path(__file__).resolve().parents[1]
BASE=ROOT/"Original/1.7.6/t-engine4-src-1.7.6/src/lua"
ARCHIVE=ROOT/"Downloads/qa/LuaCoco-1.1.9.zip"
ZIP_SHA="7c107f7833cf1330aa96f5712eaf3c9b9c4f7b40d7efdb95f1fb467bab356ebc"
CHECKS={
    "lstate.h":"dc64ea7ec74d7c1efaeaf6a9e2257f0b7856a5c988747948af2e76cf079d20fe",
    "lstate.c":"c36d6b9354aaa30b5323b4984f3172783f69e0deb3186c2ef6f16a8281c59c29",
    "ldo.c":"d5942081ba661286327e30e22af5d11a1f4308d1f029a203c342b5f541cfa9b6",
    "lapi.c":"6aa0d9fdd88b13fe46568ad6722ecf44164fb84476cfdf6480cf05b5704935f8",
    "lbaselib.c":"b14c49fae6fa4690662185bf842cb05d87756585d2f5bdd8495251fde83ef331",
}


def digest(b): return hashlib.sha256(b).hexdigest()


def apply_diff(before,hunks,name):
    after=before
    for fragment in re.split(r"(?m)^@@ ",hunks)[1:]:
        header,body=fragment.split("\n",1)
        n,m=map(int,re.fullmatch(r"-\d+,(\d+) \+\d+,(\d+) @@.*",header).groups())
        lines=body.splitlines(keepends=True)
        old=[s[1:] for s in lines if s[:1] in (" ","-")]
        new=[s[1:] for s in lines if s[:1] in (" ","+")]
        if len(old)!=n or len(new)!=m or any(s[:1] not in (" ","+","-") for s in lines):
            raise ValueError(f"{name}: invalid hunk {header}")
        old,new="".join(old),"".join(new)
        if after.count(old)!=1: raise ValueError(f"{name}: missing or ambiguous hunk {header}")
        after=after.replace(old,new,1)
    if before==after: raise ValueError("empty change: "+name)
    return after


def prepare(target):
    target=Path(target).resolve()
    if (ROOT/"Build").resolve() not in target.parents or target.name!="lua-coco":
        raise ValueError("Expected isolated Build/*/lua-coco")
    if digest(ARCHIVE.read_bytes())!=ZIP_SHA: raise ValueError("Coco archive changed")
    with zipfile.ZipFile(ARCHIVE) as z:
        patch=z.read("LuaCoco-1.1.9/lua-5.1.5-coco-1.1.9.patch").decode().replace("\r","")
    raw={p.name:p.read_bytes() for p in BASE.iterdir() if p.suffix in {".c",".h"}}
    for name,key in CHECKS.items():
        if digest(raw[name])!=key: raise ValueError("Review upstream "+name)
    touched=set()
    for part in re.split(r"(?m)^--- ",patch)[1:]:
        _,dst,hunks=part.split("\n",2)
        name=dst.split("\t",1)[0].split("/")[-1]
        if name=="Makefile": continue
        if name in touched or name not in {*CHECKS,"lcoco.h","lcoco.c"}: raise ValueError(name)
        touched.add(name)
        raw[name]=apply_diff(raw.get(name,b"").decode("latin1").replace("\r",""),hunks,name).encode("latin1")
    if touched!={*CHECKS,"lcoco.h","lcoco.c"}: raise ValueError("Missing Coco source")
    # Forward xpcall arguments, retaining the original error handler.
    prior=b'  lua_settop(L, 2);\n  lua_insert(L, 1);  /* put error function under function to be called */\n  status = lua_pcall(L, 0, LUA_MULTRET, 1);'
    new=b'  lua_pushvalue(L, 2);\n  lua_remove(L, 2);\n  lua_insert(L, 1);\n  status = lua_pcall(L, lua_gettop(L)-2, LUA_MULTRET, 1);'
    if raw["lbaselib.c"].count(prior)!=1: raise ValueError("check xpcall context")
    raw["lbaselib.c"]=raw["lbaselib.c"].replace(prior,new)
    target.mkdir(exist_ok=True,parents=True)
    for name,data in raw.items():
        dest=target/name
        if dest.resolve().parent!=target: raise ValueError("redirected file")
        if not dest.exists() or dest.read_bytes()!=data:
            tmp=dest.with_suffix(dest.suffix+".tmp")
            tmp.write_bytes(data)
            tmp.replace(dest)
    return target


if __name__=="__main__": print(prepare(sys.argv[1]))
