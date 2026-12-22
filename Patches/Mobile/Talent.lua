-- Installed once per game VM before engine scripts can cache xpcall.
-- Adapt the coroutine relay pattern described by Kepler's Coxpcall.
local native, co, traceback = xpcall, coroutine, debug.traceback
local running, create, resume, yield, status = co.running, co.create, co.resume, co.yield, co.status
local unpack, select, tostring, type = unpack, select, tostring, type
local owners = setmetatable({}, {__mode="k"})
local function current()
  local thread = running()
  return owners[thread] or thread
end
local function pack(...) return {n=select("#", ...), ...} end
local function protected(action, handler)
  local parent = current()
  if not parent or type(action) ~= "function" or (handler ~= traceback and handler ~= debug.traceback) then
    return native(action, handler)
  end
  local child = create(action)
  owners[child] = parent
  local result = pack(resume(child))
  while result[1] and status(child) == "suspended" do
    result = pack(resume(child, yield(unpack(result, 2, result.n))))
  end
  owners[child] = nil
  if not result[1] then return false, traceback(child, tostring(result[2])) end
  return unpack(result, 1, result.n)
end
co.running, xpcall = current, protected
co.__mobileTalent=function(action) return protected(action,traceback) end
-- No game state, dialogs, RNG or files are touched by the startup check.
local test = create(function()
  local parent = co.running()
  local ok, a, b = xpcall(function()
    assert(co.running() == parent)
    return yield("dialog")
  end, traceback)
  assert(ok and a == nil and b == 42)
end)
local ok, result = resume(test)
assert(ok and result == "dialog" and status(test) == "suspended")
assert(resume(test, nil, 42))
assert(status(test) == "dead")
