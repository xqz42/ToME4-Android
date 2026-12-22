package org.tome.mobilelab;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;

/** Vectors in an 80-unit square. Origin is always the exact tap / mouse hotspot.
 * Shape numbers are part of the panel backup format; append, never reorder. */
final class PointerStyle {
    static final String[] CURSORS={"箭头","十字","手形","笔尖","圆点","剑尖"};
    static final String[] MARKS={"分段环","圆环","四角框","菱形","图钉","双环"};
    static final int ICE=0x61e6ff,GOLD=0xffdf54;
    final boolean mark;
    int shape,size,color,alpha=100,stroke=100,time=1200;
    boolean ticks=true;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private int ink,edge,opacity;
    private float weight;

    PointerStyle(boolean ground){
        mark=ground;color=mark?GOLD:ICE;size=mark?100:125;
        p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
    }
    PointerStyle(PanelPrefs prefs,boolean ground){
        this(ground);
        String prefix=mark?"groundRing":"cursor";
        int legacy=mark?(prefs.contains("groundRingTicks")?1:0):
            (prefs.contains("arrow")&&!prefs.getBoolean("arrow",true)?1:0);
        shape=prefs.getInt(prefix+"Shape",legacy);
        size=prefs.getInt(prefix+"Size",size);
        color=prefs.getInt(prefix+"Color",color);
        alpha=prefs.getInt(prefix+"Alpha",alpha);
        stroke=prefs.getInt(prefix+"Stroke",stroke);
        if(mark){
            time=prefs.getInt("groundRingTime",time);
            ticks=prefs.getInt("groundRingTicks",1)==1;
        }
    }
    void save(SharedPreferences.Editor e){
        String prefix=mark?"groundRing":"cursor";
        e.putInt(prefix+"Shape",shape).putInt(prefix+"Size",size).putInt(prefix+"Color",color)
            .putInt(prefix+"Alpha",alpha).putInt(prefix+"Stroke",stroke);
        if(mark)e.putInt("groundRingTime",time).putInt("groundRingTicks",ticks?1:0);
        else e.putBoolean("arrow",shape==0);
    }
    void filter(ColorFilter filter){p.setColorFilter(filter);}
    int diameter(int unit){
        return mark?2*Math.max(12,Math.round(unit*.62f*size/100f)):Math.max(2,unit*size/100);
    }
    private void pen(int rgb,float width){
        p.setColor(rgb);p.setAlpha(opacity);
        p.setStyle(width==0?Paint.Style.FILL:Paint.Style.STROKE);
        p.setStrokeWidth(width);
    }
    void draw(Canvas c,float x,float y,float diameter,boolean pressed,int drawableAlpha){
        draw(c,x,y,diameter,pressed,drawableAlpha,shape);
    }
    void draw(Canvas c,float x,float y,float diameter,boolean pressed,int drawableAlpha,int icon){
        if(drawableAlpha==0||diameter<=0)return;
        int saved=c.save();
        c.translate(x,y);c.scale(diameter/80f,diameter/80f);
        opacity=drawableAlpha;
        ink=pressed?(Color.red(color)>175&&Color.green(color)>148?0x5cedff:0xffdf54):color;
        edge=(Color.red(ink)*3+Color.green(ink)*6+Color.blue(ink)<900)?0xf7fcff:0x09141b;
        weight=stroke/100f;
        path.rewind();
        if(mark)destination(c,icon);
        else pointer(c,icon);
        c.restoreToCount(saved);
    }
    private void filled(Canvas c){
        path.close();pen(edge,4.4f*weight);c.drawPath(path,p);
        pen(ink,0);c.drawPath(path,p);
    }
    private void dot(Canvas c,float radius){
        pen(edge,0);c.drawCircle(0,0,radius+2*weight,p);
        pen(ink,0);c.drawCircle(0,0,radius,p);
    }
    private void pointer(Canvas c,int icon){
        path.moveTo(0,0);
        switch(icon){
            case 1: // Classic crosshair
                for(int j=0;j<2;j++){
                    pen(j==0?edge:ink,(j==0?7:3)*weight);
                    c.drawCircle(0,0,14,p);
                    c.drawLine(-26,0,26,0,p);c.drawLine(0,-26,0,26,p);
                }
                break;
            case 2: // Finger
                path.quadTo(4,0,4,5);path.lineTo(4,13);
                path.quadTo(9,10,11,15);path.quadTo(16,13,18,18);
                path.quadTo(24,16,24,23);path.lineTo(21,35);path.lineTo(1,35);
                path.lineTo(-12,21);path.quadTo(-14,14,-8,17);path.lineTo(-4,21);
                path.lineTo(-4,5);path.quadTo(-4,0,0,0);filled(c);
                pen(edge,1.8f);c.drawLine(4,14,4,21,p);c.drawLine(11,15,11,22,p);c.drawLine(18,18,18,23,p);
                break;
            case 3: // Pen
                path.lineTo(6,17);path.lineTo(33,35);path.lineTo(35,33);path.lineTo(17,6);filled(c);
                pen(edge,2.1f);c.drawLine(7,17,17,7,p);c.drawLine(3,3,10,10,p);
                break;
            case 4:dot(c,6*weight);break;
            case 5: // Sword
                path.lineTo(12,5);path.lineTo(25,19);path.lineTo(31,14);path.lineTo(33,18);
                path.lineTo(27,25);path.lineTo(35,32);path.lineTo(32,35);path.lineTo(24,27);
                path.lineTo(18,33);path.lineTo(14,31);path.lineTo(19,25);path.lineTo(5,12);
                filled(c);pen(edge,1.8f);c.drawLine(8,8,21,21,p);c.drawLine(19,25,25,19,p);
                break;
            default:
                path.lineTo(7,34);path.lineTo(14,24);path.lineTo(22,36);path.lineTo(28,32);
                path.lineTo(20,20);path.lineTo(33,19);filled(c);
        }
    }
    private void destination(Canvas c,int icon){
        if(icon==4){
            path.moveTo(0,-3);path.cubicTo(-8,-12,-15,-18,-15,-23);
            path.cubicTo(-15,-40,15,-40,15,-23);path.cubicTo(15,-18,8,-12,0,-3);
            filled(c);pen(edge,0);c.drawCircle(0,-23,5,p);
        }
        for(int j=0;j<2;j++){
            pen(j==0?edge:ink,(j==0?7.8f:3.8f)*weight);
            switch(icon){
                case 1:c.drawCircle(0,0,27,p);break;
                case 2:
                    for(int k=0;k<4;k++){
                        c.drawLine(13,25,25,25,p);c.drawLine(25,25,25,13,p);c.rotate(90);
                    }
                    break;
                case 3:
                    path.rewind();path.moveTo(0,-29);path.lineTo(29,0);path.lineTo(0,29);
                    path.lineTo(-29,0);path.close();c.drawPath(path,p);break;
                case 4:c.drawOval(-19,-5,19,7,p);break;
                case 5:c.drawCircle(0,0,29,p);c.drawCircle(0,0,16,p);break;
                default:for(int k=0;k<4;k++)c.drawArc(-27,-27,27,27,12+90*k,66,false,p);
            }
            if(ticks){
                for(int k=0;k<4;k++){
                    if(icon!=4||k!=2)c.drawLine(0,icon==4?13:22,0,icon==4?22:33,p);
                    c.rotate(90);
                }
            }
        }
        dot(c,3);
    }
}
