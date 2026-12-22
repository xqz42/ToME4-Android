-- Combat.attackTargetWith reads weapon.convert_damage. Normalize the legacy
-- field only when no canonical value was supplied by the original definition.
local newEntity=(function(register)
  return function(e,...)
    local c=e.combat
    if type(c)=="table" and type(c.damage_convert)=="table" and c.convert_damage==nil then
      c.convert_damage=c.damage_convert
      c.damage_convert=nil
    end
    return register(e,...)
  end
end)(newEntity)
