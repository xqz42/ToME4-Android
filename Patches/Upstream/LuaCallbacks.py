"""T-Engine 1.7.6 native callback lifetime / error fixes, applied only to Build."""
import hashlib
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
HASHES = {
    "wait.c": "c31ee1ce164d86cf7e5898d8c17c747c1d8df3be4e0b446dca2942988fe0cb84",
    "map.c": "7b0a56f096faad003551da02e7073948c390cf5fc6c646ac594855881ee69917",
}


def checked(filename, source):
    if hashlib.sha256(source).hexdigest() != HASHES[filename]:
        raise ValueError("Review upstream native callbacks: " + filename)
    return source.decode("utf8").replace("\r\n", "\n")


def once(text, old, new):
    if text.count(old) != 1:
        raise ValueError("Missing or ambiguous callback site: " + old[:80])
    return text.replace(old, new)


def wait_source(source):
    text = checked("wait.c", source)
    text = once(text, r'Make wait background texture %d : %dx%d (%d, %d)\n", bkg_t, w, h, bkg_realw, bkg_realh);',
                r'Make wait background texture %u : %dx%d (%d, %d)\n", (unsigned)bkg_t, (int)w, (int)h, (int)bkg_realw, (int)bkg_realh);')
    text = once(text, "static int wait_draw_ref = LUA_NOREF;", """static int wait_draw_ref = LUA_NOREF;
static int wait_owner_ref = LUA_NOREF;
static bool save_progress = FALSE;
static Uint32 save_redraw_ms = 0;
static int disable(lua_State *L);

/* A renderer can run on the VM's main stack while the waiter was installed
 * by a coroutine. Hold that coroutine only until the last wait is closed. */
static lua_State *wait_owner(lua_State *L)
{
    if (wait_owner_ref == LUA_NOREF) return NULL;
    lua_rawgeti(L, LUA_REGISTRYINDEX, wait_owner_ref);
    lua_State *owner = lua_tothread(L, -1);
    lua_pop(L, 1);
    return owner;
}

void tome_wait_shutdown(lua_State *L)
{
    if (waiting > 0) {
        waiting = 1;
        disable(L);
        lua_pop(L, 2);
    }
}""")
    text = once(text, "if (lua_isfunction(L, -1)) lua_call(L, 0, 0);", """if (lua_isfunction(L, -1)) {
            /* Unlike a factory, frame rendering may originate in the SDL
             * loop with no Lua caller. Use the engine traceback and dialog. */
            if (docall(L, 0, 0)) tome_wait_shutdown(L);
        }""")
    text = once(text, "lua_sethook(L, hook_wait_display, LUA_MASKCOUNT, count);",
                """lua_pushthread(L);
            wait_owner_ref = luaL_ref(L, LUA_REGISTRYINDEX);
            lua_sethook(L, hook_wait_display, LUA_MASKCOUNT, count);""")
    text = once(text, "lua_call(L, 0, 1);", """if (lua_pcall(L, 0, 1, 0) != 0) {
                /* Preserve even non-string errors; release GL and hooks first. */
                tome_wait_shutdown(L);
                return lua_error(L);
            }""")
    text = once(text, "waiting--;\n\tif (waiting < 0) waiting = 0;", """if (waiting <= 0) {
        lua_pushboolean(L, 0);
        lua_pushnumber(L, 0);
        return 2;
    }
    waiting--;""")
    text = once(text, """if (wait_hooked) lua_sethook(L, NULL, 0, 0);
		if (wait_draw_ref != LUA_NOREF) luaL_unref(L, LUA_REGISTRYINDEX, wait_draw_ref);""",
                """lua_State *owner = wait_owner(L);
        if (owner && lua_gethook(owner) == hook_wait_display) lua_sethook(owner, NULL, 0, 0);
        if (wait_owner_ref != LUA_NOREF) {
            luaL_unref(L, LUA_REGISTRYINDEX, wait_owner_ref);
            wait_owner_ref = LUA_NOREF;
        }
        if (wait_draw_ref != LUA_NOREF) {
            luaL_unref(L, LUA_REGISTRYINDEX, wait_draw_ref);
            wait_draw_ref = LUA_NOREF;
        }
        wait_hooked = 0;
        save_progress = FALSE;
        manual_ticks_enabled = FALSE;""")
    text = once(text, """if (!manual_ticks_enabled) lua_sethook(L, hook_wait_display, LUA_MASKCOUNT, wait_hooked);
	else lua_sethook(L, NULL, 0, 0);""", """lua_State *owner = wait_owner(L);
    if (owner) {
        if (!manual_ticks_enabled && !lua_gethookmask(owner))
            lua_sethook(owner, hook_wait_display, LUA_MASKCOUNT, wait_hooked);
        if (manual_ticks_enabled && lua_gethook(owner) == hook_wait_display)
            lua_sethook(owner, NULL, 0, 0);
    }""")
    # A synchronous save has an object counter, not a Lua instruction counter.
    # The second argument opts into an exclusive top-level waiter. A nested
    # dialog must not reset an outer waiter's progress, hook, or completion.
    text = once(text, "manual_ticks_enabled = lua_toboolean(L, 1);", """int save = lua_toboolean(L, 1) && lua_type(L, 2) == LUA_TNUMBER;
    if (save && (waiting != 1 || waited_count_max <= 0)) {
        lua_pushboolean(L, 0);
        return 1;
    }
    manual_ticks_enabled = lua_toboolean(L, 1);
    save_progress = save;
    if (save) {
        lua_Number n = lua_tonumber(L, 2);
        waited_count = !(n > 0) ? 0 : n >= waited_count_max ? waited_count_max-1 : (int)n;
        save_redraw_ms = SDL_GetTicks();
    }""")
    text = once(text, """if (manual_ticks_enabled && lua_gethook(owner) == hook_wait_display)
            lua_sethook(owner, NULL, 0, 0);
    }""", """if (manual_ticks_enabled && lua_gethook(owner) == hook_wait_display)
            lua_sethook(owner, NULL, 0, 0);
    }
    if (save) { lua_pushboolean(L, 1); return 1; }""")
    text = once(text, "waited_count += lua_tonumber(L, 1);", """if (save_progress) {
            if (waiting != 1) return 0;
            /* Re-serialization on a validation retry may exceed the estimate.
             * Reserve the last tick until the writer and on_done callbacks finish. */
            int done = lua_toboolean(L, 2);
            lua_Number next = waited_count + lua_tonumber(L, 1);
            if (done) waited_count = waited_count_max;
            else if (next > waited_count)
                waited_count = next >= waited_count_max ? waited_count_max-1 : (int)next;
            Uint32 now = SDL_GetTicks();
            if (!done && now - save_redraw_ms < 16) return 0;
            save_redraw_ms = now;
        } else waited_count += lua_tonumber(L, 1);""")
    if text.count("wait_draw_ref = LUA_NOREF;") != 2 or "lua_call(L, 0, 1)" in text:
        raise ValueError("Incomplete wait callback transform")
    return text


def map_source(source):
    text = checked("map.c", source)
    # Each of these calls is reached inside a Lua map method. Propagate the
    # original error, not a stringified copy. Popping it and also popping the
    # expected result used to consume the caller's next argument on failure.
    for argc, depth in ((6, 4), (8, 2), (3, 3)):
        pad = "\t" * depth
        message = (r'printf("Map z-callback error: Z %d: %s\n", z, lua_tostring(L, -1));'
                   if argc == 3 else
                   r'printf("Display callback error: UID %ld: %s\n", dm->uid, lua_tostring(L, -1));')
        call = f"if (lua_pcall(L, {argc}, 1, 0))"
        previous = ("\n" + pad).join([call, "{", "\t" + message, "\tlua_pop(L, 1);", "}"])
        text = once(text, previous, call + " lua_error(L);")
    if "callback error:" in text or text.count(")) lua_error(L);") != 3:
        raise ValueError("Incomplete map callback transform")
    return text


def build(src, output, smooth=False):
    root = HERE.parents[1]
    if (root / "Build").resolve() not in output.resolve().parents:
        raise ValueError("Only Build copies may be written")
    changes = {"wait_android.c": wait_source((src / "wait.c").read_bytes()),
               "map_android.c": map_source((src / "map.c").read_bytes())}
    if smooth:
        sys.path.insert(0, str(HERE.parent / "Mobile"))
        from SmoothMap import apply
        apply(src, changes)
    for name, text in changes.items():
        target = output / name
        if target.is_symlink():
            raise ValueError("Unexpected symlink " + str(target))
        data = text.encode()
        if not target.exists() or target.read_bytes() != data:
            tmp = target.with_suffix(".tmp")
            tmp.write_bytes(data)
            tmp.replace(target)


if __name__ == "__main__":
    build(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3:]==["ON"])
