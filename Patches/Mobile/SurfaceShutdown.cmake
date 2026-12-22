# T-Engine 1.7.6 leaves its desktop window alive on exit. Android destroys the
# Java Surface after SDL_main returns, when its GL owner can no longer unbind.
option(TOME_SURFACE_SHUTDOWN "Release the Android GL window from its owning thread" ON)
if(TOME_SURFACE_SHUTDOWN)
  file(SHA256 "${S}/main.c" shutdown_main_hash)
  if(NOT shutdown_main_hash STREQUAL "8359b9c86572d3b5ad5c5e6db632f3225e3a1154b2d1e30d3aae0503b581e79b")
    message(FATAL_ERROR "Review T-Engine shutdown for the new main.c")
  endif()
  set(exit_hook "//\tSDL_Quit();\n\tprintf(\"SDL shutdown complete\\n\");")
  string(FIND "${engine}" "${exit_hook}" exit_start)
  string(FIND "${engine}" "${exit_hook}" exit_end REVERSE)
  if(exit_start LESS 0 OR NOT exit_start EQUAL exit_end)
    message(FATAL_ERROR "Expected one T-Engine shutdown after restoring gamma")
  endif()
  # SDL_GL_DeleteContext unbinds its current context. Android_DestroyWindow
  # takes Android_ActivityMutex and drops Android_Window and the ANativeWindow.
  # The remaining SDL/JNI lifecycle belongs to the Java activity.
  replace_checked(engine "${exit_hook}" [=[
    if (maincontext != NULL) {
        SDL_GL_DeleteContext(maincontext);
        maincontext = NULL;
    }
    if (window != NULL) {
        SDL_DestroyWindow(window);
        window = NULL;
    }
    if (SDL_GL_GetCurrentContext() || SDL_GL_GetCurrentWindow()) {
        fprintf(stderr, "[Mobile] GL shutdown failed: context or window still current\n");
    } else {
        printf("[Mobile] Android GL window released on SDL thread\n");
    }
]=])
endif()
