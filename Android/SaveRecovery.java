package org.tome.mobilelab;

import android.content.Context;
import android.system.Os;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.util.Log;
import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.zip.*;

/** Private character/world checkpoints. A failed read never replaces the source. */
final class SaveRecovery {
    static final String TAG="ToME4.Save";
    // Indices are persisted across engine reboots by ReadProtection.py.
    // Keep 1..4 stable, even for imports created before the extra slots.
    static final String[] SUFFIX={"",".recovered",".interrupted",".prev",".older",
        ".recovered.fresh",".interrupted.fresh",".recovered.previous",".interrupted.previous"};

    // The native side resolves an existing file via PhysicsFS. Constrain even
    // an add-on's request to the current app's player tree and two file kinds.
    private static File root(Context context)throws IOException{
        File base=context.getFilesDir().getCanonicalFile();
        File home=new File(base,Vault.home(context).getName());
        Vault.require(home.equals(home.getCanonicalFile())&&base.equals(home.getParentFile()),"unexpected save home");
        return home;
    }
    private static File resolve(Context context,String raw)throws IOException{
        File save=new File(root(context),Vault.TREE+"/tome/save");
        Vault.require(save.equals(save.getCanonicalFile()),"unexpected save link");
        File requested=raw.startsWith("/save/")?new File(save,raw.substring(6).replaceFirst("^/+","")):new File(raw);
        File source=requested.getCanonicalFile();
        String path=source.getPath(),prefix=save.getCanonicalPath()+File.separator;
        Vault.require(path.startsWith(prefix)&&source.equals(requested)&&(!requested.exists()||ordinary(requested))&&
                      (!source.exists()||ordinary(source)),"unexpected checkpoint location");
        String local=path.substring(prefix.length());
        Vault.require(local.equals("world.teaw")||local.matches("[a-z0-9_.-]+/game[.]teag"),"invalid checkpoint slot");
        return source;
    }
    private static File side(File source,String suffix){
        return new File(source.getParentFile(),source.getName()+suffix);
    }
    private static boolean ordinary(File f){
        try{return OsConstants.S_ISREG(Os.lstat(f.getPath()).st_mode);}
        catch(ErrnoException e){return false;}
    }
    private static boolean indexed(File source){
        if(!ordinary(source)||source.length()<22)return false;
        try(ZipFile z=new ZipFile(source)){
            ZipEntry entry=z.getEntry("main");
            return entry!=null&&entry.getSize()>0&&!entry.isDirectory();
        }catch(IOException|IllegalArgumentException e){return false;}
    }
    private static void publish(File source,File dest)throws IOException{
        publish(source,dest,false);
    }
    private static void publish(File source,File dest,boolean copy)throws IOException{
        // POSIX rename never mutates the prior inode. A hard link makes the
        // snapshot independent of the next atomic commit at almost zero cost.
        if(!ordinary(source))throw new IOException("checkpoint disappeared");
        File tmp=new File(dest.getPath()+".pending");
        if(tmp.exists()&&!tmp.delete())throw new IOException("cannot clear staged snapshot");
        try{
            if(!copy){
                try{Os.link(source.getPath(),tmp.getPath());}
                catch(ErrnoException noLinks){
                    if(noLinks.errno!=OsConstants.EPERM&&noLinks.errno!=OsConstants.EACCES&&
                       noLinks.errno!=OsConstants.EOPNOTSUPP&&noLinks.errno!=OsConstants.EXDEV)throw noLinks;
                    copy=true;
                }
            }
            if(copy){
                Vault.require(tmp.createNewFile(),"snapshot already in use");
                try(InputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(tmp)){
                    byte[] data=new byte[65536];
                    for(int n;(n=in.read(data))!=-1;)out.write(data,0,n);
                    out.getFD().sync();
                }
                Vault.require(tmp.length()==source.length(),"short checkpoint");
            }
            Os.rename(tmp.getPath(),dest.getPath());
        }catch(ErrnoException e){throw new IOException("checkpoint rotation failed",e);}
        finally{if(tmp.exists()&&!tmp.delete())Log.w(TAG,"could not clear "+tmp.getName());}
    }
    private static String digest(File source)throws IOException{
        try(InputStream in=new BufferedInputStream(new FileInputStream(source))){
            MessageDigest sha=MessageDigest.getInstance("SHA-256");
            byte[] buf=new byte[65536];
            for(int n;(n=in.read(buf))!=-1;)sha.update(buf,0,n);
            return Start.hex(sha.digest());
        }catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    static boolean same(File a,File b)throws IOException{
        if(!ordinary(a)||!ordinary(b)||a.length()!=b.length())return false;
        try{
            android.system.StructStat x=Os.stat(a.getPath()),y=Os.stat(b.getPath());
            if(x.st_dev==y.st_dev&&x.st_ino==y.st_ino)return true;
        }catch(ErrnoException e){throw new IOException(e);}
        return digest(a).equals(digest(b));
    }
    private static void preserve(File source,File target)throws IOException{
        if(target.exists()){
            if(same(source,target))return;
            target=side(target,"."+digest(source));
            if(target.exists()){
                Vault.require(same(source,target),"different archived snapshot");
                return;
            }
        }
        publish(source,target);
    }
    private static boolean valid(File f){
        if(!indexed(f))return false;
        try{Vault.validateSave(f,Vault.LIMIT,new byte[65536]);return true;}
        catch(IOException|IllegalArgumentException e){
            Log.w(TAG,"invalid checkpoint "+f.getName()+" "+e);return false;
        }
    }
    static synchronized void rotate(Context context,String path)throws IOException{
        File source=resolve(context,path);
        if(!valid(source))return;
        File failed=side(source,".damaged");
        // preserve() adds a digest when a previous incident already owns
        // the default name. A playable ZIP index alone does not prove the
        // game could deserialize this graph. Do not rotate such a graph.
        if(ordinary(failed)&&(same(source,failed)||same(source,side(failed,"."+digest(source)))))return;
        File previous=side(source,".prev");
        if(same(source,previous))return;
        if(valid(previous))publish(previous,side(source,".older"));
        else if(ordinary(previous))preserve(previous,side(previous,".damaged"));
        publish(source,previous);
    }

    // A rename is atomic for one file, never for two. Record both final
    // hashes and retain both old inodes outside the export tree before
    // touching either live name. This record is not a Lua file or an intent.
    private static final String JOURNAL=".tome-save-pair";
    private static final int LEGACY=0x544d5001, MAGIC=0x544d5002;
    private static void sync(File file)throws IOException{
        try{
            FileDescriptor fd=Os.open(file.getPath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|
                OsConstants.O_CLOEXEC,0);
            try{Os.fsync(fd);}finally{Os.close(fd);}
        }catch(ErrnoException e){throw new IOException("cannot sync "+file.getName(),e);}
    }
    private static void move(File from,File to)throws IOException{
        Vault.require(ordinary(from)&&(!to.exists()||ordinary(to)),"invalid staged file");
        try{Os.rename(from.getPath(),to.getPath());}
        catch(ErrnoException e){throw new IOException("cannot publish "+to.getName(),e);}
        sync(to.getParentFile());
    }
    private static boolean matches(File source,String sha)throws IOException{
        return sha.isEmpty()?missing(source):ordinary(source)&&digest(source).equals(sha);
    }
    private static boolean missing(File file)throws IOException{
        try{Os.lstat(file.getPath());return false;}
        catch(ErrnoException e){
            if(e.errno==OsConstants.ENOENT)return true;
            throw new IOException("cannot inspect "+file.getName(),e);
        }
    }
    private static File rollbackSource(File live,File old,String before)throws IOException{
        // Only an exact match to the journal is usable. A different
        // generation must never be mixed into a partially committed pair.
        if(matches(live,before))return live;
        if(before.isEmpty())return null;
        if(matches(old,before))return old;
        for(String suffix:new String[]{".prev",".older",".recovered",".interrupted",
                ".recovered.fresh",".interrupted.fresh",".recovered.previous",".interrupted.previous",
                ".damaged",".damaged."+before}){
            File candidate=side(live,suffix);
            if(matches(candidate,before))return candidate;
        }
        throw new IOException("prior pair unavailable: "+live.getName());
    }
    private static File previous(File journal,int index){return side(journal,".old"+index);}
    private static File[] members(Context c,String path,int count)throws IOException{
        Vault.require(path.matches("/save/[a-z0-9_.-]+/game[.]teag"),"invalid pair slot");
        Vault.require(count>=2&&count<=4,"invalid number of staged files");
        File[] files=new File[count];
        files[0]=resolve(c,path);
        files[1]=resolve(c,"/save//world.teaw");
        for(int i=2;i<count;i++){
            File item=new File(files[0].getParentFile(),i==2?"desc.lua":"cur.png");
            Vault.require(item.equals(item.getCanonicalFile())&&(!item.exists()||ordinary(item)),
                          "invalid player metadata");
            files[i]=item;
        }
        return files;
    }
    private static void discard(File f)throws IOException{
        if(f.exists())Vault.require(ordinary(f)&&f.delete(),"cannot release "+f.getName());
    }
    private static void cleanup(File journal)throws IOException{
        // No cleanup of old inodes is permitted before the deletion is durable.
        discard(journal);
        sync(journal.getParentFile());
        for(int i=0;i<4;i++){
            File old=previous(journal,i);
            if(ordinary(old)&&!old.delete())Log.w(TAG,"retained prior pair member");
        }
    }
    private static void beginPair(Context c,String path,File journal)throws IOException{
        Vault.require(!journal.exists(),"unresolved earlier save");
        File[] files=members(c,path,4);
        int count=ordinary(side(files[3],".tmp"))?4:3;
        File[] live=java.util.Arrays.copyOf(files,count);
        String[] before=new String[count],after=new String[count];
        for(int i=0;i<count;i++){
            File staged=side(live[i],".tmp");
            // The Lua writer parses the staged descriptor in a private
            // environment and compares the serialized preview byte for byte.
            Vault.require(i<2?valid(staged):ordinary(staged)&&staged.length()>0,"invalid staged "+staged.getName());
            sync(staged);
            sync(staged.getParentFile());
            before[i]=ordinary(live[i])?digest(live[i]):"";
            after[i]=digest(staged);
            File old=previous(journal,i);
            if(before[i].isEmpty())discard(old);
            else publish(live[i],old);
        }
        rotate(c,path);
        rotate(c,"/save//world.teaw");
        File stage=side(journal,".new");
        discard(stage);
        Vault.require(stage.createNewFile(),"pair already being recorded");
        try(FileOutputStream raw=new FileOutputStream(stage);DataOutputStream out=new DataOutputStream(raw)){
            out.writeInt(MAGIC);out.writeByte(count);out.writeUTF(path);
            for(int i=0;i<count;i++){out.writeUTF(before[i]);out.writeUTF(after[i]);}
            out.flush();raw.getFD().sync();
        }
        move(stage,journal);
        move(side(live[0],".tmp"),live[0]);
    }
    private static void finishPair(Context c,File journal,String expected)throws IOException{
        Vault.require(ordinary(journal)&&journal.length()<4096,"invalid save journal");
        String path;
        int count;
        String[] before=new String[4],after=new String[4];
        try(DataInputStream in=new DataInputStream(new FileInputStream(journal))){
            int version=in.readInt();
            Vault.require(version==MAGIC||version==LEGACY,"unknown save journal");
            count=version==LEGACY?2:in.readUnsignedByte();
            Vault.require(count>=2&&count<=4,"invalid save journal length");
            path=in.readUTF();
            Vault.require(expected==null||path.equals(expected),"different save transaction");
            for(int i=0;i<count;i++){
                before[i]=in.readUTF();after[i]=in.readUTF();
                Vault.require((before[i].isEmpty()||before[i].matches("[a-f0-9]{64}"))&&
                    after[i].matches("[a-f0-9]{64}"),"invalid pair hash");
            }
            Vault.require(in.read()==-1,"unexpected pair data");
        }
        File[] live=members(c,path,count);
        boolean[] ready=new boolean[count];
        boolean forward=true;
        for(int i=0;i<count;i++){
            ready[i]=matches(live[i],after[i]);
            if(!ready[i]){
                Vault.require(missing(live[i])||matches(live[i],before[i]),"unrelated active save");
                if(!matches(side(live[i],".tmp"),after[i]))forward=false;
            }
        }
        if(forward){
            for(int i=0;i<count;i++){
                File tmp=side(live[i],".tmp");
                if(!ready[i])move(tmp,live[i]);
                else if(matches(tmp,after[i]))discard(tmp);
            }
            if(count>=3){
                // A valid descriptor from an earlier recovery cannot take
                // precedence over the new generation on a future failure.
                File stale=side(live[2],".stage");
                if(ordinary(stale)){
                    preserve(stale,side(live[2],".prior-stage"));
                    discard(stale);
                }
            }
        }else{
            // Resolve all previous members before writing anything. If a
            // member is already in place, loss of its redundant link is safe.
            File[] rollback=new File[count];
            for(int i=0;i<count;i++)
                rollback[i]=rollbackSource(live[i],previous(journal,i),before[i]);
            for(int i=0;i<count;i++){
                if(rollback[i]!=live[i]){
                    if(ordinary(live[i]))preserve(live[i],side(live[i],".uncommitted"));
                    if(rollback[i]==null)discard(live[i]);
                    else publish(rollback[i],live[i]);
                    sync(live[i].getParentFile());
                }
                isolate(live[i]);
            }
        }
        for(int i=0;i<count;i++)
            Vault.require(matches(live[i],forward?after[i]:before[i]),"published save differs from journal");
        cleanup(journal);
        Log.i(TAG,forward?"save pair committed":"restored prior save pair");
        if(!forward&&expected!=null)throw new IOException("staged pair changed, restored prior save");
    }
    private static void isolate(File live)throws IOException{
        isolate(live,".tmp");
    }
    private static void isolate(File live,String suffix)throws IOException{
        File tmp=side(live,suffix);
        if(!ordinary(tmp))return;
        File target=side(live,".partial");
        if(target.exists()&&!same(target,tmp))target=side(target,"."+digest(tmp));
        if(same(tmp,target))discard(tmp);
        else{
            Vault.require(missing(target),"unrelated partial snapshot");
            move(tmp,target);
        }
    }
    // Only run before the save worker starts. A power cut can interrupt
    // publish() between creating a private checkpoint and renaming it. Keep
    // those bytes but never promote them to a committed generation.
    private static void abandonedSnapshots(File dir,boolean world)throws IOException{
        File[] files=dir.listFiles((parent,name)->name.endsWith(".pending"));
        Vault.require(files!=null,"cannot list staged checkpoints");
        for(File file:files){
            String base=file.getName().substring(0,file.getName().length()-".pending".length());
            if(!base.matches((world?"world[.]teaw":"(?:game[.]teag|desc[.]lua|cur[.]png)")+
                "(?:[.](?:prev(?:[.]damaged)?|older|rebuild|damaged|uncommitted|prior-stage|"+
                "(?:interrupted|recovered)(?:[.](?:previous|fresh))?)(?:[.][0-9a-f]{64})?)?"))continue;
            isolate(new File(dir,base),".pending");
        }
    }
    static synchronized int transaction(Context c,String path,int op)throws IOException{
        File journal=new File(root(c),JOURNAL);
        switch(op){
        case -2: beginPair(c,path,journal);break;
        case -3: finishPair(c,journal,path);break;
        case -4:
            if(journal.exists())finishPair(c,journal,null);
            break;
        case -5:
            Vault.require(!journal.exists(),"cannot isolate a journaled save");
            for(File live:members(c,path,4))isolate(live);
            break;
        default:throw new IOException("invalid transaction request");
        }
        return 1;
    }
    static synchronized void checkExport(Context c)throws IOException{
        Vault.require(!new File(root(c),JOURNAL).exists(),Deep.t("正在同步世界和角色存档，请稍后重试"));
    }
    static synchronized void startup(Context c)throws IOException{
        File journal=new File(root(c),JOURNAL);
        if(journal.exists()){
            Log.i(TAG,"resuming interrupted save pair");
            finishPair(c,journal,null);
        }
        File world=resolve(c,"/save//world.teaw");
        if(!world.getParentFile().isDirectory())return;
        // Only before the SDL worker exists may a stale temporary file
        // be identified as abandoned. A complete one is a recovery source.
        abandonedSnapshots(world.getParentFile(),true);
        orphan(world);
        File[] slots=world.getParentFile().listFiles();
        Vault.require(slots!=null,"cannot list player saves");
        for(File dir:slots){
            if(!dir.isDirectory()||!dir.getName().matches("[a-z0-9_.-]+")||
                    !dir.equals(dir.getCanonicalFile()))continue;
            abandonedSnapshots(dir,false);
            if(ordinary(new File(dir,"game.teag.tmp")))
                orphan(resolve(c,"/save/"+dir.getName()+"/game.teag"));
            isolate(new File(dir,"desc.lua"));
            isolate(new File(dir,"cur.png"));
        }
    }
    private static void orphan(File live)throws IOException{
        File tmp=side(live,".tmp");
        if(!ordinary(tmp))return;
        if(!valid(tmp)){isolate(live);return;}
        // The user may export from the menu without opening this character.
        // A missing or unreadable primary is when we need the copy the most.
        stageInterrupted(live,tmp);
    }
    private static int stageInterrupted(File live,File tmp)throws IOException{
        File first=side(live,SUFFIX[2]);
        int index=ordinary(first)&&!same(first,tmp)?6:2;
        File target=side(live,SUFFIX[index]);
        if(!same(tmp,target)){
            if(ordinary(target))preserve(target,side(live,SUFFIX[8]));
            // A later save truncates .tmp, so never link to that inode.
            publish(tmp,target,true);
        }
        return index;
    }
    // Apply the same completeness rule on cold load and backup import. A
    // clean end-of-stream after a whole object is also a possible power cut.
    static boolean completeLocalEntries(File file){
        if(!ordinary(file)||file.length()<34||file.length()>Vault.LIMIT||indexed(file))return false;
        try(RandomAccessFile in=new RandomAccessFile(file,"r")){
            for(int count=0;count<=50000;count++){
                int signature=in.readInt();
                if(signature==0x504b0102)return count>0;
                if(signature!=0x504b0304)return false;
                in.skipBytes(2);
                int flags=Short.reverseBytes(in.readShort())&65535;
                if((flags&9)!=0)return false; // encrypted or trailing descriptor
                in.skipBytes(10);
                long size=Integer.reverseBytes(in.readInt())&0xffffffffL;
                in.skipBytes(4);
                int name=Short.reverseBytes(in.readShort())&65535;
                int extra=Short.reverseBytes(in.readShort())&65535;
                long next=in.getFilePointer()+name+extra+size;
                if(size==0xffffffffL||name==0||next>in.length()-4)return false;
                in.seek(next);
            }
        }catch(IOException e){return false;}
        return false;
    }
    static synchronized File reconstructImport(File file)throws IOException{
        File result=side(file,".recovered");
        Vault.require(rebuild(file,result),Deep.t("无法从完整对象重建存档索引，已保留原文件"));
        return result;
    }
    // When only the central directory was lost, rebuild it from complete,
    // CRC-checked local members. Never invent an object or execute the Lua.
    private static boolean rebuild(File source,File candidate){
        // ZipInputStream accepts EOF between members. Without a central
        // directory signature there is no proof that all objects were written.
        // Never create a shortened .recovered file or evict a good fallback.
        if(!completeLocalEntries(source))return false;
        File temp=side(source,".rebuild.pending");
        try{
            if(temp.exists()&&!temp.delete())return false;
            Vault.require(temp.createNewFile(),"rebuild already in use");
            HashSet<String> names=new HashSet<>();
            long remaining=Vault.LIMIT;
            byte[] buf=new byte[65536];
            try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(new FileInputStream(source)));
                FileOutputStream output=new FileOutputStream(temp);
                ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(output))){
                out.setLevel(4);
                for(ZipEntry e;(e=in.getNextEntry())!=null;){
                    String n=e.getName();
                    Vault.require(names.add(n)&&!e.isDirectory()&&!n.contains("/")&&!n.contains("\\")&&
                                  !n.equals("..")&&!n.isEmpty(),"unexpected save object");
                    CRC32 crc=new CRC32();
                    long size=0;
                    ZipEntry entry=new ZipEntry(n);
                    // Repeated attempts at the same damaged file must not
                    // create a different checkpoint solely due to wall time.
                    entry.setTime(e.getTime()>=0?e.getTime():315532800000L);
                    out.putNextEntry(entry);
                    for(int count;(count=in.read(buf))!=-1;){
                        remaining-=count;
                        Vault.require(remaining>=0,"rebuild exceeds limit");
                        out.write(buf,0,count);crc.update(buf,0,count);size+=count;
                    }
                    in.closeEntry();
                    Vault.require(e.getSize()==size&&crc.getValue()==e.getCrc()&&size>0,"incomplete member "+n);
                    out.closeEntry();
                }
                Vault.require(names.contains("main"),"missing root");
                out.finish();out.flush();output.getFD().sync();
            }
            Vault.require(valid(temp),"unreadable reconstruction");
            // Preserve an existing recovered candidate while this one is tried.
            if(ordinary(candidate)&&!same(candidate,temp))preserve(candidate,side(source,".recovered.previous"));
            Os.rename(temp.getPath(),candidate.getPath());
            Log.i(TAG,"rebuilt "+source.getName()+" entries="+names.size());
            return true;
        }catch(IOException|IllegalArgumentException|ErrnoException e){
            Log.w(TAG,"cannot rebuild "+source.getName()+" "+e);return false;
        }finally{if(temp.exists()&&!temp.delete())Log.w(TAG,"rebuild cleanup failed");}
    }
    // Rebuild the current file first. Only this session's completed .tmp
    // outranks the two committed generations. A rescued copy left over from
    // another incident is a last resort, even when the ZIP was imported today.
    // A well-formed ZIP can still contain an unreadable Lua object graph.
    // The first two positions probe fresh input without replacing an earlier
    // working rescue. Only after both committed generations do we try all
    // archived recoveries, including displaced files from older builds.
    private static final int[] ORDER={1,2,3,4,6,2,5,1,8,7};
    private static int bit(int i){return 1<<(i-1);}
    private static boolean attempted(File source,File candidate,int seen)throws IOException{
        if(same(candidate,source))return true;
        for(int i=1;i<SUFFIX.length;i++)
            if((seen&bit(i))!=0&&same(candidate,side(source,SUFFIX[i])))return true;
        return false;
    }
    static synchronized int next(Context context,String path,int seen)throws IOException{
        File source=resolve(context,path);
        Vault.require(seen>=0&&seen<(1<<(SUFFIX.length-1)),"invalid checkpoint request");
        for(int pos=0;pos<ORDER.length;pos++){
            int i=ORDER[pos];
            if((seen&bit(i))!=0)continue;
            if(pos==0){
                if((seen&bit(5))!=0)continue;
                if(ordinary(side(source,SUFFIX[1])))i=5;
                if(!rebuild(source,side(source,SUFFIX[i])))continue;
            }
            if(pos==1){
                File pending=side(source,".tmp");
                if((seen&bit(6))!=0||!valid(pending))continue;
                i=stageInterrupted(source,pending);
            }
            File candidate=side(source,SUFFIX[i]);
            if((seen&bit(i))!=0||!valid(candidate)||attempted(source,candidate,seen))continue;
            // Keep the failed bytes independently even after a later save.
            if(ordinary(source))preserve(source,side(source,".damaged"));
            Log.i(TAG,"trying "+candidate.getName()+" bytes="+candidate.length());
            return i;
        }
        return 0;
    }
}
