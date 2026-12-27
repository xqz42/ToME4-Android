do
 local poll,draw=__mobileSheet,_M.display
 local refs,owner,turn,level={},nil,nil,nil
 local function clean(x)
   if type(x)=="table" and x.toString then x=x:toString() end
   return (tostring(x or ""):gsub("#UID[:%.%d]+#",""):gsub("#[%w_]+#",""):gsub("[\t\r\n]"," "))
 end
 local function describe(x)
   if type(x)=="table" and x.toString then x=x:toString() end
   return (tostring(x):gsub("#UID[:%.%d]+#",""):gsub("#([%w_]+)#",function(key)
     if key=="LAST" or (#key==6 and key:match("^%x+$")) then return "#"..key.."#" end
     if not colors[key] then return "" end
     local rgb=colors.simple(colors[key])
     return ("#%02X%02X%02X#"):format(rgb[1],rgb[2],rgb[3])
   end))
 end
 local function cap(p,t)
   return require("mod.dialogs.LevelupDialog").getMaxTPoints({actor=p},t)
 end
 local function compare(nextValue,currentValue,out)
   out:add({"color","LIGHT_GREEN"},currentValue or "",{"color","LAST"}," [→ ",{"color","YELLOW_GREEN"},nextValue,{"color","LAST"},"]")
 end
 local route=__mobileSheetRoute
 local setup=_M.setupCommands
 local original={}
 local classic,back
 local function ready(g)
   return g.player and g.level and g.paused and #g.dialogs==0 and not (g.target and g.target.active)
 end
 local function bind(g,name,page)
   local fn=g.normal_key.virtuals[name]
   if not fn then return end
   original[name]=fn
   g.normal_key.virtuals[name]=function(...)
     if g==game and ready(g) and route then
       return route(page)
     end
     return fn(...)
   end
 end
 function _M:setupCommands(...)
   local result=setup(self,...)
   bind(self,"USE_TALENTS",2)
   bind(self,"LEVELUP",2)
   return result
 end
 local draft,notice
 local function message(_,title,body)
   notice=clean(title).." "..clean(body)
 end
 local function closeDraft(g,commit)
   local d=draft
   if not d or g.dialogs[#g.dialogs]~=d then return "" end
   if commit then
     if not d:finish() then return notice or "" end
   else d:cancel() end
   g:unregisterDialog(d)
   draft=nil
   if d.on_finish then d.on_finish() end
   return "ok"
 end
 local function adjust(g,p,op,index)
   local stat=op==10 or op==11
   local t=not stat and refs[index] and refs[index].talent
   if stat then
     if not p.stats_def[index] then return "" end
   elseif not t or not t.type or p.talents_types[t.type[1]]==nil or p.talents_types_def[t.type[1]].hide then return "" end
   if not draft then
     if not original.LEVELUP or not ready(g) or p:attr("no_levelup_access") then return "" end
     original.LEVELUP()
     local d=g.dialogs[#g.dialogs]
     if not d or d.actor~=p or not d.actor_dup or not d.learnTalent then return "" end
     draft=d
     d.subtleMessage,d.simplePopup,d.simpleLongPopup=message,message,message
   end
   if stat then draft:incStat(index,op==10 and 1 or -1)
   elseif op==14 or op==15 then draft:learnType(t.type[1],op==14)
   else draft:learnTalent(t.id,op==12) end
   return notice or "ok"
 end
 local function request(g,op,index,ticket)
   if op==9 then
     if classic and g.dialogs[#g.dialogs]==classic then
       back=index
       return "close"
     end
     return ""
   end
   local p=g.player
   notice=nil
   if draft and g.dialogs[#g.dialogs]~=draft then
     if #g.dialogs==0 then draft=nil else return "" end
   end
   if op<0 and draft then closeDraft(g,false) end
   if op<0 or not p or not g.level or not g.paused or (#g.dialogs>0 and not draft) or g.target and g.target.active then
     refs,owner,level={},nil,nil
     return ""
   end
   if op>=10 then
     if owner~=p or level~=g.level or turn~=g.turn then return "" end
     if op==16 or op==17 then return closeDraft(g,op==16) end
     if op<=15 then return adjust(g,p,op,index) end
     return ""
   end
   if op==7 and not draft then
     local fn=original[({"LEVELUP","USE_TALENTS"})[op-5]]
     if not fn then return "" end
     fn()
     classic=g.dialogs[#g.dialogs]
     if not classic then return "" end
     back=nil
     route(1)
     return "opened"
   end
   if op<=3 then
     refs,owner,turn,level={},p,g.turn,g.level
     local out={"0\t"..clean(p.name).."\t"..clean(p.level).."\t"..math.floor(p:getEncumbrance()).." / "..math.floor(p:getMaxEncumbrance())}
     out[#out+1]=table.concat({"points",p.unused_stats or 0,p.unused_talents or 0,p.unused_talents_types or 0,p.unused_generics or 0},"\t")
     local function add(record,group,name,value)
       refs[#refs+1]=record
       out[#out+1]=#refs.."\t"..clean(group).."\t"..clean(name).."\t"..clean(value)
     end
     if op==2 then
       for _,k in ipairs{"STR","DEX","MAG","WIL","CUN","CON"} do
         local id=p["STAT_"..k]
         if id then
           local stat=p.stats_def[id]
           out[#out+1]=table.concat({"stat",id,clean(stat.name),p:getStat(id),p:getStat(id,nil,nil,true),draft and draft.stats_increased[id] or 0},"\t")
         end
       end
       local ranks={}
       for tid,rank in pairs(p.talents) do if rank>0 then ranks[tid]=rank end end
       for _,tt in ipairs(p.talents_types_def) do
         if not tt.hide and p.talents_types[tt.type]~=nil then
           for _,t in ipairs(tt.talents) do
             if not t.hide or (p.__show_special_talents and p.__show_special_talents[t.id]) then
               ranks[t.id]=ranks[t.id] or 0
             end
           end
         end
       end
       for tid,rank in pairs(ranks) do
         local t=p.talents_def[tid]
         if t and (rank==0 or (not t.hide and not t.hide_in_talent_list) or (p.__show_special_talents and p.__show_special_talents[tid])) then
           local cat=p.talents_types_def[t.type[1]]
           local family=t.type[1]:match("^[^/]+") or t.type[1]
           add({talent=t},cat and cat.name or t.type[1],t.name,rank)
           out[#out]=out[#out].."\t"..clean(_t(family,"talent category"):capitalize()).."\t"..clean(t.type[2]).."\t"..clean(t.mode).."\t"..clean(t.type[1]).."\t"..(p:knowTalentType(t.type[1]) and "1" or "0")
           local tree=cat and not cat.hide and p.talents_types[t.type[1]]~=nil
           out[#out]=out[#out].."\t"..(tree and (t.generic and "3" or "1") or "-1")
           out[#out]=out[#out].."\t"..(tree and type(t.points)=="number" and tostring(cap(p,t)) or "")
           out[#out]=out[#out].."\t"..clean(t.id).."\t"..("%.2f"):format(p:getTalentTypeMastery(t.type[1]))
           local image=t.display_entity and t.display_entity.image
           if type(image)=="string" then __mobileSkillIcon(-#refs,ticket,Tiles.baseImageFile(image)) end
         end
       end
     end
     return table.concat(out,"\n")
   end
   local r=refs[index]
   if not r or owner~=p or level~=g.level or turn~=g.turn then return "" end
   if r.talent and op==4 then
     local t=r.talent
     local rank=p.talents[t.id]
     local prefix=not rank and (describe(p:getTalentReqDesc(t.id,1)).."\n\n") or ""
     local cat=p.talents_types_def[t.type[1]]
     if cat and not cat.hide and p.talents_types[t.type[1]]~=nil then
       local learn,reason=p:canLearnTalent(t)
       if not learn and reason then prefix=describe(reason).."\n"..prefix end
     end
     local ok,result=pcall(function()
       if rank and rank>0 and cat and not cat.hide and p.talents_types[t.type[1]]~=nil and type(t.points)=="number" and rank<cap(p,t) then
         local req=p:getTalentReqDesc(t.id):toTString():tokenize(" ()[]")
         local nextReq=p:getTalentReqDesc(t.id,1):toTString():tokenize(" ()[]")
         prefix=prefix.."#{bold}#".._t"Current talent level: "..rank.." [→ "..(rank+1).."]#{normal}#".."\n"..describe(nextReq:diffWith(req,compare)).."\n"
         return p:getTalentFullDescription(t,1):diffWith(p:getTalentFullDescription(t),compare)
       end
       return p:getTalentFullDescription(t,(rank or 0)>0 and 0 or 1)
     end)
     p.talents[t.id]=rank
     if not ok then error(result) end
     return prefix..describe(result)
   end
   return ""
 end
 local bag=false
 local oldTip,bagTip
 function _M:display(...)
   if self==game and self.uiset and self.tooltip then
     local open=false
     for _,d in ipairs(self.dialogs or {}) do if d.mobile_inventory then open=true;break end end
     if open and not oldTip then
       local pt=self.uiset.init_size_mono or 12
       bagTip=require("mod.class.Tooltip").new(self.uiset.init_font_mono,math.ceil(pt*1.30),{255,255,255},{30,30,30,230},self.tooltip.max)
       oldTip,self.tooltip=self.tooltip,bagTip
     elseif not open and oldTip then
       if self.tooltip==bagTip then self.tooltip=oldTip end
       oldTip,bagTip=nil,nil
     end
   end
   local result=draw(self,...)
   if owner and (self.player~=owner or self.level~=level or self.turn~=turn) then refs,owner,level={},nil,nil end
   if poll and self==game then
     local visible=false
     for _,d in ipairs(self.dialogs or {}) do if d.mobile_inventory then visible=true;break end end
     if visible~=bag and __mobileBag then bag=visible;__mobileBag(visible) end
     if classic and #self.dialogs==0 then
       classic=nil
       route(0)
       if back and ready(self) then
         if back==1 then self.key:triggerVirtual("SHOW_INVENTORY") else route(2) end
       end
       back=nil
     end
     local id,op,index=poll()
     if id then
       local ok,value=pcall(request,self,op,index,id)
       if not ok then print("[MobileSheet] request failed",op,index,value);value="" end
       poll(id,value)
     end
   end
   return result
 end
end
