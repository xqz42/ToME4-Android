package org.tome.mobilelab;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import android.text.InputFilter;
import java.util.*;
import org.json.*;

final class Strips {
    final Controls ui;
    private final Map<String,Integer> scrollX=new HashMap<>();
    Strips(Controls c){ui=c;}
    String key(){return "strips-"+ui.deck.slot;}
    static final String[] title={"栏宽","按键高度","按键宽度","栏不透明度","背景不透明度","文字大小","按键间距","圆角","边框粗细","整体大小","栏高"};
    static final int[] low={10,55,60,12,0,50,0,0,0,50,50},high={100,185,300,100,100,180,40,50,8,200,360};
    static class Strip {
        String name="快捷栏";
        boolean show=true;
        int mode=0,rows=2,cols=5;
        int[] val={42,100,125,94,75,100,6,8,2,100,100};
        int[] colors={-1,-1,-1};
        int background=-1;
        KeyStyle handle=new KeyStyle(),add=new KeyStyle();
        boolean handleHidden=false;
        int handleSide=0;
        // The original five entries remain a valid layout. Additional entries
        // place the track within the lane and enable individual key offsets.
        int[] scroll={5,82,-1,-1,100,100,0,100};
        float x=.5f,y=.07f;
        ArrayList<Deck.Item> keys=new ArrayList<>();
        Strip(){}
        Strip(JSONArray a)throws Exception{
            Vault.require(a.length()==7||a.length()==8||a.length()==10||a.length()==11||a.length()==12||a.length()==13,Deep.t("快捷栏格式无效"));
            name=a.getString(0);if(name.equals("数字技能键"))name=Deep.t("技能键");show=a.getBoolean(1);
            if(a.length()>=12){
                JSONArray grid=a.getJSONArray(11);
                Vault.require(grid.length()==3,"Invalid strip grid");
                for(int j=0;j<3;j++){
                    double value=grid.getDouble(j);
                    Vault.require(grid.get(j) instanceof Number&&value==Math.rint(value)
                        &&value>=(j==0?0:1)&&value<=(j==0?3:12),"Invalid strip layout");
                }
                mode=grid.getInt(0);rows=grid.getInt(1);cols=grid.getInt(2);
                // Old grid and dual-column layouts are kept readable and migrated
                // to the closest scrolling direction without dropping their keys.
                if(mode==2)mode=0;else if(mode==3)mode=1;
            }
            if(a.length()==13){JSONArray grip=a.getJSONArray(12);Vault.require(grip.length()==2,Deep.t("拖动柄设置无效"));handleHidden=grip.getBoolean(0);handleSide=grip.getInt(1);Vault.require(handleSide>=0&&handleSide<=1,Deep.t("拖动柄位置无效"));}
            if(a.length()>=11){
                JSONArray values=a.getJSONArray(10);
                int[] minimum={0,0,-1,-1,30,10,0,0},maximum={20,100,0xffffff,0xffffff,200,100,100,100};
                Vault.require(values.length()==5||values.length()==scroll.length,Deep.t("滚动条属性缺失"));
                for(int j=0;j<values.length();j++){
                    double v=values.getDouble(j);
                    Vault.require(values.get(j) instanceof Number&&v==Math.rint(v)&&v>=minimum[j]&&v<=maximum[j],Deep.t("滚动条参数无效"));
                    scroll[j]=(int)v;
                }
            }
            if(a.length()>=10){handle=new KeyStyle(a.getJSONArray(8));add=new KeyStyle(a.getJSONArray(9));}
            x=(float)a.getDouble(2);y=(float)a.getDouble(3);
            Vault.require(name.length()<=64&&x>=0&&y>=0&&x<=1&&y<=1,Deep.t("快捷栏位置或名称不正确"));
            JSONArray style=a.getJSONArray(4);
            Vault.require(style.length()==9||style.length()==11,Deep.t("快捷栏尺寸格式不支持"));
            for(int j=0;j<style.length();j++){
                val[j]=a.getJSONArray(4).getInt(j);
                Vault.require(val[j]>=low[j]&&val[j]<=high[j],Deep.t("快捷栏尺寸不正确"));
            }
            for(int j=0;j<3;j++){
                colors[j]=a.getJSONArray(5).getInt(j);
                Vault.require(colors[j]>=-1&&colors[j]<=0xffffff,Deep.t("快捷栏颜色不正确"));
            }
            background=a.optInt(7,-1);Vault.require(background>=-1&&background<=0xffffff,Deep.t("背景色错误"));
            JSONArray buttons=a.getJSONArray(6);Vault.layout(buttons.toString());
            int biggest=100;
            for(int j=0;j<buttons.length();j++){
                Deck.Item k=new Deck.Item(buttons.getJSONArray(j));
                if(a.length()<11||a.getJSONArray(10).length()==5){k.x=0;k.y=.5f;}
                keys.add(k);biggest=Math.max(biggest,k.size);
            }
            // Earlier layouts fitted the tallest button automatically.
            if(style.length()==9)val[10]=val[1]*biggest/100;
        }
        JSONArray pack(){
            JSONArray style=new JSONArray(),rgb=new JSONArray(),buttons=new JSONArray();
            for(int n:val)style.put(n);for(int n:colors)rgb.put(n);
            for(Deck.Item k:keys)buttons.put(k.pack());
            JSONArray indicator=new JSONArray();for(int n:scroll)indicator.put(n);
            return new JSONArray().put(name).put(show).put((Object)x).put((Object)y).put(style).put(rgb).put(buttons).put(background).put(handle.pack()).put(add.pack()).put(indicator).put(new JSONArray().put(mode).put(rows).put(cols)).put(new JSONArray().put(handleHidden).put(handleSide));
        }
    }
    static ArrayList<Strip> parse(String data)throws Exception{
        JSONArray a=new JSONArray(data);ArrayList<Strip> list=new ArrayList<>();
        Vault.require(a.length()<=128,Deep.t("快捷栏过多"));
        int total=0;
        for(int j=0;j<a.length();j++){
            Strip b=new Strip(a.getJSONArray(j));total+=b.keys.size();
            Vault.require(total<=4096,Deep.t("快捷栏按键过多"));list.add(b);
        }
        return list;
    }
    ArrayList<Strip> list=new ArrayList<>();
    static Strip skillPreset(boolean mirror){
        Strip b=new Strip();
        b.name=Deep.t("技能键");b.mode=1;b.cols=2;
        b.val[0]=44;b.val[10]=192;b.val[1]=90;b.val[2]=90;
        b.handle.width=40;b.x=mirror?.10f:.90f;b.y=.80f;
        for(int i=0;i<30;i++){
            Deck.Item k=new Deck.Item(""+(i+1),Board.symbols[i%12],2,0,.5f);
            k.mods=SkillIcons.MODS[i/12];b.keys.add(k);
        }
        return b;
    }
    void recoverSkills(){
        load();
        for(Strip b:list)for(Deck.Item k:b.keys)if(k.group==2){
            b.show=true;for(Deck.Item part:b.keys)if(part.group==2)part.hidden=false;
            save();ui.render();return;
        }
        ensureSkills();ui.render();
    }
    void ensureSkills(){
        load();
        for(Strip b:list)for(Deck.Item k:b.keys)if(k.group==2){save();return;}
        if(list.size()<128&&total()<=4096-30){
            list.add(skillPreset(ui.prefs.getBoolean("left",false)));save();
        }else ui.note(Deep.t("当前面板容量已满"));
    }
    void load(){
        if(!ui.prefs.contains(key())&&!ui.prefs.contains(ui.deck.id())){
            list=new ArrayList<>();list.add(skillPreset(ui.prefs.getBoolean("left",false)));
        }else{
            try{list=parse(ui.prefs.getString(key(),"[]"));}
            catch(Exception ex){list.clear();ui.note(Deep.t("无法加载快捷栏，请检查备份"));}
        }
        if(!ui.prefs.getBoolean("stripVisibilityMigrated",false)){
            if(!ui.prefs.getBoolean("skills",true))for(Strip b:list){
                boolean any=false,onlySkills=true;
                for(Deck.Item k:b.keys){any=true;if(k.group!=2){onlySkills=false;break;}}
                if(any&&onlySkills)b.show=false;
            }
            ui.prefs.edit().putBoolean("stripVisibilityMigrated",true).apply();save();
        }
    }
    String snapshot(){
        JSONArray a=new JSONArray();for(Strip b:list)a.put(b.pack());
        return a.toString();
    }
    void save(){
        ui.prefs.edit().putString(key(),snapshot()).apply();
    }
    void menu(){
        load();
        String[] names=new String[list.size()+1];
        names[0]=Deep.t("＋ 新建快捷栏");
        for(int n=0;n<list.size();n++){
            Strip b=list.get(n);names[n+1]=(b.show?"":"[–] ")+b.name+" · "+modes()[b.mode]+" · "+b.keys.size();
        }
        new AlertDialog.Builder(ui.game).setTitle(Deep.t("快捷栏")+" · "+ui.deck.name(ui.deck.slot))
        .setItems(names,(d,n)->{
            if(n>0){manage(n-1);return;}
            if(list.size()>=128){ui.note(Deep.t("当前面板按键已满"));return;}
            Strip bar=new Strip();bar.name=Deep.t("快捷栏")+" "+(list.size()+1);
            bar.y=.06f+(list.size()%6)*.15f;
            list.add(bar);save();ui.render();manage(list.size()-1);
        }).setNegativeButton(Deep.t("关闭"),null).show();
    }
    private String[] modes(){return new String[]{Deep.t("左右滚动"),Deep.t("上下滚动")};}
    private void layout(int index){
        Strip b=list.get(index);
        LinearLayout body=ui.style.body();
        RadioGroup choices=new RadioGroup(ui.game);
        for(String title:modes()){
            RadioButton button=new RadioButton(ui.game);
            button.setId(View.generateViewId());button.setText(title);choices.addView(button);
        }
        choices.check(choices.getChildAt(b.mode).getId());body.addView(choices);
        LinearLayout grid=ui.style.body();body.addView(grid);
        int[] counts={b.rows,b.cols};
        ui.deck.slider(grid,Deep.t("横向滚动行数"),1,12,b.rows,v->counts[0]=v);
        ui.deck.slider(grid,Deep.t("纵向滚动列数"),1,12,b.cols,v->counts[1]=v);
        grid.setVisibility(View.VISIBLE);
        ScrollView sc=new ScrollView(ui.game);sc.addView(body);
        new AlertDialog.Builder(ui.game).setTitle(Deep.t("排列方式")).setView(sc)
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                b.mode=choices.indexOfChild(choices.findViewById(choices.getCheckedRadioButtonId()));
                b.rows=counts[0];b.cols=counts[1];save();ui.render();manage(index);
            }).setNegativeButton(Deep.t("取消"),null).show();
    }
    int total(){int n=0;for(Strip b:list)n+=b.keys.size();return n;}
    private void copy(int index){
        if(list.size()>=128||total()+list.get(index).keys.size()>4096){ui.note(Deep.t("当前面板容量已满"));return;}
        try{Strip b=new Strip(new JSONArray(list.get(index).pack().toString()));b.name=b.name+Deep.t(" 副本");b.x=Math.min(1,b.x+.035f);b.y=Math.min(1,b.y+.035f);list.add(index+1,b);save();ui.render();manage(index+1);}
        catch(Exception ex){ui.note(Deep.t("复制快捷栏失败"));}
    }
    private void move(int index,int delta){int to=index+delta;if(to<0||to>=list.size())return;Strip b=list.remove(index);list.add(to,b);save();ui.render();menu();}
    private void importPanel(int index){
        Strip b=list.get(index);ArrayList<Deck.Item> additions=new ArrayList<>();
        for(Deck.Item source:ui.deck.items){boolean exists=false;
            for(Deck.Item target:b.keys)if(target.mouse==source.mouse&&target.code==source.code&&target.mods==source.mods&&target.text==source.text){exists=true;break;}
            if(!exists){Deck.Item k=new Deck.Item(source.pack());k.x=0;k.y=.5f;k.hidden=false;additions.add(k);}
        }
        String[] labels=new String[additions.size()+5];
        for(int i=1;i<=5;i++){
            Deck.Item k=new Deck.Item(MousePad.actionName(i),12,0,0,.5f);k.mouse=i;additions.add(k);
        }
        for(int i=0;i<labels.length;i++)labels[i]=additions.get(i).label;
        boolean[] selected=new boolean[labels.length];
        new AlertDialog.Builder(ui.game).setTitle(Deep.t("批量导入按钮"))
            .setMultiChoiceItems(labels,selected,(d,i,v)->selected[i]=v)
            .setPositiveButton(Deep.t("添加"),(d,n)->{
                int count=0;for(boolean pick:selected)if(pick)count++;
                if(total()+count>4096){ui.note(Deep.t("当前面板按键已满"));return;}
                for(int i=0;i<labels.length;i++)if(selected[i])b.keys.add(additions.get(i));
                save();ui.render();manage(index);
            }).setNegativeButton(Deep.t("取消"),null).show();
    }
    void manage(int index){
        // Even a shortcut from the live strip must use the panel's draft.
        if(!ui.deck.editing)ui.deck.begin();
        if(index<0||index>=list.size())return;
        Strip b=list.get(index);
        String[] items=new String[b.keys.size()+13];items[0]=Deep.t("＋ 新增按钮");items[1]=Deep.t("整体大小、栏宽、栏高与配色");
        items[2]=b.show?Deep.t("隐藏此栏"):Deep.t("显示此栏");items[3]=Deep.t("拖动柄 · 文字、尺寸与配色");items[4]=Deep.t("添加键 · 文字、尺寸与配色");items[5]=Deep.t("删除此栏");
        items[6]=Deep.t("滚动方向与行列数")+" · "+modes()[b.mode];items[7]=Deep.t("批量加入技能");
        items[8]=Deep.t("批量导入按钮");items[9]=Deep.t("复制整栏");items[10]=Deep.t("整栏上移");items[11]=Deep.t("整栏下移");items[12]=b.handleHidden?Deep.t("显示拖动柄"):Deep.t("隐藏拖动柄");
        for(int i=0;i<b.keys.size();i++){
            Deck.Item k=b.keys.get(i);items[i+13]=(k.hidden?Deep.t("[隐藏] "):"")+(i+1)+"    "+k.label+"     "+k.binding();
        }
        int[] order={6,7,8,0,12,1,2,3,4,9,10,11,5};
        String[] labels=items.clone();
        for(int i=0;i<order.length;i++)labels[i]=items[order[i]];
        new AlertDialog.Builder(ui.game).setTitle(b.name).setItems(labels,(d,choice)->{
            int n=choice<order.length?order[choice]:choice-order.length+13;
            if(n==6){layout(index);return;}
            if(n==7){SkillBar.batch(ui,index);return;}
            if(n==8){importPanel(index);return;}
            if(n==9){copy(index);return;}
            if(n==10){move(index,-1);return;}
            if(n==11){move(index,1);return;}
            if(n==12){b.handleHidden=!b.handleHidden;save();ui.render();return;}
            if(n==0||n>=13){
                if(n==0&&total()>=4096){ui.note(Deep.t("当前面板容量已满"));return;}
                Deck.Item old=n==0?null:b.keys.get(n-13);
                ui.deck.edit(old,old==null?new Deck.Item(Deep.t("背包"),12,0,0,.5f):new Deck.Item(old.pack()),index);
            }else if(n==1)style(index);
            else if(n==2){b.show=!b.show;save();ui.render();}
            else if(n==3||n==4)accessory(index,n==3);
            else new AlertDialog.Builder(ui.game).setMessage(Deep.t("删除 ")+b.name+Deep.t(" 及其中所有按钮？")).setNegativeButton(Deep.t("取消"),null)
                .setPositiveButton(Deep.t("删除"),(a,i)->{list.remove(index);save();ui.render();menu();}).show();
        }).setNegativeButton(Deep.t("返回"),(d,i)->menu()).setPositiveButton(Deep.t("完成"),null).show();
    }
    void accessory(int index,boolean grip){
        Strip b=list.get(index);
        KeyStyle draft=(grip?b.handle:b.add).copy();
        LinearLayout body=ui.style.body();
        String fallback=ui.options.word(grip?"stripHandle":"stripAdd");
        EditText name=new EditText(ui.game);name.setSingleLine(true);name.setSelectAllOnFocus(true);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        name.setHint(Deep.t("留空隐藏文字"));name.setText(draft.label==null?fallback:draft.label);body.addView(name);
        draft.controls(ui,body,false);
        ui.deck.slider(body,Deep.t("键前留白"),0,100,Math.max(0,draft.dx),v->draft.dx=v);
        ui.deck.slider(body,Deep.t("栏内垂直位置"),0,100,(draft.dy+100)/2,v->draft.dy=v*2-100);
        RadioGroup side=new RadioGroup(ui.game);
        if(grip){RadioButton left=new RadioButton(ui.game),right=new RadioButton(ui.game);left.setId(View.generateViewId());right.setId(View.generateViewId());left.setText(Deep.t(b.mode==1?"顶部":"左侧"));right.setText(Deep.t(b.mode==1?"底部":"右侧"));side.addView(left);side.addView(right);side.check(side.getChildAt(b.handleSide).getId());body.addView(side);}
        ScrollView sc=new ScrollView(ui.game);sc.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setTitle(b.name+(grip?Deep.t(" · 拖动柄"):Deep.t(" · 添加键"))).setView(sc)
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                draft.label=name.getText().toString().trim();
                if(grip){b.handle=draft;b.handleSide=side.indexOfChild(side.findViewById(side.getCheckedRadioButtonId()));}else b.add=draft;
                save();ui.render();
            }).setNeutralButton(Deep.t("恢复默认"),(d,n)->{
                if(grip){b.handle=new KeyStyle();b.handleHidden=false;b.handleSide=0;}else b.add=new KeyStyle();
                save();ui.render();
            }).setNegativeButton(Deep.t("取消"),null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);dialog.show();
    }
    void style(int index){
        Strip b=list.get(index);
        LinearLayout body=ui.style.body();
        EditText input=new EditText(ui.game);input.setSingleLine();input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        input.setText(b.name);input.setSelectAllOnFocus(true);body.addView(input);
        int[] colors=b.colors.clone(),values=b.val.clone();
        CheckBox all=new CheckBox(ui.game);all.setText(Deep.t("统一应用到栏内所有按键"));body.addView(all);
        TextView preview=new TextView(ui.game);body.addView(preview);
        Runnable update=()->{
            int[] dims=dimensions(b,values);
            preview.setText(Deep.t("当前栏宽 ")+dims[0]+Deep.t(" px    栏高 ")+dims[1]+" px");
        };
        update.run();
        for(int k:new int[]{9,0,10,1,2})
            ui.deck.slider(body,(b.mode==1||b.mode==3)&&k==0?Deep.t("纵向长度"):(b.mode==1||b.mode==3)&&k==10?Deep.t("栏宽"):Deep.t(title[k]),low[k],high[k],values[k],v->{values[k]=v;update.run();});
        float[] position={b.x,b.y};
        ui.deck.position(body,b.x,b.y,(x,y)->{position[0]=x;position[1]=y;});
        int[] indicator=b.scroll.clone(),rail={indicator[2],indicator[3]};
        ui.deck.slider(body,Deep.t("滑条粗细"),0,20,indicator[0],v->indicator[0]=v);
        ui.deck.slider(body,Deep.t("滑块长度"),30,200,indicator[4],v->indicator[4]=v);
        ui.deck.slider(body,Deep.t("滑条不透明度"),0,100,indicator[1],v->indicator[1]=v);
        ui.deck.slider(body,Deep.t("滑轨宽度"),10,100,indicator[5],v->indicator[5]=v);
        ui.deck.slider(body,Deep.t("滑轨水平位置"),0,100,indicator[6],v->indicator[6]=v);
        ui.deck.slider(body,Deep.t("滑轨垂直位置"),0,100,indicator[7],v->indicator[7]=v);
        ui.style.colors(body,rail,2,()->{},new String[]{Deep.t("滑轨颜色"),Deep.t("滑块颜色")});
        int[] bg={b.background};
        ui.style.colors(body,bg,1,()->{},new String[]{Deep.t("栏背景色")});
        ui.style.colors(body,colors,3,()->{});
        for(int j=3;j<9;j++){
            int k=j;ui.deck.slider(body,Deep.t(title[j]),low[j],high[j],values[j],v->values[k]=v);
        }
        ScrollView scroll=new ScrollView(ui.game);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setView(scroll).setTitle(Deep.t("快捷栏外观"))
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                String name=input.getText().toString().trim();if(!name.isEmpty())b.name=name;
                if(all.isChecked())for(Deck.Item key:b.keys){
                    key.width=key.size=key.alpha=100;
                    key.radius=key.font=key.stroke=-1;
                    key.color=new int[]{-1,-1,-1};
                }
                indicator[2]=rail[0];indicator[3]=rail[1];b.scroll=indicator;
                b.x=position[0];b.y=position[1];b.val=values;b.colors=colors;b.background=bg[0];save();ui.render();
            }).setNegativeButton(Deep.t("取消"),null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);dialog.show();
    }
    void draw(){
        load();if(ui.prefs.getBoolean("hidden",false)||ui.deck.w<1||ui.deck.h<1)return;
        for(int n=0;n<list.size();n++)if(list.get(n).show){
            Strip b=list.get(n);
            draw(b,n);
        }
    }
    // Compute once for rendering and the live editor readout. Keep the grip reachable.
    int[] dimensions(Strip b,int[] p){
        int unit=Math.max(1,ui.unit*p[9]/100);
        int border=Math.round(p[8]*unit/70f);
        int height=Math.min(ui.deck.h,unit*p[10]/100+border*2+6);
        int grip=Math.min(unit,Math.max(ui.unit/3,(height-border*2-6)*2/3));
        int width=Math.min(ui.deck.w,Math.max(grip+ui.unit+2*border,Math.round(ui.deck.w*(p[0]*p[9]/10000f))));
        if(b.mode==1){
            width=Math.min(ui.deck.w,grip+unit*p[10]/100+2*border+6);
            height=Math.min(ui.deck.h,Math.max(2*unit,ui.deck.h*p[0]*p[9]/10000));
        }
        return new int[]{width,height,grip,border,unit};
    }
    private View scrollbar(Strip strip,FrameLayout scroller,int unit){
        int[] s=strip.scroll;
        View indicator=new View(ui.game){
            final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas canvas){
                boolean vertical=strip.mode==1;
                if(vertical){canvas.translate(getWidth(),0);canvas.rotate(90);}
                int viewport=vertical?getHeight():getWidth(),cross=vertical?getWidth():getHeight();
                int content=scroller.getChildCount()>0?(vertical?scroller.getChildAt(0).getHeight():scroller.getChildAt(0).getWidth()):0;
                if(viewport<=0||content<=viewport)return;
                float w=viewport*s[5]/100f,h=Math.min(cross,Math.max(1,unit*s[0]/100));
                canvas.translate((viewport-w)*s[6]/100f,(cross-h)*(vertical?100-s[7]:s[7])/100f);
                float length=Math.min(w*.95f,Math.max(h*2,w*viewport/content*s[4]/100f));
                float left=(w-length)*Math.max(0,Math.min(1,(vertical?scroller.getScrollY():scroller.getScrollX())/(float)(content-viewport)));
                paint.setColor(0xff000000|(s[2]<0?ui.style.vals[0]:s[2]));
                canvas.drawRoundRect(0,0,w,h,h*.5f,h*.5f,paint);
                paint.setColor(0xff000000|(s[3]<0?ui.style.vals[1]:s[3]));
                canvas.drawRoundRect(left,0,left+length,h,h*.5f,h*.5f,paint);
            }
        };
        indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        indicator.setAlpha(s[1]/100f);
        indicator.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
        if(s[0]==0||s[1]==0)indicator.setVisibility(View.GONE);
        return indicator;
    }
    private int revealIndex=-1;
    void reveal(int index){revealIndex=index;}
    void draw(Strip b,int index){
        int[] p=b.val,c=b.colors.clone();for(int i=0;i<3;i++)if(c[i]<0)c[i]=ui.style.vals[i];
        int[] dims=dimensions(b,p);
        int width=dims[0],height=dims[1],grip=dims[2],border=dims[3];
        int h=Math.max(1,dims[4]*p[1]/100),gap=h*p[6]/100;
        int available=Math.max(1,height-border*2-6);
        boolean vertical=b.mode==1;
        LinearLayout frame=new LinearLayout(ui.game);frame.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);frame.setGravity(Gravity.CENTER);
        int edge=(p[3]*255/100<<24)|c[1];
        frame.setBackground(ui.shape((p[4]*p[3]*255/10000<<24)|(b.background<0?ui.style.vals[0]:b.background),edge,height*p[7]/100));
        ((android.graphics.drawable.GradientDrawable)frame.getBackground()).setStroke(border,edge);
        frame.setPadding(border,border,border,border);
        KeyStyle hs=b.handle;
        grip=Math.max(1,Math.min(grip*hs.width/100,width-2*border-ui.unit/2));
        int gripHeight=Math.max(1,Math.min(Math.max(1,available/2),Math.min(available,dims[4])*hs.height/100));
        TextView handle=ui.button(hs.label==null?ui.options.word("stripHandle"):hs.label,gripHeight,()->manage(index));
        hs.paint(ui,handle,gripHeight,false);
        TouchOptions.fit(handle,grip,gripHeight,.46f);
        boolean showHandle=!b.handleHidden;
        LinearLayout.LayoutParams hl=vertical?new LinearLayout.LayoutParams(-1,gripHeight):new LinearLayout.LayoutParams(grip,Math.max(1,available));
        hl.gravity=Gravity.CENTER;
        if(vertical)hl.topMargin=3+dims[4]*Math.max(0,hs.dx)/100;
        else hl.leftMargin=3+dims[4]*Math.max(0,hs.dx)/100;
        handle.setContentDescription((ui.deck.editing?Deep.t("移动或编辑 "):Deep.t("在自定义面板中编辑 "))+b.name);
        int laneWidth=Math.max(1,width-2*border-(showHandle&&!vertical?grip+hl.leftMargin:0));
        if(showHandle&&b.handleSide==0)frame.addView(handle,hl);
        FrameLayout scroll=vertical?new ScrollView(ui.game):new HorizontalScrollView(ui.game);
        scroll.setVerticalScrollBarEnabled(false);scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout content=new LinearLayout(ui.game);content.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        if(!vertical)((HorizontalScrollView)scroll).setFillViewport(false);
        FrameLayout lane=new FrameLayout(ui.game);
        View indicator=scrollbar(b,scroll,dims[4]);lane.addView(scroll,-1,-1);lane.addView(indicator);
        if(vertical)frame.addView(lane,new LinearLayout.LayoutParams(-1,0,1));
        else frame.addView(lane,new LinearLayout.LayoutParams(0,-1,1));
        if(showHandle&&b.handleSide==1)frame.addView(handle,hl);
        int visible=0;for(Deck.Item k:b.keys)if(!k.hidden)visible++;
        String position=key()+":"+index+":"+b.name+":"+b.mode;
        int previous=scrollX.getOrDefault(position,0);
        scroll.setOnScrollChangeListener((v,x,y,px,py)->{scrollX.put(position,vertical?y:x);indicator.invalidate();});
        if(revealIndex==index){
            revealIndex=-1;
            scroll.post(()->scroll.scrollTo(vertical?0:content.getWidth(),vertical?content.getHeight():0));
        }else if(previous>0)scroll.post(()->scroll.scrollTo(vertical?0:previous,vertical?previous:0));
        ArrayList<Deck.Item> shown=new ArrayList<>();for(Deck.Item k:b.keys)if(!k.hidden)shown.add(k);
        int count=vertical?b.cols:b.rows;
        for(int base=0;base<shown.size();base+=count){
            LinearLayout track=new LinearLayout(ui.game);track.setOrientation(vertical?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
            int end=Math.min(shown.size(),base+count);
            int trackCross=0;
            for(int q=base;q<end;q++){
                Deck.Item k=shown.get(q);
            int size=Math.min(available,Math.max(1,h*k.size/100));
            int w=Math.max(1,(int)((long)dims[4]*p[2]*k.width/10000));
                int cross=vertical?Math.max(1,laneWidth/b.cols):Math.max(1,available/b.rows);
                if(vertical)w=Math.min(w,Math.max(1,cross-gap));else size=Math.min(size,Math.max(1,cross-gap));
            int digit=ui.icons.register(k);
            TextView v=ui.button(k.label,size,()->{
                if(ui.deck.editing&&ui.deck.brush!=null){Deck.applyStyle(ui.deck.brush,k);save();ui.render();}
                else if(ui.deck.editing)ui.deck.edit(k,new Deck.Item(k.pack()),index);
                else if(digit!=0&&ui.icons.empty(digit))ui.note(Deep.t("该位置未绑定技能。可在「角色与任务 → 技能」中设置快捷键。"));
                else if(k.mouse!=0)ui.pointer.clickAction(k.mouse);
                else if(!MobileSheet.shortcut(ui,k.code,k.mods,k.text))Board.send(k.code,k.mods,k.text);
            },digit);
            int[] rgb=k.color.clone();for(int j=0;j<3;j++)if(rgb[j]<0)rgb[j]=c[j];
            int radius=k.radius<0?p[7]:k.radius,stroke=k.stroke<0?p[8]:k.stroke,font=k.font<0?p[5]:k.font;
            v.setBackground(ui.shape(0xff000000|rgb[0],0xff000000|rgb[1],size*radius/100));
            ((android.graphics.drawable.GradientDrawable)v.getBackground()).setStroke(Math.round(stroke*dims[4]/700f),0xff000000|rgb[1]);
            v.setTextColor(0xff000000|rgb[2]);v.setAlpha(k.alpha*p[3]/10000f);
            TouchOptions.fit(v,w,size,.40f*font/100);
            v.setContentDescription(k.label+" · "+k.binding());
            if(k.group==2&&!ui.deck.editing)v.setOnLongClickListener(view->{SkillDetail.show(ui,k);return true;});
                FrameLayout cell=new FrameLayout(ui.game);
                cell.addView(v,new FrameLayout.LayoutParams(w,size,Gravity.CENTER));
                if(vertical){track.addView(cell,cross,Math.max(size+gap,available/Math.max(1,shown.size()/b.cols)));trackCross=Math.max(trackCross,cross);}
                else{track.addView(cell,Math.max(w+gap,laneWidth/Math.max(1,shown.size()/b.rows)),Math.max(1,available/b.rows));trackCross=Math.max(trackCross,w+gap);}
            }
            content.addView(track,vertical?-1:-2,vertical?-2:-1);
        }
        KeyStyle as=b.add;int ah=Math.max(1,Math.min(available,h*as.height/100)),aw=Math.max(1,dims[4]*as.width*2/100);
        TextView add=ui.button(as.label==null?ui.options.word("stripAdd"):as.label,ah,()->{if(!ui.deck.editing)ui.deck.begin();if(total()>=4096){ui.note(Deep.t("当前面板按键已满"));return;}ui.deck.edit(null,new Deck.Item(Deep.t("背包"),12,0,0,.5f),index);});
        add.setContentDescription(Deep.t("添加按键 · ")+b.name);if(!ui.deck.editing)ui.fixedTap(add);as.paint(ui,add,ah,false);TouchOptions.fit(add,aw,ah,.32f);
        if(ui.deck.editing){
            int cap=vertical?Math.min(ah,Math.max(1,available/4)):Math.min(aw,Math.max(1,laneWidth/3));
            int addWidth=vertical?Math.min(aw,laneWidth):cap;
            TouchOptions.fit(add,addWidth,vertical?cap:ah,.32f);
            frame.addView(add,frame.indexOfChild(lane)+1,new LinearLayout.LayoutParams(addWidth,vertical?cap:ah));
        }else content.addView(add,new LinearLayout.LayoutParams(vertical?Math.min(aw,laneWidth):aw,ah));
        scroll.addView(content,vertical?-1:-2,vertical?-2:-1);
        ui.layer.addView(frame,new FrameLayout.LayoutParams(width,height,Gravity.TOP|Gravity.LEFT));
        int dx=Math.max(0,ui.deck.w-width),dy=Math.max(0,ui.deck.h-height);
        frame.setTranslationX(b.x*dx);frame.setTranslationY(b.y*dy);
        if(ui.deck.editing){
            ui.editable(showHandle?handle:frame,frame,()->manage(index),(x,y)->{b.x=x;b.y=y;save();});
        }else if(showHandle)ui.fixedTap(handle);
    }
}
