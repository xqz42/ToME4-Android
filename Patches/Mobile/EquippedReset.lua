-- 1.7.6 growth callbacks re-equip before summon resets the wielder table.
-- Refresh the actual equipped modifier after the reset, preserving all slots.
local newEntity=(function(register)
  return function(e,...)
    if e.define_as=="CORPUS" then
      e.mobileOriginalSummon=assert(e.summon)
      e.summon=function(o,who,...)
        local equipped,_,slot=who:findInAllInventoriesBy("define_as",o.define_as)
        local refresh=equipped==o and who:getInven(slot).worn
        local previous=o.wielder.combat_critical_power
        local result=o:mobileOriginalSummon(who,...)
        if refresh and previous~=o.wielder.combat_critical_power then
          who:onTakeoff(o,slot,true)
          who:onWear(o,slot,true)
        end
        return result
      end
    end
    return register(e,...)
  end
end)(newEntity)
