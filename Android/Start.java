package org.tome.mobilelab;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import android.util.Log;
import java.io.*;
import java.util.zip.*;
import java.security.*;
import java.nio.charset.StandardCharsets;

public final class Start extends Activity {
    static volatile boolean prepared;
    static volatile ContentStore content;
    TextView status;
    ProgressBar progress;
    DisplayPicker picker;
    private android.app.AlertDialog introduction;
    private static final String INTRO_VERSION="panel-introduction-version";
    private boolean preparing;
    private GamePack requested;
    private android.app.AlertDialog resourceDialog;
    static final String INDEX="assets/upstream.tsv";
    protected void onCreate(Bundle state){
        super.onCreate(state);
        // A launcher re-entry above the running SDL activity must never start a second engine.
        if(!isTaskRoot()){finish();return;}
        LinearLayout panel=new LinearLayout(this);
        panel.setGravity(Gravity.CENTER);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xff111c25);
        TextView title=new TextView(this);
        title.setText("Tales of Maj’Eyal"); title.setTextSize(34);
        title.setTextColor(0xffebc988); panel.addView(title);
        status=new TextView(this); status.setPadding(0,32,0,18);
        status.setText(new MenuLanguage(this).text("正在检查游戏资源…")); status.setTextSize(17);
        panel.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        panel.addView(progress,getResources().getDisplayMetrics().widthPixels/2,18);
        setContentView(panel);
        android.content.SharedPreferences prefs=getSharedPreferences("transfer",0);
        boolean first=!prefs.getBoolean("askedRoot",false);
        if(android.os.Build.VERSION.SDK_INT<29){
            if(first&&Exports.needsPermission(this)){
                prefs.edit().putBoolean("askedRoot",true).apply();
                Exports.legacy(this,600,this::begin);
            }else begin();
            return;
        }
        // A persisted URI grant can outlive the folder. Recheck the actual document
        // off the UI thread and offer one repair prompt if the old grant is stale.
        new Thread(()->{
            android.net.Uri tree=Exports.tree(this);
            boolean ok=false;
            if(tree!=null)try{Exports.verifyTree(this,tree);ok=true;}
            catch(Exception missing){Log.w("ToME-Folders",Deep.t("上次选择的目录已不可用"),missing);}
            final boolean repair=!ok&&(first||prefs.contains("rootTree"));
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                if(repair){
                    prefs.edit().putBoolean("askedRoot",true).remove("rootTree").apply();
                    Exports.ask(this,601,this::begin);
                }else begin();
            });
        },"ToME-CheckGrant").start();
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==600)begin();
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==601){Exports.accept(this,result,data);begin();}
        if(code==PackAccess.PICK&&!preparing){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null){
                preparing=true;
                status.setText(Deep.t("正在校验资源包…"));
                new Thread(()->start(data.getData()),"ImportResources").start();
            }else if(requested!=null)askResources(requested,"");
            else begin();
        }
    }
    void begin(){
        if(preparing||isFinishing()||isDestroyed())return;
        preparing=true;
        if(ContentStore.interrupted(this)){
            new android.app.AlertDialog.Builder(this).setTitle(Deep.t("上次运行未正常退出"))
                .setMessage(Deep.t("上次加载了外部模组。可以先停用它们再启动，之后在系统设置中逐个启用。存档、DLC 和内置模组会保留。"))
                .setCancelable(false)
                .setNegativeButton(Deep.t("照常启动"),(d,i)->prepare())
                .setPositiveButton(Deep.t("停用外部模组"),(d,i)->{ContentStore.disableAll(this);prepare();}).show();
        }else prepare();
    }
    void prepare(){
        new Thread(()->start(null),"PrepareAssets").start();
    }
    private void askResources(GamePack pack,String why){
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            requested=pack;
            preparing=false;
            progress.setProgress(0);
            MenuLanguage lang=new MenuLanguage(this);
            status.setText(lang.text("等待导入游戏资源"));
            String help=!lang.chinese()?lang.text("纯净版导入"):"请选择官方完整源码 t-engine4-src-1.7.6.tar.bz2，无需解压。也支持兼容资源 ZIP。请勿选择 GitHub 的 Source code 文件。\n\n"+pack.name+"\n\n请预留至少 1 GB 内部空间。";
            android.widget.Button download=new android.widget.Button(this);
            download.setText(Deep.t("下载并安装官方游戏数据"));
            download.setOnClickListener(v->{
                resourceDialog.dismiss();
                OfficialData.show(this,()->begin(),()->askResources(pack,""));
            });
            resourceDialog=new android.app.AlertDialog.Builder(this)
                .setView(download).setTitle(lang.text("导入游戏资源")).setMessage(why.isEmpty()?help:why+"\n\n"+help)
                .setPositiveButton(lang.text("选择源码包或 ZIP"),(d,i)->{
                    try{PackAccess.pick(this);}
                    catch(android.content.ActivityNotFoundException missing){askResources(pack,lang.text("未找到系统文件选择器，请使用 tome4 目录。"));}
                })
                .setNeutralButton(lang.text("重新检查"),(d,i)->{status.setText(lang.text("正在检查游戏资源…"));begin();})
                .setNegativeButton(lang.text("退出"),(d,i)->finish()).setOnCancelListener(d->finish()).show();
        });
    }
    @Override protected void onDestroy(){
        if(picker!=null)picker.dismiss();
        if(introduction!=null)introduction.dismiss();
        if(resourceDialog!=null)resourceDialog.dismiss();
        super.onDestroy();
    }
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(Integer.toHexString((b&255)+256).substring(1));
        return s.toString();
    }
    private static boolean matches(File file,long size,String hash)throws IOException{
        return file.isFile()&&file.length()==size&&DlcPack.hash(file).equals(hash);
    }
    private static File source(GamePack pack,ContentStore store,File[] prior,String[] row)throws IOException{
        String path=row[2],hash=row[0];
        long size=Long.parseLong(row[1]);
        File supplied=store.sources.get(path);
        if(supplied!=null){
            if(matches(supplied,size,hash))return supplied;
            throw new IOException(Deep.t("导入的模组或 DLC 已变化，请核对 ")+path);
        }
        File from=new File(pack.folder,path);
        if(matches(from,size,hash))return from;
        // A previous full installation can have a different tree ID due to DLC
        // or custom mods. Reuse only bytes matching this APK's signed inventory.
        if(prior!=null)for(File dir:prior){
            File candidate=new File(dir,path);
            if(matches(candidate,size,hash))return candidate;
        }
        throw new GamePack.Missing(pack);
    }
    private void reportProgress(String action,int pct){
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            status.setText(action+"   "+pct+"%");
            progress.setProgress(pct);
        });
    }
    private void unpack(GamePack pack,InputStream stream)throws IOException{
        int[] previous={-1};
        pack.install(stream,pct->{
            if(previous[0]!=pct){
                previous[0]=pct;
                reportProgress(Deep.t("正在导入并校验游戏资源"),pct);
            }
        });
        Log.i("ToME-Pack",Deep.t("已校验独立资源包 ")+pack.name);
    }
    private synchronized File prepareFiles(Uri selected)throws Exception{
        File root=new File(getFilesDir(),"versions");
        GamePack pack=PackAccess.catalog(this);
        synchronized(Start.class){
            pack.restore();
            DlcPack.clear(new File(pack.root,".incoming"));
            if(selected!=null){
                try(InputStream in=PackAccess.selected(this,selected)){unpack(pack,in);}
                catch(Exception invalid){askResources(pack,Deep.t("导入失败。")+invalid.getMessage());return null;}
            }
            try{return install(root,getApplicationInfo().sourceDir,this,pack);}
            catch(GamePack.Missing missing){
                ContentStore.finished(this);
                if(selected==null){
                    try(InputStream in=PackAccess.automatic(this,pack)){
                        if(in==null){askResources(pack,"");return null;}
                        unpack(pack,in);
                    }catch(Exception invalid){askResources(pack,Deep.t("自动导入失败。")+invalid.getMessage());return null;}
                    try{return install(root,getApplicationInfo().sourceDir,this,pack);}
                    catch(GamePack.Missing stillMissing){ContentStore.finished(this);}
                }
                throw new IOException(Deep.t("资源清单与实际安装内容不匹配"));
            }
        }
    }
    static File install(File root,String apk,Start owner,GamePack pack) throws Exception {
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[262144];
        try(ZipFile zip=new ZipFile(apk)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=zip.getInputStream(zip.getEntry(INDEX))){
                for(int n;(n=in.read(buf))>0;)out.write(buf,0,n);
            }
            byte[] base=out.toByteArray();
            out.reset();
            try(InputStream in=zip.getInputStream(zip.getEntry("res/raw/dlc.tsv"))){
                for(int n;(n=in.read(buf))>0;)out.write(buf,0,n);
            }
            ContentStore store=new ContentStore(owner,root,base,out.toByteArray());
            content=store;
            byte[] index=store.index();
            String id=hex(digest.digest(index));
            File dst=new File(root,id),tmp=new File(root,id+".new");
            String[] rows=new String(index,StandardCharsets.UTF_8).split("\n");
            boolean ready=dst.isDirectory();
            long total=0,done=0;
            java.util.Map<String,File> verified=new java.util.HashMap<>();
            File[] prior=root.listFiles(f->f.getName().matches("[a-f0-9]{64}")&&!f.equals(dst)&&f.isDirectory());
            int prev=-1;
            for(String row:rows)total+=Long.parseLong(row.split("\t")[1]);
            for(String row:rows){
                String[] f=row.split("\t");
                long size=Long.parseLong(f[1]);
                File file=new File(dst,f[2]);
                if(matches(file,size,f[0]))verified.put(f[2],file);
                else{
                    ready=false;
                    verified.put(f[2],source(pack,store,prior,f));
                }
                done+=size;
                int pct=(int)(done*100/total);
                if(pct!=prev){prev=pct;owner.reportProgress(Deep.t("正在核对游戏资源"),pct);}
            }
            if(ready){
                Log.i("ToME-Pack",Deep.t("已复用现有游戏目录 ")+id);
                return dst;
            }
            // Never open a stale link for writing, even after an interrupted install.
            DlcPack.clear(tmp);
            DlcPack.mkdir(tmp);
            for(String row:rows){
                String[] f=row.split("\t");
                File file=new File(tmp,f[2]);
                if(!file.getCanonicalPath().startsWith(tmp.getCanonicalPath()+"/"))throw new IOException(Deep.t("非法路径"));
                DlcPack.mkdir(file.getParentFile());
                long length=Long.parseLong(f[1]);
                File checked=verified.get(f[2]);
                if(checked!=null&&ContentStore.linkVerified(checked,file))continue;
                if(tmp.getUsableSpace()<length+GamePack.RESERVE)throw new IOException(Deep.t("内部存储空间不足，请清理后重试"));
                if(checked==null)throw new IOException(Deep.t("资源来源缺失"));
                try(InputStream in=new FileInputStream(checked);
                    FileOutputStream sink=new FileOutputStream(file)){
                    for(int n;(n=in.read(buf))>0;){sink.write(buf,0,n);digest.update(buf,0,n);}
                }
                if(file.length()!=length||!hex(digest.digest()).equals(f[0]))throw new IOException(Deep.t("校验失败 ")+f[2]);
            }
            File previous=new File(root,id+".old."+System.currentTimeMillis());
            if(dst.exists()&&!dst.renameTo(previous))throw new IOException(Deep.t("无法备份"));
            if(!tmp.renameTo(dst)){
                if(previous.exists()&&!previous.renameTo(dst))throw new IOException(Deep.t("启用失败，保留旧资源于 ")+previous);
                throw new IOException(Deep.t("无法启用新版本"));
            }
            Log.i("ToME-Pack",Deep.t("已启用已校验游戏目录 ")+id);
            return dst;
        }
    }
    void seed(String name,String value) throws IOException {
        File dir=new File(Vault.home(this),Vault.TREE+"/settings");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException(Deep.t("无法创建设置目录"));
        File f=new File(dir,name+".cfg");
        if(f.createNewFile()){
            try(FileOutputStream out=new FileOutputStream(f)){out.write((name+" = "+value+"\n").getBytes(StandardCharsets.UTF_8));}
        }
    }
    void start(Uri selected){
        try {
            try{Exports.prepare(this);}
            catch(Exception e){
                Reports.error(this,e);
                runOnUiThread(()->Toast.makeText(this,Deep.t("请检查内部存储/tome4、mod、dlc 或在系统设置中重新授权"),Toast.LENGTH_LONG).show());
            }

            File data=prepareFiles(selected);
            if(data==null||isFinishing()||isDestroyed())return;
            Vault.activate(this);
            SaveRecovery.startup(this);
            seed("disable_all_connectivity","true");
            // Seed only a fresh install. Old choices and save dependencies are untouched.
            if(!content.warnings.isEmpty()){
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    new android.app.AlertDialog.Builder(this).setTitle(Deep.t("附加内容未完整加载"))
                        .setMessage(android.text.TextUtils.join("\n",content.warnings))
                        .setCancelable(false).setPositiveButton(Deep.t("继续"),(d,i)->display(data)).show();
                });
            }else display(data);
        }catch(Exception e){
            Reports.error(this,e);Log.e("Te4Mobile","Install",e);
            runOnUiThread(()->{
                status.setText(Deep.t("安装失败，点此重试\n")+e);
                status.setOnClickListener(v->{v.setOnClickListener(null);preparing=false;begin();});
            });
        }
    }
    private void display(File data){
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            ScreenFit fit=new ScreenFit(this);
            if(fit.shouldAsk()){
                android.view.View splash=(android.view.View)status.getParent();
                splash.setVisibility(android.view.View.INVISIBLE);
                picker=new DisplayPicker(this,fit,true,(choice,unused)->{
                    splash.setVisibility(android.view.View.VISIBLE);
                    status.setText(Deep.t("正在应用显示设置…"));
                    new Thread(()->launch(data,fit,choice),"PrepareDisplay").start();
                });
                picker.show();
            }else new Thread(()->launch(data,fit,null),"PrepareDisplay").start();
        });
    }
    private void launch(File data,ScreenFit fit,ScreenFit.Choice choice){
        final int version;
        try{
            version=getPackageManager().getPackageInfo(getPackageName(),0).versionCode;
            fit.apply(choice);
        }catch(Exception e){
            Reports.error(this,e);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                status.setText(Deep.t("显示设置保存失败，请检查存储空间后重试"));
                status.setOnClickListener(v->{v.setOnClickListener(null);preparing=false;begin();});
            });
            return;
        }
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            if(fit.prefs.getInt(INTRO_VERSION,-1)==version){enter(data);return;}
            MenuLanguage lang=new MenuLanguage(this);
            status.setText(lang.text("显示设置已保存"));
            introduction=new android.app.AlertDialog.Builder(this).setTitle(lang.text("游戏内下载 MOD · 触控指南"))
                .setMessage(!lang.chinese()?lang.text("首次提示"):"纯净版不含游戏资源、DLC 和模组。请自行准备合法资源。\n\n"+
                    "主菜单 → 插件 / Addons → 顶部官网链接 Te4.org Addons\n"+
                    "联网即可在游戏内搜索 MOD，无需登录。选中模组，点「下载并检查」→「确认导入」。保存退出并重启后，在「插件」里确认已启用。\n\n"+
                    "轻点右侧 ☰ 打开菜单，点右上角「关闭」回到游戏。\n\n"+
                    "游戏操作　切换摇杆和方向键、直触和触控板。点地后 1.8 秒内再点同一格才移动，点地光圈可自定义。\n\n"+
                    "界面定制　游戏中控件位置固定。点「自定义面板」后拖动控件或轻点修改。工具栏有「头像与等级」和「全部控件」，隐藏的按键也能找到。最后点「保存」。\n\n"+
                    "临时收起　点「隐藏」收起按键，在原处点「显示」找回。\n\n"+
                    "查看说明　☰ → 系统设置 → 第一项「用户手册」。点「目录」可跳到对应章节。")
                .setCancelable(false).setPositiveButton(lang.text("知道了，进入游戏"),(d,i)->{
                    fit.prefs.edit().putInt(INTRO_VERSION,version).apply();
                    enter(data);
                }).create();
            introduction.setCanceledOnTouchOutside(false);
            introduction.show();
        });
    }
    private void enter(File data){
        if(isFinishing()||isDestroyed())return;
        prepared=true;
        startActivity(new Intent(this,Game.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("path",data.getAbsolutePath()));
        finish();
    }
}

