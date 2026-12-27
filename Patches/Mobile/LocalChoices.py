"""V0.04 离线选项。仅生成装入时的规则，保持源包、账号和原始行号。"""
import json
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile

BOOT = "mod/dialogs/Addons.lua"
COLUMNS = "engine/ui/ListColumns.lua"
MODULE = "engine/Module.lua"
BIRTH = "mod/dialogs/Birther.lua"
WORLD = "data/birth/worlds.lua"
DESCRIPTORS = "data/birth/descriptors.lua"
SOURCES = {
    BOOT: "afd8c2b7d8ba59df094b48a425d110abbc24f7b5098cdc503fa9cd11d5300332",
    COLUMNS: "c15aeb9c6e8ae0f25eda2620b3e1d478209a8b078f0ac54439d76b317e53ea7d",
    MODULE: "40ded1b049c1e3072bda90bd49697c17bfc5ba58afdba7adb60fddaac8f24cbc",
    BIRTH: "204816fe84012c76330e9547c178156b987dee490cb2c0760dab8e82d859fcd4",
    WORLD: "f5d1cfae60c777536e6cfa2eca4bf7cc05c302d9f7d449b015a27faf624db784",
    DESCRIPTORS: "611d443f9ecf411567ea815c2dc3e02c757103372f7483696054b6ad5e6ca2fa",
    "mod/dialogs/shimmer/Shimmer.lua": "be66894cc2f4701e2a530760b6166615708e39187070ddee331ab169d3aec82f",
    "mod/dialogs/shimmer/ShimmerOutfits.lua": "49675c9d7456791daa18e6870948f121f0a4ea636879654cf549543da9edd98b",
    "mod/dialogs/shimmer/ShimmerRemoveSustains.lua": "1f79a0d3e6e1acb806c9956a391460371403a0881d2c9481f71cabf9e77425bc",
    "mod/dialogs/shimmer/ShimmerOther.lua": "f4d8ee3b740d21aa82ba99118fa557c6a97c7db8cf5280c31e6b08f5f96612e4",
}
# Only the bundled, fully local class. No profile flag, change to other DLC
# checks or substitution for content that would need to come from a server.
CLASS_SHA = "ba0ae8fad408424d43c14f38a36ee388af3331a92f89c039abe95287be39e935"
CLASS_RULE = (
    'if not config.settings.mobile_profile_session and teaa == "/addons/tome-possessors.teaa" and not teaac and add.for_module == "tome" '
    'and add.short_name == "possessors" and add.dlc == 5 and not add.dlc_files and not add.id_dlc then '
    'add.mobile_possessor = true '
    'if config.settings.addons.tome and config.settings.addons.tome.possessors == true then add.dlc = nil end end'
)
# A save may load the original class dependency even if the preference has
# since changed. Only give optional extras when the player has chosen them.
EXTRAS = '(config.settings.addons.tome and config.settings.addons.tome.possessors == true and game:isAddonActive("possessors"))'


def edits(path):
    """(anchor, replacement, expected count). Earlier save edits are already applied."""
    if path == BOOT:
        # Redirect only the public addon catalog. Never redirect the DLC shop.
        yield "function _M:init()", ("local openMods = assert(__tomeOfficialMods); "
                                     "__tomeOfficialMods = nil; function _M:init()"), 1
        old = ('local webaddonload = function()\n'
               '\t\tlocal method, d = util.browserOpenUrl("https://te4.org/addons/tome", {steam=true})\n'
               '\t\tif method == "webview" and d then d.unload = function() self:regen() end end\n'
               '\tend')
        yield old, "local webaddonload = openMods\n\n\n", 1
        for old, extra in [
            ("mod.adds = Module:listAddons(mod, true)", "self:mobileChoices(mod)"),
            ("function _M:switchAddon(item)", "if self:mobileToggle(item) then return end"),
            ('local sep = Separator.new{dir="horizontal", size=self.ih - 10}',
             'self.c_adds.mobile_hits = {} self.c_list.mobile_hits = {}'),
        ]:
            yield old, old + " " + extra, 1
        old = "if item.cheat_only and not config.settings.cheat then"
        yield old, "if item.mobile_choice then return self:mobileStatus(item) elseif " + old[3:], 1
        old = "if v == nil then config.settings.addons[item.for_module][item.short_name] = true"
        yield old, ("if item.mobile_choice then config.settings.addons[item.for_module][item.short_name] = "
                    "not self:mobileEnabled(item) elseif " + old[3:]), 1
    elif path == COLUMNS:
        yield ('self:setColumns(t.columns)', 'self.mobile_inventory=t.mobile_inventory; if self.mobile_inventory then self.mobile_hits={} end; self:setColumns(t.columns)', 1)
        yield ('function _M:setColumns(columns, force)', "function _M:setColumns(columns, force) if self.mobile_inventory then for _,col in ipairs(columns) do if col.display_prop=='object' and col.direct_draw and type(col.width)=='table' and col.width[2]=='fixed' then col.width={math.max(col.width[1],self.row_height+10),'fixed'} end end end", 1)
        # On a touchscreen, motion and click can arrive in one frame. The PC
        # implementation updates self.sel during the NEXT draw. Pick the row
        # actually under the tap, including any partly scrolled first row.
        for old, extra in [
            ("local list_start_y = current_y", "if self.mobile_hits then self.mobile_hits.n = 0 end"),
            ("row.last_display_y = screen_y + current_y",
             "if self.mobile_hits then local h = self.mobile_hits h.n = h.n + 1 "
             "if h.n == 1 then h.first = i end h[h.n] = current_y + row.h - clip_y_start - list_start_y end"),
            ('if (self.all_clicks or button == "left") and event == "button" then',
             "if self.mobile_hits then local h, hit = self.mobile_hits, nil "
             "for k=1,h.n or 0 do if by < h[k] then hit = h.first + k - 1 break end end "
             "if not hit then return end self.sel = hit end"),
        ]:
            yield old, old + " " + extra, 1
    elif path == MODULE:
        # The work copy is assembled from the verified 1.7.6 module. Keep line
        # numbers stable for crash reports from the unmodified upstream game.
        rule = Path(__file__).with_name("Equipment.lua").read_text("utf8")
        code = " ".join(line.strip() for line in rule.splitlines() if not line.lstrip().startswith("--"))
        old = "local hooks_list = {}"
        yield old, code + " " + old, 1
        old = "function _M:listAddons(mod, ignore_compat)"
        yield old, (old + ' local optional="" if mod.short_name=="tome" and fs.exists("/addons/mobile-defaults.txt") then '
                    'local f=assert(fs.open("/addons/mobile-defaults.txt","r")) optional=assert(f:read(4096)) f:close() end'), 1
        old = "add.natural_compatible = engine.version_nearly_same(mod.version, add.version)"
        yield old, (old + ' if teaa and not teaac and add.short_name then local key=add.short_name:lower() '
                    'if teaa=="/addons/tome-"..key..".teaa" and optional:find("|"..key.."|",1,true) then '
                    'add.mobile_optional=true end end'), 1
        old = "if mod.forbid_addons and table.hasInList(mod.forbid_addons, add.short_name) then"
        yield old, ('if (config.settings.mobile_profile_session and add.short_name == "ignore_rc_locks") '
                    'or (mod.short_name == "tome" and (add.mobile_optional or add.short_name == "better_item_desc" or '
                    'add.short_name == "improved_combat_text_v2e_cjk") and '
                    'not (config.settings.addons.tome and config.settings.addons.tome[add.short_name] == true)) '
                    'then table.remove(adds, i) removed = true elseif ' + old[3:]), 1
        old = "local function handle_requires_addons()"
        yield old, ('if not saveuse and mod.short_name == "tome" then '
                    'local replace={["mod-descriptions"]="better_item_desc", '
                    'improved_combat_text_v2="improved_combat_text_v2e_cjk"} '
                    'local active={} for _,a in ipairs(adds) do active[a.short_name]=true end '
                    'for i=#adds,1,-1 do if active[replace[adds[i].short_name]] then '
                    'table.remove(adds,i) end end end ' + old), 1
        old = 'if add.dlc and not profile:isDonator(add.dlc) then add.dlc = "no" end'
        yield old, CLASS_RULE + " " + old, 1
    elif path in (WORLD, DESCRIPTORS):
        keys = ("campaign_infinite_dungeon", "campaign_arena") if path == WORLD else (
            "difficulty_insane", "difficulty_madness")
        for key in keys:
            old = "return profile.mod.allow_build." + key + " end,"
            yield old, "return config.settings.mobile_challenges ~= false or " + old[7:], 1
        if path == DESCRIPTORS:
            yield "return birther:isDonator() end,", "return birther:isDonator() or " + EXTRAS + " end,", 1
    elif path == BIRTH:
        yield "if not self:isDonator() then", "if not (self:isDonator() or " + EXTRAS + ") then", 2
    elif path.startswith("mod/dialogs/shimmer/"):
        yield "profile:isDonator(1)", "(profile:isDonator(1) or " + EXTRAS + ")", 2
    else:
        raise ValueError(path)


def emit(root, out, cooked):
    if sha256((root / "addons/tome-possessors.teaa").read_bytes()).hexdigest() != CLASS_SHA:
        raise ValueError("请复核当前版本附身者的本地文件和依赖")
    if not {MODULE, BIRTH} <= cooked.keys():
        raise ValueError("必须先生成读档保护规则")
    menu = Path(__file__).with_suffix(".lua").read_text(encoding="utf8")
    commands = []
    result = {}
    with (ZipFile(root / "engines/te4-1.7.6.teae") as engine,
          ZipFile(root / "modules/boot-te4-1.7.6.team") as boot,
          ZipFile(root / "modules/tome-1.7.6.team") as tome):
        for path, digest in SOURCES.items():
            archive = engine if path.startswith("engine/") else boot if path == BOOT else tome
            raw = archive.read(path)
            if sha256(raw).hexdigest() != digest:
                raise ValueError("离线选项需复核上游版本 " + path)
            if path not in cooked:
                out.append('{"%s", %d, %du, ""},' % (path, len(raw), archive.getinfo(path).CRC))
            data = cooked.get(path, raw)
            spans = []
            for old, new, count in edits(path):
                needle = old.encode()
                if data.count(needle) != count or old.count("\n") != new.count("\n"):
                    raise ValueError(f"{path} 锚点或行数不符 {old}")
                start = 0
                for _ in range(count):
                    pos = data.index(needle, start)
                    spans.append((pos, len(needle), new))
                    start = pos + len(needle)
            if path == BOOT:
                spans.append((len(data), 0, "\n" + menu))
            end = len(data)
            commands.append('if(!strcmp((PATH),"%s")){' % path)
            for pos, size, new in sorted(spans, reverse=True):
                if pos + size > end:
                    raise ValueError("离线选项区段重叠 " + path)
                end = pos
                commands.append("SPLICE(%d,%d,%s)" % (pos, size, json.dumps(new, ensure_ascii=False)))
                data = data[:pos] + new.encode() + data[pos + size:]
            commands.append("}")
            result[path] = data
    out.append("#define MOBILE_LOCAL_CHOICES(PATH,SPLICE) " + " ".join(commands))
    return result
