package org.tome.mobilelab;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Passive overlay. It never receives touches or advances the game's confirmation timer. */
final class GroundRing extends Drawable {
    private final PointerStyle style;
    private int alpha=255;
    GroundRing(Controls ui){style=new PointerStyle(ui.prefs,true);}
    int duration(){return style.alpha==0?0:style.time;}
    void center(int unit,int x,int y){
        int r=style.diameter(unit)/2;
        setBounds(x-r,y-r,x+r,y+r);
    }
    @Override public void draw(Canvas c){
        Rect b=getBounds();
        style.draw(c,b.exactCenterX(),b.exactCenterY(),b.width(),false,alpha*style.alpha/100);
    }
    @Override public void setAlpha(int value){alpha=value;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter value){style.filter(value);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    static void settings(Controls ui){PointerSettings.open(ui,true);}
}
