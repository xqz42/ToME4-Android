package org.tome.mobilelab;
import android.os.Bundle;
import android.content.pm.ActivityInfo;
import android.view.*;
import android.widget.*;
import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLSurface;
import java.io.File;

public final class Game extends SDLActivity {
    private GameSurface screen;
    @Override protected SDLSurface createSDLSurface(android.content.Context context){
        return screen=new GameSurface(context);
    }
    // Keep the GL buffer fixed to even pixels, including the first frame
    // before immersive mode hides system bars. Both siblings share one area.
    private static final class GameSurface extends SDLSurface {
        final int mode,areaWidth,areaHeight;
        private int bufferWidth,bufferHeight;
        GameSurface(android.content.Context context){
            super(context);
            Game host=(Game)context;
            android.content.SharedPreferences prefs=host.getSharedPreferences("display",0);
            mode=prefs.getInt(ScreenFit.MODE,DisplayPlan.AUTO);
            areaWidth=prefs.getInt(ScreenFit.WIDTH,ScreenArea.AUTO);
            areaHeight=prefs.getInt(ScreenFit.HEIGHT,ScreenArea.AUTO);
            DisplayPlan device=ScreenFit.metrics(host,mode);
            resize(ScreenFit.bounds(host,device.nativeWidth,device.nativeHeight,null));
        }
        ScreenArea.Frame resize(ScreenArea area){
            ScreenArea.Frame part=area.frame(areaWidth,areaHeight);
            DisplayPlan p=new DisplayPlan(part.width,part.height,getResources().getDisplayMetrics().density,
                    getResources().getConfiguration().smallestScreenWidthDp>=600,mode);
            if(p.width!=bufferWidth||p.height!=bufferHeight){
                bufferWidth=p.width;bufferHeight=p.height;
                getHolder().setFixedSize(p.width,p.height);
            }
            return part;
        }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event){
            if(event.getActionMasked()!=MotionEvent.ACTION_HOVER_MOVE||
                    !event.isFromSource(InputDevice.SOURCE_MOUSE))return super.dispatchGenericMotionEvent(event);
            android.graphics.Rect frame=getHolder().getSurfaceFrame();
            if(frame.width()==getWidth()&&frame.height()==getHeight())return super.dispatchGenericMotionEvent(event);
            MotionEvent scaled=MotionEvent.obtain(event);
            try{
                scaled.setLocation(DisplayPlan.coordinate(event.getX(),getWidth(),frame.width()),
                        DisplayPlan.coordinate(event.getY(),getHeight(),frame.height()));
                return super.dispatchGenericMotionEvent(scaled);
            }finally{scaled.recycle();}
        }
    }
    android.graphics.Rect renderFrame(){return screen.getHolder().getSurfaceFrame();}
    private void alignViewport(int w,int h,WindowInsets insets){
        if(w<2||h<2||screen==null||mLayout==null)return;
        ScreenArea.Frame frame=screen.resize(ScreenFit.bounds(this,w,h,insets));
        int right=w-frame.left-frame.width,bottom=h-frame.top-frame.height;
        if(mLayout.getPaddingLeft()!=frame.left||mLayout.getPaddingTop()!=frame.top||
                mLayout.getPaddingRight()!=right||mLayout.getPaddingBottom()!=bottom)
            mLayout.setPadding(frame.left,frame.top,right,bottom);
    }
    Controls controls;
    static native boolean camera(float fromX,float fromY,float toX,float toY,float scale,boolean center);
    static native boolean move(int scancode);
    static native int relayState();
    static native int sheetRequest(int op,int row);
    static native byte[] sheetRead(int ticket);
    static native int skillBar(int request);
    static native void skillLayout(int hidden,int low,int mid,int high);
    static native void hudLayout(int id,int visible,int size,int x,int y,int alpha,int width,int height);
    static native void playerWindow(int scale,int x,int y,int life,int lx,int ly,int resources,int rx,int ry);
    static native void typeText(byte[] bytes);
    static native void shortcut(int scancode,int modifiers);
    static native void fingerRelease(int mode);
    // Only fixed menu actions are accepted. Lua owns the active character and all transitions.
    static native int developerAction(int ticket,int command);
    public void localChoicesSaved(){
        runOnUiThread(()->Toast.makeText(this,Deep.t("已开启本地难度、战役、种族、职业与附加内容。新开局生效。"),Toast.LENGTH_LONG).show());
    }
    public void openDesigner(){
        runOnUiThread(()->{
            if(controls!=null&&!isFinishing()&&!isDestroyed()&&hasWindowFocus())LocalDesigner.choose(this);
        });
    }
    // Zero reads the live mode. A nonzero ticket requests the opposite mode
    // on the same character and map, without synthesizing another movement.
    private static native int bumpMode(int ticket);
    private android.app.AlertDialog bumpDialog;
    public void blockedBump(){
        groundTip(Deep.t("被动移动中，未普攻。点头像下的盾牌或 ☰ → 游戏操作 → 碰敌普攻 恢复"));
    }
    public void confirmPassiveMovement(){
        int ticket=bumpMode(0);
        runOnUiThread(()->{
            if(hasWindowFocus() && ticket!=0 && (ticket&1)==0 && ticket==bumpMode(0))
                showBumpMode(ticket);
        });
    }
    void movementMode(){showBumpMode(bumpMode(0));}
    private void showBumpMode(int ticket){
        if(isFinishing()||isDestroyed()||bumpDialog!=null)return;
        if(ticket==0){
            Toast.makeText(this,Deep.t("请先进入角色所在的地图，并关闭游戏内对话框"),Toast.LENGTH_SHORT).show();
            return;
        }
        boolean passive=(ticket&1)!=0;
        if(controls!=null)controls.cancelInput();
        bumpDialog=new android.app.AlertDialog.Builder(this)
            .setTitle(passive?Deep.t("碰敌普攻已关闭"):Deep.t("关闭碰敌普攻？"))
            .setMessage(passive
                ?Deep.t("当前为被动移动。恢复后，用摇杆或方向键走向相邻敌人、直接点相邻敌人，都会按游戏规则普攻。恢复后需重新操作。")
                :Deep.t("当前已开启。关闭后将切换为被动移动，摇杆、方向键和点怪都不会触发碰敌普攻。仍可主动使用技能。\n\n点头像下的盾牌或在 ☰ → 游戏操作 → 碰敌普攻 中恢复。"))
            .setNegativeButton(Deep.t("取消"),null)
            .setPositiveButton(passive?Deep.t("恢复普攻"):Deep.t("切换为被动"),(dialog,which)->{
                if(bumpMode(ticket)==0)
                    Toast.makeText(this,Deep.t("角色或场景已变化，请重新查看碰敌普攻"),Toast.LENGTH_SHORT).show();
            }).create();
        bumpDialog.setOnDismissListener(d->bumpDialog=null);
        bumpDialog.show();
    }
    private Toast movementTip;
    // Start's one-time guide already explains double-tap. Do not queue a
    // system toast for every step, or cover the world with a dialog.
    public void confirmGroundTap(){
        runOnUiThread(()->{
            if(controls!=null&&hasWindowFocus()&&!isFinishing()&&!isDestroyed())
                controls.showGroundMark();
        });
    }
    public void blockedGroundTap(){groundTip(Deep.t("已禁止点地移动，可使用摇杆或方向键"));}
    public void dismissGroundTap(){groundTip(null);}
    private void groundTip(String message){
        runOnUiThread(()->{
            if(movementTip!=null)movementTip.cancel();
            movementTip=null;
            if(message==null||isFinishing()||isDestroyed()||!hasWindowFocus())return;
            movementTip=Toast.makeText(this,message,Toast.LENGTH_SHORT);
            movementTip.show();
        });
    }
    // SDL 2.32 only stops its Android 7+ surface at onStop. A translucent
    // activity can leave us in onPause indefinitely. Serialize output changes
    // away from the UI thread, including slow OpenSL device reopens.
    private static final java.util.concurrent.Executor AUDIO=
            java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"ToME-AudioGate"));
    private static native void activityAudio(boolean playing);
    private boolean resumed,top=android.os.Build.VERSION.SDK_INT<29,requestedAudio=true;
    private void immersiveWindow(){
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.view.WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){
                c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        }else{
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
                View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }
    private void syncAudio(){
        boolean play=resumed&&top;
        if(controls==null||requestedAudio==play)return;
        requestedAudio=play;
        AUDIO.execute(()->activityAudio(play));
    }
    private native void bindGameWindow(boolean attach);
    private boolean windowBound;
    private boolean firstResume=true;
    @Override protected void onResume(){
        if(windowBound)bindGameWindow(true);
        super.onResume();
        immersiveWindow();
        if(mLayout!=null)mLayout.post(()->{
            if(!isFinishing()&&!isDestroyed()){
                mLayout.requestApplyInsets();
                alignViewport(mLayout.getWidth(),mLayout.getHeight(),mLayout.getRootWindowInsets());
            }
        });
        resumed=true;
        syncAudio();
        if(!firstResume)Exports.resume(this);
        firstResume=false;
    }
    @Override public void onTopResumedActivityChanged(boolean isTop){
        super.onTopResumedActivityChanged(isTop);
        top=isTop;
        syncAudio();
    }
    protected String[] getLibraries(){return new String[]{"SDL2","GL","main"};}
    volatile int profileMode;
    static native int profileState();
    static native int profileInput();
    static native void profileNetwork(boolean enabled);
    protected String[] getArguments(){
        profileMode=ProfileLink.mode(this);
        profileNetwork(profileMode!=0);
        nativeSetenv("TOME_ANDROID_PROFILE",Integer.toString(profileMode));
        File home=Vault.home(this);
        home.mkdirs();
        return new String[]{getIntent().getStringExtra("path"),home.getAbsolutePath(),
           getSharedPreferences("ui",0).getBoolean("safe",false)?"safe":"normal",Integer.toString(GameLogs.session(this))};
    }
    public String publishGameLog(byte[] bytes){return GameLogs.write(this,bytes);}
    static native void cornerLayout(int s,int x,int y,int ts,int tx,int ty);
    public void publishMinimap(int w,int h,int gw,int gh,int[] box,byte[] unused,byte[] data){
        publishCorner(0,w,h,gw,gh,box,data);
    }
    public void publishToolbar(int w,int h,int gw,int gh,int[] box,byte[] unused,byte[] data){
        publishCorner(1,w,h,gw,gh,box,data);
    }
    private void publishCorner(int i,int w,int h,int gw,int gh,int[] box,byte[] data){
        runOnUiThread(()->{
            if(controls!=null&&!isFinishing()&&!isDestroyed())controls.corners.update(i,w,h,gw,gh,box,data);
        });
    }
    public void publishPlayerWindow(int w,int h,int gw,int gh,int[] boxes,byte[] title,byte[] pixels){
        runOnUiThread(()->{
            if(controls!=null&&!isFinishing()&&!isDestroyed())controls.player.update(w,h,gw,gh,boxes,title,pixels);
        });
    }
    volatile MobileSheet skillWindow;
    public void publishSkillIcon(int key,int state,byte[] png){
        if(key<0){
            MobileSheet target=skillWindow;
            if(target!=null && target.iconTicket==state && png!=null)target.art.put(-key,png);
            return;
        }
        runOnUiThread(()->{
            if(controls!=null&&!isFinishing()&&!isDestroyed())controls.icons.update(key,state,png);
        });
    }
    public int saveCheckpoint(String path,int operation){
        try{
            if(operation==-1){SaveRecovery.rotate(this,path);return 0;}
            if(operation<=-2)return SaveRecovery.transaction(this,path,operation);
            return SaveRecovery.next(this,path,operation);
        }catch(Exception e){
            android.util.Log.e(SaveRecovery.TAG,"Unable to preserve checkpoint",e);
            return -1;
        }
    }
    @Override protected void onDestroy(){
        if(bumpDialog!=null)bumpDialog.dismiss();
        boolean done=isFinishing()&&controls!=null;
        try{super.onDestroy();}finally{if(windowBound){bindGameWindow(false);windowBound=false;}}
        // SDL has joined its thread. T-Engine retains process-wide SDL/PhysFS handles after exit.
        if(done){
            ContentStore.finished(this);
            android.os.Process.killProcess(android.os.Process.myPid());
        }
    }
    public void setOrientationBis(int w,int h,boolean resizable,String hint){
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }
    protected void onCreate(Bundle state){
        super.onCreate(state);
        if(mLayout==null)return;
        // Android can restore the last (SDL) Activity directly after process
        // reclaim. Do not let native code see a half-published save before
        // the normal background startup worker has reconciled its journal.
        if(!Start.prepared){
            android.util.Log.i(SaveRecovery.TAG,"preparing restored game task");
            startActivity(new android.content.Intent(this,Start.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
            return;
        }
        HudSettings.sync(new PanelPrefs(getSharedPreferences("ui",0)));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(android.os.Build.VERSION.SDK_INT>=28){
            WindowManager.LayoutParams window=getWindow().getAttributes();
            window.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(window);
        }
        immersiveWindow();
        // Give SurfaceView and the touch overlay exactly the same origin and
        // viewport. Rounding only the GL buffer would stretch its last pixel.
        DisplayPlan window=ScreenFit.metrics(this,DisplayPlan.NATIVE);
        mLayout.setBackgroundColor(android.graphics.Color.BLACK);
        alignViewport(window.nativeWidth,window.nativeHeight,mLayout.getRootWindowInsets());
        mLayout.setOnApplyWindowInsetsListener((v,insets)->{
            alignViewport(v.getWidth(),v.getHeight(),insets);
            return v.onApplyWindowInsets(insets);
        });
        mLayout.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->alignViewport(r-l,b-t,v.getRootWindowInsets()));
        View game=mSurface;
        ViewGroup.LayoutParams fill=game.getLayoutParams();
        fill.width=fill.height=ViewGroup.LayoutParams.MATCH_PARENT;
        game.setLayoutParams(fill);
        bindGameWindow(true);windowBound=true;
        controls=new Controls(this,mLayout,game);
        Reports.watch(controls);
        if(android.os.Build.VERSION.SDK_INT>=33)BackApi33.install(this);
    }
    private static final class BackApi33 {
        static void install(Game game){
            game.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,game::onBackPressed);
        }
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==603&&!Exports.needsPermission(this))Exports.resume(this);
        if(code>=801&&code<=804&&controls!=null){
            if(!Exports.needsPermission(this))controls.transfer.save(code-800);
            else controls.transfer.message(Deep.t("没有写入权限"),Deep.t("未保存。请在应用设置中允许存储权限后再导出。"));
        }
    }
    @Override protected void onPause(){
        dismissGroundTap();
        resumed=false;
        syncAudio();
        if(controls!=null)controls.cancelInput();
        super.onPause();
    }
    @Override protected void onStop(){
        resumed=false;
        syncAudio();
        super.onStop();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        if(!focused&&controls!=null)controls.cancelInput();
        super.onWindowFocusChanged(focused);
        if(focused){
            immersiveWindow();
            if(mLayout!=null){
                mLayout.requestApplyInsets();
                mLayout.post(()->{
                    if(!isFinishing()&&!isDestroyed())alignViewport(mLayout.getWidth(),mLayout.getHeight(),mLayout.getRootWindowInsets());
                });
            }
        }
    }
    public boolean dispatchKeyEvent(KeyEvent e){
        // The Android SDL port normally uses scancodes for commands. The
        // two native profile fields need text from physical keyboards too.
        if(profileMode!=0&&mLayout!=null&&hasWindowFocus()&&e.isPrintingKey()
                &&!e.isCtrlPressed()&&!e.isMetaPressed()&&profileInput()!=0){
            int cp=e.getUnicodeChar();
            if(cp>0&&Character.isValidCodePoint(cp)&&!Character.isISOControl(cp)){
                if(e.getAction()==KeyEvent.ACTION_DOWN)
                    typeText(new String(Character.toChars(cp)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                return true;
            }
        }
        if(e.getKeyCode()==KeyEvent.KEYCODE_BACK && mLayout!=null){
            if(e.getAction()==KeyEvent.ACTION_UP)onBackPressed();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    public void openOfficialAccount(){
        runOnUiThread(()->{
            if(!isFinishing()&&!isDestroyed()&&hasWindowFocus())OfficialSite.open(this,"/user/login");
        });
    }
    public void openOfficialRegistration(){
        runOnUiThread(()->{
            if(!isFinishing()&&!isDestroyed()&&hasWindowFocus())OfficialSite.open(this,"/user/register");
        });
    }
    public void openTalentSheet(){routeSheet(2);}
    public void enterClassic(){routeSheet(1);}
    public void leaveClassic(){routeSheet(0);}
    private void routeSheet(int op){
        runOnUiThread(()->{
            if(controls==null||isFinishing()||isDestroyed())return;
            if(op!=2){controls.inClassic=op!=0;controls.render();}
            else if(controls.sheet==null)new MobileSheet(controls).show(op);
        });
    }
    public int inventorySizes(){
        android.content.SharedPreferences p=getSharedPreferences("sheet_colors",0);
        return p.getInt("bagRows",100)*256+p.getInt("bagSplit",100);
    }
    public void enterBag(){setBag(true);}
    public void leaveBag(){setBag(false);}
    private void setBag(boolean open){
        runOnUiThread(()->{if(controls!=null&&!isFinishing()&&!isDestroyed()){
            controls.inBag=open;controls.render();
            if(!open && controls.pendingSheet!=0){
                int next=controls.pendingSheet;controls.pendingSheet=0;
                new MobileSheet(controls).show(next);
            }
        }});
    }
    public void openHudSettings(){
        runOnUiThread(()->{
            if(controls!=null&&!isFinishing()&&!isDestroyed())controls.hud.open();
        });
    }
    public void openOfficialMods(){
        runOnUiThread(()->{
            if(controls!=null&&!isFinishing()&&!isDestroyed()&&hasWindowFocus())
                new ContentMenu(controls).online();
        });
    }
    protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(ContentMenu.handles(request)){
            if(result==RESULT_OK&&controls!=null&&data!=null)new ContentMenu(controls).receive(request,data);
            return;
        }
        if(request==OfficialSite.PICK){
            if(controls!=null&&result==RESULT_OK&&data!=null){
                OfficialMods.Entry mod=OfficialMods.fromLink(data.getStringExtra("download"));
                if(mod!=null)new ContentMenu(controls).askDownload(mod);
            }
            return;
        }
        if(controls!=null)controls.transfer.result(request,result,data);
    }
    public void onBackPressed(){if(controls!=null&&controls.back())return; if(mLayout!=null) Game.shortcut(41,0);else finish();}
}
