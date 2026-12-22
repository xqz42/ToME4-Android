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
    private final Game game;
    private final float density;

    TouchMenu(Controls ui){
        this.ui=ui;game=ui.game;density=game.getResources().getDisplayMetrics().density;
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
                toggle.setTextOn("开");toggle.setTextOff("关");toggle.setShowText(true);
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
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP,action?16:13);
                label.setMinHeight(dp(action?42:25));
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
        Page p=new Page("游戏操作");
        p.section("常用指令");
        p.add("角色与任务",()->ui.actions("角色与任务","角色属性 升级 技能 任务日志",6,19,16,13));
        p.add("物品与装备",()->ui.actions("物品与装备","背包 拾取 使用 穿戴 卸下 丢弃 切换武器",12,10,24,26,23,256+7,20));
        p.add("探索与战斗",()->ui.actions("探索与战斗","自动探索 休息 等待一回合 上下楼梯 查看 地图 居中 战术显示",29,21,93,0,15,43,64*256+74,256+23));
        p.add("保存游戏",()->Game.shortcut(22,64));
        p.add("开发者工具",()->DeveloperTools.show(game));
        p.section("移动与输入");
        p.add("碰敌普攻",game::movementMode);
        boolean grid=ui.movement.grid();
        p.add(grid?"切换为摇杆":"切换为方向键",()->ui.movement.choose(!grid));
        p.add(ui.pointer.relative()?"改用直接触屏":"改用全屏触控板",ui.pointer::toggleMode);
        p.add("直触点地移动",this::groundTap);
        p.add("英文键盘",()->ui.board=new Board(ui,null));
        p.add("系统输入法",ui::input);
        p.add("Esc",()->Game.shortcut(41,0));
        p.add("确认 / Enter",()->Game.shortcut(40,0));
        p.section("显示与隐藏");
        p.add("显示/隐藏快捷按键",()->ui.toggle("hidden"));
        p.add((ui.prefs.getBoolean("pad",true)?"隐藏":"显示")+(grid?"方向键":"移动摇杆"),()->ui.toggle("pad"));
        p.add(ui.prefs.getBoolean("skills",true)?"隐藏数字技能栏":"显示数字技能栏",()->ui.toggle("skills"));
        p.add(ui.pointer.active()?"隐藏独立鼠标键":"显示独立鼠标键",()->ui.toggle("mouse"));
        p.section("网络");
        p.rows.add(new Row("联网开关",null,true));
        return p;
    }
    private Page customize(){
        Page p=new Page("界面定制");
        p.section("面板与按键");
        p.rows.add(new Row("自定义面板","调整头像与等级、按键、摇杆、光标和布局",ui.deck::begin));
        p.rows.add(new Row("我的面板  /  "+ui.deck.name(ui.deck.slot),"切换、新建、复制、重命名或删除面板",ui.deck::slots));
        p.section("屏幕与视角");
        p.rows.add(new Row("分辨率与显示","设置画面宽高和游戏界面大小",()->ScreenFit.open(ui)));
        p.rows.add(new Row("双指视角","调整缩放灵敏度和触发阈值",this::gesture));
        return p;
    }
    private Page system(){
        Page p=new Page("系统设置");
        p.add("用户手册",()->Guide.show(game));
        p.section("资料片与模组");
        p.add("DLC 导入与管理",()->new ContentMenu(ui).dlc());
        p.add("模组导入与管理",()->new ContentMenu(ui).mods());
        p.add("在线模组 · 搜索与下载",()->new ContentMenu(ui).online());
        p.section("账号与联机");
        p.add("游戏联机 · 登录、聊天与角色表",()->ProfileLink.show(game,null));
        p.add("官网账号 · 登录与管理",()->OfficialSite.open(game,"/user/login"));
        p.section("数据与诊断");
        p.add("备份迁移",ui.transfer::menu);
        p.add("权限与存放位置",()->Exports.permissions(game));
        p.add("错误报告 · 查看与导出",ui.transfer::report);
        return p;
    }
    private void groundTap(){
        String[] modes={"单击移动","再点同一格确认（推荐）","禁止点地移动"};
        new AlertDialog.Builder(game).setTitle("直触点地移动")
            .setSingleChoiceItems(modes,ui.prefs.getInt("groundTap",1),(d,n)->{
                ui.prefs.edit().putInt("groundTap",n).apply();
                ui.cancelInput();
                d.dismiss();
                ui.note("直触点地移动 · "+modes[n]);
            }).setNeutralButton("二次确认光圈",(d,n)->GroundRing.settings(ui)).setNegativeButton("取消",null).show();
    }
    void show(){
        Page[] pages={play(),customize(),system()};
        LinearLayout body=new LinearLayout(game);body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tabs=new LinearLayout(game);body.addView(tabs,-1,-2);
        ListView list=new ListView(game);body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setFooterDividersEnabled(false);
        AlertDialog dialog=new AlertDialog.Builder(game).setView(body).create();
        TextView[] buttons=new TextView[pages.length];
        int[] page={0};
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
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP,16);tab.setAlpha(1);
            tab.setMinHeight(dp(42));
            tabs.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
        }
        TextView close=ui.button("关闭",ui.unit,dialog::dismiss);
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
            dialog.getWindow().setLayout(Math.min(dp(610),decor.getWidth()*96/100),
                Math.min(dp(720),decor.getHeight()*96/100));
        }
    }
    private void gesture(){
        LinearLayout body=ui.style.body();
        TextView hint=new TextView(game);
        hint.setText("直触地图时，两指同向移动会锁定平移。要缩放，请抬手后重新捏合或分开。阈值越大，越不容易误触。");
        body.addView(hint);
        int[] values={ui.prefs.getInt("pinchSpeed",MapGesture.SPEED),
                      ui.prefs.getInt("pinchThreshold",MapGesture.THRESHOLD)};
        SeekBar speed=ui.deck.slider(body,"缩放灵敏度",MapGesture.MIN_SPEED,MapGesture.MAX_SPEED,values[0],"%",n->values[0]=n);
        SeekBar threshold=ui.deck.slider(body,"触发阈值",MapGesture.MIN_THRESHOLD,MapGesture.MAX_THRESHOLD,values[1]," dp",n->values[1]=n);
        TextView note=new TextView(game);
        note.setText("只影响当前面板。游戏列表和全屏触控板仍用双指上下滑动滚动。");
        body.addView(note);
        ScrollView sc=new ScrollView(game);sc.addView(body);
        AlertDialog dlg=new AlertDialog.Builder(game).setTitle("双指视角").setView(sc)
            .setPositiveButton("应用",(d,n)->ui.prefs.edit().putInt("pinchSpeed",values[0])
                .putInt("pinchThreshold",values[1]).apply())
            .setNegativeButton("取消",null).setNeutralButton("恢复默认",null).create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            speed.setProgress(MapGesture.SPEED-MapGesture.MIN_SPEED);
            threshold.setProgress(MapGesture.THRESHOLD-MapGesture.MIN_THRESHOLD);
        });
    }
}
