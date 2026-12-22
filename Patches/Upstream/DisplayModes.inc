/* SDL1 compatibility code leaked per call and returned (SDL_Rect **)-1
 * for transient modes. Stream to Lua in the same format order without
 * leaving native allocations behind, even on a Lua allocation failure. */
static int sdl_get_modes_list(lua_State *L)
{
    static const int depths[] = { 32, 24, 16 };
    const int display = GetVideoDisplay();
    const int count = SDL_GetNumDisplayModes(display);
    int nb = 0;
    lua_newtable(L);
    if (count < 0) {
        fprintf(stderr, "[Video] Cannot enumerate display %d: %s\n", display, SDL_GetError());
        return 1; /* engine/init.lua selects its built-in fallback */
    }
    for (int pass = 0; pass < 3; ++pass) {
        int prev_w = 0, prev_h = 0;
        for (int i = 0; i < count; ++i) {
            SDL_DisplayMode mode = {0};
            if (SDL_GetDisplayMode(display, i, &mode) < 0) {
                if (!pass) fprintf(stderr, "[Video] Skipping unavailable mode %d: %s\n", i, SDL_GetError());
                continue;
            }
            if (mode.w <= 0 || mode.h <= 0) {
                if (!pass) fprintf(stderr, "[Video] Invalid mode %d (%dx%d)\n", i, mode.w, mode.h);
                continue;
            }
            const int bits = SDL_BYTESPERPIXEL(mode.format) <= 2
                ? (int)SDL_BITSPERPIXEL(mode.format) : (int)SDL_BYTESPERPIXEL(mode.format) * 8;
            if (bits != depths[pass] || (prev_w == mode.w && prev_h == mode.h)) continue;
            prev_w = mode.w; prev_h = mode.h;
            lua_createtable(L, 0, 2);
            lua_pushinteger(L, mode.w); lua_setfield(L, -2, "w");
            lua_pushinteger(L, mode.h); lua_setfield(L, -2, "h");
            lua_rawseti(L, -2, ++nb);
        }
    }
    return 1;
}
