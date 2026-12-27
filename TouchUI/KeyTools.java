package org.tome.mobilelab;

import android.app.AlertDialog;
import java.util.ArrayList;

/** Work on the panel draft. Commands use the same SDL bindings as TouchMenu. */
final class KeyTools {
    private final Deck deck;
    private final Controls ui;
    private static final String[] titles={"角色属性","升级","技能","任务日志","背包","拾取","使用","穿戴","卸下","丢弃","切换武器","自动探索","休息","等待一回合","上下楼梯","查看","地图","居中","战术显示","保存游戏","Esc","确认 / Enter"};
    private static final int[] keys={6,19,16,13,12,10,24,26,23,263,20,29,21,93,311,15,43,16458,279,16406,41,40};
    KeyTools(Deck d){deck=d;ui=d.ui;}
    private AlertDialog.Builder dialog(String name){
        return new AlertDialog.Builder(ui.game).setTitle(Deep.t(name)).setNegativeButton(Deep.t("取消"),null);
    }
    private Deck.Item command(int index){
        int k=keys[index];
        Deck.Item item=new Deck.Item(new MenuLanguage(ui.game).text(titles[index]),k&255,0,.5f,.5f);
        item.mods=k>>8;item.text=index==14;
        return item;
    }
    void add(){
        String[] rows=new String[titles.length+3];
        rows[0]=Deep.t("批量新增");rows[1]=Deep.t("技能键");rows[2]=Deep.t("自定义键盘组合");
        for(int i=0;i<titles.length;i++){
            Deck.Item item=command(i);
            rows[i+3]=item.label+"    "+Board.binding(item.code,item.mods);
        }
        dialog("新增按钮").setItems(rows,(d,i)->{
            if(i==0)batch();
            else if(i==1)ui.icons.pick((k,m)->{
                Deck.Item b=new Deck.Item(Board.binding(k,m),k,2,.5f,.5f);b.mods=m;deck.edit(null,b);
            });
            else if(i==2)deck.pickKey();
            else deck.edit(null,command(i-3));
        }).show();
    }
    void batch(){
        ArrayList<Deck.Item> choices=new ArrayList<>();
        for(int i=0;i<titles.length;i++)choices.add(command(i));
        batch(choices,new boolean[choices.size()]);
    }
    private void batch(ArrayList<Deck.Item> choices,boolean[] chosen){
        String[] rows=new String[choices.size()];
        for(int i=0;i<rows.length;i++){
            Deck.Item it=choices.get(i);rows[i]=it.label+" · "+it.binding();
        }
        dialog("批量新增").setMultiChoiceItems(rows,chosen,(d,n,v)->chosen[n]=v)
            .setNeutralButton("＋ "+Deep.t("自定义键盘组合"),(dialog,which)->{
                ui.board=new Board(ui,(code,mods,text)->{
                    if(code<0){batch(choices,chosen);return;}
                    Deck.Item item=new Deck.Item(Board.binding(code,mods),code,0,.5f,.5f);
                    item.mods=mods;item.text=text;
                    android.widget.EditText name=new android.widget.EditText(ui.game);
                    name.setSingleLine(true);name.setHint(Deep.t("按钮文字"));name.setText(item.label);
                    name.setSelectAllOnFocus(true);
                    name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
                    new AlertDialog.Builder(ui.game).setTitle(item.binding()).setView(name)
                        .setOnCancelListener(a->batch(choices,chosen))
                        .setNegativeButton(Deep.t("取消"),(a,b)->batch(choices,chosen))
                        .setPositiveButton(Deep.t("添加"),(a,b)->{
                            String label=name.getText().toString().trim();if(!label.isEmpty())item.label=label;
                            choices.add(0,item);boolean[] next=new boolean[chosen.length+1];
                            next[0]=true;System.arraycopy(chosen,0,next,1,chosen.length);batch(choices,next);
                        }).show();
                });
            })
            .setPositiveButton(Deep.t("添加"),(d,n)->{
                int count=0;for(boolean value:chosen)if(value)count++;
                if(deck.items.size()+count>4096){ui.note(Deep.t("当前面板按键已满"));return;}
                if(count==0)return;
                int side=Math.max(1,Math.min(ui.unit,(int)Math.sqrt((double)deck.w*deck.h/count)));
                int cols=Math.max(1,Math.min(count,deck.w/side)),lines=(count+cols-1)/cols;
                int step=Math.min(side,deck.h/lines),k=0;
                for(int i=0;i<chosen.length;i++)if(chosen[i]){
                    Deck.Item item=choices.get(i);
                    int unit=ui.unit*ui.style.vals[6]/100;
                    int width=Math.min(deck.w,Math.max(1,unit)),height=Math.min(deck.h,Math.max(1,unit));
                    float x=(deck.w-width)/2f+(k%cols-(cols-1)/2f)*side;
                    float y=(deck.h-height)/2f+(k/cols-(lines-1)/2f)*step;
                    item.x=deck.clamp(x/deck.spaceX(width));item.y=deck.clamp(y/deck.spaceY(height));
                    deck.items.add(item);k++;
                }
                ui.render();
            }).show();
    }
    private ArrayList<Deck.Item> targets(){
        ArrayList<Deck.Item> list=new ArrayList<>(deck.items);
        for(Strips.Strip bar:ui.strips.list)list.addAll(bar.keys);
        return list;
    }
    private String[] labels(ArrayList<Deck.Item> list){
        String[] names=new String[list.size()];
        for(int i=0;i<names.length;i++){
            Deck.Item b=list.get(i);
            names[i]=(i+1)+"   "+b.label+"    "+Board.binding(b.code,b.mods);
        }
        return names;
    }
    void source(){
        ArrayList<Deck.Item> list=targets();
        dialog("格式刷 · 选择样式来源").setItems(labels(list),(d,n)->{
            Deck.Item from=new Deck.Item(list.get(n).pack());
            dialog("格式刷").setItems(new String[]{Deep.t("连续点选目标"),Deep.t("批量应用")},(a,mode)->{
                if(mode==0){deck.brush=from;ui.render();return;}
                boolean[] chosen=new boolean[list.size()];
                dialog("批量应用").setMultiChoiceItems(labels(list),chosen,(v,i,b)->chosen[i]=b)
                    .setPositiveButton(Deep.t("应用"),(v,i)->{
                        for(int j=0;j<chosen.length;j++)if(chosen[j])Deck.applyStyle(from,list.get(j));
                        ui.strips.save();ui.render();
                    }).show();
            }).show();
        }).show();
    }
}
