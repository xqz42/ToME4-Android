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
  local function wrap(name,bit)
    local original=assert(_M[name],name)
    _M[name]=function(self,...)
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
  for index,name in ipairs{"Hotkeys","Toolbar","Minimap","Player","Resources",
                            "Buffs","Party","GameLog","ChatLog"} do
    wrap("display"..name,2^(index-1))
  end
  function _M:display(...)
    local normal=self.locked and not self.no_ui and game.inited
    local want=normal and poll() or 0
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
