package org.tome.mobilelab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.CheckBox;
import android.widget.Toast;

/** Deliberately outside the player home, content, layout and import/export preferences. */
final class ProfileLink {
    private static final String PREFERENCES="game-profile-consent";
    private static final String KEY="te4-176-tcp-v1";
    private static final String NETWORK="enable-network";
    static void initialize(Context c){
        OfficialMods.network(c.getSharedPreferences(PREFERENCES,0).getBoolean(NETWORK,false));
    }
    static boolean requireNetwork(Activity a){
        if(OfficialMods.enabled())return true;
        Toast.makeText(a,"联网已关闭。请在 ☰ → 游戏操作 页末尾打开「联网开关」",Toast.LENGTH_LONG).show();
        return false;
    }
    private static int consent(Activity a){
        int value=a.getSharedPreferences(PREFERENCES,0).getInt(KEY,0);
        return value==1||value==2?value:0;
    }
    static int mode(Activity a){return OfficialMods.enabled()?consent(a):0;}
    static void network(Game game,boolean enabled){
        if(!game.getSharedPreferences(PREFERENCES,0).edit().putBoolean(NETWORK,enabled).commit()){
            Toast.makeText(game,"未能保存联网设置",Toast.LENGTH_SHORT).show();
            return;
        }
        OfficialMods.network(enabled);
        boolean profile=enabled&&game.profileMode!=0&&game.profileMode==consent(game);
        Game.profileNetwork(profile);
        String tip=!enabled?"联网已关闭，已断开游戏连接":profile?"联网已开启，游戏账号需重新登录":
            consent(game)!=0?"联网已开启，保存退出并重开后可登录游戏":"联网已开启。游戏账号需在「系统设置 → 游戏联机」单独启用";
        Toast.makeText(game,tip,Toast.LENGTH_LONG).show();
    }
    static String label(int mode){
        return mode==2?"允许角色表":mode==1?"开启":"离线";
    }
    static String state(){
        switch(Game.profileState()){
            case 1:return "已连接，正在接收数据";
            case 2:return "已收到游戏服务器数据，请在主菜单登录";
            case 3:return "游戏登录成功，正在连接聊天";
            case 4:return "游戏已登录，聊天连接已建立";
            case 5:return "连接中断，正在重连";
            case 6:return "登录失败，请检查账号和网络";
            case 7:return "游戏已登录，聊天正在重连";
            case 8:return "等待登录，提交账号时将重新连接";
            case 9:return "未能连接游戏服务器，请检查网络后登录";
            default:return "正在连接游戏服务器";
        }
    }
    static void show(Activity a, Runnable refresh){
        int chosen=consent(a);
        boolean running=a instanceof Game;
        String status=running?(!OfficialMods.enabled()?"联网已关闭。请在「游戏操作」页末尾打开联网开关":
            ((Game)a).profileMode>0?state():"本次未开启游戏账号连接")+"。修改联机方式后请保存退出，重开游戏生效。":"确认开启时会打开联网开关，本次启动生效。";
        CheckBox sheets=new CheckBox(a);
        sheets.setText("允许向官网公开角色表和通关信息");
        sheets.setChecked(chosen==2);
        new AlertDialog.Builder(a)
            .setTitle("游戏联机 · "+label(chosen))
            .setMessage(status+"\n\n开启后会访问游戏服务器。请在游戏主菜单的 Online Profile 输入官网账号。网页登录不能代替游戏登录。登录后可同步资料和成就，使用公共聊天。\n\n"
                +"原版 1.7.6 连接未加密，账号凭据可能被截获和重用。仅在可信网络和可信模组下使用，勿与其他网站共用密码。游戏不记住密码。\n\n"
                +"允许上传后，符合官方校验的角色表可能公开。仍受游戏内上传设置控制。联机时停用本地解锁。")
            .setView(sheets)
            .setNegativeButton("取消",null)
            .setNeutralButton("停用游戏账号",(d,i)->save(a,0,refresh))
            .setPositiveButton("了解风险并开启",(d,i)->{
                if(!running||requireNetwork(a))save(a,sheets.isChecked()?2:1,refresh);
            })
            .show();
    }
    private static void save(Activity a,int value,Runnable refresh){
        boolean launch=a instanceof Start&&value>0;
        android.content.SharedPreferences.Editor e=a.getSharedPreferences(PREFERENCES,0).edit().putInt(KEY,value);
        if(launch)e.putBoolean(NETWORK,true);
        if(!e.commit()){
            Toast.makeText(a,"设置未保存，请检查可用空间",Toast.LENGTH_LONG).show();
            return;
        }
        if(launch)OfficialMods.network(true);
        if(a instanceof Game&&((Game)a).profileMode!=value)Game.profileNetwork(false);
        if(refresh!=null)refresh.run();
        Toast.makeText(a,"游戏联机 · "+label(value)+(a instanceof Game?"，保存退出后重开游戏生效":"，本次启动生效"),Toast.LENGTH_LONG).show();
    }
}
