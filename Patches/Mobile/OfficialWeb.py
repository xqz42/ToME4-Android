"""仅在内存中适配 1.7.6 的首次启动和旧版账号通道。"""
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile


def emit(root, out):
    def add(archive, path, checksum, marker, revised, tag, tail=False):
        with ZipFile(root / archive) as z:
            data = z.read(path)
            crc = z.getinfo(path).CRC
        if hashlib.sha256(data).hexdigest() != checksum or data.count(marker) != 1:
            raise ValueError("请重新核对账号通道 " + path)
        at = data.index(marker)
        size = len(data) - at if tail else len(marker)
        out.append('#define %s(SPLICE) SPLICE(%d,%d,%s)' %
                   (tag, at, size, json.dumps(revised, ensure_ascii=False)))
        out.append('{"%s", %d, %du, ""},' % (path, len(data), crc))

    add("engines/te4-1.7.6.teae", "engine/init.lua",
        "8aba0c74f105c93c16e905ed3786c8f6a02255303bdccca72d904694107593fb",
        b"if config.settings.disable_all_connectivity then",
        "config.settings.disable_all_connectivity = __tomeProfileAllowed ~= true; __tomeProfileAllowed = nil; "
        "config.settings.mobile_profile_session = __tomeProfileSession == true; __tomeProfileSession = nil; "
        "if config.settings.mobile_profile_session then config.settings.allow_online_events = false; config.settings.cheat = false end; "
        "if config.settings.disable_all_connectivity then",
        "MOBILE_PROFILE_POLICY")
    add("modules/boot-te4-1.7.6.team", "mod/dialogs/FirstRun.lua",
        "24b647308ce6bbd45f6f487bd1a1f612a3d7e17d4064effada150e8d328c245d",
        b"function _M:init(text)",
        Path(__file__).with_name("FirstRun.lua").read_text("utf-8"),
        "MOBILE_FIRST_RUN", tail=True)
    from ProfileRules import emit_profile
    return emit_profile(root, out)
