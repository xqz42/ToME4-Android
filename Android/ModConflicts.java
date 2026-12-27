package org.tome.mobilelab;

import java.util.*;

/** Only proven duplicate implementations, matched by init.lua ID, never by title. */
final class ModConflicts {
    private ModConflicts(){}
    private static final Map<String,String> LABEL=new LinkedHashMap<>();
    static {
        LABEL.put("zomnibus","ZOmnibus 综合包");
        LABEL.put("zomnibus_lite","ZOmnibus Lite");
        LABEL.put("store_wishlist","商店愿望清单");
        LABEL.put("compare","增强装备对比");
        LABEL.put("mod-descriptions","中文物品描述");
        LABEL.put("better_item_desc","Better Item Description");
        LABEL.put("improved_combat_text_v2e","战斗飘字 Custom Edit");
        LABEL.put("improved_combat_text_v2e_cjk","战斗飘字中日韩字体");
    }
    static String title(String id){return LABEL.containsKey(id)?Deep.t(LABEL.get(id)):id;}
    static boolean omnibus(String id){return "zomnibus".equals(id)||"zomnibus_lite".equals(id);}
    static boolean duplicate(String a,String b){
        if(a.equals(b))return false;
        if(omnibus(a))return omnibus(b)||"compare".equals(b)||"store_wishlist".equals(b);
        if(omnibus(b))return duplicate(b,a);
        if(("improved_combat_text_v2e".equals(a)&&"improved_combat_text_v2e_cjk".equals(b))||
           ("improved_combat_text_v2e".equals(b)&&"improved_combat_text_v2e_cjk".equals(a)))return true;
        return ("mod-descriptions".equals(a)&&"better_item_desc".equals(b))||
               ("mod-descriptions".equals(b)&&"better_item_desc".equals(a));
    }
    static String describe(String a,String b){
        String cause=omnibus(a)||omnibus(b)?Deep.t("综合包已含增强装备对比和商店愿望清单。重复加载对比会使切换戒指失效。"):
            a.startsWith("improved_combat_text_")?Deep.t("两者会同时接管战斗飘字。"):
            Deep.t("两个模组会同时改写装备属性说明。");
        return title(a)+Deep.t(" 与 ")+title(b)+Deep.t(" 请二选一。")+cause;
    }
    static String conflict(String id,Collection<String> selected){
        for(String other:selected)if(duplicate(id,other))return describe(id,other);
        return null;
    }
    static String first(Collection<String> ids){
        for(String id:ids){
            String why=conflict(id,ids);
            if(why!=null)return why;
        }
        return null;
    }
    static String missingBase(Collection<String> ids){
        return ids.contains("arcanum-patches")&&!ids.contains("arcanum")?Deep.t("Arcanum 修复包需要法系职业本体。请一起接入，或先停用修复包。"):null;
    }
    static String dependency(String id,boolean on,Collection<String> active){
        if(!"arcanum".equals(id)&&!"arcanum-patches".equals(id))return null;
        Set<String> next=new HashSet<>(active);
        if(on)next.add(id);else next.remove(id);
        return missingBase(next);
    }
    static void choose(Set<String> chosen,String id,boolean on){
        if(!on){chosen.remove(id);return;}
        for(Iterator<String> it=chosen.iterator();it.hasNext();)if(duplicate(id,it.next()))it.remove();
        chosen.add(id);
    }
}
