"""Render fractional camera positions while retaining integer T-Engine grid IDs."""
import hashlib


def change(text, old, new, count=1):
    if text.count(old) != count:
        raise ValueError("Review 1.7.6 camera site " + old[:64])
    return text.replace(old, new)


def apply(src, files):
    # map.c is the only translation unit using the private map_type declaration.
    # LuaCallbacks has already checked the complete original map.c SHA-256.
    raw = (src / "map.h").read_bytes()
    if hashlib.sha256(raw).hexdigest() != "d279c1cf7a3085f7c486eecb632e94aee12e7661751a347fc83dad689357f409":
        raise ValueError("Review 1.7.6 map_type")
    header = raw.decode("utf8").replace("\r\n", "\n")
    files["map_camera.h"] = change(header, "int tile_w, tile_h;", "float tile_w, tile_h;")
    text = change(files["map_android.c"], '#include "map.h"', '#include "map_camera.h"')
    text = change(text, "map->mx = mx;\n\tmap->my = my;", """map->mx = mx;
    map->my = my;
    map->oldmx = (float)mx;
    map->oldmy = (float)my;
    map->used_animdx = map->used_animdy = 0.f;""")
    text = change(text, "int tile_w = luaL_checknumber(L, 2);\n\tint tile_h = luaL_checknumber(L, 3);",
                  """float tile_w = (float)luaL_checknumber(L, 2);
    float tile_h = (float)luaL_checknumber(L, 3);
    if (!(tile_w > 0.f && tile_w <= 65536.f && tile_h > 0.f && tile_h <= 65536.f))
        return luaL_error(L, "invalid map zoom");""")
    # The texture is indexed by world coordinates, independent of zoom. A
    # pinch must not allocate and clear the fog buffer on every sample.
    text = change(text, "map->seen_changed = TRUE;\n\tsetup_seens_texture(map);",
                  """map->seen_changed = TRUE;
    if (!map->seens_texture || !map->seens_map) setup_seens_texture(map);""")
    # A follow-player animation must start at the actual rendered origin,
    # even after a manual pan stopped between grid coordinates.
    text = change(text, """// Not moving, use starting point
		if (!map->move_max)
		{
			map->oldmx = map->mx;
			map->oldmy = map->my;
		}
		// Already moving, compute starting point
		else""", """// An idle oldmx/oldmy already contains the displayed position.
        if (map->move_max)""")
    text = change(text, "map->oldmx = x;\n\t\tmap->oldmy = y;", """/* The optional fifth/sixth arguments are tile fractions.
         * No indices, path finding, or visibility tests use fractional IDs. */
        float fx = (float)luaL_optnumber(L, 5, 0);
        float fy = (float)luaL_optnumber(L, 6, 0);
        if (!(fx >= 0 && fx <= 1 && fy >= 0 && fy <= 1))
            return luaL_error(L, "invalid map scroll fraction");
        map->oldmx = (float)x + fx;
        map->oldmy = (float)y + fy;""")
    text = change(text, "float mapdx = 0, mapdy = 0;", """float mapdx = map->mx - map->oldmx;
    float mapdy = map->my - map->oldmy;""")
    # Keep the tile mesh, map-object callbacks, grid, and fog of war in one
    # coordinate system. Rounding each origin before multiplying causes drift.
    text = change(text, "int tile_w = map->tile_w;\n\tint tile_h = map->tile_h;",
                  "float tile_w = map->tile_w;\n\tfloat tile_h = map->tile_h;")
    text = change(text, "int scrollx, int scrolly, int bdx, int bdy, float dz",
                  "float scrollx, float scrolly, float bdx, float bdy, float dz", 2)
    for old in ("int dx = scrollx + bdx;", "int dy = scrolly + bdy;",
                "int dx = i * map->tile_w;", "int dy = j * map->tile_h + (i & map->is_hex) * map->tile_h / 2;",
                "int w = (map->seens_map_w) * map->tile_w;", "int h = (map->seens_map_h) * map->tile_h;"):
        text = change(text, old, "float" + old[3:])
    for start in ("static int map_draw_seen_texture(lua_State *L)", "static int map_to_screen(lua_State *L)"):
        idx = text.index(start)
        end = text.index("\n}", idx)
        body = text[idx:end]
        for key in ("x", "y"):
            body = change(body, "int " + key + " = lua", "float " + key + " = lua")
        text = text[:idx] + body + text[end:]
    for key in ("x", "y"):
        text = change(text, "map->used_animd" + key + " * map->tile_",
                      "(map->used_animd" + key + " + map->oldm" + key +
                      " - floorf(map->oldm" + key + ")) * map->tile_", 2)
    files["map_android.c"] = text
