"""1.7.6 游戏账号。只对校验过的内存副本生成倒序编辑，并给主机测试复用。"""
import difflib
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile
import zlib

PLAYER = "engine/PlayerProfile.lua"
CLIENT = "profile-thread/Client.lua"
CHAT = "engine/UserChat.lua"
PUSH = "profile-thread/UserChat.lua"
THREAD = "profile-thread/init.lua"
MENU = "mod/dialogs/MainMenu.lua"
SOURCES = {
    PLAYER: "76aed7396aca0f90ad6dd5998f3553d8855b1effbd2e4ef086a45a3ee4e936d3",
    CLIENT: "fdd4ef16bb86e2e45dd711bbc93bb7232a29fe1d0866741c490dabee784b3909",
    THREAD: "ea47c94e82250f7ed2e5cd3cfbe234169d7af38aa2b649671d3999c2614e7bc4",
    PUSH: "3078e30d3ae5926f2d41985bb4c6999b479a14fcb6ba37231b8d9b35f32f804a",
    CHAT: "8fac0fc269df8ef1b63ae2f835112ece823f9a717e098147da071d6799b50612",
    MENU: "88306329dbbce29de1b6dbfb931432b092b6ffe314f1733af93ab2e9afca55ea",
}


def include(name):
    return Path(__file__).with_name("Profile" + name + ".lua").read_text("utf8") + "\n"


def adapt(path, text):
    def one(old, new, count=1):
        nonlocal text
        if text.count(old) != count:
            raise ValueError(f"{path} 请复核 {old[:60]} 的匹配数量")
        text = text.replace(old, new)

    def block(start, end, replacement):
        nonlocal text
        a = text.index(start)
        b = text.index(end, a+len(start))
        text = text[:a]+replacement+"\n"+text[b:]

    mode = ("local mobileMode, sessionActive = assert(__tomeLinkMode), assert(__tomeSessionActive)\n"
            "__tomeLinkMode, __tomeSessionActive = nil, nil\n")
    if path == PLAYER:
        # Never open imported desktop password files, migrate their contents or
        # erase a user's desktop profile when the Android session signs out.
        block("function _M:start()", "function _M:addStatFields", "")
        block("function _M:performlogin(", "function _M:performloginSteam(", "")
        block("function _M:logOut()", "function _M:getConfigs(", "")
        block("function _M:newProfile(", "function _M:entityVaultPoke(", "")
        one('local d = "/current-profile/generic/"\n\tfor i, file in ipairs(fs.list(d)) do\n\t\tif file:find(".profile$") then',
            'local d = "/current-profile/generic/"\n\tfor i, file in ipairs(fs.list(d)) do\n\t\tif file ~= "online.profile" and file ~= "onlinesteam.profile" and file:find("%.profile$") then')
        one('print("[PROFILE] Main thread got authed", self.auth.name)',
            'if not self.auth then self.auth_last_error="invalid account data"; return end; '
            'self.login=self.auth.login; print("[MobileProfile] game session active")')
        one("self.auth_last_error = e.reason", "self.auth = nil; self.auth_last_error = e.reason")
        one("timeout = timeout or 120", "timeout = timeout or 200")
        one("while not stop do", "while not stop and not config.settings.disable_all_connectivity do")
        # Explicit refusal for push events even if a .cfg changed mid-session.
        block("function _M:eventPushCode(e)", "function _M:eventChat(e)",
              'function _M:eventPushCode(e) print("[MobileProfile] remote event disabled") end')
        one("local data = zlib.decompress(e.data):unserialize()",
            'if e.kind == "online" or e.kind == "onlinesteam" then return end\n\tlocal data = profileData(zlib.decompress(e.data))')
        one("self.funfacts = zlib.decompress(e.data):unserialize()",
            'self.funfacts = profileData(zlib.decompress(e.data)); if self.funfacts and not sessionActive() then sessionActive(2) end')
        for expr in ("evt", "e.ok", "e", "ok"):
            one(" "+expr+":unserialize()", " profileData("+expr+")")
        one("e.news:unserialize()", "profileData(e.news)")
        one("if evt.e == specific then return evt end", "if not evt then return end; if evt.e == specific then return evt end")
        return mode + include("Data") + text + "\n" + include("Session")
    if path == CLIENT:
        block("local debug = false", "function _M:init()", "")
        block("function _M:connected()", "function _M:step()", "-- INSERT PROFILE TRANSPORT")
        block("function _M:handleOrder(o)", "function _M:orderGetNews(o)", "")
        one("local e = data:unserialize()", "local e = profileData(data); if not e or type(e.e) ~= 'string' then close(self,'psock'); return false end")
        one("if body then body = body:unserialize() end", "if body then body = profileData(body) end")
        one("table.serialize{title=title, body=body}", "table.serialize{title=title, body=mobileNews(body)}")
        one('if l then print("[PROFILE] req/rep thread got unwanted data", l) end',
            'if l then print("[MobileProfile] unexpected server response") end')
        one("core.game.sleep(10)", "core.game.sleep(self.sock and 25 or 180)")
        text = text.replace("self.sock:send(", "self:sendBytes(")
        one("-- INSERT PROFILE TRANSPORT", include("Worker"))
        if text.count("self.sock:send(") != 1:
            raise ValueError("账号发送路径发生变化")
        # Do not relay arbitrary remote event code into the game VM.
        text = text[:text.index("function _M:pushCode(e)")] + 'function _M:pushCode(e) print("[MobileProfile] remote event rejected") end\n'
        return mode + include("Data") + text
    if path == THREAD:
        one('print("[PROFILE THREAD] error", res)',
            'print("[PROFILE THREAD] error", (tostring(res):match("^[^\\n]+") or ""):sub(1,150)); c:disconnect(); core.game.sleep(200)')
    if path == PUSH:
        # Avoid copying chat or whisper contents into exportable logs.
        text = "".join(line for line in text.splitlines(keepends=True) if 'print("[USERCHAT]' not in line)
        one("local data = self.client.psock:receive(e.size)",
            'local size = tonumber(e.size); if not size or size < 0 or size > 4194304 then self.client:disconnect(); return end; '
            'local data = self.client.psock:receive(size); if not data then self.client:disconnect(); return end')
    if path == CHAT:
        for expr, n in (("data", 1), ("e.data", 1), ("zlib.decompress(e.data)", 1), ("zlib.decompress(data)", 2)):
            one(" "+expr+":unserialize()", " profileData("+expr+")", n)
        text = include("Data") + text
    if path == MENU:
        one("fct=function() self:register() end", "fct=registerSite")
        one("function _M:updateUI()", "function _M:updateUI() loginField(0)")
        marker = "uis[#uis+1] = {left=10, bottom=bt.h + self.c_login.h"
        one(marker, "self.c_login.on_focus_change=function(_,v) loginField(v and 1 or 0) end; "
            "self.c_pass.on_focus_change=function(_,v) loginField(v and 2 or 0) end; " + marker)
        one("game:createProfile({create=false, login=self.c_login.text, pass=self.c_pass.text})",
            'local pass=self.c_pass.text; self.c_pass:setText(""); game:createProfile({create=false, login=self.c_login.text, pass=pass})')
        text = ("local registerSite, loginField=assert(__tomeRegisterSite),assert(__tomeLoginField); "
                "__tomeRegisterSite,__tomeLoginField=nil,nil\n" + text)
    return text


def emit_profile(root, out):
    result = {}
    commands = []
    with ZipFile(root/"engines/te4-1.7.6.teae") as engine, ZipFile(root/"modules/boot-te4-1.7.6.team") as boot:
        for path, sha in SOURCES.items():
            raw = ((root/path).read_bytes() if path.startswith("profile-thread/") else
                   (boot if path == MENU else engine).read(path))
            if hashlib.sha256(raw).hexdigest() != sha:
                raise ValueError("联机补丁需重新核对 " + path)
            cooked = adapt(path, raw.decode("utf8")).encode("utf8")
            out.append('{"%s", %d, %du, ""},' % (path, len(raw), zlib.crc32(raw)))
            before, after = raw.splitlines(True), cooked.splitlines(True)
            commands.append('if(!strcmp((PATH),"%s")){' % path)
            for action, a, b, i, j in reversed(difflib.SequenceMatcher(None, before, after, autojunk=False).get_opcodes()):
                if action == "equal":
                    continue
                start, end = len(b"".join(before[:a])), len(b"".join(before[:b]))
                edit = b"".join(after[i:j])
                commands.append("SPLICE(%d,%d,%s)" % (start, end-start, json.dumps(edit.decode("utf8"), ensure_ascii=False)))
                raw = raw[:start]+edit+raw[end:]
            if raw != cooked:
                raise ValueError("联机拼接不一致 " + path)
            commands.append("}")
            result[path] = cooked
    out.append("#define MOBILE_PROFILE_EDITS(PATH,SPLICE) " + " ".join(commands))
    return result
