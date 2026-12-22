"""Abort a bad restore before MD5 lookup, callbacks or slot deletion.

Only SHA-checked 1.7.6 files are adapted at load time. The C loader also
checks length and CRC before touching either chunk. No change to save format.
"""
from hashlib import sha256
import json
from zipfile import ZipFile


SOURCES={
    "engine/class.lua":("MOBILE_SAVE_ALIASES","e65f81d273090e02c29855d1d5b0b0452878399f7d6a8bd024ef3ec6fc498928"),
    "engine/ParticlesCallback.lua":("MOBILE_RESTORE_CALLBACK","551c55ed71861fa3247dd07ae57e794bb19e2f2fbe1f94dd5028d3c7786694b0"),
    "engine/Savefile.lua":("MOBILE_READ_GRAPH","1eca1669f3469544a9e561e86fa8b657bc743ef20cc04fd7ff820a9b5862c37a"),
    "engine/Module.lua":("MOBILE_READ_MODULE","40ded1b049c1e3072bda90bd49697c17bfc5ba58afdba7adb60fddaac8f24cbc"),
    "mod/dialogs/Birther.lua":("MOBILE_SAVE_NAME","204816fe84012c76330e9547c178156b987dee490cb2c0760dab8e82d859fcd4"),
}


def flat(code):
    return " ".join(s.strip() for s in code.splitlines() if s.strip())


# desc.lua is read before the game archive is mounted. A torn descriptor
# otherwise hides even a fully readable game from the character picker.
# Check the values consumed by LoadGame.generateList (format, concat and
# sort). Never guess missing dependencies. A date is only a sort key.
DESCRIPTION=flat('''
local function readDescription(path,slot)
    if not fs.exists(path) then return nil end
    local chunk,err=loadfile(path)
    if not chunk then return nil,err end
    local data={}
    setfenv(chunk,data)
    local ok,why=pcall(chunk)
    if not ok then return nil,why end
    if type(data.name)~="string" or type(data.description)~="string"
        or type(data.short_name)~="string" or data.short_name:lower()~=slot
        or type(data.loadable)~="boolean" or type(data.module)~="string"
        or type(data.module_version)~="table"
        or (data.addons~=nil and type(data.addons)~="table") then
        return nil,"incomplete or foreign description"
    end
    for i=1,3 do
        local v=data.module_version[i]
        if type(v)=="string" and v:match("^%d+$") then v=tonumber(v) data.module_version[i]=v end
        if type(v)~="number" or v<0 or v>2147483647 or v%1~=0 then
            return nil,"invalid module version"
        end
    end
    if data.addons then
        local count=0
        for i,addon in pairs(data.addons) do
            if type(i)~="number" or i<1 or i%1~=0 or type(addon)~="string" or addon=="" then
                return nil,"invalid addon list"
            end
            count=count+1
        end
        for i=1,count do
            if data.addons[i]==nil then return nil,"sparse addon list" end
        end
    end
    local t=data.timestamp
    if type(t)=="string" and t:match("^%d+$") then t=tonumber(t) data.timestamp=t end
    if t~=nil and (type(t)~="number" or t%1~=0) then
        data.timestamp=nil
        return nil,"invalid timestamp",data
    end
    return data
end
function _M.mobileDescription(dir)
    local base=dir:gsub("/+$","")
    local slot=base:match("([^/]+)$"):lower()
    local undated
    for _,suffix in ipairs{"",".stage",".prev"} do
        local path=base.."/desc.lua"..suffix
        local data,err,partial=readDescription(path,slot)
        if not undated and partial then undated=partial end
        if data then
            if suffix~="" then print("[MobileSave] description recovered",slot,suffix) end
            data.dir=dir
            print(" * save",dir)
            return data
        end
        if err then print("[MobileSave] invalid description",path,err) end
    end
    if undated then
        print("[MobileSave] description without date",slot)
        undated.dir=dir
        print(" * save",dir)
        return undated
    end
end
local function stageDescription(path,data)
    local stream=assert(fs.open(path,"w"),"cannot open save description "..path)
    stream:write(data)
    stream:close()
    assert(fs.readAll(path)==data,"short save description "..path)
end
local function publishDescription(stage,path,data)
    fs.rename(stage,path)
    assert(not fs.exists(stage) and fs.readAll(path)==data,"failed to commit save description "..path)
end
local function commitDescription(save,data)
    local path=save.save_dir.."desc.lua"
    local current=fs.readAll(path)
    local slot=save.short_name
    local previous=path..".prev"
    if current and readDescription(path,slot) then
        stageDescription(previous..".new",current)
        publishDescription(previous..".new",previous,current)
    elseif fs.exists(path) then
        local damaged=path..".damaged"
        local count=0
        while fs.exists(damaged) and fs.readAll(damaged)~=current do
            count=count+1
            damaged=path..".damaged."..count
        end
        if not fs.exists(damaged) then stageDescription(damaged,current or "") end
    end
    local stage=path..(save.__mobile_pair and ".tmp" or ".stage")
    stageDescription(stage,data)
    assert(readDescription(stage,slot),"cannot parse saved character description")
    if not fs.exists(previous) then
        stageDescription(previous..".new",data)
        publishDescription(previous..".new",previous,data)
    end
    if save.__mobile_pair then
        print("[MobileSave] description staged",slot)
        return
    end
    publishDescription(stage,path,data)
    print("[MobileSave] description committed",slot)
end
''')


READ=flat('''
local function readCheckpoint(self, path, popup, kind)
    self.__mobile_reading=true
    self.__mobile_read_error=nil
    local ok, root=xpcall(function() return self:loadReal("main") end, debug.traceback)
    self.__mobile_reading=nil
    local why=self.__mobile_read_error
    self.__mobile_read_error=nil
    if not ok then why=why or tostring(root)
    elseif type(root)~="table" or type(root.run)~="function" then why=why or "missing or invalid root"
    elseif kind=="game" and type(root.prerun)~="function" then why="invalid game class"
    elseif kind=="game" and self.md5_types.game and type(root.getPlayer)~="function" then why="invalid player lookup"
    end
    if why then
        fs.umount(path)
        popup:done()
        return nil,why
    end
    return root
end
''')

# Explicit new-game requests keep their original semantics. Failed reads
# return to the game's own boot module without clearing the selected slot.
# The module session clock starts at construction. ToME sets real_starttime
# in run(), which hasn't been reached yet. Preserve normal onDealloc and
# profile callbacks by giving them the actual construction timestamp.
REFUSE=flat('''
local candidates={".recovered",".interrupted",".prev",".older",".recovered.fresh",".interrupted.fresh",".recovered.previous",".interrupted.previous"}
local gameIndex,worldIndex=tonumber(__module_extra_info.recover_game) or 0,tonumber(__module_extra_info.recover_world) or 0
local seenGame,seenWorld=tonumber(__module_extra_info.tried_game) or 0,tonumber(__module_extra_info.tried_world) or 0
local function refuseCheckpoint(save,role,reason)
    local detail=tostring(reason or "incomplete graph")
    local index=role=="world" and worldIndex or gameIndex
    local file=save.save_dir..(role=="world" and "world.teaw" or "game.teag")
    local seen=role=="world" and seenWorld or seenGame
    local nextIndex=__tomeReadCheckpoint(file,seen)
    print("[MobileSave] load refused",role,save.save_dir,index,detail)
    save:close()
    core.wait.enableManualTick(false)
    profile.waiting_auth_no_redraw=false
    if game and not game.real_starttime then game.real_starttime=game.__session_time_played_start end
    if candidates[nextIndex] and math.floor(seen/2^(nextIndex-1))%2==0 then
        seen=seen+2^(nextIndex-1)
        if role=="world" then worldIndex=nextIndex seenWorld=seen else gameIndex=nextIndex seenGame=seen end
        local ver=("%d.%d.%d"):format(mod.engine[1],mod.engine[2],mod.engine[3])
        local options=("recover_game=%d recover_world=%d tried_game=%d tried_world=%d"):format(gameIndex,worldIndex,seenGame,seenWorld)
        print("[MobileSave] retry checkpoint",role,nextIndex,file..candidates[nextIndex])
        return util.showMainMenu(false,mod.engine[4],ver,mod.version_string,name,false,options)
    end
    core.game.setRebootMessage("无法读取"..(role=="world" and "世界" or "角色").."存档。原存档已保留。请检查所需插件，或从备份恢复。\\nSave could not be loaded. Original files kept. Check add-ons or restore a backup.")
    return util.showMainMenu()
end
''')


def changes(path):
    if path=="engine/class.lua":
        # A display variant may share its canonical saved entity with many
        # other cells. Returning the LIVE entity after the first substitution
        # gives the writer two different objects, and lets gameplay mutate
        # one during a background save. Count the clone only once.
        sites=("clonerecursfull(clonetable, d, noclonecall, use_saveinstead)",
               "cloneCustomRecurs(clonetable, d, noclonecall, use_saveinstead, alt_nodes, type_checker, first)")
        result=[]
        for site in sites:
            old=("local function "+site+"\n\tif use_saveinstead and (d.__ATOMIC or d.__CLASSNAME) and d.__SAVEINSTEAD then"
                 "\n\t\td = d.__SAVEINSTEAD\n\t\tif clonetable[d] then return d, 1 end")
            result.append((old,old.replace("then return d, 1 end","then return clonetable[d], 0 end")))
        return result
    if path=="engine/ParticlesCallback.lua":
        # The local class.make{} inherits _NAME="class" and deserializes
        # with the generic class metatable, losing Custom's methods. Cast
        # without re-running init, overwriting callbacks or reviving dead FX.
        return [('function _M:loaded()\nend', 'function _M:loaded() '+flat('''
            local ps=self.ps
            if type(ps)=="table" and (not getmetatable(ps) or
                (ps.__CLASSNAME=="class" and ps.toScreen==nil)) then
                assert(type(ps.subs)=="table" and (ps.fct==nil or type(ps.fct)=="function"),
                       "invalid saved particle callback")
                Custom.castAs(ps)
            end
        ''')+'\nend')]
    if path=="mod/dialogs/Birther.lua":
        # Savefile:init lowercases the sanitized slot on case-sensitive filesystems.
        # Retain the official confirmation and its default choice of No.
        return [('if fs.exists(("/save/%s/game.teag"):format(savename)) then',flat('''
            local path=("/save/%s/game.teag"):format(savename:lower())
            local existing=fs.exists(path)
            if not existing then
                for _,suffix in ipairs{".tmp",".prev",".older",".interrupted",".recovered",".damaged",".recovered.fresh",".interrupted.fresh",".recovered.previous",".interrupted.previous"} do
                    if fs.exists(path..suffix) then existing=true break end
                end
            end
            if existing then
        '''))]
    if path=="engine/Savefile.lua":
        return [
            ('local f = fs.open(self.save_dir.."cur.png", "w")',
             'local shot=self.save_dir..(self.__mobile_pair and "cur.png.tmp" or "cur.png") local f=assert(fs.open(shot,"w"),"cannot open save preview")'),
            ('f:write(screenshot)\n\tf:close()', 'f:write(screenshot)\n\tf:close() if self.__mobile_pair then assert(fs.readAll(shot)==screenshot,"short save preview") end'),
            ('function _M:saveGame(game, no_dialog)',DESCRIPTION+' function _M:saveGame(game, no_dialog)'),
            ('local f = fs.open(self.save_dir.."desc.lua", "w")',
             'local parts={} local f={write=function(_,part) parts[#parts+1]=part end}'),
            ('f:close()\n\tif util.steamCanCloud() then core.steam.writeFile(self.save_dir.."desc.lua") end',
             'commitDescription(self,table.concat(parts))\n\tif util.steamCanCloud() then core.steam.writeFile(self.save_dir.."desc.lua") end'),
            ('function _M:nameLoadGame()\n\treturn "game.teag"',
             'function _M:nameLoadGame()\n\treturn "game.teag"..(self.__recovery or "")'),
            ('function _M:nameLoadWorld()\n\treturn "world.teaw"',
             'function _M:nameLoadWorld()\n\treturn "world.teaw"..(self.__recovery or "")'),
            ('function _M:loadWorld()',READ+' function _M:loadWorld()'),
            ('local f = fs.open(self.load_dir..load, "r")\n\tif not f then return nil end',
             'local f = fs.open(self.load_dir..load, "r")\n\tif not f then if self.__mobile_reading then self.__mobile_read_error=self.__mobile_read_error or ("missing object "..tostring(load)) end return nil end'),
            ('print("[SAVEFILE ERROR] loading object", load, "resulting in: ", o)',
             'if self.__mobile_reading then self.__mobile_read_error=self.__mobile_read_error or ("object "..tostring(load)..": "..tostring(o)) return nil end print("[SAVEFILE ERROR] loading object", load, "resulting in: ", o)'),
            ('local loadedWorld = self:loadReal("main")',
             'local loadedWorld,reason = readCheckpoint(self,path,popup,"world") if not loadedWorld then return nil,reason end'),
            ('local loadedGame = self:loadReal("main")',
             'local loadedGame,reason = readCheckpoint(self,path,popup,"game") if not loadedGame then return nil,reason end'),
        ]
    if path!="engine/Module.lua":raise ValueError("unknown guard target")
    return [
        ('function _M:listSavefiles(incompatible_module, moddir_filter)',flat('''
         local function mobileFiles(path)
             for _,suffix in ipairs{".tmp",".interrupted",".prev",".older",".recovered",".recovered.fresh",".interrupted.fresh",".recovered.previous",".interrupted.previous"} do
                 if fs.exists(path..suffix) then return true end
             end
             return false
         end
         local function mobileSlot(dir)
             local base=dir:gsub("/+$","").."/"
             return (fs.exists(base.."desc.lua") or fs.exists(base.."desc.lua.prev") or fs.exists(base.."desc.lua.stage"))
                 and not fs.exists(base.."character.teac") and mobileFiles(base.."game.teag")
         end
         function _M:listSavefiles(incompatible_module, moddir_filter)
         ''')),
        ('local ls_def = loadfile(dir.."/desc.lua")',
         'if dir:find("/save/",1,true) and Savefile.mobileDescription then return Savefile.mobileDescription(dir) end local ls_def = loadfile(dir.."/desc.lua")'),
        ('if fs.exists(dir.."/game.teag") or (util.steamCanCloud()',
         'if fs.exists(dir.."/game.teag") or mobileSlot(dir) or (util.steamCanCloud()'),
        ('if save:check() and not new_game then\n\t\tsavesize = savesize + save:loadGameSize()',
         'if (save:check() or mobileSlot(save.save_dir)) and not new_game then\n\t\tsavesize = savesize + (save:loadGameSize() or 0)'),
        ('local save = engine.Savefile.new(_G.game.save_name)\n\tif save:check() and not new_game then',
         'local save = engine.Savefile.new(_G.game.save_name)\n\tif (save:check() or mobileSlot(save.save_dir)) and not new_game then'),
        ('\tif W then','\t'+REFUSE+' if W then'),
        ('_G.world = save:loadWorld()',
         'save.__recovery=candidates[worldIndex] local ok,w,why=xpcall(function() return save:loadWorld() end,debug.traceback) if not ok or (not w and (why~="no savefile" or worldIndex>0 or mobileFiles(save.save_dir.."world.teaw"))) then return refuseCheckpoint(save,"world",ok and why or w) end _G.world=w'),
        ('local g, delay = save:loadGame()',
         'save.__recovery=candidates[gameIndex] local ok,g,delay=xpcall(function() return save:loadGame() end,debug.traceback) if not ok then return refuseCheckpoint(save,"game",g) end'),
        ('if not g then\n\t\t\tsave:delete()','if not g then\n\t\t\treturn refuseCheckpoint(save,"game",delay)'),
        ('_G.game = g\n\t\t\tdelay()',
         'local previous=_G.game _G.game=g\n\t\t\tlocal restored,why=xpcall(delay,debug.traceback) if not restored then _G.game=previous return refuseCheckpoint(save,"game",why) end'),
        ('\t_G.game:run()', '\t_G.game:run() '+flat('''
         if gameIndex>0 or worldIndex>0 then
             print("[MobileSave] checkpoint loaded",gameIndex,worldIndex)
             if game.log then
                 game.log("#GOLD#已从副本恢复进度，损坏的原件已保留。请检查角色进度后保存。")
                 game.log("#GOLD#Recovered from a checkpoint. Original kept. Review your progress before saving.")
             end
         end''')),
    ]


def emit(root,out):
    cooked={}
    with ZipFile(root/"engines/te4-1.7.6.teae") as engine,ZipFile(root/"modules/tome-1.7.6.team") as module:
        for path,(macro,digest) in SOURCES.items():
            z=engine if path.startswith("engine/") else module
            raw=z.read(path)
            if sha256(raw).hexdigest()!=digest:raise ValueError("上游读档实现已变化 "+path)
            spans=[]
            for old,new in changes(path):
                pattern=old.encode()
                if raw.count(pattern)!=1 or new.count("\n")!=old.count("\n"):
                    raise ValueError("读档保护锚点或行数不匹配 "+path+" "+old[:55])
                spans.append((raw.index(pattern),len(pattern),new))
            end=len(raw)
            data=raw
            commands=[]
            for pos,size,new in sorted(spans,reverse=True):
                if pos+size>end:raise ValueError("读档保护区段重叠")
                end=pos
                commands.append("SPLICE(%d,%d,%s)"%(pos,size,json.dumps(new)))
                data=data[:pos]+new.encode()+data[pos+size:]
            if data.count(b"\n")!=raw.count(b"\n"):raise ValueError("堆栈行号变化")
            if path=="engine/Module.lua" and data.count(b"save:delete()")!=1:raise ValueError("检查新角色路径")
            out.append("#define "+macro+"(SPLICE) "+" ".join(commands))
            out.append('{"%s", %d, %du, ""},'%(path,len(raw),z.getinfo(path).CRC))
            cooked[path]=data
    return cooked
