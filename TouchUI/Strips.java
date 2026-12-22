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
        int[] val={42,100,125,94,75,100,6,20,2,100,100};
        int[] colors={-1,-1,-1};
        int background=-1;
        KeyStyle handle=new KeyStyle(),add=new KeyStyle();
        // The original five entries remain a valid layout. Additional entries
        // place the track within the lane and enable individual key offsets.
        int[] scroll={5,82,-1,-1,100,100,0,100};
        float x=.5f,y=.07f;
        ArrayList<Deck.Item> keys=new ArrayList<>();
        Strip(){}
        Strip(JSONArray a)throws Exception{
            Vault.require(a.length()==7||a.length()==8||a.length()==10||a.length()==11,"快捷栏格式无效");
            name=a.getString(0);show=a.getBoolean(1);
            if(a.length()==11){
                JSONArray values=a.getJSONArray(10);
                int[] minimum={0,0,-1,-1,30,10,0,0},maximum={20,100,0xffffff,0xffffff,200,100,100,100};
                Vault.require(values.length()==5||values.length()==scroll.length,"滚动条属性缺失");
                for(int j=0;j<values.length();j++){
                    double v=values.getDouble(j);
                    Vault.require(values.get(j) instanceof Number&&v==Math.rint(v)&&v>=minimum[j]&&v<=maximum[j],"滚动条参数无效");
                    scroll[j]=(int)v;
                }
            }
            if(a.length()>=10){handle=new KeyStyle(a.getJSONArray(8));add=new KeyStyle(a.getJSONArray(9));}
            x=(float)a.getDouble(2);y=(float)a.getDouble(3);
            Vault.require(name.length()<=64&&x>=0&&y>=0&&x<=1&&y<=1,"快捷栏位置或名称不正确");
            JSONArray style=a.getJSONArray(4);
            Vault.require(style.length()==9||style.length()==11,"快捷栏尺寸格式不支持");
            for(int j=0;j<style.length();j++){
                val[j]=a.getJSONArray(4).getInt(j);
                Vault.require(val[j]>=low[j]&&val[j]<=high[j],"快捷栏尺寸不正确");
            }
            for(int j=0;j<3;j++){
                colors[j]=a.getJSONArray(5).getInt(j);
                Vault.require(colors[j]>=-1&&colors[j]<=0xffffff,"快捷栏颜色不正确");
            }
            background=a.optInt(7,-1);Vault.require(background>=-1&&background<=0xffffff,"背景色错误");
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
            return new JSONArray().put(name).put(show).put((Object)x).put((Object)y).put(style).put(rgb).put(buttons).put(background).put(handle.pack()).put(add.pack()).put(indicator);
        }
    }
    static ArrayList<Strip> parse(String data)throws Exception{
        JSONArray a=new JSONArray(data);ArrayList<Strip> list=new ArrayList<>();
        Vault.require(a.length()<=128,"快捷栏过多");
        int total=0;
        for(int j=0;j<a.length();j++){
            Strip b=new Strip(a.getJSONArray(j));total+=b.keys.size();
            Vault.require(total<=4096,"快捷栏按键过多");list.add(b);
        }
        return list;
    }
    ArrayList<Strip> list=new ArrayList<>();
    void load(){
        try{list=parse(ui.prefs.getString(key(),"[]"));}
        catch(Exception ex){list.clear();ui.note("无法加载快捷栏，请检查备份");}
    }
    void save(){
        JSONArray a=new JSONArray();for(Strip b:list)a.put(b.pack());
        ui.prefs.edit().putString(key(),a.toString()).apply();
    }
    void menu(){
        load();
        String[] names=new String[list.size()+2];
        names[0]="＋ 新建空白栏";names[1]="＋ 添加数字技能栏  1–0";
        for(int n=0;n<list.size();n++){
            Strip b=list.get(n);names[n+2]=(b.show?"":"[隐藏] ")+b.name+"   ·   "+b.keys.size()+" 键";
        }
        new AlertDialog.Builder(ui.game).setTitle("横向快捷栏 · "+ui.deck.name(ui.deck.slot))
        .setItems(names,(d,n)->{
            if(n<2){
                if(list.size()>=128||total()+(n==1?10:0)>4096){ui.note("当前面板容量已满");return;}
                Strip bar=new Strip();bar.name=(n==0?"快捷栏 ":"技能栏 ")+(list.size()+1);
                bar.y=.06f+(list.size()%6)*.15f;
                if(n==1)for(int i=0;i<10;i++)bar.keys.add(new Deck.Item(""+((i+1)%10),30+i,0,0,.5f));
                list.add(bar);save();ui.render();manage(list.size()-1);
            }else manage(n-2);
        }).setNegativeButton("关闭",null).show();
    }
    int total(){int n=0;for(Strip b:list)n+=b.keys.size();return n;}
    void manage(int index){
        // Even a shortcut from the live strip must use the panel's draft.
        if(!ui.deck.editing)ui.deck.begin();
        if(index<0||index>=list.size())return;
        Strip b=list.get(index);
        String[] items=new String[b.keys.size()+6];items[0]="＋ 新增按钮";items[1]="整体大小、栏宽、栏高与配色";
        items[2]=b.show?"隐藏此栏":"显示此栏";items[3]="拖动柄 · 文字、尺寸与配色";items[4]="添加键 · 文字、尺寸与配色";items[5]="删除此栏";
        for(int i=0;i<b.keys.size();i++){
            Deck.Item k=b.keys.get(i);items[i+6]=(k.hidden?"[隐藏] ":"")+(i+1)+"    "+k.label+"     "+Board.binding(k.code,k.mods);
        }
        new AlertDialog.Builder(ui.game).setTitle(b.name+" · 拖动左端移位").setItems(items,(d,n)->{
            if(n==0||n>=6){
                if(n==0&&total()>=4096){ui.note("当前面板容量已满");return;}
                Deck.Item old=n==0?null:b.keys.get(n-6);
                ui.deck.edit(old,old==null?new Deck.Item("背包",12,0,0,.5f):new Deck.Item(old.pack()),index);
            }else if(n==1)style(index);
            else if(n==2){b.show=!b.show;save();ui.render();}
            else if(n==3||n==4)accessory(index,n==3);
            else new AlertDialog.Builder(ui.game).setMessage("删除 "+b.name+" 及其中所有按钮？").setNegativeButton("取消",null)
                .setPositiveButton("删除",(a,i)->{list.remove(index);save();ui.render();menu();}).show();
        }).setNegativeButton("返回",(d,i)->menu()).setPositiveButton("完成",null).show();
    }
    void accessory(int index,boolean grip){
        Strip b=list.get(index);
        KeyStyle draft=(grip?b.handle:b.add).copy();
        LinearLayout body=ui.style.body();
        String fallback=ui.options.word(grip?"stripHandle":"stripAdd");
        EditText name=new EditText(ui.game);name.setSingleLine(true);name.setSelectAllOnFocus(true);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        name.setHint("留空隐藏文字");name.setText(draft.label==null?fallback:draft.label);body.addView(name);
        draft.controls(ui,body,false);
        ui.deck.slider(body,"键前留白",0,100,Math.max(0,draft.dx),v->draft.dx=v);
        ui.deck.slider(body,"栏内垂直位置",0,100,(draft.dy+100)/2,v->draft.dy=v*2-100);
        ScrollView sc=new ScrollView(ui.game);sc.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setTitle(b.name+(grip?" · 拖动柄":" · 添加键")).setView(sc)
            .setPositiveButton("应用",(d,n)->{
                draft.label=name.getText().toString().trim();
                if(grip)b.handle=draft;else b.add=draft;
                save();ui.render();
            }).setNeutralButton("恢复默认",(d,n)->{
                if(grip)b.handle=new KeyStyle();else b.add=new KeyStyle();
                save();ui.render();
            }).setNegativeButton("取消",null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);dialog.show();
    }
    void style(int index){
        Strip b=list.get(index);
        LinearLayout body=ui.style.body();
        EditText input=new EditText(ui.game);input.setSingleLine();input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        input.setText(b.name);input.setSelectAllOnFocus(true);body.addView(input);
        int[] colors=b.colors.clone(),values=b.val.clone();
        TextView preview=new TextView(ui.game);body.addView(preview);
        Runnable update=()->{
            int[] dims=dimensions(values);
            preview.setText("当前栏宽 "+dims[0]+" px    栏高 "+dims[1]+" px");
        };
        update.run();
        for(int k:new int[]{9,0,10,1,2})
            ui.deck.slider(body,title[k],low[k],high[k],values[k],v->{values[k]=v;update.run();});
        float[] position={b.x,b.y};
        ui.deck.position(body,b.x,b.y,(x,y)->{position[0]=x;position[1]=y;});
        int[] indicator=b.scroll.clone(),rail={indicator[2],indicator[3]};
        ui.deck.slider(body,"滑条粗细",0,20,indicator[0],v->indicator[0]=v);
        ui.deck.slider(body,"滑块长度",30,200,indicator[4],v->indicator[4]=v);
        ui.deck.slider(body,"滑条不透明度",0,100,indicator[1],v->indicator[1]=v);
        ui.deck.slider(body,"滑轨宽度",10,100,indicator[5],v->indicator[5]=v);
        ui.deck.slider(body,"滑轨水平位置",0,100,indicator[6],v->indicator[6]=v);
        ui.deck.slider(body,"滑轨垂直位置",0,100,indicator[7],v->indicator[7]=v);
        ui.style.colors(body,rail,2,()->{},new String[]{"滑轨颜色","滑块颜色"});
        int[] bg={b.background};
        ui.style.colors(body,bg,1,()->{},new String[]{"栏背景色"});
        ui.style.colors(body,colors,3,()->{});
        for(int j=3;j<9;j++){
            int k=j;ui.deck.slider(body,title[j],low[j],high[j],values[j],v->values[k]=v);
        }
        ScrollView scroll=new ScrollView(ui.game);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setView(scroll).setTitle("快捷栏外观")
            .setPositiveButton("应用",(d,n)->{
                String name=input.getText().toString().trim();if(!name.isEmpty())b.name=name;
                indicator[2]=rail[0];indicator[3]=rail[1];b.scroll=indicator;
                b.x=position[0];b.y=position[1];b.val=values;b.colors=colors;b.background=bg[0];save();ui.render();
            }).setNegativeButton("取消",null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);dialog.show();
    }
    void draw(){
        load();if(ui.prefs.getBoolean("hidden",false)||ui.deck.w<1||ui.deck.h<1)return;
        for(int n=0;n<list.size();n++)if(list.get(n).show)draw(list.get(n),n);
    }
    // Compute once for rendering and the live editor readout. Keep the grip reachable.
    int[] dimensions(int[] p){
        int unit=Math.max(1,ui.unit*p[9]/100);
        int border=Math.round(p[8]*unit/70f);
        int height=Math.min(ui.deck.h,unit*p[10]/100+border*2+6);
        int grip=Math.min(unit,Math.max(ui.unit/3,(height-border*2-6)*2/3));
        int width=Math.min(ui.deck.w,Math.max(grip+ui.unit+2*border,Math.round(ui.deck.w*(p[0]*p[9]/10000f))));
        return new int[]{width,height,grip,border,unit};
    }
    private View scrollbar(Strip strip,HorizontalScrollView scroller,int unit){
        int[] s=strip.scroll;
        View indicator=new View(ui.game){
            final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas canvas){
                int viewport=getWidth();
                int content=scroller.getChildCount()>0?scroller.getChildAt(0).getWidth():0;
                if(viewport<=0||content<=viewport)return;
                float w=viewport*s[5]/100f,h=Math.min(getHeight(),Math.max(1,unit*s[0]/100));
                canvas.translate((viewport-w)*s[6]/100f,(getHeight()-h)*s[7]/100f);
                float length=Math.min(w*.95f,Math.max(h*2,w*viewport/content*s[4]/100f));
                float left=(w-length)*Math.max(0,Math.min(1,scroller.getScrollX()/(float)(content-viewport)));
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
    void draw(Strip b,int index){
        int[] p=b.val,c=b.colors.clone();for(int i=0;i<3;i++)if(c[i]<0)c[i]=ui.style.vals[i];
        int[] dims=dimensions(p);
        int width=dims[0],height=dims[1],grip=dims[2],border=dims[3];
        int h=Math.max(1,dims[4]*p[1]/100),gap=h*p[6]/100;
        int available=Math.max(1,height-border*2-6);


        LinearLayout frame=new LinearLayout(ui.game);frame.setGravity(Gravity.CENTER_VERTICAL);
        int edge=(p[3]*255/100<<24)|c[1];
        frame.setBackground(ui.shape((p[4]*p[3]*255/10000<<24)|(b.background<0?ui.style.vals[0]:b.background),edge,height*p[7]/100));
        ((android.graphics.drawable.GradientDrawable)frame.getBackground()).setStroke(border,edge);
        frame.setPadding(border,border,border,border);
        KeyStyle hs=b.handle;
        grip=Math.max(1,Math.min(grip*hs.width/100,width-2*border-ui.unit/2));
        int gripHeight=Math.max(1,Math.min(available,Math.min(available,dims[4])*hs.height/100));
        TextView handle=ui.button(hs.label==null?ui.options.word("stripHandle"):hs.label,gripHeight,()->manage(index));
        hs.paint(ui,handle,gripHeight,false);
        TouchOptions.fit(handle,grip,gripHeight,.46f);
        LinearLayout.LayoutParams hl=new LinearLayout.LayoutParams(grip,gripHeight);
        hl.gravity=Gravity.TOP;
        hl.leftMargin=Math.min(Math.max(0,width-2*border-grip-ui.unit/2),dims[4]*Math.max(0,hs.dx)/100);
        hl.topMargin=3+(available-gripHeight)*(100+hs.dy)/200;
        handle.setContentDescription((ui.deck.editing?"移动或编辑 ":"在自定义面板中编辑 ")+b.name);
        frame.addView(handle,hl);
        HorizontalScrollView scroll=new HorizontalScrollView(ui.game);
        scroll.setHorizontalScrollBarEnabled(false);scroll.setFillViewport(true);
        FrameLayout lane=new FrameLayout(ui.game);
        View indicator=scrollbar(b,scroll,dims[4]);
        lane.addView(scroll,-1,-1);lane.addView(indicator);
        LinearLayout row=new LinearLayout(ui.game);row.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(row,-2,-1);frame.addView(lane,new LinearLayout.LayoutParams(0,-1,1));
        String position=key()+":"+index+":"+b.name;
        int previous=scrollX.getOrDefault(position,0);
        scroll.setOnScrollChangeListener((v,x,y,px,py)->{scrollX.put(position,x);indicator.invalidate();});
        if(previous>0)scroll.post(()->scroll.scrollTo(previous,0));
        boolean empty=true;
        for(Deck.Item k:b.keys)if(!k.hidden){empty=false;break;}
        if(empty){
            KeyStyle as=b.add;
            int ah=Math.max(1,Math.min(available,h*as.height/100)),aw=Math.max(1,dims[4]*as.width*2/100);
            TextView add=ui.button(as.label==null?ui.options.word("stripAdd"):as.label,ah,
                    ()->{if(ui.deck.editing)accessory(index,false);else manage(index);});
            add.setContentDescription("添加按键 · "+b.name);
            if(!ui.deck.editing)ui.fixedTap(add);
            LinearLayout.LayoutParams al=new LinearLayout.LayoutParams(aw,ah);
            al.gravity=Gravity.TOP;al.leftMargin=dims[4]*Math.max(0,as.dx)/100;
            al.topMargin=3+(available-ah)*(100+as.dy)/200;
            as.paint(ui,add,ah,false);row.addView(add,al);
            TouchOptions.fit(add,aw,ah,.32f);
        }
        for(Deck.Item k:b.keys){
            if(k.hidden)continue;
            int size=Math.min(available,Math.max(1,h*k.size/100));
            int w=Math.max(1,(int)((long)dims[4]*p[2]*k.width/10000));
            TextView v=ui.button(k.label,size,()->{
                if(ui.deck.editing)ui.deck.edit(k,new Deck.Item(k.pack()),index);
                else Board.send(k.code,k.mods,k.text);
            });
            int[] rgb=k.color.clone();for(int j=0;j<3;j++)if(rgb[j]<0)rgb[j]=c[j];
            v.setBackground(ui.shape(0xff000000|rgb[0],0xff000000|rgb[1],size*p[7]/100));
            ((android.graphics.drawable.GradientDrawable)v.getBackground()).setStroke(border,0xff000000|rgb[1]);
            v.setTextColor(0xff000000|rgb[2]);v.setAlpha(k.alpha/100f);
            TouchOptions.fit(v,w,size,.40f*p[5]/100);
            v.setContentDescription(k.label+" · "+Board.binding(k.code,k.mods));
            LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(w,size);
            l.gravity=Gravity.TOP;l.leftMargin=Math.round(dims[4]*k.x);l.rightMargin=gap;
            l.topMargin=3+Math.round((available-size)*k.y);row.addView(v,l);
        }
        ui.layer.addView(frame,new FrameLayout.LayoutParams(width,height,Gravity.TOP|Gravity.LEFT));
        int dx=Math.max(0,ui.deck.w-width),dy=Math.max(0,ui.deck.h-height);
        frame.setTranslationX(b.x*dx);frame.setTranslationY(b.y*dy);
        if(ui.deck.editing){
            ui.editable(handle,frame,()->manage(index),(x,y)->{b.x=x;b.y=y;save();});
        }else ui.fixedTap(handle);
    }
}
