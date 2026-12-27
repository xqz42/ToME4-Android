-- The Android activity accepts no URL, credentials or session from Lua.
local openSite = assert(__tomeOfficialSite)
__tomeOfficialSite = nil
function _M:init()
    local function label(en, hans, hant, ja)
        if config.settings.locale == "ja_JP" then return ja end
        if config.settings.locale == "zh_hans" then return hans end
        if config.settings.locale == "zh_hant" then return hant end
        return en
    end
    Dialog.init(self, _t"Welcome to Tales of Maj'Eyal", math.min(720, game.w * 0.9), 200)
    local text = label(
        "Play offline or turn on networking under Settings. For chat, enable the game account there, restart and sign in under Online Profile. Website sign-in is separate.",
        "可离线游玩。联网开关在安卓菜单「系统设置」页。要聊天，请再到「系统设置」开启「游戏联机」，重启游戏后在主菜单登录。\n\n下方的登录仅用于官网。",
        "可離線遊玩。聯網開關在安卓選單「系統設定」中。要聊天，請再到「系統設定」開啟「遊戲聯機」，重啟遊戲後在主選單登入。\n\n下方的登入僅用於官網。",
        "オフラインで遊べます。通信は Android の設定で有効にしてください。チャットにはゲーム接続を有効にして再起動し、Online Profile でログインします。サイトへのログインは別です。")
    local desc = Textzone.new{width=self.iw, auto_height=true, text=text}
    local play = Button.new{text=label("Continue", "继续游戏", "繼續遊戲", "続ける"), fct=function()
        profile:checkFirstRun()
        util.showMainMenu()
    end}
    local site = Button.new{text=label("Sign in at te4.org", "登录官网 te4.org", "登入官網 te4.org", "te4.org にログイン"), fct=openSite}
    self:loadUI{
        {left=0, top=0, ui=desc},
        {left=0, bottom=0, ui=play},
        {right=0, bottom=0, ui=site},
    }
    self:setupUI(false, true)
end
