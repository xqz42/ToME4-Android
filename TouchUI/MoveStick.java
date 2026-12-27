package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Optional eight-way map movement control. */
final class MoveStick {
    final Controls ui;
    private View view;
    private float knobX, knobY;
    private boolean tracking, moved, multi;
    private int direction = -1;
    private long generation;
    private Runnable repeat;
    private int radius, diameter;
    private Config config;

    private static final class Config {
        boolean grid;
        float x = .018f, y = .815f;
        int size = 100, alpha = 76, interval = 280, dead = 22;
        int[] colors = {-1,-1,-1,-1};
        String pack() {
            try {
                JSONObject j = new JSONObject().put("mode", grid?"grid":"stick").put("x", x).put("y", y)
                    .put("size", size).put("alpha", alpha).put("interval", interval).put("dead", dead);
                boolean custom=false;
                JSONArray a=new JSONArray();
                for(int color:colors){a.put(color);custom|=color>=0;}
                if(custom)j.put("colors",a);
                return j.toString();
            } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
        }
    }

    MoveStick(Controls controls) { ui = controls; }

    private String key() { return "move-" + ui.deck.slot; }

    private Config defaults(){
        Config c=new Config();
        if(ui.prefs.getBoolean("left",false))c.x=1-c.x;
        return c;
    }
    private Config read() {
        String raw = ui.prefs.getString(key(), null);
        if (raw == null) return defaults();
        try {
            validate(raw);
            JSONObject j = new JSONObject(raw);
            Config c = new Config();c.grid="grid".equals(j.getString("mode"));
            c.x = (float)j.getDouble("x"); c.y = (float)j.getDouble("y");
            c.size = j.getInt("size"); c.alpha = j.getInt("alpha");
            c.interval = j.getInt("interval"); c.dead = j.getInt("dead");
            if(j.has("colors")){JSONArray a=j.getJSONArray("colors");for(int i=0;i<4;i++)c.colors[i]=a.getInt(i);}
            return c;
        } catch (Exception invalid) {
            android.util.Log.w("ToME","Invalid movement profile "+key(),invalid);
            return defaults();
        }
    }

    static void validate(String raw) throws Exception {
        JSONObject j = new JSONObject(raw);
        Vault.require((j.length() == 7 || j.length() == 8) && j.has("mode") && j.has("x") && j.has("y")
            && j.has("size") && j.has("alpha") && j.has("interval") && j.has("dead"), Deep.t("移动控件配置字段无效"));
        Vault.require(j.length()==7||j.has("colors"),Deep.t("移动控件颜色缺失"));
        String mode = j.getString("mode");
        Vault.require(mode.equals("stick") || mode.equals("grid"), Deep.t("移动控件模式无效"));
        Object xv=j.get("x"), yv=j.get("y");
        Vault.require(xv instanceof Number && yv instanceof Number, Deep.t("移动控件位置类型无效"));
        double x = ((Number)xv).doubleValue(), y = ((Number)yv).doubleValue();
        Vault.require(Double.isFinite(x) && Double.isFinite(y) && x >= 0 && x <= 1 && y >= 0 && y <= 1, Deep.t("移动控件位置无效"));
        int size=integer(j,"size"), alpha=integer(j,"alpha"), interval=integer(j,"interval"), dead=integer(j,"dead");
        Vault.require(size >= 60 && size <= 180 && alpha >= 20 && alpha <= 100
            && interval >= 120 && interval <= 900 && dead >= 8 && dead <= 45, Deep.t("移动控件参数无效"));
        if(j.has("colors")){
            JSONArray colors=j.getJSONArray("colors");
            Vault.require(colors.length()==4,Deep.t("摇杆颜色数量无效"));
            for(int i=0;i<4;i++){
                Object value=colors.get(i);
                Vault.require(value instanceof Number,Deep.t("摇杆颜色类型无效"));
                double color=((Number)value).doubleValue();
                Vault.require(Double.isFinite(color)&&color==Math.rint(color)&&color>=-1&&color<=0xffffff,Deep.t("摇杆颜色无效"));
            }
        }
    }

    private static int integer(JSONObject j,String key)throws Exception{
        Object value=j.get(key);
        Vault.require(value instanceof Number, Deep.t("移动控件参数类型无效"));
        double n=((Number)value).doubleValue();
        Vault.require(Double.isFinite(n)&&n==Math.rint(n)&&n>=Integer.MIN_VALUE&&n<=Integer.MAX_VALUE,Deep.t("移动控件参数格式无效"));
        return (int)n;
    }

    boolean tracking() { return tracking; }
    boolean grid(){return read().grid;}
    String modeName(){return Deep.t(grid()?"方向键":"摇杆");}
    private String tr(String zh,String en,String es){int c=new MenuLanguage(ui.game).column();return c<0?zh:c==0?en:es;}
    void choose(boolean grid){
        stop();
        Config c=read();
        Deck d=ui.deck;
        d.measure();
        if(!d.editing)d.load();
        int unit=Math.max(1,ui.unit*ui.style.vals[6]/100);
        int span=Math.min(Math.min(d.w,d.h),Math.round(3f*ui.unit*c.size/100));
        float left=d.w,top=d.h,right=0,bottom=0;
        java.util.List<Deck.Item> arrows=new java.util.ArrayList<>();
        for(Deck.Item item:d.items)if(item.group==1)arrows.add(item);
        if(grid&&arrows.isEmpty()){
            if(d.items.size()>4096-9){ui.note(Deep.t("面板空间不足"));return;}
            d.addDirections();
            for(Deck.Item item:d.items)if(item.group==1)arrows.add(item);
        }
        for(Deck.Item item:arrows){
            int w=Math.min(d.w,unit*item.width/100),h=Math.min(d.h,unit*item.size/100);
            float x=item.x*(d.w-w),y=item.y*(d.h-h);
            left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x+w);bottom=Math.max(bottom,y+h);
        }
        if(!arrows.isEmpty()&&grid&&!c.grid){
            float dx=c.x*(d.w-span)+span/2f-(left+right)/2f;
            float dy=c.y*(d.h-span)+span/2f-(top+bottom)/2f;
            dx=Math.max(-left,Math.min(d.w-right,dx));dy=Math.max(-top,Math.min(d.h-bottom,dy));
            for(Deck.Item item:arrows){
                item.x=d.clamp(item.x+dx/d.spaceX(unit*item.width/100));
                item.y=d.clamp(item.y+dy/d.spaceY(unit*item.size/100));
            }
        }else if(!arrows.isEmpty()&&!grid&&c.grid){
            c.x=d.clamp((left+right-span)/2f/d.spaceX(span));
            c.y=d.clamp((top+bottom-span)/2f/d.spaceY(span));
        }
        c.grid=grid;
        android.content.SharedPreferences.Editor e=ui.prefs.edit().putString(key(),c.pack()).putBoolean("pad",true);
        if(!d.editing&&!arrows.isEmpty()){
            if(!ui.prefs.contains(d.id())&&!ui.prefs.contains(ui.strips.key()))ui.strips.ensureSkills();
            JSONArray items=new JSONArray();for(Deck.Item item:d.items)items.put(item.pack());
            e.putString(d.id(),items.toString()).putBoolean("gridDefined",true);
        }
        e.apply();ui.render();
    }
    /** Recover a movement control without opening another screen. Keep the
     * recovered hit targets inside the measured game area. */
    void recoverCenter(boolean grid){
        stop();Deck d=ui.deck;d.measure();if(!d.editing)d.load();
        Config c=read();c.grid=grid;c.x=.5f;c.y=.5f;
        if(grid){
            java.util.ArrayList<Deck.Item> arrows=new java.util.ArrayList<>();
            for(Deck.Item item:d.items)if(item.group==1){item.hidden=false;arrows.add(item);}
            if(arrows.isEmpty()){if(d.items.size()>4087){ui.note(Deep.t("面板空间不足"));return;}d.addDirections();for(Deck.Item item:d.items)if(item.group==1)arrows.add(item);}
            float left=d.w,top=d.h,right=0,bottom=0;
            int unit=Math.max(1,ui.unit*ui.style.vals[6]/100);
            for(Deck.Item item:arrows){int iw=Math.min(d.w,unit*item.width/100),ih=Math.min(d.h,unit*item.size/100);float x=item.x*(d.w-iw),y=item.y*(d.h-ih);left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x+iw);bottom=Math.max(bottom,y+ih);}
            float dx=d.w/2f-(left+right)/2f,dy=d.h/2f-(top+bottom)/2f;
            dx=Math.max(-left,Math.min(d.w-right,dx));dy=Math.max(-top,Math.min(d.h-bottom,dy));
            for(Deck.Item item:arrows){int iw=Math.max(1,unit*item.width/100),ih=Math.max(1,unit*item.size/100);item.x=d.clamp(item.x+dx/d.spaceX(iw));item.y=d.clamp(item.y+dy/d.spaceY(ih));}
            JSONArray items=new JSONArray();for(Deck.Item item:d.items)items.put(item.pack());
            ui.prefs.edit().putString(d.id(),items.toString()).putBoolean("gridDefined",true).putString(key(),c.pack()).putBoolean("pad",true).apply();
        }else ui.prefs.edit().putString(key(),c.pack()).putBoolean("pad",true).apply();
        ui.render();
    }
    void modes(){
        boolean g=grid();
        new AlertDialog.Builder(ui.game).setTitle(Deep.t("移动方式")+" · "+modeName())
            .setItems(new String[]{Deep.t(g?"切换为摇杆":"切换为方向键"),Deep.t(g?"调整方向键":"调整摇杆"),
                Deep.t(ui.prefs.getBoolean("pad",true)?"隐藏移动控件":"显示移动控件")},(d,n)->{
                if(n==0)choose(!g);
                else if(n==2)ui.toggle("pad");
                else if(g){ui.deck.begin();ui.deck.keyList(1,Deep.t("方向键"));}
                else menu();
            }).setNegativeButton(Deep.t("关闭"),null).show();
    }
    String snapshot() { return read().pack(); }

    private void save() { ui.prefs.edit().putString(key(), config.pack()).apply(); }

    void draw() {
        stop();
        if (ui.deck.w <= 0 || ui.deck.h <= 0 || ui.prefs.getBoolean("hidden", false)) return;
        config = read();
        radius = Math.max(1,Math.min(Math.min(ui.deck.w,ui.deck.h)/2, Math.round(ui.unit*1.5f*config.size/100)));
        diameter = radius * 2;
        Pad pad = new Pad();
        ui.layer.addView(pad, new FrameLayout.LayoutParams(diameter, diameter, Gravity.LEFT | Gravity.TOP));
        float maxX = Math.max(0, ui.deck.w - diameter), maxY = Math.max(0, ui.deck.h - diameter);
        pad.setTranslationX(config.x * maxX); pad.setTranslationY(config.y * maxY);
        pad.setAlpha(config.alpha/100f);
        if(ui.deck.editing)ui.editable(pad,this::settings,(x,y)->{config.x=x;config.y=y;save();});
        else pad.setOnTouchListener(this::touch);
        view=pad;
    }

    private boolean touch(View v, MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            stop(); tracking = true; multi = false; moved = false; direction = -1;
            track(e);
            v.invalidate(); return true;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) { multi = true; stop(); tracking = false; return true; }
        if (!tracking) return action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_UP;
        if (action == MotionEvent.ACTION_MOVE) {
            if (e.getPointerCount() != 1) { multi = true; stop(); tracking = false; return true; }
            track(e);
            v.invalidate(); return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (!multi && direction >= 0) {
                if (direction == CENTER && !moved) { stop(); send(93); }
                else stop();
            }
            tracking = false; knobX = knobY = 0; direction = -1; v.invalidate(); return true;
        }
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_OUTSIDE || action == MotionEvent.ACTION_POINTER_UP) {
            stop(); return true;
        }
        return true;
    }

    private static final int CENTER=8;
    private void track(MotionEvent e) {
        knobX=e.getX()-radius;knobY=e.getY()-radius;
        float dist=(float)Math.hypot(knobX,knobY),limit=radius*.72f;
        if(dist>=radius*config.dead/100f)moved=true;
        if(dist>limit){knobX*=limit/dist;knobY*=limit/dist;}
        updateDirection(knobX,knobY);
    }
    private void updateDirection(float x, float y) {
        double dist = Math.hypot(x, y), deadzone = radius * config.dead / 100f;
        if (dist < deadzone) { direction = CENTER; stopRepeating(); return; }
        double angle = Math.atan2(x, -y);
        int sector = (int)Math.round(angle / (Math.PI / 4));
        int candidate = ((sector % 8) + 8) % 8;
        if (direction >= 0 && direction != CENTER) {
            double oldCenter = direction * Math.PI / 4;
            double diff = Math.atan2(Math.sin(angle-oldCenter), Math.cos(angle-oldCenter));
            if (Math.abs(diff) < Math.PI / 8 + .075) candidate = direction;
        }
        if (candidate != direction) { direction = candidate; beginMove(candidate); }
    }

    private static final int[] SCANCODES = {96,97,94,91,90,89,92,95}; // N, NE, E, SE, S, SW, W, NW
    private void beginMove(int dir) {
        stopRepeating();
        int code = SCANCODES[dir];
        if (!send(code)) return;
        final long token = ++generation;
        repeat = new Runnable() { public void run() {
            if (token != generation || !tracking || multi || direction != dir || view == null || !view.hasWindowFocus()) return;
            if (!send(code)) { stop(); return; }
            ui.layer.postDelayed(this, config.interval);
        }};
        ui.layer.postDelayed(repeat, config.interval);
    }
    private boolean send(int scancode) {
        if (!Game.move(scancode)) { stop(); return false; }
        return true;
    }
    private void stopRepeating() { generation++; if (repeat != null) ui.layer.removeCallbacks(repeat); repeat = null; }
    void stop() {
        stopRepeating(); tracking = false; direction = -1; knobX = knobY = 0;
        if(view!=null){view.invalidate();if(!view.isAttachedToWindow())view=null;}
    }

    void menu(){
        config=read();stop();settings();
    }

    private void settings() {
        Config draft=read();
        LinearLayout body = ui.style.body();
        ui.deck.slider(body, Deep.t("摇杆大小"), 60, 180, draft.size, n -> draft.size=n);
        ui.deck.slider(body, Deep.t("不透明度"), 20, 100, draft.alpha, n -> draft.alpha=n);
        ui.deck.slider(body, Deep.t("连续移动间隔"), 120, 900, draft.interval, n -> draft.interval=n);
        ui.deck.slider(body, Deep.t("死区"), 8, 45, draft.dead, n -> draft.dead=n);
        ui.deck.position(body,draft.x,draft.y,(x,y)->{draft.x=x;draft.y=y;});
        android.widget.CheckBox show=new android.widget.CheckBox(ui.game);
        show.setText(Deep.t("显示移动控件"));show.setChecked(ui.prefs.getBoolean("pad",true));body.addView(show);
        ui.style.colors(body,draft.colors,4,()->{},new String[]{Deep.t("摇杆底色"),Deep.t("外圈颜色"),Deep.t("方向标记"),Deep.t("摇杆头")});
        ScrollView scroll = new ScrollView(ui.game); scroll.addView(body);
        new AlertDialog.Builder(ui.game).setTitle(Deep.t("移动摇杆 · ")+ui.deck.name(ui.deck.slot)).setView(scroll)
            .setNegativeButton(Deep.t("取消"), null)
            .setNeutralButton(Deep.t("恢复默认"),(d,n)->{Config c=defaults();c.grid=draft.grid;ui.prefs.edit().putString(key(),c.pack()).apply();ui.render();})
            .setPositiveButton(Deep.t("应用"),(d,n)->{
                ui.prefs.edit().putString(key(),draft.pack()).putBoolean("pad",show.isChecked()).apply();ui.render();
            }).show();
    }

    private final class Pad extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Pad() { super(ui.game); setContentDescription(Deep.t("角色移动摇杆"));setFocusable(true); }
        protected void onDraw(Canvas c) {
            super.onDraw(c); float r=radius, mid=r;
            int[] palette=ui.style.vals;
            int fill=config.colors[0]<0?palette[0]:config.colors[0];
            int edge=config.colors[1]<0?palette[1]:config.colors[1];
            int mark=config.colors[2]<0?palette[2]:config.colors[2];
            int head=config.colors[3]<0?palette[3]:config.colors[3];
            p.setStyle(Paint.Style.FILL); p.setColor(0xca000000|fill); c.drawCircle(mid,mid,r*.96f,p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(2,ui.unit*.055f)); p.setColor(0xff000000|edge); c.drawCircle(mid,mid,r*.96f,p);
            p.setStrokeWidth(Math.max(1,ui.unit*.025f)); p.setColor(0xb3000000|mark);
            for(int i=0;i<8;i++) { double a=i*Math.PI/4; float inner=r*.73f,outer=r*.86f;
                c.drawLine(mid+(float)Math.sin(a)*inner,mid-(float)Math.cos(a)*inner,mid+(float)Math.sin(a)*outer,mid-(float)Math.cos(a)*outer,p); }
            p.setStyle(Paint.Style.FILL); p.setColor(0x2affffff); c.drawCircle(mid,mid,r*.35f,p);
            float kx=mid+knobX,ky=mid+knobY;
            p.setColor(0x885b5140); c.drawCircle(kx+ui.unit*.025f,ky+ui.unit*.035f,r*.23f,p);
            p.setColor(0xff000000|head); c.drawCircle(kx,ky,r*.22f,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,ui.unit*.035f));p.setColor(0xff000000|mark);c.drawCircle(kx,ky,r*.22f,p);
        }
        public void onWindowFocusChanged(boolean hasWindowFocus) { super.onWindowFocusChanged(hasWindowFocus); if(!hasWindowFocus)stop(); }
        protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
    }
}
