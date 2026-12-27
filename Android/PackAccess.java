package org.tome.mobilelab;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.zip.ZipFile;

/** Read-only resource import. Never requires granting the app access to all files. */
final class PackAccess {
    static final int PICK=7321;
    static GamePack catalog(Context context)throws IOException{
        try(ZipFile apk=new ZipFile(context.getApplicationInfo().sourceDir)){
            return GamePack.read(context.getFilesDir(),apk);
        }
    }
    static void pick(Activity a){
        Intent request=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivityForResult(request,PICK);
    }
    static InputStream selected(Context c,Uri uri)throws IOException{
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException(Deep.t("请通过系统文件选择器选择资源 ZIP"));
        InputStream input=c.getContentResolver().openInputStream(uri);
        if(input==null)throw new IOException(Deep.t("无法读取所选文件"));
        return input;
    }
    // Look for the exact versioned name only, never scan the user's other files.
    static InputStream automatic(Context c,GamePack pack)throws Exception{
        if(Build.VERSION.SDK_INT<29){
            if(Exports.needsPermission(c))return null;
            File parent=new File(Environment.getExternalStorageDirectory(),RootFolder.ROOT);
            File f=new File(parent,pack.name);
            return f.isFile()?new FileInputStream(f):null;
        }
        Uri tree=Exports.tree(c);
        if(tree==null)return null;
        Exports.verifyTree(c,tree);
        Uri doc=DocumentsContract.buildDocumentUriUsingTree(tree,
                DocumentsContract.getTreeDocumentId(tree)+"/"+pack.name);
        try{return selected(c,doc);}
        catch(FileNotFoundException absent){return null;}
    }
}
