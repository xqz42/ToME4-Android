option(TOME_CALLBACK_BOUNDARIES "Keep SDL wait and map Lua references valid" ON)
option(TOME_CONTINUOUS_CAMERA "Sub-tile Android camera with continuous pinch" ON)
if(TOME_NATIVE_CORE_FIXES AND TOME_CALLBACK_BOUNDARIES)
  file(SHA256 "${S}/main.c" callback_main_digest)
  if(NOT callback_main_digest STREQUAL "8359b9c86572d3b5ad5c5e6db632f3225e3a1154b2d1e30d3aae0503b581e79b")
    message(FATAL_ERROR "Review traceback and VM shutdown sites in main.c")
  endif()
  set(callback_file "${CMAKE_CURRENT_LIST_DIR}/LuaCallbacks.py")
  set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${callback_file}" "${S}/wait.c" "${S}/map.c" "${S}/main.c")
  set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${CMAKE_CURRENT_LIST_DIR}/../Mobile/SmoothMap.py" "${S}/map.h")
  if(TOME_CONTINUOUS_CAMERA)
    set_property(SOURCE "${CMAKE_CURRENT_LIST_DIR}/../Mobile/loader.c" APPEND PROPERTY COMPILE_DEFINITIONS TOME_CONTINUOUS_CAMERA)
  endif()
  execute_process(COMMAND python -B -X utf8 "${callback_file}" "${S}" "${CMAKE_CURRENT_BINARY_DIR}" "${TOME_CONTINUOUS_CAMERA}"
                  COMMAND_ERROR_IS_FATAL ANY)
  set_source_files_properties("${S}/wait.c" "${S}/map.c" PROPERTIES HEADER_FILE_ONLY TRUE)
  target_sources(main PRIVATE "${CMAKE_CURRENT_BINARY_DIR}/wait_android.c" "${CMAKE_CURRENT_BINARY_DIR}/map_android.c")
  # Never pass a null lua_tostring result to strdup in new_lua_error.
  replace_checked(engine [=[printf("Lua Error: %s\n", lua_tostring(L, 1));]=] [=[
    const char *message = lua_tostring(L, 1);
    char fallback[96];
    if (!message) {
        snprintf(fallback, sizeof(fallback), "Lua error object (%s)", luaL_typename(L, 1));
        message = fallback;
    }
    printf("Lua Error: %s\n", message);]=])
  replace_checked(engine "new_lua_error(lua_tostring(L, 1));" "new_lua_error(message);")
  replace_checked(engine "lua_close(L);" "{ extern void tome_wait_shutdown(lua_State *); tome_wait_shutdown(L); lua_close(L); }")
  string(REGEX MATCHALL "tome_wait_shutdown\\(L\\)" teardown_sites "${engine}")
  list(LENGTH teardown_sites shutdown_count)
  if(NOT shutdown_count EQUAL 2)
    message(FATAL_ERROR "Expected exactly two VM shutdown sites")
  endif()
endif()
