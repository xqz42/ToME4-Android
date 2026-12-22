# The producer, worker and Lua consumer must change together.
option(TOME_ATOMIC_SAVE "Check writer results and commit save files using POSIX rename" ON)
set(TOME_SAVE_COMMIT OFF)
if(TOME_MOBILE_HOOKS AND TOME_NATIVE_CORE_FIXES AND TOME_ATOMIC_SAVE)
  set(TOME_SAVE_COMMIT ON)
  file(SHA256 "${S}/main.c" save_main_digest)
  if(NOT save_main_digest STREQUAL "8359b9c86572d3b5ad5c5e6db632f3225e3a1154b2d1e30d3aae0503b581e79b")
    message(FATAL_ERROR "Review save thread shutdown for changed main.c")
  endif()
  # Lua closes first so no new job can arrive. PhysFS stays valid while
  # submitted archives drain. Normal SDL quit bypasses both VM reboot paths.
  set(save_join "{ extern void tome_save_shutdown(void); tome_save_shutdown(); }")
  replace_checked(engine "PHYSFS_deinit();" "${save_join} PHYSFS_deinit();")
  replace_checked(engine "// Clean up locks." "${save_join}\n\t// Clean up locks.")
  string(REGEX MATCHALL "tome_save_shutdown\\(\\)" save_shutdown_sites "${engine}")
  list(LENGTH save_shutdown_sites save_shutdown_count)
  if(NOT save_shutdown_count EQUAL 3)
    message(FATAL_ERROR "Expected two filesystem resets and one final shutdown")
  endif()
  set(save_transform "${CMAKE_CURRENT_LIST_DIR}/SaveIntegrity.py")
  set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${save_transform}"
      "${CMAKE_CURRENT_LIST_DIR}/SaveCommit.inc" "${S}/serial.c" "${S}/zlib/ioapi.c")
  execute_process(COMMAND python -B -X utf8 "${save_transform}" "${S}" "${CMAKE_CURRENT_BINARY_DIR}"
                  COMMAND_ERROR_IS_FATAL ANY)
  set_source_files_properties("${S}/serial.c" "${S}/zlib/ioapi.c" PROPERTIES HEADER_FILE_ONLY TRUE)
  target_sources(main PRIVATE "${CMAKE_CURRENT_BINARY_DIR}/serial_android.c"
      "${CMAKE_CURRENT_BINARY_DIR}/save_ioapi_android.c")
endif()
