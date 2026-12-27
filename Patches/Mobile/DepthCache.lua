-- Game:changeLevelReal calls startEvents only after a new level generated
-- successfully. Existing levels, failed transitions and saves bypass this.
do
 local State=require "mod.class.GameState"
 local start=State.startEvents
 local previous=setmetatable({},{__mode="v"})
 function State:startEvents(...)
   if game and game.state==self and game.zone and game.zone.infinite_dungeon
       and game.zone.short_name=="infinite-dungeon" and game.level and game.level.map
       and previous[1]~=game.level then
     previous[1]=game.level
     local p=game:getPlayer(true)
     if p and type(p.distance_map)=="table" and not getmetatable(p.distance_map) then
       p.distance_map={}
     end
   end
   return start(self,...)
 end
end
