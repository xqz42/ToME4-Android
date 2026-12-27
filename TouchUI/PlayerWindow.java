package org.tome.mobilelab;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** All three views share a single skin capture. The engine supplies the same
 * logical rectangles it uses for tooltips, including after a screen resize. */
final class PlayerWindow {
    private static final String PREFIX="playerWindow";
    private static final String[] KEYS={"Portrait","Life","Resource"};
    private static final String[] LABELS={"头像与等级","独立生命条","其他资源条"};
    private static final int[] WHITE={0xffffff,0xffffff};
    private final Controls ui;
    private int gw,gh;
    private int[] boxes;
    private String[] title;
    private Bitmap image;
    private final Pane[] panes=new Pane[3];
    PlayerWindow(Controls controls){ui=controls;}
    private int get(String field,int def){return ui.prefs.getInt(PREFIX+field,def);}
    private boolean enabled(){return get("Mode",1)==1;}
    // Preserve a player-positioned legacy panel until the player switches styles.
    private boolean split(){return get("Split",ui.prefs.contains(PREFIX+"X")?0:1)==1;}
    private int scale(String key){return get(key+"Scale",key.isEmpty()?100:92);}
    private int y(String key){return get(key+"Y",key.isEmpty()?0:-1);}

    private final class Pane extends View {
        final int id;
        final String key;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final Rect src=new Rect();
        final RectF dst=new RectF();
        final ColorFilter filter,bars;
        Pane(int index,String name){
            super(ui.game);
            id=index;key=name;
            setContentDescription(key.isEmpty()?Deep.t("角色信息窗"):Deep.t(LABELS[id]));
            setAlpha(get(key+"Alpha",100)/100f);
            filter=tint(get(key+"Tint",0xffffff));
            bars=key.isEmpty()?tint(get("Bars",0xffffff)):filter;
            if(ui.deck.editing)ui.editable(this,()->edit(id),(x,y)->{
                ui.prefs.edit().putInt(PREFIX+key+"X",Math.round(x*10000))
                    .putInt(PREFIX+key+"Y",Math.round(y*10000)).apply();
                sync();
            });
        }
        private ColorFilter tint(int color){
            if(color==0xffffff)return null;
            if(id!=1)return new LightingColorFilter(0xff000000|color,0);
            // Remap the red fill into the selected hue. Each row sums to one
            // to keep gray metal and white numbers legible on a dark bar.
            float r=Color.red(color)/255f,g=Color.green(color)/255f,b=Color.blue(color)/255f;
            return new ColorMatrixColorFilter(new float[]{
                r,(1-r)/2,(1-r)/2,0,0,
                g,1-g,0,0,0,
                b,0,1-b,0,0,
                0,0,0,1,0});
        }
        // The shared RGBA texture is bottom-up. Only flip the individual slice.
        void slice(Canvas c,int left,int top,int right,int bottom,float x,float y,float w,float h){
            if(top>=bottom||w<=0||h<=0)return;
            src.set(left,image.getHeight()-bottom,right,image.getHeight()-top);
            dst.set(x,0,x+w,h);
            int saved=c.save();
            c.translate(0,y+h);c.scale(1,-1);
            c.drawBitmap(image,src,dst,paint);
            c.restoreToCount(saved);
        }
        private void text(Canvas c,String value,int color,float x,float baseline,float width,float size){
            paint.setTextSize(size);paint.setColor(color);
            float len=paint.measureText(value);
            if(len>width){
                int n=paint.breakText(value,true,width-paint.measureText("…"),null);
                if(n>0&&Character.isHighSurrogate(value.charAt(n-1)))n--;
                value=value.substring(0,n)+"…";
            }
            c.drawText(value,x,baseline,paint);
        }
        private void header(Canvas c){
            c.scale(getWidth()/208f,getHeight()/48f);
            paint.setColor(0xff92764b);
            c.drawRoundRect(0,0,208,48,7,7,paint);
            paint.setColor(0xf2111c24);
            c.drawRoundRect(1,1,207,47,6,6,paint);
            paint.setColor(0xff394047);
            c.drawRect(44,5,45,42,paint);c.drawRect(175,5,176,42,paint);
            paint.setColor(Color.WHITE);
            int x=boxes[23],y=boxes[24];
            slice(c,x,y,x+40,y+40,3,4,39,39);
            float fit=Math.min(30f/Math.max(1,boxes[21]),40f/Math.max(1,boxes[22]));
            float sw=fit*boxes[21],sh=fit*boxes[22];
            slice(c,boxes[19],boxes[20],boxes[19]+boxes[21],boxes[20]+boxes[22],
                    192-sw/2,24-sh/2,sw,sh);
            if(title==null||title.length!=7)return;
            boolean points="1".equals(title[3]),heavy="1".equals(title[4]),shop="1".equals(title[5]);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            text(c,title[6],0xfff8f2de,50,18,74,15);
            text(c,"Lv."+title[0]+(points?"+":""),points?0xffffcd65:0xffe4cfa6,127,18,47,13);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setColor(0xffe1ab44);c.drawCircle(54,30,4,paint);
            text(c,title[1],0xfff4ce7a,62,35,heavy?43:58,13);
            if(heavy)text(c,"!",0xffff8267,106,35,8,14);
            text(c,title[2]+"%",0xffc6e7e4,116,35,shop?32:49,12);
            if(shop)slice(c,boxes[25],boxes[26],boxes[25]+boxes[27],boxes[26]+boxes[28],150,20,20,20);
            float progress=Math.min(1,Math.max(0,Float.parseFloat(title[2])/100));
            paint.setColor(0xff36444d);c.drawRect(49,40,170,44,paint);
            paint.setColor(0xffe5a44d);c.drawRect(49,40,49+121*progress,44,paint);
        }
        @Override protected void onDraw(Canvas c){
            if(image==null||boxes==null||key.isEmpty()!=(boxes[16]==0))return;
            int h=boxes[18],w=image.getWidth(),start=boxes[0],bar=boxes[1],top=boxes[2],end=boxes[3];
            paint.setColor(Color.WHITE);paint.setColorFilter(filter);
            if(key.isEmpty()){
                c.scale(getWidth()/(float)w,getHeight()/(float)h);
                slice(c,0,0,w,start,0,0,w,start);
                paint.setColorFilter(bars);
                slice(c,0,start,w,h,0,start,w,h-start);
            }else if(id==0)header(c);
            else if(id==1)slice(c,0,top,boxes[17],end,0,0,getWidth(),getHeight());
            else if(bar>0&&h-start>end-top){
                c.scale(getWidth()/(float)bar,getHeight()/(float)(h-start-(end-top)));
                slice(c,0,start,bar,top,0,0,bar,top-start);
                slice(c,0,end,bar,h,0,top-start,bar,h-end);
            }
        }
    }
    void attach(){
        boolean compact=split();
        Arrays.fill(panes,null);
        for(int i=0;i<(compact?3:1);i++){
            panes[i]=new Pane(i,compact?KEYS[i]:"");
            ui.layer.addView(panes[i],new FrameLayout.LayoutParams(1,1));
        }
        sync();
        arrange();
    }
    boolean isPane(View v){return v!=null&&(v==panes[0]||v==panes[1]||v==panes[2]);}
    private void sync(){
        boolean compact=split();
        String face=compact?"Portrait":"";
        Game.playerWindow(enabled()?scale(face):0,get(face+"X",0),y(face),
            compact?scale("Life"):0,get("LifeX",0),y("Life"),
            compact?scale("Resource"):0,get("ResourceX",0),y("Resource"));
    }
    private void arrange(){
        int w=ui.deck.w,h=ui.deck.h;
        for(Pane v:panes){
            if(v==null)continue;
            int i=4+4*v.id;
            if(!enabled()||image==null||boxes==null||w<=0||h<=0||v.key.isEmpty()!=(boxes[16]==0)
                    ||boxes[i+2]<=0||boxes[i+3]<=0){v.setVisibility(View.GONE);continue;}
            int x=Math.round(boxes[i]*w/(float)gw),y=Math.round(boxes[i+1]*h/(float)gh);
            FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)v.getLayoutParams();
            p.width=Math.max(1,Math.round((boxes[i]+boxes[i+2])*w/(float)gw)-x);
            p.height=Math.max(1,Math.round((boxes[i+1]+boxes[i+3])*h/(float)gh)-y);
            v.setLayoutParams(p);v.setTranslationX(x);v.setTranslationY(y);
            v.setVisibility(View.VISIBLE);v.invalidate();
        }
    }
    void update(int w,int h,int gameWidth,int gameHeight,int[] layout,byte[] label,byte[] pixels){
        if(pixels==null){image=null;boxes=null;title=null;arrange();return;}
        if(w<=0||h<=0||w>512||h>2048||pixels.length!=w*h*4||gameWidth<1||gameHeight<1||
            layout==null||layout.length!=29||label==null||layout[0]<0||layout[0]>h||layout[1]<0||
            layout[1]>w||layout[2]<layout[0]||layout[3]<layout[2]||layout[3]>h||layout[17]<0||layout[17]>w||
            layout[18]<layout[3]||layout[18]>h)return;
        boolean create=image==null||image.getWidth()!=w||image.getHeight()!=h;
        boolean changed=create||gw!=gameWidth||gh!=gameHeight||!Arrays.equals(boxes,layout);
        gw=gameWidth;gh=gameHeight;boxes=layout;
        title=label.length==0?null:new String(label,StandardCharsets.UTF_8).split("\n",7);
        if(create)image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        image.copyPixelsFromBuffer(ByteBuffer.wrap(pixels));
        if(changed)arrange();
        else for(Pane v:panes)if(v!=null)v.invalidate();
    }
    Bitmap sheetPortrait(){
        if(image==null||boxes==null)return null;
        int x=boxes[23],y=boxes[24],w=40,h=40;
        if(w<1||h<1||x<0||y<0||x+w>image.getWidth()||y+h>image.getHeight())return null;
        android.graphics.Matrix flip=new android.graphics.Matrix();flip.setScale(1,-1);
        return Bitmap.createBitmap(image,x,image.getHeight()-y-h,w,h,flip,false);
    }
    void settings(){
        boolean compact=split();
        String[] options=compact?new String[]{"头像与等级","独立生命条","其他资源条",Deep.t("切换为经典整窗"),Deep.t("恢复游戏原生界面")}:
            new String[]{Deep.t("经典整窗 · 大小与配色"),Deep.t("切换为紧凑分窗"),Deep.t("恢复游戏原生界面")};
        if(!enabled())options=new String[]{Deep.t("使用紧凑分窗"),Deep.t("使用经典整窗")};
        AlertDialog.Builder dialog=new AlertDialog.Builder(ui.game).setTitle(Deep.t("角色信息窗")).setItems(options,(d,i)->{
            if(!enabled()){mode(true,i==0);return;}
            int count=compact?3:1;
            if(i<count)edit(i);
            else if(i==count)mode(true,!compact);
            else mode(false,compact);
        }).setNegativeButton(Deep.t("关闭"),null);
        if(enabled()&&image!=null&&!ui.deck.editing)
            dialog.setNeutralButton(Deep.t("拖动调整位置"),(d,i)->ui.deck.begin());
        dialog.show();
    }
    private void mode(boolean active,boolean compact){
        ui.prefs.edit().putInt(PREFIX+"Mode",active?1:0).putInt(PREFIX+"Split",compact?1:0).apply();
        ui.render();
    }
    // Enter from the panel editor only. A legacy window is never converted
    // by simply opening the controls list, and Cancel discards the conversion.
    void panelPart(int index){
        if(!ui.deck.editing)return;
        int bit=index==0?8:16;
        int mask=ui.prefs.getInt("gameHudHidden",1);
        if(enabled()&&split()&&(mask&bit)==0){edit(index);return;}
        new AlertDialog.Builder(ui.game).setTitle(Deep.t(LABELS[index]))
            .setMessage(Deep.t("要单独调整这部分，请使用紧凑分窗并显示它。原布局会保留。退出面板时点「取消」可撤销这次修改。"))
            .setNegativeButton(Deep.t("取消"),null)
            .setPositiveButton(Deep.t("显示并调整"),(dialog,which)->{
                ui.prefs.edit().putInt("gameHudHidden",mask&~bit).apply();
                mode(true,true);
                edit(index);
            }).show();
    }
    private void edit(int index){
        String key=split()?KEYS[index]:"";
        Pane v=panes[index];
        int pos=y(key);
        if(pos<0)pos=v==null?0:Math.round(10000*v.getTranslationY()/Math.max(1,ui.deck.h-v.getHeight()));
        int[] values={scale(key),get(key+"Alpha",100),get(key+"X",0),pos};
        boolean[] moved={false};
        int[] colors={get(key+"Tint",0xffffff),get("Bars",0xffffff)};
        LinearLayout body=ui.style.body();
        TextView help=new TextView(ui.game);
        help.setText(ui.deck.editing?
            Deep.t("点「应用」回到面板，可直接拖动位置。最后点「保存」。白色保留原色。"):
            Deep.t("白色保留原色。进入「自定义面板」可以直接拖动位置。"));
        body.addView(help);
        ui.deck.slider(body,Deep.t("窗口大小"),50,220,values[0],i->values[0]=i);
        ui.deck.slider(body,Deep.t("不透明度"),10,100,values[1],i->values[1]=i);
        ui.deck.position(body,values[2]/10000f,values[3]/10000f,(x,y)->{
            moved[0]=true;values[2]=Math.round(x*10000);values[3]=Math.round(y*10000);
        });
        ui.style.colors(body,colors,key.isEmpty()?2:1,()->{},new String[]{key.isEmpty()?Deep.t("头像与等级色调"):Deep.t("窗口色调"),Deep.t("生命与资源色调")},WHITE);
        ScrollView scroll=new ScrollView(ui.game);scroll.addView(body);
        String base=PREFIX+key;
        new AlertDialog.Builder(ui.game).setTitle(key.isEmpty()?Deep.t("经典整窗"):Deep.t(LABELS[index])).setView(scroll)
            .setNegativeButton(Deep.t("取消"),null)
            .setNeutralButton(Deep.t("恢复默认"),(d,n)->{
                SharedPreferences.Editor e=ui.prefs.edit().putInt(PREFIX+"Split",key.isEmpty()?0:1);
                for(String field:new String[]{"Scale","Alpha","Tint","X","Y"})e.remove(base+field);
                if(key.isEmpty())e.remove(base+"Bars");
                e.apply();ui.render();
            })
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                SharedPreferences.Editor e=ui.prefs.edit().putInt(base+"Scale",values[0]).putInt(base+"Alpha",values[1])
                    .putInt(base+"Tint",colors[0]);
                if(moved[0])e.putInt(base+"X",values[2]).putInt(base+"Y",values[3]);
                if(key.isEmpty())e.putInt(base+"Bars",colors[1]);
                e.apply();ui.render();
            }).show();
    }
}
