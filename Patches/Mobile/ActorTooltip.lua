-- Position only actor inspections. The engine retains visibility checks, text,
-- scrolling and locked tooltip ownership. Don't move menu or terrain tooltips.
do
  local Tooltip=require "mod.class.Tooltip"
  local ActorLayer=require("engine.Map").ACTOR
  local original=Tooltip.displayAtMap
  local screen,frame=Tooltip.toScreen,Tooltip.drawFrame
  local query=__mobileHudLayout
  function Tooltip:drawFrame(f,x,y,r,g,b,a,...)
    if self.mobileActor and f==self.frame then a=(a or 1)*self.mobileActor.alpha end
    return frame(self,f,x,y,r,g,b,a,...)
  end
  function Tooltip:toScreen(x,y,...)
    local cfg=self.mobileActor
    if cfg and not self.empty then
      if self.h>cfg.height and self.container then
        local h=math.max(1,cfg.height-self.frame.b2.h)
        self.container:resize(self.w,h,self.w,h)
        self.h,self.frame.h=cfg.height,cfg.height
      end
      x=cfg.left+math.floor(math.max(0,cfg.right-cfg.left-self.w)*cfg.x/10000)
      y=cfg.top+math.floor(math.max(0,cfg.bottom-cfg.top-self.h)*cfg.y/10000)
      if not cfg.fixed and cfg.sx>=x-cfg.gap and cfg.sx<=x+self.w and cfg.sy>=y-cfg.gap and cfg.sy<=y+self.h then
        if cfg.sx+cfg.gap+self.w<=cfg.right then x=cfg.sx+cfg.gap
        elseif cfg.sx-self.w>=cfg.left then x=cfg.sx-self.w end
      end
    end
    return screen(self,x,y,...)
  end
  function Tooltip:displayAtMap(tx,ty,x,y,text,...)
    local map=game.level and game.level.map
    if not text and not self.locked and map and tx and ty and query then
      local enabled,_,px,py,opacity,width,height=query(2)
      if enabled==0 then return end
      if width and width>0 then
        local left,right=self.tooltip_bound_x1(),self.tooltip_bound_x2()
        local top,bottom=self.tooltip_bound_y1(),self.tooltip_bound_y2()
        local prev=self.max
        self.max=math.max(96,math.floor((right-left)*width/100)-16)
        if self.mobileWidth~=self.max or self.mobileHeight~=height then self.old_ttmx=nil end
        self.mobileWidth,self.mobileHeight=self.max,height
        self.mobileActor={fixed=true,x=px,y=py,alpha=opacity/100,height=math.max(60,math.floor((bottom-top)*height/100)),
          left=left,right=right,top=top,bottom=bottom}
        original(self,tx,ty,x,y,text,...)
        self.max,self.mobileActor=prev,nil
        return
      elseif self.mobileWidth then
        self.mobileWidth,self.old_ttmx=nil,nil
      end
    end
    if not text and not self.locked and game.uiset and game.uiset.places
        and game.uiset.locked and map and tx and ty and map.seens(tx,ty) then
      local actor=map(tx,ty,ActorLayer)
      if actor and actor~=game.player and game.player and game.player:canSee(actor) then
        local sx,sy=map:getTileToScreen(tx,ty)
        if sx and sy then
          local left,right=self.tooltip_bound_x1(),self.tooltip_bound_x2()
          local top,bottom=self.tooltip_bound_y1(),self.tooltip_bound_y2()
          local gap=math.max(40,map.tile_w or 0)
          -- Place on the farther side. Engine clamps again after measuring.
          x=sx>(left+right)/2 and left or math.min(right,sx+gap)
          y=math.max(top,math.min(sy,bottom-gap))
        end
      end
    end
    return original(self,tx,ty,x,y,text,...)
  end
end
