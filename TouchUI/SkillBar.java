package org.tome.mobilelab;

import android.app.AlertDialog;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.*;
import java.util.ArrayList;

/** The game's real hotkey frames. The Android number keys are a different control. */
final class SkillBar {
    static final int MIN=32, MAX=64, ROWS=4;
    private static final String SIZE="skillIconSize", COUNT="skillIconRows";
    private SkillBar(){}

    static void visibility(Controls ui){
        int[] bits={1,8,16,64,256};
        String[] labels={Deep.t("下方游戏技能栏"),Deep.t("左上角头像与等级"),
            Deep.t("生命与资源条"),Deep.t("队伍与召唤物"),Deep.t("聊天栏")};
        int mask=ui.prefs.getInt("gameHudHidden",1);
        boolean[] shown=new boolean[labels.length];
        for(int i=0;i<shown.length;i++)shown[i]=(mask&bits[i])==0;
        AlertDialog dialog=new AlertDialog.Builder(ui.game)
            .setTitle(Deep.t("游戏画面 · 勾选要显示的区域"))
            .setMultiChoiceItems(labels,shown,(d,n,value)->shown[n]=value)
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                int hidden=mask;
                for(int i=0;i<shown.length;i++)hidden=shown[i]?hidden&~bits[i]:hidden|bits[i];
                ui.prefs.edit().putInt("gameHudHidden",hidden).apply();
                ui.icons.publish();
            })
            .setNegativeButton(Deep.t("取消"),null).setNeutralButton(Deep.t("全部显示"),null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            for(int i=0;i<shown.length;i++){shown[i]=true;dialog.getListView().setItemChecked(i,true);}
        });
    }

    static void sync(Controls ui){
        ui.icons.sync();
        int size=ui.prefs.getInt(SIZE,0);
        Game.skillBar(size==0?1:(ui.prefs.getInt(COUNT,1)<<8)|size);
    }

    static void open(Controls ui){
        Game game=ui.game;
        int actual=Game.skillBar(-1);
        int[] values={ui.prefs.getInt(SIZE,actual>0?Math.max(MIN,Math.min(MAX,actual&255)):MAX),
                      ui.prefs.getInt(COUNT,actual>0?Math.max(1,Math.min(ROWS,actual>>8)):1)};
        boolean[] adjusted={false};
        LinearLayout body=ui.style.body();
        CheckBox mirror=new CheckBox(game);
        mirror.setText(Deep.t("在安卓技能键上显示技能图标"));
        mirror.setChecked(ui.prefs.getBoolean("skillImages",true));
        body.addView(mirror);
        TextView hint=new TextView(game);
        hint.setText(Deep.t("下方滑条调整原游戏技能栏。默认使用右侧技能区，底栏可在「边角界面显隐」中打开。"));
        hint.setPadding(0,ui.unit/4,0,0);
        body.addView(hint);
        SeekBar size=ui.deck.slider(body,Deep.t("图标大小"),MIN,MAX,values[0],"",n->{adjusted[0]=true;values[0]=n;});
        ui.deck.slider(body,Deep.t("技能栏行数"),1,ROWS,values[1],Deep.t(" 行"),n->{adjusted[0]=true;values[1]=n;});
        LinearLayout presets=new LinearLayout(game);
        for(int n:new int[]{48,56,64}){
            Button b=new Button(game);
            b.setText(n==48?Deep.t("原版 48"):n==56?Deep.t("中号 56"):Deep.t("大图标 64"));
            b.setOnClickListener(v->{adjusted[0]=true;size.setProgress(n-MIN);});
            presets.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        }
        body.addView(presets);
        TextView note=new TextView(game);
        note.setText((ui.prefs.contains(SIZE)?Deep.t("当前面板已自定义。"):Deep.t("当前为自动。"))+
            Deep.t("恢复自动会沿用游戏原有设置，未自定义时推荐 64。安卓数字键和其他界面大小保持不变。"));
        body.addView(note);
        ScrollView sc=new ScrollView(game);sc.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(game).setTitle(Deep.t("游戏技能栏")).setView(sc)
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                android.content.SharedPreferences.Editor edit=ui.prefs.edit().putBoolean("skillImages",mirror.isChecked());
                if(adjusted[0])edit.putInt(SIZE,values[0]).putInt(COUNT,values[1]);
                edit.apply();
                ui.render();
            })
            .setNeutralButton(Deep.t("恢复自动"),(d,n)->{
                ui.prefs.edit().remove(SIZE).remove(COUNT).remove("skillImages").apply();
                ui.render();
            })
            .setNegativeButton(Deep.t("取消"),null).show();
    }

    /** Add distinct native skill slots to the current editable panel without replacing existing keys. */
    static void batch(Controls ui,int index){
        EditText number=new EditText(ui.game);number.setInputType(InputType.TYPE_CLASS_NUMBER);
        number.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});number.setText("30");
        LinearLayout box=new LinearLayout(ui.game);box.setOrientation(LinearLayout.VERTICAL);box.addView(number);
        LinearLayout presets=new LinearLayout(ui.game);
        for(int n:new int[]{12,24,30,36,48,84}){Button b=new Button(ui.game);b.setText(""+n);b.setOnClickListener(v->number.setText(""+n));presets.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
        box.addView(presets);
        AlertDialog prompt=new AlertDialog.Builder(ui.game).setTitle(Deep.t("批量加入技能 · 1–84"))
            .setMessage(Deep.t("填写最终槽位数，只补齐缺少的槽。已设置的位置、大小和样式不变。"))
            .setView(box).setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("继续"),null).show();
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=number.getText().toString();
            int count=value.matches("[0-9]{1,2}")?Integer.parseInt(value):0;
            if(count<1||count>84){number.setError(Deep.t("请输入 1 到 84"));return;}
            prompt.dismiss();
            fill(ui,count,index);
        });
    }

    static void fill(Controls ui,int count,int index){
        Strips strips=ui.strips;
        Strips.Strip bar=strips.list.get(index);
        ArrayList<Deck.Item> additions=new ArrayList<>(),matched=new ArrayList<>();
        for(int i=0;i<count;i++){
            int code=Board.symbols[i%12],mods=SkillIcons.MODS[i/12];
            Deck.Item found=null;
            for(Deck.Item k:bar.keys)if(!k.text&&k.code==code&&k.mods==mods){found=k;break;}
            if(found!=null){matched.add(found);continue;}
            Deck.Item key=new Deck.Item(""+(i+1),code,2,0,.5f);
            key.mods=mods;
            additions.add(key);
        }
        if(strips.total()+additions.size()>4096){ui.note(Deep.t("当前面板按键已满"));return;}
        for(Deck.Item k:matched){k.group=2;k.hidden=false;if(k.alpha==0)k.alpha=83;}
        bar.keys.addAll(additions);
        bar.show=true;
        strips.save();
        ui.prefs.edit().putBoolean("skillImages",true).apply();
        ui.render();
        ui.note(Deep.t("技能已加入快捷栏，保存后生效"));
    }
}
