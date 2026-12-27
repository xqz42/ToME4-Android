package org.tome.mobilelab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Inspect standard ToME addons as data. Only T-Engine loads Lua, after confirmation and restart. */
final class AddonArchive {
    static final int MAX=32;
    private static final long MIB=1048576L;
    private final File work;
    private final Set<String> reserved=new HashSet<>();
    private long input=256*MIB,expanded=512*MIB;
    private int entries,files;
    private final byte[] buffer=new byte[65536];
    final Map<String,Mod> mods=new LinkedHashMap<>();
    final List<String> skipped=new ArrayList<>();
    static final class Mod {
        final String id,label,hash;
        final File file;
        Mod(String id,String label,File file)throws IOException{
            this.id=id;this.label=label;this.file=file;hash=DlcPack.hash(file);
        }
    }
    AddonArchive(File stage,String base)throws IOException {
        work=stage;
        DlcPack.mkdir(work);
        for(String row:base.split("\n")){
            String name=row.split("\t")[2];
            if(name.startsWith("game/addons/tome-")&&name.endsWith(".teaa"))
                reserved.add(name.substring("game/addons/tome-".length(),name.length()-5).toLowerCase(Locale.ROOT));
        }
        Collections.addAll(reserved,"orcs","ashes-urhrok","cults","steamui");
    }
    private File temp()throws IOException{return File.createTempFile("addon-",".part",work);}
    private AddonArchive(AddonArchive owner){
        work=owner.work;
        reserved.addAll(owner.reserved);
        input=owner.input;expanded=owner.expanded;entries=owner.entries;
    }
    /** Keep one byte/entry budget across the folder but isolate partially parsed archives. */
    void candidate(InputStream data)throws IOException{
        AddonArchive one=new AddonArchive(this);
        try{one.add(data);}
        finally{input=one.input;expanded=one.expanded;entries=one.entries;}
        for(Map.Entry<String,Mod> entry:one.mods.entrySet()){
            Mod existing=mods.get(entry.getKey()),next=entry.getValue();
            if(existing!=null){
                skipped.add(next.id+(existing.hash.equals(next.hash)?Deep.t(" · 重复"):Deep.t(" · 不同版本，保留先扫描到的版本")));
            }else if(mods.size()>=MAX)skipped.add(next.id+Deep.t(" · 超出 32 个模组上限"));
            else mods.put(entry.getKey(),next);
        }
        skipped.addAll(one.skipped);
    }
    private static IOException bad(String why){return new IOException(Deep.t("模组检查失败 · ")+why);}
    private static void path(String name)throws IOException {
        if(name.length()>512||name.startsWith("/")||name.contains("\\")||name.contains(":")||
           name.contains("//")||name.indexOf('\0')!=-1)throw bad(Deep.t("文件路径异常"));
        for(String p:name.split("/"))if(p.equals("..")||p.equals("."))throw bad(Deep.t("文件路径越界"));
        if(name.toLowerCase(Locale.ROOT).matches(".*\\.(so|dll|dylib|dex|apk|exe|luac|teaac)$"))
            throw bad(Deep.t("不能导入可执行文件、字节码或资料片。DLC 请使用专用入口"));
    }
    private void copy(InputStream in,OutputStream out,ZipEntry item)throws IOException{
        long size=0;
        CRC32 crc=new CRC32();
        for(int n;(n=in.read(buffer))!=-1;){
            if(item==null)input-=n;else expanded-=n;
            if(input<0||expanded<0)throw bad(Deep.t("单批文件最多 256 MiB，展开后最多 512 MiB"));
            if((size+=n)>128*MIB&&item!=null)throw bad(Deep.t("单个条目超过 128 MiB"));
            if(item!=null){
                if(size==n&&n>0&&buffer[0]==27&&item.getName().toLowerCase(Locale.ROOT).endsWith(".lua"))
                    throw bad(Deep.t("请使用 Lua 源文件版模组"));
                crc.update(buffer,0,n);
            }
            if(out!=null)out.write(buffer,0,n);
        }
        if(item!=null&&(size!=item.getSize()||crc.getValue()!=item.getCrc()))throw bad(Deep.t("压缩包不完整"));
    }
    private List<ZipEntry> entries(ZipFile zip)throws IOException{
        List<ZipEntry> items=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){
            ZipEntry e=it.nextElement();
            String name=e.getName();
            path(name);
            if(++entries>16000||!seen.add(name.toLowerCase(Locale.ROOT)))throw bad(Deep.t("条目过多或路径重复"));
            if(e.isDirectory())continue;
            if(e.getSize()<0||e.getSize()>128*MIB)throw bad(Deep.t("条目大小无效"));
            if(name.endsWith("/init.lua")||name.equals("init.lua")){
                if(e.getSize()>256*1024)throw bad(Deep.t("init.lua 过大"));
            }
            items.add(e);
        }
        return items;
    }
    // A catalog result is a single named addon. Never let an unrelated
    // bundle or a different short_name silently turn this into an update.
    void online(File source,String expected)throws IOException{
        if(!source.getCanonicalFile().getParentFile().equals(work.getCanonicalFile())||
           !source.isFile()||source.length()>input||files!=0)throw bad(Deep.t("无效的暂存文件"));
        input-=source.length();
        try(ZipFile zip=new ZipFile(source)){
            inspect(source,zip,entries(zip),expected);
        }
    }
    void add(InputStream stream)throws IOException{
        File source=temp();
        try(FileOutputStream sink=new FileOutputStream(source)){copy(stream,sink,null);}
        try(ZipFile zip=new ZipFile(source)){
            List<ZipEntry> items=entries(zip);
            if(zip.getEntry("init.lua")!=null){
                inspect(source,zip,items);
                return;
            }
            int count=0;
            for(ZipEntry item:items){
                String name=item.getName().toLowerCase(Locale.ROOT);
                if(!name.endsWith(".teaa"))continue;
                if(++count>MAX)throw bad(Deep.t("一次最多导入 32 个模组"));
                File file=temp();
                try(InputStream in=zip.getInputStream(item);FileOutputStream out=new FileOutputStream(file)){
                    copy(in,out,item);
                }
                try(ZipFile inner=new ZipFile(file)){inspect(file,inner,entries(inner));}
            }
            if(count>0)return;
            // A source ZIP downloaded with one enclosing directory.
            if(items.isEmpty())throw bad(Deep.t("空压缩包"));
            String name=items.get(0).getName();
            String prefix=name.substring(0,name.indexOf('/')+1);
            if(prefix.isEmpty()||zip.getEntry(prefix+"init.lua")==null)
                throw bad(Deep.t("请选择 .teaa、含 .teaa 的 ZIP 或含 init.lua 的单模组 ZIP"));
            File file=temp();
            try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(file))){
                for(ZipEntry item:items){
                    if(!item.getName().startsWith(prefix))throw bad(Deep.t("单模组 ZIP 目录不唯一"));
                    out.putNextEntry(new ZipEntry(item.getName().substring(prefix.length())));
                    try(InputStream in=zip.getInputStream(item)){copy(in,out,item);}
                    out.closeEntry();
                }
            }
            try(ZipFile inner=new ZipFile(file)){inspect(file,inner,entries(inner));}
        }catch(ZipException|IllegalArgumentException e){throw bad(Deep.t("无法读取压缩包，请检查格式和完整性"));}
    }
    private static String field(String text,String name,String value,boolean required)throws IOException {
        Matcher m=Pattern.compile("(?m)^[ \\t]*"+name+"[ \\t]*=[ \\t]*"+value).matcher(text);
        if(!m.find()){
            if(required)throw bad(Deep.t("init.lua 缺少可识别的 ")+name);
            return "";
        }
        String found=m.group(1);
        if(m.find())throw bad(Deep.t("init.lua 重复定义 ")+name);
        return found;
    }
    private void inspect(File file,ZipFile zip,List<ZipEntry> items)throws IOException{
        inspect(file,zip,items,null);
    }
    private void inspect(File file,ZipFile zip,List<ZipEntry> items,String expected)throws IOException{
        if(++files>MAX)throw bad(Deep.t("一次最多导入 32 个模组"));
        ByteArrayOutputStream head=new ByteArrayOutputStream();
        for(ZipEntry item:items){
            String path=item.getName();
            if(path.toLowerCase(Locale.ROOT).endsWith(".teaa"))throw bad(Deep.t("请勿嵌套多层模组"));
            try(InputStream in=zip.getInputStream(item)){copy(in,path.equals("init.lua")?head:null,item);}
        }
        if(head.size()==0)throw bad(Deep.t("找不到根目录 init.lua"));
        String init=new String(head.toByteArray(),StandardCharsets.UTF_8).replace("\uFEFF","");
        String literal="[\"']([A-Za-z0-9_-]{1,96})[\"']";
        String id=field(init,"short_name",literal,true);
        if(expected!=null&&!expected.equalsIgnoreCase(id))throw bad(Deep.t("文件标识与官网条目不一致"));
        if(!field(init,"for_module",literal,true).equals("tome"))throw bad(Deep.t("仅支持 ToME 游戏模组，禁止替换启动模块"));
        String version="\\{\\s*([0-9]{1,4}\\s*,\\s*[0-9]{1,4}\\s*,\\s*[0-9]{1,4})\\s*,?\\s*\\}";
        String game=field(init,"version",version,true).replaceAll("\\s","").replace(',','.');
        if(!game.matches("1\\.[0-7]\\.[0-9]+"))throw bad(id+Deep.t(" 需要其他游戏版本 ")+game);
        field(init,"weight","(-?[0-9]+)",true);
        String title=field(init,"long_name","[\"']([^\\r\\n]{1,160}?)[\"'][ \\t]*[;,]?[ \\t]*(?:--|$)",true);
        String ver=field(init,"addon_version",version,false).replaceAll("\\s","").replace(',','.');
        String key=id.toLowerCase(Locale.ROOT);
        if(reserved.contains(key)){skipped.add(id+Deep.t(" · 已内置或由 DLC 提供"));return;}
        Mod mod=new Mod(id,title+(ver.isEmpty()?"":" "+ver),file);
        Mod old=mods.get(key);
        if(old!=null){
            if(!old.hash.equals(mod.hash))throw bad(Deep.t("同批存在两个版本的 ")+id+Deep.t("，请只选一个"));
            skipped.add(id+Deep.t(" · 已选过"));
        }else mods.put(key,mod);
    }
}
