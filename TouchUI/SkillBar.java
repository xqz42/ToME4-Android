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
        String[] labels={"下方游戏技能栏","右下角工具栏","右上角小地图","左上角头像与等级",
            "生命与资源条","增益与减益图标","队伍与召唤物","战斗日志","聊天栏"};
        int mask=ui.prefs.getInt("gameHudHidden",1);
        boolean[] shown=new boolean[labels.length];
        for(int i=0;i<shown.length;i++)shown[i]=(mask&(1<<i))==0;
        AlertDialog dialog=new AlertDialog.Builder(ui.game)
            .setTitle("游戏画面 · 勾选要显示的区域")
            .setMultiChoiceItems(labels,shown,(d,n,value)->shown[n]=value)
            .setPositiveButton("应用",(d,n)->{
                int hidden=0;
                for(int i=0;i<shown.length;i++)if(!shown[i])hidden|=1<<i;
                ui.prefs.edit().putInt("gameHudHidden",hidden).apply();
                ui.icons.publish();
            })
            .setNegativeButton("取消",null).setNeutralButton("全部显示",null).create();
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
        mirror.setText("在安卓数字技能键上显示技能图标");
        mirror.setChecked(ui.prefs.getBoolean("skillImages",true));
        body.addView(mirror);
        TextView androidKeys=new TextView(game);
        androidKeys.setText(ui.prefs.getBoolean("skills",true)?
            "默认在屏幕上方。点图标使用技能，灰色数字表示空位。可在「自定义面板」中逐个移动或放大。":
            "数字技能栏已隐藏。打开「游戏操作 → 显示数字技能栏」即可找回。");
        body.addView(androidKeys);
        Button add=new Button(game);add.setText("＋ 新增技能键 · 选择游戏键位");body.addView(add);
        Button batch=new Button(game);batch.setText("批量添加游戏技能槽");body.addView(batch);
        TextView hint=new TextView(game);
        hint.setText("下方滑条调整原游戏技能栏。默认使用顶部按键，底栏可在「边角界面显隐」中打开。");
        hint.setPadding(0,ui.unit/4,0,0);
        body.addView(hint);
        SeekBar size=ui.deck.slider(body,"图标大小",MIN,MAX,values[0],"",n->{adjusted[0]=true;values[0]=n;});
        ui.deck.slider(body,"技能栏行数",1,ROWS,values[1]," 行",n->{adjusted[0]=true;values[1]=n;});
        LinearLayout presets=new LinearLayout(game);
        for(int n:new int[]{48,56,64}){
            Button b=new Button(game);
            b.setText(n==48?"原版 48":n==56?"中号 56":"大图标 64");
            b.setOnClickListener(v->{adjusted[0]=true;size.setProgress(n-MIN);});
            presets.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        }
        body.addView(presets);
        TextView note=new TextView(game);
        note.setText((ui.prefs.contains(SIZE)?"当前面板已自定义。":"当前为自动。")+
            "恢复自动会沿用游戏原有设置，未自定义时推荐 64。安卓数字键和其他界面大小保持不变。");
        body.addView(note);
        ScrollView sc=new ScrollView(game);sc.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(game).setTitle("游戏技能栏").setView(sc)
            .setPositiveButton("应用",(d,n)->{
                android.content.SharedPreferences.Editor edit=ui.prefs.edit().putBoolean("skillImages",mirror.isChecked());
                if(adjusted[0])edit.putInt(SIZE,values[0]).putInt(COUNT,values[1]);
                edit.apply();
                ui.render();
            })
            .setNeutralButton("恢复自动",(d,n)->{
                ui.prefs.edit().remove(SIZE).remove(COUNT).remove("skillImages").apply();
                ui.render();
            })
            .setNegativeButton("取消",null).show();
        add.setOnClickListener(v->ui.icons.pick((code,mods)->{
            if(ui.deck.items.size()>=4096){ui.note("当前面板按键已满");return;}
            dialog.dismiss();
            ui.deck.begin();
            ui.prefs.edit().putBoolean("skills",true).putBoolean("skillImages",true).apply();
            Deck.Item key=new Deck.Item(Board.binding(code,mods),code,2,.5f,.32f);
            key.mods=mods;
            ui.deck.edit(null,key);
        }));
        batch.setOnClickListener(v->{dialog.dismiss();batch(ui);});
    }

    /** Add distinct native skill slots to the current editable panel without replacing existing keys. */
    private static void batch(Controls ui){
        EditText number=new EditText(ui.game);number.setInputType(InputType.TYPE_CLASS_NUMBER);
        number.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});number.setText("12");
        LinearLayout box=new LinearLayout(ui.game);box.setOrientation(LinearLayout.VERTICAL);box.addView(number);
        LinearLayout presets=new LinearLayout(ui.game);
        for(int n:new int[]{12,18,24,36,48,84}){Button b=new Button(ui.game);b.setText(""+n);b.setOnClickListener(v->number.setText(""+n));presets.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
        box.addView(presets);
        AlertDialog prompt=new AlertDialog.Builder(ui.game).setTitle("补齐游戏技能槽 · 1–84")
            .setMessage("填写最终槽位数，只补齐缺少的槽。已设置的位置、大小和样式不变。")
            .setView(box).setNegativeButton("取消",null).setPositiveButton("继续",null).show();
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=number.getText().toString();
            int count=value.matches("[0-9]{1,2}")?Integer.parseInt(value):0;
            if(count<1||count>84){number.setError("请输入 1 到 84");return;}
            prompt.dismiss();
            addSlots(ui,count);
        });
    }

    private static void addSlots(Controls ui,int requested){
        if(ui.prefs.getBoolean("hidden",false)){
            ui.note("请先显示快捷按键，再补齐技能槽");return;
        }
        ui.deck.measure();
        if(!ui.deck.editing)ui.deck.load();
        int u=Math.max(1,ui.unit*ui.style.vals[6]/100);
        ArrayList<Integer> missing=new ArrayList<>();
        ArrayList<Deck.Item> reveal=new ArrayList<>();
        for(int digit=1;digit<=requested;digit++){
            int bank=(digit-1)/12,key=(digit-1)%12;
            Deck.Item found=null;
            for(Deck.Item old:ui.deck.items)if(old.group==2&&!old.text&&old.code==Board.symbols[key]
                    &&old.mods==SkillIcons.MODS[bank]){
                found=old;if(!old.hidden&&old.alpha>0)break;
            }
            if(found==null)missing.add(digit);
            else if(found.hidden||found.alpha==0)reveal.add(found);
        }
        if(missing.isEmpty()&&reveal.isEmpty()&&ui.prefs.getBoolean("skills",true)
                &&ui.prefs.getBoolean("skillImages",true)){ui.note("前 "+requested+" 个槽位已在面板中");return;}
        if(ui.deck.items.size()+missing.size()>4096){ui.note("当前面板按键已满");return;}
        ArrayList<SkillPlacement.Rect> blocked=new ArrayList<>();
        // begin() rebuilds the view hierarchy. Read actual positions before it does.
        for(int i=0;i<ui.layer.getChildCount();i++){
            android.view.View v=ui.layer.getChildAt(i);
            if(v==ui.canvas||v==ui.pointer.cursor||v.getVisibility()!=android.view.View.VISIBLE
                    ||v.getWidth()==0||v.getHeight()==0)continue;
            blocked.add(new SkillPlacement.Rect(Math.round(v.getX())-ui.layer.getPaddingLeft(),
                Math.round(v.getY())-ui.layer.getPaddingTop(),v.getWidth(),v.getHeight()));
        }
        for(Deck.Item old:ui.deck.items)if(old.group==2&&(!old.hidden||reveal.contains(old))){
            int w=Math.max(1,u*old.width/100),h=Math.max(1,u*old.size/100);
            blocked.add(new SkillPlacement.Rect(Math.round(old.x*Math.max(0,ui.deck.w-w)),
                Math.round(old.y*Math.max(0,ui.deck.h-h)),w,h));
        }
        SkillPlacement.Result layout=SkillPlacement.place(ui.deck.w,ui.deck.h,missing.size(),u,blocked);
        if(layout.slots.size()!=missing.size()){
            ui.note("空位不足，未修改面板。请减少槽位数或移动已有控件后重试。");return;
        }
        ui.deck.begin();
        // The draft reloads its own Item instances. Locate hidden slots by binding.
        for(Deck.Item b:reveal)for(Deck.Item item:ui.deck.items){
            if(item.group!=2||item.text||item.code!=b.code||item.mods!=b.mods)continue;
            item.hidden=false;if(item.alpha==0)item.alpha=83;break;
        }
        for(int ix=0;ix<missing.size();ix++){
            SkillPlacement.Rect r=layout.slots.get(ix).rect;
            int digit=missing.get(ix),bank=(digit-1)/12,key=(digit-1)%12;
            float x=r.x/(float)Math.max(1,ui.deck.w-r.w),y=r.y/(float)Math.max(1,ui.deck.h-r.h);
            Deck.Item item=new Deck.Item(""+digit,Board.symbols[key],2,x,y);
            item.mods=SkillIcons.MODS[bank];item.size=item.width=layout.size;
            item.alpha=Math.max(1,ui.prefs.getInt("opacity",83));
            ui.deck.items.add(item);
        }
        ui.prefs.edit().putBoolean("skills",true).putBoolean("skillImages",true).apply();
        ui.render();
        ui.note("已补齐至 "+requested+" 槽，新增 "+missing.size()+" 个。检查后保存，取消编辑可撤销。");
    }
}
