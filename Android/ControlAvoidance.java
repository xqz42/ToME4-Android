package org.tome.mobilelab;

/** Small deterministic placement helper for controls that intersect a cutout. */
final class ControlAvoidance {
    private ControlAvoidance(){}
    static final class Offset {
        final int x,y;
        Offset(int x,int y){this.x=x;this.y=y;}
    }
    static Offset move(int left,int top,int right,int bottom,
                       int cutLeft,int cutTop,int cutRight,int cutBottom,
                       int safeLeft,int safeTop,int safeRight,int safeBottom){
        if(right<=cutLeft||left>=cutRight||bottom<=cutTop||top>=cutBottom)return new Offset(0,0);
        int minX=safeLeft-left,maxX=safeRight-right,minY=safeTop-top,maxY=safeBottom-bottom;
        if(minX>maxX||minY>maxY)return new Offset(0,0);
        int[] xs={clamp(cutLeft-left-1,minX,maxX),clamp(cutRight-left+1,minX,maxX)};
        int[] ys={clamp(cutTop-top-1,minY,maxY),clamp(cutBottom-top+1,minY,maxY)};
        int bestX=0,bestY=0,best=Integer.MAX_VALUE;
        for(int x:xs)for(int y:ys){
            int l=left+x,t=top+y,r=right+x,b=bottom+y;
            if(r>cutLeft&&l<cutRight&&b>cutTop&&t<cutBottom)continue;
            int cost=Math.abs(x)+Math.abs(y);
            if(cost<best){best=cost;bestX=x;bestY=y;}
        }
        return best==Integer.MAX_VALUE?new Offset(0,0):new Offset(bestX,bestY);
    }
    private static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
}
