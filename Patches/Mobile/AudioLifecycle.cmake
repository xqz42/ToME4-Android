# SDL blocks the engine thread but only pauses its own audio clients.
# Keep T-Engine's OpenAL Soft context, buffers and playing sources intact.
option(TOME_AUDIO_LIFECYCLE "Suspend OpenAL with the Android SDL surface" OFF)
if(TOME_AUDIO_LIFECYCLE)
  file(SHA256 "${S}/main.c" audio_main_hash)
  file(SHA256 "${S}/music.c" audio_music_hash)
  if(NOT audio_main_hash STREQUAL "8359b9c86572d3b5ad5c5e6db632f3225e3a1154b2d1e30d3aae0503b581e79b"
     OR NOT audio_music_hash STREQUAL "8dd2eeb01f96cefadd7836238e9fbae3800c710522e86afd071ebfd178ca2236")
    message(FATAL_ERROR "Review OpenAL ownership, SDL event pump and looping sources")
  endif()
  set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${S}/main.c" "${S}/music.c")
  replace_checked(engine "if (SDL_VideoInit(NULL) != 0)" [=[
    SDL_SetHint(SDL_HINT_ANDROID_BLOCK_ON_PAUSE, "1");
    if (SDL_VideoInit(NULL) != 0)]=])
  replace_checked(engine "if (SDL_NumJoysticks() >= 1) {" [=[
    extern void tome_audio_install(void), tome_audio_check(void), tome_audio_finish(void);
    tome_audio_install();
    if (SDL_NumJoysticks() >= 1) {]=])
  replace_checked(engine "while (!exit_engine)\n\t{" [=[while (!exit_engine)
    {
        tome_audio_check();]=])
  replace_checked(engine "// Clean up locks." "tome_audio_finish();\n\t// Clean up locks.")
  # Observe one looping static source without retaining a Lua object or
  # restarting a track that the player has stopped.
  file(READ "${S}/music.c" music)
  replace_checked(music "if (s->sound->type == SOUND_STATIC) alSourcei(s->source, AL_LOOPING, lua_toboolean(L, 2));" [=[
        if (s->sound->type == SOUND_STATIC) {
            extern void tome_audio_observe(unsigned int);
            alSourcei(s->source, AL_LOOPING, lua_toboolean(L, 2));
            if (lua_toboolean(L, 2)) tome_audio_observe(s->source);
        }]=])
  file(CONFIGURE OUTPUT music_android.c CONTENT "@music@" @ONLY)
  set_source_files_properties("${S}/music.c" PROPERTIES HEADER_FILE_ONLY TRUE)
  target_sources(main PRIVATE "${CMAKE_CURRENT_BINARY_DIR}/music_android.c"
                              "${CMAKE_CURRENT_LIST_DIR}/AudioLifecycle.c")
endif()
