-- Resolve the chance before the dependent calculation, regardless of Lua table order.
local newEntity = (function(register)
  return function(t, ...)
    if type(t) == "table" and type(t.chance) == "table" and t.chance.__resolver == "mbonus_level"
        and type(t.inscription_data) == "table" and t.inscription_data.__resolver == "generic" then
      t.inscription_data.__resolve_last = true
      -- A last-pass generic result is not traversed again by Entity.resolve.
      local generate=t.inscription_data[1]
      if type(generate)=="function" then
        t.inscription_data[2]=generate
        t.inscription_data[1]=function(e,...)
          local data=e.inscription_data[2](e,...)
          if type(data.power)=="table" and data.power.__resolver=="mbonus_level" then
            data.power=resolvers.calc.mbonus_level(data.power,e)
          end
          return data
        end
      end
    end
    return register(t, ...)
  end
end)(newEntity)
