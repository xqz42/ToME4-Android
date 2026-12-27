package org.tome.mobilelab;

import android.content.*;

import android.net.Uri;
import android.os.*;
import android.app.*;
import android.provider.DocumentsContract;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import java.text.SimpleDateFormat;

final class Exports {
    static String directory(){return Deep.t("内部存储/tome4/");}
    static final String PERM=android.Manifest.permission.WRITE_EXTERNAL_STORAGE;
    static boolean needsPermission(Context c){
        return Build.VERSION.SDK_INT<29&&c.checkSelfPermission(PERM)!=0;
    }
    static String name(int kind){
        return "ToME-"+new String[]{"","UI","Saves","Full","Report"}[kind]+"-"+
            new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.US).format(new Date())+".zip";
    }
    static File folder()throws IOException{
        return RootFolder.ensure(Environment.getExternalStorageDirectory());
    }
    static synchronized void prepare(Context c)throws Exception{
        if(needsPermission(c))return;
        if(Build.VERSION.SDK_INT<29){RootFolder.children(folder());return;}
        Uri u=tree(c);
        if(u!=null)ensureTreeChildren(c,u);
    }
    static void resume(Game game){
        if(needsPermission(game)||(Build.VERSION.SDK_INT>=29&&tree(game)==null))return;
        new Thread(()->{
            try{prepare(game);}
            catch(Exception e){
                android.util.Log.w("ToME-Folders",Deep.t("检查共享目录失败"),e);
                game.runOnUiThread(()->{
                    if(!game.isFinishing()&&!game.isDestroyed())
                        Toast.makeText(game,Deep.t("请到系统设置 → 权限与存放位置检查 tome4 目录"),Toast.LENGTH_LONG).show();
                });
            }
        },"ToME-Folders").start();
    }
    static final String PROVIDER="com.android.externalstorage.documents";
    static final int ACCESS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    static Uri tree(Context c){
        String saved=c.getSharedPreferences("transfer",0).getString("rootTree",null);
        if(saved!=null)for(UriPermission p:c.getContentResolver().getPersistedUriPermissions()){
            if(p.getUri().toString().equals(saved)&&p.isWritePermission()&&p.isReadPermission())return p.getUri();
        }
        return null;
    }
    static void verifyTree(Context c,Uri u)throws Exception{
        if(!"content".equals(u.getScheme())||!PROVIDER.equals(u.getAuthority())||!"primary:tome4".equals(DocumentsContract.getTreeDocumentId(u)))
            throw new IOException(Deep.t("授权目录已变化，请重新选择内部存储/tome4"));
        Uri doc=DocumentsContract.buildDocumentUriUsingTree(u,DocumentsContract.getTreeDocumentId(u));
        try(android.database.Cursor q=c.getContentResolver().query(doc,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){
            if(q==null||!q.moveToFirst()||!"tome4".equals(q.getString(0))||!DocumentsContract.Document.MIME_TYPE_DIR.equals(q.getString(1)))
                throw new IOException(Deep.t("已授权目录不可用或名称不符，请重新授权内部存储/tome4"));
        }
    }
    static synchronized void ensureTreeChildren(Context c,Uri u)throws Exception{
        verifyTree(c,u);
        String id=DocumentsContract.getTreeDocumentId(u);
        ContentResolver r=c.getContentResolver();
        Uri root=DocumentsContract.buildDocumentUriUsingTree(u,id);
        String problem=null;
        for(String name:new String[]{RootFolder.MOD,RootFolder.DLC}){
            try{
                Uri doc=DocumentsContract.buildDocumentUriUsingTree(u,id+"/"+name);
                if(matches(r,doc,name))continue;
                // Never let the provider turn a collision into "mod (1)".
                try(android.database.Cursor rows=r.query(DocumentsContract.buildChildDocumentsUriUsingTree(u,id),
                        new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
                    if(rows==null)throw new IOException(Deep.t("无法检查 ")+directory());
                    while(rows.moveToNext())if(name.equalsIgnoreCase(rows.getString(0)))
                        throw new IOException(Deep.t("请检查同名文件或大小写 ")+directory()+name);
                }
                Uri made=DocumentsContract.createDocument(r,root,DocumentsContract.Document.MIME_TYPE_DIR,name);
                if(made==null||!(id+"/"+name).equals(DocumentsContract.getDocumentId(made))||!matches(r,made,name))
                    throw new IOException(Deep.t("无法建立 ")+directory()+name);
            }catch(Exception e){
                android.util.Log.w("ToME-Folders",Deep.t("无法准备 ")+directory()+name,e);
                if(problem==null)problem=Deep.t("请检查 ")+directory()+name+Deep.t(" 的大小写、同名文件和文件夹写入权限");
            }
        }
        if(problem!=null)throw new IOException(problem);
    }
    private static boolean matches(ContentResolver r,Uri uri,String name){
        try(android.database.Cursor q=r.query(uri,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){
            return q!=null&&q.moveToFirst()&&name.equals(q.getString(0))&&DocumentsContract.Document.MIME_TYPE_DIR.equals(q.getString(1));
        }catch(IllegalArgumentException missing){return false;}
    }
    static void legacy(Activity a,int request,Runnable skip){
        new AlertDialog.Builder(a).setTitle(Deep.t("允许保存备份与错误报告"))
            .setMessage(Deep.t("当前安卓版本需要存储读写权限，才能创建内部存储/tome4 并保存备份、报告和自动生成的游戏日志（可能含角色名与路径）。系统会将它显示为照片、媒体和文件权限。跳过仍可游玩并在应用内存档。"))
            .setPositiveButton(Deep.t("继续授权"),(d,i)->a.requestPermissions(new String[]{PERM},request))
            .setNegativeButton(Deep.t("跳过"),(d,i)->skip.run()).setOnCancelListener(d->skip.run()).show();
    }
    static void permissions(Game g){
        boolean old=Build.VERSION.SDK_INT<29;
        boolean ok=old?!needsPermission(g):tree(g)!=null;
        AlertDialog.Builder b=new AlertDialog.Builder(g).setTitle(Deep.t("权限与存放位置"))
            .setMessage(directory()+"\n"+(old?Deep.t("存储读写权限"):Deep.t("tome4 文件夹读写权限"))+(ok?Deep.t(" · 已授权"):Deep.t(" · 未授权"))+
                Deep.t("\n\n备份和日志保存在 tome4。模组放入 tome4/mod，资料片放入 tome4/dlc。授权后自动补齐缺失的子目录。普通游戏和本地存档无需授权。"))
            .setNegativeButton(Deep.t("关闭"),null);
        if(!old)b.setPositiveButton(ok?Deep.t("重新选择"):Deep.t("授权目录"),(d,i)->ask(g,602,()->{}));
        else b.setPositiveButton(ok?Deep.t("应用设置"):Deep.t("授权存储"),(d,i)->{
            if(!ok&&g.shouldShowRequestPermissionRationale(PERM))legacy(g,603,()->{});
            else g.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+g.getPackageName())));
        });
        if(ok)b.setNeutralButton(Deep.t("检查并补齐目录"),(d,i)->new Thread(()->{
            String msg;
            try{prepare(g);msg=Deep.t("已检查内部存储/tome4、mod 和 dlc");}
            catch(Exception e){msg=Deep.t("目录不可用，请检查同名文件或重新授权 tome4");}
            final String tip=msg;
            g.runOnUiThread(()->Toast.makeText(g,tip,Toast.LENGTH_LONG).show());
        },"ToME-CheckFolders").start());
        b.show();
    }
    static void ask(Activity a,int request,Runnable skip){
        new AlertDialog.Builder(a).setTitle(Deep.t("设置备份和报告目录"))
            .setMessage(Deep.t("请在内部存储最外层打开或新建全小写 tome4，与 Download 同级，点「使用此文件夹」。授权后自动创建 mod 和 dlc 子目录。\n\n仅需此文件夹的读写权限，用于导入及保存备份、报告和日志（可能含角色名与路径）。跳过仍可游玩，之后可在系统设置中授权。"))
            .setNegativeButton(Deep.t("跳过"),(d,i)->skip.run()).setOnCancelListener(d->skip.run())
            .setPositiveButton(Deep.t("选择目录"),(d,i)->{
                try{
                    Intent it=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                        .putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri(PROVIDER,"primary:"))
                        .addFlags(ACCESS|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                    a.startActivityForResult(it,request);
                }catch(Exception e){Toast.makeText(a,Deep.t("系统文件选择器不可用"),Toast.LENGTH_LONG).show();skip.run();}
            }).show();
    }
    static boolean accept(Activity a,int result,Intent data){
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return false;
        Uri u=data.getData();
        try{
            if(!PROVIDER.equals(u.getAuthority())||!"primary:tome4".equals(DocumentsContract.getTreeDocumentId(u)))
                throw new IOException(Deep.t("请选择内部存储最外层的 tome4 文件夹"));
            verifyTree(a,u);
            a.getContentResolver().takePersistableUriPermission(u,ACCESS);
            a.getSharedPreferences("transfer",0).edit().putString("rootTree",u.toString()).apply();
            if(a instanceof Game)resume((Game)a);
            Toast.makeText(a,Deep.t("已设置 ")+directory(),Toast.LENGTH_LONG).show();return true;
        }catch(Exception e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();return false;}
    }
    static void copy(InputStream in,OutputStream output)throws IOException{
        if(output==null)throw new IOException(Deep.t("无法写入 ")+directory());
        try(OutputStream out=output){
            byte[] buf=new byte[65536];
            for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
        }
    }
    static String save(Context c,File tmp,String name)throws Exception{
        try(InputStream in=new FileInputStream(tmp)){
            if(Build.VERSION.SDK_INT>=29)return publish(c,name,"application/zip",in);
            if(needsPermission(c))throw new IOException(Deep.t("请先授权存储读写权限"));
            File dir=folder(),file=new File(dir,name);
            for(int i=1;!file.createNewFile();i++)file=new File(dir,name.replace(".zip","-"+i+".zip"));
            try{copy(in,new FileOutputStream(file));}
            catch(Exception e){file.delete();throw e;}
            android.media.MediaScannerConnection.scanFile(c,new String[]{file.getPath()},null,null);
            return file.getAbsolutePath();
        }
    }
    static String publish(Context c,String name,String mime,InputStream in)throws Exception{
        ContentResolver r=c.getContentResolver();
        Uri tree=tree(c);
        if(tree==null)throw new IOException(Deep.t("请重新授权 ")+directory());
        verifyTree(c,tree);
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        Uri uri=DocumentsContract.createDocument(r,parent,mime,name);
        if(uri==null)throw new FileNotFoundException(Deep.t("请重新选择 ")+directory());
        try{
            copy(in,r.openOutputStream(uri,"w"));
            return directory()+DocumentsContract.getDocumentId(uri).substring(DocumentsContract.getDocumentId(uri).lastIndexOf('/')+1);
        }catch(Exception e){try{DocumentsContract.deleteDocument(r,uri);}catch(Exception ignored){}throw e;}
    }
}
