package org.tome.mobilelab;

import android.content.Context;
import android.content.SharedPreferences;
import android.system.Os;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Imported files are private and separate from player homes. The SDL tree is immutable while in use. */
final class ContentStore {
    final File original,mods,stage;
    final SharedPreferences prefs;
    final String base;
    final DlcPack dlc;
    final Map<String,File> sources=new HashMap<>();
    final List<String> warnings=new ArrayList<>();
    final boolean activeDlc;
    volatile boolean pending;
    private final String inventory;
    private static final String RUNNING="external-in-session";
    private static final String DLC_DISABLED="dlc-disabled";
    private static final String REMOVE_DLC="remove-dlc-on-start";
    private static final String REMOVE_MOD="remove-mod-on-start.";

    static SharedPreferences prefs(Context context){return context.getSharedPreferences("game-content",0);}
    int downloads(String key){return prefs.getInt("download."+key,0);}
    void checkedDownload(String key){
        int before=downloads(key);
        if(before<Integer.MAX_VALUE)prefs.edit().putInt("download."+key,before+1).apply();
    }
    static boolean interrupted(Context context){return prefs(context).getBoolean(RUNNING,false);}
    static void finished(Context context){if(interrupted(context))prefs(context).edit().remove(RUNNING).commit();}
    static void disableAll(Context context){
        SharedPreferences p=prefs(context);
        SharedPreferences.Editor e=p.edit().remove(RUNNING);
        for(String k:p.getAll().keySet())if(k.startsWith("mod."))e.putBoolean("off."+k.substring(4),true);
        if(!e.commit())throw new IllegalStateException(Deep.t("无法保存停用设置"));
    }
    ContentStore(Context context,File root,byte[] index,byte[] catalog)throws IOException {
        prefs=prefs(context);
        base=new String(index,StandardCharsets.UTF_8);
        original=new File(root,DlcPack.hex(DlcPack.sha().digest(index)));
        mods=new File(context.getFilesDir(),"external-addons");
        stage=new File(mods,".incoming");
        applyModRemovals();
        dlc=new DlcPack(root,index,catalog);
        DlcPack.clear(stage);
        DlcPack.clear(dlc.stage);
        DlcPack.clear(new File(dlc.stage.getParentFile(),".dlc-parts"));
        if(dlcRemovalPending()){
            if(!prefs.edit().putBoolean(DLC_DISABLED,true).commit())throw new IOException(Deep.t("无法保存资料片停用设置"));
            try{
                for(String row:dlc.rows.split("\n")){
                    String[] fields=row.split("\t");
                    ContentDeletion.cached(original,dlc.folder,fields[2],fields[0]);
                }
                if(!prefs.edit().remove(REMOVE_DLC).commit())warnings.add(Deep.t("资料片已停用，下次启动将再次检查。"));
            }catch(IOException failure){warnings.add(Deep.t("资料片已停用，下次启动重试移除：")+failure.getMessage());}
        }
        StringBuilder rows=new StringBuilder(base);
        boolean disabled=prefs.getBoolean(DLC_DISABLED,false);
        File from=disabled?null:dlc.installed();
        activeDlc=from!=null;
        if(activeDlc){
            rows.append(dlc.rows);
            for(String line:dlc.rows.split("\n")){
                String key=line.split("\t")[2];
                sources.put(key,new File(from,key));
            }
        }else if(!disabled&&(dlc.folder.exists()||dlc.legacy.exists())){
            warnings.add(Deep.t("DLC 文件不完整，已保留原文件。请重新导入配套 ZIP，再打开依赖它的存档。"));
        }
        boolean running=false;
        for(String id:ids()){
            if(!enabled(id))continue;
            String hash=value("mod.",id);
            if(!id.matches("[a-z0-9_-]{1,96}")||!hash.matches("[a-f0-9]{64}"))throw new IOException(Deep.t("模组索引异常"));
            String name="game/addons/tome-"+id+".teaa";
            File f=blob(hash);
            if(!f.isFile()||!DlcPack.hash(f).equals(hash)||base.contains("\t"+name+"\n")){
                warnings.add(Deep.t("外部模组 ")+id+Deep.t(" 无法校验或与内置文件冲突，已停止加载。"));
                continue;
            }
            sources.put(name,f);
            rows.append(hash).append('\t').append(f.length()).append('\t').append(name).append('\n');
            running=true;
        }
        inventory=rows.toString();
        if(!prefs.edit().putBoolean(RUNNING,running).commit())throw new IOException(Deep.t("无法记录模组启动状态"));
    }
    byte[] index(){return inventory.getBytes(StandardCharsets.UTF_8);}
    String value(String field,String id){return prefs.getString(field+id,"");}
    boolean enabled(String id){return !prefs.getBoolean("off."+id,false);}
    Set<String> activeMods(){
        Set<String> result=ids();
        for(Iterator<String> it=result.iterator();it.hasNext();){
            String id=it.next();
            if(!enabled(id)||modRemovalPending(id))it.remove();
        }
        return result;
    }
    String conflict(String id){return ModConflicts.conflict(id,activeMods());}
    File blob(String hash){return new File(mods,hash+".teaa");}
    Set<String> ids(){
        Set<String> ids=new TreeSet<>();
        for(String k:prefs.getAll().keySet())if(k.startsWith("mod."))ids.add(k.substring(4));
        return ids;
    }
    synchronized void commit(AddonArchive batch,Set<String> selected)throws IOException {
        String why=ModConflicts.first(selected);
        if(why!=null)throw new IOException(why);
        if(selected.contains("arcanum-patches")){
            Set<String> next=activeMods();
            next.addAll(selected);
            why=ModConflicts.missingBase(next);
            if(why!=null)throw new IOException(why);
        }
        for(String id:selected){
            why=conflict(id);
            if(why!=null)throw new IOException(why);
        }
        SharedPreferences.Editor edit=prefs.edit();
        for(String id:selected){
            AddonArchive.Mod m=batch.mods.get(id);
            File dest=blob(m.hash);
            if(!dest.isFile()||!DlcPack.hash(dest).equals(m.hash)){
                if(!m.file.renameTo(dest))throw new IOException(Deep.t("无法保存 ")+id);
            }
            String previous=value("mod.",id);
            if(!previous.isEmpty()&&!previous.equals(m.hash)){
                edit.putString("old."+id,previous).putString("oldname."+id,value("name.",id));
            }
            edit.putString("mod."+id,m.hash).putString("name."+id,m.label).remove("off."+id)
                .remove(REMOVE_MOD+id);
        }
        if(!edit.commit())throw new IOException(Deep.t("无法保存模组清单"));
    }
    boolean change(String id,boolean revert){
        if(!revert&&ModConflicts.dependency(id,!enabled(id),activeMods())!=null)return false;
        if(!revert&&!enabled(id)&&conflict(id)!=null)return false;
        SharedPreferences.Editor edit=prefs.edit();
        if(!revert)edit.putBoolean("off."+id,enabled(id));
        else{
            String old=value("old.",id);
            if(old.isEmpty()||!blob(old).isFile())return false;
            edit.putString("old."+id,value("mod.",id)).putString("oldname."+id,value("name.",id))
                .putString("mod."+id,old).putString("name."+id,value("oldname.",id));
        }
        return edit.commit();
    }
    synchronized void scheduleModRemoval(String id)throws IOException {
        String dependency=ModConflicts.dependency(id,false,activeMods());
        if(dependency!=null)throw new IOException(dependency);
        if(!id.matches("[a-z0-9_-]{1,96}"))throw new IOException(Deep.t("模组标识异常"));
        if(!prefs.edit().putBoolean(REMOVE_MOD+id,true).commit())throw new IOException(Deep.t("无法安排模组移除"));
    }
    synchronized void cancelModRemoval(String id)throws IOException {
        String dependency=ModConflicts.dependency(id,enabled(id),activeMods());
        if(dependency!=null)throw new IOException(dependency);
        String reason=conflict(id);
        if(enabled(id)&&reason!=null)throw new IOException(reason);
        if(!prefs.edit().remove(REMOVE_MOD+id).commit())throw new IOException(Deep.t("无法撤销模组移除"));
    }
    boolean modRemovalPending(String id){return prefs.getBoolean(REMOVE_MOD+id,false);}
    synchronized void cancelDlcRemoval()throws IOException {
        if(!prefs.edit().remove(REMOVE_DLC).commit())throw new IOException(Deep.t("无法撤销资料片移除"));
        pending=false;
    }
    boolean dlcRemovalPending(){return prefs.getBoolean(REMOVE_DLC,false);}
    private void applyModRemovals()throws IOException {
        for(String key:prefs.getAll().keySet())if(key.startsWith(REMOVE_MOD)){
            String id=key.substring(REMOVE_MOD.length());
            if(!id.matches("[a-z0-9_-]{1,96}"))throw new IOException(Deep.t("模组标识异常"));
            if(!prefs.edit().putBoolean("off."+id,true).commit())throw new IOException(Deep.t("无法停用待移除模组"));
            // Keep the manifest until both cached links and unreferenced blobs are gone.
            try{
                String name="game/addons/tome-"+id+".teaa";
                for(String hash:new String[]{value("mod.",id),value("old.",id)}){
                    if(hash.isEmpty())continue;
                    if(!hash.matches("[a-f0-9]{64}"))throw new IOException(Deep.t("模组索引异常"));
                    if(!base.contains("\t"+name+"\n"))ContentDeletion.cached(original,null,name,hash);
                    if(!referencedExcept(hash,id))
                        ContentDeletion.deleteChild(mods,blob(hash),"[a-f0-9]{64}\\.teaa");
                }
                if(!prefs.edit().remove("mod."+id).remove("name."+id).remove("off."+id)
                        .remove("old."+id).remove("oldname."+id).remove(key).commit())
                    throw new IOException(Deep.t("无法清除模组移除记录"));
            }catch(IOException failure){warnings.add(Deep.t("模组 ")+id+Deep.t(" 已停用，下次启动重试移除：")+failure.getMessage());}
        }
    }
    private boolean referencedExcept(String hash,String id){
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
            String key=entry.getKey();
            if((key.startsWith("mod.")||key.startsWith("old."))&&!key.equals("mod."+id)&&!key.equals("old."+id)&&hash.equals(entry.getValue()))return true;
        }
        return false;
    }
    synchronized void dlcImported()throws IOException{
        if(!prefs.edit().remove(DLC_DISABLED).remove(REMOVE_DLC).commit())throw new IOException(Deep.t("无法记录资料片安装状态"));
        pending=true;
    }
    synchronized void scheduleDlcRemoval()throws IOException {
        if(!prefs.edit().putBoolean(REMOVE_DLC,true).commit())throw new IOException(Deep.t("无法安排资料片移除"));
        pending=true;
    }
    // Hard-link immutable, already verified inputs when supported. Start falls back to a verified copy.
    File reusable(String name){
        File added=sources.get(name);
        if(added!=null)return added;
        File file=new File(original,name);
        if(!file.isFile())file=new File(dlc.legacy,name);
        return file;
    }
    static boolean linkVerified(File file,File dst) {
        try{Os.link(file.getPath(),dst.getPath());return true;}
        catch(android.system.ErrnoException unsupported){return false;}
    }
}
