package org.tome.mobilelab;
import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.*;
import android.view.*;
import android.text.*;
import android.util.TypedValue;
import java.util.Locale;

/** Visual defaults are stored by panel. A button may override its three colours. */
final class Appearance {
    static final String[] key={"fill","edge","ink","accent","stroke","round","scale","alpha","font","keyboard","entry"};
    static final String[] title={"按键底色","边框颜色","文字颜色","选中背景","边框粗细","圆角","按键大小","面板不透明度","文字大小","键盘行高","菜单入口大小"};
    static final int[] base={0x102431,0xba9451,0xffe4ad,0xeac17d,2,24,100,100,100,100,100};
    static final int[] min={0,0,0,0,0,0,60,15,60,65,65};
    static final int[] max={0xffffff,0xffffff,0xffffff,0xffffff,8,50,165,100,160,135,150};
    static final int[][] themes={{0x102431,0xba9451,0xffe4ad,0xeac17d},{0x0d3035,0x60ccaf,0xd7fff6,0x55dfc6},{0x251c3c,0xb297ec,0xf3e8ff,0xd9baff},{0x121417,0xadb8bf,0xffffff,0x9ac8f3},{0xf7ecd5,0x704320,0x261709,0xefbb71}};
    final Controls ui;
    int[] vals=base.clone();
    Appearance(Controls u){ui=u;read();}
    String prefix(){return "style-"+ui.deck.slot+"-";}
    void read(){for(int i=0;i<key.length;i++)vals[i]=ui.prefs.getInt(prefix()+key[i],base[i]);}
    void apply(TextView v,int height,int[] custom,boolean lit){
        int bg=lit?vals[3]:custom!=null&&custom[0]>=0?custom[0]:vals[0];
        int border=custom!=null&&custom[1]>=0?custom[1]:vals[1];
        int fg=custom!=null&&custom[2]>=0?custom[2]:vals[2];
        if(lit)fg=(Color.red(bg)*3+Color.green(bg)*6+Color.blue(bg))>1450?0x101010:0xffffff;
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(0xff000000|bg);shape.setCornerRadius(height*vals[5]/100f);
        shape.setStroke(Math.round(vals[4]*ui.unit/70f),0xff000000|border);
        v.setBackground(shape);v.setTextColor(0xff000000|fg);
    }
    LinearLayout body(){
        LinearLayout b=new LinearLayout(ui.game);b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(ui.unit/2,8,ui.unit/2,8);return b;
    }
    static String hex(int rgb){return String.format(Locale.ROOT,"#%06X",rgb&0xffffff);}
    void swatch(Button b,int idx,int color){
        b.setText((b.getTag() instanceof String?(String)b.getTag():Deep.t(title[idx]))+"   "+(color<0?Deep.t("跟随面板"):hex(color)));b.setAllCaps(false);
        GradientDrawable dot=ui.shape(0xff000000|(color<0?vals[idx]:color),0xff999999,8);
        dot.setBounds(0,0,ui.unit/2,ui.unit/2);b.setCompoundDrawables(dot,null,null,null);
    }
    void colors(LinearLayout b,int[] data,int count,Runnable update){
        colors(b,data,count,update,null);
    }
    void colors(LinearLayout b,int[] data,int count,Runnable update,String[] labels){
        colors(b,data,count,update,labels,data==vals?base:null);
    }
    void colors(LinearLayout b,int[] data,int count,Runnable update,String[] labels,int[] defaults){
        for(int i=0;i<count;i++){
            int idx=i;
            Button btn=new Button(ui.game);if(labels!=null)btn.setTag(labels[i]);swatch(btn,idx,data[i]);b.addView(btn);
            btn.setOnClickListener(v->{
                LinearLayout box=body();
                EditText value=new EditText(ui.game);value.setHint("#RRGGBB");value.setSingleLine(true);
                value.setSelectAllOnFocus(true);value.setText(hex(data[idx]<0?vals[idx]:data[idx]));box.addView(value);
                LinearLayout palette=new LinearLayout(ui.game);box.addView(palette);
                for(int c:new int[]{0x08141d,0x31445b,0x138580,0x91f6d6,0xf7ca77,0xf08080,0xc3a2ff,0xffffff}){
                    View chip=new View(ui.game);chip.setBackground(ui.shape(c|0xff000000,0xff777777,8));
                    chip.setContentDescription(Deep.t("颜色 ")+hex(c));
                    chip.setOnClickListener(z->value.setText(hex(c)));
                    palette.addView(chip,new LinearLayout.LayoutParams(0,ui.unit,1));
                }
                Runnable refresh=()->{swatch(btn,idx,data[idx]);update.run();};
                AlertDialog dlg=new AlertDialog.Builder(ui.game).setTitle(labels==null?Deep.t(title[idx]):labels[idx]).setView(box)
                    .setNeutralButton(defaults==null?Deep.t("跟随面板"):Deep.t("默认"),(d,n)->{data[idx]=defaults==null?-1:defaults[idx];refresh.run();})
                    .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("确定"),null).show();
                dlg.getButton(-1).setOnClickListener(z->{
                    String s=value.getText().toString().trim();
                    if(!s.matches("#?[a-fA-F0-9]{6}")){value.setError(Deep.t("请输入六位十六进制颜色"));return;}
                    data[idx]=Integer.parseInt(s.replace("#",""),16);refresh.run();dlg.dismiss();
                });
            });
        }
    }
    void open(){
        LinearLayout all=body(),b=body();
        TextView preview=ui.button(Deep.t("探索    Z"),ui.unit,()->{});all.addView(preview);
        ScrollView sc=new ScrollView(ui.game);sc.addView(b);all.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        Runnable sample=()->{
            int h=ui.unit*vals[6]/100;
            preview.setHeight(h);preview.setTextSize(TypedValue.COMPLEX_UNIT_PX,h*.31f*vals[8]/100);
            apply(preview,h,null,false);preview.setAlpha(vals[7]/100f);
        };
        sample.run();
        Button presets=new Button(ui.game);presets.setText(Deep.t("配色预设   /   自定义颜色"));b.addView(presets);
        colors(b,vals,4,sample);
        presets.setOnClickListener(v->new AlertDialog.Builder(ui.game).setTitle(Deep.t("选择配色")).setItems(
            new String[]{Deep.t("古铜"),Deep.t("松石"),Deep.t("暮紫"),Deep.t("高对比"),Deep.t("羊皮纸")},(d,i)->{
                System.arraycopy(themes[i],0,vals,0,4);
                for(int j=0;j<4;j++)swatch((Button)b.getChildAt(j+1),j,vals[j]);sample.run();
            }).show());
        for(int i=4;i<key.length;i++){
            int k=i;ui.deck.slider(b,Deep.t(title[i]),min[i],max[i],vals[i],n->{vals[k]=n;sample.run();});
        }
        ui.deck.slider(b,Deep.t("键盘不透明度"),25,100,ui.prefs.getInt("boardAlpha",95),n->b.setTag(n));
        AlertDialog dlg=new AlertDialog.Builder(ui.game).setTitle(Deep.t("外观 · ")+ui.deck.name(ui.deck.slot)).setView(all)
            .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("应用"),(d,n)->{
                android.content.SharedPreferences.Editor ed=ui.prefs.edit();
                for(int i=0;i<key.length;i++)ed.putInt(prefix()+key[i],vals[i]);
                if(b.getTag()!=null)ed.putInt("boardAlpha",(Integer)b.getTag());ed.apply();
            }).setNeutralButton(Deep.t("恢复默认"),(d,n)->{
                android.content.SharedPreferences.Editor ed=ui.prefs.edit();
                for(String k:key)ed.remove(prefix()+k);ed.remove("boardAlpha").apply();
            }).create();
        dlg.setOnDismissListener(d->{read();ui.render();});dlg.show();
        dlg.getWindow().setLayout(Math.min(ui.layer.getWidth()-32,ui.unit*15),Math.round(ui.layer.getHeight()*.94f));
    }
}
