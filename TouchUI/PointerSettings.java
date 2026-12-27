package org.tome.mobilelab;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A single draft for both entry points. Page changes and previews never
 * publish input or mutate the selected panel until Apply. */
final class PointerSettings {
    final Controls ui;
    final int u;
    final PointerStyle[] styles=new PointerStyle[2];
    final TextView[] tabs=new TextView[3];
    final LinearLayout fields;
    final ScrollView scroll;
    final View preview;
    private AlertDialog dialog;
    int page,speed,acceleration,keySize;
    boolean keys;
    private PointerSettings(Controls owner){
        ui=owner;u=ui.unit;
        styles[0]=new PointerStyle(ui.prefs,false);
        styles[1]=new PointerStyle(ui.prefs,true);
        speed=ui.pointer.speed();acceleration=ui.prefs.getInt("padAccel",100);
        keySize=ui.pointer.scale();keys=ui.pointer.active();
        fields=new LinearLayout(ui.game);fields.setOrientation(LinearLayout.VERTICAL);
        scroll=new ScrollView(ui.game);scroll.addView(fields);
        preview=new View(ui.game){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float w=getWidth(),h=getHeight();
                // Both indicators on the same two contrasting surfaces.
                for(int i=0;i<2;i++){
                    float center=w*(.25f+.5f*i);
                    paint.setColor(0xff182a25);c.drawRect(w*.5f*i,0,center,h,paint);
                    paint.setColor(0xffc6bdab);c.drawRect(center,0,w*.5f*(i+1),h,paint);
                    PointerStyle v=styles[i];
                    int saved=c.save();
                    c.clipRect(w*.5f*i,0,w*.5f*(i+1),h);
                    float d=Math.min(v.diameter(u),Math.min(h-4,w*.48f));
                    boolean offset=!v.mark&&v.shape!=1&&v.shape!=4;
                    float dx=offset&&v.shape!=2?d*.19f:0;
                    float dy=offset?d*.19f:v.mark&&v.shape==4?-d*.07f:0;
                    v.draw(c,center-dx,h/2-dy,d,false,255*v.alpha/100);
                    c.restoreToCount(saved);
                    paint.setTextSize(Math.min(w*.034f,u*.27f));paint.setColor(0xffdfeddf);
                    c.drawText(i==0?Deep.t("光标"):Deep.t("落点"),i*w/2+u*.13f,u*.34f,paint);
                }
                paint.setColor(0xff09141b);c.drawRect(w/2-2,0,w/2+2,h,paint);
            }
        };
        preview.setContentDescription(Deep.t("左侧预览光标，右侧预览点地光圈"));
    }
    static void open(Controls ui,boolean mark){
        new PointerSettings(ui).show(mark?1:0);
    }
    private void show(int selected){
        LinearLayout body=ui.style.body(),bar=new LinearLayout(ui.game);
        body.addView(bar,-1,u);
        String[] names={Deep.t("光标外观"),Deep.t("点地光圈"),Deep.t("鼠标速度与按键")};
        for(int i=0;i<names.length;i++){
            int k=i;
            TextView b=tabs[i]=new TextView(ui.game);
            b.setText(names[i]);b.setTextSize(TypedValue.COMPLEX_UNIT_PX,u*.32f);
            b.setGravity(Gravity.CENTER);b.setOnClickListener(v->select(k));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,i==2?1.3f:1);
            lp.setMargins(2,0,2,4);bar.addView(b,lp);
        }
        body.addView(preview,-1,Math.round(u*2.18f));
        body.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        select(selected);
        dialog=new AlertDialog.Builder(ui.game)
            .setTitle(selected==0?Deep.t("鼠标与光标"):Deep.t("点地二次确认 · 光圈"))
            .setView(body).setPositiveButton(Deep.t("应用"),(a,n)->save()).setNegativeButton(Deep.t("取消"),null)
            .setNeutralButton(Deep.t("重置本页"),null).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            if(page<2)styles[page]=new PointerStyle(page==1);
            else{speed=acceleration=keySize=100;keys=false;}
            select(page);
        });
    }
    private void select(int n){
        page=n;
        if(dialog!=null)dialog.setTitle(n==1?Deep.t("点地二次确认 · 光圈"):Deep.t("鼠标与光标"));
        for(int i=0;i<tabs.length;i++){
            tabs[i].setSelected(i==n);
            tabs[i].setTextColor(i==n?0xff142329:0xffd9e7eb);
            tabs[i].setBackground(ui.shape(i==n?0xfff0ce91:0xff17242d,i==n?0xffffdfa7:0xff435860,u/8));
        }
        preview.setVisibility(n==2?View.GONE:View.VISIBLE);
        fields.removeAllViews();
        if(n==2)pad();else appearance(styles[n]);
        preview.invalidate();
        scroll.post(()->scroll.scrollTo(0,0));
    }
    private void appearance(PointerStyle v){
        String title=v.mark?Deep.t("光圈"):Deep.t("光标");
        LinearLayout icons=new LinearLayout(ui.game);
        String[] names=(v.mark?PointerStyle.MARKS:PointerStyle.CURSORS).clone();for(int i=0;i<names.length;i++)names[i]=Deep.t(names[i]);
        Runnable refresh=()->{preview.invalidate();for(int i=0;i<icons.getChildCount();i++)icons.getChildAt(i).invalidate();};
        for(int i=0;i<names.length;i++){
            int index=i;
            View button=new View(ui.game){
                final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float w=getWidth(),h=getHeight();
                    boolean selected=index==v.shape;
                    paint.setStyle(Paint.Style.FILL);paint.setColor(selected?0xff304755:0xff14232c);
                    c.drawRoundRect(2,4,w-2,h-2,8,8,paint);
                    if(selected){
                        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setColor(0xffffd795);
                        c.drawRoundRect(2,4,w-2,h-2,8,8,paint);
                    }
                    float d=Math.min(h*.58f,w*.83f);
                    boolean shift=!v.mark&&index!=1&&index!=4;
                    float x=w/2-(shift&&index!=2?d*.35f:0);
                    v.draw(c,x,h*.35f-(shift?d*.34f:0),shift?d*1.56f:d,false,255,index);
                    paint.setStyle(Paint.Style.FILL);paint.setColor(selected?0xffffdea6:0xffdbe5e9);
                    paint.setTextSize(Math.min(u*.30f,w*.275f));paint.setTextAlign(Paint.Align.CENTER);
                    c.drawText(names[index],w/2,h*.90f,paint);
                }
            };
            button.setContentDescription(title+" · "+Deep.t("样式 · ")+names[i]);button.setSelected(i==v.shape);
            button.setOnClickListener(b->{
                v.shape=index;
                for(int j=0;j<icons.getChildCount();j++)icons.getChildAt(j).setSelected(j==index);
                refresh.run();
            });
            icons.addView(button,new LinearLayout.LayoutParams(0,-1,1));
        }
        fields.addView(icons,-1,Math.round(1.29f*u));
        int[] rgb={v.color};
        ui.style.colors(fields,rgb,1,()->{v.color=rgb[0];refresh.run();},new String[]{title+" · "+Deep.t("颜色")},
            new int[]{v.mark?PointerStyle.GOLD:PointerStyle.ICE});
        ui.deck.slider(fields,title+" · "+Deep.t("大小"),60,v.mark?160:220,v.size,i->{v.size=i;preview.invalidate();});
        ui.deck.slider(fields,title+" · "+Deep.t("不透明度"),v.mark?0:20,100,v.alpha,i->{v.alpha=i;preview.invalidate();});
        ui.deck.slider(fields,Deep.t("线条粗细"),60,160,v.stroke,i->{v.stroke=i;refresh.run();});
        if(v.mark){
            ui.deck.slider(fields,Deep.t("停留时间"),200,1800,v.time," ms",i->v.time=i);
            CheckBox ticks=new CheckBox(ui.game);
            ticks.setText(Deep.t("显示四向刻线"));ticks.setChecked(v.ticks);
            ticks.setOnCheckedChangeListener((button,on)->{v.ticks=on;refresh.run();});
            fields.addView(ticks);
        }
        TextView hint=new TextView(ui.game);
        hint.setText(v.mark?Deep.t("第一次点空地时显示。1.8 秒内再点同一格才移动。0% 仅隐藏光圈。"):
                Deep.t("箭头、手形、笔尖和剑尖以尖端定位。十字和圆点以中心定位。"));
        fields.addView(hint);
    }
    private void pad(){
        ui.deck.slider(fields,Deep.t("灵敏度"),20,250,speed,i->speed=i);
        ui.deck.slider(fields,Deep.t("鼠标加速度"),0,200,acceleration,i->acceleration=i);
        ui.deck.slider(fields,Deep.t("鼠标键整体大小"),60,160,keySize,i->keySize=i);
    }
    private void save(){
        SharedPreferences.Editor e=ui.prefs.edit();
        for(PointerStyle v:styles)v.save(e);
        if(speed!=ui.pointer.speed())e.putInt("padSpeed",speed);
        if(acceleration!=ui.prefs.getInt("padAccel",100))e.putInt("padAccel",acceleration);

        if(keySize!=ui.pointer.scale())e.putInt("mouseSize",keySize);
        e.apply();ui.render();
    }
}

