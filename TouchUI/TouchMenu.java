package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;

/** The launcher opens on gameplay. Keep each title with its action, never a list index. */
final class TouchMenu {
    private final Controls ui;
    private final MenuLanguage lang;
    private final Game game;
    private final float density;

    TouchMenu(Controls ui){
        this.ui=ui;game=ui.game;lang=new MenuLanguage(game);density=game.getResources().getDisplayMetrics().density;
    }
    private int dp(int n){return Math.round(density*n);}

    private static final class Row {
        final String title;
        final String detail;
        final Runnable run;
        final boolean network;
        Row(String title,Runnable run){this(title,run,false);}
        Row(String title,Runnable run,boolean network){this.title=title;this.run=run;this.network=network;detail=null;}
        Row(String title,String hint,Runnable run){this.title=title;this.run=run;detail=hint;network=false;}
    }
    private final class Page extends BaseAdapter {
        final String title;
        Page(String title){this.title=title;}
        private final ArrayList<Row> rows=new ArrayList<>();
        void section(String title){rows.add(new Row(title,null));}
        void add(String title,Runnable run){rows.add(new Row(title,run));}
        @Override public int getCount(){return rows.size();}
        @Override public Row getItem(int n){return rows.get(n);}
        @Override public long getItemId(int n){return n;}
        @Override public boolean areAllItemsEnabled(){return false;}
        @Override public boolean isEnabled(int n){return getItem(n).network||getItem(n).run!=null;}
        @Override public int getViewTypeCount(){return 4;}
        @Override public int getItemViewType(int n){return getItem(n).detail!=null?3:getItem(n).network?2:isEnabled(n)?1:0;}
        @Override public View getView(int n,View recycled,ViewGroup parent){
            if(getItem(n).detail!=null){
                LinearLayout line=(LinearLayout)recycled;
                if(line==null){
                    line=new LinearLayout(game);
                    line.setOrientation(LinearLayout.VERTICAL);
                    line.setPadding(dp(18),dp(9),dp(18),dp(10));
                    TextView name=new TextView(game),hint=new TextView(game);
                    name.setTextSize(17);name.setTextColor(0xffffe3ac);
                    name.setTypeface(Typeface.DEFAULT_BOLD);
                    hint.setTextSize(14);hint.setTextColor(0xffd3e3e6);
                    hint.setPadding(0,dp(3),0,0);
                    line.addView(name);line.addView(hint);
                }
                ((TextView)line.getChildAt(0)).setText(getItem(n).title);
                ((TextView)line.getChildAt(1)).setText(getItem(n).detail);
                return line;
            }
            if(getItem(n).network){
                Switch toggle=recycled==null?new Switch(game):(Switch)recycled;
                toggle.setOnCheckedChangeListener(null);
                toggle.setText(getItem(n).title);
                toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP,16);
                toggle.setMinHeight(dp(46));
                toggle.setPadding(dp(18),0,dp(18),0);
                toggle.setTextOn(lang.text("开"));toggle.setTextOff(lang.text("关"));toggle.setShowText(true);
                toggle.setSwitchMinWidth(dp(66));
                toggle.setChecked(OfficialMods.enabled());
                toggle.setOnCheckedChangeListener((button,on)->{
                    ProfileLink.network(game,on);
                    button.setChecked(OfficialMods.enabled());
                });
                return toggle;
            }
            TextView label=(TextView)recycled;
            if(label==null){
                boolean action=isEnabled(n);
                label=new TextView(game);
                label.setPadding(dp(18),dp(2),dp(18),dp(2));
                label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP,action?17:14);
                label.setMinHeight(dp(action?46:26));
                if(!action){
                    label.setBackgroundColor(0xff243e48);
                    label.setTextColor(0xffffdf99);
                    label.setTypeface(Typeface.DEFAULT_BOLD);
                    if(android.os.Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true);
                }
            }
            label.setText(getItem(n).title);
            return label;
        }
    }
    private Page play(){
        Page p=new Page(lang.text("游戏操作"));
        p.section(lang.text("常用指令"));
        p.add(lang.text("背包"),()->new MobileSheet(ui).show(1));
        p.add(lang.column()<0?"技能与加点":lang.column()==1?"スキルと成長":"Talents & level up",()->new MobileSheet(ui).show(2));
        p.add(lang.text("角色与任务"),()->ui.actions(lang.text("角色与任务"),"角色属性 任务日志",6,13));
        p.add(lang.text("物品与装备"),()->ui.actions(lang.text("物品与装备"),"拾取 使用 穿戴 卸下 丢弃 切换武器",10,24,26,23,256+7,20));
        p.add(lang.text("探索与战斗"),()->ui.actions(lang.text("探索与战斗"),"自动探索 休息 等待一回合 上下楼梯 查看 地图 居中 战术显示",29,21,93,0,15,43,64*256+74,256+23));
        p.add(lang.column()<0?"完整消息日志":lang.column()==1?"メッセージ履歴":"Message history",()->Game.shortcut(11,0));
        p.add(lang.text("保存游戏"),()->Game.shortcut(22,64));
        p.add(lang.text("开发者工具"),()->DeveloperTools.show(game));
        p.section(lang.text("移动与输入"));
        p.add(lang.text("碰敌普攻"),game::movementMode);
        p.add(Deep.t("移动方式")+" · "+ui.movement.modeName(),ui.movement::modes);
        p.add(Deep.t("技能与快捷栏"),()->edit(ui.strips::menu));
        p.add(Deep.t("触屏与鼠标设置")+" · "+Deep.t(ui.pointer.relative()?"鼠标":"触屏"),this::pointer);
        p.add(Deep.t("其他交互按键"),()->edit(()->new PanelControls(ui).show()));
        p.add(lang.text("英文键盘"),()->ui.board=new Board(ui,null));
        p.add(lang.text("系统输入法"),ui::input);
        p.add("Esc",()->Game.shortcut(41,0));
        p.add(lang.text("确认 / Enter"),()->Game.shortcut(40,0));
        p.section(lang.text("显示与隐藏"));
        p.add(lang.text("显示/隐藏快捷按键"),()->ui.toggle("hidden"));
        return p;
    }
    private void edit(Runnable open){
        ui.deck.begin();
        if(ui.prefs.getBoolean("hidden",false))ui.toggle("hidden");
        open.run();
    }
    private void pointer(){
        String[] rows={Deep.t(ui.pointer.relative()?"切换为触屏":"切换为鼠标"),Deep.t("点地移动"),
            Deep.t("光标与点地光圈"),Deep.t("鼠标按键"),lang.text("双指视角")};
        Runnable[] actions={ui.pointer::toggleMode,this::groundTap,ui.pointer::general,ui.pointer::menu,this::gesture};
        new AlertDialog.Builder(game).setTitle(Deep.t("触屏与鼠标设置")).setItems(rows,(d,i)->actions[i].run())
            .setNegativeButton(lang.text("关闭"),null).show();
    }
    private Page hud(){
        Page p=new Page(Deep.t("游戏内界面"));
        p.add(Deep.t("角色窗布局"),ui.player::settings);
        p.add(Deep.t("小地图窗口"),()->ui.corners.edit(0));
        p.add(Deep.t("竖排工具栏"),()->ui.corners.edit(1));
        p.add(Deep.t("游戏技能栏"),()->SkillBar.open(ui));
        for(int n:new int[]{1,0,2})p.add(ui.hud.name(n),()->ui.hud.edit(n));
        p.add(Deep.t("边角界面显隐"),()->SkillBar.visibility(ui));
        return p;
    }
    private Page layout(){
        Page p=new Page(Deep.t("布局管理"));
        p.rows.add(new Row(lang.text("自定义面板"),Deep.t("拖动移位，轻点调整，格式刷可连续应用样式"),()->edit(()->{})));
        p.rows.add(new Row(lang.text("我的面板  /  ")+ui.deck.name(ui.deck.slot),lang.text("切换、新建、复制、重命名或删除面板"),ui.deck::slots));
        p.add(Deep.t("预设按键布局"),()->edit(()->new PanelControls(ui).defaults()));
        p.add(Deep.t("界面外观"),()->edit(ui.style::open));
        p.add(Deep.t("找回与重置"),()->edit(()->new PanelControls(ui).recover()));
        p.add(Deep.t("导出操作布局"),()->ui.transfer.save(1));
        return p;
    }
    private Page system(){
        Page p=new Page(lang.text("系统设置"));
        p.add(lang.text("用户手册"),()->Guide.show(game));
        p.add(lang.text("分辨率与显示"),()->ScreenFit.open(ui));
        p.add(Deep.t("下载并安装官方游戏数据"),()->OfficialData.show(game,null,null));
        p.section(lang.text("资料片与模组"));
        p.add(lang.text("DLC 导入与管理"),()->new ContentMenu(ui).dlc());
        p.add(lang.text("模组导入与管理"),()->new ContentMenu(ui).mods());
        p.add(lang.text("在线模组 · 搜索与下载"),()->new ContentMenu(ui).online());
        p.section(lang.text("账号与联机"));
        p.rows.add(new Row(lang.text("联网开关"),null,true));
        p.add(lang.text("游戏联机 · 登录、聊天与角色表"),()->ProfileLink.show(game,null));
        p.add(lang.text("官网账号 · 登录与管理"),()->OfficialSite.open(game,"/user/login"));
        p.section(lang.text("数据与诊断"));
        p.add(lang.text("备份迁移"),ui.transfer::menu);
        p.add(lang.text("权限与存放位置"),()->Exports.permissions(game));
        p.add(lang.text("错误报告 · 查看与导出"),ui.transfer::report);
        p.add(lang.text("菜单语言"),()->lang.choose(()->{ui.render();new TouchMenu(ui).show(3);}));
        return p;
    }
    private void groundTap(){
        String[] modes={lang.text("单击移动"),lang.text("再点同一格确认（推荐）"),lang.text("禁止点地移动")};
        new AlertDialog.Builder(game).setTitle(Deep.t("点地移动"))
            .setSingleChoiceItems(modes,ui.prefs.getInt("groundTap",1),(d,n)->{
                ui.prefs.edit().putInt("groundTap",n).apply();
                ui.cancelInput();
                d.dismiss();
                ui.note(Deep.t("点地移动")+" · "+modes[n]);
            }).setNegativeButton(lang.text("取消"),null).show();
    }
    void show(){show(0);}
    private void show(int initial){
        Page[] pages={play(),hud(),layout(),system()};
        LinearLayout body=new LinearLayout(game);body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tabs=new LinearLayout(game);body.addView(tabs,-1,-2);
        ListView list=new ListView(game);body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setFooterDividersEnabled(false);
        AlertDialog dialog=new AlertDialog.Builder(game).setView(body).create();
        TextView[] buttons=new TextView[pages.length];
        int[] page={initial};
        Runnable display=()->{
            // AlertDialog measures the custom panel with AT_MOST even when the
            // outer window is fixed. Preserve the initial list viewport, too.
            if(list.getHeight()>0&&list.getLayoutParams().height==0)
                list.setLayoutParams(new LinearLayout.LayoutParams(-1,list.getHeight()));
            for(int i=0;i<buttons.length;i++){
                boolean active=i==page[0];
                TextView tab=buttons[i];
                tab.setSelected(active);
                tab.setBackgroundColor(active?0xff224c55:0xff14252d);
                tab.setTextColor(active?0xffffdf99:0xffcfdbdf);
                tab.setTypeface(Typeface.DEFAULT,active?Typeface.BOLD:Typeface.NORMAL);
            }
            list.setAdapter(pages[page[0]]);
            list.setSelection(0);
        };
        for(int i=0;i<pages.length;i++){
            int index=i;
            TextView tab=buttons[i]=ui.button(pages[i].title,ui.unit,()->{
                if(page[0]!=index){page[0]=index;display.run();}
            });
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP,14);tab.setMaxLines(2);tab.setSingleLine(false);tab.setPadding(dp(2),0,dp(2),0);tab.setAlpha(1);
            tab.setMinHeight(dp(42));
            tabs.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
        }
        TextView close=ui.button(lang.text("关闭"),ui.unit,dialog::dismiss);
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP,14);
        close.setTextColor(0xffffdf99);
        close.setBackgroundColor(0xff10212a);
        close.setAlpha(1);
        close.setPadding(dp(10),0,dp(10),0);
        close.setMinHeight(dp(42));
        tabs.addView(close,new LinearLayout.LayoutParams(-2,-1));
        list.setOnItemClickListener((parent,view,n,id)->{
            Row selected=(Row)parent.getItemAtPosition(n);
            if(selected!=null&&selected.network){((Switch)view).toggle();return;}
            if(selected==null||selected.run==null)return;
            dialog.dismiss();
            selected.run.run();
        });
        display.run();dialog.show();
        // Size from the actual game window, including on split-screen devices.
        // The short system page must not shrink the list or move the tab bar.
        View decor=game.getWindow().getDecorView();
        if(dialog.getWindow()!=null&&decor.getWidth()>0&&decor.getHeight()>0){
            dialog.getWindow().setLayout(Math.min(dp(850),decor.getWidth()*96/100),
                Math.min(dp(720),decor.getHeight()*96/100));
        }
    }
    private void gesture(){
        LinearLayout body=ui.style.body();
        TextView hint=new TextView(game);
        hint.setText(lang.text("直触地图时，两指同向移动会锁定平移。要缩放，请抬手后重新捏合或分开。阈值越大，越不容易误触。"));
        body.addView(hint);
        int[] values={ui.prefs.getInt("pinchSpeed",MapGesture.SPEED),
                      ui.prefs.getInt("pinchThreshold",MapGesture.THRESHOLD)};
        SeekBar speed=ui.deck.slider(body,lang.text("缩放灵敏度"),MapGesture.MIN_SPEED,MapGesture.MAX_SPEED,values[0],"%",n->values[0]=n);
        SeekBar threshold=ui.deck.slider(body,lang.text("触发阈值"),MapGesture.MIN_THRESHOLD,MapGesture.MAX_THRESHOLD,values[1]," dp",n->values[1]=n);
        TextView note=new TextView(game);
        note.setText(lang.text("只影响当前面板。游戏列表和全屏触控板仍用双指上下滑动滚动。"));
        body.addView(note);
        ScrollView sc=new ScrollView(game);sc.addView(body);
        AlertDialog dlg=new AlertDialog.Builder(game).setTitle(lang.text("双指视角")).setView(sc)
            .setPositiveButton(lang.text("应用"),(d,n)->ui.prefs.edit().putInt("pinchSpeed",values[0])
                .putInt("pinchThreshold",values[1]).apply())
            .setNegativeButton(lang.text("取消"),null).setNeutralButton(lang.text("恢复默认"),null).create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            speed.setProgress(MapGesture.SPEED-MapGesture.MIN_SPEED);
            threshold.setProgress(MapGesture.THRESHOLD-MapGesture.MIN_THRESHOLD);
        });
    }
}
