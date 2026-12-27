package org.tome.mobilelab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Map;
import java.util.zip.*;

/** Only the signed APK's catalog supplies output names. Never extract a selected archive wholesale. */
final class DlcPack {
    final String rows, archive;
    final long length;
    final File folder, legacy, stage;
    private static final int BUFFER=256*1024;

    DlcPack(File root,byte[] base,byte[] catalog)throws IOException {
        String text=new String(catalog,StandardCharsets.UTF_8).replace("\r\n","\n");
        int end=text.indexOf('\n');
        String[] header=text.substring(0,end).split("\t");
        archive=header[0];length=Long.parseLong(header[1]);
        rows=text.substring(end+1);
        if(!header[2].equals("@dlcs")||!archive.matches("[0-9a-f]{64}")||rows.isEmpty())
            throw new IOException(Deep.t("资料片清单不完整"));
        for(String row:rows.split("\n")){
            String[] f=row.split("\t");
            if(f.length!=3||!f[2].matches("game/dlcs/[A-Za-z0-9_-]+\\.teaa[c]?"))
                throw new IOException(Deep.t("资料片路径无效"));
        }
        MessageDigest full=sha();
        full.update(base);
        // Same order as the first V0.04. Reuse an intact installation without copying 948 MiB.
        legacy=new File(root,hex(full.digest(rows.getBytes(StandardCharsets.UTF_8))));
        folder=new File(root,"dlc-"+archive);
        stage=new File(root,".dlc-incoming");
    }
    static MessageDigest sha(){
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    static String hex(byte[] data){
        StringBuilder s=new StringBuilder();
        for(byte b:data)s.append(Integer.toHexString((b&255)+256).substring(1));
        return s.toString();
    }
    static String hash(File file)throws IOException {
        MessageDigest h=sha();
        byte[] buffer=new byte[BUFFER];
        try(InputStream in=new FileInputStream(file)){
            for(int n;(n=in.read(buffer))!=-1;)h.update(buffer,0,n);
        }
        return hex(h.digest());
    }
    static void mkdir(File dir)throws IOException {
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException(Deep.t("无法创建资源目录"));
    }
    static void clear(File dir)throws IOException {
        if(!dir.exists())return;
        // /data/user/0 may alias /data/data. Resolve the parent first, but
        // never recurse through a symlink occupying the staging entry itself.
        File parent=dir.getAbsoluteFile().getParentFile().getCanonicalFile();
        if(dir.isDirectory()&&new File(parent,dir.getName()).equals(dir.getCanonicalFile())){
            File[] items=dir.listFiles();
            if(items==null)throw new IOException(Deep.t("无法读取临时目录"));
            for(File child:items)clear(child);
        }
        if(!dir.delete())throw new IOException(Deep.t("无法清理上一次导入的临时文件"));
    }
    boolean valid(File source)throws IOException {
        if(!source.isDirectory())return false;
        for(String row:rows.split("\n")){
            String[] f=row.split("\t");
            File p=new File(source,f[2]);
            if(!p.isFile()||p.length()!=Long.parseLong(f[1])||!hash(p).equals(f[0]))return false;
        }
        return true;
    }
    /** Return the signed catalog path only when one standalone DLC file matches byte for byte. */
    String identifyPart(File candidate)throws IOException {
        if(!candidate.isFile())return null;
        long size=candidate.length();
        String hash=hash(candidate);
        for(String row:rows.split("\n")){
            String[] f=row.split("\t");
            if(size==Long.parseLong(f[1])&&hash.equals(f[0]))return f[2];
        }
        return null;
    }
    /** Install standalone resources only as a complete set from the signed catalog. */
    final class Parts implements AutoCloseable {
        private final Map<String,File> files=new java.util.LinkedHashMap<>();
        private final File scratch=new File(stage.getParentFile(),".dlc-parts");
        private final long max;
        Parts()throws IOException{
            long size=0;
            for(String row:rows.split("\n"))size=Math.max(size,Long.parseLong(row.split("\t")[1]));
            max=size;
            clear(scratch);mkdir(scratch);
        }
        boolean offer(InputStream in)throws IOException{
            File tmp=File.createTempFile("dlc-",".part",scratch);
            boolean keep=false;
            try{
                long remaining=max;
                try(FileOutputStream sink=new FileOutputStream(tmp)){
                    byte[] buf=new byte[BUFFER];
                    for(int n;(n=in.read(buf))!=-1;){
                        if((remaining-=n)<0)throw new IOException(Deep.t("散件超过清单大小"));
                        sink.write(buf,0,n);
                    }
                }
                String path=identifyPart(tmp);
                if(path==null||files.containsKey(path))return false;
                files.put(path,tmp);keep=true;return true;
            }finally{if(!keep&&!tmp.delete()&&tmp.exists())throw new IOException(Deep.t("无法回收临时散件"));}
        }
        void install(Progress progress)throws IOException{installParts(files,progress);}
        public void close()throws IOException{clear(scratch);}
    }
    synchronized void installParts(Map<String,File> parts,Progress progress)throws IOException {
        if(parts.size()!=rows.split("\n").length)throw new IOException(Deep.t("资料片散件不完整或有重复，请选择全部官方 DLC 文件"));
        clear(stage);mkdir(stage);
        try{
            long need=0;
            for(String row:rows.split("\n")){String[] f=row.split("\t");File src=parts.get(f[2]);
                if(src==null||!src.isFile()||src.length()!=Long.parseLong(f[1])||!hash(src).equals(f[0]))
                    throw invalid();
                need+=src.length();
            }
            if(stage.getUsableSpace()<need+32L*1024*1024)throw new IOException(Deep.t("内部存储空间不足"));
            long done=0;int last=-1;byte[] buffer=new byte[BUFFER];
            for(String row:rows.split("\n")){String[] f=row.split("\t");File src=parts.get(f[2]),dst=new File(stage,f[2]);
                mkdir(dst.getParentFile());
                try(InputStream in=new FileInputStream(src);FileOutputStream out=new FileOutputStream(dst)){
                    for(int n;(n=in.read(buffer))!=-1;){out.write(buffer,0,n);done+=n;int pct=(int)(100*done/need);if(pct!=last){last=pct;progress.update(pct);}}
                    out.getFD().sync();
                }
                if(dst.length()!=Long.parseLong(f[1])||!hash(dst).equals(f[0]))throw invalid();
            }
            activateStage(progress);
        }finally{clear(stage);}
    }
    private void activateStage(Progress progress)throws IOException {
        if(folder.exists()){
            if(valid(folder))return;
            if(!folder.renameTo(new File(folder.getParentFile(),folder.getName()+".bad."+System.currentTimeMillis())))
                throw new IOException(Deep.t("无法保留旧资料片"));
        }
        if(!stage.renameTo(folder))throw new IOException(Deep.t("未能启用资料片，请检查内部存储"));
        progress.update(100);
    }
    File installed()throws IOException {
        if(valid(folder))return folder;
        return valid(legacy)?legacy:null;
    }
    interface Progress { void update(int percent); }
    private static IOException invalid(){
        return new IOException("资料片包不匹配或文件损坏。请选择配套的 DLC ZIP 原件，无需解压。");
    }
    // The hash covers local headers, payload, central directory and exact EOF.
    // Stored entries only, bounded sizes, one streaming pass, no second copy of the ZIP.
    synchronized void install(InputStream input,Progress progress)throws IOException {
        clear(stage);
        mkdir(stage);
        try{
            if(stage.getUsableSpace()<length+32L*1024*1024)
                throw new IOException(Deep.t("内部存储空间不足，请至少留出 ")+(length/1048576+33)+" MiB");
            byte[] buffer=new byte[BUFFER];
            MessageDigest whole=sha();
            long done=0;
            int last=-1;
            try(DigestInputStream raw=new DigestInputStream(new BufferedInputStream(input,BUFFER),whole);
                ZipInputStream zip=new ZipInputStream(raw)){
                for(String row:rows.split("\n")){
                    String[] f=row.split("\t");
                    long size=Long.parseLong(f[1]);
                    ZipEntry item=zip.getNextEntry();
                    if(item==null||!item.getName().equals(f[2])||item.getMethod()!=ZipEntry.STORED||
                       item.getSize()!=size||item.getCompressedSize()!=size)throw invalid();
                    File dst=new File(stage,f[2]);
                    mkdir(dst.getParentFile());
                    MessageDigest hash=sha();
                    try(FileOutputStream out=new FileOutputStream(dst)){
                        for(int n;(n=zip.read(buffer))!=-1;){
                            if((size-=n)<0)throw invalid();
                            hash.update(buffer,0,n);
                            out.write(buffer,0,n);
                            done+=n;
                            int pct=(int)(100*done/length);
                            if(pct!=last){last=pct;progress.update(pct);}
                        }
                        out.getFD().sync();
                    }
                    if(size!=0||!hex(hash.digest()).equals(f[0]))throw invalid();
                }
                if(zip.getNextEntry()!=null)throw invalid();
                // ZipInputStream can buffer part of the central directory. Those
                // bytes have already gone through the digest, drain only the rest.
                long trailing=0;
                for(int n;(n=raw.read(buffer))!=-1;)if((trailing+=n)>65536)throw invalid();
                if(!archive.equals(hex(whole.digest())))throw invalid();
            }catch(ZipException|EOFException|IllegalArgumentException e){throw invalid();}
            if(folder.exists()){
                if(valid(folder))return;
                if(!folder.renameTo(new File(folder.getParentFile(),folder.getName()+".bad."+System.currentTimeMillis())))
                    throw new IOException(Deep.t("无法保留旧资料片"));
            }
            if(!stage.renameTo(folder))throw new IOException(Deep.t("未能启用资料片，请检查内部存储"));
            progress.update(100);
        }finally{clear(stage);}
    }
}
