-- The bundled desktop frontend is hosted by Android. No desktop HTTP
-- listener, network RPC or Copas event loop runs inside a game session.
require "engine.class"
local show = assert(__tomeDeveloper)
module(..., package.seeall, class.make)

function _M:init()
    self.running = false
end
function _M:start()
    show(-1)
end
function _M:toggle()
    self:start()
end
function _M:stop()
    self.running = false
end
function _M:tick()
    -- Android owns the dialog lifetime. There is no socket work to poll.
    return self.running
end
