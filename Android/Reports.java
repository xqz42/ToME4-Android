package org.tome.mobilelab;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class Reports extends Application {
    static volatile byte[] recentJava;
    static void error(Context c,Throwable ex){
        try{
            ByteArrayOutputStream buffer=new ByteArrayOutputStream();
            try(PrintWriter out=new PrintWriter(buffer,true)){
                out.println(new Date());ex.printStackTrace(out);
            }
            recentJava=buffer.toByteArray();
            android.net.Uri uri=GameLogs.create(c,GameLogs.name("AppError",".txt"));
            try(OutputStream out=c.getContentResolver().openOutputStream(uri,"w")){
                out.write(recentJava);
            }
            GameLogs.prefs(c).edit().putString("java",uri.toString()).putLong("javaTime",System.currentTimeMillis()).commit();
        }catch(Exception failure){android.util.Log.w("Te4Mobile","Cannot write error log",failure);}
    }
    public void onCreate(){
        super.onCreate();
        Deep.init(this);
        ProfileLink.initialize(this);
        Thread.UncaughtExceptionHandler prior=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,e)->{
            error(this,e);prior.uncaughtException(thread,e);
        });
    }
    static String exitInfo(Context c){
        if(Build.VERSION.SDK_INT>=30){
            try{
                for(ApplicationExitInfo info:c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null,0,1)){
                    int n=info.getReason();
                    if(n==ApplicationExitInfo.REASON_CRASH||n==ApplicationExitInfo.REASON_CRASH_NATIVE||n==ApplicationExitInfo.REASON_ANR)
                        return new Date(info.getTimestamp())+" reason="+n+" "+info.getDescription();
                }
            }catch(Exception ignored){}
        }
        return "";
    }
    static void watch(Controls ui){
        Game g=ui.game;
        SharedPreferences prefs=ui.transfer.vault.state;
        new Thread(()->{
            String exit=exitInfo(g);
            while(!g.isDestroyed()&&!g.isFinishing()){

                long time=GameLogs.prefs(g).getLong("javaTime",0);
                if(time>prefs.getLong("noticed",0)||(!exit.isEmpty()&&!exit.equals(prefs.getString("exit","")))){
                    prefs.edit().putLong("noticed",time).putString("exit",exit).apply();
                    g.runOnUiThread(()->{
                        if(!g.isDestroyed()&&!g.isFinishing())ui.note(Deep.t("检测到错误记录，可在 ☰ → 系统设置 → 错误报告 中查看和导出"));
                    });
                }
                try{Thread.sleep(5000);}catch(InterruptedException e){return;}
            }
        },"GameErrors").start();
    }
    static String runtime(Context c){
        String version="?";
        try{version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        String status;
        try{
            int state=Game.relayState();
            status=state==1?Deep.t("自检通过"):state==0?Deep.t("等待初始化"):Deep.t("自检失败");
        }catch(UnsatisfiedLinkError missing){status=Deep.t("未加载");}
        return "ToME "+version+Deep.t(" · Lua 5.1 协程兼容层 v2 · ")+status;
    }
    static String summary(Context c){
        String info=exitInfo(c);
        SharedPreferences p=GameLogs.prefs(c);
        boolean newer=p.getLong("time",0)>=p.getLong("javaTime",0);
        byte[] data=GameLogs.read(c,newer?"lua":"java",700);
        if(data==null)data=GameLogs.read(c,newer?"java":"lua",700);
        if(data!=null)info+="\n"+new String(data,java.nio.charset.StandardCharsets.UTF_8);
        return runtime(c)+"\n\n"+(info.isEmpty()?Deep.t("暂未检测到错误，也可以导出运行日志。"):info.trim());
    }
    static void add(ZipOutputStream z,String name,byte[] bytes)throws IOException{
        z.putNextEntry(new ZipEntry(name));z.write(bytes);z.closeEntry();
    }
    static void write(Context c,File tmp)throws Exception{
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(tmp))){
            String meta=runtime(c)+"\n"+new Date()+"\nMobile "+c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName+
                " / ToME "+Vault.GAME+" / engine "+Vault.ENGINE+"\nAndroid "+Build.VERSION.RELEASE+" API "+
                Build.VERSION.SDK_INT+" "+Build.MODEL+" "+Arrays.toString(Build.SUPPORTED_ABIS)+
                "\ntargetSdk="+c.getApplicationInfo().targetSdkVersion+" pageBytes="+
                android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)+
                " display="+c.getResources().getDisplayMetrics()+"\n"+exitInfo(c);
            add(z,"system.txt",meta.getBytes("UTF-8"));

            String[] keys={"current","previous","lua","java"},names={"session.log","previous-session.log","game-error.txt","last-error.txt"};
            for(int i=0;i<keys.length;i++){
                byte[] bytes=GameLogs.read(c,keys[i],GameLogs.LIMIT);
                if(bytes!=null)add(z,names[i],bytes);
            }
        }
    }
}
