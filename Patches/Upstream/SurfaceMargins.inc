/* Upstream 1.7.6. Preserve inclusive bounds and the empty-surface sentinel.
 * A decoded RGB PNG may have three bytes per pixel with no row padding. */
static int sdl_find_empty_margins(lua_State *L)
{
    SDL_Surface **ss = (SDL_Surface**)auxiliar_checkclass(L, "sdl{surface}", 1);
    SDL_Surface *s = *ss;
    if (!s || !s->format) return luaL_error(L, "getEmptyMargins: invalid surface");
    const int bpp = s->format->BytesPerPixel;
    if (bpp < 1 || bpp > 4 || s->format->BitsPerPixel < 8)
        return luaL_error(L, "getEmptyMargins: unsupported pixel format");
    int x1 = s->w, x2 = 0, y1 = s->h, y2 = 0;
    const int lock = SDL_MUSTLOCK(s);
    if (lock && SDL_LockSurface(s) != 0)
        return luaL_error(L, "getEmptyMargins: %s", SDL_GetError());
    for (int y = 0; y < s->h; ++y) {
        const Uint8 *p = (const Uint8 *)s->pixels + (size_t)y * s->pitch;
        for (int x = 0; x < s->w; ++x, p += bpp) {
            Uint32 pixel = 0;
#if SDL_BYTEORDER == SDL_BIG_ENDIAN
            SDL_memcpy((Uint8 *)&pixel + sizeof(pixel) - bpp, p, bpp);
#else
            SDL_memcpy(&pixel, p, bpp);
#endif
            Uint8 r, g, b, a;
            SDL_GetRGBA(pixel, s->format, &r, &g, &b, &a);
            if (!a) continue;
            if (x < x1) x1 = x;
            if (x > x2) x2 = x;
            if (y < y1) y1 = y;
            if (y > y2) y2 = y;
        }
    }
    if (lock) SDL_UnlockSurface(s);
    lua_pushnumber(L, x1);
    lua_pushnumber(L, x2);
    lua_pushnumber(L, y1);
    lua_pushnumber(L, y2);
    return 4;
}
