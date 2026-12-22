-- Runs after original compatibility filters and before hook registration.
-- Do not change a saved dependency list. For a known redundant pair, let
-- the bundle supply the implementation and register both original identities.
if mod.short_name == "tome" then
    local by = {}
    for _, a in ipairs(adds) do by[a.short_name] = a end
    local bundle = by.zomnibus or by.zomnibus_lite
    if bundle and (by.compare or by.store_wishlist) then
        local function original(a, version, size, fingerprint)
            if not a or a.teaac or a.teaa ~= "/addons/tome-"..a.short_name..".teaa"
                or a.addon_version_txt ~= version then return false end
            local f = fs.open(a.teaa, "r")
            if not f then return false end
            local bytes = f:read(size + 1)
            f:close()
            return bytes and #bytes == size and require("md5").sumhexa(bytes) == fingerprint
        end
        local verified = (bundle == by.zomnibus and original(bundle, "17.9.7", 1428865, "c690934631b67271ccb892ba82ae86a4"))
            or (bundle == by.zomnibus_lite and original(bundle, "17.9.7", 1257488, "cf3938944db2e51dfee3752e49cb1543"))
        if verified then
            local function supplied(a)
                print("[mobile] "..a.short_name.." provided by "..bundle.short_name)
                a.hooks, a.superload, a.overload = false, false, false
            end
            if original(by.compare, "4.2.0", 39169, "ef8a599027a2a104f27516fa4f54a918") then supplied(by.compare) end
            if original(by.store_wishlist, "5.1.2", 110411, "9aebb3c630fa3e08d9409345d463b425") then supplied(by.store_wishlist) end
        end
    end
end
