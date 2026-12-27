"""Audited upstream-only transforms. Never write next to the originals."""
import hashlib
import json
from pathlib import Path
import sys
import zipfile

HERE=Path(__file__).resolve().parent
HASHES={
    "serial.c":"51b9abbffea3a4a0e662dc0e6c27a91c6c063809acf5480d8c628110a9f4476f",
    "zlib/ioapi.c":"12225187f2bd8dccf249b84be4b3465c99b0a76cffa576f6a62b5017da63e6a9",
    "engine/SavefilePipe.lua":"f1fe572b414dc9626c33fd71a7891d8cfaed2741a1cea405cc30e12dc0376e70",
}
def verify(path,raw):
    if hashlib.sha256(raw).hexdigest()!=HASHES[path]:
        raise ValueError("上游版本已变，需复核安全存档补丁 "+path)
    return raw.decode("utf8").replace("\r\n","\n")

def once(s,old,new,n=1):
    if s.count(old)!=n:raise ValueError("存档补丁匹配次数错误 "+old[:80])
    return s.replace(old,new)

def section(s,start,end,new):
    if s.count(start)!=1 or s.count(end)!=1:raise ValueError("存档补丁边界不唯一 "+start)
    a=s.index(start); b=s.index(end,a+1)
    return s[:a]+new+s[b:]

def encoder(s):
    # Lua 5.1 grants LUA_MINSTACK slots to a C invocation. Walking nested
    # plain tables recursively is still ONE invocation, not a new Lua frame.
    # Reserve room before touching every frame, including callback arguments.
    s=once(s,'static int serial_tozip(lua_State *L)\n{','''static int serial_tozip(lua_State *L)
{
    luaL_checktype(L, 2, LUA_TTABLE);
    luaL_checkstack(L, 16, "starting save encoder");''')
    s=once(s,'\tint ktype, etype;\n\tbool skip;', '''    if (s->buf) return luaL_error(L, "save encoder already active or failed");
    int ktype, etype;
    bool skip;''')
    s=once(s,'static void tbl_basic_serialize(lua_State *L, serial_type *s, int type, int idx)\n{',
        '''#ifdef LUAI_MAXCCALLS
#define SAVE_TABLE_DEPTH LUAI_MAXCCALLS
#else
#define SAVE_TABLE_DEPTH 200  /* PUC Lua 5.1 parser compatibility */
#endif
typedef struct save_parent {
    const void *identity;
    const struct save_parent *parent;
    unsigned int depth;
} save_parent;

static void tbl_basic_serialize(lua_State *L, serial_type *s, int type, int idx,
                                const save_parent *parent)
{
    luaL_checkstack(L, 8, "encoding nested save table");''')
    s=once(s,'\t\t\tint ktype, etype;\n\n\t\t\twriteTblFixed(s, "{", 1);','''            int ktype, etype;
            save_parent frame = {lua_topointer(L, idx), parent, parent ? parent->depth + 1 : 1};
            /* Class references go through loadObject and can form cycles.
             * Ordinary table literals must be finite and parsable on reload. */
            if (frame.depth >= SAVE_TABLE_DEPTH - 4)
                luaL_error(L, "save table exceeds Lua parser depth");
            for (const save_parent *p = parent; p; p = p->parent)
                if (p->identity == frame.identity)
                    luaL_error(L, "cycle in plain save table");
            writeTblFixed(s, "{", 1);''')
    for typ,idx in (("ktype",-2),("etype",-1)):
        call=f"tbl_basic_serialize(L, s, {typ}, {idx}"
        s=once(s,"\t"*5+call+");","\t"*5+call+", &frame);")
        s=once(s,call+");",call+", NULL);")
    # lua_dump takes the function at the stack TOP. For a function serving
    # as a table key, the top value belongs to the key/value pair instead.
    s=once(s,'\t\tlua_dump(L, tbl_dump_function, s);','''        lua_pushvalue(L, idx);
        int failed = lua_dump(L, tbl_dump_function, s);
        lua_pop(L, 1);
        if (failed) luaL_error(L, "cannot encode native function in save");''')
    # Never hold a Lua string pointer across an allocating API call after
    # popping its last root. Escape dynamic object names like regular strings.
    s=once(s,'const char *name = lua_tostring(L, -1);\n\tlua_pop(L, 1);','''size_t size;
    const char *name = luaL_checklstring(L, -1, &size);
    if (!size || size > 65535 || strlen(name) != size)
        luaL_error(L, "invalid save object name");''')
    s=once(s,'const char *filename = get_name(L, s, -2);',
           'const char *filename = get_name(L, s, -2);\n\tlua_insert(L, 3);')
    s=section(s,'\t\t\twriteTblFixed(s, "loadObject(', '\t\t\tadd_process(L, s, idx);',r'''            writeTblFixed(s, "loadObject(\"", 12);
            const char *name = get_name(L, s, idx);
            tbl_dump_string(L, s, name, strlen(name));
            lua_pop(L, 1);
            writeTblFixed(s, "\")", 2);
''')
    s=section(s,'\twriteTblFixed(s, "setLoaded(', '\twhile (lua_next(L, -2) != 0)',r'''    writeTblFixed(s, "setLoaded(\"", 11);
    tbl_dump_string(L, s, filename, strlen(filename));
    writeTblFixed(s, "\", d)\n", 6);
''')
    s=once(s,'s->buf = malloc(2 * 1024);','s->buf = malloc(2 * 1024);\n\tif (!s->buf) return luaL_error(L, "cannot allocate save buffer");')
    s=section(s,"static void writeTblFixed(", "static void tbl_dump_string(", '''static void save_bytes(lua_State *L, serial_type *s, const char *data, size_t len) {
    if (len > (size_t)(LONG_MAX - s->bufpos))
        luaL_error(L, "save object too large");
    long needed = s->bufpos + (long)len;
    if (needed > s->buflen) {
        long capacity = s->buflen <= LONG_MAX/2 ? s->buflen*2 : LONG_MAX;
        if (capacity < needed) capacity = needed;
        char *buf = realloc(s->buf, (size_t)capacity);
        if (!buf) luaL_error(L, "cannot grow save buffer");
        s->buf = buf;
        s->buflen = capacity;
    }
    memcpy(s->buf + s->bufpos, data, len);
    s->bufpos = needed;
}
#define writeTblFixed(s, data, size) save_bytes(L, s, data, size)

''')
    s=once(s,'static void tbl_dump_string(serial_type *s,','static void tbl_dump_string(lua_State *L, serial_type *s,')
    s=once(s,'tbl_dump_string(s, ', 'tbl_dump_string(L, s, ',2)
    return s

def serial(raw):
    s=verify("serial.c",raw)
    s=once(s,'#include "display.h"','#include <limits.h>\n#include "display.h"')
    s=once(s,'\tbool running;', '\tbool running;\n\tunsigned int submitted;\n\tint worker_failed;')
    s=once(s,'\tzipFile *zf;\n\tchar *zfname;', '\tconst char *failure;\n\tchar *zfname;')
    s=section(s,"static char *last_zipname","static void push_save(","")
    s=section(s,"static void push_save(","static save_queue *pop_save",'''static void enqueue(save_queue *q)
{
    q->next = NULL;
    SDL_mutexP(main_save->lock_iqueue);
    if (main_save->iqueue_tail) main_save->iqueue_tail->next = q;
    else main_save->iqueue_head = q;
    main_save->iqueue_tail = q;
    SDL_mutexV(main_save->lock_iqueue);
}

static void push_save(lua_State *L, serial_type *s, const char *filename)
{
    save_queue *q = calloc(1, sizeof(*q));
    if (!q) luaL_error(L, "cannot allocate save entry");
    q->zfname = strdup(s->zfname);
    q->filename = strdup(filename);
    if (!q->zfname || !q->filename) {
        free(q->zfname); free(q->filename); free(q);
        luaL_error(L, "cannot allocate save names");
    }
    q->payload = s->buf;
    q->payload_len = s->bufpos;
    s->buf = NULL;
    enqueue(q);
}

''')
    # The first entry doubles as the receipt. A finished write cannot be
    # lost because a second queue allocation failed on the worker thread.
    s=section(s,"static void push_save_return(", "\tSDL_mutexP(main_save->lock_oqueue);\n\tif (!(main_save->oqueue_tail))",'''
static void push_save_return(save_queue *q, const char *failure)
{
#ifdef STEAM_TE4
    if (!failure && !no_steam) steam_write_save(q->zfname);
#endif
    q->failure = failure;
''')
    s=section(s,"\tif (q)\n\t{\n\t\tlua_pushstring(L, q->zfname);","void finish_zip(",'''    if (!q) { lua_pushnil(L); return 1; }
    lua_pushstring(L, q->zfname);
    const char *failure = q->failure;
    free(q->zfname);
    free(q);
    if (failure) {
        lua_pushfstring(L, "save commit failed (%s)", failure);
        return 2;
    }
    return 1;
}

''')
    s=section(s,"void finish_zip(","// Runs on main thread",(HERE/"SaveCommit.inc").read_text("utf8")+"\n\n")
    s=once(s,'const char *zfname = lua_tostring(L, 1);','''size_t n;
    const char *zfname = luaL_checklstring(L, 1, &n);
    if (!n || strlen(zfname) != n) return luaL_error(L, "invalid save path");
    if (!main_save || !main_save->thread) return luaL_error(L, "save worker unavailable");
    lua_settop(L, 6);''')
    s=section(s,"\tzipFile *zf = NULL;","\ts->fname = fname_ref;",'''    s->zf = NULL;
    s->buf = NULL;
    s->zfname = zfname;
    /* Root the Lua string for the lifetime of the encoder. */
    lua_newtable(L);
    lua_pushvalue(L, 1);
    lua_rawseti(L, -2, 1);
    lua_setfenv(L, -2);
''')
    s=once(s,"\tluaL_unref(L, LUA_REGISTRYINDEX, s->fname);","\tfree(s->buf); s->buf = NULL;\n\tluaL_unref(L, LUA_REGISTRYINDEX, s->fname);")
    s=encoder(s)
    s=once(s,"push_save(s->zf, s->zfname, filename, s->buf, s->bufpos);","push_save(L, s, filename);")
    s=once(s,"SDL_SemPost(main_save->wait_iqueue);",'''if (!main_save || !main_save->thread) return luaL_error(L, "save worker unavailable");
    /* Only a failed serializer requests cancellation. A partial command
     * stream must not be prepended to the next valid save. Join submitted
     * work before disposing of the abandoned, unsealed input. */
    if (lua_isboolean(L, 1) && !lua_toboolean(L, 1)) {
        tome_save_shutdown();
        create_save_thread();
        if (!main_save || !main_save->thread) return luaL_error(L, "save worker restart failed");
        return 0;
    }
    save_queue *end = calloc(1, sizeof(*end));
    if (!end) return luaL_error(L, "cannot allocate save batch");
    if (!seal_batch(main_save, end))
        return luaL_error(L, "cannot signal save worker: %s", SDL_GetError());''')
    s=once(s, "save_type *save = calloc(1, sizeof(save_type));",
           'save_type *save = calloc(1, sizeof(save_type)); if (!save) { fprintf(stderr, "[Save] no memory for worker\\n"); return; }')
    s=once(s,'thread = SDL_CreateThread(thread_save, "save", save);',
           'if (!save->lock_iqueue || !save->lock_oqueue || !save->wait_iqueue) { tome_save_shutdown(); return; }\n'
           '\tthread = SDL_CreateThread(thread_save, "save", save);')
    s=once(s,'printf("Unable to create save thread: %s\\n", SDL_GetError());',
           'printf("Unable to create save thread: %s\\n", SDL_GetError()); tome_save_shutdown();')
    s=once(s,'static int pop_save_return(lua_State *L)\n{',
           'static int pop_save_return(lua_State *L)\n{\n    if (!main_save || !main_save->thread) return luaL_error(L, "save worker unavailable");\n'
           '    SDL_mutexP(main_save->lock_iqueue);\n    int failed = main_save->worker_failed;\n    SDL_mutexV(main_save->lock_iqueue);\n'
           '    if (failed) return luaL_error(L, "save worker wait failed");')
    if any(x in s for x in ("last_zf","last_zipname","PHYSFS_delete(","void finish_zip(")):
        raise ValueError("遗留的非原子路径")
    return s

def ioapi(raw):
    s=verify("zlib/ioapi.c",raw)
    # This fork returns ZERO from PHYSFS_close on success, like minizip.
    # PHYSFS_seek instead returns one on success. Never ignore a failed seek.
    return once(s,"    ret = 0;\n    PHYSFS_seek((PHYSFS_file *)stream, offset);\n    return ret;",
                "    return PHYSFS_seek((PHYSFS_file *)stream, offset) ? 0 : -1;",2)

def equations():
    # Single-line replacements retain the exact upstream traceback line numbers.
    return [
      # Only the version-checked Game:saveGame caller requests a pair. Flush
      # any earlier stand-alone world first. Foreground mode still waits
      # synchronously when World:saveWorld enqueues the second half.
      ("function _M:push(savename, type, object, class, on_end)",
       'function _M:push(savename, type, object, class, on_end, defer_pair) if defer_pair and self.pipe_types.world and self.pipe_types.world[""] then self:forceWait() end'),
      ("if #self.pipe >= self.max_before_wait or not config.settings.background_saves then",
       "if not defer_pair and (#self.pipe >= self.max_before_wait or not config.settings.background_saves) then"),
      ("screenshot=screenshot, on_end=on_end}", "screenshot=screenshot, on_end=on_end, paired=defer_pair}"),
      ("\t\tlocal save = Savefile.new(p.savename, config.settings.background_saves)\n\t\to.__saved_saveversion",
       "\t\tlocal save = Savefile.new(p.savename, config.settings.background_saves) save.__mobile_pair=p.paired\n\t\to.__saved_saveversion"),
      # A different job can arrive after threadSave while native I/O is
      # still in flight. Drain subsequent batches before reporting completion.
      ("if #self.pipe == 0 then savefile_pipe.start_time","if not self.saving and #self.pipe == 0 then savefile_pipe.start_time"),
      # Producer errors must discard unfinished native entries and release
      # the Lua queue, then propagate to forceWait or the normal tick handler.
      ("coroutine.create(function() return self:doThread() end)",
       'coroutine.create(function() local old=Savefile:getCurrent() local ok,why=xpcall(function() self:doThread() end,debug.traceback) if not ok then self.saving=false self.pipe={} self.pipe_types={} self.waiton=nil self.on_done={} Savefile:setCurrent(old) core.serial.threadSave(false) error(why,0) end end)'),
      ("local waiton = {}", "local waiton, failures = {}, {}"),
      ("\tself.waiton = waiton", "\tself.waiton = waiton repeat"),
      ("\tself.waiton = nil", "\tuntil #self.pipe==0 self.waiton = nil"),
      ("local pop = core.serial.popSaveReturn()", "local pop, write_failure = core.serial.popSaveReturn()"),
      ("local p = waiton[pop]", "local p = assert(waiton[pop], 'unexpected save receipt '..tostring(pop))"),
      ("if p then\n\t\t\t\tlocal Savefile = require(p.class)",
       "if write_failure then failures[#failures+1] = write_failure..' '..pop else\n\t\t\t\tlocal Savefile = require(p.class)"),
      ("if not okmain then","if not okmain and p.retried then failures[#failures+1]='save validation failed '..pop elseif not okmain then p.retried=true"),
      ("if p and p.on_end then", 'if not write_failure and okmain and p.paired then print("[MobileSave] description committed",p.save.short_name) end if not write_failure and okmain and p.on_end then'),
      ("local dontremove = false","local dontremove, okmain = false, false"),
      ("local okmain = save:checkValidity","okmain = save:checkValidity"),
      ('if game.log then game.log("Saving done.") end',
       'if #failures>0 then self.saving=false self.on_done={} error(table.concat(failures," | "),0) end if game.log then game.log("Saving done.") end'),
      # Savefile:saveObject emits manualTick(1) on the worker coroutine.
      # Untouched upstream's forceWait uses the caller's instruction hook instead.
      # Add a commit tick; no success paint if a callback fails or a worker dies early.
      ('nil, 1000, self.total_nb)', 'nil, 1000, math.max(1,self.total_nb)+1) local tracked=core.wait.enableManualTick(true,self.current_nb or 0)'),
      ('\tpopup:done()\nend', '\tif self.saving or #self.pipe>0 or next(self.waiton or {}) or #self.on_done>0 then popup:done() error("save worker stopped with unfinished data",0) end if tracked then local done,max=core.wait.getTicks() core.wait.manualTick(0,true) core.display.forceRedraw() print("[MobileSave] committed",done,max,core.wait.getTicks()) end popup:done()\nend'),
      # A generic completion callback may enqueue a follow-up save while the
      # current coroutine is still running.  push() intentionally reuses that
      # coroutine, so return into the same worker before forceWait can inspect
      # a newly queued batch.  Keep this splice on one physical line to retain
      # the upstream traceback line numbers.
      ('\t\ttable.remove(self.on_done, 1)', '\t\ttable.remove(self.on_done, 1); if #self.pipe > 0 then return self:doThread() end'),
      # A pending entity name is only unique inside its save slot.  Matching
      # by filename alone can return a live object from another slot and was
      # observed as a cross-slot reload mismatch.
      ('\t\tif p.id == id then', '\t\tif p.savename == savename and p.id == id then'),
      # A native ZIP can be in waiton after Lua serialization has finished.
      # Read-back during that window must still return the live queued object,
      # scoped by save slot and filename just like the Lua pipe.
      ('\tend\n\n\tlocal cur = Savefile:getCurrent()', '\tend; if self.waiton then for _,p in pairs(self.waiton) do if p.savename == savename and p.id == id then print("[SAVEFILE PIPE] recovering save from native write:", savename, type, "::", id); return p.baseobject end end end\n\n\tlocal cur = Savefile:getCurrent()'),
      # cloneForSave counts transient objects too. The exact denominator
      # becomes available when the last object is handed to the ZIP worker.
      ('\tlocal cnt = 0','\tlocal cnt,measured = 0,false'),
      ('\t\tcoroutine.resume(self.co)', '\t\tlocal ran,reason=coroutine.resume(self.co) if not ran then popup:done() error(reason,0) end if tracked and not measured and #self.pipe==0 and self.current_nb>0 then local _,estimate=core.wait.getTicks() core.wait.addMaxTicks(self.current_nb+1-estimate) core.wait.enableManualTick(true,self.current_nb) measured=true core.display.forceRedraw() end'),
    ]

def pipe(raw):
    s=verify("engine/SavefilePipe.lua",raw)
    for old,new in equations():s=once(s,old,new)
    if s.count("\n")!=raw.count(b"\n"):raise ValueError("存档堆栈行号变化")
    return s

def emit(root,out):
    name="engine/SavefilePipe.lua"
    with zipfile.ZipFile(root/"engines/te4-1.7.6.teae") as z:
        raw=z.read(name)
        revised=pipe(raw).encode()
        # Emit a constant list of checked spans, never a script loading endpoint.
        spans=[]
        for old,new in equations():
            b=old.encode()
            if raw.count(b)!=1:raise ValueError("变更段不唯一 "+old)
            spans.append((raw.index(b),len(b),new))
        rebuilt=raw
        commands=[]
        for pos,n,replacement in sorted(spans,reverse=True):
            rebuilt=rebuilt[:pos]+replacement.encode()+rebuilt[pos+n:]
            commands.append("SPLICE(%d,%d,%s)"%(pos,n,json.dumps(replacement)))
        if rebuilt!=revised:raise ValueError("存档增量变更不闭合")
        out.append('#define MOBILE_SAVE_EDITS(SPLICE) '+" ".join(commands))
        out.append('{"%s", %d, %du, ""},'%(name,len(raw),z.getinfo(name).CRC))
    with zipfile.ZipFile(root/"modules/tome-1.7.6.team") as z:
        game=z.read("mod/class/Game.lua")
        old=b'savefile_pipe:push(self.save_name, "game", self)'
        if (hashlib.sha256(game).hexdigest()!="dcd6dc85d9b2cf74741e82ac9156128b782193d23a459d53f7cda324b099092a"
                or game.count(old)!=1 or game.count(old+b"\n\tworld:saveWorld()")!=1):
            raise ValueError("复核游戏和世界存档的提交顺序")
        # Manual commands must not acknowledge a queued snapshot as a durable save.
        # The automatic save path retains upstream background behaviour.
        manual=b"SAVE_GAME = function()\n\t\t\tself:saveGame()"
        if game.count(manual)!=1:raise ValueError("复核手动保存入口")
        out.append('#define MOBILE_SAVE_PAIR(SPLICE) SPLICE(%d,0,",nil,nil,true") SPLICE(%d,0," savefile_pipe:forceWait()")'%
                   (game.index(old)+len(old)-1,game.index(manual)+len(manual)))
    with zipfile.ZipFile(root/"engines/te4-1.7.6.teae") as z:
        name="engine/dialogs/GameMenu.lua"
        raw=z.read(name)
        anchor=b'game:unregisterDialog(self) game:saveGame() end'
        if hashlib.sha256(raw).hexdigest()!="cdc037c5fe42c1e5e094e5bc7b030e787fe8bc6137af6a088a3b685aa9336835" or raw.count(anchor)!=1:
            raise ValueError("复核菜单手动保存入口")
        out.append('{"%s", %d, %du, ""},'%(name,len(raw),z.getinfo(name).CRC))
        out.append('#define MOBILE_MANUAL_SAVE(SPLICE) SPLICE(%d,0," savefile_pipe:forceWait()")'%(raw.index(anchor)+len(anchor)-4))


def build(src,output):
    root=HERE.parents[1].resolve()
    if (root/"Build").resolve() not in output.resolve().parents:
        raise ValueError("仅允许在 Build 副本写入")
    changes={"serial_android.c":serial((src/"serial.c").read_bytes()),
             "save_ioapi_android.c":ioapi((src/"zlib/ioapi.c").read_bytes())}
    for name,data in changes.items():
        path=output/name
        if not path.exists() or path.read_bytes()!=data.encode():path.write_bytes(data.encode())
if __name__=="__main__":build(Path(sys.argv[1]),Path(sys.argv[2]))
