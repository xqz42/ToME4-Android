-- Fixed upstream endpoints only. 1.7.6 has no authenticated metaserver or
-- TLS negotiation. Never accept a redirect or a hostname from an addon.
local endpoint = "profiles.te4.org"
local function mobileNews(body)
    local news=profileData(body)
    if not news or type(news.text)~="string" then return nil end
    local link=type(news.link)=="string" and news.link:gsub("^http://te4%.org/","https://te4.org/") or ""
    if not link:match("^https://te4%.org/") then link=nil end
    return table.serialize{text=news.text,link=link,version=news.version}
end
local function channel(port)
    if cprofile.watch and not cprofile.watch(port==2257 and 0 or 1,-1) then return nil end
    local s = socket.tcp()
    if not s then return nil end
    s:settimeout(4)
    s:settimeout(4,"t")
    if not s:connect(endpoint,port) then s:close(); return nil end
    if cprofile.watch and not cprofile.watch(port==2257 and 0 or 1,s:getfd()) then s:close(); return nil end
    return s
end

local function close(self,key)
    local s=self[key]
    self[key]=nil
    if s then
        if cprofile.watch then cprofile.watch(key=="sock" and 0 or 1,-1) end
        s:close()
    end
end

function _M:disconnect()
    close(self,"psock")
    close(self,"sock")
    self.auth,self.funfacts_wait,self.funfacts,self.last_line=nil,nil,nil,nil
    self.nextPull=nil
    self.nextConnect=os.time()+5
    sessionActive(false)
    sessionActive(5)
    cprofile.pushEvent("e='Disconnected'")
end

function _M:connectedPull()
    if self.psock then return true end
    if not self.auth or (self.nextPull or 0)>os.time() then return false end
    self.nextPull=os.time()+5
    local s=channel(2258)
    if not s then sessionActive(7); return false end
    self.psock=s
    if not s:send(tostring(self.auth.push_id).."\n") then close(self,"psock"); sessionActive(7); return false end
    sessionActive(4)
    print("[MobileProfile] push channel ready")
    return true
end

function _M:connected()
    -- Do not keep pinging or reconnecting for an idle, unsigned-in player.
    if self.sock and not self.auth and not self.user_login and os.time()-self.last_ping>=30 then
        close(self,"sock")
        self.publicIdle=true
        sessionActive(8)
        return false
    end
    if self.sock then return true end
    if self.publicIdle or mobileMode==0 or (self.nextConnect or 0)>os.time() then return false end
    self.sock=channel(2257)
    if not self.sock then
        self:disconnect()
        if not self.user_login then self.publicIdle=true; sessionActive(9) end
        return false
    end
    self.last_ping=os.time()
    sessionActive(1)
    cprofile.pushEvent("e='Connected'")
    if self.user_login and self.user_pass then
        if self:login() then
            self.chat:reconnect()
            if self.cur_char and mobileMode==2 then self:orderCurrentCharacter(self.cur_char) end
        end
    end
    if not self.sock then return false end
    if not self.auth and not self.loggingIn then self:orderFunFactsGrab{module="tome"} end
    return self.sock~=nil
end

function _M:sendBytes(data)
    if self.sock and self.sock:send(data) then return true end
    self:disconnect()
    error("profile write interrupted",0)
end

function _M:command(c,...)
    local line=c.." "..table.concat({...}," ")
    if line:find("[\r\n%z]") then error("invalid profile line",0) end
    self:sendBytes(line.."\n")
end

function _M:receive(size)
    if not self.sock then return nil end
    if size~="*l" and (type(size)~="number" or size<0 or size>16777216) then
        self:disconnect()
        return nil
    end
    local data=self.sock:receive(size)
    if not data then self:disconnect() end
    return data
end

function _M:read(code)
    local l=self:receive("*l")
    if not l then return nil end
    if code and l:sub(1,3)~=code then
        self.last_error=l:sub(5)
        return nil,"bad code"
    end
    self.last_line=l:sub(5)
    return l
end

function _M:pread()
    local l=self.psock:receive("*l")
    if not l then close(self,"psock"); sessionActive(7); self.nextPull=os.time()+5 end
    return l
end

local function failure(self)
    self.auth,self.user_login,self.user_pass=nil,nil,nil
    sessionActive(false)
    sessionActive(6)
    cprofile.pushEvent("e='Auth' ok=false reason='login or connection failed'")
    return false
end

function _M:login()
    local user,proof=self.user_login,self.user_pass
    self.user_login,self.user_pass=nil,nil
    if not self.sock or not user or not proof then return failure(self) end
    self:command("AUTH",user)
    if not self:read("200") then return failure(self) end
    self:command("PASH",proof)
    if not self:read("200") then return failure(self) end
    local auth=profileData(self.last_line)
    self.last_line=nil
    if not auth or type(auth.login)~="string" or type(auth.name)~="string" or
       type(auth.page)~="string" or (type(auth.push_id)~="string" and type(auth.push_id)~="number") or
       tostring(auth.push_id):find("[%c]") or tostring(auth.push_id)=="" then
        self:disconnect()
        return failure(self)
    end
    self.auth,self.user_login,self.user_pass=auth,user,proof
    sessionActive(true)
    sessionActive(3)
    self:orderMobileResume()
    self:connectedPull()
    return true
end

function _M:orderMobileResume()
    if self.auth and self.sock and sessionActive() then
        -- Keep the push ticket and WebView credentials out of the main VM.
        local public={}
        for _,key in ipairs{"login","name","page","donated","dlcs","drupid","steamid","sub"} do
            public[key]=self.auth[key]
        end
        cprofile.pushEvent(string.format("e='Auth' ok=%q",table.serialize(public)))
        self.chat:forwardFriends()
    else
        cprofile.pushEvent("e='Auth' ok=false reason='offline'")
    end
end

function _M:orderLogoff()
    self.user_login,self.user_pass,self.cur_char=nil,nil,nil
    self.setConfigsBatching,self.setConfigsBatchingLevel=nil,nil
    self:disconnect()
    self.chat=UserChat.new(self)
    self.nextConnect,self.nextPull=nil,nil
    cprofile.pushEvent("e='Logoff'")
end

function _M:orderLogin(o)
    if mobileMode==0 or self.auth or type(o.l)~="string" or o.l:find("[%c]") or
       type(o.p)~="string" or #o.p~=40 or not o.p:match("^%x+$") then
        return failure(self)
    end
    self.nextConnect,self.publicIdle=nil,nil
    self.loggingIn=true
    local connected=self:connected()
    self.loggingIn=nil
    if not connected then return failure(self) end
    self.user_login,self.user_pass=o.l,o.p
    return self:login()
end

local privateOrders={SaveCharball=true, SaveChardump=true, CurrentCharacter=true,
    RegisterNewCharacter=true, SaveMD5=true, CheckSaveMD5=true}
local publicOrders={Login=true, Logoff=true, MobileResume=true, GetNews=true, FunFactsGrab=true, Ping=true}
function _M:handleOrder(line)
    -- Local queue messages are generated by the trusted engine, not the server.
    local o=line:unserialize()
    if not o or type(o.o)~="string" or mobileMode==0 then return end
    if o.o=="NewProfile2" or o.o=="SteamLogin" or o.o=="CodeReturn" or
       o.o:find("^AddonAuthoring") or o.o=="AddonEnableUpload" then return end
    if not publicOrders[o.o] and not self.auth then return end
    if mobileMode~=2 and privateOrders[o.o] then return end
    if not self.sock and o.o~="Login" and o.o~="Logoff" and o.o~="MobileResume" then return end
    local f=self["order"..o.o]
    if f then f(self,o) end
end
