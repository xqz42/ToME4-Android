package org.tome.mobilelab;

import android.app.Activity;
import android.content.SharedPreferences;
import android.util.DisplayMetrics;
import android.view.WindowInsets;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Device-local video settings. Player saves and panel backups never own the buffer size. */
final class ScreenFit {
    static final String MODE="renderEdge", ZOOM="zoom", ASK="askAtLaunch", CONFIRMED="displayConfirmed";
    static final String WIDTH="areaWidth",HEIGHT="areaHeight";
    final SharedPreferences prefs;
    final File cfg;
    final DisplayPlan standard;
    final ScreenArea area;
    final int areaWidth,areaHeight;
    final boolean legacy;
    final int originalMode,originalZoom;
    private static final Pattern ZOOM_LINE=Pattern.compile("\\s*screen_zoom\\s*=\\s*([0-9.]+)\\s*;?\\s*");

    static DisplayPlan metrics(Activity a,int mode){
        DisplayMetrics m=new DisplayMetrics();
        a.getWindowManager().getDefaultDisplay().getRealMetrics(m);
        int w=m.widthPixels,h=m.heightPixels;
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.graphics.Rect bounds=a.getWindowManager().getCurrentWindowMetrics().getBounds();
            w=bounds.width();h=bounds.height();
        }else if(a.isInMultiWindowMode()){
            a.getWindowManager().getDefaultDisplay().getMetrics(m);
            w=m.widthPixels;h=m.heightPixels;
        }else if(w<h){
            w=m.heightPixels;h=m.widthPixels;
        }
        boolean tablet=a.getResources().getConfiguration().smallestScreenWidthDp>=600;
        return new DisplayPlan(w,h,m.density,tablet,mode);
    }

    // Use the actual window on split screens. The immersive game viewport
    // spans the full window; cutout handling belongs to individual controls.
    static ScreenArea bounds(Activity a,int w,int h,WindowInsets insets){
        return new ScreenArea(w,h,a.getResources().getDisplayMetrics().density,
            a.getResources().getConfiguration().smallestScreenWidthDp>=600,0,0,0,0,0);
    }

    ScreenFit(Activity a){
        prefs=a.getSharedPreferences("display",0);
        cfg=new File(Vault.home(a),Vault.TREE+"/settings/screen_zoom.cfg");
        standard=metrics(a,DisplayPlan.AUTO);
        area=bounds(a,standard.nativeWidth,standard.nativeHeight,
                a.getWindow().getDecorView().getRootWindowInsets());
        areaWidth=prefs.getInt(WIDTH,ScreenArea.AUTO);
        areaHeight=prefs.getInt(HEIGHT,ScreenArea.AUTO);
        legacy=!prefs.contains(MODE)&&(prefs.contains(ZOOM)||cfg.isFile());
        originalMode=prefs.getInt(MODE,legacy?DisplayPlan.NATIVE:DisplayPlan.AUTO);
        originalZoom=prefs.contains(ZOOM)?prefs.getInt(ZOOM,0):readZoom();
    }
    private int readZoom(){
        // Never execute or replace an imported Lua config merely to display a suggestion.
        if(!cfg.isFile()||cfg.length()>512)return 0;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                new FileInputStream(cfg),StandardCharsets.UTF_8))){
            String first=reader.readLine();
            if(first!=null){
                Matcher m=ZOOM_LINE.matcher(first);
                if(m.matches())return Math.round(Float.parseFloat(m.group(1))*100);
            }
        }catch(IOException|NumberFormatException e){
            android.util.Log.w("Te4Mobile","Could not preview previous UI scale",e);
        }
        return 0;
    }
    DisplayPlan plan(int mode,int w,int h){
        ScreenArea.Frame frame=area.frame(w,h);
        return new DisplayPlan(frame.width,frame.height,standard.density,standard.tablet,mode);
    }
    boolean shouldAsk(){return !prefs.getBoolean(CONFIRMED,false)||prefs.getBoolean(ASK,false);}
    static final class Choice {
        final int mode,zoom,width,height;
        final boolean ask,changed;
        Choice(int mode,int zoom,int width,int height,boolean ask,boolean changed){
            this.mode=mode;this.zoom=zoom;this.width=width;this.height=height;
            this.ask=ask;this.changed=changed;
        }
    }
    SharedPreferences.Editor edit(Choice c){
        SharedPreferences.Editor e=prefs.edit().putInt(MODE,c.mode).putBoolean(CONFIRMED,true).putBoolean(ASK,c.ask)
                .putInt(WIDTH,c.width).putInt(HEIGHT,c.height);
        if(c.changed||prefs.contains(ZOOM)||!cfg.isFile())e.putInt(ZOOM,c.zoom);
        return e;
    }
    // Called only during preparation on a worker thread, before starting SDL.
    void apply(Choice c)throws IOException{
        int mode=c==null?originalMode:c.mode;
        int zoom=c==null?originalZoom:c.zoom;
        if((c!=null&&c.changed)||prefs.contains(ZOOM)||!cfg.isFile()){
            DisplayPlan p=plan(mode,c==null?areaWidth:c.width,c==null?areaHeight:c.height);
            int value=p.value(zoom);
            String line="screen_zoom = "+Float.toString(value/100f)+"\n";
            android.util.AtomicFile atomic=new android.util.AtomicFile(cfg);
            FileOutputStream out=atomic.startWrite();
            try{out.write(line.getBytes(StandardCharsets.UTF_8));atomic.finishWrite(out);}
            catch(IOException e){atomic.failWrite(out);throw e;}
        }
        if(c!=null&&!edit(c).commit())throw new IOException(Deep.t("无法保存显示设置"));
    }

    static void open(Controls ui){
        ScreenFit f=new ScreenFit(ui.game);
        new DisplayPicker(ui.game,f,false,(choice,safe)->{
            if(safe!=ui.prefs.getBoolean("safe",false))ui.prefs.edit().putBoolean("safe",safe).apply();
            f.edit(choice).apply();
            ui.note(Deep.t("显示设置已保存，完全退出后重开游戏生效"));
        }).show();
    }
}
