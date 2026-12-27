package org.tome.mobilelab;

import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;

/** Independent key geometry. A key's bounding box never changes the layout
 * weights of adjacent keyboard keys. Strip handles store their own copy. */
final class KeyStyle {
    int width=100,height=100,alpha=100,dx,dy;
    final int[] colors={-1,-1,-1};
    String label=null;
    KeyStyle(){}
    KeyStyle(JSONArray a)throws Exception{
        Vault.require(a.length()==9,Deep.t("按键外观字段不完整"));
        width=number(a,0,35,300);height=number(a,1,35,200);alpha=number(a,2,10,100);
        dx=number(a,3,-100,100);dy=number(a,4,-100,100);
        for(int i=0;i<3;i++)colors[i]=number(a,i+5,-1,0xffffff);
        if(!a.isNull(8)){
            Vault.require(a.get(8) instanceof String,Deep.t("按键文字格式无效"));
            label=a.getString(8);
            Vault.require(label.isEmpty()||TouchOptions.validText(label),Deep.t("按键文字无效"));
        }
    }
    private static int number(JSONArray a,int i,int min,int max)throws Exception{
        Object v=a.get(i);Vault.require(v instanceof Number,Deep.t("按键参数类型无效"));
        double n=((Number)v).doubleValue();
        Vault.require(n==Math.rint(n)&&n>=min&&n<=max,Deep.t("按键参数超出范围"));
        return (int)n;
    }
    static KeyStyle keyboard(Controls ui,String id){
        String value=ui.prefs.getString("keyStyle-"+id,null);
        if(value!=null)try{return new KeyStyle(new JSONArray(value));}
        catch(Exception e){android.util.Log.w("ToME","Invalid keyboard style "+id,e);}
        KeyStyle base=new KeyStyle();base.alpha=ui.prefs.getInt("boardAlpha",95);return base;
    }
    KeyStyle copy(){
        KeyStyle s=new KeyStyle();
        s.width=width;s.height=height;s.alpha=alpha;s.dx=dx;s.dy=dy;s.label=label;
        System.arraycopy(colors,0,s.colors,0,colors.length);return s;
    }
    JSONArray pack(){
        return new JSONArray().put(width).put(height).put(alpha).put(dx).put(dy)
                .put(colors[0]).put(colors[1]).put(colors[2]).put(label==null?org.json.JSONObject.NULL:label);
    }
    void controls(Controls ui,LinearLayout body,boolean keyboard){
        ui.deck.slider(body,Deep.t("宽度"),35,300,width,v->width=v);
        ui.deck.slider(body,Deep.t("高度"),35,200,height,v->height=v);
        ui.deck.slider(body,Deep.t("不透明度"),10,100,alpha,v->alpha=v);
        if(keyboard){
            ui.deck.slider(body,Deep.t("水平偏移"),-100,100,dx,v->dx=v);
            ui.deck.slider(body,Deep.t("垂直偏移"),-100,100,dy,v->dy=v);
        }
        ui.style.colors(body,colors,3,()->{});
    }
    void paint(Controls ui,TextView view,int h,boolean lit){
        ui.style.apply(view,h,colors,lit);view.setAlpha(alpha/100f);
    }
}
