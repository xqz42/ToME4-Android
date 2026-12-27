-- Local collection only. No new saved fields or add-on dependencies.
do
  local prior=_M.tick
  local checked,fast,trim,last,limited=false,false,false,nil,nil
  local function options()
    checked=true
    if not fs or not fs.exists("/addons/tome-mobile_qol.teaac") then return end
    local path="/settings/mobile-qol.txt"
    local flags="v1|"
    if fs.exists(path) then
      local f=fs.open(path,"r")
      if not f then return end
      flags=f:read(4096)
      f:close()
    end
    if not flags or flags:sub(1,3)~="v1|" or flags:sub(-1)~="|" or flags:find("|paused|",1,true) then return end
    fast=not flags:find("|mobile_pace|",1,true) and not fs.exists("/addons/tome-faster-runrestexplore.teaa")
    trim=flags:find("|trim_enabled|",1,true) and not flags:find("|mobile_trim|",1,true)
  end
  local function clean(player,depth)
    local expired={}
    local eff=player:hasEffect(player.EFF_ZONE_AURA_CHALLENGE)
    for id,q in pairs(player.quests or {}) do
      local floor=type(id)=="string" and tonumber(id:match("^id%-challenge%-(%d+)$"))
      if floor and floor>0 and floor<depth-50 and type(q)=="table" and q.id==id
        and q.use_ui=="quest-idchallenge" and not q.check_level
        and not (eff and eff.id_challenge_quest==id)
        and ((q.status==100 and q.rewarded==true) or q.status==101) then
        expired[#expired+1]=id
      end
    end
    for _,id in ipairs(expired) do player:removeQuest(id) end
    if #expired>0 then print("[Mobile] retired ID challenges",depth,#expired) end
  end
  function _M:tick(...)
    local idle=prior(self,...)
    if self~=game then return idle end
    if not checked and self.level and self.player then options() end
    if fast then
      local p=self.player
      local fps=config.settings.display_fps
      local div=p and (p.resting and 10 or p.running and 5)
      local target=div and type(fps)=="number" and fps>10 and math.max(6,math.floor(fps/div))
      if target and target~=limited then core.game.setFPS(target);limited=target
      elseif not target and limited then core.game.setFPS(fps);limited=nil end
    end
    if trim and idle and self.level and self.zone and self.zone.infinite_dungeon and not self.creating_player
        and self.level.level~=last and type(self.level.level)=="number" then
      local player=self:getPlayer(true)
      if player and not player.dead and player.quests and player.EFF_ZONE_AURA_CHALLENGE then
        last=self.level.level
        if last>51 then clean(player,last) end
      end
    end
    return idle
  end
end
