-- Expose the two missing set predicates already consumed by the 1.7.6
-- seasonal eyes and psionic foci. Set bonuses remain entirely upstream.
local newEntity=(function(register)
  return function(e,...)
    if e.keywords then
      for _,family in ipairs{"harmonious","resonating"} do
        local key="ms_set_"..family
        if e.keywords[family] and e[key]==nil and not e.set_list then
          e[key]=true
          local match=family=="harmonious" and "ms_set_nature" or "ms_set_psionic"
          e.set_list={multiple=true,[family]={{match,true}}}
        end
      end
    end
    return register(e,...)
  end
end)(newEntity)
