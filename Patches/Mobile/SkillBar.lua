-- Game.lua suffix. A panel changes the native HotkeysIconsDisplay, never a
-- talent, a saved key binding or the separate Android number-key overlay.
do
  local tick, poll = _M.display, __mobileSkillBar
  local last, overlay
  local function layout(g, places, frame, rows)
    local p = places.hotkeys
    local old = {places=places, hotkeys=p}
    local bar = {}
    for k,v in pairs(p) do bar[k]=v end
    bar.w = math.min(g.w,math.max(frame,p.w))
    bar.h = frame*rows
    bar.x = math.max(0,math.min(p.x,g.w-bar.w))
    if p.w>g.w then bar.x,bar.w=10,g.w-60 end
    local anchor = p.y + p.h/2 > g.h/2 and p.y+p.h-bar.h or p.y
    bar.y = math.max(0,math.min(anchor,g.h-bar.h))
    places.hotkeys = bar
    -- Move only logs docked immediately above the old bar.
    for _,name in ipairs{"gamelog","chatlog"} do
      local d=places[name]
      if d and d.h and math.abs(d.y+d.h+10-p.y)<=1 then
        local copy={}
        for k,v in pairs(d) do copy[k]=v end
        old[name]=d
        copy.y=math.max(0,bar.y-d.h-10)
        places[name]=copy
      end
    end
    return old
  end

  local function update(g,ui,icons,req)
    local c=config.settings.tome
    local places=ui.places
    local p=places and places.hotkeys
    if last and last.req==req and last.ui==ui and last.icons==icons and last.place==p
        and last.width==g.w and last.height==g.h and last.size==icons.icon_w
        and last.h==icons.h and last.active==ui.hotkeys_display
        and last.enabled==c.hotkey_icons and last.cfg==c.hotkey_icons_size
        and last.rows==c.hotkey_icons_rows then return end

    local restore=last and last.ui==ui and last.override
    if overlay and overlay.places==places and last.place==p then
      for _,name in ipairs{"hotkeys","gamelog","chatlog"} do
        if overlay[name] then places[name]=overlay[name] end
      end
      p=places.hotkeys
    end
    overlay=nil
    local enabled,orig,count=c.hotkey_icons,c.hotkey_icons_size,c.hotkey_icons_rows
    local size,rows
    if req>1 then
      size,rows=req%256,math.floor(req/256)
    elseif req==1 and enabled and orig==48 and count==1
        and (not p or (p.h==56 and (p.w>g.w or
            (p.x==10 and math.abs(p.w+60-g.w)<=1 and math.abs(p.y+p.h-g.h)<=1))))
        and not fs.exists("/settings/tome.hotkey_icons_size.cfg")
        and not fs.exists("/settings/tome.hotkey_icons_rows.cfg") then
      size,rows=64,1
    elseif req==1 and enabled and p and (p.w>g.w or p.x<0 or p.h<orig+8) then
      -- A saved logical width can exceed the new viewport after UI zoom.
      -- Keep an explicit game preference and bring the first slot back.
      size,rows=orig,math.max(count,math.floor(p.h/(orig+8)))
    end
    if size then
      rows=math.max(1,math.min(rows,math.floor(g.h/(size+8))))
      if p then overlay=layout(g,places,size+8,rows) end
      c.hotkey_icons,c.hotkey_icons_size,c.hotkey_icons_rows=true,size,rows
    end
    if size or restore then
      -- The original resize rebuilds tiles, frame and click geometry, and
      -- moves the Classic viewport. Restore config even on a rendering error.
      local ok,err=pcall(g.resizeIconsHotkeysToolbar,g)
      c.hotkey_icons,c.hotkey_icons_size,c.hotkey_icons_rows=enabled,orig,count
      if not ok then error(err,0) end
      g.player.changed=true
      icons=ui.hotkeys_display_icons
    end
    last={ui=ui,req=req,icons=icons,place=places and places.hotkeys,
          width=g.w,height=g.h,size=icons.icon_w,h=icons.h,active=ui.hotkeys_display,
          enabled=enabled,cfg=orig,rows=count,override=size~=nil}
    local visible=ui.hotkeys_display==icons and icons.max_rows>0
    poll(visible and (icons.icon_w+256*icons.max_rows) or 0)
    print("[MobileSkillBar]",req,icons.icon_w,icons.frames.w,icons.max_cols,icons.max_rows,icons.display_x,icons.display_y)
  end

  -- Read the *actual* number bindings. A visible page may be different
  -- from the keyboard's page. Never use the visible column as a slot id.
  local send,masks=__mobileSkillIcon,__mobileSkillBindings
  local keys,paths,states={},{},{}
  for page,mods in ipairs{"false:false:false","true:false:false","false:true:false",
          "false:false:true","false:true:true","true:false:true","true:true:true"} do
    for i=1,12 do
      local code=i==11 and "MINUS" or i==12 and "EQUALS" or tostring(i%10)
      keys[(page-1)*12+i]="sym:_"..code..":"..mods..":false"
    end
  end
  local pages={[""]=0,SECOND_=12,THIRD_=24,FOURTH_=36,FIFTH_=48,SIX_=60,SEVEN_=72}
  local function slot(key,k)
    local actions=key.binds[keys[k]]
    if not actions then return end
    local name=next(actions)
    if not name or next(actions,name) or not key.virtuals[name] then return end
    local page,n=name:match("^HOTKEY_([A-Z_]*)(%d+)$")
    if pages[page] and tonumber(n)>=1 and tonumber(n)<=12 then return pages[page]+tonumber(n) end
  end
  local function describe(actor,id,item)
    if not id then return "",0 end
    local hk=actor.hotkey[id]
    if not hk then return "",-3 end
    local e=item and item.e
    local state=item and (item.frame=="disabled" and -2 or item.frame=="sustain" and -1) or 0
    if hk[1]=="talent" then
      local t=actor:getTalentFromId(hk[2])
      if not t then return "",0 end
      e=e or t.display_entity
      local cd=actor.talents_cd and actor.talents_cd[t.id]
      if type(cd)=="number" and cd>0 then state=math.ceil(cd) end
    end
    local image=e and e.image
    if type(image)=="string" then return Tiles.baseImageFile(image),state end
    return "",state
  end
  local seen,bindings,shown,actor,turn,low,mid,high
  local visible={}
  local function mirror(g,ui)
    if not send or not masks then return end
    local l,m,h,inspect=masks()
    if l~=low or m~=mid or h~=high then
      low,mid,high=l,m,h
      visible={}
      for index,bits in ipairs{l,m,h} do
        for n=1,28 do
          if bits%2==1 then visible[#visible+1]=(index-1)*28+n end
          bits=math.floor(bits/2)
        end
      end
      bindings=nil
    end
    local icons=ui and ui.hotkeys_display_icons
    local a,key=g.player,g.normal_key
    if inspect and inspect>0 and g.inited and a and a.hotkey and key and key.binds and key.virtuals
        and #g.dialogs==0 and not g.target_mode then
      local id=slot(key,inspect)
      local hk=id and a.hotkey[id]
      local t=hk and hk[1]=="talent" and a:getTalentFromId(hk[2])
      if t then
        require("engine.ui.Dialog"):simpleLongPopup(t.name,a:getTalentFullDescription(t),math.floor(g.w*.60),nil,false,.68)
      elseif hk and hk[1]=="inventory" then
        g.log(_t"Inventory")
      else
        g.log(_t"Unbound")
      end
    end
    if not (#visible>0 and icons and a and a.hotkey and key and key.binds and key.virtuals and
            g.inited and (g.key==key or g.target_mode) and #g.dialogs==0 and not ui.no_ui and
            not g.change_res_dialog and g.level and g.level.map and g.level.map.finished) then
      if shown then send(0,1); shown=false end
      return
    end
    -- Original display creates a new items table when the actor changes.
    -- Do no resource reads or JNI calls on unchanged frames.
    if shown and seen==icons.items and bindings==key.binds and actor==a and
        (ui.hotkeys_display==icons or g.turn==turn) then return end
    seen,bindings,actor,turn=icons.items,key.binds,a,g.turn
    local byId={}
    if icons.actor==a and ui.hotkeys_display==icons and seen then
      for _,item in ipairs(seen) do byId[item.i]=item end
    end
    for _,k in ipairs(visible) do
      local id=slot(key,k)
      local image,state=describe(a,id,byId[id])
      if paths[k]~=image or states[k]~=state then
        send(k,state,paths[k]~=image and image or nil)
        paths[k],states[k]=image,state
      end
    end
    if not shown then send(0,2); shown=true end
  end
  if poll then
    function _M:display(...)
      local ui=self.uiset
      if self==game and self.inited and self.player and ui and ui.hotkeys_display_icons
          and not ui.no_ui and not self.change_res_dialog and #self.dialogs==0 then
        -- Return the game's own geometry to its layout editor before dragging.
        update(self,ui,ui.hotkeys_display_icons,ui.locked==false and 0 or poll())
      end
      local result=tick(self,...)
      if self==game then mirror(self,ui) end
      return result
    end
  end
end
