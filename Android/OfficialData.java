package org.tome.mobilelab;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-initiated, one-shot download. No profile login or persistent network change. */
final class OfficialData {
    static final String URL_176="https://te4.org/dl/t-engine/t-engine4-src-1.7.6.tar.bz2";
    private static final AtomicBoolean busy=new AtomicBoolean();
    private volatile boolean cancelled;
    private volatile HttpsURLConnection connection;
    private int last=-1;

    static void show(Activity a,Runnable ready,Runnable back){
        if(ready==null&&!OfficialMods.enabled()){
            Toast.makeText(a,Deep.t("请先在系统设置开启联网开关"),Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(a).setTitle(Deep.t("下载并安装官方游戏数据"))
            .setMessage(Deep.t("仅本次连接 te4.org 下载 ToME 1.7.6（约 500 MB），请预留 1 GB。校验通过后自动安装，不含 DLC 或第三方模组。"))
            .setPositiveButton(Deep.t("下载并安装"),(d,i)->new OfficialData().run(a,ready,back))
            .setNegativeButton(Deep.t("取消"),(d,i)->{if(back!=null)back.run();})
            .setOnCancelListener(d->{if(back!=null)back.run();}).show();
    }
    private void stop(){
        cancelled=true;
        HttpsURLConnection c=connection;
        if(c!=null)new Thread(c::disconnect,"StopOfficialData").start();
    }
    private void run(Activity a,Runnable ready,Runnable back){
        if(!busy.compareAndSet(false,true)){
            Toast.makeText(a,Deep.t("下载任务正在运行"),Toast.LENGTH_LONG).show();
            if(back!=null)back.run();
            return;
        }
        String title=Deep.t("正在下载并校验");
        AlertDialog progress=new AlertDialog.Builder(a).setTitle(title).setMessage("0%")
            .setCancelable(false).setNegativeButton(Deep.t("取消"),(d,i)->stop()).show();
        new Thread(()->{
            String error=null;
            try{
                synchronized(Start.class){
                    GamePack pack=PackAccess.catalog(a);
                    if(cancelled||a.isDestroyed()||(ready==null&&!OfficialMods.enabled()))throw new InterruptedIOException();
                    HttpsURLConnection c=(HttpsURLConnection)new URL(URL_176).openConnection();
                    connection=c;
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setInstanceFollowRedirects(false);
                    c.setUseCaches(false);
                    c.setRequestProperty("Accept-Encoding","identity");
                    if(c.getResponseCode()!=200 || (c.getContentLengthLong()!=-1 && c.getContentLengthLong()!=GamePack.SOURCE_SIZE))
                        throw new IOException("HTTP "+c.getResponseCode());
                    try(InputStream in=new BufferedInputStream(c.getInputStream(),262144)){
                        in.mark(3);
                        if(in.read()!=66||in.read()!=90||in.read()!=104)throw new IOException("Invalid BZip2");
                        in.reset();
                        pack.install(in,pct->{
                            if(pct<100&&(cancelled||a.isDestroyed()||a.isFinishing()||(ready==null&&!OfficialMods.enabled())))
                                throw new java.util.concurrent.CancellationException();
                            if(last!=pct){
                                last=pct;
                                a.runOnUiThread(()->{if(!a.isDestroyed()&&progress.isShowing())progress.setMessage(pct+"%");});
                            }
                        });
                    }
                }
            }catch(Exception e){
                error=cancelled?Deep.t("已取消"):Deep.t("官方下载失败，请重试或手动导入。")+" "+e.getMessage();
                if(!cancelled)android.util.Log.w("ToME-Data","Official game download failed",e);
            }finally{
                busy.set(false);
                if(connection!=null)connection.disconnect();
            }
            String result=error;
            a.runOnUiThread(()->{
                if(a.isDestroyed()||a.isFinishing())return;
                progress.dismiss();
                if(result!=null){
                    Toast.makeText(a,result,Toast.LENGTH_LONG).show();
                    if(back!=null)back.run();
                }else if(ready!=null)ready.run();
                else Toast.makeText(a,Deep.t("官方数据已安装，请保存退出并重启游戏。"),Toast.LENGTH_LONG).show();
            });
        },"OfficialGameData").start();
    }
}
