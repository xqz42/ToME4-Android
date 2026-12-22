-- This local adapter only redirects the original ShowErrorStack text writer.
local fs = (function(original, publish)
  local path
  local function islog(p) return type(p)=="string" and (p=="/error-logs" or p:sub(1,12)=="/error-logs/") end
  local proxy = setmetatable({}, {__index=original})
  function proxy.mkdir(p, ...)
    if islog(p) then return true end
    return original.mkdir(p, ...)
  end
  function proxy.open(p, mode, ...)
    if not islog(p) or mode~="w" then return original.open(p,mode,...) end
    local lines = {}
    return {
      write=function(_,line) lines[#lines+1]=line end,
      close=function() path=publish(table.concat(lines)) end
    }
  end
  function proxy.getRealPath(p, ...)
    if islog(p) then return path end
    return original.getRealPath(p,...)
  end
  return proxy
end)(fs, __tomeLog)
