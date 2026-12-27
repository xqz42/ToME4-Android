package org.tome.mobilelab;
import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Color;
import android.util.TypedValue;
import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import org.libsdl.app.SDLActivity;

final class Controls {
    final Game game;
    final Deck deck;
    final SkillIcons icons=new SkillIcons(this);
    final CornerWindows corners=new CornerWindows(this);
    final PlayerWindow player=new PlayerWindow(this);
    final MousePad pointer;
    final MoveStick movement;
    final Strips strips;
    final Appearance style;
    final Transfer transfer;
    final TouchOptions options;
    final HudSettings hud;
    Board board;
    final FrameLayout layer;
    private final IdentityHashMap<View,ControlAvoidance.Offset> cutoutOffsets=new IdentityHashMap<>();
    final View canvas;
    final PanelPrefs prefs;
    final int unit;
    float sx,sy,distance,cx,cy,wheel;
    final MapGesture mapGesture=new MapGesture();
    boolean mapPair,abortedPair;
    boolean dragging,held,multi,touchActive;
    int firstPointer;
    static void key(int code){SDLActivity.onNativeKeyDown(code);SDLActivity.onNativeKeyUp(code);}
    void mouse(int state,int action,float x,float y){
        // The overlay is in physical pixels. SDL consumes buffer coordinates,
        // except for wheel events whose x/y are relative notches.
        if(action!=MotionEvent.ACTION_SCROLL){
            android.graphics.Rect frame=game.renderFrame();
            x=DisplayPlan.coordinate(x,layer.getWidth(),frame.width());
            y=DisplayPlan.coordinate(y,layer.getHeight(),frame.height());
        }
        SDLActivity.onNativeMouse(state,action,x,y,false);
    }
    void click(int button,float x,float y){
        mouse(button,0,x,y);mouse(0,1,x,y);
    }
    private int directMode;
    // UI thread only. Draw in the same local coordinates as the finger,
    // outside the view hierarchy used for input, layouts and panel backups.
    private GroundRing groundMark;
    private View coveredCursor;
    private int groundX,groundY;
    private long groundUntil;
    private final Runnable eraseMark=this::clearGroundMark;
    private void clearGroundMark(){
        groundUntil=0;
        if(coveredCursor!=null){
            coveredCursor.setVisibility(View.VISIBLE);
            coveredCursor=null;
        }
        if(groundMark!=null){
            canvas.removeCallbacks(eraseMark);
            canvas.getOverlay().remove(groundMark);
            groundMark=null;
        }
    }
    void showGroundMark(){
        long remaining=groundUntil-android.os.SystemClock.uptimeMillis();
        if(remaining<=0||!canvas.isShown())return;
        clearGroundMark();
        groundMark=new GroundRing(this);
        if(groundMark.duration()==0){groundMark=null;return;}
        groundMark.center(unit,groundX,groundY);
        // A direct tap also moves the optional mouse. Show one indicator
        // at the target, and leave the actual SDL position untouched.
        if(!pointer.relative()&&pointer.cursor!=null&&pointer.cursor.getVisibility()==View.VISIBLE
                &&Math.abs(pointer.x-groundX)<=1&&Math.abs(pointer.y-groundY)<=1){
            coveredCursor=pointer.cursor;
            coveredCursor.setVisibility(View.INVISIBLE);
        }
        canvas.getOverlay().add(groundMark);
        canvas.postDelayed(eraseMark,Math.min(remaining,groundMark.duration()));
    }
    private void release(float x,float y,boolean cancelled){
        if(directMode==0){mouse(0,1,x,y);return;}
        if(!cancelled&&directMode==1){
            groundX=Math.round(x);groundY=Math.round(y);
            groundUntil=android.os.SystemClock.uptimeMillis()+1800;
        }
        Game.fingerRelease(cancelled?3:directMode);
        try{mouse(0,1,x,y);}finally{Game.fingerRelease(0);}
    }
    final Runnable hold=()->{held=true;click(2,sx,sy);};
    private Runnable mapTap;
    private float mapX,mapY;
    private boolean secondMapTap;
    void clearMapTap(){
        if(mapTap!=null)layer.removeCallbacks(mapTap);
        mapTap=null;secondMapTap=false;
    }
    boolean mapReady(float x,float y){
        return !deck.editing && !inBag && !inClassic && !pointer.relative() &&
            corners.onMap(x,y) && Game.camera(0,0,0,0,1,false);
    }
    void tapMap(float x,float y){
        if(secondMapTap){
            clearMapTap();clearGroundMark();Game.shortcut(43,0);return;
        }
        mapX=x;mapY=y;
        mapTap=()->{
            mapTap=null;
            if(mapReady(x,y)&&game.hasWindowFocus()){
                mouse(1,0,x,y);release(x,y,false);
            }
        };
        layer.postDelayed(mapTap,ViewConfiguration.getDoubleTapTimeout());
    }
    void cancelCanvas(){
        clearMapTap();
        clearGroundMark();
        Game.fingerRelease(-1);
        layer.removeCallbacks(hold);
        if(dragging)release(pointer.x,pointer.y,true);
        dragging=false;held=false;multi=false;touchActive=false;distance=wheel=0;
        pointer.cancelGesture();
    }
    void cancelInput(){
        cancelCanvas();
        pointer.stop();movement.stop();
    }
    void pair(MotionEvent e,int a,int b){
        cx=(e.getX(a)+e.getX(b))*.5f;cy=(e.getY(a)+e.getY(b))*.5f;
        distance=(float)Math.hypot(e.getX(a)-e.getX(b),e.getY(a)-e.getY(b));
    }
    void beginPair(MotionEvent e,int a,int b){
        Game.fingerRelease(-1);
        pair(e,a,b);
        wheel=0;abortedPair=false;
        // A stationary camera sample reads the map-ready flag without
        // enqueuing input. Do not switch to wheel events mid-gesture.
        mapPair=Game.camera(0,0,0,0,1,false);
        mapGesture.begin(cx,cy,distance,game.getResources().getDisplayMetrics().density,
                prefs.getInt("pinchSpeed",MapGesture.SPEED),
                prefs.getInt("pinchThreshold",MapGesture.THRESHOLD));
    }
    void transform(View view,MotionEvent e){
        if(abortedPair)return;
        float oldX=cx,oldY=cy;
        pair(e,0,1);
        float width=view.getWidth(),height=view.getHeight();
        if(width<=0||height<=0)return;
        // Pan and pinch share a focal point. Never convert the map path to
        // button presses or whole tiles. Only list scrolling uses detents.
        if(mapPair){
            float scale=mapGesture.scale(cx,cy,distance);
            abortedPair=!Game.camera(oldX/width,oldY/height,cx/width,cy/height,scale,false);
        }else{
            if(Game.camera(0,0,0,0,1,false)){abortedPair=true;return;}
            wheel+=cy-oldY;
            float step=Math.max(12,unit*.42f);
            int notches=(int)(wheel/step);
            if(notches!=0){pointer.position(cx,cy);pointer.scroll(notches);wheel-=step*notches;}
        }
    }
    boolean touch(View v,MotionEvent e){
        if(deck.editing)return true;
        float x=e.getX(),y=e.getY();
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){
            if(e.getPointerId(0)!=firstPointer && pointer.physical==0)return true;
            touchActive=true;bagScrolling=false;bagY=y;
        }
        else if(!touchActive)return true;
        if(pointer.relative()){
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)touchActive=false;
            return pointer.touch(e);
        }
        if(pointer.buttons!=0){cancelCanvas();return true;}
        if(bagScrolling){
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){bagScrolling=false;touchActive=false;}
            else if(a==MotionEvent.ACTION_MOVE){
                float step=Math.max(14,unit*.42f);
                int lines=(int)((y-bagY)/step);
                if(lines!=0){pointer.position(sx,sy);pointer.scroll(lines);bagY+=step*lines;}
            }
            return true;
        }
        if(inBag && a==MotionEvent.ACTION_MOVE && !multi && !held && !dragging &&
           sx>v.getWidth()*.30f && Math.abs(y-sy)>unit*.14f && Math.abs(y-sy)>Math.abs(x-sx)){
            layer.removeCallbacks(hold);bagScrolling=true;pointer.position(sx,sy);
            pointer.scroll(y>sy?1:-1);bagY=y;return true;
        }
        if(a==0||(!multi&&a==2)||(!multi&&a==1&&!held))pointer.position(x,y);
        if(a==0){
            directMode=e.isFromSource(InputDevice.SOURCE_MOUSE)?0:prefs.getInt("groundTap",1);
            if(mapTap!=null){
                boolean twice=mapReady(x,y)&&Math.hypot(x-mapX,y-mapY)<=ViewConfiguration.get(game).getScaledDoubleTapSlop();
                clearMapTap();secondMapTap=twice;
            }else secondMapTap=false;
            sx=x;sy=y;multi=held=dragging=false;
            mouse(0,2,x,y);layer.postDelayed(hold,480);
        }else if(a==MotionEvent.ACTION_POINTER_DOWN){
            layer.removeCallbacks(hold);
            if(dragging)release(x,y,true);
            multi=true;dragging=false;wheel=0;
            if(e.getPointerCount()==2)beginPair(e,0,1);
        }else if(a==MotionEvent.ACTION_POINTER_UP&&multi){
            if(e.getPointerCount()==2)transform(v,e);
            if(e.getPointerCount()==3){
                int lifted=e.getActionIndex();
                beginPair(e,lifted==0?1:0,lifted==2?1:2);
            }
            wheel=0;
        }else if(a==2 && multi && e.getPointerCount()==2){
            transform(v,e);
        }else if(a==2&&!multi&&!held){
            if(!dragging && Math.hypot(x-sx,y-sy)>unit*.14){
                layer.removeCallbacks(hold);dragging=true;mouse(1,0,sx,sy);
            }
            if(dragging)mouse(1,2,x,y);
        }else if(a==1||a==3){
            layer.removeCallbacks(hold);
            if(dragging)release(x,y,true);
            else if(a==1&&!multi&&!held){
                if(!e.isFromSource(InputDevice.SOURCE_MOUSE)&&mapReady(sx,sy)&&corners.onMap(x,y))tapMap(x,y);
                else{mouse(1,0,x,y);release(x,y,false);}
            }
            dragging=false;multi=false;touchActive=false;wheel=0;
        }
        return true;
    }
    Controls(Game g,ViewGroup parent,View surface){
        game=g;prefs=new PanelPrefs(g.getSharedPreferences("ui",0));
        layer=new FrameLayout(g){
            boolean cancelledStick;
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);
                if(canvas!=null && canvas.getParent()==this)canvas.layout(0,0,r-l,b-t);
            }
            @Override public boolean dispatchTouchEvent(MotionEvent e){
                int a=e.getActionMasked();
                if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN||a==MotionEvent.ACTION_CANCEL)
                    clearGroundMark();
                if(a==MotionEvent.ACTION_DOWN){cancelledStick=false;firstPointer=e.getPointerId(0);}
                if(cancelledStick)return true;
                if((a==MotionEvent.ACTION_POINTER_DOWN && touchActive)||
                   (a==MotionEvent.ACTION_DOWN && pointer.gesture.pendingTap())){
                    int second=e.getActionIndex();
                    float x=e.getX(second),y=e.getY(second);
                    for(int i=getChildCount()-1;i>=0;i--){
                        View control=getChildAt(i);
                        if(control==canvas||control==pointer.cursor||player.isPane(control)||corners.owns(control)||control.getVisibility()!=View.VISIBLE)continue;
                        float left=control.getX(),top=control.getY();
                        if(x>=left&&x<left+control.getWidth()&&y>=top&&y<top+control.getHeight()){
                            cancelCanvas();
                            break;
                        }
                    }
                }
                // Split motion events would otherwise let a second finger
                // press another control while the first still auto-walks.
                if(a==MotionEvent.ACTION_POINTER_DOWN && movement.tracking()){
                    cancelledStick=true;
                    MotionEvent cancel=MotionEvent.obtain(e);
                    try{
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                    }finally{cancel.recycle();movement.stop();}
                    return true;
                }
                return super.dispatchTouchEvent(e);
            }
        };
        canvas=new View(g);
        canvas.setOnTouchListener(this::touch);
        parent.addView(layer,-1,-1);
        unit=Math.round(Math.min(g.getResources().getDisplayMetrics().density*46,g.getResources().getDisplayMetrics().heightPixels/11f));
        strips=new Strips(this);pointer=new MousePad(this);deck=new Deck(this);style=new Appearance(this);transfer=new Transfer(this);
        movement=new MoveStick(this);options=new TouchOptions(this);
        hud=new HudSettings(this);
        layer.setMotionEventSplittingEnabled(true);
        layer.setOnTouchListener((v,e)->true);
        layer.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            applyCutoutAvoidance(layer.getRootWindowInsets());
            if((r-l!=or-ol||b-t!=ob-ot)&&board==null)layer.post(()->{if(board==null)render();});
        });
        layer.setOnApplyWindowInsetsListener((v,i)->{
            // Immersive transient bars must never inset the whole touch layer:
            // the SDL surface and controls share the same full-window coords.
            // Re-layout only when Android reports fresh insets (resume/cutout).
            v.setPadding(0,0,0,0);v.post(()->applyCutoutAvoidance(i));return i;
        });
        render();
    }
    private void applyCutoutAvoidance(WindowInsets insets){
        if(insets==null||android.os.Build.VERSION.SDK_INT<28)return;
        android.view.DisplayCutout cut=insets.getDisplayCutout();
        int[] root={0,0};layer.getLocationOnScreen(root);int rootX=root[0],rootY=root[1];
        android.graphics.Rect safe=new android.graphics.Rect(rootX,rootY,rootX+layer.getWidth(),rootY+layer.getHeight());
        for(int n=0;n<layer.getChildCount();n++){
            View child=layer.getChildAt(n);
            if(child==canvas||child.getWidth()<=0||child.getHeight()<=0)continue;
            ControlAvoidance.Offset old=cutoutOffsets.remove(child);
            if(old!=null){child.setTranslationX(child.getTranslationX()-old.x);child.setTranslationY(child.getTranslationY()-old.y);}
            if(cut==null)continue;
            int[] p={0,0};child.getLocationOnScreen(p);
            int l=p[0],t=p[1],r=l+child.getWidth(),b=t+child.getHeight();
            int dx=0,dy=0;
            for(android.graphics.Rect local:cut.getBoundingRects()){
                android.graphics.Rect obstruction=new android.graphics.Rect(local);obstruction.offset(rootX,rootY);
                ControlAvoidance.Offset move=ControlAvoidance.move(l+dx,t+dy,r+dx,b+dy,
                    obstruction.left,obstruction.top,obstruction.right,obstruction.bottom,
                    safe.left,safe.top,safe.right,safe.bottom);
                dx+=move.x;dy+=move.y;
            }
            if(dx!=0||dy!=0){
                child.setTranslationX(child.getTranslationX()+dx);child.setTranslationY(child.getTranslationY()+dy);
                cutoutOffsets.put(child,new ControlAvoidance.Offset(dx,dy));
            }
        }
    }
    TextView button(String label,int size,Runnable action){
        return button(label,size,action,0);
    }
    TextView button(String label,int size,Runnable action,int digit){
        TextView b=digit==0?new TextView(game):icons.new Key(digit);
        b.setText(label);b.setGravity(Gravity.CENTER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX,size*(label.length()==1?.46f:.28f));
        b.setTextColor(0xffffe4ad);b.setAlpha(prefs.getInt("opacity",83)/100f);
        GradientDrawable bg=new GradientDrawable(); bg.setColor(0xee102431);
        bg.setStroke(2,0xffba9451);bg.setCornerRadius(size*.26f);b.setBackground(bg);
        b.setOnClickListener(v->action.run());b.setSoundEffectsEnabled(false);return b;
    }
    void add(View v,int gravity,int w,int h,int bottom){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,h,gravity);
        p.setMargins(unit/5,unit/5,unit/5,bottom);layer.addView(v,p);
    }
    GradientDrawable shape(int fill,int edge,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(radius);bg.setColor(fill);bg.setStroke(2,edge);return bg;
    }
    void note(String s){Toast.makeText(game,s,Toast.LENGTH_SHORT).show();}
    boolean back(){
        if(board!=null){Board.Pick pick=board.pick;board.close();if(pick!=null)pick.accept(-1,0,false);return true;}
        if(deck.editing){deck.cancel();return true;}
        return false;
    }
    MobileSheet sheet;
    boolean inClassic;
    boolean inBag,bagScrolling;
    float bagY;
    int pendingSheet;
    int sheetSize(String key,int base){
        int percent=game.getSharedPreferences("sheet_colors",0).getInt(key,100);
        float density=game.getResources().getDisplayMetrics().density;
        float scale=Math.min(density,Math.min(layer.getHeight()/380f,layer.getWidth()/700f));
        return Math.max(1,Math.round(base*scale*percent/100f));
    }
    int tabHeight(){return Math.min(layer.getWidth()/13,sheetSize("header",41));}
    int toolWidth(){return Math.min(layer.getWidth()*14/100,tabHeight()*4);}
    int tabWidth(){return Math.min(layer.getWidth()*27/100,Math.max(layer.getWidth()*26/100,tabHeight()*7));}
    LinearLayout pageTabs(android.util.SparseArray<Runnable> actions){
        LinearLayout bar=new LinearLayout(game);
        String[] names=MobileSheet.title(this).split(" · ");
        int h=tabHeight();
        for(int i=0;i<2;i++){
            TextView v=button(names[i],h,actions.get(i+1));
            v.setAlpha(1);v.setSingleLine();v.setIncludeFontPadding(false);v.setPadding(0,0,0,0);
            v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            v.setTextSize(TypedValue.COMPLEX_UNIT_PX,Math.min(h*.81f,(tabWidth()/2-10)*v.getTextSize()/Math.max(1,v.getPaint().measureText(names[i]))));
            bar.addView(v,new LinearLayout.LayoutParams(0,-1,1));
        }
        return bar;
    }
    void markPage(LinearLayout bar,int page){
        android.content.SharedPreferences colors=game.getSharedPreferences("sheet_colors",0);
        for(int i=0;i<2;i++){
            TextView v=(TextView)bar.getChildAt(i);
            v.setBackground(shape(0xff000000|colors.getInt(i+1==page?"color7":"color1",i+1==page?0x603926:0x102431),0xff000000|colors.getInt("color3",0xba9451),8));
            v.setTextColor(0xff000000|colors.getInt("color4",0xffe4ad));
        }
    }
    void leaveOriginal(int destination,int lang){
                int ticket=Game.sheetRequest(9,destination);
                layer.post(new Runnable(){int tries;
                    public void run(){
                        if(!inClassic)return;
                        byte[] result=Game.sheetRead(ticket);
                        if(result==null && ++tries<60){layer.postDelayed(this,32);return;}
                        if(result!=null && result.length>0)Game.shortcut(41,0);
                        else note(lang<0?"请先关闭当前弹窗":lang==1?"先にダイアログを閉じてください":"Close the current dialog first");
                    }
                });
    }
    void bagTabs(){
        android.util.SparseArray<Runnable> actions=new android.util.SparseArray<>();
        actions.put(1,()->{});
        for(int i=2;i<=2;i++){
            int n=i;actions.put(i,()->{if(pendingSheet==0){pendingSheet=n;Game.shortcut(41,0);}});
        }
        LinearLayout bar=pageTabs(actions);markPage(bar,1);
        int h=tabHeight();
        LinearLayout header=new LinearLayout(game);
        MobileSheet tools=new MobileSheet(this);
        tools.page=1;
        tools.addTools(header,()->Game.shortcut(41,0));
        header.addView(bar,tabWidth(),h);
        layer.addView(header,new FrameLayout.LayoutParams(tabWidth()+toolWidth(),h,Gravity.RIGHT|Gravity.TOP));
    }
    void render(){
        SkillBar.sync(this);
        HudSettings.sync(prefs);
        cancelInput();cutoutOffsets.clear();layer.removeAllViews();board=null;pointer.cursor=null;
        deck.measure();
        layer.addView(canvas,new FrameLayout.LayoutParams(-1,-1));
        if(inBag){
            bagTabs();return;
        }
        if(inClassic){
            int lang=new MenuLanguage(game).column();
            TextView back=button(lang<0?"返回新版":lang==1?"モバイルに戻る":"Back to mobile",unit,()->{
                leaveOriginal(2,lang);
            });
            back.setAlpha(1);back.setSingleLine();
            add(back,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,unit*4,unit,6);
            return;
        }
        if(deck.editing)hud.attach();
        player.attach();corners.attach();
        boolean hidden=prefs.getBoolean("hidden",false);
        TextView eye=button(options.word(hidden?"eyeShow":"eyeHide"),unit,()->toggle("hidden"));
        eye.setContentDescription(Deep.t("显示/隐藏快捷按键"));
        eye.setOnLongClickListener(v->{pointer.toggleMode();return true;});
        options.attach(eye,"eye",unit*style.vals[10]/40);
        if(hidden){
            icons.publish();
            if(pointer.relative())pointer.cursor();
            if(deck.editing)deck.tools();
            return;
        }
        deck.draw();
        if(prefs.getBoolean("pad",true)&&!movement.grid())movement.draw();
        strips.draw();icons.publish();pointer.draw();
        eye.bringToFront();
        TextView center=button(options.word("center"),unit,()->Game.camera(0,0,0,0,1,true));
        center.setContentDescription(Deep.t("视角居中"));
        options.attach(center,"center",unit*style.vals[10]/28);
        TextView toggle=button(options.word("menu"),unit,this::menu);
        toggle.setContentDescription(Deep.t("触控菜单"));
        options.attach(toggle,"menu",0);
        TextView kb=button(options.word("keyboard"),unit,()->{if(board==null)board=new Board(this,null);else board.close();});
        kb.setContentDescription(Deep.t("英文键盘"));
        options.attach(kb,"keyboard",unit*style.vals[10]/80);
        boolean pad=pointer.relative();
        TextView mode=button(options.word(pad?"touchModePad":"touchModeDirect"),unit,pointer::toggleMode);
        mode.setContentDescription(pad?Deep.t("当前为全屏触控板，点击改为直接触屏"):Deep.t("当前为直接触屏，点击改为全屏触控板"));
        if(pad){
            mode.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            mode.setPaintFlags(mode.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        }
        options.attach(mode,"touchMode",-unit*style.vals[10]/80);
        if(deck.editing)deck.tools();
    }
    // Preserve normal taps, including accessibility clicks. Cancel the Android
    // press once a swipe starts, even when the finger returns over the button.
    void fixedTap(View view){
        view.setOnTouchListener(new View.OnTouchListener(){
            final int slop=ViewConfiguration.get(game).getScaledTouchSlop();
            float sx,sy;
            boolean cancelled;
            public boolean onTouch(View v,MotionEvent e){
                int a=e.getActionMasked();
                if(a==MotionEvent.ACTION_DOWN){
                    sx=e.getRawX();sy=e.getRawY();cancelled=false;
                    return false;
                }
                if(cancelled)return true;
                if(a==MotionEvent.ACTION_CANCEL)return false;
                if(e.getPointerCount()==1&&Math.hypot(e.getRawX()-sx,e.getRawY()-sy)<=slop)return false;
                cancelled=true;
                MotionEvent cancel=MotionEvent.obtain(e);
                try{
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(cancel);
                }finally{cancel.recycle();}
                return true;
            }
        });
    }
    interface Position {void set(float x,float y);}
    // Layout mode uses exactly the same views, bounds and paint as gameplay.
    // Replace the action and gesture handlers, including accessibility clicks.
    void editable(View view,Runnable edit,Position position){
        editable(view,view,edit,position);
    }
    // The grip receives input, but its whole strip moves in the draft.
    void editable(View view,View target,Runnable edit,Position position){
        if(!deck.editing)return;
        view.setOnLongClickListener(null);
        view.setLongClickable(false);
        view.setOnClickListener(v->edit.run());
        view.setOnTouchListener(new View.OnTouchListener(){
            float sx,sy,ox,oy;
            boolean drag,cancelled;
            public boolean onTouch(View v,MotionEvent e){
                if(!deck.editing)return true;
                int a=e.getActionMasked();
                if(a==MotionEvent.ACTION_DOWN){
                    sx=e.getRawX();sy=e.getRawY();ox=target.getTranslationX();oy=target.getTranslationY();
                    drag=cancelled=false;return true;
                }
                if(a==MotionEvent.ACTION_CANCEL||e.getPointerCount()>1){
                    cancelled=true;target.setTranslationX(ox);target.setTranslationY(oy);return true;
                }
                if(cancelled)return true;
                int w=Math.max(0,deck.w-target.getWidth()),h=Math.max(0,deck.h-target.getHeight());
                float dx=e.getRawX()-sx,dy=e.getRawY()-sy;
                if(a==MotionEvent.ACTION_MOVE||a==MotionEvent.ACTION_UP){
                    if(!drag&&Math.hypot(dx,dy)>unit*.12f)drag=true;
                    if(drag){
                        target.setTranslationX(Math.min(w,Math.max(0,ox+dx)));
                        target.setTranslationY(Math.min(h,Math.max(0,oy+dy)));
                    }
                    if(a==MotionEvent.ACTION_UP){
                        if(drag)position.set(target.getTranslationX()/Math.max(1,w),target.getTranslationY()/Math.max(1,h));
                        else v.performClick();
                    }
                }
                return true;
            }
        });
    }
    void toggle(String option){
        prefs.edit().putBoolean(option,!prefs.getBoolean(option,option.equals("skills")||option.equals("pad"))).apply();render();
    }
    void actions(String title,String names,int... codes){
        MenuLanguage lang=new MenuLanguage(game);
        String[] labels=names.split(" ");
        for(int i=0;i<labels.length;i++)labels[i]=lang.text(labels[i]);
        new AlertDialog.Builder(game).setTitle(title).setItems(labels,(d,n)->{
            int c=codes[n];if(!MobileSheet.shortcut(this,c&255,c>>8,false))Game.shortcut(c&255,c>>8);
        }).setNegativeButton(lang.text("返回"),(d,n)->menu()).show();
    }
    void input(){
        EditText edit=new EditText(game);edit.setHint(Deep.t("输入后发送到游戏当前文本框"));
        edit.setSingleLine(true);
        int field=game.profileMode==0?0:Game.profileInput();
        if(field!=0){
            edit.setSaveEnabled(false);
            edit.setHint(field==2?Deep.t("输入游戏账号密码"):Deep.t("输入游戏账号用户名"));
            edit.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|
                (field==2?android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD:android.text.InputType.TYPE_TEXT_VARIATION_NORMAL));
            if(android.os.Build.VERSION.SDK_INT>=26)
                edit.setImeOptions(edit.getImeOptions()|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
        AlertDialog dialog=new AlertDialog.Builder(game).setTitle(Deep.t("键盘输入")).setView(edit)
            .setPositiveButton(Deep.t("发送"),(d,n)->{
                if(field!=0&&field!=Game.profileInput())return;
                edit.getText().toString().codePoints().limit(field!=0?200:80).forEach(cp->
                    Game.typeText(new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8)));
            })
            .setNeutralButton(Deep.t("退格"),null).setNegativeButton(Deep.t("取消"),null).create();
        if(field==2){
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            dialog.setOnDismissListener(d->edit.getText().clear());
        }
        dialog.show();dialog.getButton(-3).setOnClickListener(v->Game.shortcut(42,0));
        edit.requestFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }
    void menu(){
        if(board!=null)board.close();
        new TouchMenu(this).show();
    }
}
