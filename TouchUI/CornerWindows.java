package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.View;
import android.widget.*;
import java.nio.ByteBuffer;

/** The engine still owns click zones. These views intercept input only in panel edit mode. */
final class CornerWindows {
    private final Controls ui;
    private final Pane[] panes=new Pane[2];
    private static final String[] NAME={"小地图窗口","竖排工具栏"};
    private static final String[] PREFIX={"playerWindowMap","playerWindowTools"};
    private final Bitmap[] images=new Bitmap[2];
    private final int[][] coords=new int[2][];
    CornerWindows(Controls ui){this.ui=ui;}
    boolean owns(View v){return v==panes[0]||v==panes[1];}
    private int get(int i,String field){
        int def=field.equals("Tint")?0xffffff:field.equals("X")?(i==0?9900:10000):
            field.equals("Y")?(i==0?100:10000):100;
        return ui.prefs.getInt(PREFIX[i]+field,def);
    }
    private final class Pane extends View {
        final int id;
        final Paint brush=new Paint(Paint.FILTER_BITMAP_FLAG);
        Pane(int i){
            super(ui.game);id=i;
            setContentDescription(Deep.t(NAME[i]));
            setAlpha(get(i,"Alpha")/100f);
            brush.setColorFilter(new LightingColorFilter(get(i,"Tint"),0));
            if(ui.deck.editing)ui.editable(this,()->edit(id),(x,y)->{
                ui.prefs.edit().putInt(PREFIX[id]+"X",Math.round(x*10000))
                    .putInt(PREFIX[id]+"Y",Math.round(y*10000)).apply();
                sync();
            });
        }
        protected void onDraw(Canvas c){
            Bitmap image=images[id];if(image==null)return;
            c.translate(0,getHeight());
            c.scale(getWidth()/(float)image.getWidth(),-getHeight()/(float)image.getHeight());
            c.drawBitmap(image,0,0,brush);
        }
    }
    boolean onMap(float x,float y){
        Pane v=panes[0];
        return v!=null&&v.isShown()&&v.getAlpha()>0&&images[0]!=null&&
            x>=v.getX()&&x<v.getX()+v.getWidth()&&y>=v.getY()&&y<v.getY()+v.getHeight();
    }
    void attach(){
        for(int i=0;i<2;i++){
            panes[i]=new Pane(i);
            ui.layer.addView(panes[i],new FrameLayout.LayoutParams(1,1));
            arrange(i);
        }
        sync();
    }
    void sync(){
        Game.cornerLayout(get(0,"Scale"),get(0,"X"),get(0,"Y"),get(1,"Scale"),get(1,"X"),ui.prefs.contains(PREFIX[1]+"Y")?get(1,"Y"):-1);
    }
    void update(int i,int w,int h,int gw,int gh,int[] box,byte[] bytes){
        if(bytes==null){images[i]=null;coords[i]=null;arrange(i);return;}
        if(w<1||h<1||w>512||h>2048||bytes.length!=w*h*4||gw<=0||gh<=0||box==null||box.length<4)return;
        Bitmap bmp=images[i];
        if(bmp==null||bmp.getWidth()!=w||bmp.getHeight()!=h)images[i]=bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        bmp.copyPixelsFromBuffer(ByteBuffer.wrap(bytes));
        int[] rect={box[0],box[1],box[2],box[3],gw,gh};
        if(!java.util.Arrays.equals(coords[i],rect)){coords[i]=rect;arrange(i);}
        if(panes[i]!=null)panes[i].invalidate();
    }
    private void arrange(int i){
        Pane v=panes[i];if(v==null)return;
        int[] a=coords[i];if(a==null){v.setVisibility(View.GONE);return;}
        float sx=ui.deck.w/(float)a[4],sy=ui.deck.h/(float)a[5];
        v.setLayoutParams(new FrameLayout.LayoutParams(Math.max(1,Math.round(sx*a[2])),Math.max(1,Math.round(sy*a[3]))));
        v.setTranslationX(Math.round(sx*a[0]));v.setTranslationY(Math.round(sy*a[1]));
        v.setVisibility(View.VISIBLE);
    }
    void edit(int i){
        int[] v={get(i,"Scale"),get(i,"Alpha"),get(i,"X"),get(i,"Y")};
        int[] tint={get(i,"Tint")};
        LinearLayout body=ui.style.body();
        if(i==0){
            TextView hint=new TextView(ui.game);hint.setText(Deep.t("双击小地图展开地图"));body.addView(hint);
        }
        CheckBox visible=new CheckBox(ui.game);visible.setText(Deep.t("显示窗口"));
        int bit=i==0?4:2;
        visible.setChecked((ui.prefs.getInt("gameHudHidden",1)&bit)==0);body.addView(visible);
        ui.deck.slider(body,Deep.t("窗口大小"),50,220,v[0],n->v[0]=n);
        ui.deck.slider(body,Deep.t("不透明度"),10,100,v[1],n->v[1]=n);
        boolean[] moved={false};
        ui.deck.position(body,v[2]/10000f,v[3]/10000f,(x,y)->{moved[0]=true;v[2]=Math.round(x*10000);v[3]=Math.round(y*10000);});
        ui.style.colors(body,tint,1,()->{},new String[]{Deep.t("窗口色调")},new int[]{0xffffff});
        ScrollView sc=new ScrollView(ui.game);sc.addView(body);
        new AlertDialog.Builder(ui.game).setTitle(Deep.t(NAME[i])).setView(sc)
            .setNegativeButton(Deep.t("取消"),null)
            .setNeutralButton(Deep.t("重置"),(d,n)->{
                android.content.SharedPreferences.Editor e=ui.prefs.edit();
                for(String f:new String[]{"X","Y","Scale","Tint","Alpha"})e.remove(PREFIX[i]+f);
                e.putInt("gameHudHidden",ui.prefs.getInt("gameHudHidden",1)&~bit).apply();ui.render();
            }).setPositiveButton(Deep.t("应用"),(d,n)->{
                int mask=ui.prefs.getInt("gameHudHidden",1);
                String p=PREFIX[i];
                android.content.SharedPreferences.Editor e=ui.prefs.edit();
                if(moved[0])e.putInt(PREFIX[i]+"X",v[2]).putInt(PREFIX[i]+"Y",v[3]);
                e.putInt("gameHudHidden",visible.isChecked()?mask&~bit:mask|bit)
                    .putInt(p+"Scale",v[0]).putInt(p+"Alpha",v[1])
                    .putInt(p+"Tint",tint[0]).apply();ui.render();
            }).show();
    }
}
