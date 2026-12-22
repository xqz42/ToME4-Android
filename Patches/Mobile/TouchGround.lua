-- Injected just before return _M in the stock ToME player class. Keep the
-- confirmation out of saves and do not retain a discarded level or actor.
do
    local input, original = assert(__tomeGroundTouch), assert(_M.mouseMove)
    __tomeGroundTouch = nil
    local pending = setmetatable({}, {__mode="v"})
    function _M:mouseMove(tx, ty, forced, ...)
        local mode, click, tick, epoch = input()
        local level = game and game.level
        local map = level and level.map
        if mode == 0 or forced or not map or self ~= game.player or not tx or not ty
                or not self.x or not self.y or not config.settings.mouse_move then
            pending.same = nil
            return original(self, tx, ty, forced, ...)
        end
        -- The engine bounds map-edge clicks before choosing the path.
        local x, y = util.bound(tx, 0, map.w - 1), util.bound(ty, 0, map.h - 1)
        local actor = map(x, y, Map.ACTOR)
        -- Waiting on the player's own tile and clicking a visible actor
        -- (including normal bump combat) remain ordinary game interactions.
        if (self.x == x and self.y == y) or (actor and self:canSee(actor)) then
            pending.same = nil
            return original(self, tx, ty, forced, ...)
        end
        local same = pending.same and mode == 1 and pending.serial + 1 == click
            and pending.epoch == epoch and tick >= pending.tick and tick - pending.tick <= 1800
            and pending.level == level and pending.map == map and pending.who == self
            and pending.turn == game.turn and pending.px == self.x and pending.py == self.y
            and pending.x == x and pending.y == y
        pending.same = nil
        if same then
            input(false)
            return original(self, tx, ty, forced, ...)
        end
        if mode == 1 then
            pending.same, pending.serial, pending.tick, pending.epoch = true, click, tick, epoch
            pending.level, pending.map, pending.who, pending.turn = level, map, self, game.turn
            pending.px, pending.py, pending.x, pending.y = self.x, self.y, x, y
        end
        if mode ~= 3 then input(true) end
    end
end
