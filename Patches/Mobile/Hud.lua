-- Appended only to the audited Minimalist module. Other UI sets, mods
-- replacing the module and the original layout editor keep their own UI.
do
  local poll,display=__mobileHud,_M.display
  local mask,owner=0,nil
  local bridge=__mobilePlayerWindow
  local portrait,resources=_M.displayPlayer,_M.displayResources
  local capture,active,failed,window,covered
  local last=0
  local function hidden(value,bit) return math.floor(value/bit)%2==1 end
  local hudLayout=__mobileHudLayout
  local function layout(id)
    if not hudLayout then return 1,100,0,0,100 end
    return hudLayout(id)
  end
  local function coord(value,span) return math.floor(span*math.max(0,math.min(10000,value))/10000+.5) end
  local function applyLayout(ui)
    if not hudLayout or not ui.logdisplay or not ui.places then return {true,true} end
    local logOn,logSize,logX,logY,_,lw,lh=layout(0)
    local buffOn,buffSize,buffX,buffY,ba,bw,bh=layout(1)
    local log=ui.logdisplay
    local x,y=coord(logX,game.w),coord(logY,game.h)
    local w=math.max(160,math.min(512,math.floor(game.w*.42*logSize/100)))
    local h=math.max(80,math.min(360,math.floor(game.h*.24*logSize/100)))
    if lw and lw>0 then
      w=math.min(game.w,math.max(120,math.floor(game.w*lw/100)))
      h=math.min(game.h,math.max(60,math.floor(game.h*lh/100)))
      x,y=coord(logX,game.w-w),coord(logY,game.h-h)
    end
    x=math.min(math.max(0,x),math.max(0,game.w-w))
    y=math.min(math.max(0,y),math.max(0,game.h-h))
    if log.w~=w or log.h~=h or log.display_x~=x or log.display_y~=y then log:resize(x,y,w,h) end
    ui.places.gamelog.x,ui.places.gamelog.y=x,y
    local side=math.ceil(40*buffSize/100)
    ui.places.buffs.x=math.min(math.max(0,coord(buffX,game.w)),math.max(0,game.w-side))
    ui.places.buffs.y=math.min(math.max(0,coord(buffY,game.h)),math.max(0,game.h-side))
    ui.places.buffs.scale=buffSize/100
    ui.places.buffs.a=ba/100
    ui.mobileBuffColumns=nil
    if bw and bw>0 then
      local width,height=math.floor(game.w*bw/100),math.floor(game.h*bh/100)
      local count=0
      for _ in pairs(game.player and game.player.tmp or {}) do count=count+1 end
      for _ in pairs(game.player and game.player.sustain_talents or {}) do count=count+1 end
      side=math.min(side,width,height)
      while side>1 and math.floor(width/side)*math.floor(height/side)<count do side=side-1 end
      ui.mobileBuffColumns=math.max(1,math.floor(width/side))
      local p=ui.places.buffs
      p.x,p.y,p.scale=coord(buffX,game.w-width),coord(buffY,game.h-height),side/40
    end
    return {logOn==1,buffOn==1,logSize,buffSize,logX,logY}
  end
  local originalStep=_M.buffOrientStep
  function _M:buffOrientStep(o,bx,by,scale,x,y,w,h,separator)
    if self.locked and self.mobileBuffColumns then
      if separator then return x,y end
      if x+w>=self.mobileBuffColumns*w then return 0,y+h end
      return x+w,y
    end
    return originalStep(self,o,bx,by,scale,x,y,w,h,separator)
  end
  local originalGameLog=_M.displayGameLog
  _M.displayGameLog=function(self,scale,bx,by)
    if self~=owner or not self.locked or not hudLayout then return originalGameLog(self,scale,bx,by) end
    local log=self.logdisplay
    log:display()
    local now=core.game.getTime()
    local opacity=select(5,layout(0))/100
    local h=log.h-log.fh
    for i=1,#(log.dlist or {}) do
      local row=log.dlist[i];local item=row.item
      local alpha=1
      if log.fading and log.fading>0 then
        local age=now-row.date
        alpha=age<log.fading*1000 and 1 or age<log.fading*2000 and (log.fading*2000-age)/(log.fading*1000) or 0
        row.faded=alpha
      end
      alpha=alpha*opacity
      row.mobileAlpha=alpha
      row.dh=h
      if item and item._tex then
        item._tex:toScreenFull(0,h,item.w,item.h,item._tex_w,item._tex_h,1,1,1,alpha)
        if item._dduids then for entity,d in pairs(item._dduids) do entity:toScreen(nil,d.x,h,d.w,d.w,alpha,false,false) end end
      end
      h=h-log.fh
    end
    -- Never register a map hit zone for passive combat text.
    game.mouse:unregisterZone("gamelog")
  end
  local step,padding=_M.resourceOrientStep,_M.computePadding
  function _M:resourceOrientStep(orient,bx,by,scale,x,y,w,h)
    if not capture then return step(self,orient,bx,by,scale,x,y,w,h) end
    -- Preserve the original vertical order, including air, special resources
    -- and the save progress line. The window scales to fit rather than wrapping.
    capture.bar=math.max(capture.bar,x+w+8)
    capture.width=math.max(capture.width,capture.bar)
    capture.height=math.max(capture.height,y+h+8)
    return 0,y+h
  end
  function _M:computePadding(name,...)
    if not capture then return padding(self,name,...) end
  end
  local tooltip=_M.showResourceTooltip
  function _M:showResourceTooltip(x,y,w,h,id,...)
    if capture then
      capture.zones[id]={x,y,w,h}
      if id=="res:life" or id=="res:shield" then capture.top,capture.finish=y,y+h end
      capture.bar=math.max(capture.bar,x+w)
      capture.width=math.max(capture.width,capture.bar)
      capture.height=math.max(capture.height,y+h-capture.header)
    end
    return tooltip(self,x,y,w,h,id,...)
  end
  -- One snapshot, three independent destinations. The hit boxes and pixel
  -- rectangles share this transformation. Air can precede life, and shield
  -- can replace its tooltip, so never assume that row 1 is the health bar.
  local function geometry(ui,w,h,capture,lifeWidth,otherWidth,bottom)
    local header,bar=capture.header,math.ceil(capture.bar)
    local top,finish=capture.top or header,capture.finish or header
    local split=window.hs>0
    if split then
      bar=math.min(otherWidth,bar)
      h=math.min(h,math.max(finish,bottom))
    end
    local stance=(not config.settings.tome.actor_based_movement_mode and game or game.player).bump_attack_disabled and pf_defend or pf_attack
    local g={header,bar,top,finish,0,0,0,0,0,0,0,0,0,0,0,0,split and 1 or 0,lifeWidth,h,
      22+pf_attackdefend_x,67+pf_attackdefend_y,stance[6],stance[7],22+pf_player_x,22+pf_player_y,
      298+pf_mtx_x,6+pf_mtx_y,pf_mtx[6],pf_mtx[7]}
    local base=0
    local function box(i,bw,bh,percent,px,py)
      if bw<=0 or bh<=0 then return end
      local scale=math.min(percent/100,game.w/bw,game.h/bh)
      local rw,rh=math.floor(bw*scale+.5),math.floor(bh*scale+.5)
      local x=math.floor((game.w-rw)*px/10000+.5)
      local y=py<0 and math.min(game.h-rh,base) or math.floor((game.h-rh)*py/10000+.5)
      g[i],g[i+1],g[i+2],g[i+3]=x,y,rw,rh
      -- Reserve the default slot of a detached pane. Scaling it elsewhere
      -- must not move the other bars back at the top-left.
      base=base+(py<0 and rh or math.floor(bh*.92+.5))
      if not window.bounds then window.bounds={x,y,x+rw,y+rh} end
      return {x=x,y=y,k=scale,w=bw}
    end
    window.bounds=nil
    local face,life,rest
    if split then
      if header>0 then face=box(5,208,48,window.size,window.x,window.y) end
      life=box(9,lifeWidth,finish-top,window.hs,window.hx,window.hy)
      rest=box(13,bar,h-header-(finish-top),window.rs,window.rx,window.ry)
    else
      face=box(5,w,h,window.size,window.x,window.y)
    end
    if header>0 and face then
      local f=game.mouse:getZone("pframe")
      if split and f then
        -- Keep upstream dispatch, including character sheet, movement stance,
        -- points and cosmetics. Install the coordinate adapter only once.
        if f~=window.frame then
          window.frame=f
          local original=f.fct
          f.fct=function(button,mx,my,dx,dy,bx,by,...)
            if bx<44 then bx,by=42,42
            elseif bx>=176 then bx,by=22+pf_defend[6]/2,67+pf_defend[7]/2
            elseif bx>=128 and by<25 then bx,by=269+pf_levelup[6]/2,78+pf_levelup[7]/2
            elseif bx>=144 and profile:canMTXN() then bx,by=298+pf_mtx_x+pf_mtx[6]/2,6+pf_mtx_y+pf_mtx[7]/2
            else bx,by=42,42 end
            return original(button,mx,my,dx,dy,bx,by,...)
          end
        end
        game.mouse:updateZone("pframe",face.x,face.y,208,48,nil,face.k)
      else
        game.mouse:updateZone("pframe",face.x,face.y,pf_bg[6],pf_bg[7],nil,face.k)
      end
    end
    for id,b in pairs(capture.zones) do
      local x,y=b[1],b[2]
      local dest=face
      if split then
        if y>=top and y<finish then dest,y=life,y-top
        else dest,y=rest,y-header-(y>=finish and finish-top or 0) end
      end
      if dest and x<dest.w then
        game.mouse:updateZone(id,dest.x+x*dest.k,dest.y+y*dest.k,math.min(b[3],dest.w-x),b[4],nil,dest.k)
      else game.mouse:unregisterZone(id) end
    end
    if window.bounds then padding(ui,"player",unpack(window.bounds)) end
    local title=""
    if split and header>0 then
      local p=game.player
      local points=p.unused_stats>0 or p.unused_talents>0 or p.unused_generics>0 or p.unused_talents_types>0
      title=table.concat({p.level,math.floor(p.money),math.floor(ui.res.exp.vc*100),points and 1 or 0,
        p:attr("encumbered") and 1 or 0,profile:canMTXN() and 1 or 0,p.name},"\n")
    end
    return g,title
  end
  local function draw(height)
    local ui=owner
    local d=core.display
    -- The ornamental shadow extends far below the visible portrait. Keep it
    -- out of the independent life texture, including for alternate skins.
    local separate=window.hs>0
    local full=math.max(111,pf_bg[7]+pf_bg_y,pf_shadow[7],67+pf_attackdefend_y+math.max(pf_attack[7],pf_defend[7]))
    local header=hidden(mask,8) and 0 or (separate and full or 111)
    capture={header=header,width=0,height=0,bar=0,zones={}}
    if header>0 then
      -- glScissor uses the game's logical height even with an FBO bound.
      portrait(ui,1,0,game.h-height)
      if separate then
        -- Read only the atlas columns actually sampled by the compact view.
        capture.width=math.max(64+pf_player_x,22+pf_attackdefend_x+math.max(pf_attack[6],pf_defend[6]),
          profile:canMTXN() and 298+pf_mtx_x+pf_mtx[6] or 0)
      else
        capture.width=math.max(pf_bg[6],pf_shadow[6],340)
      end
    end
    if not hidden(mask,16) then
      d.glTranslate(6,header,0)
      resources(ui,1,6,header,1)
    end
    local w,h=math.ceil(capture.width),math.ceil(header+capture.height)
    local snapshot=capture
    capture=nil
    return w,h,header,snapshot.top or header,snapshot.finish or header,function(lifeWidth,otherWidth,bottom)
      return geometry(ui,w,h,snapshot,lifeWidth,otherWidth,bottom)
    end
  end
  local function refresh(ui)
    local now=core.game.getTime()
    if not window.bounds or game.turn~=window.turn or game.player~=window.actor or
        game.player.life~=window.life or game.player.exp~=window.exp or
        (not hidden(mask,8) and not game.mouse:getZone("pframe")) or
        game.mouse~=window.mouse or game.level~=window.level or game.w~=window.gw or game.h~=window.gh
        or now<last or now-last>=300 then
      last=now
      local ok=bridge(draw,game.w,game.h)
      if not ok then
        capture=nil
        failed,active=true,false
        bridge(false)
        game:setupMouse(true)
        return false
      end
      window.life,window.exp=game.player.life,game.player.exp
      window.gw,window.gh=game.w,game.h
      window.turn,window.actor,window.mouse,window.level=game.turn,game.player,game.mouse,game.level
    else
      padding(ui,"player",unpack(window.bounds))
    end
    return true
  end
  local corners={{},{}}
  local function clearCorner(id)
    if corners[id].live then bridge(false,0,0,id) end
    corners[id]={}
  end
  local function drawCorner(ui,id,original)
    local c=corners[id]
    if not c.enabled then return false end
    local now=core.game.getTime()
    if c.live and c.mouse==game.mouse and c.level==game.level and game.mouse:getZone(id==1 and "minimap" or "tb_inven") and now>=c.time and now-c.time<120 then return true end
    local w,h
    if id==1 then
      w=math.max(239,mm_shadow[6],169+mm_comp[6])
      h=math.max(2+mm_shadow[7],178+mm_comp[7])
    else
      w,h=tb_bg[6],tb_bg[7]*6
    end
    local scale=math.min(c.size/(id==1 and 100 or 200),game.w/w,game.h/h)
    local dw,dh=math.max(1,math.floor(w*scale)),math.max(1,math.floor(h*scale))
    local x,y=math.floor((game.w-dw)*c.x/10000),math.floor((game.h-dh)*c.y/10000)
    if id==2 and c.y<0 then y=math.max(0,game.h-dh-5) end
    local function draw()
      original(ui,scale,x,y)
      return w,h,0,0,{x,y,dw,dh},""
    end
    if not bridge(draw,game.w,game.h,id) then
      clearCorner(id)
      corners[id].failed=true
      return false
    end
    c.live,c.time,c.mouse,c.level=true,now,game.mouse,game.level
    return true
  end
  local stepToolbar=_M.toolbarOrientStep
  function _M:toolbarOrientStep(orient,bx,by,scale,x,y,w,h)
    if self==owner and corners[2].enabled then return 0,y+h end
    return stepToolbar(self,orient,bx,by,scale,x,y,w,h)
  end
  local function wrap(name,bit,hudId)
    local original=assert(_M[name],name)
    _M[name]=function(self,...)
      if self==owner and hudId and select(1,layout(hudId))~=1 then return end
      if self==owner and (bit==2 or bit==4) and drawCorner(self,bit==4 and 1 or 2,original) then return end
      if self==owner and covered and (bit==8 or bit==16) then return end
      if self==owner and active then
        if bit==8 and refresh(self) then return end
        if bit==16 then return end
      end
      if self~=owner or not hidden(mask,bit) then return original(self,...) end
      if bit==1 and self.hotkeys_display==self.hotkeys_display_icons then
        self.hotkeys_display:display()
      end
    end
  end
  for _,entry in ipairs{{"Hotkeys",1, nil},{"Toolbar",2,nil},{"Minimap",4,nil},{"Player",8,nil},{"Resources",16,nil},{"Party",64,nil},
                        {"Buffs",32,1},{"GameLog",128,0},{"ChatLog",256,nil}} do
    wrap("display"..entry[1],entry[2],entry[3])
  end
  function _M:display(...)
    local normal=self.locked and not self.no_ui and game.inited
    local want=normal and poll() or 0
    if normal then applyLayout(self);game.mouse:unregisterZone("gamelog") end
    if bridge then
      local settings={bridge("corners")}
      for id=1,2 do
        local i=(id-1)*3
        local size,x,y=settings[i+1] or 0,settings[i+2],settings[i+3]
        local enabled=normal and size>0 and game.level and game.level.map and not game.creating_player
          and not game.level.arena and not (game.zone and game.zone.specific_ui)
          and not game.change_res_dialog and #game.dialogs==0 and not hidden(want,id==1 and 4 or 2)
          and (id~=1 or not self.no_minimap)
        local c=corners[id]
        if not enabled or owner~=self or c.size~=size or c.x~=x or c.y~=y or c.w~=game.w or c.h~=game.h then
          if c.live then clearCorner(id) end
          c=corners[id]
          c.size,c.x,c.y,c.w,c.h=size,x,y,game.w,game.h
          c.failed=false
        end
        c.enabled=enabled and not c.failed
      end
    end
    local size,x,y,hs,hx,hy,rs,rx,ry=0,0,0,0,0,0,0,0,0
    if bridge then size,x,y,hs,hx,hy,rs,rx,ry=bridge() end
    if size==0 then failed=false end
    local ready=not not (normal and size>0 and not failed and game.player and game.level and game.level.map
        and not game.creating_player
        and not game.level.arena and not (game.zone and game.zone.specific_ui)
        and not (hidden(want,8) and hidden(want,16)))
    -- Keep dialogs above the panel. Do not resurrect a second player frame
    -- at the original coordinates under the dialog, even for one frame.
    covered=ready and (game.change_res_dialog or #game.dialogs>0)
    local show=ready and not covered
    if owner~=self or want~=mask or show~=active or
        (show and (size~=window.size or x~=window.x or y~=window.y or
          hs~=window.hs or hx~=window.hx or hy~=window.hy or rs~=window.rs or rx~=window.rx or ry~=window.ry)) then
      local reset=mask~=0 or want~=0 or active or show
      if active and not show then bridge(false) end
      mask,owner,active=want,self,show
      window=show and {size=size,x=x,y=y,hs=hs,hx=hx,hy=hy,rs=rs,rx=rx,ry=ry} or nil
      if reset and game.mouse and game.inited then
        game:setupMouse(true)
        if game.player then game.player.changed=true end
      end
    end
    return display(self,...)
  end
end
