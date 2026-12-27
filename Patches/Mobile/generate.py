"""Check upstream inputs and compile only the independent Lua prefixes."""
from pathlib import Path
import sys, zipfile, hashlib, json
root=Path(sys.argv[1])/"game"
here=Path(__file__).parent
rules=[
 ("modules/tome-1.7.6.team","mod/class/GameState.lua","ArtifactOwner","98fa5672db560a0965a4d2e38de37cd9a2fe933271a93da46b73fc74190eaf7a"),
 ("modules/tome-1.7.6.team","data/general/objects/egos/charms.lua","Focusing","44b8e43e38308fb63a1e102d7bdcf9770ac05835ca307e8682634474122b9fad"),
 ("modules/tome-1.7.6.team","data/talents/gifts/malleable-body.lua","Malleable","d3017b92f88e190c5e70787f2f0feddfaf185a84d93d8a24a43105bf57062875"),
 ("modules/tome-1.7.6.team","data/timed_effects/magical.lua","PhaseShift","10de292fffb104890909a9a1ec40a7453234a79fc7f267e3b754c0d290aa7b3b"),
 ("modules/tome-1.7.6.team","mod/class/Object.lua","Talent","17266682ae9c344a9b3c4d87a660ddb5c786c4a76103b804a91898146b69d02d"),
 ("modules/tome-1.7.6.team","data/talents/uber/dex.lua","Talent","2c885ee19750c56b1cf749b256add8a4f805d55a97bc0155b6724f4dccba5703"),
 ("engines/te4-1.7.6.teae","engine/interface/ActorTalents.lua","Talent","bff5b9a8a49a47e6b646677aade142b3aed2eb50caed52394faa1a838654595b"),
 ("modules/tome-1.7.6.team","data/general/objects/scrolls.lua","Infusion","a245029b4172ae8b1bb07de143a1817a2b8d5fe853202eab46f02d463ed555c7"),
 ("engines/te4-1.7.6.teae","engine/dialogs/ShowErrorStack.lua","ErrorLog","aa02037ab03c9353e9ef6443290ca88737f6b377b7cf0b642b098c4da124068e")]
upstream=len(sys.argv)>7 and sys.argv[7]=="ON"
if upstream:
    rules.append(("modules/tome-1.7.6.team","data/timed_effects/other.lua","../Upstream/EffectClass",
                  "0ebac2cda64f72fb4e94460bac4560b2b541db31e392aa521cc2caccf44818f7"))
# Flag new protected talent calls during upstream upgrades, including item actions.
import re
audited={p for _,p,kind,_ in rules if kind=="Talent"}
for archive in sorted({a for a,_,_,_ in rules}):
    with zipfile.ZipFile(root/archive) as z:
        for path in z.namelist():
            if not path.endswith(".lua") or path in audited:
                continue
            source=z.read(path)
            if (path.startswith("data/talents/") or "Talent" in path or
                re.search(rb"\b(?:ab\.(?:action|activate|deactivate)|\w+:playerUseObject)\s*\(",source)):
                if re.search(rb"\bxpcall\s*\(",source) and not path.startswith("mod/dialogs/debug/"):
                    raise SystemExit("Review protected action: "+path)
vm=(here/"Talent.lua").read_text(encoding="utf8")
jit21=len(sys.argv)>5 and sys.argv[5]=="ON"
coco=len(sys.argv)>6 and sys.argv[6]=="ON"
if coco:
    vm='assert(coroutine.cstacksize and coroutine.cstacksize()>=65536); print("[Mobile] VM", _VERSION,"Coco",coroutine.cstacksize())'
if jit21:
    vm='assert(jit and jit.version_num >= 20100); print("[Mobile] VM",jit.version,jit.arch,jit.status())'
probe=len(sys.argv)>3 and sys.argv[3]=="ON"
if probe:
    vm="__probeNative=xpcall\n"+vm
out=['#define MOBILE_VM '+json.dumps(vm)]
from OfficialWeb import emit as emit_web
emit_web(root,out)
with zipfile.ZipFile(root/"addons/tome-remote-designer.teaa") as bundle:
    path="mod/class/remotedesigner/Main.lua"
    data=bundle.read("overload/"+path)
    if hashlib.sha256(data).hexdigest()!="788ec7b2d7baad427ff8af535535594ee6449ba33c1058e4e8a48757c0fe24bf":
        raise SystemExit("Review Remote Designer runtime "+path)
    out.append('{"%s", %d, %du, ""},'%(path,len(data),bundle.getinfo("overload/"+path).CRC))
    out.append('#define MOBILE_DESIGNER(SPLICE) SPLICE(0,%d,%s)'%(len(data),
               json.dumps((here/"Designer.lua").read_text("utf8"))))
out.append('#define DEVELOPER_BOOT '+json.dumps("\n"+(here/"DeveloperBoot.lua").read_text("utf8")))
if upstream:
    sys.path.insert(0,str(here.parent/"Upstream"))
    from FovCallbacks import emit as emit_fov
    emit_fov(root,out)
if len(sys.argv)>8 and sys.argv[8]=="ON":
    sys.path.insert(0,str(here.parent/"Upstream"))
    from SaveIntegrity import emit
    emit(root,out)
    from ReadProtection import emit as emit_read
    cooked=emit_read(root,out)
if len(sys.argv)>9 and sys.argv[9]=="ON":
    if sys.argv[8]!="ON":
        raise SystemExit("Local choices require the verified read protection patch order")
    from LocalChoices import emit as emit_choices
    emit_choices(root,out,cooked)
for archive, path, patch, digest in rules:
    with zipfile.ZipFile(root/archive) as z:
        data=z.read(path)
        if hashlib.sha256(data).hexdigest()!=digest:
            raise SystemExit("Patch review required for "+path)
        if patch=="../Upstream/EffectClass" and (data.count(b'type = "otber"')!=1 or data.count(b'otber')!=1):
            raise SystemExit("Review category correction for "+path)
        prefix="" if patch=="Talent" else (here/(patch+".lua")).read_text(encoding="utf8")
        if path=="engine/interface/ActorTalents.lua" and probe:
            test=(here.parents[1]/"Tests/MobileProbe.lua").read_text(encoding="utf8")
            for marker,src in [("LOG","ErrorLog"),("INFUSION","Infusion")]:
                test=test.replace("-- "+marker+"_ADAPTER",(here/(src+".lua")).read_text(encoding="utf8"))
            with zipfile.ZipFile(root/"modules/tome-1.7.6.team") as module:
                arcane=module.read("data/talents/techniques/magical-combat.lua").decode()
                arch=module.read("data/talents/techniques/archery.lua").decode().splitlines()
            assert "self:getTarget(tg)" in arch[468]
            test=test.replace("-- ARCHER_TARGET","\n".join(arch[467:469]))
            start=arcane.index("\n\tactivate = function(self, t)")
            stop=arcane.index("\n\tinfo = function",start)
            assert "MagicalCombatArcaneCombat" in arcane[start:stop]
            test=test.replace("-- ARCANE_ACTIONS",arcane[start:stop])
            test=test.replace("-- ACTOR_SOURCE","[====["+data.decode()+"]====]")
            prefix+="\n"+test+"\n"
        elif path=="engine/interface/ActorTalents.lua" and not (jit21 or coco):
            prefix="local xpcall=assert(coroutine.__mobileTalent); "
        elif patch=="Talent":
            # Audited at build time. The runtime relay does not depend on file loading.
            continue
        else:
            # Preserve upstream line numbers in normal builds.
            prefix=" ".join(s.strip() for s in prefix.splitlines() if not s.strip().startswith("--")).rstrip()+" ; "
        out.append('{"%s", %d, %du, %s},'%(path,len(data),z.getinfo(path).CRC,json.dumps(prefix)))
for pack,filename,sha,macro,changes in [
 ("modules/tome-1.7.6.team","mod/dialogs/UseItemDialog.lua","aca7eb327e19a94ce8db13ffb3307731c0a7bb82db2d096d83c7b51d38dae23f","MOBILE_ITEM",[
 ("if center_mouse then","if center_mouse and not (game.dialogs[#game.dialogs] and game.dialogs[#game.dialogs].mobile_inventory) then"),
 ("local list = List.new{width=math.max(w, self.max) + 10","local touch=game.dialogs[#game.dialogs] and game.dialogs[#game.dialogs].mobile_inventory; local list = List.new{font=touch and {require('engine.FontPackage'):getFont('default'),math.max(14,math.min(28,math.floor(game.h/(#self.list+3))-7))} or nil,width=math.min(game.w-70,math.max(w, self.max) * (touch and 1.6 or 1) + 10)")]),
 ("modules/tome-1.7.6.team","mod/dialogs/ShowEquipInven.lua","50e8103ba9bd0cece83f6021c0f4640eb66a20655b6dbee8f9d7325e35aa9af9","MOBILE_BAG",[
 ("math.max(800, game.w * 0.8), math.max(600, game.h * 0.8)","game.w-36, game.h-54"),
 ("self.c_main_set = Tab.new{","local tabfont={require('engine.FontPackage'):getFont('default'),math.max(20,math.min(26,math.floor(game.w/50)))}; self.c_main_set = Tab.new{font=tabfont,"),
 ("self.c_off_set = Tab.new{","self.c_off_set = Tab.new{font=tabfont,"),
 ("self.c_doll = EquipDoll.new{","self.mobile_inventory=true; self.c_doll = EquipDoll.new{scale=math.max(1,math.min(1.2,self.ih/710,self.iw/1220)),"),
 ("self.c_inven = Inventory.new{",'''local doll=table.clone(self.c_doll.equipdoll,true)
 self.c_doll.equipdoll=doll
 if doll.doll_x and doll.doll_y and doll.doll_w and doll.doll_h then
   doll.doll_x=doll.doll_x+math.floor(doll.doll_w*.15)
   doll.doll_y=doll.doll_y+math.floor(doll.doll_h*.15)
   doll.doll_w,doll.doll_h=math.floor(doll.doll_w*.7),math.floor(doll.doll_h*.7)
 end
 local rows,split=__mobileBagSizes()
 local dh=math.floor(self.ih*.43*math.max(75,math.min(130,split))/100)
 self.mobile_details=require("engine.ui.Textzone").new{width=self.iw-vsep.w-self.c_doll.w-12,height=dh,scrollbar=true,has_box=true,font=tabfont,text=""}
 self.c_inven = Inventory.new{mobile_inventory=true,mobile_rows=rows,'''),
 ("height=self.ih - 10, filter=filter","height=self.ih - dh - 22, filter=filter"),
 ("{right=0, top=0, ui=self.c_inven},","{right=0, top=0, ui=self.c_inven}, {right=5,bottom=4,ui=self.mobile_details},"),
 ("if item.last_display_x and item.object then",'''if item.object and self.mobile_details then
   if self.mobile_object~=item.object then
     self.mobile_object=item.object
     self.mobile_details.text=tostring(item.object:getDesc({do_color=true}, self.equip_actor:getInven(item.object:wornInven()), nil, equip_actor))
     self.mobile_details:generate()
   end
 elseif item.last_display_x and item.object then'''),
 ("fct=function(item, sel, button, event) self:use(item, button, event) end","fct=function(item, button, event) self:use(item, button, event) end"),
 ("function _M:use(item, button, event)",'''function _M:use(item, button, event)
 if item and item.object and button=="left" then
   self:select(item)
   if self.mobile_pressed~=item.object then self.mobile_pressed=item.object return end
   self.mobile_pressed=nil
 end''')]),
 ("engines/te4-1.7.6.teae","engine/ui/Inventory.lua","1a18800757605fab783777d9a65394b1cc26d9537c5f7b816cfb2b123ef1297d","MOBILE_ROWS",[
 ("self.h = assert(t.height", "self.mobile_inventory=t.mobile_inventory; self.mobile_rows=t.mobile_rows; self.h = assert(t.height"),
 ("height=36, tile_w=32, tile_h=32","height=self.mobile_inventory and 52 or 36, tile_w=self.mobile_inventory and 48 or 32, tile_h=self.mobile_inventory and 48 or 32"),
 ('width={24,"fixed"}, display_prop="object"', 'width={mobileRow and mobileRow+8 or 24,"fixed"}, display_prop="object"'),
 ("self.c_inven = ListColumns.new{","local mobileFont, mobileRow; if self.mobile_inventory then local face,pt=require('engine.FontPackage'):getFont('default');mobileFont=core.display.newFont(face,math.max(pt, math.min(24,math.ceil(pt*1.30))));mobileRow=math.max(math.ceil(42*math.min(145,math.max(85,self.mobile_rows or 100))/100),mobileFont:lineSkip()+6) end;self.c_inven = ListColumns.new{mobile_inventory=self.mobile_inventory,font=mobileFont,item_height=mobileRow,")])]:
    with zipfile.ZipFile(root/pack) as bag:
        raw=bag.read(filename)
        assert hashlib.sha256(raw).hexdigest()==sha,filename
        out.append('{"%s", %d, %du, ""},'%(filename,len(raw),bag.getinfo(filename).CRC))
        edits=[]
        for before,after in changes:
            assert raw.count(before.encode())==1,before
            edits.append((raw.index(before.encode()),len(before),after))
        out.append('#define %s(SPLICE) '%macro+' '.join('SPLICE(%d,%d,%s)'%(at,n,json.dumps(rep)) for at,n,rep in sorted(edits,reverse=True)))
camera=(here/"Camera.lua").read_text(encoding="utf8")+"\n"+(here/"Sheet.lua").read_text("utf8")
camera+="\n"+(here/"SkillBar.lua").read_text("utf8")
camera+="\n"+(here/"SaveQueue.lua").read_text("utf8")
camera+="\n"+(here/"BumpMode.lua").read_text("utf8")
camera+="\n"+(here/"DeveloperGame.lua").read_text("utf8")
camera+="\n"+(here/"DepthCache.lua").read_text("utf8")
camera+="\n"+(here/"Endless.lua").read_text("utf8")
camera+="\n"+(here/"CombatText.lua").read_text("utf8")
path="mod/class/Game.lua"
with zipfile.ZipFile(root/"modules/tome-1.7.6.team") as z:
    player="mod/class/Player.lua"
    raw=z.read(player)
    tail=b"return _M"
    if hashlib.sha256(raw).hexdigest()!="4878ab4818826c50b993dc8233dfc78b8ac389733093553564bbfe6b328fb80a" or not raw.endswith(tail):
        raise SystemExit("Review direct-touch movement hook for "+player)
    out.append('{"%s", %d, %du, ""},'%(player,len(raw),z.getinfo(player).CRC))
    out.append('#define GROUND_HOOK(SPLICE) SPLICE(%d,0,%s)'%(len(raw)-len(tail),
               json.dumps((here/"TouchGround.lua").read_text("utf8")+"\n")))
    # Combat.lua passes the combat table to fct, while desc receives the item.
    hud="mod/class/uiset/Minimalist.lua"
    base=z.read(hud)
    if hashlib.sha256(base).hexdigest()!="e57a10350381d96f69130917f721069a4f61860d62c12864a14b8f416a135b3e":
        raise SystemExit("Review HUD layout and mouse zones for "+hud)
    out.append('{"%s", %d, %du, ""},'%(hud,len(base),z.getinfo(hud).CRC))
    out.append('#define HUD_SUFFIX '+json.dumps("\n"+(here/"Hud.lua").read_text("utf8")+"\n"+(here/"ActorTooltip.lua").read_text("utf8")))
    # Match the exact passive return. Do not intercept other blocked moves,
    # including roots, walls, friends, world encounters or insufficient energy.
    combat="mod/class/interface/Combat.lua"
    classic="mod/class/uiset/Classic.lua"
    for name,sha in ((combat,"0cfaba3995f19a0ddb9e716b2ae8ab68e916c1e1784bb753f72b159bfd17af13"),
                     (classic,"065ec2d505c46541e2f00522933120c8f9a51cc6526f6cb3c11d1eae0cbd04e1")):
        raw=z.read(name)
        if hashlib.sha256(raw).hexdigest()!=sha:
            raise SystemExit("Review bump movement logic for "+name)
        out.append('{"%s", %d, %du, ""},'%(name,len(raw),z.getinfo(name).CRC))
    # The stock global-mode icon and tooltip accidentally consult the UI
    # instance. The combat decision reads game, or the actor in per-actor mode.
    for name,macro,before,after in (
        (combat,"BUMP_HINT",b"and self.bump_attack_disabled)) then return end",
         b"and self.bump_attack_disabled)) then __mobileBumpMode(-1) return end"),
        (hud,"BUMP_ICON",b"movement_mode and self or player).bump_attack_disabled",
         b"movement_mode and game or player).bump_attack_disabled"),
        (classic,"BUMP_HELP",b"movement_mode and not self.bump_attack_disabled)",
         b"movement_mode and not game.bump_attack_disabled)")):
        raw=z.read(name)
        if raw.count(before)!=1:
            raise SystemExit("Ambiguous movement mode in "+name)
        edits=[(raw.index(before),len(before),after)]
        if name==hud:
            from BuffOpacity import spans
            edits.extend(spans(raw))
        out.append('#define %s(SPLICE) '%macro+' '.join(
            'SPLICE(%d,%d,%s)'%(pos,old,json.dumps(new.decode()))
            for pos,old,new in sorted(edits,reverse=True)))
    world="data/general/objects/world-artifacts.lua"
    raw=z.read(world)
    if hashlib.sha256(raw).hexdigest()!="4527278a2be405cdb1d273f8ef4dcda308763dd0ea27263a4e8efec1888aa3ce":
        raise SystemExit("Review Star and Moon callbacks for "+world)
    # ActorInventory invokes on_takeoff. Preserve offsets and line numbers.
    jolt=raw.split(b'name = "The Jolt"',1)[1].split(b"newEntity{",1)[0]
    old=b"onTakeoff = function(self)"
    new=b"on_takeoff= function(self)"
    if len(new)!=len(old) or raw.count(old)!=1 or jolt.count(old)!=1:
        raise SystemExit("Review The Jolt removal hook")
    out.append("#define JOLT_OFFSET %d"%raw.index(old))
    out.append("#define JOLT_REMOVAL "+json.dumps(new.decode()))
    # Hydra Bite must test each candidate and sample without replacement.
    hydra=raw.split(b'define_as = "HYDRA_BITE"',1)[1].split(b"newEntity{",1)[0]
    select_start=hydra.index(b"local target1 = rng.table(tgts)")
    select_end=hydra.index(b"if o.running == 1",select_start)
    selection=hydra[select_start:select_end]
    replacement=(b"local target1=rng.tableRemove(tgts); local target2=#tgts>0 and rng.table(tgts); "
                 b"twohits=not not target2" + b"\n"*selection.count(b"\n"))
    for tag,old,new in (
        ("FOE",b"who:reactionToward(target) < 0",b"who:reactionToward(targ) < 0"),
        ("FIRST",selection,replacement),
        ("PAIR",b"if tries >= 100 or #tgts==1 then twohits=nil end",b""),
    ):
        if hydra.count(old)!=1 or len(new)>len(old):
            raise SystemExit("Review Hydra Bite "+tag)
        out.append("#define HYDRA_%s %d"%(tag,raw.index(hydra)+hydra.index(old)))
        out.append("#define HYDRA_%s_TEXT "%tag+json.dumps(new.ljust(len(old)).decode()))
    old=b"\t\t\t\tlocal damage = special.damage(self, who)"
    new=b"local damage=special.damage(self.self,who)"
    assert len(new)<=len(old)
    for tag in ("MOON","STAR"):
        block=raw.split(b'define_as = "ART_PAIR_'+tag.encode()+b'"',1)[1].split(b"newEntity{",1)[0]
        if block.count(old)!=1:
            raise SystemExit("Invalid celestial callback: "+tag)
        out.append("#define CELESTIAL_%s %d"%(tag,raw.index(block)+block.index(old)))
    out.append("#define CELESTIAL_CALL "+json.dumps(new.ljust(len(old)).decode()))
    # Morrigor advertises both projections in a radius of one around the victim.
    sword=raw.split(b'define_as="MORRIGOR"',1)[1].split(b"newEntity{",1)[0]
    anchor=b'type="ball", range=1, radius=0, selffire=false'
    if sword.count(anchor)!=1 or b'in a radius 1 around the target' not in sword:
        raise SystemExit("Review Morrigor splash description and target shape")
    out.append("#define SOUL_RADIUS_OFFSET %d"%(raw.index(sword)+sword.index(anchor)+anchor.index(b'0')))
    whip="\n".join((here/name).read_text(encoding="utf8") for name in ("FocusWhip.lua","WeaponConversion.lua","EquippedReset.lua"))
    prefix=" ".join(s.strip() for s in whip.splitlines() if not s.strip().startswith("--"))+" ; "
    out.append('{"%s", %d, %du, %s},'%(world,len(raw),z.getinfo(world).CRC,json.dumps(prefix)))
    mindstars="data/general/objects/egos/mindstars.lua"
    raw=z.read(mindstars)
    if hashlib.sha256(raw).hexdigest()!="256d4c6fe1a62753a62f22db7eee39cc8b2d02a96f05505c39027877179842f9":
        raise SystemExit("Review mindstar set predicates")
    fragment=(here/"MindstarSets.lua").read_text("utf8")
    prefix=" ".join(line.strip() for line in fragment.splitlines() if not line.strip().startswith("--"))+" ; "
    out.append('{"%s", %d, %du, %s},'%(mindstars,len(raw),z.getinfo(mindstars).CRC,json.dumps(prefix)))
    damage="data/damage_types.lua"
    raw=z.read(damage)
    cap=b"src.turn_procs.item_temporal_energize > 3 then"
    if hashlib.sha256(raw).hexdigest()!="67ecccac9c811dcd18607d573c6a1efd9762e13cea14db005ef1256109b7f479" or raw.count(cap)!=1:
        raise SystemExit("Review temporal energy cap for "+damage)
    out.append('#define ENERGY_LIMIT_OFFSET %d'%(raw.index(cap)+cap.index(b"3")))
    out.append('{"%s", %d, %du, ""},'%(damage,len(raw),z.getinfo(damage).CRC))
    archery="mod/class/interface/Archery.lua"
    script=z.read(archery)
    old=b"tg.speed = (tg.speed or 10) + (ammo.travel_speed or 0) + (weapon.travel_speed or 0) + (self.combat and self.combat.travel_speed or 0)"
    # Use the actual projectile's combat table. Preserve older addon objects
    # that put travel_speed on the ammo object instead of the combat table.
    new=b"tg.speed=(tg.speed or 10)+(tg.archery.ammo.travel_speed or ammo.travel_speed or 0)+(weapon.travel_speed or 0)+(self.combat and self.combat.travel_speed or 0)"
    if hashlib.sha256(script).hexdigest()!="09fdce1e839d74e1a5bd65a1432f044a3811ecc5618dbecc828e33738963c0fe" or script.count(old)!=1:
        raise SystemExit("Review archery speed patch for "+archery)
    out.append('#define AMMO_SPEED_OFFSET %d'%script.index(old))
    out.append('#define AMMO_SPEED_OLD_SIZE %d'%len(old))
    out.append('#define AMMO_SPEED_EXPR '+json.dumps(new.decode()))
    out.append('{"%s", %d, %du, ""},'%(archery,len(script),z.getinfo(archery).CRC))
    actor="mod/class/Actor.lua"
    raw=z.read(actor)
    needle=b"value = adjusted_value - self.damage_shield_absorb"
    if hashlib.sha256(raw).hexdigest()!="e839397f675ca77d46aa345b81ea49c341c7109b4d3064e6b3598639be5fa711" or raw.count(needle)!=1:
        raise SystemExit("Review shield overflow patch for "+actor)
    out.append('#define SHIELD_OFFSET %d'%(raw.index(needle)+len(b"value = ")))
    out.append('{"%s", %d, %du, ""},'%(actor,len(raw),z.getinfo(actor).CRC))
    data=z.read(path)
    assert hashlib.sha256(data).hexdigest()=="dcd6dc85d9b2cf74741e82ac9156128b782193d23a459d53f7cda324b099092a"
    out.append('{"%s", %d, %du, ""},'%(path,len(data),z.getinfo(path).CRC))
if len(sys.argv)>4 and sys.argv[4]=="ON":
    camera+="\n"+Path(sys.argv[2]).with_name("sweep.lua").read_text("utf8")
out.append('#define GAME_SUFFIX '+json.dumps("\n"+camera))
Path(sys.argv[2]).write_text("\n".join(out)+"\n",encoding="utf8")
