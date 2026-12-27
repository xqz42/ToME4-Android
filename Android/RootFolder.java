package org.tome.mobilelab;

import java.io.File;
import java.io.IOException;

/** Legacy shared-storage directory validation; intentionally independent of Android APIs. */
final class RootFolder {
    static final String ROOT="tome4", MOD="mod", DLC="dlc";
    static File ensure(File storageRoot) throws IOException {
        return ensureChild(storageRoot,ROOT);
    }
    static File ensureChild(File parent,String name)throws IOException{
        File target=new File(parent,name);
        String[] names=parent.list((dir,s)->name.equalsIgnoreCase(s));
        if(names==null)throw new IOException(Deep.t("无法查看 ")+parent);
        for(String actual:names)if(!actual.equals(name))
            throw new IOException(Deep.t("已存在 ")+actual+Deep.t("，请先手动改为小写 ")+name);
        if(!target.exists()&&!target.mkdir()&&!target.isDirectory())throw new IOException(Deep.t("无法创建 ")+target);
        if(!target.isDirectory()||!target.getCanonicalFile().equals(new File(parent.getCanonicalFile(),name)))
            throw new IOException(Deep.t("请检查同名文件或链接 ")+target);
        return target;
    }
    static void children(File root)throws IOException{
        IOException problem=null;
        for(String name:new String[]{MOD,DLC})try{ensureChild(root,name);}
        catch(IOException e){if(problem==null)problem=e;else problem.addSuppressed(e);}
        if(problem!=null)throw problem;
    }
}
