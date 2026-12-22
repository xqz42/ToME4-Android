-- 1.7.6 Combat.lua reads on-hit skills from the striking weapon only.
local newEntity=(function(register)
  return function(e,...)
    if e.base=="BASE_WHIP" and e.image=="object/artifact/focus_whip.png" and e.wielder and e.wielder.talent_on_hit and e.combat and not e.combat.talent_on_hit then
      e.combat.talent_on_hit=e.wielder.talent_on_hit
      e.wielder.talent_on_hit=nil
    end
    return register(e,...)
  end
end)(newEntity)
