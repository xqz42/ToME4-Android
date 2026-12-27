// Local data only. Drafts never reach the game filesystem or an HTTP RPC.
window.tomeEditor = (() => {
    let chat, key, timer;
    function status(msg) { document.title = "ToME · " + (chat ? "对话" : "地图脚本") + " · " + msg; }
    function check() {
        clearTimeout(timer);
        timer = setTimeout(() => {
            const out = document.getElementById("mainmap");
            const {lua, lauxlib} = fengari;
            const {to_luastring, to_jsstring} = lua;
            const L = lauxlib.luaL_newstate();
            try {
                const code = to_luastring(editor.getValue());
                out.textContent = lauxlib.luaL_loadbuffer(L, code, code.length, to_luastring("@map.lua")) === lua.LUA_OK ?
                    "Lua 语法检查通过（Fengari）" : to_jsstring(lua.lua_tostring(L, -1));
            } finally { lua.lua_close(L); }
        }, 350);
    }
    function restore() {
        try {
            const saved = localStorage.getItem(key);
            if (!saved) { status("暂无草稿"); return; }
            if (chat) editor.import(JSON.parse(saved));
            else editor.setValue(saved, -1);
            status("已恢复草稿");
        } catch (e) { status("草稿读取失败"); }
    }
    function save() {
        try {
            localStorage.setItem(key, chat ? JSON.stringify(editor.export()) : editor.getValue());
            status("草稿已保存在本机"); return true;
        } catch (e) { status("保存失败，请检查可用空间"); return false; }
    }
    function ready(isChat) {
        chat = isChat;
        key = chat ? "chat-1" : "map-1";
        status("可打开原版模板");
        if (localStorage.getItem(key)) restore();
        if (!chat) check();
    }
    return {ready, check, restore, save, open: () => $("#modal-load").modal()};
})();
function rawrpc(name, data) {
    const list = name.startsWith("chat/") ? Object.keys(samples.chats) :
        Object.keys(samples.maps).map(s => ({zone:s.split("/")[0],file:s.split("/")[1]}));
    switch (name) {
    case "chat/load_editables": case "mapscript/load_editables":
        return JSON.stringify([{short_name:"tome",name:"ToME 1.7.6",list}]);
    case "chat/load_datas": case "mapscript/load_datas":
        return JSON.stringify({quests:samples.quests,zones:samples.zones,factions:[],inven_slots:[],descriptors:[]});
    case "chat/load": return JSON.stringify(samples.chats[data.file]);
    case "chat/save": return tomeEditor.save();
    default: throw new Error("未知的本机模板操作");
    }
}
