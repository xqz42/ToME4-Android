package org.tome.mobilelab;

import android.app.AlertDialog;
import android.widget.Toast;

/** No text injection or key emulation. The game thread checks each action again. */
final class DeveloperTools {
    static void show(Game g){
        int ticket=Game.developerAction(0,0);
        int state=ticket&7;
        boolean main=state==1||state==2, active=state==2||state==4;
        String hint=g.profileMode!=0?Deep.t("联机账号会话 · 调试和本地解锁已隔离"):
            main?Deep.t("主菜单 · 开发者模式")+(active?Deep.t("已开"):Deep.t("已关")):
            state==4?Deep.t("开发者模式已开 · 当前角色"):state==3?Deep.t("当前角色 · 开发者模式未开"):Deep.t("请先回到主菜单或地图");
        String[] entries=main?new String[]{active?Deep.t("关闭开发者模式…"):Deep.t("开启开发者模式…"),Deep.t("一键开启本地解锁…"),Deep.t("远程设计器 · 本机编辑")}:
            state==4?new String[]{Deep.t("调试菜单  Ctrl+A"),Deep.t("Lua 控制台  Ctrl+L"),Deep.t("远程设计器 · 本机编辑"),Deep.t("如何关闭开发者模式")}:
            new String[]{Deep.t("远程设计器 · 本机编辑"),Deep.t("如何开启开发者模式和本地解锁")};
        new AlertDialog.Builder(g).setTitle(hint).setItems(entries,(dialog,index)->{
            if(index==(main||state==4?2:0)){LocalDesigner.choose(g);return;}
            if(main){
                if(index==0)send(g,ticket,1);
                else new AlertDialog.Builder(g).setTitle(Deep.t("开启本地解锁？"))
                    .setMessage(Deep.t("开启本机难度、战役、种族、职业和已内置的本地附加内容。仅影响本地游戏选项，不自动开启开发者模式，不更改官网账号、成就或已存角色。可在主菜单「模组 / Addons」逐项关闭。"))
                    .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("开启"),(d,i)->send(g,ticket,2)).show();
            }else if(state==4&&index<2)send(g,ticket,3+index);
            else new AlertDialog.Builder(g).setTitle(Deep.t("开发者模式"))
                .setMessage((g.profileMode==0?"":Deep.t("先在「系统设置 → 游戏联机」关闭游戏账号连接，保存退出并重开。\n\n"))+
                    Deep.t("请先备份并保存退出到主菜单，再点 ☰ → 游戏操作 → 开发者工具。开启后进入地图，可从这里直接调出调试菜单和 Lua 控制台。\n\n开发者模式会给载入的存档留下调试标记。关闭模式不会撤销已有标记。"))
                .setPositiveButton(Deep.t("知道了"),null).show();
        }).setNegativeButton(Deep.t("关闭"),null).show();
    }
    private static void send(Game g,int ticket,int action){
        if(Game.developerAction(ticket,action)==0)
            Toast.makeText(g,Deep.t("游戏状态已改变，请返回主菜单或地图再试"),Toast.LENGTH_LONG).show();
    }
}
