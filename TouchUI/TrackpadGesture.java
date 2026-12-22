package org.tome.mobilelab;

/** Relative pointer state, independent of the Android clock and of SDL.
 * Event times are monotonic milliseconds. Coordinates are physical pixels. */
final class TrackpadGesture {
    interface Sink {
        void moveBy(float dx, float dy);
        void button(int bit, boolean down);
        void scroll(int notches);
    }
    private enum Phase { IDLE, CONTACT, MOVE, DRAG, PAIR, LIFT, BLOCKED }
    private final Sink sink;
    private final float unit, slop, scrollStep;
    private final int doubleTime;
    private Phase phase=Phase.IDLE;
    private long start, last, lastTap=-1;
    private float downX, downY, prevX, prevY, tapX, tapY;
    private float x0,y0,x1,y1,wheel;
    private boolean second, canClick, right, scrolling;
    private float sensitivity=1, acceleration=1;

    TrackpadGesture(Sink sink, int unit, int doubleTime) {
        this.sink=sink; this.unit=Math.max(1,unit); this.doubleTime=doubleTime;
        slop=Math.max(2f,unit*.055f);
        scrollStep=Math.max(12f,unit*.42f);
    }
    void tune(int speed, int accel) {
        sensitivity=speed/100f;
        acceleration=accel/100f;
    }
    private void click(int bit) {
        sink.button(bit,true); sink.button(bit,false);
    }
    boolean pendingTap() { return lastTap>=0; }
    void flushTap() {
        if(lastTap<0)return;
        lastTap=-1;
        click(1);
    }
    void cancel() {
        if(phase==Phase.DRAG)sink.button(1,false);
        phase=Phase.IDLE;
        second=canClick=right=scrolling=false; lastTap=-1; wheel=0;
    }
    void down(float x,float y,long time,boolean externalButton) {
        if(phase!=Phase.IDLE)cancel();
        phase=Phase.CONTACT;
        downX=prevX=x; downY=prevY=y;
        start=last=time;
        canClick=!externalButton;
        second=canClick&&lastTap>=0&&time>=lastTap&&time-lastTap<=doubleTime
            &&Math.hypot(x-tapX,y-tapY)<=unit*.72f;
        if(!second && !externalButton)flushTap();
        lastTap=-1;
    }
    boolean pendingDrag() { return phase==Phase.CONTACT && second; }
    void hold() {
        if(!pendingDrag())return;
        sink.button(1,true);
        phase=Phase.DRAG;
    }
    void one(float x,float y,long t) {
        if(phase==Phase.LIFT){
            if(Math.hypot(x-prevX,y-prevY)>slop*2)right=false;
            return;
        }
        if(phase==Phase.CONTACT){
            // Deliberately slow fine motion can begin below the normal tap slop.
            if(Math.hypot(x-downX,y-downY) <= (t-start>160?.35f:slop))return;
            if(second)hold(); else phase=Phase.MOVE;
        }
        if(phase!=Phase.MOVE && phase!=Phase.DRAG)return;
        float dx=x-prevX, dy=y-prevY;
        if(dx==0 && dy==0)return;
        float speed=(float)Math.hypot(dx,dy)*1000f/(unit*Math.max(8L,t-last));
        float ramp=Math.min(1f,Math.max(0f,(speed-1.5f)/12f));
        ramp=ramp*ramp*(3-2*ramp);
        float gain=sensitivity*(1+acceleration*(2*ramp-.40f));
        sink.moveBy(dx*gain,dy*gain);
        prevX=x;prevY=y;last=t;
    }
    void block() {
        cancel();
        phase=Phase.BLOCKED;
    }
    void pair(float a,float b,float c,float d,long time) {
        if((phase!=Phase.CONTACT && phase!=Phase.MOVE)||!canClick){block();return;}
        right=phase==Phase.CONTACT && time-start<=240;
        phase=Phase.PAIR; second=false;
        x0=a; y0=b; x1=c; y1=d;
        prevY=(b+d)*.5f; wheel=0; scrolling=false;
    }
    void two(float a,float b,float c,float d) {
        if(phase!=Phase.PAIR)return;
        float dx=(a-x0+c-x1)*.5f, dy=(b-y0+d-y1)*.5f;
        if(Math.hypot(a-x0,b-y0)>slop*2 || Math.hypot(c-x1,d-y1)>slop*2)right=false;
        if(!scrolling) {
            if(Math.abs(dy)<slop*2 || Math.abs(dy)<Math.abs(dx) || (b-y0)*(d-y1)<0)return;
            scrolling=true;
            right=false;
        }
        float mid=(b+d)*.5f;
        wheel+=mid-prevY;prevY=mid;
        int ticks=(int)(wheel/scrollStep);
        if(ticks!=0) {
            // T-Engine reads the sign of each SDL wheel event, not its magnitude.
            sink.scroll(Math.max(-12,Math.min(12,ticks))); wheel-=ticks*scrollStep;
        }
    }
    void lift(float remainingX,float remainingY) {
        if(phase!=Phase.PAIR)return;
        phase=Phase.LIFT;
        prevX=remainingX;prevY=remainingY;
    }
    void up(float x,float y,long t) {
        if(phase!=Phase.CONTACT || Math.hypot(x-downX,y-downY)>slop)one(x,y,t);
        if(phase==Phase.CONTACT && canClick && t-start<=250){
            // A double-tap-and-hold must become one down/move/up sequence.
            // Clicking immediately would activate the item before dragging.
            if(second){click(1);click(1);}
            else{lastTap=t;tapX=x;tapY=y;}
        }else if(phase==Phase.LIFT && right && t-start<=330)click(2);
        else if(phase==Phase.DRAG)sink.button(1,false);
        phase=Phase.IDLE;second=canClick=right=scrolling=false;wheel=0;
    }
}
