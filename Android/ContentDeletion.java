package org.tome.mobilelab;

import java.io.*;

/** Narrow deletion primitive for app owned imported content; never traverses links. */
final class ContentDeletion {
    private ContentDeletion() {}

    static void deleteChild(File parent, File target, String requiredName) throws IOException {
        File root=parent.getCanonicalFile();
        File absolute=target.getAbsoluteFile();
        if(absolute.getParentFile()==null||!absolute.getParentFile().getCanonicalFile().equals(root)
                ||!absolute.getName().matches(requiredName))
            throw new IOException(Deep.t("拒绝删除应用内容目录之外的文件"));
        unlink(new File(root,absolute.getName()));
    }
    private static void unlink(File item)throws IOException {
        if(!item.getCanonicalFile().equals(item)||item.isDirectory())
            throw new IOException(Deep.t("拒绝删除链接或目录"));
        if(item.exists()&&(!item.isFile()||!item.delete()))
            throw new IOException(Deep.t("无法移除应用内文件 ")+item.getName());
    }

    // The game tree can hold hard links *or* verified copies of an import.
    // Remove only exact manifest paths and hashes, never a whole game tree.
    static void cached(File original,File dedicated,String relative,String hash)throws IOException {
        boolean dlc=dedicated!=null;
        if(!hash.matches("[a-f0-9]{64}")||!relative.matches(dlc
                ?"game/dlcs/[A-Za-z0-9_-]+\\.teaac?":"game/addons/tome-[a-z0-9_-]{1,96}\\.teaa"))
            throw new IOException(Deep.t("内容清单无效"));
        File root=original.getParentFile().getCanonicalFile();
        File[] dirs=root.listFiles();
        if(dirs==null){if(!root.exists())return;throw new IOException(Deep.t("无法列出资源缓存"));}
        for(File dir:dirs){
            if(dir.getName().equals(original.getName()))continue;
            if(!dir.getName().matches("[a-f0-9]{64}")&&!(dlc&&dir.getName().matches("dlc-[a-f0-9]{64}")
                    &&dir.getName().equals(dedicated.getName())))continue;
            File file=new File(dir,relative);
            if(!file.exists())continue;
            if(!file.getCanonicalFile().equals(file)||!file.isFile())throw new IOException(Deep.t("缓存路径异常"));
            if(DlcPack.hash(file).equals(hash))unlink(file);
        }
    }
}
