package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Device-local layout settings for the game log, effects, allies and summons. */
final class HudSettings {
    private static final String[] NAMES={"战斗与回合日志","增益与减益","怪物、NPC 与地图说明"};
    private static final String[] PREFIX={"hudLog","hudEffects","hudActor"};
    private final Controls ui;
    HudSettings(Controls ui){this.ui=ui;}
    private String word(String zh,String en,String es){
        int column=new MenuLanguage(ui.game).column();return column<0?zh:column==1?es:en;
    }
    static void sync(PanelPrefs p){
        int mask=p.getInt("gameHudHidden",1);
        for(int i=0;i<3;i++){
            String k=PREFIX[i];boolean visible=i==2?p.getBoolean(k+"Visible",true):(mask&(i==0?128:32))==0;
            Game.hudLayout(i,visible?1:0,p.getInt(k+"Scale",100),p.getInt(k+"X",defaults(i)[0]),
                p.getInt(k+"Y",defaults(i)[1]),p.getInt(k+"Alpha",i==2?75:100),p.getInt(k+"Width",0),p.getInt(k+"Height",0));
        }
    }
    private static int[] defaults(int id){return new int[][]{{1200,2200},{180,180},{6700,1400}}[id];}
    String name(int id){
        return word(NAMES[id],new String[]{"Combat log","Buffs and debuffs","Creature and map tooltip"}[id],
            new String[]{"Registro de combate","Beneficios y perjuicios","Criaturas y mapa"}[id]);
    }
    void attach(){
        for(int i=0;i<3;i++){
            final int id=i;
            String k=PREFIX[i];
            int[] def=defaults(i);
            int width=Math.max(1,Math.min(ui.deck.w,ui.deck.w*ui.prefs.getInt(k+"Width",new int[]{42,30,28}[i])/100));
            int height=Math.max(1,Math.min(ui.deck.h,ui.deck.h*ui.prefs.getInt(k+"Height",new int[]{24,20,60}[i])/100));
            android.widget.FrameLayout frame=new android.widget.FrameLayout(ui.game);
            frame.setBackground(ui.shape(0x24163240,0xccf4cc80,8));
            android.widget.TextView title=new android.widget.TextView(ui.game);
            title.setText(name(i));title.setTextColor(0xffffe2ae);title.setBackgroundColor(0xd0122534);
            title.setGravity(android.view.Gravity.CENTER);
            frame.addView(title,new android.widget.FrameLayout.LayoutParams(-1,Math.min(height,Math.max(28,ui.unit*2/3))));
            ui.layer.addView(frame,new android.widget.FrameLayout.LayoutParams(width,height,android.view.Gravity.TOP|android.view.Gravity.LEFT));
            frame.setTranslationX((ui.deck.w-width)*ui.prefs.getInt(k+"X",def[0])/10000f);
            frame.setTranslationY((ui.deck.h-height)*ui.prefs.getInt(k+"Y",def[1])/10000f);
            ui.editable(frame,()->edit(id),(x,y)->{
                ui.prefs.edit().putInt(k+"X",Math.round(x*10000)).putInt(k+"Y",Math.round(y*10000))
                    .putInt(k+"Width",ui.prefs.getInt(k+"Width",new int[]{42,30,28}[id]))
                    .putInt(k+"Height",ui.prefs.getInt(k+"Height",new int[]{24,20,60}[id])).apply();
                sync(ui.prefs);
            });
        }
    }
    void open(){new AlertDialog.Builder(ui.game).setItems(new String[]{name(0),name(1),name(2)},(d,i)->edit(i)).show();}
    void edit(int id){
        String key=PREFIX[id];int[] def=defaults(id);
        int[] v={ui.prefs.getInt(key+"Scale",100),ui.prefs.getInt(key+"X",def[0]),
            ui.prefs.getInt(key+"Y",def[1]),ui.prefs.getInt(key+"Alpha",id==2?75:100),ui.prefs.getInt(key+"Width",new int[]{42,30,28}[id]),ui.prefs.getInt(key+"Height",new int[]{24,20,60}[id])};
        int bit=id==0?128:32;
        CheckBox visible=new CheckBox(ui.game);visible.setText(word("显示","Show","表示"));visible.setChecked(id==2?ui.prefs.getBoolean(key+"Visible",true):(ui.prefs.getInt("gameHudHidden",1)&bit)==0);
        LinearLayout body=new LinearLayout(ui.game);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(ui.unit/3,ui.unit/4,ui.unit/3,ui.unit/4);
        body.addView(visible);
        TextView hint=new TextView(ui.game);hint.setText(word("拖动预览中的控件可调整位置","Drag the preview to change position","Drag the preview to change position"));body.addView(hint);
        View preview=new View(ui.game){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas c){
                paint.setColor(0xff17232b);c.drawRoundRect(0,0,getWidth(),getHeight(),12,12,paint);
                paint.setColor(0xff89959b);paint.setStyle(Paint.Style.STROKE);c.drawRoundRect(1,1,getWidth()-1,getHeight()-1,12,12,paint);paint.setStyle(Paint.Style.FILL);
                int w=getWidth()*v[4]/100,h=getHeight()*v[5]/100;
                int x=Math.max(0,Math.min(getWidth()-w,Math.round((getWidth()-w)*v[1]/10000f)));
                int y=Math.max(0,Math.min(getHeight()-h,Math.round((getHeight()-h)*v[2]/10000f)));
                paint.setColor(0xffd8bd8b);paint.setAlpha(v[3]*255/100);c.drawRoundRect(x,y,x+w,y+h,7,7,paint);
                paint.setColor(0xff1b242a);paint.setAlpha(255);paint.setTextSize(14);
                c.drawText(name(id),x+6,y+Math.min(h-4,21),paint);
            }
            public boolean onTouchEvent(MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_MOVE){
                    int w=Math.max(1,getWidth()*(100-v[4])/100),h=Math.max(1,getHeight()*(100-v[5])/100);
                    getParent().requestDisallowInterceptTouchEvent(true);
                    v[1]=Math.max(0,Math.min(10000,Math.round((e.getX()-getWidth()*v[4]/200f)/(float)w*10000)));
                    v[2]=Math.max(0,Math.min(10000,Math.round((e.getY()-getHeight()*v[5]/200f)/(float)h*10000)));
                    invalidate();return true;
                }
                return e.getActionMasked()==MotionEvent.ACTION_UP||super.onTouchEvent(e);
            }
        };
        body.addView(preview,new LinearLayout.LayoutParams(-1,ui.unit*4));
        seek(body,word("宽度","Width","幅"),10,100,v,4,preview);
        seek(body,word("高度","Height","高さ"),10,100,v,5,preview);
        if(id==1)seek(body,word("图标大小","Icon size","Icon size"),50,200,v,0,preview);
        seek(body,id==2?word("背景透明度","Background opacity","Background opacity"):word("透明度","Opacity","不透明度"),10,100,v,3,preview);
        android.widget.ScrollView scroll=new android.widget.ScrollView(ui.game);scroll.addView(body);
        new AlertDialog.Builder(ui.game).setTitle(name(id)).setView(scroll)
            .setNegativeButton(word("取消","Cancel","キャンセル"),null)
            .setNeutralButton(word("重置","Reset","リセット"),(d,n)->{
                android.content.SharedPreferences.Editor e=ui.prefs.edit();
                for(String f:new String[]{"X","Y","Width","Height","Scale","Alpha","Visible"})e.remove(key+f);
                if(id!=2)e.putInt("gameHudHidden",ui.prefs.getInt("gameHudHidden",1)&~bit);
                e.apply();ui.render();
            })
            .setPositiveButton(word("应用","Apply","適用"),(d,n)->{
                int mask=ui.prefs.getInt("gameHudHidden",1);mask=visible.isChecked()?mask&~bit:mask|bit;
                android.content.SharedPreferences.Editor editor=ui.prefs.edit();
                if(id==2)editor.putBoolean(key+"Visible",visible.isChecked());else editor.putInt("gameHudHidden",mask);
                editor.putInt(key+"Width",v[4]).putInt(key+"Height",v[5]).putInt(key+"Scale",v[0])
                    .putInt(key+"X",v[1]).putInt(key+"Y",v[2]).putInt(key+"Alpha",v[3]).apply();
                ui.render();
            }).show();
    }
    private void seek(LinearLayout box,String name,int min,int max,int[] values,int index,View preview){
        LinearLayout row=new LinearLayout(ui.game);row.setOrientation(LinearLayout.HORIZONTAL);
        TextView label=new TextView(ui.game);label.setText(name);label.setMinWidth(ui.unit*2);row.addView(label);
        SeekBar bar=new SeekBar(ui.game);bar.setMax(max-min);bar.setProgress(values[index]-min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){if(user){values[index]=min+p;preview.invalidate();}}
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
        });row.addView(bar,new LinearLayout.LayoutParams(0,(int)(ui.unit*1.3f),1));box.addView(row);
    }
}
