-- Appended to the boot module's Addons dialog. Only this transient list sees
-- the two settings rows. Neither is an addon dependency in a character save.
local function label(en, hans, hant)
	local locale = config.settings.locale
	if locale == "zh_hans" then return hans end
	if locale == "zh_hant" then return hant end
	return en
end

local function setting(key, title)
	return {mobile_choice=key, long_name=title, version_txt="", addon_version_txt=""}
end

local titles={
    -- CATALOG_TITLES
}
function _M:mobileChoices(mod)
	if mod.short_name ~= "tome" then return end
	local by = {}
	for _, add in ipairs(mod.adds) do
		by[add.short_name] = add
		if add.mobile_optional then
			add.mobile_choice = add.short_name
			local title = titles[add.short_name:lower()]
			if title and config.settings.locale == "zh_hans" then add.long_name = title end
		end
	end
	self.mobileIndex=by
	local function pair(base, extra, base_name, extra_name)
		if not base or not extra then return end
		base.mobile_choice, extra.mobile_choice = base.short_name, extra.short_name
		base.mobile_other, extra.mobile_other = extra, base
		extra.mobile_replacement = true
		base.long_name, extra.long_name = base_name, extra_name
	end
	pair(by["mod-descriptions"], by.better_item_desc,
		label("Item text · Chinese", "物品描述 · 中文增强（二选一）", "物品說明 · 中文增強（二選一）"),
		label("Item text · Better (English)", "物品描述 · 英文增强（二选一）", "物品說明 · 英文增強（二選一）"))
	pair(by.improved_combat_text_v2, by.improved_combat_text_v2e_cjk,
		label("Combat text · Original", "战斗飘字 · 原版（二选一）", "戰鬥飄字 · 原版（二選一）"),
		label("Combat text · CJK", "战斗飘字 · 中日韩字体（二选一）", "戰鬥飄字 · 中日韓字體（二選一）"))
	if config.settings.mobile_profile_session then return end
	local list = {
		setting("challenges", label("Unlock difficulties & campaigns", "解锁难度与战役", "解鎖難度與戰役"))
	}
	local ordinary = {}
	local rows = {}
	for _, add in ipairs(mod.adds) do
		if add.teaa == "/addons/tome-ignore_rc_locks.teaa" and add.short_name == "ignore_rc_locks" then
			add.mobile_choice = "ignore_rc_locks"
			add.long_name = label("Unlock races & classes", "解锁种族与职业", "解鎖種族與職業")
		elseif add.mobile_possessor then
			add.mobile_choice = "possessors"
			add.long_name = label("Donor extras (offline)", "本地捐赠内容（附身者、探索）", "本地捐贈內容（附身者、探索）")
		end
		if add.mobile_choice == "ignore_rc_locks" or add.mobile_choice == "possessors" then rows[add.mobile_choice] = add
		else ordinary[#ordinary+1] = add end
	end
	for _, key in ipairs({"ignore_rc_locks", "possessors"}) do
		if rows[key] then list[#list+1] = rows[key] end
	end
	list[#list+1] = setting("developer", label("Developer mode", "开发者模式", "開發者模式"))
	for _, add in ipairs(ordinary) do list[#list+1] = add end
	mod.adds = list
end

-- Reuse the original setting writers. Only enable the exact bundled local
-- entries and never rewrite the player's choices for unrelated addons.
function _M:mobileUnlockAll()
    if config.settings.mobile_profile_session then return false end
    local choices = {}
    for _, mod in ipairs(self.list) do
        if mod.short_name == "tome" then
            for _, item in ipairs(mod.adds) do
                if item.mobile_choice then choices[item.mobile_choice] = item end
            end
        end
    end
    local keys = {"challenges", "ignore_rc_locks", "possessors"}
    for _, key in ipairs(keys) do if not choices[key] then return false end end
    for _, key in ipairs(keys) do
        if not self:mobileEnabled(choices[key]) then self:switchAddon(choices[key]) end
    end
    return true
end

function _M:mobileEnabled(item)
	local key = item.mobile_choice
	if key == "challenges" then return config.settings.mobile_challenges ~= false end
	if key == "developer" then return config.settings.cheat end
	local addons = config.settings.addons.tome or {}
	if item.mobile_other then
		if item.mobile_replacement then return addons[key] == true end
		if addons[item.mobile_other.short_name] == true then return false end
	end
	if addons[key] ~= nil then return addons[key] end
	if item.mobile_optional then return false end
	return item.natural_compatible and item.dlc ~= "no"
end

function _M:mobileStatus(item)
	if self:mobileEnabled(item) then
		return "#LIGHT_GREEN#"..label("On", "已开启", "已開啟")
	end
	return "#GREY#"..label("Off", "已关闭", "已關閉")
end

function _M:mobileToggle(item)
	if item.mobile_other and not self:mobileEnabled(item) then
		local settings = config.settings.addons
		settings.tome = settings.tome or {}
		settings.tome[item.short_name] = false
		settings.tome[item.mobile_other.short_name] = false
		self.c_adds:generateRow(item.mobile_other)
	end
	if item.mobile_choice == "developer" or (item.cheat_only and not config.settings.cheat) then
		-- Ask the original game to display its warning and persist the answer.
		-- Closing this dialog first also refreshes the add-on list on return.
		game:unregisterDialog(self)
		local menu = require("engine.dialogs.GameMenu").new({"cheatmode"})
		game:registerDialog(menu)
		menu:use(menu.list[1])
		return true
	end
	if item.mobile_choice == "challenges" then
		config.settings.mobile_challenges = not self:mobileEnabled(item)
		game:saveSettings("mobile_challenges", "mobile_challenges = "..tostring(config.settings.mobile_challenges))
		self.c_adds:generateRow(item)
		return true
	end
	-- Resolve shared implementations before the normal addons.cfg write.
	-- Characters already created use saveuse, independent of these preferences.
	local by = self.mobileIndex
	local id = item.short_name
	if by and id and by[id] == item then
		local function set(other, value)
			if not by[other] then return end
			local settings = config.settings.addons
			settings.tome = settings.tome or {}
			settings.tome[other] = value
			self.c_adds:generateRow(by[other])
		end
		if not self:mobileEnabled(item) then
			if id=="zomnibus" or id=="zomnibus_lite" then
				set(id=="zomnibus" and "zomnibus_lite" or "zomnibus",false)
				set("compare",false)
				set("store_wishlist",false)
			elseif id=="compare" or id=="store_wishlist" then
				set("zomnibus",false)
				set("zomnibus_lite",false)
			elseif id=="arcanum-patches" then
				if not by.arcanum then return true end
				set("arcanum",true)
			end
		elseif id=="arcanum" then set("arcanum-patches",false) end
	end
	-- Real addons use the original addons.cfg writer in switchAddon.
	return false
end
