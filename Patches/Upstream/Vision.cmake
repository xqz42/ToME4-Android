# Checked 1.7.6-only transforms, compiled in the build directory.
if(TOME_NATIVE_CORE_FIXES)
  set(fov_input "${S}/fov.c")
  set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${fov_input}")
  file(SHA256 "${fov_input}" fov_digest)
  if(NOT fov_digest STREQUAL "d3bdedc4ce28f0c05ff8a9c2ff9ff709a3752f2fe5baced6a323caece9547dbe")
    message(FATAL_ERROR "Review upstream fov.c before enabling the cache fix")
  endif()
  file(READ "${fov_input}" vision)
  function(fov_replace before after count)
    set(tail "${vision}")
    set(hits 0)
    string(LENGTH "${before}" length)
    while(TRUE)
      string(FIND "${tail}" "${before}" at)
      if(at LESS 0)
        break()
      endif()
      math(EXPR hits "${hits}+1")
      math(EXPR at "${at}+${length}")
      string(SUBSTRING "${tail}" ${at} -1 tail)
    endwhile()
    if(NOT hits EQUAL count)
      message(FATAL_ERROR "Unexpected match count ${hits} for FOV transform ${before}")
    endif()
    string(REPLACE "${before}" "${after}" result "${vision}")
    set(vision "${result}" PARENT_SCOPE)
  endfunction()
  # Both beams were losing a successfully validated cache immediately after
  # the Lua callbacks had been referenced. The angle overload also checked
  # slot 12 (the callback) while its optional cache is actually argument 13.
  fov_replace("auxiliar_checkclass(L, \"fov{cache}\", 12);" "auxiliar_checkclass(L, \"fov{cache}\", 13);" 1)
  fov_replace("fov.opaque_ref = luaL_ref(L, LUA_REGISTRYINDEX);\n\tfov.cache = NULL;\n\tfov.w = w;"
              "fov.opaque_ref = luaL_ref(L, LUA_REGISTRYINDEX);\n\tfov.w = w;" 2)
  fov_replace("lua_pushboolean(L, cache->cache[x + y * cache->w]);"
              "if (x < 0 || y < 0 || x >= cache->w || y >= cache->h) return 0;\n\tlua_pushboolean(L, cache->cache[x + y * cache->w]);" 1)
  fov_replace("\t\treturn fov->cache->cache[x + y * fov->cache->w];"
              "\t\tif (x >= fov->cache->w || y >= fov->cache->h) return TRUE;\n\t\treturn fov->cache->cache[x + y * fov->cache->w];" 1)
  fov_replace("struct lua_fovcache *cache = (struct lua_fovcache*)lua_newuserdata"
              "if (x < 1 || y < 1 || x > INT_MAX / y) return luaL_error(L, \"invalid FOV dimensions\");\n\tstruct lua_fovcache *cache = (struct lua_fovcache*)lua_newuserdata" 1)
  fov_replace("cache->cache = calloc(x * y, sizeof(bool));"
              "cache->cache = calloc((size_t)x * y, sizeof(bool));\n\tif (!cache->cache) return luaL_error(L, \"FOV cache allocation failed\");" 1)
  file(CONFIGURE OUTPUT fov_android.c CONTENT "#include <limits.h>\n@vision@" @ONLY)
  set_source_files_properties("${fov_input}" PROPERTIES HEADER_FILE_ONLY TRUE)
  target_sources(main PRIVATE "${CMAKE_CURRENT_BINARY_DIR}/fov_android.c")
endif()
