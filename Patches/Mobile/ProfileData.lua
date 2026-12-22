-- Parse the 1.7.6 assignment format as data. Do not run Lua from the socket,
-- including inside the engine's general purpose unserialize sandbox.
local function profileData(s)
    if type(s) ~= "string" or #s > 16777216 then return nil end
    local pos, entries = 1, 0
    local function peek()
        pos = s:match("^%s*()",pos)
        return s:sub(pos,pos)
    end
    local function take(c)
        if peek() ~= c then error("unexpected delimiter",0) end
        pos = pos + 1
    end
    local function word()
        local key, nextpos = s:match("^([_%a][_%w]*)()", pos)
        if not key then error("invalid key",0) end
        pos = nextpos
        return key
    end
    local escapes = {a="\a",b="\b",f="\f",n="\n",r="\r",t="\t",v="\v"}
    local function quoted(q)
        pos = pos + 1
        local pieces = {}
        while true do
            local edge = s:find("[\\"..q.."]",pos)
            if not edge then error("unterminated string",0) end
            pieces[#pieces+1] = s:sub(pos,edge-1)
            pos = edge+1
            if s:sub(edge,edge) == q then return table.concat(pieces) end
            local c = s:sub(pos,pos)
            local digits = s:match("^(%d%d?%d?)",pos)
            if digits then
                pieces[#pieces+1] = string.char(tonumber(digits))
                pos = pos+#digits
            else
                pieces[#pieces+1] = escapes[c] or c
                pos = pos+1
            end
        end
    end
    local fields
    local function value(depth)
        local c = peek()
        if c == "'" or c == '"' then return quoted(c) end
        if c == "[" then
            local level,start=s:match("^%[(=*)%[()",pos)
            if not start then error("invalid long string",0) end
            local stop,last=s:find("]"..level.."]",start,true)
            if not stop then error("unfinished long string",0) end
            pos=last+1
            return (s:sub(start,stop-1):gsub("\r\n","\n"):gsub("^\n",""))
        end
        if c == "{" then
            pos = pos+1
            local t = fields(depth+1)
            take("}")
            return t
        end
        if c:match("[%d%.%-]") then
            local v, last = s:match("^([%d%.%-%+Ee]+)()",pos)
            v = tonumber(v)
            if not v or math.abs(v) == math.huge then error("invalid number",0) end
            pos = last
            return v
        end
        local v = word()
        if v == "true" then return true end
        if v == "false" then return false end
        if v ~= "nil" then error("invalid value",0) end
    end
    fields = function(depth)
        if depth > 48 then error("table too deep",0) end
        local t, nextIndex = {}, 1
        while true do
            local c = peek()
            if c == "" or (c == "}" and depth > 0) then return t end
            entries = entries+1
            if entries > 180000 then error("too many fields",0) end
            if depth == 0 and s:sub(pos,pos+2) == "_G[" then pos=pos+2; c="[" end
            local k
            local indexed = depth > 0 and not s:find("^[_%a][_%w]*%s*=",pos)
            if c == "[" and not s:find("^%[=*%[",pos) then
                pos = pos+1
                k = value(depth)
                if type(k) ~= "string" and type(k) ~= "number" then error("invalid index",0) end
                take("]")
                take("=")
            elseif indexed then
                k=nextIndex
                nextIndex=nextIndex+1
            else
                k = word()
                take("=")
            end
            t[k] = value(depth)
            c = peek()
            if c == "," or c == ";" then pos = pos+1 end
        end
    end
    local ok, t = pcall(fields,0)
    if ok then return t end
    print("[MobileProfile] rejected invalid data")
    return nil
end
