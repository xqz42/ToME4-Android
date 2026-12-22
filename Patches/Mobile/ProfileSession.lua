-- This chunk is compiled into engine.PlayerProfile. The C flag only tells a
-- new Lua VM whether the still-live worker has an authenticated connection.
-- The normal Auth event and the original module/addon checks are mandatory.
function _M:start()
    self:loadGenericProfile()
    self.generic.online, self.generic.onlinesteam = nil, nil
    if mobileMode == 0 then return end
    if sessionActive() then
        self.waiting_auth = true
        core.profile.pushOrder("o='MobileResume'")
        self:waitFirstAuth()
    end
    self:funFactsGrab("tome")
end

function _M:performlogin(login, pass)
    if mobileMode == 0 or config.settings.disable_all_connectivity then return end
    if type(login) ~= "string" or login:find("[%c]") or #login < 2 or #login > 200 or
        type(pass) ~= "string" or #pass < 4 or self.auth then return end
    self.auth_tried, self.auth_last_error, self.connected = nil, nil, nil
    self.no_more_wait_auth = nil
    self.login, self.pass = login, sha1(pass)
    self:tryAuth()
    self.pass = nil
    self:waitFirstAuth()
    if self.waiting_auth then
        self.waiting_auth = false
        self.auth_last_error = "network"
        core.profile.pushOrder("o='Logoff'")
    end
    if not self.auth then self.login=nil end
end

function _M:logOut()
    self.login, self.pass, self.auth, self.waiting_auth = nil, nil, nil, false
    self.generic.online = nil
    sessionActive(false)
    core.profile.pushOrder("o='Logoff'")
end

-- A master-switch transition invalidates all outstanding events, including
-- a late Auth reply or character update. Only the game thread may rebuild
-- the menu, and reopening networking always requires fresh credentials.
local nextProfileEvent=_M.popEvent
function _M:popEvent(specific)
    if mobileMode>0 and core.profile.networkChanged then
        local online=core.profile.networkChanged()
        if online~=nil then
            sessionActive(false)
            self.auth,self.login,self.pass,self.waiting_auth=nil,nil,nil,false
            self.connected,self.auth_tried,self.funfacts=nil,nil,nil
            self.evt_cbs,self.saved_events={},{}
            config.settings.disable_all_connectivity=not online
            return {e="MobileNetwork",enabled=online}
        end
        if config.settings.disable_all_connectivity then return nil end
    end
    return nextProfileEvent(self,specific)
end

function _M:eventMobileNetwork(e)
    if type(game)=="table" and game.dialogs then
        local menu=game.dialogs[#game.dialogs]
        if menu and menu.__CLASSNAME=="mod.dialogs.MainMenu" then menu:on_recover_focus() end
    end
end

-- Registration belongs on HTTPS. Never submit an email or new password
-- through the game's legacy transport, even from a nonstandard dialog.
function _M:newProfile()
    return nil, "Register at https://te4.org"
end

-- The game still decides whether a module is valid, whether a character
-- has a UUID and whether the in-game upload preference is on.
if mobileMode ~= 2 then
    for _, name in ipairs{"registerNewCharacter", "registerSaveCharball", "registerSaveChardump",
                          "currentCharacter", "setSaveID"} do
        _M[name] = function() return nil end
    end
end
