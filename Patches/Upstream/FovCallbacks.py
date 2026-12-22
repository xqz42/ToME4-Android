"""T-Engine 1.7.6. Preserve Lua line numbers and reject different addon sources."""
import hashlib
import json
import zipfile

DIGEST = "871f7ae2d26266751811d9249e4525b5b0f9d8c88b35272755d7a617885c2bbf"


def spans(raw):
    if hashlib.sha256(raw).hexdigest() != DIGEST:
        raise ValueError("复核 engine/utils.lua 的视野、射线和边界调用")
    edits = []

    def insert(old, new, expected=1, scope=None):
        lo, hi = scope or (0, len(raw))
        token = old.encode()
        if raw.count(token, lo, hi) != expected or old.count("\n") != new.count("\n"):
            raise ValueError("FOV 调用位置或行数已变 " + old[:80])
        for _ in range(expected):
            at = raw.index(token, lo, hi)
            edits.append((at, len(token), new))
            lo = at + len(token)

    # The original reassigns block_corner. Capture the name before constructing
    # the closure so successive lines cannot accidentally share a global.
    old = 'block_corner = type(block_corner) == "function" and block_corner or'
    insert(old, "local what = block_corner; " + old)
    insert('sval = type(val) == "string" and string.lower(val)', 'local sval = type(val) == "string" and string.lower(val)')
    start = raw.index(b"function core.fov.calc_wall(")
    scope = (start, raw.index(b"function core.fov.wall_grids(", start))
    old = "apply(_, x, y)"
    insert(old, "if x < 0 or y < 0 or x >= w or y >= h then return end; " + old, 1, scope)
    # Check before the user-supplied block/apply callback on both halves.
    old = "if halfmax_spots and spots > halfmax_spots or"
    insert(old, "if bx < 0 or by < 0 or bx >= w or by >= h or halfmax_spots and spots > halfmax_spots or", 2, scope)
    insert("if not lx or is_corner_blocked or", "if not lx or lx < 0 or ly < 0 or lx >= w or ly >= h or is_corner_blocked or", 2, scope)
    return sorted(edits, reverse=True)


def emit(root, out):
    name = "engine/utils.lua"
    with zipfile.ZipFile(root / "engines/te4-1.7.6.teae") as z:
        raw = z.read(name)
        commands = []
        revised = raw
        bound = len(raw)
        for at, size, new in spans(raw):
            if at + size > bound:
                raise ValueError("FOV spans overlap")
            revised = revised[:at] + new.encode("utf8") + revised[at + size:]
            commands.append("SPLICE(%d,%d,%s)" % (at, size, json.dumps(new)))
            bound = at
        if revised.count(b"\n") != raw.count(b"\n") or len(commands) != 7:
            raise ValueError("FOV 补丁边界校验失败")
        out.append("#define MOBILE_FOV_EDITS(SPLICE) " + " ".join(commands))
        out.append('{"%s", %d, %du, ""},' % (name, len(raw), z.getinfo(name).CRC))
        return revised
