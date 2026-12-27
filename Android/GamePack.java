package org.tome.mobilelab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Only signed APK inventory paths may become files. No Android dependency in the ZIP reader. */
final class GamePack {
    static final String INDEX="assets/resource-pack.tsv";
    static final long RESERVE=32L*1024*1024;
    interface Progress {void update(int percent);}
    static final class Missing extends IOException {
        final GamePack pack;
        Missing(GamePack pack){super("需要导入游戏资源包");this.pack=pack;}
    }
    private static final class Entry {
        final String name,sha;
        final long length;
        Entry(String row)throws IOException{
            String[] f=row.split("\t",-1);
            if(f.length!=3||!f[0].matches("[0-9a-f]{64}")||!f[1].matches("[1-9][0-9]{0,9}"))
                throw new IOException(Deep.t("资源清单格式不符"));
            sha=f[0];length=Long.parseLong(f[1]);name=f[2];
        }
    }
    final File root,folder;
    final String name;
    final long size;
    private final Entry archive;
    private final List<Entry> entries=new ArrayList<>();

    static GamePack read(File files,ZipFile apk)throws IOException{
        ZipEntry index=apk.getEntry(INDEX);
        if(index==null||index.getSize()<=0||index.getSize()>1048576)throw new IOException(Deep.t("安装包缺少游戏资源清单"));
        try(InputStream in=apk.getInputStream(index)){
            return new GamePack(files,in);
        }
    }
    GamePack(File files,InputStream index)throws IOException{
        BufferedReader rows=new BufferedReader(new InputStreamReader(index,StandardCharsets.UTF_8));
        String line=rows.readLine();
        if(line==null)throw new IOException(Deep.t("游戏资源清单为空"));
        archive=new Entry(line);
        name=archive.name;size=archive.length;
        if(!name.matches("ToME4-Resources-[0-9.]+-[0-9a-f]{12}\\.zip"))throw new IOException(Deep.t("无效的资源包名"));
        Set<String> names=new HashSet<>();
        long total=0;
        while((line=rows.readLine())!=null){
            Entry e=new Entry(line);
            if(!(e.name.matches("(game|bootstrap)/[A-Za-z0-9_.+ /-]+"))
                ||e.name.startsWith("game/dlcs/")||e.name.endsWith(".teaac")||!names.add(e.name))
                throw new IOException(Deep.t("无效的资源清单路径"));
            for(String part:e.name.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals(".."))
                throw new IOException(Deep.t("非法资源路径"));
            total+=e.length;
            entries.add(e);
        }
        if(total>=size||entries.size()<2)
            throw new IOException(Deep.t("游戏资源清单不完整"));

        root=new File(files,"game-packs");
        folder=new File(root,archive.sha);
    }

    /** Count the raw ZIP bytes, including the central directory and EOCD. */
    private static final class Bounded extends FilterInputStream {
        long left;
        Bounded(InputStream in,long size){super(in);left=size;}
        @Override public int read()throws IOException{
            int v=in.read();
            if(v>=0&&--left<0)throw new IOException(Deep.t("资源包大于预期"));
            return v;
        }
        @Override public int read(byte[] b,int off,int len)throws IOException{
            int n=in.read(b,off,(int)Math.min(len,left+1));
            if(n>0&&(left-=n)<0)throw new IOException(Deep.t("资源包大于预期"));
            return n;
        }
    }

    private void extract(ZipInputStream in,Entry e,File file,byte[] buf,long done,Progress progress)throws IOException{
        ZipEntry next=in.getNextEntry();
        if(next==null||!next.getName().equals(e.name)||next.getMethod()!=ZipEntry.STORED||
                next.getSize()!=e.length||next.getCompressedSize()!=e.length)
            throw new IOException(Deep.t("请选择本版完整资源包，文件不匹配：")+e.name);
        MessageDigest hash=DlcPack.sha();
        long count=0;
        DlcPack.mkdir(file.getParentFile());
        if(!file.createNewFile())throw new IOException(Deep.t("暂存路径已存在"));
        try(FileOutputStream out=new FileOutputStream(file)){
            for(int n;(n=in.read(buf))!=-1;){
                if(n==0||(count+=n)>e.length)throw new IOException(Deep.t("资源长度异常"));
                hash.update(buf,0,n);out.write(buf,0,n);
                if(progress!=null)progress.update((int)((done+count)*100/size));
            }
        }
        if(count!=e.length||!DlcPack.hex(hash.digest()).equals(e.sha))throw new IOException(Deep.t("资源校验失败：")+e.name);
    }
    private static final long SOURCE_SIZE=500085010L;
    private static final String SOURCE_HASH="989dea00803f8cdcade024f4647d480bb1ac0d437c254292c07549c272a4680c";
    private void readSource(InputStream source, File stage, Progress progress)throws IOException{
        Map<String,Entry> remaining=new HashMap<>();
        for(Entry e:entries)remaining.put("t-engine4-src-1.7.6/"+e.name,e);
        MessageDigest hash=DlcPack.sha();
        Bounded bound=new Bounded(new BufferedInputStream(source,262144),SOURCE_SIZE);
        DigestInputStream raw=new DigestInputStream(bound,hash);
        byte[] block=new byte[262144],header=new byte[512];
        long expanded=0;
        try(DataInputStream tar=new DataInputStream(new BufferedInputStream(
                new org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream(raw),262144))){
            for(int i=0;i<5000;i++){
                tar.readFully(header);
                if(header[0]==0)break;
                String path=new String(header,0,100,StandardCharsets.US_ASCII).trim();
                String oct=new String(header,124,12,StandardCharsets.US_ASCII).trim();
                if(!oct.matches("[0-7]{1,12}"))throw new IOException(Deep.t("无效的 TAR 长度"));
                long len=Long.parseLong(oct,8);
                if((expanded+=len)>2147483648L)throw new IOException(Deep.t("源码包超出限制"));
                Entry e=remaining.remove(path);
                File dest=null;
                if(e!=null){
                    if((header[156]!=48&&header[156]!=0)||len!=e.length)throw new IOException(Deep.t("游戏文件不符 ")+path);
                    dest=new File(stage,e.name);
                    DlcPack.mkdir(dest.getParentFile());
                    if(!dest.createNewFile())throw new IOException(Deep.t("重复资源"));
                }
                MessageDigest h=DlcPack.sha();
                try(OutputStream sink=e==null?null:new FileOutputStream(dest)){
                    for(long left=len;left>0;){
                        int n=(int)Math.min(left,block.length);
                        tar.readFully(block,0,n);
                        if(sink!=null){h.update(block,0,n);sink.write(block,0,n);}
                        left-=n;
                        if(progress!=null)progress.update((int)((SOURCE_SIZE-bound.left)*99/SOURCE_SIZE));
                    }
                }
                if(e!=null&&!e.sha.equals(DlcPack.hex(h.digest())))throw new IOException(Deep.t("游戏文件校验失败 ")+path);
                tar.readFully(block,0,(int)((512-len%512)%512));
            }
            while(raw.read(block)!=-1){}
            if(!remaining.isEmpty()||bound.left!=0||!SOURCE_HASH.equals(DlcPack.hex(hash.digest())))
                throw new IOException(Deep.t("请选择官方 1.7.6 完整源码包，未匹配文件 ")+remaining.size());
        }
    }
    synchronized void install(InputStream source,Progress progress)throws IOException{
        DlcPack.mkdir(root);
        File stage=new File(root,".incoming"),backup=new File(root,archive.sha+".old");
        restore();
        DlcPack.clear(stage);
        if(root.getUsableSpace()<size+RESERVE)throw new IOException(Deep.t("内部存储空间不足，至少需要 ")+((size+RESERVE)/1048576+1)+" MiB");
        MessageDigest hash=DlcPack.sha();
        BufferedInputStream probe=new BufferedInputStream(source,262144);
        Bounded bounded=new Bounded(probe,size);
        DigestInputStream raw=new DigestInputStream(bounded,hash);
        byte[] buf=new byte[262144];
        try{
            DlcPack.mkdir(stage);

            probe.mark(4);
            boolean tar=probe.read()==66&&probe.read()==90&&probe.read()==104;
            probe.reset();
            if(tar)readSource(probe,stage,progress);
            else try(ZipInputStream zip=new ZipInputStream(raw)){
                long done=0;
                for(Entry e:entries){
                    extract(zip,e,new File(stage,e.name),buf,done,progress);
                    done+=e.length;
                }
                if(zip.getNextEntry()!=null)throw new IOException(Deep.t("资源包有多余文件"));
                // Bytes prefetched by ZipInputStream have already entered the digest.
                while(raw.read(buf)!=-1){}
                if(bounded.left!=0||!DlcPack.hex(hash.digest()).equals(archive.sha))
                    throw new IOException(Deep.t("资源包不完整或已被修改"));
            }
            if(folder.exists()&&!folder.renameTo(backup))throw new IOException(Deep.t("无法保留旧资源"));
            if(!stage.renameTo(folder)){
                restore();
                throw new IOException(Deep.t("无法启用新资源"));
            }
            if(progress!=null)progress.update(100);
        }finally{
            DlcPack.clear(stage);
        }
    }
    void restore()throws IOException{
        File backup=new File(root,archive.sha+".old");
        if(backup.exists()){
            if(folder.exists())DlcPack.clear(backup);
            else if(!backup.renameTo(folder))throw new IOException(Deep.t("无法还原上次资源"));
        }
    }
}
