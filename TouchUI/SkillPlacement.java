package org.tome.mobilelab;

import java.util.ArrayList;
import java.util.List;

/** Deterministic safe placement for game skill slots. Coordinates are pixels. */
final class SkillPlacement {
    static final class Rect {
        final int x,y,w,h;
        Rect(int x,int y,int w,int h){this.x=x;this.y=y;this.w=w;this.h=h;}
        boolean overlaps(Rect b){return x<b.x+b.w&&b.x<x+w&&y<b.y+b.h&&b.y<y+h;}
    }
    static final class Slot { final int digit;final Rect rect;Slot(int d,Rect r){digit=d;rect=r;} }
    static final class Result { final List<Slot> slots;final int size;Result(List<Slot>s,int z){slots=s;size=z;} }
    private SkillPlacement(){}
    static Result place(int width,int height,int target,int unit,List<Rect> blocked){
        Result empty=new Result(new ArrayList<Slot>(),0);
        if(target<1||target>84||unit<=0)return empty;
        // Same integer rounding as Deck.draw(). Leave the corners to the HUD.
        for(int percent=100;percent>=60;percent-=2){
            int size=Math.max(1,unit*percent/100),step=size+Math.max(2,size/20);
            int columns=Math.min(12,(width-width/4)/step);
            if(columns==0)continue;
            ArrayList<Slot> out=new ArrayList<>();
            for(int y=unit*5/4;y+size<=height&&out.size()<target;y+=step){
                int n=Math.min(target-out.size(),columns);
                int start=(width-(n-1)*step-size)/2;
                ArrayList<Rect> row=new ArrayList<>();
                for(int i=0;i<n;i++){
                    Rect r=new Rect(start+i*step,y,size,size);
                    boolean free=true;
                    for(Rect b:blocked)if(r.overlaps(b)){free=false;break;}
                    if(free)row.add(r);
                }
                for(Rect r:row)out.add(new Slot(out.size()+1,r));
            }
            if(out.size()==target)return new Result(out,percent);
        }
        return empty;
    }
}
