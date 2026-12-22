-- forceWait can finish a save between ticks without unregistering its worker.
do
  local tick=_M.tick
  function _M:tick(...)
    local worker=self.__coroutines and self.__coroutines.savefilepipe
    if worker and savefile_pipe and worker==savefile_pipe.co and not savefile_pipe.saving
        and coroutine.status(worker)=="dead" then
      self.__coroutines.savefilepipe=nil
      print("[Mobile] retired completed savefilepipe")
    end
    return tick(self,...)
  end
end
