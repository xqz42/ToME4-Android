-- 1.7.6 declares the healing percentage but omits its direct-heal callback.
-- Preserve stronger regeneration and avoid triggering on periodic recovery.
local newTalent = (function(register)
  return function(t,...)
    if t.name=="ervevev" and t.type[1]=="wild-gift/malleable-body" and not t.callbackOnHeal then
      t.callbackOnHeal=function(self,t,value)
        if not self:attr("allow_on_heal") or value<=0 then return end
        local amount=math.min(value,self.max_life-self.life)
        if amount<=0 then return end
        local power=amount*t.getPower(self,t)/600
        local old=self:hasEffect(self.EFF_REGENERATION)
        if old and old.power*old.dur>=power*6 then return end
        self:setEffect(self.EFF_REGENERATION,6,{power=power})
      end
    end
    return register(t,...)
  end
end)(newTalent)
