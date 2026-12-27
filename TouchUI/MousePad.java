package org.tome.mobilelab;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;

/** One shared cursor for the relative pad, optional mouse keys and direct input. */
final class MousePad implements TrackpadGesture.Sink {
    final Controls ui;
    final TrackpadGesture gesture;
    private final Runnable hold,tap;
    private final int tapWindow=Math.min(250,ViewConfiguration.getDoubleTapTimeout());
    float x=-1,y=-1;
    int buttons,physical,synthetic;
    View cursor;
    MousePad(Controls c){
        ui=c;gesture=new TrackpadGesture(this,c.unit,tapWindow);
        hold=gesture::hold;tap=gesture::flushTap;
    }
    boolean active(){return ui.prefs.getBoolean("mouse",false);}
    boolean relative(){return ui.prefs.getBoolean("trackpad",false);}
    int speed(){return ui.prefs.getInt("padSpeed",ui.prefs.getInt("mouseSpeed",100));}
    int scale(){return ui.prefs.getInt("mouseSize",100);}
    // IDs 1..5 retain their layout coordinates and labels in existing backups.
    static final String[] labels={"","左","中","右","滚↑","滚↓","↕"};
    int cursorSize;
    static class Key {
        int size=100,alpha=83,width=100;
        int[] rgb={-1,-1,-1};
        String label;
        boolean visible=true;
        Key(String name){label=name;}
        Key(String name,String raw)throws Exception{
            this(name);JSONArray a=new JSONArray(raw);label=a.getString(0);size=a.getInt(1);
            alpha=a.getInt(2);width=a.getInt(3);visible=a.getBoolean(4);
            boolean old=a.length()==8;
            Vault.require((old||a.length()==9&&a.getInt(8)==2)&&label.length()<=32&&size>=55&&size<=200
                    &&width>=(old?65:35)&&width<=(old?250:500)&&alpha>=10&&alpha<=100,Deep.t("鼠标键参数错误"));
            if(old)width=Math.round(width*size/100f);
            for(int j=0;j<3;j++){rgb[j]=a.getInt(j+5);Vault.require(rgb[j]>=-1&&rgb[j]<=0xffffff,Deep.t("颜色错误"));}
        }
        String pack(){
            return new JSONArray().put(label).put(size).put(alpha).put(width).put(visible).put(rgb[0]).put(rgb[1]).put(rgb[2]).put(2).toString();
        }
    }
    Key config(int i){
        try{return new Key(Deep.t(labels[i]),ui.prefs.getString("mouseKey"+i,""));}
        catch(Exception e){
            Key k=new Key(Deep.t(labels[i]));
            if(i==6){k.visible=false;k.width=72;}
            return k;
        }
    }
    void toggleMode(){
        boolean next=!relative();
        ui.cancelInput();
        ui.prefs.edit().putBoolean("trackpad",next).apply();
        ui.render();
        if(next){position(x,y);ui.mouse(0,2,x,y);}
        ui.note(Deep.t(next?"鼠标 · 单指移动光标，双指轻点右键":"触屏 · 双指移动和缩放视角"));
    }
    void saveKey(int id,Key key,SharedPreferences.Editor edit){
        boolean any=false;
        for(int i=1;i<=6;i++){
            Key k=i==id?key:config(i);
            if(!active()&&i!=id)k.visible=false;
            if(i==id||!active())edit.putString("mouseKey"+i,k.pack());
            any|=k.visible;
        }
        edit.putBoolean("mouse",any).apply();ui.render();
    }
    int height(int id,Key k,int base){
        return id==6?Math.min(ui.deck.h,base*k.size*3/100):Math.min(ui.deck.h/3,base*k.size/100);
    }
    void customize(int i){
        Key k=config(i);
        int base=ui.unit*scale()/100;
        k.visible=active()&&k.visible;
        float[] point=anchor(i,Math.min(ui.deck.w,base*k.width/100),height(i,k,base));
        boolean[] moved={false};
        LinearLayout box=ui.style.body();EditText text=new EditText(ui.game);text.setText(k.label);text.setSingleLine();
        text.setSelectAllOnFocus(true);
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        box.addView(text);
        CheckBox show=new CheckBox(ui.game);show.setChecked(k.visible);show.setText(Deep.t("显示此控件"));box.addView(show);
        ui.deck.slider(box,Deep.t("高度"),55,200,k.size,n->k.size=n);
        ui.deck.slider(box,Deep.t("宽度"),35,500,k.width,n->k.width=n);
        ui.deck.slider(box,Deep.t("不透明度"),10,100,k.alpha,n->k.alpha=n);
        ui.style.colors(box,k.rgb,3,()->{});
        ui.deck.position(box,point[0],point[1],(x,y)->{point[0]=x;point[1]=y;moved[0]=true;});
        ScrollView sc=new ScrollView(ui.game);sc.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setTitle(Deep.t("自定义 · ")+Deep.t(i==6?"滚轮滑块":labels[i])).setView(sc)
            .setNeutralButton(Deep.t("恢复默认"),(d,n)->{Key reset=new Key(Deep.t(labels[i]));if(i==6)reset.width=72;reset.visible=k.visible;saveKey(i,reset,ui.prefs.edit().remove("mx"+i).remove("my"+i));})
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                k.label=text.getText().toString().trim();k.visible=show.isChecked();
                SharedPreferences.Editor e=ui.prefs.edit().putString("mouseKey"+i,k.pack());
                if(moved[0])e.putFloat("mx"+i,point[0]).putFloat("my"+i,point[1]);
                saveKey(i,k,e);
            }).setNegativeButton(Deep.t("取消"),null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);dialog.show();
    }
    void menu(){
        String[] names={"左键","中键","右键","向上滚动","向下滚动","滚轮滑块"};
        LinearLayout body=ui.style.body();
        TextView hint=new TextView(ui.game);hint.setText(Deep.t("勾选显示，拖动滑块上下滚动"));body.addView(hint);
        ScrollView scroll=new ScrollView(ui.game);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui.game).setTitle(Deep.t("鼠标按键")).setView(scroll)
            .setNegativeButton(Deep.t("关闭"),null).create();
        for(int n=1;n<=names.length;n++){
            int id=n;LinearLayout row=new LinearLayout(ui.game);
            CheckBox check=new CheckBox(ui.game);check.setText(Deep.t(names[n-1]));
            check.setChecked(active()&&config(id).visible);
            check.setOnCheckedChangeListener((v,on)->{Key k=config(id);k.visible=on;saveKey(id,k,ui.prefs.edit());});
            row.addView(check,new LinearLayout.LayoutParams(0,-2,1));
            Button edit=new Button(ui.game);edit.setText(Deep.t("调整"));
            edit.setOnClickListener(v->{dialog.dismiss();customize(id);});
            row.addView(edit);body.addView(row);
        }
        dialog.show();
    }
    void wheelSlider(int base){
        Key k=config(6);if(!k.visible)return;
        int w=Math.min(ui.deck.w,base*k.width/100),h=height(6,k,base);
        int thumb=Math.max(1,Math.min(h/2,Math.min(w,base)));
        FrameLayout rail=new FrameLayout(ui.game);
        int bg=k.rgb[0]<0?ui.style.vals[0]:k.rgb[0],edge=k.rgb[1]<0?ui.style.vals[1]:k.rgb[1];
        rail.setBackground(ui.shape(0xc0000000|bg,0xff000000|edge,thumb/3));
        rail.setAlpha(k.alpha/100f);rail.setContentDescription(Deep.t("滚轮滑块"));
        TextView grip=ui.button(k.label,thumb,()->{});
        grip.setClickable(false);grip.setAlpha(1);ui.style.apply(grip,thumb,k.rgb,false);
        TouchOptions.fit(grip,w,thumb,.65f);
        rail.addView(grip,new FrameLayout.LayoutParams(w,thumb,Gravity.CENTER));
        rail.setOnTouchListener(new View.OnTouchListener(){
            int owner=-1;float last,carry;
            public boolean onTouch(View v,MotionEvent e){
                int a=e.getActionMasked();
                if(a==MotionEvent.ACTION_DOWN){
                    owner=e.getPointerId(0);last=e.getY();carry=0;
                    grip.animate().cancel();ui.style.apply(grip,thumb,k.rgb,true);
                }
                int idx=e.findPointerIndex(owner);
                if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP||idx<0||
                    (a==MotionEvent.ACTION_POINTER_UP&&e.getActionIndex()==idx)){
                    owner=-1;carry=0;ui.style.apply(grip,thumb,k.rgb,false);
                    grip.animate().translationY(0).setDuration(110).start();return true;
                }
                float y=e.getY(idx),limit=(h-thumb)*.5f;
                grip.setTranslationY(Math.max(-limit,Math.min(limit,y-h*.5f)));
                if(a==MotionEvent.ACTION_MOVE){
                    carry+=last-y;last=y;
                    float step=Math.max(10,ui.unit*.32f);
                    int ticks=(int)(carry/step);
                    if(ticks!=0){scroll(Math.max(-12,Math.min(12,ticks)));carry-=ticks*step;}
                }
                return true;
            }
        });
        place(rail,6,w,h);
    }
    void general(){PointerSettings.open(ui,false);}
    void position(float px,float py){
        x=Math.min(ui.layer.getWidth()-1,Math.max(0,px));y=Math.min(ui.layer.getHeight()-1,Math.max(0,py));
        if(cursor!=null){
            cursor.setTranslationX(x-ui.layer.getPaddingLeft()-cursorSize/2f);
            cursor.setTranslationY(y-ui.layer.getPaddingTop()-cursorSize/2f);
        }
    }
    private void sync(boolean down){
        int next=physical|synthetic;
        if(next!=buttons){buttons=next;if(cursor!=null)cursor.invalidate();ui.mouse(buttons,down?0:1,x,y);}
    }
    @Override public void button(int bit,boolean down){
        synthetic=down?synthetic|bit:synthetic&~bit;
        sync(down);
    }
    static String actionName(int id){
        return Deep.t(new String[]{"","左键","中键","右键","向上滚动","向下滚动"}[id]);
    }
    void clickAction(int id){
        if(id>=4){scroll(id==4?1:-1);return;}
        int bit=id==1?1:id==2?4:2;
        if((buttons&bit)==0){mouseKey(bit,true);mouseKey(bit,false);}
    }
    private void mouseKey(int bit,boolean down){
        physical=down?physical|bit:physical&~bit;
        sync(down);
    }
    @Override public void scroll(int notches){
        ui.mouse(buttons,2,x,y);
        for(int i=0;i<Math.abs(notches);i++)ui.mouse(buttons,8,0,Integer.signum(notches));
    }
    @Override public void moveBy(float dx,float dy){
        position(x+dx,y+dy);
        ui.mouse(buttons,2,x,y);
    }
    void cancelGesture(){
        ui.layer.removeCallbacks(hold);
        ui.layer.removeCallbacks(tap);
        gesture.cancel();
    }
    void stop(){
        cancelGesture();
        for(int bit=1;bit<=4;bit*=2){button(bit,false);mouseKey(bit,false);}
    }
    boolean touch(MotionEvent e){
        int a=e.getActionMasked(), count=e.getPointerCount();
        long time=e.getEventTime();
        if(a!=MotionEvent.ACTION_MOVE)ui.layer.removeCallbacks(hold);
        if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_OUTSIDE){cancelGesture();return true;}
        if(count>2){ui.layer.removeCallbacks(hold);gesture.block();return true;}
        if(a==MotionEvent.ACTION_DOWN){
            ui.layer.removeCallbacks(tap);
            gesture.tune(speed(),ui.prefs.getInt("padAccel",100));
            gesture.down(e.getX(),e.getY(),time,physical!=0);
            if(gesture.pendingDrag())ui.layer.postDelayed(hold,145);
        }else if(a==MotionEvent.ACTION_POINTER_DOWN){
            gesture.pair(e.getX(),e.getY(),e.getX(1),e.getY(1),time);
        }else if(a==MotionEvent.ACTION_POINTER_UP){
            gesture.two(e.getX(),e.getY(),e.getX(1),e.getY(1));
            int remaining=1-e.getActionIndex();
            gesture.lift(e.getX(remaining),e.getY(remaining));
        }else if(a==MotionEvent.ACTION_MOVE && count==2){
            gesture.two(e.getX(),e.getY(),e.getX(1),e.getY(1));
        }else if(a==MotionEvent.ACTION_MOVE){
            for(int i=0;i<e.getHistorySize();i++)
                gesture.one(e.getHistoricalX(i),e.getHistoricalY(i),e.getHistoricalEventTime(i));
            gesture.one(e.getX(),e.getY(),time);
        }else if(a==MotionEvent.ACTION_UP){
            gesture.up(e.getX(),e.getY(),time);
            if(gesture.pendingTap())ui.layer.postDelayed(tap,tapWindow);
        }
        return true;
    }
    private float[] anchor(int id,int width,int size){
        int i=id-1,base=ui.unit*scale()/100,step=base+Math.max(2,base/12);
        float right=ui.deck.w-(ui.prefs.getBoolean("left",false)?3.95f:2.1f)*ui.unit;
        float px=right-base-(i<3?3-i:0)*step,py=ui.deck.h-3.8f*ui.unit-base-(i==3?step:0);
        if(id==6){px=right-5*step-width;py=(ui.deck.h-size)*.5f;}
        return new float[]{ui.prefs.getFloat("mx"+id,Math.max(0,Math.min(1,px/Math.max(1,ui.deck.w-width)))),
            ui.prefs.getFloat("my"+id,Math.max(0,Math.min(1,py/Math.max(1,ui.deck.h-size))))};
    }
    void place(View v,int id,int width,int size){
        int w=Math.max(1,ui.deck.w-width),h=Math.max(1,ui.deck.h-size);
        ui.layer.addView(v,new FrameLayout.LayoutParams(width,size,Gravity.LEFT|Gravity.TOP));
        float[] point=anchor(id,width,size);
        v.setTranslationX(w*point[0]);v.setTranslationY(h*point[1]);
        if(ui.deck.editing)ui.editable(v,()->customize(id),
            (x,y)->ui.prefs.edit().putFloat("mx"+id,x).putFloat("my"+id,y).apply());
    }
    void draw(){
        cursor=null;
        if(ui.deck.w<=0||ui.deck.h<=0)return;
        if(!active()){if(relative())cursor();return;}
        int baseUnit=ui.unit*scale()/100;
        if(x<0||y<0)position(ui.deck.w/2f,ui.deck.h/2f);
        wheelSlider(baseUnit);
        int[] bits={1,4,2,0,0};
        // Reserve the right-hand launchers and the two stair keys. Existing
        // user positions remain authoritative in place().
        for(int i=4;i>=0;i--){
            int n=i;Key k=config(i+1);if(!k.visible)continue;
            int h=Math.min(ui.deck.h/3,baseUnit*k.size/100),w=Math.min(ui.deck.w,baseUnit*k.width/100);
            TextView v=ui.button(k.label,h,()->{});ui.style.apply(v,h,k.rgb,false);
            TouchOptions.fit(v,w,h,.43f);v.setContentDescription(Deep.t("鼠标")+Deep.t(labels[i+1]));
            v.setOnTouchListener((key,e)->{
                int a=e.getActionMasked();if(a!=0&&a!=1&&a!=3)return true;
                boolean down=a==0;ui.style.apply(v,h,k.rgb,down);
                if(n<3)mouseKey(bits[n],down);
                else if(down)scroll(n==3?1:-1);
                return true;
            });
            // Fixed anchors prevent resizing or hiding one key from reflowing its siblings.
            place(v,i+1,w,h);
            v.setAlpha(k.alpha/100f);
        }
        if(relative())cursor();
    }
    void cursor(){
        if(!relative())return;
        PointerStyle style=new PointerStyle(ui.prefs,false);
        cursorSize=style.diameter(ui.unit);
        cursor=new View(ui.game){
            @Override protected void onDraw(Canvas c){
                style.draw(c,getWidth()/2f,getHeight()/2f,getWidth(),buttons!=0,255);
            }
        };
        cursor.setAlpha(style.alpha/100f);
        cursor.setContentDescription(Deep.t("虚拟鼠标光标"));
        cursor.setElevation(ui.unit);ui.layer.addView(cursor,new FrameLayout.LayoutParams(cursorSize,cursorSize,Gravity.LEFT|Gravity.TOP));
        position(x<0?ui.layer.getWidth()/2f:x,y<0?ui.layer.getHeight()/2f:y);
    }
}
