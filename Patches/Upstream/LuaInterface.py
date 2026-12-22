"""Version checked Lua binder corrections for T-Engine 1.7.6 build copies."""
import hashlib
from pathlib import Path
import sys

PINS = {
    "core_lua.c": "9006a07b9ba0581d916e5e2f2e2f2f287aa9964710e82137ddac0039497d8f04",
    "profile.c": "d869d312b0ad386280315bcea4ddcb5fc1119ff5771267839eb1098efae800b1",
    "music.c": "8dd2eeb01f96cefadd7836238e9fbae3800c710522e86afd071ebfd178ca2236",
    "particles.c": "f82a0c8df8e46f44ec0a0d0038c230d3f04766cfdb24ea71080d9521cd0a761e",
}
def check(name, raw):
    if hashlib.sha256(raw).hexdigest() != PINS[name]:
        raise ValueError("Lua 接口补丁需要复核 " + name)
    return raw.decode("utf8").replace("\r\n", "\n")

def change(text, old, new, n=1):
    if text.count(old) != n:
        raise ValueError("Lua 原生入口数量不符 " + old[:65] + ": " + str(text.count(old)))
    return text.replace(old, new)

def replace_func(text, name, new):
    start = "static int " + name + "(lua_State *L)\n{"
    if text.count(start) != 1:
        raise ValueError("不唯一的函数 " + name)
    i = text.index(start)
    j = text.index("\n}", i) + 2
    return text[:i] + start + "\n" + new.strip("\n") + "\n}" + text[j:]

def bindings(source):
    text = source
    text = change(text, "#include <math.h>", "#include <math.h>\n#include <float.h>")
    # luaL_ref always consumes the TOP argument. Push an explicit copy of the
    # object and keep the original stack unchanged until validation completes.
    for ref, pos in (("current_keyhandler",1), ("current_mousehandler",1), ("current_game",1)):
        text = change(text, "else\n\t\t"+ref+" = luaL_ref(L, LUA_REGISTRYINDEX);",
                      "else { lua_pushvalue(L, %d); %s = luaL_ref(L, LUA_REGISTRYINDEX); }" % (pos,ref))
    text = change(text, "if (lua_isboolean(L, 1)) SDL_StartTextInput();",
                  "if (lua_toboolean(L, 1)) SDL_StartTextInput();")
    text = change(text, "mouse_drag_tex_ref = luaL_ref(L, LUA_REGISTRYINDEX);",
                  "lua_pushvalue(L, 1); mouse_drag_tex_ref = luaL_ref(L, LUA_REGISTRYINDEX);")
    for suffix, pos in (("",3),("_down",4)):
        name = "mouse_cursor"+suffix
        text = change(text, name+"_s_ref = luaL_ref(L, LUA_REGISTRYINDEX);",
                      "lua_pushvalue(L, %d); %s_s_ref = luaL_ref(L, LUA_REGISTRYINDEX);" % (pos,name))
        text = change(text, "if (!lua_isnil(L, %d))" % pos + "\n\t{\n\t\tSDL_Surface **s = (SDL_Surface**)auxiliar_checkclass(L, \"sdl{surface}\", %d);" % pos,
                      "if (lua_isnoneornil(L, %d)) {\n" % pos +
                      "        if ("+name+") { SDL_FreeCursor("+name+"); "+name+" = NULL; }\n        "+name+"_s = NULL;\n    } else {\n" +
                      "        SDL_Surface **s = (SDL_Surface**)auxiliar_checkclass(L, \"sdl{surface}\", %d);" % pos)
    # Validate all cursor arguments before unregistering either old surface.
    text = change(text,"mouse_cursor_ox = luaL_checknumber(L, 1);",
       """luaL_checknumber(L, 2);
    if (!lua_isnoneornil(L,3)) auxiliar_checkclass(L, "sdl{surface}", 3);
    if (!lua_isnoneornil(L,4)) auxiliar_checkclass(L, "sdl{surface}", 4);
    mouse_cursor_ox = luaL_checknumber(L, 1);""")
    text = change(text,"mouse_drag_w = luaL_checknumber(L, 2);",
        """luaL_checknumber(L, 3);
    if (!lua_isnil(L,1)) auxiliar_checkclass(L, "gl{texture}", 1);
    mouse_drag_w = luaL_checknumber(L, 2);""")
    # Validate both coordinates before changing fields or dropping a registry
    # reference. INT_MIN cannot be negated when SDL builds its cursor hotspot.
    for fn,first,fields in (("sdl_set_mouse_cursor",1,("mouse_cursor_ox","mouse_cursor_oy")),
                            ("sdl_set_mouse_cursor_drag",2,("mouse_drag_w","mouse_drag_h"))):
        start = text.index("static int "+fn+"(lua_State *L)\n{")
        end = text.index("\n}", start)
        block = text[start:end]
        opening = "luaL_checknumber(L, %d);" % (first+1)
        block = change(block, "\n\t"+opening, """
    for (int arg=%d;arg<=%d;++arg) {
        lua_Number v = luaL_checknumber(L,arg);
        if (!isfinite((double)v) || v < -2147483647.0 || v > 2147483647.0)
            return luaL_argerror(L,arg,"invalid cursor coordinate");
    }"""%(first,first+1))
        for i,field in enumerate(fields, first):
            block=change(block,field+" = luaL_checknumber(L, %d);"%i,
                         field+" = (int)lua_tonumber(L, %d);"%i)
        text = text[:start]+block+text[end:]
    # setupDisplayTimer divides by fps, then passes integral milliseconds to SDL.
    # Do not make an invalid request destroy a previously working timer.
    text = replace_func(text, "lua_set_fps", """
    lua_Number raw_freq = luaL_checknumber(L, 1);
    if (!isfinite((double)raw_freq) || raw_freq < 1 || raw_freq > 1000)
        return luaL_argerror(L, 1, "invalid FPS");
    float freq = (float)raw_freq;
    setupDisplayTimer((int)freq);
    return 0;""")
    text = replace_func(text, "lua_set_realtime", """
    lua_Number raw_freq = luaL_checknumber(L, 1);
    if (!isfinite((double)raw_freq) || raw_freq < 0 || raw_freq > 1000 ||
        (raw_freq > 0 && raw_freq < 0.000001))
        return luaL_argerror(L, 1, "invalid frequency");
    float freq = (float)raw_freq;
    if (raw_freq > 0 && (freq == 0 || freq < 0.000001f))
        return luaL_argerror(L, 1, "invalid frequency");
    setupRealtime(freq);
    return 0;""")
    # Both dimensions are converted to int *before* SDL is called. Validate
    # the unconverted Lua numbers, including NaN and values outside int32.
    for fn in ("sdl_set_window_size", "sdl_set_window_pos"):
        lo = text.index("static int "+fn+"(lua_State *L)")
        hi = text.index("\n}", lo)
        block = text[lo:hi]
        for index, var in enumerate("wh" if fn=="sdl_set_window_size" else "xy",1):
            left = "1" if fn=="sdl_set_window_size" else "(-2147483647.0-1)"
            block = change(block,"int %s = luaL_checknumber(L, %s);"%(var,index),
                 """lua_Number raw_%(v)s = luaL_checknumber(L, %(i)s);
    if (!isfinite((double)raw_%(v)s) || raw_%(v)s < %(min)s || raw_%(v)s > 2147483647.0)
        return luaL_argerror(L, %(i)s, "invalid window coordinate");
    int %(v)s = (int)raw_%(v)s;""" % {"v":var,"i":index,"min":left})
        text = text[:lo]+block+text[hi:]
    text = change(text, "float zoom = luaL_checknumber(L, 5);",
        """lua_Number raw_zoom = luaL_checknumber(L, 5);
    /* The engine stores scaled pointer coordinates and percent zoom as int.
       Android's accepted native surface size is at most 32768 in each axis. */
    if (!isfinite((double)raw_zoom) || raw_zoom < 32768.0/2147483647.0 || raw_zoom > 21474835.0)
        return luaL_argerror(L, 5, "invalid zoom");
    float zoom = (float)raw_zoom;
    if (!isfinite(zoom) || zoom <= 0) return luaL_argerror(L, 5, "invalid zoom");""")
    text = change(text, "int w = luaL_checknumber(L, 1);\n\tint h = luaL_checknumber(L, 2);\n\tint nbt = 1;\n\tif (lua_isnumber(L, 3)) nbt = luaL_checknumber(L, 3);",
        """lua_Number raw_w = luaL_checknumber(L, 1);
    lua_Number raw_h = luaL_checknumber(L, 2);
    lua_Number raw_nbt = lua_isnumber(L, 3) ? luaL_checknumber(L, 3) : 1;
    if (!isfinite((double)raw_w) || !isfinite((double)raw_h) ||
        raw_w < 1 || raw_h < 1 || raw_w > max_texture_size || raw_h > max_texture_size ||
        !isfinite((double)raw_nbt) || raw_nbt < 1)
        return luaL_error(L, "invalid framebuffer dimensions or attachments");
    GLint attachments = 1;
    if (raw_nbt > 1) glGetIntegerv(GL_MAX_COLOR_ATTACHMENTS_EXT, &attachments);
    if (raw_nbt > attachments)
        return luaL_error(L, "invalid framebuffer dimensions or attachments");
    int w = (int)raw_w;
    int h = (int)raw_h;
    int nbt = (int)raw_nbt;
""")
    text = change(text, "fbo->textures = calloc(nbt, sizeof(GLuint));\n\tfbo->buffers = calloc(nbt, sizeof(GLenum));",
        """fbo->textures = calloc(nbt, sizeof(GLuint));
	fbo->buffers = calloc(nbt, sizeof(GLenum));
    if (!fbo->textures || !fbo->buffers) {
        free(fbo->textures);
        free(fbo->buffers);
        fbo->textures = NULL;
        fbo->buffers = NULL;
        fbo->nbt = 0;
        return luaL_error(L, "cannot allocate framebuffer attachments");
    }""")
    text = change(text, "auxiliar_setclass(L, \"gl{fbo}\", -1);\n\tfbo->w = w;",
        "auxiliar_setclass(L, \"gl{fbo}\", -1);\n\tfbo->fbo = 0;\n\tfbo->w = w;")
    fbo_start = text.index("static int gl_new_fbo(lua_State *L)\n{")
    fbo_end = text.index("\nstatic int gl_free_fbo", fbo_start)
    fbo_source = text[fbo_start:fbo_end]
    fbo_source = change(fbo_source, "glGenFramebuffersEXT(1, &(fbo->fbo));", """GLint previous_fbo = 0;
    glGetIntegerv(GL_FRAMEBUFFER_BINDING_EXT, &previous_fbo);
    glGenFramebuffersEXT(1, &(fbo->fbo));""")
    fbo_source = change(fbo_source, "glBindFramebufferEXT(GL_FRAMEBUFFER_EXT, 0);",
        "glBindFramebufferEXT(GL_FRAMEBUFFER_EXT, (GLuint)previous_fbo);")
    fbo_source = change(fbo_source,"if(status != GL_FRAMEBUFFER_COMPLETE_EXT) return 0;",
        """if(status != GL_FRAMEBUFFER_COMPLETE_EXT) {
        glBindFramebufferEXT(GL_FRAMEBUFFER_EXT, (GLuint)previous_fbo);
        glDeleteTextures(fbo->nbt, fbo->textures);
        glDeleteFramebuffersEXT(1, &(fbo->fbo));
        free(fbo->textures);
        free(fbo->buffers);
        fbo->textures = NULL;
        fbo->buffers = NULL;
        fbo->fbo = 0;
        fbo->nbt = 0;
        return 0;
    }""")
    text = text[:fbo_start] + fbo_source + text[fbo_end:]
    # A GC finalizer may run inside another FBO's draw. Deleting an unbound
    # framebuffer releases its attachments without switching the active target.
    text = replace_func(text, "gl_free_fbo", """
    lua_fbo *fbo = (lua_fbo*)auxiliar_checkclass(L, "gl{fbo}", 1);
    if (fbo->fbo) glDeleteFramebuffersEXT(1, &(fbo->fbo));
    if (fbo->textures && fbo->nbt) glDeleteTextures(fbo->nbt, fbo->textures);
    free(fbo->textures);
    free(fbo->buffers);
    fbo->textures = NULL;
    fbo->buffers = NULL;
    fbo->nbt = 0;
    fbo->fbo = 0;
    lua_pushnumber(L, 1);
    return 1;""")
    # Bionic does not expose a desktop URL launcher. Use SDL's Android intent
    # path and reject control characters, non-web schemes and embedded NULs.
    text = replace_func(text, "lua_open_browser", r"""
    size_t n;
    const char *url = luaL_checklstring(L, 1, &n);
    size_t offset = !SDL_strncasecmp(url, "https://", 8) ? 8 :
                   (!SDL_strncasecmp(url, "http://", 7) ? 7 : 0);
    bool ok = offset && n > offset && n < 2048 && url[offset] != '/' && url[offset] != '?' && url[offset] != '#';
    for (size_t i = 0; ok && i < n; ++i)
        if ((unsigned char)url[i] <= 32 || url[i] == 127 || url[i] == '\\') ok = FALSE;
    lua_pushboolean(L, ok && SDL_OpenURL(url) == 0);
    return 1;""")
    return text

def profile(text, lab):
    # One owner publishes the worker. It must not retain freed mutexes or queues
    # after a VM reboot. SDL_WaitThread is the synchronization point for teardown.
    text = change(text, "static profile_type *main_profile = NULL;",
                  "static profile_type *main_profile = NULL;\nstatic SDL_atomic_t profile_running;")
    text = change(text, "while (profile->running)", "while (SDL_AtomicGet(&profile_running))")
    text = change(text, "if (!profile->running) break;", "if (!SDL_AtomicGet(&profile_running)) break;")
    text = change(text, "profile->running = FALSE;", "SDL_AtomicSet(&profile_running, 0);")
    text = change(text, "profile->running = TRUE;", "SDL_AtomicSet(&profile_running, 1);")
    text = change(text, "SDL_WaitThread(profile->thread, &status);", """if (profile->thread) SDL_WaitThread(profile->thread, &status);
    main_profile = NULL;
    profile_queue *q = profile->iqueue_head;
    while (q) { profile_queue *next = q->next; free(q->payload); free(q); q = next; }
    q = profile->oqueue_head;
    while (q) { profile_queue *next = q->next; free(q->payload); free(q); q = next; }""")
    for func, key in (("Mutex","lock_iqueue"),("Mutex","lock_oqueue"),("Semaphore","wait_iqueue"),("Semaphore","wait_oqueue")):
        old="SDL_Destroy%s(profile->%s);"%(func,key)
        text=change(text,old,"if (profile->"+key+") "+old+("\n    free(profile);" if key=="wait_oqueue" else ""))
    text=change(text,"main_profile = profile;",'if (!profile) return luaL_error(L, "cannot allocate profile");\n    main_profile = profile;')
    text=change(text,'thread = SDL_CreateThread(thread_profile, "profile", profile);',
        """if (!profile->lock_iqueue || !profile->lock_oqueue || !profile->wait_iqueue || !profile->wait_oqueue) {
        free_profile_thread();
        return luaL_error(L, "cannot allocate profile synchronization objects");
    }
    thread = SDL_CreateThread(thread_profile, "profile", profile);""")
    text=change(text,"return -1;",'free_profile_thread(); return luaL_error(L, "cannot create profile thread");')
    text=change(text,"char *d = calloc(len, sizeof(char));",
         """char *d = malloc(len ? len : 1);
    if (!q || !d) { free(q); free(d); return luaL_error(L, "cannot allocate profile message"); }""",2)
    if not lab:
        # Native worker owns the Lua state. While disabled, a new generation
        # cannot read, deliver or reuse the previous generation's queues.
        def gate(body):
            return "\n#ifdef TOME_MOBILE_PROFILE_GATE\n"+body+"\n#endif\n"
        marker = "static SDL_atomic_t profile_running;"
        text=change(text,marker,marker+gate('#include "ProfileLifecycle.h"'))
        text=change(text,'{"popOrder", pop_order},',gate('{"watch", profile_watch},')+'{"popOrder", pop_order},')
        text=change(text,'{"createThread", create_profile_thread},',gate('{"networkChanged", network_changed},')+'{"createThread", create_profile_thread},')
        for func in ("push_order","push_event","pop_order","pop_event"):
            marker = "int "+func+"(lua_State *L)\n{"
            text=change(text,marker,marker+gate('    if (!profile_current()) return 0;'))
        marker="if (!SDL_AtomicGet(&profile_running)) break;"
        text=change(text,marker,marker+gate('        if (!profile_current()) break;'))
        marker="SDL_AtomicSet(&profile_running, 1);"
        text=change(text,"if (no_connectivity) return 0;",gate('    int generation = mobile_network_generation();\n    if (!(generation & 1)) return 0;')+"if (no_connectivity) return 0;")
        text=change(text,marker,marker+gate('''    profile_generation=generation;
    if (generation==1) displayed_generation=1;
    SDL_AtomicSet(&profile_finished,0);'''))
        marker="SDL_AtomicSet(&profile_running, 0);"
        text=change(text,marker,marker+gate('    mobile_network_interrupt();'))
        marker="lua_close(L);"
        text=change(text,marker,marker+gate('''    mobile_network_interrupt();
    __android_log_print(ANDROID_LOG_INFO,"Te4Profile","profile worker stopped");
    SDL_AtomicSet(&profile_finished,1);'''))
    if lab:
        text=change(text,"static SDL_atomic_t profile_running;", "static SDL_atomic_t profile_running;\nstatic int qa_local_channel=0;")
        first='if (!luaL_loadfile(L, "/loader/pre-init.lua"))'
        text=change(text,first,'''if (qa_local_channel) {
        /* No network, files, credentials or game script in the test worker.
           The native consumer/producer functions and SDL worker remain real. */
        if (luaL_dostring(L, "function step_profile() local s=cprofile.popOrder(); if s~=nil then cprofile.pushEvent(s) else core.game.sleep(1) end end")) {
            fprintf(stderr, "profile QA init failed: %s\\n", lua_tostring(L,-1));
            lua_close(L); return 1;
        }
    } else {
    '''+first)
        text=change(text,"while (SDL_AtomicGet(&profile_running))","}\n    while (SDL_AtomicGet(&profile_running))")
        text+='\n#include "LabProfile.inc"\n'
    return text

def generate(src, dest, lab):
    check("core_lua.c",(src/"core_lua.c").read_bytes())
    files={"core_lua.c":bindings((dest/"bindings.input").read_text(encoding="utf8")),
           "profile_android.c":profile(check("profile.c",(src/"profile.c").read_bytes()),lab)}
    if lab:
        files["core_lua.c"]+='\n#include "LabObserve.inc"\n'
        for unit,inc in (("particles","LabParticles"),("music","LabMusic")):
            files[unit+"_observe.c"]=check(unit+".c",(src/(unit+".c")).read_bytes())+'\n#include "'+inc+'.inc"\n'
    for name,text in files.items():
        out=dest/name
        data=text.encode("utf8")
        if not out.exists() or out.read_bytes()!=data: out.write_bytes(data)

if __name__=="__main__":
    src,dest=map(Path,sys.argv[1:3])
    if dest.resolve().name not in {"native","lab-native"} or "Build" not in dest.resolve().parts:
        raise ValueError("Only a Build copy may be generated")
    generate(src,dest,sys.argv[3]=="ON")
