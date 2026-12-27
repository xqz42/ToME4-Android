package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;

/** Fetch a single public description on demand. Never download the addon for a preview. */
final class ModPreview {
    private final Game game;
    private final OfficialMods.Entry mod;
    private final OfficialMods.Request request=new OfficialMods.Request();
    private final ImageView icon;
    private final TextView intro,updated,byline;
    private final AlertDialog dialog;
    private final int unit;
    ModPreview(Game game,ContentMenu menu,OfficialMods.Entry entry,Runnable leave){
        this.game=game;mod=entry;
        unit=Math.round(game.getResources().getDisplayMetrics().density*8);
        ScrollView scroll=new ScrollView(game);
        LinearLayout body=new LinearLayout(game);scroll.addView(body);
        body.setOrientation(LinearLayout.VERTICAL);body.setPadding(2*unit,unit,2*unit,unit);
        LinearLayout row=new LinearLayout(game);row.setGravity(Gravity.CENTER_VERTICAL);body.addView(row);
        icon=new ImageView(game);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageBitmap(badge(mod.id));icon.setContentDescription(Deep.t("模组专属标识"));
        row.addView(icon,new LinearLayout.LayoutParams(10*unit,10*unit));
        LinearLayout meta=new LinearLayout(game);meta.setOrientation(LinearLayout.VERTICAL);
        meta.setPadding(2*unit,0,0,0);row.addView(meta,new LinearLayout.LayoutParams(0,-2,1));
        byline=line(meta,mod.author+"   ·   "+ModFilters.score(mod),16,0xffffdf9f);
        updated=line(meta,"ToME "+mod.version+"   ·   "+new ModFilters().stamp(mod),14,0xffb1cdd8);
        int downloads=Start.content.downloads(mod.key());
        line(meta,"tome-"+mod.id+".teaa"+(downloads>0?Deep.t("   ·   本机下载 ")+downloads+Deep.t(" 次"):""),14,0xffb1cdd8);
        intro=line(body,Deep.t("正在读取官网简介…"),16,Color.WHITE);
        intro.setLineSpacing(0,1.18f);intro.setPadding(0,unit,0,unit);
        line(body,entry.supported()?Deep.t("模组包含第三方代码。请先备份存档，只导入信任的模组。"):
            Deep.t("当前本体为 1.7.6。请到官网详情查找适配版本。"),13,0xffdebd83);
        AlertDialog.Builder b=new AlertDialog.Builder(game).setTitle(mod.title).setView(scroll)
            .setNeutralButton(Deep.t("官网详情"),(d,n)->OfficialSite.details(game,mod))
            .setNegativeButton(Deep.t("返回"),null);
        if(entry.supported())b.setPositiveButton(Deep.t("下载并检查"),(d,n)->{leave.run();menu.download(entry);});
        dialog=b.create();dialog.setOnDismissListener(d->request.cancel());dialog.show();
        new Thread(this::load,"Te4Preview").start();
    }
    private TextView line(LinearLayout parent,String s,int size,int color){
        TextView t=new TextView(game);t.setText(s);t.setTextSize(size);t.setTextColor(color);parent.addView(t);return t;
    }
    private boolean active(){
        return !request.cancelled()&&dialog.isShowing()&&!game.isDestroyed()&&!game.isFinishing();
    }
    private void load(){
        ModInfo.Preview p;
        try{p=request.preview(mod);}
        catch(Exception ex){
            game.runOnUiThread(()->{if(active())intro.setText(Deep.t("暂时无法读取简介，可点「官网详情」查看。"));});
            return;
        }
        game.runOnUiThread(()->{
            if(!active())return;
            intro.setText(p.intro.isEmpty()?Deep.t("作者未提供文字简介。"):p.intro);
            if(p.votes>=0)byline.append("  ("+p.votes+Deep.t(" 票)"));
            if(!p.changed.isEmpty())updated.setText("ToME "+mod.version+Deep.t("   ·   发布于 ")+p.changed);
        });
        if(p.picture.isEmpty()||request.cancelled())return;
        try{
            byte[] data=request.image(p.picture);
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(data,0,data.length,opts);
            int max=Math.max(opts.outWidth,opts.outHeight);
            if(max>8192||opts.outWidth<=0||opts.outHeight<=0)return;
            opts.inJustDecodeBounds=false;opts.inSampleSize=1;
            while(max/opts.inSampleSize>360)opts.inSampleSize*=2;
            if(request.cancelled())return;
            Bitmap cover=BitmapFactory.decodeByteArray(data,0,data.length,opts);
            if(cover!=null)game.runOnUiThread(()->{
                if(active()){icon.setImageBitmap(cover);icon.setContentDescription(Deep.t("官网模组缩略图"));}
            });
        }catch(java.io.IOException unavailable){
            // Keep the generated badge when the optional picture is unavailable.
        }
    }
    // Stable, locally drawn emblem for entries with no public thumbnail.
    private Bitmap badge(String id){
        Bitmap b=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        int seed=id.hashCode(),tone=(seed&0x7fffffff)%360;
        int primary=Color.HSVToColor(new float[]{tone,.57f,.85f});
        p.setShader(new LinearGradient(0,0,192,192,Color.HSVToColor(new float[]{tone,.74f,.34f}),0xff0a1522,Shader.TileMode.CLAMP));
        c.drawRoundRect(2,2,190,190,26,26,p);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setColor(primary);
        c.drawRoundRect(5,5,187,187,24,24,p);
        c.save();c.rotate(45,96,96);p.setColor(0xffc69c56);p.setStrokeWidth(2);
        c.drawRoundRect(36,36,156,156,9,9,p);c.restore();
        p.setStyle(Paint.Style.FILL);
        for(int y=0;y<5;y++)for(int x=0;x<5;x++){
            int k=y*3+Math.min(x,4-x);
            if(k!=8&&((seed>>>k)&1)==0)continue;
            p.setColor(k==8?0xffffe4a5:((seed>>>(k+15))&1)==1?primary:0xffe6f0ec);
            int l=48+x*20,t=48+y*20;
            c.drawRoundRect(l,t,l+16,t+16,3,3,p);
        }
        return b;
    }
}
