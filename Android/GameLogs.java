package org.tome.mobilelab;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

// Store only references to the player's public logs. No external path is used for game loading.
final class GameLogs {
    static final int LIMIT=512*1024;
    static volatile byte[] recent;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("game-logs",0);}
    static String name(String type,String extension){
        return "ToME-"+type+"-"+new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.US).format(new Date())+extension;
    }
    static Uri create(Context c,String name)throws Exception{
        if(Build.VERSION.SDK_INT<29){
            if(Exports.needsPermission(c))throw new IOException(Deep.t("未授予存储权限"));
            File dir=Exports.folder(),f=new File(dir,name);
            for(int i=1;!f.createNewFile();i++)f=new File(dir,i+"-"+name);
            return Uri.fromFile(f);
        }
        Uri tree=Exports.tree(c);
        if(tree==null)throw new IOException(Deep.t("未授权 tome4 文件夹"));
        Exports.verifyTree(c,tree);
        Uri folder=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        Uri uri=DocumentsContract.createDocument(c.getContentResolver(),folder,"text/plain",name);
        if(uri==null)throw new IOException(Deep.t("无法创建日志"));
        return uri;
    }
    static int session(Context c){
        SharedPreferences p=prefs(c);
        String old=p.getString("current",null);
        SharedPreferences.Editor edit=p.edit().remove("current");
        if(old!=null)edit.putString("previous",old);
        try{
            Uri uri=create(c,name("Session",".log"));
            try(ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(uri,"w")){
                if(fd==null)throw new IOException(Deep.t("无法打开日志"));
                edit.putString("current",uri.toString()).commit();
                return fd.detachFd();
            }
        }catch(Exception e){edit.commit();android.util.Log.w("Te4Mobile","session log unavailable",e);return -1;}
    }
    static String write(Game c,byte[] data){
        recent=Arrays.copyOfRange(data,Math.max(0,data.length-LIMIT),data.length);
        try{
            Uri uri=create(c,name("LuaError",".txt"));
            try(OutputStream out=c.getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new IOException(Deep.t("无法写入日志"));
                out.write(data);
            }
            prefs(c).edit().putString("lua",uri.toString()).putLong("time",System.currentTimeMillis()).apply();
            String path=uri.getPath();
            if(Build.VERSION.SDK_INT>=29)path=DocumentsContract.getDocumentId(uri);
            String location=Exports.directory()+path.substring(path.lastIndexOf('/')+1);
            c.runOnUiThread(()->android.widget.Toast.makeText(c,Deep.t("原版错误日志已保存到 ")+location,android.widget.Toast.LENGTH_LONG).show());
            return location;
        }catch(Exception e){
            c.runOnUiThread(()->android.widget.Toast.makeText(c,Deep.t("日志未写入，请检查 ☰ → 系统设置 → 权限与存放位置。可在本次游戏中导出报告。"),android.widget.Toast.LENGTH_LONG).show());
            return null;
        }
    }
    static byte[] read(Context c,String key,int limit){
        byte[] memory=key.equals("lua")?recent:key.equals("java")?Reports.recentJava:null;
        if(memory!=null){
            byte[] data=memory;return Arrays.copyOfRange(data,Math.max(0,data.length-limit),data.length);
        }
        String ref=prefs(c).getString(key,null);
        if(ref==null)return null;
        try(ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(Uri.parse(ref),"r")){
            if(fd==null)return null;
            try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
                long size=in.getChannel().size();
                in.getChannel().position(Math.max(0,size-limit));
                byte[] data=new byte[(int)Math.min(limit,size)];
                int used=0;
                while(used<data.length){
                    int n=in.read(data,used,data.length-used);
                    if(n<=0)break;used+=n;
                }
                return Arrays.copyOf(data,used);
            }
        }catch(Exception e){return null;}
    }
}
