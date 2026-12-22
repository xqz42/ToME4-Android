package org.tome.mobilelab;

/** One two-finger contact, in surface pixels. No Android or frame-rate dependency. */
final class MapGesture {
    static final int MIN_SPEED=15, SPEED=55, MAX_SPEED=100;
    static final int MIN_THRESHOLD=4, THRESHOLD=12, MAX_THRESHOLD=32;
    enum Intent { UNDECIDED, PAN, PINCH }
    private Intent intent=Intent.UNDECIDED;
    private float startX,startY,startSpan,previous,threshold,panSlop,minSpan;
    private double gain;

    Intent intent(){return intent;}

    void begin(float x,float y,float span,float density,int speed,int thresholdDp){
        intent=Intent.UNDECIDED;
        startX=x;startY=y;startSpan=previous=span;
        gain=Math.max(MIN_SPEED,Math.min(MAX_SPEED,speed))*.01;
        threshold=density*Math.max(MIN_THRESHOLD,Math.min(MAX_THRESHOLD,thresholdDp));
        panSlop=6*density;
        minSpan=4*density;
    }

    float scale(float x,float y,float span){
        if(intent==Intent.PAN)return 1;
        // Reject fingers crossing over or briefly coinciding. Never amplify
        // the first sample after that into an enormous zoom step.
        if(span<minSpan||previous<minSpan){
            previous=span;
            if(intent==Intent.UNDECIDED){startSpan=span;startX=x;startY=y;}
            return 1;
        }
        float from=previous;
        previous=span;
        if(intent==Intent.UNDECIDED){
            double travel=Math.hypot(x-startX,y-startY);
            float spread=Math.abs(span-startSpan);
            // Translation stays continuous from the first sample. A single
            // anchored finger moves the midpoint only half as far as the span.
            if(travel>=panSlop && spread<=1.5*travel){
                intent=Intent.PAN;
                return 1;
            }
            if(spread<threshold || spread<=1.5*travel)return 1;
            intent=Intent.PINCH;
            // Consume the dead band once, avoiding a jump at activation.
            from=startSpan+Math.copySign(threshold,span-startSpan);
        }
        // Multiplicative gain keeps the result independent of event batching.
        return (float)Math.pow((double)span/from,gain);
    }
}
