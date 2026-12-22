"""Checked LuaJIT 2.1 port of the bundled luajit2/tome.patch. Only supported on a build copy."""
import hashlib
from pathlib import Path

PIN="b82d612fe6d4d9901e63cb9fb9d7ddd201b03180"
CHECKS={
    "lj_load.c":"5cad42007acdaa25f20a57caa666302c1c6301c6dd4f4e3f4661eeafa784279a",
    "lib_package.c":"e166a14efb611216924b2ed3bbf67a4f427cfc6b048f1c91983d530dbf7dc30e",
    "lib_table.c":"0889591a8861e3daed2be051483d1a7c6eb1b0e8ed29302bc302019e51d94235",
}


def checked(src,old,new):
    if src.count(old)!=1: raise ValueError("LuaJIT source drift: "+old[:70])
    return src.replace(old,new)


def apply(root):
    root=Path(root).resolve()
    if (Path(__file__).resolve().parents[1]/"Build").resolve() not in root.parents:
        raise ValueError("Refusing non-build target")
    for name,sha in CHECKS.items():
        file=root/name
        code=file.read_bytes()
        if hashlib.sha256(code).hexdigest()!=sha: raise ValueError("Unexpected LuaJIT "+name)
        text=code.decode()
        if name=="lib_package.c":
            text=checked(text,"static int readable(const char *filename)",'#include "physfs.h"\nstatic int readable(const char *filename)')
            start=text.index('  FILE *f = fopen(filename, "r");',text.index("static int readable"))
            end=text.index("\n}",start)
            text=checked(text,text[start:end],"  return PHYSFS_exists(filename);")
            text=checked(text,"  lj_cf_package_loader_c,\n  lj_cf_package_loader_croot,\n","")
        if name=="lj_load.c":
            text=checked(text,"typedef struct FileReaderCtx {",'#include "physfs.h"\ntypedef struct FileReaderCtx {')
            text=checked(text,"  FILE *fp;\n  char buf[LUAL_BUFFERSIZE];","  PHYSFS_File *fp;\n  int failed;\n  char buf[LUAL_BUFFERSIZE];")
            text=checked(text,"  if (feof(ctx->fp)) return NULL;\n  *size = fread(ctx->buf, 1, sizeof(ctx->buf), ctx->fp);",
                         """  if (PHYSFS_eof(ctx->fp)) return NULL;
  PHYSFS_sint64 n = PHYSFS_read(ctx->fp, ctx->buf, 1, sizeof(ctx->buf));
  if (n < 0) { ctx->failed=1; *size=0; return NULL; }
  *size = (size_t)n;""")
            text=checked(text,'    ctx.fp = fopen(filename, "rb");','    ctx.failed = 0;\n    ctx.fp = PHYSFS_openRead(filename);')
            text=checked(text,'    ctx.fp = stdin;\n    chunkname = "=stdin";',
                         '    lua_pushliteral(L, "standard input unavailable");\n    return LUA_ERRFILE;')
            text=checked(text,"  if (ferror(ctx.fp)) err = errno;","  if (ctx.failed) err = EIO;")
            # The T-Engine fork returns zero on success (physfs.c:1980).
            text=checked(text,"    fclose(ctx.fp);","    if (PHYSFS_close(ctx.fp) != 0) err = EIO;")
            # ljamalg.c compiles loadfile, require and the loader into the same
            # object. Linker --wrap alone cannot intercept those internal calls.
            text=checked(text,"LUALIB_API int luaL_loadfilex(lua_State *L, const char *filename,",
                         "int tome_load_plain(lua_State *L, const char *filename,")
            text=checked(text,"LUALIB_API int luaL_loadfile(lua_State *L, const char *filename)", """extern int __wrap_luaL_loadfile(lua_State *, const char *);
LUALIB_API int luaL_loadfilex(lua_State *L, const char *filename, const char *mode)
{
  if (mode != NULL) return tome_load_plain(L, filename, mode);
  return __wrap_luaL_loadfile(L, filename);
}

LUALIB_API int luaL_loadfile(lua_State *L, const char *filename)""")
        if name=="lib_table.c":
            text=checked(text,"if (!lua_isnil(L, 2)) {  /* function? */","if (lua_isfunction(L, 2)) {  /* function? */")
            text=checked(text,"  } else {  /* a < b? */","""  } else if (!lua_isnil(L, 2)) {
    int res;
    lua_pushvalue(L, 2);
    lua_gettable(L, a-1);
    lua_pushvalue(L, 2);
    lua_gettable(L, b-2);
    res = lua_lessthan(L, -2, -1);
    lua_pop(L, 2);
    return res;
  } else {  /* a < b? */""")
            text=checked(text,"  if (!tvisnil(L->base+1))\n    lj_lib_checkfunc(L, 2);\n  auxsort(L, 1, n);","  auxsort(L, 1, n);")
        file.write_bytes(text.encode())
