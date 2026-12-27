package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;

/** One control picker inside the current panel transaction. Settings opened
 * here share the editor draft. No navigation back into the gameplay menus. */
final class PanelControls {
    private final Controls ui;
    private final Deck deck;
    private final LinearLayout body;
    private final int columns,spacing;
    private LinearLayout row;
    private AlertDialog dialog;
    private String tr(String zh,String en,String es){int c=new MenuLanguage(ui.game).column();return c<0?zh:c==0?en:es;}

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
    void defaults(){
        Game game=ui.game;
        LinearLayout body=ui.style.body();
        TextView hint=new TextView(game);
        hint.setText(Deep.t("用于生成预设布局。已有的自定义按键保持原样，单个按键请在面板中编辑。"));
        body.addView(hint);
        CheckBox left=new CheckBox(game);left.setText(Deep.t("默认布局左右互换"));
        left.setChecked(ui.prefs.getBoolean("left",false));body.addView(left);
        int[] values={ui.prefs.getInt("size",100),ui.prefs.getInt("opacity",83)};
        ui.deck.slider(body,Deep.t("默认按键大小"),70,130,values[0],n->values[0]=n);
        ui.deck.slider(body,Deep.t("默认不透明度"),25,100,values[1],n->values[1]=n);
        ScrollView sc=new ScrollView(game);sc.addView(body);
        new AlertDialog.Builder(game).setTitle(Deep.t("预设按键布局")).setView(sc)
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                ui.prefs.edit().putBoolean("left",left.isChecked()).putInt("size",values[0])
                    .putInt("opacity",values[1]).apply();
                ui.render();
            }).setNegativeButton(Deep.t("取消"),null).show();
    }
    void show(){
        if(!deck.editing)return;
        group(Deep.t("其他交互按键"));
        item(Deep.t("新增按钮"),deck::addButton);
        item(Deep.t("快捷键列表"),()->deck.keyList(0,Deep.t("快捷键列表")));
        item(Deep.t("悬浮按钮"),ui.options::menu);
        item(Deep.t("键盘按键"),()->ui.board=new Board(ui,null));
        item(Deep.t("键盘功能键"),ui.options::keyboardTools);
        item(Deep.t("按钮文字"),ui.options::captions);
        group(Deep.t("移动与快捷栏"));
        item(Deep.t("移动方式")+" · "+ui.movement.modeName(),ui.movement::modes);
        item(Deep.t("技能与快捷栏"),ui.strips::menu);
        item(Deep.t("鼠标按键"),ui.pointer::menu);
        item(Deep.t("找回与重置"),this::recover);
        finish(Deep.t("全部控件"));
    }
    void recover(){
        if(!deck.editing)return;
        ArrayList<Runnable> actions=new ArrayList<>();
        ArrayList<String> labels=new ArrayList<>();
        labels.add(tr("找回摇杆","Restore joystick","Restore joystick"));actions.add(()->ui.movement.recoverCenter(false));
        labels.add(tr("找回方向键","Restore D-pad","Restore D-pad"));actions.add(()->ui.movement.recoverCenter(true));
        for(String id:new String[]{"menu","eye","touchMode","keyboard","center"}){
            String title=id.equals("center")?tr("视角居中","Center camera on player","Center camera on player"):
                id.equals("eye")?tr("按键显隐","Toggle controls","Toggle controls"):
                id.equals("menu")?tr("触控菜单","Controls menu","Controls menu"):
                id.equals("keyboard")?tr("游戏键盘","Game keyboard","Game keyboard"):
                tr("触屏与鼠标切换","Touch / mouse","Touch / mouse");
            labels.add(title+" · "+ui.options.word(id.equals("eye")?"eyeHide":id.equals("touchMode")?"touchModeDirect":id));
            actions.add(()->{ui.prefs.edit().remove("hide-"+id).putFloat(id+"X",.5f).putFloat(id+"Y",.5f).apply();ui.render();});
        }
        for(int i=1;i<=6;i++){
            final int n=i;MousePad.Key key=ui.pointer.config(n);
            labels.add(Deep.t("鼠标按键")+" · "+(n==6?Deep.t("滚轮滑块"):key.label));
            actions.add(()->{key.visible=true;ui.pointer.saveKey(n,key,ui.prefs.edit().putFloat("mx"+n,.5f).putFloat("my"+n,.5f));});
        }
        for(Strips.Strip bar:ui.strips.list){
            labels.add(Deep.t("快捷栏")+" · "+bar.name);
            actions.add(()->{bar.show=true;bar.x=bar.y=.5f;ui.strips.save();ui.render();});
        }
        labels.add(Deep.t("找回键盘按键"));actions.add(ui.options::findKey);
        labels.add(Deep.t("恢复技能预设"));actions.add(ui.strips::recoverSkills);
        ArrayList<Deck.Item> available=new ArrayList<>(deck.items);
        for(Deck.Item b:available){
            labels.add((b.hidden?tr("[已隐藏] ","[Hidden] ","[Hidden] "):"")+b.label+" · "+b.binding());
            actions.add(()->{if(b.group==1)ui.movement.choose(true);b.hidden=false;b.x=b.y=.5f;ui.render();});
        }
        String[] rows=labels.toArray(new String[0]);
        new AlertDialog.Builder(ui.game).setTitle(Deep.t("找回与重置")+" · "+deck.name(deck.slot))
            .setItems(rows,(d,n)->actions.get(n).run()).setNegativeButton(Deep.t("返回面板"),null).show();
    }
    private void finish(String title){
        ScrollView scroller=new ScrollView(ui.game);
        scroller.addView(body);
        dialog=new AlertDialog.Builder(ui.game).setTitle(title+" · "+deck.name(deck.slot))
            .setView(scroller).setNegativeButton(Deep.t("返回面板"),null).show();
        int width=Math.min(deck.w*96/100,Math.round(760*ui.game.getResources().getDisplayMetrics().density));
        if(width>0&&dialog.getWindow()!=null)dialog.getWindow().setLayout(width,-2);
    }
}
