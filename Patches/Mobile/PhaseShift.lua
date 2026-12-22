-- 1.7.6 still registers the legacy talent but omits its timed effect.
newEffect{
  name="PHASE_SHIFT", image="talents/phase_shift.png",
  desc=_t"Phase Shift", type="magical", subtype={temporal=true},
  status="beneficial", parameters={},
  long_desc=function() return _t"Once per turn, damage exceeding 10% of maximum life is halved and you shift to a nearby free tile." end,
  callbackOnTakeDamage=function(self,eff,src,x,y,kind,dam,state)
    if dam<=self.max_life*0.1 or self.turn_procs.mobile_phase_shift then return end
    self.turn_procs.mobile_phase_shift=true
    local nx,ny=util.findFreeGrid(self.x,self.y,1,true,{[engine.Map.ACTOR]=true})
    if nx then self:move(nx,ny,true) end
    return {dam=dam*0.5}
  end,
}
