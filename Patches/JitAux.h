/* The 1.7.6 tree bundles LPeg and LuaExpat with Lua 5.0 compatibility
 * spellings. Match the shipped PUC 5.1 lauxlib.h on the JIT build only. */
#include <limits.h>
#define luaL_reg luaL_Reg
#define lua_unref(L,ref) luaL_unref((L), LUA_REGISTRYINDEX, (ref))
#define lua_getref(L,ref) lua_rawgeti((L), LUA_REGISTRYINDEX, (ref))
