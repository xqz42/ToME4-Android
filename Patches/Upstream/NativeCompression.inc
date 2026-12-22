/* T-Engine 1.7.6. Keep gzip framing. A zlib stream needs less space than
 * a gzip stream. In particular, a valid empty gzip member occupies 20 bytes.
 * Put the output on the Lua stack before creating the z_stream, so OOM does
 * not leak a live deflater or a malloc'ed output buffer. */
#include <limits.h>
static int lua_zlib_compress(lua_State *L)
{
    size_t len;
    const char *data = luaL_checklstring(L, 1, &len);
    if (len > UINT_MAX - (UINT_MAX / 8) - 64U)
        return luaL_error(L, "gzip input exceeds stream capacity");
    /* Default zlib compression bound plus ample room for the gzip wrapper.
     * Check it against the initialized stream's actual bound before use. */
    const uLong cap = compressBound((uLong)len) + 32UL;
    if (cap < len || cap > UINT_MAX)
        return luaL_error(L, "gzip output exceeds stream capacity");
    Bytef *out = (Bytef *)lua_newuserdata(L, (size_t)cap);
    z_stream stream = {0};
    int status = deflateInit2(&stream, Z_BEST_COMPRESSION, Z_DEFLATED,
                              15 + 16, 8, Z_DEFAULT_STRATEGY);
    if (status != Z_OK)
        return luaL_error(L, "gzip initialization failed (%d)", status);
    if (deflateBound(&stream, (uLong)len) > cap) {
        deflateEnd(&stream);
        return luaL_error(L, "gzip output bound changed");
    }
    stream.next_in = (Bytef *)data;
    stream.avail_in = (uInt)len;
    stream.next_out = out;
    stream.avail_out = (uInt)cap;
    status = deflate(&stream, Z_FINISH);
    const size_t written = stream.total_out;
    const uInt unused = stream.avail_in;
    const int ended = deflateEnd(&stream);
    if (status != Z_STREAM_END || unused != 0 || ended != Z_OK)
        return luaL_error(L, "gzip finalization failed (%d, %d)", status, ended);
    lua_pushlstring(L, (const char *)out, written);
    return 1;
}
