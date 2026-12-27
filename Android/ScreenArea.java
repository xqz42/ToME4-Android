package org.tome.mobilelab;

/** Physical pixels shared by the SurfaceView and the touch layer. No Android dependencies. */
final class ScreenArea {
    static final int AUTO=0, FULL=-1;
    final int windowWidth,windowHeight,maxWidth,maxHeight,minWidth,minHeight;
    private final int originX,originY,gap;

    static final class Frame {
        final int left,top,width,height;
        Frame(int x,int y,int w,int h){left=x;top=y;width=w;height=h;}
        String size(){return width+" × "+height;}
    }

    // A square corner is inside a quarter-circle if both edges are inset by
    // r*(1-1/sqrt(2)). Add a touch margin. Older panels may not report a radius.
    ScreenArea(int w,int h,float density,boolean tablet,int radius,int left,int top,int right,int bottom){
        windowWidth=Math.max(2,w);
        windowHeight=Math.max(2,h);
        originX=inset(left,windowWidth);
        originY=inset(top,windowHeight);
        maxWidth=DisplayPlan.even(windowWidth-originX-inset(right,windowWidth));
        maxHeight=DisplayPlan.even(windowHeight-originY-inset(bottom,windowHeight));
        // Leave room for the minimum game UI, the keyboard and the floating controls.
        minWidth=Math.min(maxWidth,ceilEven(Math.max(800,Math.max(maxHeight,maxWidth*3/5))));
        minHeight=Math.min(maxHeight,ceilEven(Math.max(480,Math.max(maxWidth/4,maxHeight*3/5))));
        int side=Math.min(maxWidth,maxHeight);
        double fallback=side*(tablet?.018:.03);
        double detected=radius>0?radius*(1-Math.sqrt(.5))+density*3:0;
        gap=(int)Math.ceil(Math.min(side*.12,Math.max(fallback,detected)));
    }
    private static int inset(int px,int span){return Math.max(0,Math.min(px,(span-2)/3));}
    private static int ceilEven(int n){return (n+1)&~1;}
    int width(int requested){return DisplayPlan.even(Math.max(minWidth,Math.min(maxWidth,requested)));}
    int height(int requested){return DisplayPlan.even(Math.max(minHeight,Math.min(maxHeight,requested)));}
    Frame frame(int w,int h){
        if(w==FULL&&h==FULL){
            w=maxWidth;h=maxHeight;
        }else if(w<=0||h<=0){
            // Automatic mode uses the complete immersive window. Physical
            // cutouts are handled by the overlay for the individual controls
            // that intersect them; they must not shrink the game viewport.
            w=maxWidth;h=maxHeight;
        }
        w=width(w);h=height(h);
        return new Frame(originX+(maxWidth-w)/2,originY+(maxHeight-h)/2,w,h);
    }
}
