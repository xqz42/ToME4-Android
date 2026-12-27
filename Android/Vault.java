package org.tome.mobilelab;

import android.content.*;
import org.json.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.zip.*;

/** Portable v1 archive. Nothing in an import is written over live game files. */
final class Vault {
    static final int UI=1, SAVES=2, BOTH=3;
    static final String GAME="1.7.6", ENGINE="1.7.6", TREE=".t-engine/4.0";
    static final long LIMIT=4L*1024*1024*1024;
    static final int JSON_LIMIT=16*1024*1024;
    static final String FORMAT="org.tome.mobile.backup";
    final Context app;
    final SharedPreferences ui,state;
    final File root,previous;
    final byte[] buffer=new byte[65536];

    Vault(Context c){
        app=c;root=c.getFilesDir();ui=c.getSharedPreferences("ui",0);state=c.getSharedPreferences("transfer",0);
        previous=new File(root,"before-import.zip");
    }
    static File home(Context c){
        return new File(c.getFilesDir(),c.getSharedPreferences("transfer",0).getString("active","player"));
    }
    static void require(boolean condition,String message) throws IOException{
        if(!condition)throw new IOException(message);
    }
    static void clean(File f){
        if(f==null)return;
        File[] files=f.listFiles();if(files!=null)for(File child:files)clean(child);
        f.delete();
    }
    static void activate(Context c)throws IOException{
        SharedPreferences p=c.getSharedPreferences("transfer",0);
        String next=p.getString("pending",null);
        if(next==null)return;
        require(next.matches("restore-[0-9a-f-]+")&&new File(c.getFilesDir(),next+"/"+TREE).isDirectory(),Deep.t("待恢复存档不可用"));
        String old=p.getString("active","player");
        require(p.edit().putString("active",next).remove("pending").commit(),Deep.t("无法切换存档"));
        // Keep the original player folder and the automatic recovery ZIP.
        if(old.matches("restore-[0-9a-f-]+")&&!old.equals(next))clean(new File(c.getFilesDir(),old));
    }
    static String type(Object value)throws IOException{
        if(value instanceof Boolean)return "bool";
        if(value instanceof Integer)return "int";
        if(value instanceof Float)return "float";
        if(value instanceof String)return "str";
        throw new IOException(Deep.t("未知设置类型"));
    }
    JSONObject preferences()throws Exception{
        JSONObject result=new JSONObject();
        for(Map.Entry<String,?> e:ui.getAll().entrySet()){
            result.put(e.getKey(),new JSONArray().put(type(e.getValue())).put(e.getValue()));
        }
        return result;
    }
    static void layout(String raw)throws Exception{
        JSONArray a=new JSONArray(raw);
        require(a.length()<=4096,Deep.t("面板按键过多"));
        for(int j=0;j<a.length();j++){
            JSONArray row=a.getJSONArray(j);
            boolean current=(row.length()==15||row.length()==18||row.length()==19)&&row.get(14) instanceof Integer&&row.getInt(14)==2;
            require(row.length()==10||row.length()==13||((row.length()==14||current)&&row.get(13) instanceof Boolean),Deep.t("不支持的按钮格式"));
            require(row.get(8) instanceof Number&&row.getDouble(8)==Math.rint(row.getDouble(8))&&
                (current?row.getDouble(8)>=40&&row.getDouble(8)<=570:row.getDouble(8)>=75&&row.getDouble(8)<=300),Deep.t("按键宽度无效"));
            if(row.length()==19)require(row.get(18) instanceof Integer&&row.getInt(18)>=1&&row.getInt(18)<=5,"Invalid mouse action");
            if(row.length()>=18){
                for(int n=15;n<18;n++)require(row.get(n) instanceof Integer,"Invalid button style");
                int r=row.getInt(15),s=row.getInt(16),f=row.getInt(17);
                require(r>=-1&&r<=50&&s>=-1&&s<=8&&(f==-1||f>=60&&f<=160),"Invalid button style");
            }
            Deck.Item b=new Deck.Item(row);
            require(b.label.length()<=64&&b.code>0&&b.code<Board.names.length&&Board.names[b.code]!=null
                &&(b.mods&~1345)==0&&b.group>=0&&b.group<=2&&b.x>=0&&b.x<=1&&b.y>=0&&b.y<=1
                &&b.size>=60&&b.size<=190&&b.alpha>=12&&b.alpha<=100&&b.width>=40&&b.width<=570,Deep.t("按钮数据不兼容"));
            for(int color:b.color) require(color>=-1&&color<=0xffffff,Deep.t("按键颜色无效"));
        }
    }
    static Map<String,Object> parse(JSONObject json)throws Exception{
        Map<String,Object> values=new HashMap<>();
        for(Iterator<String> it=json.keys();it.hasNext();){
            String original=it.next(),key=original; JSONArray a=json.getJSONArray(original);
            boolean scoped=key.startsWith("panel-");
            if(scoped){
                String[] parts=key.split("-",3);
                require(parts.length==3&&parts[1].matches("[1-9][0-9]{0,7}")&&PanelPrefs.scoped(parts[2]),Deep.t("面板属性无效"));
                key=parts[2];
            }
            String t=a.getString(0);Object value;
            if(key.matches("pad|skills|left|hidden|safe|top|mouse|arrow|trackpad")
                    ||key.matches("hud(Log|Effects|Actor)Visible")
                    ||scoped&&(key.equals("initialized")||key.equals("gridDefined")||key.equals("stripVisibilityMigrated")||key.equals("skillsInitialized")||key.equals("skillImages")||key.matches("hide-(keyboard|center|touchMode)")
                        ||key.startsWith("blank-")&&TouchOptions.captionId(key.substring(6)))){
                require("bool".equals(t)&&a.get(1) instanceof Boolean,Deep.t("开关格式错误"));value=a.getBoolean(1);
            }else if(key.matches("(menu|keyboard|center|eye|touchMode)[XY]|m[xy][0-6]")){
                double n=a.getDouble(1);require("float".equals(t)&&a.get(1) instanceof Number&&n>=0&&n<=1,Deep.t("位置无效"));value=(float)n;
            }else if(scoped&&key.startsWith("keyStyle-")){
                String code=key.substring(9);
                require("str".equals(t)&&a.get(1) instanceof String&&TouchOptions.captionId(code)
                    &&(code.startsWith("kb")||code.startsWith("fnKey")||code.startsWith("key")&&!code.equals("keyboard")),Deep.t("键盘按键无效"));
                new KeyStyle(new JSONArray(a.getString(1)));value=a.getString(1);
            }else if(key.startsWith("caption-")){
                require("str".equals(t)&&a.get(1) instanceof String&&TouchOptions.captionId(key.substring(8))
                        &&TouchOptions.validText(a.getString(1)),Deep.t("按钮文字无效"));
                value=a.getString(1);
            }else if(key.matches("entryStyle-(menu|keyboard|center|eye|touchMode)")){
                require("str".equals(t)&&a.get(1) instanceof String,Deep.t("悬浮按钮格式错误"));
                TouchOptions.parse(a.getString(1));value=a.getString(1);
            }else if(key.matches("mouseKey[0-6]|move-[1-9][0-9]{0,7}|strips-[1-9][0-9]{0,7}|deck-v1-[1-9][0-9]{0,7}|name-[1-9][0-9]{0,7}|panels")){
                require("str".equals(t)&&a.get(1) instanceof String,Deep.t("面板格式错误"));
                String v=a.getString(1);if(key.startsWith("deck-"))layout(v);
                if(key.startsWith("strips-"))Strips.parse(v);
                if(key.startsWith("mouseKey"))new MousePad.Key("",v);
                if(key.startsWith("move-"))MoveStick.validate(v);
                if(key.startsWith("name-"))require(v.length()<=64,Deep.t("面板名称过长"));value=v;
            }else{
                int min=1,max=99999999;
                if(key.matches("style-[1-9][0-9]{0,7}-[a-z]+")){
                    int i=Arrays.asList(Appearance.key).indexOf(key.substring(key.lastIndexOf('-')+1));
                    require(i>=0,Deep.t("当前版本不支持该外观"));min=Appearance.min[i];max=Appearance.max[i];
                }else if(key.equals("mouseSpeed")||key.equals("padSpeed")){min=20;max=250;}
                else if(scoped&&key.equals("pinchSpeed")){min=MapGesture.MIN_SPEED;max=MapGesture.MAX_SPEED;}
                else if(scoped&&key.equals("groundTap")){min=0;max=2;}
                else if(scoped&&key.equals("cursorShape")){min=0;max=PointerStyle.CURSORS.length-1;}
                else if(scoped&&key.equals("groundRingShape")){min=0;max=PointerStyle.MARKS.length-1;}
                else if(scoped&&(key.equals("cursorStroke")||key.equals("groundRingStroke"))){min=60;max=160;}
                else if(scoped&&key.equals("groundRingColor")){min=0;max=0xffffff;}
                else if(scoped&&key.equals("groundRingSize")){min=60;max=160;}
                else if(scoped&&key.equals("groundRingAlpha")){min=0;max=100;}
                else if(scoped&&key.equals("groundRingTime")){min=200;max=1800;}
                else if(scoped&&key.equals("groundRingTicks")){min=0;max=1;}
                else if(scoped&&key.equals("pinchThreshold")){min=MapGesture.MIN_THRESHOLD;max=MapGesture.MAX_THRESHOLD;}
                else if(scoped&&key.equals("skillIconSize")){min=SkillBar.MIN;max=SkillBar.MAX;}
                else if(scoped&&key.equals("skillIconRows")){min=1;max=SkillBar.ROWS;}
                else if(scoped&&key.equals("gameHudHidden")){min=0;max=511;}
                else if(scoped&&key.matches("hud(Log|Effects|Actor)(Width|Height)")){min=10;max=100;}
                else if(key.matches("hud(Log|Effects|Actor)(Scale|Alpha|X|Y)")){
                    String field=key.substring(key.lastIndexOf("Scale")>=0?key.lastIndexOf("Scale"):
                        key.lastIndexOf("Alpha")>=0?key.lastIndexOf("Alpha"):
                        key.lastIndexOf("X")>=0?key.lastIndexOf("X"):key.lastIndexOf("Y"));
                    if(field.equals("Scale")){min=50;max=200;}
                    else if(field.equals("Alpha")){min=10;max=100;}
                    else {min=0;max=10000;}
                }
                else if(scoped&&key.matches("playerWindow(Mode|Split)")){min=0;max=1;}
                else if(scoped&&key.matches("playerWindow(Life|Resource|Portrait|Map|Tools)?Scale")){min=50;max=220;}
                else if(scoped&&key.matches("playerWindow(Life|Resource|Portrait|Map|Tools)?Alpha")){min=10;max=100;}
                else if(scoped&&key.matches("playerWindow(Life|Resource|Portrait|Map|Tools)?[XY]")){min=0;max=10000;}
                else if(scoped&&key.matches("playerWindow((Life|Resource|Portrait|Map|Tools)?Tint|Bars)")){min=0;max=0xffffff;}
                else if(scoped&&key.matches("entryWidth-(menu|keyboard|center|eye|touchMode)")){min=40;max=320;}
                else if(key.equals("padAccel")){min=0;max=200;}
                else if(key.equals("cursorColor")){min=0;max=0xffffff;}
                else if(key.equals("cursorAlpha")){min=20;max=100;}
                else if(key.equals("cursorSize")){min=60;max=220;}
                else if(key.equals("mouseSize")){min=60;max=160;}
                else if(key.equals("size")){min=70;max=130;}
                else if(key.matches("opacity|boardAlpha")){min=25;max=100;}
                else require(key.matches("slot|nextPanel"),Deep.t("当前版本不支持设置 ")+key);
                int n=a.getInt(1);require("int".equals(t)&&a.get(1) instanceof Number&&n>=min&&n<=max&&a.getDouble(1)==n,Deep.t("参数超出范围 ")+key);value=n;
            }
            values.put(original,value);
        }
        Set<Integer> ids=new HashSet<>();int biggest=0;
        for(String id:((String)values.getOrDefault("panels","1,2,3")).split(",",-1)){
            require(id.matches("[1-9][0-9]{0,7}")&&ids.add(Integer.valueOf(id)),Deep.t("面板编号无效"));
            biggest=Math.max(biggest,Integer.parseInt(id));
        }
        require(ids.contains((Integer)values.getOrDefault("slot",1))&&(int)values.getOrDefault("nextPanel",4)>biggest,Deep.t("面板清单不一致"));
        for(String k:values.keySet())if(k.startsWith("panel-")){
            require(ids.contains(Integer.parseInt(k.split("-",3)[1])),Deep.t("属性引用了不存在的面板"));
        }
        return values;
    }
    void apply(Map<String,Object> data)throws Exception{
        SharedPreferences.Editor e=ui.edit().clear();
        for(Map.Entry<String,Object> entry:data.entrySet()){
            String k=entry.getKey();Object v=entry.getValue();
            if(v instanceof String)e.putString(k,(String)v);
            else if(v instanceof Boolean)e.putBoolean(k,(boolean)v);
            else if(v instanceof Float)e.putFloat(k,(float)v);
            else e.putInt(k,(int)v);
        }
        require(e.commit(),Deep.t("写入界面设置失败"));
    }
    static boolean allowed(String path){
        if(path.length()>1024||path.contains("\\")||path.contains(":")||path.indexOf(0)>=0)return false;
        for(String s:path.split("/",-1))if(s.equals(".")||s.equals("..")||s.isEmpty())return false;
        return path.startsWith("tome/save/")||path.startsWith("tome/vault/")||path.startsWith("settings/")
            ||path.startsWith("profiles/")&&path.endsWith(".profile")||path.equals("keybinds2.cfg")||path.equals("keybinds.cfg");
    }
    // A correctly hashed backup can still occupy an engine file with a
    // directory, or leave a permanent write-in-progress marker. Reject it
    // before publishing the staging tree or replacing the rollback ZIP.
    private static boolean restorableFile(String path){
        if(path.endsWith(".pending"))return false;
        if(!path.startsWith("tome/save/"))return true;
        String[] parts=path.split("/",5);
        String suffix="(?:[.](?:tmp|pending|prev|older|prior-stage|damaged|uncommitted|rebuild|"+
            "recovered|interrupted|fresh|previous|partial|[0-9a-f]{64}))*";
        if(parts.length>=4&&parts[2].matches("world[.]teaw"+suffix))return false;
        if(parts.length<5)return true;
        // commitDescription also writes outside the paired transaction.
        // A checkpoint is a legal file, but cannot be a parent directory.
        return !parts[3].matches("(?:game[.]teag|desc[.]lua|cur[.]png)"+suffix)&&
            !parts[3].matches("desc[.]lua[.](?:stage|prev[.]new|damaged[.][0-9]+)");
    }
    void collect(File dir,String prefix,Map<String,File> files)throws Exception{
        if(!dir.exists())return;
        File[] list=dir.listFiles();require(list!=null,Deep.t("无法读取存档目录"));
        for(File f:list){
            require(!android.system.OsConstants.S_ISLNK(android.system.Os.lstat(f.getPath()).st_mode),Deep.t("不支持链接文件"));
            String path=prefix+f.getName();
            if(f.isDirectory()){collect(f,path+"/",files);continue;}
            if(!allowed(path))continue;
            if(path.endsWith(".tmp")){
                // A recovered interrupted save is already included verbatim under
                // .interrupted. Never export a file still being written by the worker.
                String base=f.getPath().substring(0,f.getPath().length()-4);
                require((path.endsWith("/game.teag.tmp")||path.endsWith("/world.teaw.tmp"))&&
                        (SaveRecovery.same(f,new File(base+".interrupted"))||
                         SaveRecovery.same(f,new File(base+".interrupted.fresh"))),Deep.t("存在临时存档，请等保存完成后重试"));
                continue;
            }
            require(!path.endsWith(".pending"),Deep.t("存档副本正在生成，请稍后再试"));
            files.put(path,f);
        }
    }
    String transfer(InputStream in,OutputStream out,long limit)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        for(int n;(n=in.read(buffer))!=-1;){
            limit-=n;require(limit>=0,Deep.t("备份超过大小限制"));
            sha.update(buffer,0,n);if(out!=null)out.write(buffer,0,n);
        }
        return Start.hex(sha.digest());
    }
    void put(ZipOutputStream z,JSONObject entries,String path,InputStream stream)throws Exception{
        z.putNextEntry(new ZipEntry(path));
        try(InputStream in=stream){entries.put(path,transfer(in,z,LIMIT));}
        z.closeEntry();
    }
    void write(File file,int kind)throws Exception{
        JSONObject entries=new JSONObject();
        JSONObject info=new JSONObject().put("format",FORMAT).put("version",1).put("game",GAME).put("engine",ENGINE)
            .put("app",app.getPackageManager().getPackageInfo(app.getPackageName(),0).versionName)
            .put("kind",kind).put("created",System.currentTimeMillis()).put("sha256",entries);
        try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)))){
            if((kind&UI)!=0){
                JSONObject settings=preferences();parse(settings);
                byte[] raw=settings.toString().getBytes(StandardCharsets.UTF_8);
                require(raw.length<=JSON_LIMIT,Deep.t("面板设置超过 16 MiB"));
                put(out,entries,"ui.json",new ByteArrayInputStream(raw));
            }
            if((kind&SAVES)!=0){
                SaveRecovery.checkExport(app);
                File base=new File(home(app),TREE);
                Map<String,File> files=new TreeMap<>(); collect(base,"",files);
                require(!files.isEmpty()&&files.size()<49998,Deep.t("存档目录为空或文件过多"));
                long total=0;
                for(Map.Entry<String,File> e:files.entrySet()){
                    total+=e.getValue().length();require(total<=LIMIT-JSON_LIMIT,Deep.t("存档过大"));
                    put(out,entries,"player/"+e.getKey(),new FileInputStream(e.getValue()));
                }
                Map<String,File> after=new TreeMap<>();collect(base,"",after);
                require(files.keySet().equals(after.keySet()),Deep.t("存档刚刚更新，请重试"));
                for(String key:files.keySet())try(InputStream in=new FileInputStream(files.get(key))){
                    require(transfer(in,null,LIMIT).equals(entries.getString("player/"+key)),Deep.t("保存尚未结束，请重试"));
                }
                SaveRecovery.checkExport(app);
            }
            out.putNextEntry(new ZipEntry("manifest.json"));
            out.write(info.toString().getBytes(StandardCharsets.UTF_8));out.closeEntry();
        }
    }
    JSONObject readInfo(ZipFile zip)throws Exception{
        ZipEntry entry=zip.getEntry("manifest.json");require(entry!=null,Deep.t("没有 ToME 移动版备份清单"));
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=zip.getInputStream(entry)){transfer(in,out,JSON_LIMIT);}
        JSONObject m=new JSONObject(out.toString("UTF-8"));
        require(FORMAT.equals(m.getString("format"))&&m.getInt("version")==1,Deep.t("备份格式不兼容，请升级应用"));
        int k=m.getInt("kind");require(k>=1&&k<=3,Deep.t("无效的备份类型"));
        return m;
    }
    // The outer digest can be correct even if a player backed up a broken
    // checkpoint. Check staged bytes before changing pending/active/rollback.
    static long validateSave(File file,long remaining,byte[] buffer)throws IOException{
        try(ZipFile archive=new ZipFile(file)){
            HashSet<String> names=new HashSet<>();
            CRC32 crc=new CRC32();
            for(Enumeration<? extends ZipEntry> it=archive.entries();it.hasMoreElements();){
                ZipEntry entry=it.nextElement();
                String name=entry.getName();
                require(names.add(name),Deep.t("重复对象"));
                long size=entry.getSize();
                require(size>=0&&size<=remaining,Deep.t("对象长度无效"));
                if(name.equals("main"))require(size>0&&!entry.isDirectory(),Deep.t("空的主对象"));
                remaining-=size;
                crc.reset();
                long read=0;
                try(InputStream stream=archive.getInputStream(entry)){
                    for(int n;(n=stream.read(buffer))!=-1;){
                        read+=n;
                        require(read<=size,Deep.t("对象长度不符"));
                        crc.update(buffer,0,n);
                    }
                }
                require(read==size&&crc.getValue()==entry.getCrc(),Deep.t("对象校验失败"));
            }
            require(names.contains("main"),Deep.t("缺少主对象"));
            return remaining;
        }catch(IllegalArgumentException e){throw new IOException(Deep.t("存档索引错误"),e);}
    }
    static final class Recoverable extends IOException{
        Recoverable(String path,IOException error){
            super(Deep.t("游戏存档损坏，未替换现有存档。可尝试重建索引。文件 ")+path,error);
        }
    }
    private long checkGameArchive(File file,String path,long remaining,boolean repair,List<String> recovery)throws IOException{
        try{return validateSave(file,remaining,buffer);}
        catch(IOException first){
            // A backup exported after a failed read may contain both the bad
            // original and its checkpoint. Only stage it when the latter has
            // passed the same complete CRC and uncompressed-size checks.
            for(int i=1;i<SaveRecovery.SUFFIX.length;i++){
                File copy=new File(file.getPath()+SaveRecovery.SUFFIX[i]);
                if(!copy.isFile())continue;
                try{
                    long left=validateSave(copy,remaining,buffer);
                    android.util.Log.i(SaveRecovery.TAG,"verified import checkpoint "+copy.getName());
                    recovery.add(path);
                    return left;
                }catch(IOException failure){first.addSuppressed(failure);}
            }
            if(SaveRecovery.completeLocalEntries(file)){
                if(!repair)throw new Recoverable(path,first);
                File rebuilt=SaveRecovery.reconstructImport(file);
                long left=validateSave(rebuilt,remaining,buffer);
                recovery.add(path);
                return left;
            }
            throw new IOException(Deep.t("游戏存档损坏，未替换现有存档。文件 ")+path+" （"+first.getMessage()+"）",first);
        }
    }
    void restore(File archive,int kind)throws Exception{
        restoreChecked(archive,kind,false);
    }
    int restoreChecked(File archive,int kind,boolean repair)throws Exception{
        List<String> recovery=new ArrayList<>();
        File next=(kind&SAVES)!=0?new File(root,"restore-"+UUID.randomUUID()):null;
        File backup=File.createTempFile("rollback",".zip",root);
        Map<String,Object> data=null;
        try{
            try(ZipFile z=new ZipFile(archive)){
                JSONObject info=readInfo(z),hashes=info.getJSONObject("sha256");int packed=info.getInt("kind");
                require(kind>=1&&(kind&packed)==kind,Deep.t("缺少要恢复的数据"));
                if(next!=null){
                    require(GAME.equals(info.getString("game"))&&ENGINE.equals(info.getString("engine")),Deep.t("游戏或引擎版本不同，保留原存档。可单独导入界面。"));
                    require(new File(next,TREE).mkdirs(),Deep.t("无法创建恢复目录"));
                }
                HashSet<String> seen=new HashSet<>();long budget=LIMIT,unpacked=LIMIT;boolean hasData=false;
                Map<String,File> archives=new TreeMap<>();
                Enumeration<? extends ZipEntry> it=z.entries();
                while(it.hasMoreElements()){
                    ZipEntry e=it.nextElement();String path=e.getName();
                    require(seen.add(path)&&seen.size()<=50000,Deep.t("重复条目或文件过多"));
                    if(path.equals("manifest.json"))continue;
                    boolean layout=path.equals("ui.json");
                    require(layout?(packed&UI)!=0:((packed&SAVES)!=0&&path.startsWith("player/")&&!path.endsWith(".tmp")&&allowed(path.substring(7))),Deep.t("不支持的文件路径"));
                    require(e.getSize()>=0&&e.getSize()<=budget,Deep.t("超出容量限制"));budget-=e.getSize();
                    ByteArrayOutputStream json=layout?new ByteArrayOutputStream():null;
                    OutputStream output=json;
                    File file=null;
                    if(!layout&&next!=null){
                        require(restorableFile(path.substring(7)),Deep.t("不支持的文件路径 ")+path+Deep.t("，未替换现有存档"));
                        file=new File(new File(next,TREE),path.substring(7));
                        require(file.getCanonicalPath().startsWith(next.getCanonicalPath()+"/"+TREE+"/"),Deep.t("路径错误"));
                        file.getParentFile().mkdirs();output=new FileOutputStream(file);hasData=true;
                    }
                    try(OutputStream sink=output;InputStream in=z.getInputStream(e)){
                        require(transfer(in,sink,layout?Math.min(JSON_LIMIT,e.getSize()):e.getSize()).equals(hashes.getString(path)),Deep.t("文件校验失败 ")+path);
                    }
                    if(file!=null&&path.startsWith("player/tome/save/")){
                        // A killed process can leave only a checkpoint. Require
                        // at least one readable archive even without a primary.
                        for(String suffix:SaveRecovery.SUFFIX){
                            if(!path.endsWith("/game.teag"+suffix)&&!path.endsWith("/world.teaw"+suffix))continue;
                            String primary=path.substring(0,path.length()-suffix.length());
                            archives.put(primary,new File(new File(next,TREE),primary.substring(7)));
                            break;
                        }
                    }
                    if(layout&&(kind&UI)!=0)data=parse(new JSONObject(json.toString("UTF-8")));
                }
                require(seen.size()==hashes.length()+1&&((kind&UI)==0||data!=null)&&(next==null||hasData),Deep.t("备份内容不完整"));
                for(Map.Entry<String,File> entry:archives.entrySet())
                    unpacked=checkGameArchive(entry.getValue(),entry.getKey(),unpacked,repair,recovery);
            }
            // A new install has no save to roll back. Preserve any existing
            // recovery ZIP if there is nothing to replace. Collection must
            // still fail on unreadable files and unfinished writes.
            int rollbackKind=kind;
            if(next!=null){
                Map<String,File> current=new HashMap<>();
                collect(new File(home(app),TREE),"",current);
                if(current.isEmpty())rollbackKind&=~SAVES;
            }
            if(rollbackKind!=0){
                write(backup,rollbackKind);
                android.system.Os.rename(backup.getPath(),previous.getPath());
            }
            JSONObject old=preferences();
            try{
                if(data!=null)apply(data);
                if(next!=null)require(state.edit().putString("pending",next.getName()).commit(),Deep.t("无法预约存档恢复"));
            }catch(Exception e){if(data!=null)apply(parse(old));throw e;}
            next=null;
            return recovery.size();
        }finally{clean(next);backup.delete();}
    }
}
