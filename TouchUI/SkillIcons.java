package org.tome.mobilelab;

import android.graphics.*;
import android.view.View;
import android.widget.TextView;
import java.util.Arrays;

/** Runtime view of the game's seven banks of twelve shortcuts. Only pressed keys
 * go back through the ordinary keyboard route. No character data in prefs. */
final class SkillIcons {
    private final Controls ui;
    private final Bitmap[] images=new Bitmap[85];
    private final int[] states=new int[85];
    static final int[] MODS={0,Board.CTRL,Board.SHIFT,Board.ALT,Board.SHIFT|Board.ALT,
        Board.CTRL|Board.ALT,Board.SHIFT|Board.CTRL|Board.ALT};
    private final int[] requested=new int[3];
    private static final int EMPTY=-3, DISABLED=-2, SUSTAIN=-1;
    private boolean enabled=true,active;

    SkillIcons(Controls ui){this.ui=ui;}
    void sync(){
        enabled=ui.prefs.getBoolean("skillImages",true);
        Arrays.fill(requested,0);
    }
    int register(Deck.Item b){
        if(!enabled||b.group!=2||b.text||b.alpha<=0)return 0;
        for(int i=0;i<MODS.length;i++)if(b.mods==MODS[i]){
            for(int j=0;j<12;j++)if(b.code==Board.symbols[j]){
                int index=i*12+j;
                requested[index/28]|=1<<(index%28);
                return index+1;
            }
        }
        return 0;
    }
    void publish(){
        int mask=ui.prefs.getInt("gameHudHidden",1);
        // Keep an accessible bar if the panel, its skills or mirroring is hidden.
        if(!ui.prefs.getBoolean("hidden",false)&&(requested[0]|requested[1]|requested[2])==0)mask&=~1;
        Game.skillLayout(mask,requested[0],requested[1],requested[2]);
    }
    interface Pick {void accept(int code,int mods);}
    void pick(Pick action){
        String[] pages=new String[MODS.length];
        for(int i=0;i<MODS.length;i++)
            pages[i]=Deep.t("第 ")+(i+1)+Deep.t(" 组    ")+Board.binding(30,MODS[i])+Deep.t("  至  ")+Board.binding(46,MODS[i]);
        new android.app.AlertDialog.Builder(ui.game).setTitle(Deep.t("选择游戏技能键组"))
            .setItems(pages,(d,index)->{
                String[] keys=new String[12];
                for(int j=0;j<keys.length;j++)
                    keys[j]=Board.binding(Board.symbols[j],MODS[index])+Deep.t("     ·     默认技能位 ")+(index*12+j+1);
                new android.app.AlertDialog.Builder(ui.game).setTitle(Deep.t("选择按键 · 以游戏实际绑定为准"))
                    .setItems(keys,(v,j)->action.accept(Board.symbols[j],MODS[index]))
                    .setNegativeButton(Deep.t("返回"),(v,n)->pick(action)).show();
            }).setNegativeButton(Deep.t("取消"),null).show();
    }
    boolean empty(int digit){return enabled&&active&&states[digit]==EMPTY;}

    static Bitmap decode(byte[] png){
        if(png.length==0)return null;
        BitmapFactory.Options opt=new BitmapFactory.Options();
        opt.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(png,0,png.length,opt);
        if(opt.outWidth<1||opt.outHeight<1||opt.outWidth>512||opt.outHeight>512)return null;
        opt.inJustDecodeBounds=false;
        opt.inSampleSize=1;
        while(Math.max(opt.outWidth,opt.outHeight)>128*opt.inSampleSize)
            opt.inSampleSize*=2;
        return BitmapFactory.decodeByteArray(png,0,png.length,opt);
    }

    void update(int digit,int state,byte[] png){
        if(digit==0){
            // 0 resets on VM changes, 1/2 suspend/resume the cached icons.
            active=state==2;
            if(state==0){Arrays.fill(images,null);Arrays.fill(states,0);}
        }else{
            if(png!=null)images[digit]=decode(png);
            states[digit]=state;
        }
        refresh(ui.layer,digit);
    }
    private void refresh(android.view.ViewGroup parent,int digit){
        for(int i=0;i<parent.getChildCount();i++){
            View v=parent.getChildAt(i);
            if(v instanceof android.view.ViewGroup)refresh((android.view.ViewGroup)v,digit);
            if(v instanceof Key&&(digit==0||((Key)v).digit==digit))v.invalidate();
        }
    }

    final class Key extends TextView {
        final int digit;
        private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF box=new RectF();
        Key(int digit){super(ui.game);this.digit=digit;}

        private void badge(Canvas c,String label,float size,boolean center){
            if(label.isEmpty())return;
            ink.setTextSize(size);
            float w=getWidth(),h=getHeight(),measure=ink.measureText(label);
            if(measure>w*.86f)ink.setTextSize(size*w*.86f/measure);
            float tw=ink.measureText(label),th=ink.descent()-ink.ascent(),p=size*.14f;
            float x=center?w/2:w-tw/2-2*p,y=center?h/2:h-th/2-2*p;
            ink.setColor(0xd8000000);
            c.drawRoundRect(x-tw/2-p,y-th/2,x+tw/2+p,y+th/2,p,p,ink);
            ink.setColor(center?Color.WHITE:getCurrentTextColor());
            ink.setTextAlign(Paint.Align.CENTER);
            c.drawText(label,x,y-(ink.ascent()+ink.descent())*.5f,ink);
        }
        @Override protected void onDraw(Canvas canvas){
            Bitmap icon=images[digit];
            int state=states[digit];
            if(!enabled||!active||icon==null){
                if(empty(digit)){
                    int mark=canvas.saveLayerAlpha(0,0,getWidth(),getHeight(),105);
                    super.onDraw(canvas);canvas.restoreToCount(mark);
                }else super.onDraw(canvas);
                return;
            }
            float s=Math.min(getWidth(),getHeight());
            float x=getWidth()*.5f,y=getHeight()*.5f,r=s*.43f;
            box.set(x-r,y-r,x+r,y+r);
            ink.setColor(Color.WHITE);
            canvas.drawBitmap(icon,null,box,ink);
            if(state!=0){
                ink.setColor(state==SUSTAIN?0x55ffe04f:state==DISABLED?0x99000000:0x88a40000);
                canvas.drawRect(box,ink);
            }
            badge(canvas,getText().toString(),Math.min(getTextSize(),s*.28f),false);
            if(state>0)badge(canvas,Integer.toString(state),s*.40f,true);
        }
    }
}
