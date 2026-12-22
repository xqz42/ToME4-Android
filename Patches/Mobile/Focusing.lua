-- The tooltip promises two turns per distinct talent. The upstream call
-- swaps amount and count and allows the same cooldown to be selected twice.
local newEntity=(function(register)
  return function(e,...)
    if e.unique_ego=="charm_proc_focusing" then
      e.charm_on_use[1][3]=function(item,who)
        who:talentCooldownFilter(nil,2,item.focusing_amt,false)
      end
    end
    return register(e,...)
  end
end)(newEntity)
