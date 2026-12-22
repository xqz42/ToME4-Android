-- Scope to GameState only. The generated artifact supplies its combat table
-- but its temporary owner must never replace the final object's back-link.
local table=(function(lib)
  local function merge(dst,src,replace,protected,...)
    local result=lib.merge(dst,src,replace,protected,...)
    if replace and type(protected)=="table" and protected.define_as and protected.uid and protected.randart_able then
      for _,key in ipairs{"combat","special_combat"} do
        local c=dst[key]
        if type(c)=="table" and c.self and c.self~=dst then c.self=dst end
      end
    end
    return result
  end
  return setmetatable({merge=merge},{__index=lib})
end)(table)
