# SDL_image's stb path wraps RGB24 pixel buffers without SDL's usual row padding.
# Only the generated core_lua.c changes. Disable this option for A/B builds.
option(TOME_TEXTURE_PITCH "Match texture uploads to the SDL pixel row stride" ON)
if(TOME_TEXTURE_PITCH)
  set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${S}/core_lua.c")
  file(SHA256 "${S}/core_lua.c" texture_source_hash)
  if(NOT texture_source_hash STREQUAL "9006a07b9ba0581d916e5e2f2e2f2f287aa9964710e82137ddac0039497d8f04")
    message(FATAL_ERROR "Review texture upload for this engine version")
  endif()
  set(upload "glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, s->w, s->h, texture_format, GL_UNSIGNED_BYTE, s->pixels);")
  string(FIND "${core}" "${upload}" first_upload)
  string(FIND "${core}" "${upload}" last_upload REVERSE)
  if(first_upload LESS 0 OR NOT first_upload EQUAL last_upload)
    message(FATAL_ERROR "Expected exactly one SDL surface texture upload")
  endif()
  set(upload_with_pitch [=[
/* A tight RGB24 image can end exactly at the last pixel. UNPACK, unlike
           PACK for screenshots, controls how the next source row is found. */
        const int tight_rgb = s->format->BytesPerPixel == 3 &&
                              s->pitch == s->w * 3 && (s->pitch & 3);
        GLint saved_unpack = 1;
        if (tight_rgb) {
                glGetIntegerv(GL_UNPACK_ALIGNMENT, &saved_unpack);
                if (saved_unpack != 1) glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        }
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, s->w, s->h, texture_format, GL_UNSIGNED_BYTE, s->pixels);
        if (tight_rgb && saved_unpack != 1)
                glPixelStorei(GL_UNPACK_ALIGNMENT, saved_unpack);]=])
  string(REPLACE "${upload}" "${upload_with_pitch}" core "${core}")
endif()
