-- Keep ToME's movement, collision, faction and turn rules. Only the existing
-- movement-mode action may change the flag, on the game's own thread.
if __mobileBumpMode then
    local sync = __mobileBumpMode
    local setup, display = _M.setupCommands, _M.display
    local owner, player, level, scope, toggle
    local function target(g)
        return config.settings.tome.actor_based_movement_mode and g.player or g
    end
    function _M:setupCommands(...)
        setup(self, ...)
        local original = assert(self.key.virtuals.TOGGLE_BUMP_ATTACK)
        owner, toggle = self, original
        player, level, scope = nil, nil, nil
        sync(0)
        self.key:addBind("TOGGLE_BUMP_ATTACK", function(sym, ...)
            -- The sword icon uses triggerVirtual without a physical key.
            -- Keep explicit keyboard bindings and one-tap recovery intact.
            if sym == nil and self.player and not target(self).bump_attack_disabled then
                sync(-2)
                return
            end
            return original(sym, ...)
        end)
    end
    function _M:display(...)
        local p = self == game and self == owner and self.inited and self.level
            and self.level.map and not self.change_res_dialog and #self.dialogs == 0
            and self.player and not self.player.dead and self.player or nil
        if p then
            local current = target(self)
            local changed = player ~= p or level ~= self.level or current ~= scope
            player, level, scope = p, self.level, current
            if sync(scope.bump_attack_disabled and 2 or 1, changed) then
                toggle()
                sync(scope.bump_attack_disabled and 2 or 1, true)
            end
        elseif player then
            player, level, scope = nil, nil, nil
            sync(0)
        end
        return display(self, ...)
    end
end
