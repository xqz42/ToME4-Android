package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** One control picker inside the current panel transaction. Settings opened
 * here share the editor draft. No navigation back into the gameplay menus. */
final class PanelControls {
    private final Controls ui;
    private final Deck deck;
    private final LinearLayout body;
    private final int columns,spacing;
    private LinearLayout row;
    private AlertDialog dialog;

    PanelControls(Controls owner){
        ui=owner;deck=ui.deck;
        body=ui.style.body();
        float density=ui.game.getResources().getDisplayMetrics().density;
        columns=deck.w/density>=600?4:deck.w/density>=450?3:2;
        spacing=Math.max(2,ui.unit/18);
    }
    private void group(String title){
        TextView text=new TextView(ui.game);
        text.setText(title);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP,14);
        text.setTextColor(0xffffdc98);
        text.setPadding(spacing,spacing*2,0,spacing);
        if(android.os.Build.VERSION.SDK_INT>=28)text.setAccessibilityHeading(true);
        body.addView(text);
        row=null;
    }
    private void item(String name,Runnable action){
        if(row==null||row.getChildCount()==columns){
            row=new LinearLayout(ui.game);
            row.setWeightSum(columns);
            body.addView(row,-1,-2);
        }
        TextView button=ui.button(name,ui.unit,()->{
            if(!deck.editing||!dialog.isShowing())return;
            dialog.dismiss();
            action.run();
        });
        button.setAlpha(1);
        button.setTextColor(0xffebf4f5);
        button.setBackground(ui.shape(0xff1b3039,0xff4e6973,ui.unit/7));
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP,15);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(Math.max(ui.unit,Math.round(44*ui.game.getResources().getDisplayMetrics().density)));
        button.setPadding(spacing,spacing,spacing,spacing);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMargins(spacing,spacing,spacing,spacing);
        row.addView(button,lp);
    }
    private void defaults(){
        Game game=ui.game;
        LinearLayout body=ui.style.body();
        TextView hint=new TextView(game);
        hint.setText("用于生成预设布局。已有的自定义按键保持原样，单个按键请在面板中编辑。");
        body.addView(hint);
        CheckBox left=new CheckBox(game);left.setText("默认布局左右互换");
        left.setChecked(ui.prefs.getBoolean("left",false));body.addView(left);
        int[] values={ui.prefs.getInt("size",100),ui.prefs.getInt("opacity",83)};
        ui.deck.slider(body,"默认按键大小",70,130,values[0],n->values[0]=n);
        ui.deck.slider(body,"默认不透明度",25,100,values[1],n->values[1]=n);
        ScrollView sc=new ScrollView(game);sc.addView(body);
        new AlertDialog.Builder(game).setTitle("预设按键布局").setView(sc)
            .setPositiveButton("应用",(d,n)->{
                ui.prefs.edit().putBoolean("left",left.isChecked()).putInt("size",values[0])
                    .putInt("opacity",values[1]).apply();
                ui.render();
            }).setNegativeButton("取消",null).show();
    }
    void show(){
        if(!deck.editing)return;
        group("角色信息");
        item("头像与等级",()->ui.player.panelPart(0));
        item("独立生命条",()->ui.player.panelPart(1));
        item("其他资源条",()->ui.player.panelPart(2));
        item("角色窗布局",ui.player::settings);

        group("按键与移动");
        item("快捷键列表",()->deck.keyList(0,"快捷键列表"));
        item("数字技能键",()->deck.keyList(2,"数字技能键"));
        item("横向快捷栏",ui.strips::menu);
        item("悬浮按钮",ui.options::menu);
        item("移动摇杆",ui.movement::menu);
        item("方向键",()->deck.keyList(1,"方向键"));
        item("移动方式 · "+ui.movement.modeName(),ui.movement::modes);
        item("从键盘选键新增",deck::pickKey);

        group("键盘与鼠标");
        item("键盘按键",()->ui.board=new Board(ui,null));
        item("键盘功能键",ui.options::keyboardTools);
        item("按钮文字",ui.options::captions);
        item("独立鼠标键",ui.pointer::menu);
        item("光标与触控板",ui.pointer::general);
        item("点地光圈",()->GroundRing.settings(ui));

        group("显示与隐藏");
        item(ui.prefs.getBoolean("hidden",false)?"显示快捷按键":"隐藏快捷按键",()->ui.toggle("hidden"));
        item((ui.prefs.getBoolean("pad",true)?"隐藏":"显示")+ui.movement.modeName(),()->ui.toggle("pad"));
        item(ui.prefs.getBoolean("skills",true)?"隐藏数字技能栏":"显示数字技能栏",()->ui.toggle("skills"));
        item(ui.pointer.active()?"隐藏独立鼠标键":"显示独立鼠标键",()->ui.toggle("mouse"));

        group("外观与布局");
        item("游戏技能栏",()->SkillBar.open(ui));
        item("边角界面显隐",()->SkillBar.visibility(ui));
        item("界面外观",ui.style::open);
        item("预设按键布局",this::defaults);
        group("找回与重置");
        item("找回键盘按键",ui.options::findKey);
        item("重置方向键布局",deck::resetDirections);
        item("重置快捷键和技能键",deck::resetKeys);

        ScrollView scroller=new ScrollView(ui.game);
        scroller.addView(body);
        dialog=new AlertDialog.Builder(ui.game).setTitle("全部控件 · "+deck.name(deck.slot))
            .setView(scroller).setNegativeButton("返回面板",null).show();
        int width=Math.min(deck.w*96/100,Math.round(760*ui.game.getResources().getDisplayMetrics().density));
        if(width>0&&dialog.getWindow()!=null)dialog.getWindow().setLayout(width,-2);
    }
}
