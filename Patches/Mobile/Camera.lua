do
  local tick,poll=_M.display,__mobileCamera
  local continuous=__mobileSmoothMap
  local tiles=require "engine.Map"
  local lastMap=setmetatable({},{__mode="v"})
  local wasReady,hasMap
  local floor,min,max=math.floor,math.min,math.max
  -- Map indices remain integers for paths, AI, and saved games. The native
  -- scroll offset is in *rendered pixels*, including the current scale.
  if continuous then
    local mouse,tile,corner=tiles.getMouseTile,tiles.getTileToScreen,tiles.getScreenUpperCorner
    function tiles:getMouseTile(x,y)
      if self._map then
        local ox,oy=self._map:getScroll()
        return mouse(self,x-ox,y-oy)
      end
      return mouse(self,x,y)
    end
    function tiles:getTileToScreen(x,y,center)
      local px,py=tile(self,x,y,center)
      if not px or not self._map then return px,py end
      local ox,oy=self._map:getScroll()
      return px+ox,py+oy
    end
    function tiles:getScreenUpperCorner()
      if not self._map then return corner(self) end
      local ox,oy=self._map:getScroll()
      return self.display_x-self.mx*self.tile_w*self.zoom+ox,
             self.display_y-self.my*self.tile_h*self.zoom+oy
    end
  end
  local function bound(v,extent,span,before,after)
    local left,right=-(before or 0),extent-span+(after or 0)
    if right<left then return (extent-span)*0.5 end
    return min(right,max(left,v))
  end
  local function resize(map,zoom)
    local v=map.viewport
    map.changed=true
    tiles.zoom=zoom
    local tw,th=map.tile_w*zoom,map.tile_h*zoom
    v.mwidth=max(1,floor(v.width/tw))
    v.mheight=max(1,floor(v.height/th))
    map._map:setZoom(tw,th,v.mwidth,v.mheight)
    if map.grid_lines and map.grid_lines[1]~=0 then map:regenGridLines() end
  end
  local function move(map,x,y)
    local v=map.viewport
    x=bound(x,map.w,v.width/(map.tile_w*map.zoom),map.viewport_padding_4,map.viewport_padding_6)
    y=bound(y,map.h,v.height/(map.tile_h*map.zoom),map.viewport_padding_8,map.viewport_padding_2)
    map.changed=true
    map.mx,map.my=floor(x),floor(y)
    map._map:setScroll(map.mx,map.my,0,x-map.mx,y-map.my)
  end
  function _M:display(...)
    local map=self.level and self.level.map
    local ready=map and map.finished and map._map and self.player and self.player.x and
                self.player.y and #self.dialogs==0 and self==game and not self.change_res_dialog
    if ready and not wasReady then print("[Mobile] camera ready") end
    wasReady=ready
    local x0,y0,x1,y1,scale,reset=poll(ready)
    if ready and lastMap[1]~=map._map then
      -- A new C map starts at base tile size. Do not carry pending gestures
      -- across a level load, but retain the display's chosen magnification.
      if hasMap then scale=nil end
      lastMap[1],hasMap=map._map,true
      if continuous and map.zoom~=1 then resize(map,map.zoom) end
    end
    if ready and scale then
      if reset then
        if continuous then
          move(map,self.player.x+0.5-map.viewport.width/(2*map.tile_w*map.zoom),
                   self.player.y+0.5-map.viewport.height/(2*map.tile_h*map.zoom))
        else map:centerViewAround(self.player.x,self.player.y) end
      elseif continuous then
        local ox,oy=map._map:getScroll()
        local zoom=map.zoom
        -- Keep the same world point under the two-finger midpoint, including
        -- when both fingers translate and scale in the same input event.
        local ax=map.mx+(x0*self.w-map.display_x-ox)/(map.tile_w*zoom)
        local ay=map.my+(y0*self.h-map.display_y-oy)/(map.tile_h*zoom)
        local target=min(2.5,max(0.5,zoom*scale))
        if target~=zoom then resize(map,target) end
        move(map,ax-(x1*self.w-map.display_x)/(map.tile_w*target),
                 ay-(y1*self.h-map.display_y)/(map.tile_h*target))
      else
        -- Diagnostic build with TOME_CONTINUOUS_CAMERA disabled.
        local z=map.zoom
        map:setZoom(min(2.5,max(0.5,z*scale))-z)
        map:setScroll(map.mx+floor((x0-x1)*self.w/(map.tile_w*map.zoom)+0.5),
                      map.my+floor((y0-y1)*self.h/(map.tile_h*map.zoom)+0.5))
      end
    end
    return tick(self,...)
  end
end

-- A recovered save can request a post-effect frame before the first shake tick.
do
  local displayMap=_M.displayMap
  function _M:displayMap(...)
    if self.shake_x==nil then self.shake_x=0 end
    if self.shake_y==nil then self.shake_y=0 end
    return displayMap(self,...)
  end
end
