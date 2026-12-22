package org.tome.mobilelab;

import java.util.ArrayList;

/** All values are game-buffer pixels. A zoom of 100 means one UI pixel per pixel. */
final class DisplayPlan {
    static final int AUTO=0, NATIVE=-1;
    final int width,height,nativeWidth,nativeHeight,edge,limit,minimum,recommended;
    final int[] choices;
    final boolean tablet;
    final float density;

    DisplayPlan(int w,int h,float density,boolean tablet,int mode){
        this.nativeWidth=w=Math.max(2,w);
        this.nativeHeight=h=Math.max(2,h);
        // The game viewport starts at (0,0). Leave at most one unused pixel
        // on the right and bottom, never enlarge an odd screen to fit.
        w=even(w);
        h=even(h);
        this.density=density;
        this.tablet=tablet;
        int shortSide=Math.min(w,h);
        ArrayList<Integer> options=new ArrayList<>();
        options.add(shortSide);
        // Only offer smaller buffers. Preserve the window shape on wide phones
        // and on 4:3 tablets rather than stretching a fixed 16:9 image.
        for(int size:new int[]{1440,1080,900,810,720,640,600}){
            if(size>=shortSide||size==600&&shortSide>800)continue;
            if(size==810&&shortSide>980||size==640&&shortSide>740)continue;
            if(size<shortSide*.96f)options.add(size);
        }
        choices=new int[options.size()];
        for(int i=0;i<choices.length;i++)choices[i]=options.get(i);
        int goal=tablet?1440:1080;
        int target=shortSide;
        for(int option:choices){
            if(target<=goal*1.04f)break;
            target=option;
        }
        if(mode==NATIVE)target=shortSide;
        else if(mode>0){
            target=shortSide;
            for(int option:choices)if(option==mode)target=option;
        }
        edge=target;
        width=w==shortSide?target:scaled(w,target,shortSide);
        height=h==shortSide?target:scaled(h,target,shortSide);
        limit=Math.max(50,Math.min(400,Math.min(width*100/1024,height*100/720)/5*5));
        minimum=Math.min(85,limit);
        float ratio=(float)edge/shortSide;
        int ideal=Math.max(100,Math.round(density*(tablet?15:19))*5);
        int base=Math.min(ideal,Math.max(100,h*100/(tablet?810:768)/5*5));
        recommended=bound(Math.round(base*ratio/5)*5);
    }

    static int even(int n){return n&~1;}
    private static int scaled(int n,int target,int source){
        if(target==source)return n;
        return Math.max(2,Math.round(n*(float)target/source/2f)*2);
    }

    int bound(int zoom){return Math.max(minimum,Math.min(limit,zoom));}
    int value(int zoom){return zoom==AUTO?recommended:bound(zoom);}
    String resolution(){return width+" × "+height;}
    String viewport(int zoom){int z=value(zoom);return width*100/z+" × "+height*100/z;}
    static float coordinate(float n,int view,int buffer){
        if(view<=0||buffer<=0||buffer==view)return n;
        return Math.max(0,Math.min(buffer-1,n*buffer/view));
    }
}
