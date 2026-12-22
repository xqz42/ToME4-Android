-- Only dispatch the two original bound commands when this live character
-- is playable. Do not send them through the keyboard or into a modal.
if __tomeDeveloper then
    local step, display = __tomeDeveloper, _M.display
    local previous, level
    function _M:display(...)
        local active = self == game and self.inited and self.level and self.level.map
            and not self.change_res_dialog and #self.dialogs == 0 and self.key
            and self.player and not self.player.dead and self.player or nil
        local mode = active and (config.settings.cheat and 4 or 3) or 0
        local command = step(mode, previous ~= active or level ~= self.level)
        previous, level = active, self.level
        if mode == 4 and not config.settings.mobile_profile_session then
            if command == 3 then self.key:triggerVirtual("DEBUG_MODE")
            elseif command == 4 then self.key:triggerVirtual("LUA_CONSOLE") end
        end
        return display(self, ...)
    end
end
