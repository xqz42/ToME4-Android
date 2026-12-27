package org.tome.mobilelab;

import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** UI-thread only. All controls on the surface share one panel and one edit transaction.
 * Old unqualified properties seed pre-existing panels once, never new panels.
 * Explicit deck/strip/move/style keys already carry their own slot number. */
final class PanelPrefs {
    private final SharedPreferences disk;
    private Map<String,Object> draft;
    private String prefix;
    PanelPrefs(SharedPreferences disk){
        this.disk=disk;
        select(disk.getInt("slot",1));
    }
    static boolean scoped(String key){
        return !key.equals("safe")&&!key.equals("slot")&&!key.equals("panels")&&!key.equals("nextPanel")
            &&!key.startsWith("name-")&&!key.startsWith("style-")&&!key.startsWith("strips-")
            &&!key.startsWith("move-")&&!key.startsWith("deck-v1-")&&!key.startsWith("panel-");
    }
    private static String prefix(int slot){return "panel-"+slot+"-";}
    private String key(String k){return scoped(k)?prefix+k:k;}
    void select(int slot){
        if(draft!=null)throw new IllegalStateException(Deep.t("请先保存或取消编辑"));
        prefix=prefix(slot);
        if(disk.contains(prefix+"initialized"))return;
        SharedPreferences.Editor e=disk.edit();
        boolean migrated=false;
        for(Map.Entry<String,?> item:disk.getAll().entrySet()){
            String k=item.getKey();
            if(scoped(k)&&!disk.contains(prefix+k)){write(e,prefix+k,item.getValue());migrated=true;}
        }
        if(migrated)e.putBoolean(prefix+"initialized",true).apply();
    }
    void create(SharedPreferences.Editor e,int slot,boolean copy){
        String dest=prefix(slot);
        if(copy)for(Map.Entry<String,?> item:disk.getAll().entrySet()){
            String k=item.getKey();
            if(k.startsWith(prefix))write(e,dest+k.substring(prefix.length()),item.getValue());
        }
        e.putBoolean(dest+"initialized",true);
    }
    void removePanel(SharedPreferences.Editor e){
        for(String k:disk.getAll().keySet())if(k.startsWith(prefix))e.remove(k);
    }
    void begin(){if(draft==null)draft=new HashMap<>();}
    void cancel(){draft=null;}
    boolean save(){
        if(draft==null)return false;
        SharedPreferences.Editor e=disk.edit();
        for(Map.Entry<String,Object> item:draft.entrySet())write(e,item.getKey(),item.getValue());
        if(!e.commit())return false;
        draft=null;
        return true;
    }
    private static void write(SharedPreferences.Editor e,String k,Object v){
        if(v==null)e.remove(k);
        else if(v instanceof String)e.putString(k,(String)v);
        else if(v instanceof Boolean)e.putBoolean(k,(boolean)v);
        else if(v instanceof Integer)e.putInt(k,(int)v);
        else if(v instanceof Float)e.putFloat(k,(float)v);
        else throw new IllegalArgumentException(Deep.t("不能保存面板属性 ")+k);
    }
    Map<String,Object> getAll(){
        Map<String,Object> all=new HashMap<>(disk.getAll()),out=new HashMap<>();
        if(draft!=null)all.putAll(draft);
        for(Map.Entry<String,Object> item:all.entrySet()){
            String k=item.getKey();
            if(item.getValue()==null)continue;
            if(k.startsWith(prefix))out.put(k.substring(prefix.length()),item.getValue());
            else if(!scoped(k)&&!k.startsWith("panel-"))out.put(k,item.getValue());
        }
        return out;
    }
    boolean contains(String k){
        String name=key(k);
        return draft!=null&&draft.containsKey(name)?draft.get(name)!=null:disk.contains(name);
    }
    private boolean changed(String k){return draft!=null&&draft.containsKey(k);}
    private Object staged(String k,Object fallback){
        Object v=draft.get(k);return v==null?fallback:v;
    }
    int getInt(String k,int fallback){
        String name=key(k);return changed(name)?(int)staged(name,fallback):disk.getInt(name,fallback);
    }
    boolean getBoolean(String k,boolean fallback){
        String name=key(k);return changed(name)?(boolean)staged(name,fallback):disk.getBoolean(name,fallback);
    }
    float getFloat(String k,float fallback){
        String name=key(k);return changed(name)?(float)staged(name,fallback):disk.getFloat(name,fallback);
    }
    String getString(String k,String fallback){
        String name=key(k);return changed(name)?(String)staged(name,fallback):disk.getString(name,fallback);
    }
    SharedPreferences.Editor edit(){return new Changes();}
    private final class Changes implements SharedPreferences.Editor {
        private final Map<String,Object> entries=new HashMap<>();
        private Changes put(String k,Object v){entries.put(key(k),v);return this;}
        public Changes putString(String k,String v){return put(k,v);}
        public Changes putInt(String k,int v){return put(k,v);}
        public Changes putFloat(String k,float v){return put(k,v);}
        public Changes putBoolean(String k,boolean v){return put(k,v);}
        public Changes remove(String k){return put(k,null);}
        public Changes putLong(String k,long v){throw new UnsupportedOperationException();}
        public Changes putStringSet(String k,Set<String> v){throw new UnsupportedOperationException();}
        public Changes clear(){throw new UnsupportedOperationException();}
        private boolean publish(boolean sync){
            if(draft!=null)draft.putAll(entries);
            else {
                SharedPreferences.Editor e=disk.edit();
                for(Map.Entry<String,Object> item:entries.entrySet())write(e,item.getKey(),item.getValue());
                if(sync)return e.commit();
                e.apply();
            }
            return true;
        }
        public void apply(){publish(false);}
        public boolean commit(){return publish(true);}
    }
}
