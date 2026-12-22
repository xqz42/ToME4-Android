-- Applied only to the verified boot MainMenu. An overlay can request an
-- action, never supply a Lua chunk or mutate settings from another thread.
if __tomeDeveloper then
    local step = __tomeDeveloper
    local render = _M.display or Dialog.display
    local previous
    function _M:display(...)
        local top = game.dialogs[#game.dialogs]
        local active = top == self and not config.settings.mobile_profile_session
        local command = step(active and (config.settings.cheat and 2 or 1) or 0, previous ~= self)
        previous = self
        if active and command == 1 then
            local menu = require("engine.dialogs.GameMenu").new({"cheatmode"})
            game:registerDialog(menu)
            menu:use(menu.list[1])
        elseif active and command == 2 then
            local addons = require("mod.dialogs.Addons").new()
            if addons.mobileUnlockAll and addons:mobileUnlockAll() then step(-2)
            else game:registerDialog(addons) end
        end
        return render(self, ...)
    end
end
