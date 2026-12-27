# Keep the upstream source read-only. Check the context of each build-only edit.
function(replace_checked variable before after)
 string(FIND "${${variable}}" "${before}" index)
 if(index EQUAL -1)
  message(FATAL_ERROR "Review upstream change: ${before}")
 endif()
 string(REPLACE "${before}" "${after}" tmp "${${variable}}")
 set(${variable} "${tmp}" PARENT_SCOPE)
endfunction()
file(READ ${S}/main.c engine)
# Fail closed. Only the verified engine bootstrap with Android consent can
# enable the native profile worker. An imported desktop .cfg cannot.
if(NOT TOME_LAB)
  file(SHA256 "${S}/main.c" engine_sha)
  if(NOT engine_sha STREQUAL "8359b9c86572d3b5ad5c5e6db632f3225e3a1154b2d1e30d3aae0503b581e79b")
    message(FATAL_ERROR "Review 1.7.6 profile worker and Android connectivity policy")
  endif()
  replace_checked(engine "bool no_connectivity = FALSE;" "bool no_connectivity = TRUE;\nvoid mobile_profile_gate(int allowed) { no_connectivity = allowed ? FALSE : TRUE; }")
endif()
replace_checked(engine "resizeWindow(WIDTH, HEIGHT);" "resizeWindow(screen->w, screen->h);")
replace_checked(engine "SDL_EnableScreenSaver();" "SDL_DisableScreenSaver();")
replace_checked(engine "SDL_StartTextInput();" "SDL_StopTextInput();")
replace_checked(engine "if (resizeNeedsNewWindow(w, h, fullscreen, borderless))" "if (0 /* single Android surface */)")
include("${CMAKE_CURRENT_LIST_DIR}/Mobile/SingleSurface.cmake")
include("${CMAKE_CURRENT_LIST_DIR}/Mobile/SurfaceShutdown.cmake")
include("${CMAKE_CURRENT_LIST_DIR}/Mobile/AudioLifecycle.cmake")
include("${CMAKE_CURRENT_LIST_DIR}/Upstream/LuaCallbacks.cmake")
replace_checked(engine "screen_zoom = zoom;" "screen_zoom = zoom; fullscreen = FALSE; borderless = FALSE;")
replace_checked(engine "lua_pushnumber(L, event->key.keysym.scancode);\n\n\t\t\tSDL_Keymod _pKeyState = SDL_GetModState();" "lua_pushnumber(L, event->key.keysym.scancode);\n\t\t\tSDL_Keymod _pKeyState = event->key.keysym.mod;")
# SDL on Android owns the surface. Ignore transient invalid sizes during a switch.
replace_checked(engine "SDL_SetWindowSize(window, w, h);" "/* Surface size is managed by Android. */")
replace_checked(engine "int aw, ah;" "int aw = 0, ah = 0;")
replace_checked(engine "SDL_GetWindowSize(window, &aw, &ah);" "SDL_GetWindowSize(window, &aw, &ah);\n\tif (aw <= 0 || ah <= 0 || aw > 32768 || ah > 32768) { printf(\"[Mobile] invalid surface %dx%d\\n\", aw, ah); return; }")
# SDL_RemoveTimer cannot join an already dispatched callback. Retain these two
# locks until the one-session Android process exits, with timerFlag set to -1.
replace_checked(engine "SDL_DestroyMutex(lock);" "/* process-lifetime timer mutex */")
replace_checked(engine "#ifdef SELFEXE_MACOSX\n\tfclose(stdout);\n#endif\n}" "#ifdef SELFEXE_MACOSX\n\tfclose(stdout);\n#endif\n\treturn 0;\n}")
option(TOME_MOBILE_HOOKS "Enable checked in-memory compatibility hooks" ON)
option(TOME_UPSTREAM_FIXES "Correct independently verified upstream data defects" ON)
include("${CMAKE_CURRENT_LIST_DIR}/Upstream/SaveIntegrity.cmake")
if(TOME_MOBILE_HOOKS)
  # Pass the original event to the game unchanged. Only this invocation of
  # the Lua mouse handler may see the direct-finger tag.
  replace_checked(engine "bool on_event(SDL_Event *event)\n{" [=[static bool tome_engine_event(SDL_Event *event);
extern void tome_touch_event(SDL_Event *event);
bool on_event(SDL_Event *event) {
    tome_touch_event(event);
    bool handled=tome_engine_event(event);
    tome_touch_event(NULL);
    return handled;
}
static bool tome_engine_event(SDL_Event *event)
{]=])
  if(TOME_LUA_INTERFACE_GUARDS AND TOME_NATIVE_CORE_FIXES AND NOT TOME_LAB AND NOT TOME_SWEEP)
    set_property(SOURCE "${CMAKE_CURRENT_BINARY_DIR}/profile_android.c" APPEND PROPERTY COMPILE_DEFINITIONS TOME_MOBILE_PROFILE_GATE)
    set_property(SOURCE "${CMAKE_CURRENT_BINARY_DIR}/profile_android.c" APPEND PROPERTY INCLUDE_DIRECTORIES "${CMAKE_CURRENT_LIST_DIR}/Mobile")
  endif()
  replace_checked(engine "luaL_openlibs(L);  /* open libraries */" "luaL_openlibs(L);\n\t\textern void mobile_install_vm(lua_State *); mobile_install_vm(L);")
endif()
if(observe AND TOME_LAB)
  string(APPEND engine "\nvoid qa_inject_error(void) { if (!last_lua_error_head) { new_lua_error(\"expected-local-control\"); add_lua_error(\"@qa-native\",147,\"dispatch\"); } }\n")
endif()
file(CONFIGURE OUTPUT main_android.c CONTENT "#include \"mobile.h\"\n@engine@" @ONLY)
set_source_files_properties(${S}/main.c PROPERTIES HEADER_FILE_ONLY TRUE)
target_sources(main PRIVATE ${CMAKE_CURRENT_BINARY_DIR}/main_android.c)
if(NOT TOME_LUAJIT21)
# Lua 5.1 allocates bytes beyond the TString header. Scan the known payload
# explicitly, keeping Android bounds checking for all libc calls enabled.
file(READ ${S}/lua/lgc.c gc)
replace_checked(gc "weakkey = (strchr(svalue(mode), 'k') != NULL);" [=[
    const char *flags = svalue(mode);
    for (size_t i=0; i<tsvalue(mode)->len && flags[i]; ++i) {
      if (flags[i]=='k') weakkey=1;
      if (flags[i]=='v') weakvalue=1;
    }]=])
replace_checked(gc "weakvalue = (strchr(svalue(mode), 'v') != NULL);" "")
file(CONFIGURE OUTPUT lgc_android.c CONTENT "@gc@" @ONLY)
set_source_files_properties(${S}/lua/lgc.c PROPERTIES HEADER_FILE_ONLY TRUE)
target_sources(main PRIVATE ${CMAKE_CURRENT_BINARY_DIR}/lgc_android.c)


# Match LuaJIT's %s behaviour for non-string values, including entity tables.
file(READ ${S}/lua/lstrlib.c strings)
replace_checked(strings "case 's': {\n          size_t l;" "case 's': {\n          size_t l;\n          if(!lua_isstring(L,arg)){lua_getglobal(L,\"tostring\");lua_pushvalue(L,arg);lua_call(L,1,1);lua_replace(L,arg);}")
file(CONFIGURE OUTPUT strings_android.c CONTENT "@strings@" @ONLY)
set_source_files_properties(${S}/lua/lstrlib.c PROPERTIES HEADER_FILE_ONLY TRUE)
target_sources(main PRIVATE ${CMAKE_CURRENT_BINARY_DIR}/strings_android.c)
endif()
target_link_options(main PRIVATE -Wl,--wrap=glShaderSourceARB)
# Optional patches never update archives or files in Original.
option(TOME_PATCH_PROBE "Run isolated Android regression cases in a thin build" OFF)
if(TOME_MOBILE_HOOKS)
  set(hooks "${CMAKE_CURRENT_LIST_DIR}/Mobile")
  set(inc "${CMAKE_CURRENT_BINARY_DIR}/mobile_rules.inc")
  option(TOME_SWEEP "Isolated runtime tests only" OFF)
  option(TOME_LAB "Private resident lab APK, never for distribution" OFF)
  option(TOME_LOCAL_CHOICES "Expose offline ToME options in the Addons dialog" OFF)
  if(TOME_LOCAL_CHOICES)
    set(local_choices_input  "${hooks}/LocalChoices.py" "${hooks}/LocalChoices.lua" "${hooks}/Equipment.lua"

        "${S}/../game/modules/boot-te4-1.7.6.team" "${S}/../game/addons/tome-possessors.teaa")
  endif()
  if(TOME_LAB)
    if(TOME_SWEEP OR TOME_PATCH_PROBE OR NOT CMAKE_CURRENT_BINARY_DIR MATCHES "/lab-native$")
      message(FATAL_ERROR "Lab requires a separate lab-native directory without embedded tests")
    endif()
    set_property(SOURCE "${C}/mobile.c" "${hooks}/loader.c" APPEND PROPERTY COMPILE_DEFINITIONS TOME_LAB)
  endif()
  if(TOME_SWEEP)
    set_property(SOURCE "${C}/mobile.c" "${hooks}/loader.c" APPEND PROPERTY COMPILE_DEFINITIONS TOME_SWEEP)
    set(sweep_input "${CMAKE_CURRENT_BINARY_DIR}/sweep.lua")
  endif()
  add_custom_command(OUTPUT "${inc}"
    DEPENDS "${hooks}/OfficialWeb.py" "${hooks}/FirstRun.lua" "${S}/../game/modules/boot-te4-1.7.6.team"
    DEPENDS "${hooks}/ProfileRules.py" "${hooks}/ProfileSession.lua" "${hooks}/ProfileWorker.lua" "${hooks}/ProfileData.lua"
    DEPENDS "${hooks}/TouchGround.lua" "${hooks}/BumpMode.lua"
    DEPENDS "${hooks}/DeveloperBoot.lua" "${hooks}/DeveloperGame.lua" "${hooks}/Designer.lua"
      "${S}/../game/addons/tome-remote-designer.teaa"
    DEPENDS "${S}/../game/profile-thread/Client.lua" "${S}/../game/profile-thread/UserChat.lua" "${S}/../game/profile-thread/init.lua"
    DEPENDS "${hooks}/../Upstream/FovCallbacks.py" "${hooks}/../Upstream/ReadProtection.py"
    COMMAND python "${hooks}/generate.py" "${S}/.." "${inc}" "${TOME_PATCH_PROBE}" "${TOME_SWEEP}" "${TOME_LUAJIT21}" "${TOME_COCO}" "${TOME_UPSTREAM_FIXES}" "${TOME_SAVE_COMMIT}" "${TOME_LOCAL_CHOICES}"
    DEPENDS ${local_choices_input} "${hooks}/SkillBar.lua" "${hooks}/Hud.lua" "${hooks}/Sheet.lua" "${hooks}/ActorTooltip.lua" "${hooks}/BuffOpacity.py" "${hooks}/CombatText.lua" "${hooks}/DepthCache.lua" "${hooks}/Endless.lua"
    DEPENDS ${sweep_input} "${hooks}/../Upstream/SaveIntegrity.py" "${hooks}/../Upstream/EffectClass.lua"  "${hooks}/generate.py" "${hooks}/FocusWhip.lua" "${hooks}/WeaponConversion.lua" "${hooks}/EquippedReset.lua" "${hooks}/MindstarSets.lua" "${hooks}/ArtifactOwner.lua" "${hooks}/Talent.lua" "${hooks}/Camera.lua" "${hooks}/SaveQueue.lua" "${hooks}/PhaseShift.lua" "${hooks}/Focusing.lua" "${hooks}/Malleable.lua" "${hooks}/Infusion.lua" "${hooks}/ErrorLog.lua"
      "${S}/../game/engines/te4-1.7.6.teae" "${S}/../game/modules/tome-1.7.6.team"
    VERBATIM)
  target_sources(main PRIVATE "${hooks}/loader.c" "${inc}")
  target_include_directories(main PRIVATE "${CMAKE_CURRENT_BINARY_DIR}")
  target_link_options(main PRIVATE -Wl,--wrap=luaL_loadfile)
endif()
if(TOME_LAB AND TOME_SAVE_COMMIT)
  set(qa_fault "${CMAKE_CURRENT_LIST_DIR}/Mobile/SaveFault.c")
  set_property(SOURCE "${qa_fault}" "${CMAKE_CURRENT_BINARY_DIR}/serial_android.c"
               APPEND PROPERTY COMPILE_DEFINITIONS TOME_LAB)
  target_sources(main PRIVATE "${qa_fault}")
  target_link_options(main PRIVATE -Wl,--wrap=PHYSFS_write)
endif()
