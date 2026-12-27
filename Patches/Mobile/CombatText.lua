-- Reset only damage-type entries left by a failed coroutine resume. The
-- original coroutine.resume call and its result tuple remain untouched.
local mobileIctBaseLoaded = _M.loaded
local function mobileIctPack(...)
	return {n=select("#", ...), ...}
end

-- Game:loaded also runs before the global game reference exists.
function _M:loaded(...)
    local loaded = mobileIctPack(mobileIctBaseLoaded(self, ...))
	local mobileIctStacks = {}
	if type(DamageType.ict_damageTypeStack)=="table" then
		mobileIctStacks[#mobileIctStacks + 1] = DamageType.ict_damageTypeStack
	end
	if type(DamageType.ict_cjk_damageTypeStack)=="table" then
		mobileIctStacks[#mobileIctStacks + 1] = DamageType.ict_cjk_damageTypeStack
	end
	local state = coroutine.__mobileIctResume
	if #mobileIctStacks == 0 then
		if state then
			state.stacks = {}
			if coroutine.resume == state.wrapper then coroutine.resume = state.resume end
		end
		return unpack(loaded,1,loaded.n)
	end
	if not state then
		state = {resume=coroutine.resume, stacks={}}
		state.wrapper = function(co, ...)
			local depths = {}
			for i, stack in ipairs(state.stacks) do depths[i] = #stack end
			local results = mobileIctPack(state.resume(co, ...))
			if results[1] == false then
				for i, stack in ipairs(state.stacks) do
					local depth = depths[i]
					while #stack > depth do stack[#stack] = nil end
				end
			end
			return unpack(results, 1, results.n)
		end
		coroutine.__mobileIctResume = state
	end
	state.stacks = mobileIctStacks
	coroutine.resume = state.wrapper
	return unpack(loaded, 1, loaded.n)
end
