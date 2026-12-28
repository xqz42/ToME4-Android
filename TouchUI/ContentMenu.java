package org.tome.mobilelab;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import java.io.*;
import java.util.*;

/** SAF access lasts only while copying the chosen files into app-private storage. */
final class ContentMenu {
    private static final int DLC=721,MODS=722,FOLDER_DLC=723,FOLDER_MODS=724;
    private final Game game;
    private final ContentStore store;
    private final Transfer transfer;
    private static final String RESTART="请先保存进度，正常退出游戏后重新打开。";
    ContentMenu(Controls ui){game=ui.game;store=Start.content;transfer=ui.transfer;}
    static boolean handles(int request){return request==DLC||request==MODS||request==FOLDER_DLC||request==FOLDER_MODS;}
    private AlertDialog.Builder dialog(String title){return new AlertDialog.Builder(game).setTitle(title);}
    void online(){if(ProfileLink.requireNetwork(game))new ModBrowser(game,this,store);}
    static String problem(Exception e){
        if(e instanceof javax.net.ssl.SSLException)return Deep.t("安全连接失败，请检查系统时间或更新系统证书");
        if(e instanceof java.net.SocketTimeoutException)return Deep.t("官网连接超时");
        if(e instanceof java.net.UnknownHostException||e instanceof java.net.SocketException)
            return Deep.t("无法连接 te4.org，请检查网络");
        if(e instanceof java.util.zip.ZipException)return Deep.t("下载的模组压缩包已损坏");
        return e instanceof IOException&&e.getMessage()!=null?e.getMessage():Deep.t("请检查网络和可用空间");
    }
    void askDownload(OfficialMods.Entry entry){
        dialog(Deep.t("从 te4.org 下载")).setMessage(entry.title+Deep.t("\n\n模组包含第三方代码，文件检查通过后仍需确认导入。"))
            .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("下载并检查"),(d,n)->download(entry)).show();
    }
    void download(OfficialMods.Entry entry){
        if(!ProfileLink.requireNetwork(game))return;
        ProgressDialog wait=new ProgressDialog(game);
        wait.setTitle(Deep.t("下载并检查模组"));wait.setMessage(entry.title);wait.setCancelable(false);
        wait.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);wait.setMax(100);wait.setIndeterminate(true);
        OfficialMods.Request task=new OfficialMods.Request();
        wait.setButton(AlertDialog.BUTTON_NEGATIVE,Deep.t("取消"),(android.content.DialogInterface.OnClickListener)null);
        wait.show();
        wait.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            v.setEnabled(false);wait.setMessage(Deep.t("正在取消…"));task.cancel();
        });
        new Thread(()->{
            try{
                DlcPack.clear(store.stage);
                AddonArchive batch=new AddonArchive(store.stage,store.base);
                File archive=File.createTempFile("download-",".part",store.stage);
                int[] last={-1};
                task.download(entry,archive,(size,total)->{
                    if(total<=0)return;
                    int percent=(int)(100L*size/total);
                    if(last[0]==percent)return;
                    last[0]=percent;
                    game.runOnUiThread(()->{
                        if(wait.isShowing()&&!task.cancelled()){
                            wait.setIndeterminate(false);wait.setProgress(percent);
                            if(percent==100)wait.setMessage(Deep.t("正在核验版本、路径和冲突…"));
                        }
                    });
                });
                batch.online(archive,entry.id);
                game.runOnUiThread(()->{
                    if(game.isFinishing()||game.isDestroyed()){discard();return;}
                    wait.dismiss();
                    if(task.cancelled()){discard();return;}
                    store.checkedDownload(entry.key());
                    preview(batch);
                });
            }catch(Exception failure){
                discard();
                game.runOnUiThread(()->{
                    if(game.isFinishing()||game.isDestroyed())return;
                    wait.dismiss();
                    if(!task.cancelled())dialog(Deep.t("未能下载或导入")).setMessage(problem(failure)+Deep.t("\n原有模组和存档未更改。"))
                        .setPositiveButton(Deep.t("重试"),(d,i)->download(entry)).setNegativeButton(Deep.t("关闭"),null).show();
                });
            }
        },"Te4Download").start();
    }
    void dlc(){
        String status=store.dlcRemovalPending()?Deep.t("待移除 · 重启生效"):store.pending?Deep.t("已有更改待重启"):store.activeDlc?Deep.t("已安装"):Deep.t("尚未安装");
        StringBuilder list=new StringBuilder();
        for(String line:store.dlc.rows.split("\n")){
            String key=line.split("\t")[2];
            list.append(store.sources.containsKey(key)?"✓ ":"– ").append(new File(key).getName()).append('\n');
        }
        AlertDialog.Builder prompt=dialog(Deep.t("资料片 DLC · ")+status)
            .setMessage(Deep.t("可逐个导入 DLC，已安装内容会保留。重启后刷新列表。")+"\n\n"+list)
            .setNegativeButton(Deep.t("关闭"),null);
        if(!store.dlcRemovalPending())prompt.setPositiveButton(Deep.t("导入 DLC"),(d,i)->
            dialog(Deep.t("导入 DLC")).setItems(new String[]{Deep.t("选择单个文件或整包"),Deep.t("选择 DLC 文件夹")},(choice,n)->{
                if(n==1){pick(FOLDER_DLC);return;}
                try{game.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),DLC);}
                catch(android.content.ActivityNotFoundException ex){transfer.message(Deep.t("无法选择文件"),Deep.t("请启用系统的文件管理器后重试。"));}
            }).show());
        if(store.dlcRemovalPending())prompt.setNeutralButton(Deep.t("撤销移除"),(d,i)->{
            try{store.cancelDlcRemoval();transfer.message(Deep.t("已撤销移除"),Deep.t("资料片会继续保留。"));}
            catch(IOException failure){transfer.message(Deep.t("无法撤销"),failure.getMessage());}
        });
        if(store.activeDlc&&!store.dlcRemovalPending())prompt.setNeutralButton(Deep.t("删除资料片"),(d,i)->dialog(Deep.t("确认移除资料片"))
            .setMessage(Deep.t("下次启动移除全部已导入的 DLC。依赖它们的存档可能无法读取，请先备份。"))
            .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("确认删除"),(x,y)->{
                try{store.scheduleDlcRemoval();transfer.message(Deep.t("已安排移除资料片"),Deep.t(RESTART)+Deep.t("\n重启前可在原处撤销。"));}
                catch(IOException failure){transfer.message(Deep.t("未能安排移除"),failure.getMessage());}
            }).show());
        prompt.show();
    }
    void mods(){
        List<String> list=new ArrayList<>();
        List<String> ids=new ArrayList<>(store.ids());
        list.add(Deep.t("＋ 导入模组 · 选择文件夹"));
        list.add(Deep.t("格式、启用与安全说明"));

        for(String id:ids)list.add((store.modRemovalPending(id)?Deep.t("待移除 · "):store.enabled(id)?Deep.t("已接入 · "):Deep.t("已停用 · "))+store.value("name.",id));
        String conflict=ModConflicts.first(store.activeMods());
        String header=conflict==null?Deep.t("外部模组 · ")+ids.size()+Deep.t(" 个"):conflict+Deep.t("\n旧角色请保留依赖，在游戏插件页为新角色只启用一套。");
        dialog(header).setItems(list.toArray(new String[0]),(d,i)->{
            if(i==0)pick(FOLDER_MODS);
            else if(i==1)transfer.message(Deep.t("导入模组"),
                Deep.t("选择一个文件夹，系统会递归检查其中的 .teaa、常用 ZIP、含多个 .teaa 的 ZIP 或含 init.lua 的单模组 ZIP。坏文件会单独跳过；只导入可信来源的 ToME 模组。内置模组受保护。\n\n")+
                Deep.t("导入后重启，在游戏主菜单「插件 / Addons」检查启用状态。点列表中的模组可停用、回退版本或删除。已有角色可能依赖特定模组，请先备份。"));
            else edit(ids.get(i-2));
        }).setNegativeButton(Deep.t("关闭"),null).show();
    }
    private boolean blocked(String id){
        String reason=store.conflict(id);
        if(reason==null)return false;
        transfer.message(Deep.t("功能重复"),reason+Deep.t("\n请在「模组导入与管理」中停用其中一项再继续。请先备份依赖它的存档。"));
        return true;
    }
    private void edit(String id){
        boolean on=store.enabled(id),removing=store.modRemovalPending(id);
        String old=store.value("oldname.",id);
        AlertDialog.Builder prompt=dialog(store.value("name.",id))
            .setMessage(Deep.t("标识  ")+id+"\n"+(removing?Deep.t("待移除，重启时释放文件"):on?Deep.t("重启后交由游戏插件页管理"):Deep.t("重启后不加载"))+
                (old.isEmpty()?"":Deep.t("\n可切换到  ")+old)+Deep.t("\n\n变更前请先备份依赖此模组的存档。"))
            .setPositiveButton(removing?Deep.t("撤销移除"):on?Deep.t("停用"):Deep.t("重新接入"),(d,i)->{
                if((removing?on:!on)&&blocked(id))return;
                if(removing){try{store.cancelModRemoval(id);transfer.message(Deep.t("已撤销移除"),Deep.t("模组仍保留，可在重启后继续使用。"));}catch(IOException e){transfer.message(Deep.t("无法撤销"),e.getMessage());}}
                else change(id,false);
            });
        if(!removing)prompt.setNegativeButton(Deep.t("删除"),(d,i)->dialog(Deep.t("确认删除模组"))
            .setMessage(Deep.t("下次启动将删除「")+store.value("name.",id)+Deep.t("」及其回退版本。依赖该模组的存档可能无法载入，请先备份。\n\n保留存档和原安装文件。重启前可撤销，之后可重新导入。"))
            .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("确认删除"),(x,y)->{
                try{
                    store.scheduleModRemoval(id);
                    transfer.message(Deep.t("已安排删除模组"),Deep.t(RESTART)+Deep.t("\n重启前可在原处撤销。"));
                }catch(IOException failure){transfer.message(Deep.t("未能删除模组"),failure.getMessage());}
            }).show());
        prompt.setNeutralButton(old.isEmpty()||removing?Deep.t("返回"):Deep.t("切换版本"),(d,i)->{if(old.isEmpty()||removing)mods();else change(id,true);});
        prompt.show();
    }
    private void change(String id,boolean revert){
        String dependency=ModConflicts.dependency(id,!store.enabled(id),store.activeMods());
        if(!revert&&dependency!=null){transfer.message(Deep.t("请检查模组依赖"),dependency);return;}
        if(store.change(id,revert))transfer.message(Deep.t("模组设置已保存"),Deep.t(RESTART));
        else transfer.message(Deep.t("无法更改模组"),Deep.t("请检查文件和剩余空间。"));
    }
    private void pick(int request){
        try{
            Intent choose=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String child=request==FOLDER_DLC?RootFolder.DLC:RootFolder.MOD;
            if(android.os.Build.VERSION.SDK_INT>=26)
                choose.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri(Exports.PROVIDER,"primary:tome4/"+child));
            game.startActivityForResult(choose,request);
        }catch(android.content.ActivityNotFoundException missing){
            transfer.message(Deep.t("无法选择文件"),Deep.t("请启用系统的文件管理器后重试。"));
        }
    }
    private InputStream open(Uri uri)throws IOException{
        if(!"content".equals(uri.getScheme()))throw new IOException(Deep.t("请使用系统文件选择器"));
        InputStream in=game.getContentResolver().openInputStream(uri);
        if(in==null)throw new IOException(Deep.t("无法打开所选文件"));
        return in;
    }
    private interface Work{Runnable run(ProgressDialog progress)throws Exception;}
    private void background(String title,boolean percent,Work task){
        ProgressDialog wait=new ProgressDialog(game);
        wait.setMessage(title);wait.setCancelable(false);
        if(percent){wait.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);wait.setMax(100);}
        wait.show();
        new Thread(()->{
            Runnable result;
            try{result=task.run(wait);}
            catch(Exception failure){
                android.util.Log.w("ToME-Import",title,failure);
                result=()->transfer.message(Deep.t("未完成导入"),failure.getMessage()+Deep.t("\n当前游戏和存档未改动。"));
            }
            final Runnable show=result;
            game.runOnUiThread(()->{
                if(!game.isDestroyed()&&!game.isFinishing()){wait.dismiss();show.run();}
            });
        },"ImportContent").start();
    }
    void receive(int request,Intent data){
        if(request==FOLDER_DLC||request==FOLDER_MODS){receiveFolder(request,data);return;}
        Set<Uri> files=new LinkedHashSet<>();
        if(data.getData()!=null)files.add(data.getData());
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++){
            Uri u=clip.getItemAt(i).getUri();if(u!=null)files.add(u);
        }
        if(files.isEmpty())return;
        if(files.size()>(request==DLC?1:AddonArchive.MAX)){
            transfer.message(Deep.t("文件过多"),request==DLC?Deep.t("请只选择一个 DLC ZIP"):Deep.t("请每批选择不超过 32 个文件"));return;
        }
        if(request==DLC){
            if(store.dlcRemovalPending()){dlc();return;}
            background(Deep.t("导入 DLC"),false,progress->{
                Uri u=files.iterator().next();
                try(InputStream in=open(u)){
                    if(displayName(u).toLowerCase(Locale.ROOT).endsWith(".zip"))store.dlc.install(in,n->{});
                    else try(DlcPack.Parts parts=store.dlc.new Parts()){
                        if(!parts.offer(in))throw new IOException(Deep.t("DLC 文件未通过校验"));
                        parts.install(n->{});
                    }
                }
                store.dlcImported();
                return ()->transfer.message(Deep.t("DLC 已导入"),Deep.t(RESTART));
            });
            return;
        }
        background(Deep.t("正在检查模组、版本与冲突…"),false,progress->{
            DlcPack.clear(store.stage);
            try{
                AddonArchive batch=new AddonArchive(store.stage,store.base);
                for(Uri file:files)try(InputStream in=open(file)){batch.add(in);}
                return ()->preview(batch);
            }catch(Exception e){DlcPack.clear(store.stage);throw e;}
        });
    }
    private void receiveFolder(int request,Intent data){
        Uri tree=data==null?null:data.getData();if(tree==null)return;
        // One-shot SAF read. A mod import must not retain access to unrelated folders.
        boolean dlc=request==FOLDER_DLC;
        if(dlc&&store.dlcRemovalPending()){dlc();return;}
        background(dlc?Deep.t("正在递归检查 DLC 文件夹…"):Deep.t("正在递归检查并导入模组…"),false,progress->{
            List<Uri> found=new ArrayList<>(); collect(tree,found,0,new int[]{0});
            if(found.isEmpty())throw new IOException(Deep.t("文件夹及子文件夹中没有可导入文件"));
            if(dlc){
                int failed=0;StringBuilder why=new StringBuilder();boolean installed=false;
                try(DlcPack.Parts parts=store.dlc.new Parts()){
                for(Uri u:found){String name=displayName(u).toLowerCase(Locale.ROOT);
                    if(!(name.endsWith(".zip")||name.endsWith(".teaac")||name.endsWith(".teaa")))continue;
                    try(InputStream in=open(u)){
                        if(name.endsWith(".zip")){store.dlc.install(in,n->{});store.dlcImported();installed=true;break;}
                        if(!parts.offer(in))failed++;
                    }
                    catch(Exception e){failed++;if(why.length()<500)why.append(displayName(u)).append("：").append(problem(e)).append('\n');}
                }
                if(!installed)try{parts.install(n->{});store.dlcImported();installed=true;}
                    catch(Exception e){failed++;if(why.length()<500)why.append(problem(e)).append('\n');}
                }
                if(!installed)throw new IOException(Deep.t("未找到匹配的 DLC 文件，跳过 ")+failed+Deep.t(" 项\n")+why);
                String summary=Deep.t(RESTART)+(failed>0?"\n"+Deep.t("已跳过 ")+failed+"\n"+why:"");
                return ()->transfer.message(Deep.t("DLC 已导入"),summary);
            }
            DlcPack.clear(store.stage);AddonArchive batch=new AddonArchive(store.stage,store.base);
            int fail=0;StringBuilder why=new StringBuilder();
            for(Uri u:found){String name=displayName(u).toLowerCase(Locale.ROOT);
                if(!(name.endsWith(".zip")||name.endsWith(".teaa")))continue;
                try(InputStream in=open(u)){batch.candidate(in);
                }catch(Exception e){fail++;if(why.length()<800)why.append(displayName(u)).append("：").append(problem(e)).append('\n');}
            }
            if(batch.mods.isEmpty()&&batch.skipped.isEmpty()){discard();throw new IOException(Deep.t("没有可用模组。失败 ")+fail+Deep.t(" 项\n")+why);}
            if(fail>0)batch.skipped.add(Deep.t("失败 ")+fail+Deep.t(" 项：\n")+why);
            return ()->preview(batch);
        });
    }
    private String displayName(Uri u){try(android.database.Cursor c=game.getContentResolver().query(u,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){return c!=null&&c.moveToFirst()?c.getString(0):Deep.t("未命名文件");}catch(Exception e){return Deep.t("未命名文件");}}
    private void collect(Uri dir,List<Uri> out,int depth,int[] count)throws IOException{
        if(!"content".equals(dir.getScheme()))throw new IOException(Deep.t("请使用系统文件夹选择器"));
        try{String id=android.provider.DocumentsContract.getTreeDocumentId(dir);Uri root=android.provider.DocumentsContract.buildDocumentUriUsingTree(dir,id);walk(dir,root,out,depth,count);}
        catch(IOException e){throw e;}
        catch(Exception e){throw new IOException(Deep.t("无法读取所选文件夹"),e);}
    }
    private void walk(Uri tree,Uri doc,List<Uri> out,int depth,int[] count)throws IOException{
        if(depth>16)throw new IOException(Deep.t("文件夹超过 16 层，请选择更具体的子目录"));
        android.database.Cursor c=null;
        try{String id=android.provider.DocumentsContract.getDocumentId(doc);Uri children=android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
            c=game.getContentResolver().query(children,new String[]{android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null);
            if(c==null)throw new IOException(Deep.t("无法列出所选目录"));
            while(c.moveToNext()){
                if(++count[0]>2000)throw new IOException(Deep.t("文件夹超过 2000 项，请选择更具体的子目录"));
                String child=c.getString(0),mime=c.getString(1);Uri u=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,child);
                if(android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(mime))walk(tree,u,out,depth+1,count);else out.add(u);
            }
        }catch(IOException e){throw e;}
        catch(Exception e){throw new IOException(Deep.t("无法读取文件夹，请检查目录授权"),e);}finally{if(c!=null)c.close();}
    }
    private void discard(){
        try{DlcPack.clear(store.stage);}
        catch(IOException e){android.util.Log.w("ToME-Import",Deep.t("清理暂存文件失败"),e);}
    }
    private void preview(AddonArchive batch){
        List<String> ids=new ArrayList<>(),names=new ArrayList<>();
        for(Map.Entry<String,AddonArchive.Mod> entry:batch.mods.entrySet()){
            String id=entry.getKey();
            AddonArchive.Mod mod=entry.getValue();
            String old=store.value("mod.",id);
            if(old.equals(mod.hash)&&store.enabled(id)&&!store.modRemovalPending(id)){batch.skipped.add(id+Deep.t(" · 已导入"));continue;}
            String why=store.conflict(id);
            if(why!=null){batch.skipped.add(why+Deep.t(" 请先在模组管理中停用另一项。"));continue;}
            ids.add(id);
            names.add((old.isEmpty()?Deep.t("新增"):old.equals(mod.hash)?Deep.t("重新接入"):Deep.t("更新 ")+store.value("name.",id)+" →")+
                      "  "+mod.label+"\n"+mod.id+("better_item_desc".equals(id)?
                          Deep.t(" · 与内置中文物品描述二选一。默认不启用，重启后在游戏「插件」中切换。"):
                          "improved_combat_text_v2e_cjk".equals(id)?Deep.t(" · 与原版飘字二选一，请重启后在「插件」中切换。"):
                          "arcanum-patches".equals(id)?Deep.t(" · 需同时接入 Arcanum 本体。"):""));
        }
        String skip=TextUtils.join("\n",batch.skipped);
        if(ids.isEmpty()){discard();transfer.message(Deep.t("没有需要导入的模组"),skip);return;}
        Set<String> picked=new LinkedHashSet<>();
        boolean[] selected=new boolean[ids.size()];
        boolean overlapping=false;
        for(int i=0;i<ids.size();i++){
            String id=ids.get(i);
            if(ModConflicts.conflict(id,ids)!=null){
                overlapping=true;
                names.set(i,names.get(i)+" · "+ModConflicts.title(id)+Deep.t("（与同功能项二选一）"));
            }else{selected[i]=true;picked.add(id);}
        }
        AlertDialog.Builder prompt=dialog(overlapping?Deep.t("勾选可信模组 · 同功能二选一\n已取消重复项的默认勾选，可能影响存档"):Deep.t("确认导入 · 仅勾选可信模组\n模组含 Lua 代码，可能影响存档"))
            .setMultiChoiceItems(names.toArray(new String[0]),selected,(d,i,on)->{
                ModConflicts.choose(picked,ids.get(i),on);
                for(int j=0;j<ids.size();j++){
                    selected[j]=picked.contains(ids.get(j));
                    ((AlertDialog)d).getListView().setItemChecked(j,selected[j]);
                }
            })
            .setOnCancelListener(d->discard()).setNegativeButton(Deep.t("取消"),(d,i)->discard())
            .setPositiveButton(Deep.t("确认导入"),(d,i)->{
                if(picked.isEmpty()){discard();return;}
                background(Deep.t("正在保存模组…"),false,progress->{
                    try{store.commit(batch,picked);}finally{discard();}
                    return ()->transfer.message(Deep.t("已导入 ")+picked.size()+Deep.t(" 个模组"),Deep.t(RESTART)+
                        Deep.t("\n在游戏主菜单「插件 / Addons」检查启用状态。"));
                });
            });
        if(batch.skipped.isEmpty())prompt.show();
        else dialog(Deep.t("已跳过 ")+batch.skipped.size()+Deep.t(" 项")).setMessage(skip)
            .setPositiveButton(Deep.t("继续"),(d,i)->prompt.show()).setNegativeButton(Deep.t("取消"),(d,i)->discard())
            .setOnCancelListener(d->discard()).show();
    }
}
