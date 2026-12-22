package org.tome.mobilelab;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.RectF;
import android.text.InputFilter;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;

/** Overlay captions are independent of the command and its accessibility name. */
final class TouchOptions {
    private static final String[] IDS={"touchMode","center","eye","menu","keyboard"};
    private static final String[] NAMES={"触屏／触控板切换","视角居中","显示／隐藏快捷按键","触控菜单","英文键盘入口"};
    private static final String[][] WORDS={
        {"touchModeDirect","直触","直接触屏时"},{"touchModePad","触控板","触控板开启时"},
        {"center","居中","视角居中"},{"eyeHide","隐藏","隐藏快捷按键"},{"eyeShow","显示","显示快捷按键"},
        {"menu","☰","触控菜单"},{"keyboard","ABC","英文键盘入口"},
        {"stripHandle","≡","快捷栏拖动柄"},{"stripAdd","＋ 添加按键","空白快捷栏添加键"}
    };
    private final Controls ui;
    TouchOptions(Controls ui){this.ui=ui;}
    static boolean captionId(String id){
        for(String[] word:WORDS)if(word[0].equals(id))return true;
        if(id.matches("kb(Command|Type|BindKey|BindChar|ABC|Fn|Top|Bottom|Opacity|Close)"))return true;
        if(id.startsWith("fnKey"))id="key"+id.substring(5);
        if(!id.matches("key[1-9][0-9]{0,2}(Shift)?"))return false;
        int code=Integer.parseInt(id.substring(3).replace("Shift",""));
        return code<Board.names.length&&Board.names[code]!=null;
    }
    static boolean validText(String text){
        return text.length()<=32&&!text.trim().isEmpty()&&text.codePoints().noneMatch(Character::isISOControl);
    }
    String text(String id,String fallback){
        return ui.prefs.getBoolean("blank-"+id,false)?"":ui.prefs.getString("caption-"+id,fallback);
    }
    String word(String id){
        for(String[] row:WORDS)if(row[0].equals(id))return text(id,row[1]);
        throw new IllegalArgumentException(id);
    }
    static void fit(TextView v,int width,int height,float fraction){
        int area=Math.max(1,(int)(width*.9f));
        CharSequence text=v.getText();
        v.setIncludeFontPadding(false);v.setHorizontallyScrolling(false);
        v.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        v.setEllipsize(TextUtils.TruncateAt.END);
        float size=Math.max(1,height*fraction);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
        float length=v.getPaint().measureText(text,0,text.length());
        if(length<=area){v.setMaxLines(1);return;}
        float single=size*area/length;
        if(single>=height*.21f){
            v.setMaxLines(1);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,single);return;
        }
        // Wrap long custom captions, including unspaced Chinese and keyboard
        // shortcuts. Only non-default long strings need a layout measurement.
        v.setMaxLines(5);
        int floor=Math.max(1,Math.round(height*.10f));
        int lo=floor,hi=Math.max(floor,Math.round(Math.min(size,height*.37f)));
        while(lo<hi){
            int trial=(lo+hi+1)/2;
            v.setTextSize(TypedValue.COMPLEX_UNIT_PX,trial);
            StaticLayout layout=StaticLayout.Builder.obtain(text,0,text.length(),v.getPaint(),area)
                .setIncludePad(false).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).build();
            if(layout.getLineCount()<=5&&layout.getHeight()<=height*.9f)lo=trial;
            else hi=trial-1;
        }
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,lo);
    }
    private EditText field(LinearLayout parent,String title,String id,String fallback){
        TextView name=new TextView(ui.game);name.setText(title);parent.addView(name);
        EditText text=new EditText(ui.game);text.setSingleLine(true);text.setSelectAllOnFocus(true);
        text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        text.setHint(fallback);text.setText(ui.prefs.getString("caption-"+id,""));parent.addView(text);
        return text;
    }
    private CheckBox blank(LinearLayout body,String id){
        CheckBox b=new CheckBox(ui.game);b.setText("不显示文字");
        b.setChecked(ui.prefs.getBoolean("blank-"+id,false));body.addView(b);return b;
    }
    private void put(SharedPreferences.Editor editor,String id,EditText field){
        String v=field.getText().toString().trim();
        if(v.isEmpty())editor.remove("caption-"+id);
        else if(validText(v))editor.putString("caption-"+id,v);
    }
    void findKey(){
        java.util.TreeSet<String> keys=new java.util.TreeSet<>();
        for(String k:ui.prefs.getAll().keySet()){
            int p=k.indexOf('-');
            if(p<0||!(k.startsWith("keyStyle-")||k.startsWith("caption-")||k.startsWith("blank-")))continue;
            String id=k.substring(p+1);
            if(id.startsWith("kb")||id.startsWith("key")||id.startsWith("fnKey")){
                if(!"keyboard".equals(id))keys.add(id);
            }
        }
        if(keys.isEmpty()){ui.note("还没有单独调整过键盘按键");return;}
        keyList("已调整的键盘按键",keys.toArray(new String[0]));
    }
    void keyboardTools(){
        keyList("键盘功能键",new String[]{"kbCommand","kbType","kbBindKey","kbBindChar","kbABC","kbFn",
            "kbTop","kbBottom","kbOpacity","kbClose","key225","fnKey225","key57"});
    }
    private void keyList(String title,String[] ids){
        String[] base=new String[ids.length],entries=new String[ids.length];
        for(int j=0;j<ids.length;j++){
            String id=ids[j];
            base[j]=id;
            if(id.matches("(key|fnKey)[0-9]{1,3}(Shift)?")){
                int code=Integer.parseInt(id.replaceAll("[^0-9]",""));
                if(code<Board.names.length&&Board.names[code]!=null){
                    String ch=Board.character(code,id.endsWith("Shift"),false);
                    base[j]=(id.startsWith("fnKey")?"Fn · ":"")+(ch.isEmpty()||code==44||code==86?Board.names[code]:ch);
                }
            }else{
                String[] heads={"Command","Type","BindKey","BindChar","ABC","Fn","Top","Bottom","Opacity","Close"};
                String[] labels={"指令","打字","绑定按键","绑定字符","ABC","Fn / Num","移到顶部","移到底部","透明度","关闭"};
                for(int i=0;i<heads.length;i++)if(id.equals("kb"+heads[i]))base[j]=labels[i];
            }
            String caption=text(id,base[j]);
            entries[j]=base[j]+(caption.equals(base[j])?"":"  ·  "+(caption.isEmpty()?"无文字":caption));
        }
        new AlertDialog.Builder(ui.game).setTitle(title).setItems(entries,
            (d,i)->keyboardText(ids[i],base[i],ui::render)).setNegativeButton("取消",null).show();
    }
    void keyboardText(String id,String fallback,Runnable redraw){
        LinearLayout body=ui.style.body();
        EditText value=field(body,"原键名  "+fallback+"    留空恢复原名",id,fallback);
        CheckBox empty=blank(body,id);
        KeyStyle skin=KeyStyle.keyboard(ui,id);
        skin.controls(ui,body,true);
        ScrollView sc=new ScrollView(ui.game);sc.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setTitle("键盘按键 · "+fallback).setView(sc)
            .setNegativeButton("取消",null)
            .setNeutralButton("恢复此键",(d,n)->{
                ui.prefs.edit().remove("caption-"+id).remove("blank-"+id).remove("keyStyle-"+id).apply();redraw.run();
            })
            .setPositiveButton("应用",(d,n)->{
                SharedPreferences.Editor e=ui.prefs.edit();put(e,id,value);
                e.putBoolean("blank-"+id,empty.isChecked()).putString("keyStyle-"+id,skin.pack().toString()).apply();
                redraw.run();
            }).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);dialog.show();
    }
    void captions(){
        LinearLayout body=ui.style.body();
        TextView help=new TextView(ui.game);
        help.setText("留空使用默认文字。在「自定义面板 → 全部控件」中选择「键盘按键」或「键盘功能键」，可以逐键修改外观。");
        body.addView(help);
        EditText[] fields=new EditText[WORDS.length];
        for(int i=0;i<WORDS.length;i++)fields[i]=field(body,WORDS[i][2],WORDS[i][0],WORDS[i][1]);
        ScrollView sc=new ScrollView(ui.game);sc.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setTitle("按钮文字").setView(sc)
            .setPositiveButton("应用",(d,n)->{
                SharedPreferences.Editor e=ui.prefs.edit();
                for(int i=0;i<WORDS.length;i++){
                    String key=WORDS[i][0];
                    put(e,key,fields[i]);
                    if(!fields[i].getText().toString().trim().equals(ui.prefs.getString("caption-"+key,"")))
                        e.remove("blank-"+key);
                }
                e.apply();ui.render();
            }).setNegativeButton("取消",null).setNeutralButton("恢复默认文字",(d,n)->{
                new AlertDialog.Builder(ui.game).setMessage("恢复所有悬浮入口、快捷栏手柄和英文键盘的默认文字？")
                    .setNegativeButton("取消",null).setPositiveButton("恢复",(dlg,button)->{
                        SharedPreferences.Editor editor=ui.prefs.edit();
                        for(String key:ui.prefs.getAll().keySet())if(key.startsWith("caption-")||key.startsWith("blank-"))editor.remove(key);
                        editor.apply();ui.render();
                    }).show();
            }).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
    }
    static int[] parse(String value)throws Exception{
        JSONArray a=new JSONArray(value);
        Vault.require(a.length()==5,"悬浮按钮属性缺失");
        int[] v=new int[5];
        for(int i=0;i<v.length;i++){
            Object raw=a.get(i);
            Vault.require(raw instanceof Number,"悬浮按钮格式错误");
            double x=((Number)raw).doubleValue();
            int min=i==0?60:i==1?15:-1, max=i==0?180:i==1?100:0xffffff;
            Vault.require(x>=min&&x<=max&&x==Math.rint(x),"悬浮按钮参数越界");
            v[i]=(int)x;
        }
        return v;
    }
    private int[] config(String id){
        String json=ui.prefs.getString("entryStyle-"+id,null);
        if(json!=null)try{return parse(json);}
        catch(Exception e){android.util.Log.w("ToME","Invalid floating control "+id,e);}
        return new int[]{ui.style.vals[10],Math.max(30,ui.style.vals[7]*ui.prefs.getInt("opacity",83)/100),-1,-1,-1};
    }
    void resetPositions(){
        SharedPreferences.Editor editor=ui.prefs.edit();
        for(String id:IDS)editor.remove(id+"X").remove(id+"Y");
        editor.apply();ui.render();
    }
    void menu(){
        new AlertDialog.Builder(ui.game).setTitle("悬浮按钮 · 拖动按钮可移位").setItems(NAMES,(d,n)->edit(n))
            .setNegativeButton("关闭",null)
            .setPositiveButton("复位全部位置",(d,n)->resetPositions()).show();
    }
    private String[] words(String id){
        if(id.equals("touchMode"))return new String[]{"touchModeDirect","touchModePad"};
        if(id.equals("eye"))return new String[]{"eyeHide","eyeShow"};
        return new String[]{id};
    }
    private int width(String id,int height){
        return ui.prefs.getInt("entryWidth-"+id,id.equals("touchMode")?height*3/2:height);
    }
    void edit(int index){
        String id=IDS[index];
        int[] cfg=config(id),colors={cfg[2],cfg[3],cfg[4]};
        LinearLayout body=ui.style.body();
        String[] names=words(id);
        EditText[] fields=new EditText[names.length];CheckBox[] blank=new CheckBox[names.length];
        for(int i=0;i<names.length;i++){
            for(String[] row:WORDS)if(row[0].equals(names[i]))fields[i]=field(body,row[2],row[0],row[1]);
            blank[i]=blank(body,names[i]);
        }
        CheckBox visible=new CheckBox(ui.game);visible.setText("显示此入口");
        visible.setChecked(!ui.prefs.getBoolean("hide-"+id,false));
        if(!id.equals("eye")&&!id.equals("menu"))body.addView(visible);
        int[] width={width(id,cfg[0])};
        ui.deck.slider(body,"高度",60,180,cfg[0],v->cfg[0]=v);
        ui.deck.slider(body,"宽度",40,320,width[0],v->width[0]=v);
        ui.deck.slider(body,"不透明度",15,100,cfg[1],v->cfg[1]=v);
        ui.style.colors(body,colors,3,()->{});
        ScrollView scroll=new ScrollView(ui.game);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setTitle(NAMES[index]).setView(scroll)
            .setPositiveButton("应用",(d,n)->{
                JSONArray a=new JSONArray().put(cfg[0]).put(cfg[1]);
                for(int v:colors)a.put(v);
                SharedPreferences.Editor e=ui.prefs.edit().putString("entryStyle-"+id,a.toString())
                    .putInt("entryWidth-"+id,width[0]);
                if(!id.equals("eye")&&!id.equals("menu"))e.putBoolean("hide-"+id,!visible.isChecked());
                for(int i=0;i<names.length;i++){
                    put(e,names[i],fields[i]);e.putBoolean("blank-"+names[i],blank[i].isChecked());
                }
                e.apply();ui.render();
            }).setNeutralButton("恢复此按钮",(d,n)->{
                SharedPreferences.Editor e=ui.prefs.edit().remove("entryStyle-"+id).remove("entryWidth-"+id)
                    .remove("hide-"+id).remove(id+"X").remove(id+"Y");
                for(String word:names)e.remove("caption-"+word).remove("blank-"+word);
                e.apply();ui.render();
            }).setNegativeButton("取消",null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);dialog.show();
    }
    private boolean intersects(View v,float x,float y,int w,int h){
        RectF proposed=new RectF(x+1,y+1,x+w-1,y+h-1);
        for(int i=0;i<ui.layer.getChildCount();i++){
            View other=ui.layer.getChildAt(i);
            if(other==v||!"launcher".equals(other.getTag()))continue;
            float ox=other.getTranslationX(),oy=other.getTranslationY();
            ViewGroup.LayoutParams params=other.getLayoutParams();
            if(proposed.intersects(ox,oy,ox+params.width,oy+params.height))return true;
        }
        return false;
    }
    void attach(TextView v,String id,int offset){
        if(!id.equals("eye")&&!id.equals("menu")&&ui.prefs.getBoolean("hide-"+id,false))return;
        int[] cfg=config(id);
        int availW=Math.max(0,ui.layer.getWidth()-ui.layer.getPaddingLeft()-ui.layer.getPaddingRight());
        int availH=Math.max(0,ui.layer.getHeight()-ui.layer.getPaddingTop()-ui.layer.getPaddingBottom());
        int height=Math.max(1,Math.min(availH,ui.unit*cfg[0]/100));
        int width=Math.min(Math.max(1,availW),Math.max(1,ui.unit*width(id,cfg[0])/100));
        ui.style.apply(v,height,new int[]{cfg[2],cfg[3],cfg[4]},false);
        v.setAlpha(cfg[1]/100f);
        fit(v,width,height,id.equals("menu")?.46f:.31f);
        int w=Math.max(0,availW-width),h=Math.max(0,availH-height);
        float x=ui.prefs.contains(id+"X")?ui.prefs.getFloat(id+"X",1)*w:Math.max(0,w-ui.unit/5);
        float y=ui.prefs.contains(id+"Y")?ui.prefs.getFloat(id+"Y",.5f)*h:Math.max(0,Math.min(h,h/2-offset));
        if(intersects(v,x,y,width,height)){
            // Keep all launchers reachable after import, rotation, and resizing.
            float best=Float.MAX_VALUE,bx=x,by=y;
            int step=Math.max(4,ui.unit/4);
            for(int i=w;i>=0;i-=step)for(int j=h;j>=0;j-=step){
                float score=(i-x)*(i-x)+(j-y)*(j-y);
                if(score<best&&!intersects(v,i,j,width,height)){best=score;bx=i;by=j;}
            }
            x=bx;y=by;
        }
        v.setTag("launcher");
        ui.layer.addView(v,new FrameLayout.LayoutParams(width,height,Gravity.TOP|Gravity.LEFT));
        v.setTranslationX(x);v.setTranslationY(y);
        if(ui.deck.editing){
            ui.editable(v,()->edit(java.util.Arrays.asList(IDS).indexOf(id)),(nx,ny)->{
                ui.prefs.edit().putFloat(id+"X",nx).putFloat(id+"Y",ny).apply();ui.render();
            });
            return;
        }
        ui.fixedTap(v);
    }
}
