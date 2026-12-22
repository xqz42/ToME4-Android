-- 1.7.6 source data has a misspelled category. Only scope the registration
-- adapter to the fingerprinted module, leaving all callbacks untouched.
local registerEffect = newEffect
local function newEffect(def)
  if def.type == "otber" then def.type = "other" end
  return registerEffect(def)
end
