package org.tome.mobilelab;

import android.app.*;
import android.content.Intent;
import android.net.Uri;
import java.io.*;
import java.text.*;
import java.util.*;
import java.util.zip.ZipFile;
import org.json.JSONObject;

final class Transfer {
    final Controls ui;
    final Game game;
    final Vault vault;
    private String[] names(){return new String[]{"",Deep.t("全部面板与触控设置"),Deep.t("存档与游戏设置"),Deep.t("完整备份"),Deep.t("错误报告")};}
    Transfer(Controls c){ui=c;game=c.game;vault=new Vault(game);}
    void message(String title,String text){
        new AlertDialog.Builder(game).setTitle(title).setMessage(text).setPositiveButton(Deep.t("知道了"),null).show();
    }
    void report(){
        new AlertDialog.Builder(game).setTitle(Deep.t("错误报告")).setMessage(Reports.summary(game)+
            Deep.t("\n\n导出到 ")+Exports.directory()+Deep.t("。包含系统版本、机型和近期日志，可能含角色名、路径等信息，分享前请检查。"))
            .setNeutralButton(Deep.t("另存为…"),(d,i)->saveAs()).setPositiveButton(Deep.t("导出报告"),(d,i)->save(4)).setNegativeButton(Deep.t("关闭"),null).show();
    }
    void saveAs(){
        try{game.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
            .putExtra(Intent.EXTRA_TITLE,Exports.name(4)),904);}
        catch(Exception e){message(Deep.t("系统文件选择器不可用"),e.toString());}
    }
    void save(int kind){
        if(kind==4&&android.os.Build.VERSION.SDK_INT>=29&&Exports.tree(game)==null){saveAs();return;}
        if(android.os.Build.VERSION.SDK_INT>=29&&Exports.tree(game)==null){
            Exports.ask(game,850+kind,()->{});return;
        }
        if(Exports.needsPermission(game)){
            Exports.legacy(game,800+kind,()->{});return;
        }
        run(()->{
            File tmp=File.createTempFile("export",".zip",game.getCacheDir());
            try{
                if(kind==4)Reports.write(game,tmp);else vault.write(tmp,kind);
                String path;
                try{path=Exports.save(game,tmp,Exports.name(kind));}
                catch(Exception e){
                    if(e instanceof SecurityException||e instanceof FileNotFoundException)vault.state.edit().remove("rootTree").apply();
                    if(kind==4)return ()->new AlertDialog.Builder(game).setTitle(Deep.t("原目录写入失败"))
                        .setMessage(e.toString()).setPositiveButton(Deep.t("另存为…"),(d,i)->saveAs()).setNegativeButton(Deep.t("取消"),null).show();
                    throw e;
                }
                return ()->message(names()[kind]+Deep.t("已保存"),Deep.t("存放位置\n")+path+Deep.t("\n\n文件管理器 → 内部存储 → tome4"));
            }finally{tmp.delete();}
        });
    }
    void menu(){
        if(vault.state.contains("pending")){
            message(Deep.t("存档准备就绪"),Deep.t("请完全退出游戏再打开以切换存档。本次会话中的新进度不会带入。"));return;
        }
        new AlertDialog.Builder(game).setTitle(Deep.t("备份迁移 · 请先在游戏内保存")).setItems(new String[]{
            Deep.t("导出全部面板与触控设置"),Deep.t("导出存档与游戏设置"),Deep.t("导出完整备份"),Deep.t("从 ZIP 导入"),Deep.t("恢复上次导入前的数据")
        },(d,i)->{
            try{
                if(i==4){
                    if(vault.previous.isFile())inspect(vault.previous);
                    else ui.note(Deep.t("还没有自动备份"));
                    return;
                }
                if(i<3){save(i+1);return;}
                game.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),704);
            }catch(Exception e){message(Deep.t("无法打开文件"),e.toString());}
        }).setNegativeButton(Deep.t("关闭"),null).show();
    }
    interface Task{Runnable run()throws Exception;}
    void run(Task task){
        ProgressDialog wait=ProgressDialog.show(game,null,Deep.t("正在处理文件，请稍候…"),true,false);
        new Thread(()->{
            Runnable result;
            try{result=task.run();}
            catch(Exception e){Reports.error(game,e);result=()->message(Deep.t("文件操作失败"),e.toString()+Deep.t("\n详情可从触控菜单导出错误报告。"));}
            final Runnable done=result;
            game.runOnUiThread(()->{if(!game.isDestroyed()){wait.dismiss();done.run();}});
        },"Backup").start();
    }
    void result(int request,int result,Intent data){
        if(ContentMenu.handles(request)){
            if(result==Activity.RESULT_OK&&data!=null)new ContentMenu(ui).receive(request,data);
            return;
        }
        if(request==904){
            if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return;
            Uri dest=data.getData();
            run(()->{
                File tmp=File.createTempFile("report",".zip",game.getCacheDir());
                try{
                    Reports.write(game,tmp);
                    try(InputStream in=new FileInputStream(tmp)){
                        Exports.copy(in,game.getContentResolver().openOutputStream(dest,"w"));
                    }
                    return ()->message(Deep.t("错误报告已保存"),Deep.t("存放位置\n")+Uri.decode(dest.toString()));
                }finally{tmp.delete();}
            });
            return;
        }
        if(request==602){Exports.accept(game,result,data);return;}
        if(request>=851&&request<=854){
            if(Exports.accept(game,result,data))save(request-850);
            return;
        }
        if(request!=704||result!=Activity.RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        run(()->{
            File tmp=File.createTempFile("transfer",".zip",game.getCacheDir());
            boolean retain=false;
            try{
                try(InputStream in=game.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){
                    vault.transfer(in,out,Vault.LIMIT);
                }
                Runnable show=preview(tmp);retain=true;return show;
            }finally{if(!retain)tmp.delete();}
        });
    }
    void inspect(File file){run(()->preview(file));}
    void release(File file){if(!file.equals(vault.previous))file.delete();}
    Runnable preview(File file)throws Exception{
        JSONObject m;
        try(ZipFile z=new ZipFile(file)){m=vault.readInfo(z);}
        int kind=m.getInt("kind");
        String info=Deep.t("移动版 ")+m.getString("app")+"  ·  ToME "+m.getString("game")+"\n"+
            DateFormat.getDateTimeInstance().format(new Date(m.getLong("created")))+
            Deep.t("\n\n导入会替换所选数据。已有的数据会自动备份一份。含存档时请先返回游戏主菜单，导入后完全退出并重开。存档可含脚本，仅导入可信来源。");
        return ()->{
            AlertDialog.Builder b=new AlertDialog.Builder(game).setTitle(names()[kind]).setMessage(info)
                .setOnCancelListener(d->release(file)).setNegativeButton(Deep.t("取消"),(d,i)->release(file));
            if(kind==3)b.setNeutralButton(Deep.t("选择内容"),(d,i)->new AlertDialog.Builder(game).setTitle(Deep.t("仅恢复以下内容"))
                .setItems(new String[]{names()[1],names()[2]},(a,n)->restore(file,n+1)).setOnCancelListener(a->release(file)).show());
            b.setPositiveButton(kind==3?Deep.t("全部导入"):Deep.t("导入"),(d,i)->restore(file,kind)).show();
        };
    }
    void restore(File file,int kind){
        restore(file,kind,false);
    }
    void restore(File file,int kind,boolean repair){
        run(()->{
            final int recovered;
            try{recovered=vault.restoreChecked(file,kind,repair);}
            catch(Vault.Recoverable e){
                return ()->new AlertDialog.Builder(game).setTitle(Deep.t("存档索引损坏"))
                    .setMessage(Deep.t("当前存档和原 ZIP 均未更改。备份内仍有可读数据，可以在副本上尝试重建索引。校验失败时会取消导入。"))
                    .setOnCancelListener(d->release(file)).setNegativeButton(Deep.t("取消"),(d,i)->release(file))
                    .setPositiveButton(Deep.t("尝试恢复副本"),(d,i)->restore(file,kind,true)).show();
            }catch(Exception e){release(file);throw e;}
            release(file);
            return ()->{
                if((kind&1)!=0){ui.deck.slot=ui.prefs.getInt("slot",1);ui.prefs.select(ui.deck.slot);ui.style.read();ui.render();}
                if(recovered>0)message(Deep.t("恢复副本已准备好"),Deep.t("有 ")+recovered+Deep.t(" 份存档需从副本读取，原件已保留。请完全退出并重开游戏，读档后核对角色进度，再手动保存。"));
                else if((kind&2)!=0)message(Deep.t("存档校验通过"),Deep.t("请完全退出游戏并重新启动。切换前请勿继续游玩。"));
                else ui.note(Deep.t("已恢复全部面板与触控设置"));
            };
        });
    }
}
