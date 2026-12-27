package org.tome.mobilelab;

import android.view.*;
import android.widget.*;
import android.graphics.Typeface;
import android.util.TypedValue;
import java.nio.charset.StandardCharsets;

/** US keyboard, using SDL scancodes for commands and UTF-8 for text. */
final class Board {
    static final int SHIFT=1,CTRL=64,ALT=256,META=1024;
    static final String[] names=new String[232];
    static final String low="1234567890-=[]\\;`',./";
    static final String high="!@#$%^&*()_+{}|:~\"<>?";
    static final int[] symbols={30,31,32,33,34,35,36,37,38,39,45,46,47,48,49,51,53,52,54,55,56};
    static void names(int start,String words){for(String word:words.split(" ")) names[start++]=word;}
    static {
        for(int i=0;i<26;i++)names[4+i]=""+(char)('A'+i);
        for(int i=0;i<symbols.length;i++) names[symbols[i]]=""+low.charAt(i);
        names(40,"Enter Esc Back Tab Space"); names(57,"Caps");
        names(58,"F1 F2 F3 F4 F5 F6 F7 F8 F9 F10 F11 F12 PrtSc Scroll Pause Ins Home PgUp Del End PgDn → ← ↓ ↑ Num / * − + Enter 1 2 3 4 5 6 7 8 9 0 .");
        names(101,"Menu"); names(224,"Ctrl Shift Alt Meta");
    }
    static String binding(int code,int mods){
        return ((mods&CTRL)!=0?"Ctrl+":"")+((mods&ALT)!=0?"Alt+":"")+((mods&SHIFT)!=0?"Shift+":"")
            +((mods&META)!=0?"Meta+":"")+(code>=84&&code<=99?"KP ":"")+names[code];
    }
    static String character(int code,boolean shift,boolean caps){
        if(code>=4&&code<=29)return ""+(char)(((shift^caps)?'A':'a')+code-4);
        if(code==44)return " ";
        if(code>=89&&code<=97)return ""+(code-88);
        if(code==98)return "0";
        if(code==99)return ".";
        if(code>=84&&code<=87)return ""+"/*-+".charAt(code-84);
        for(int i=0;i<symbols.length;i++)if(symbols[i]==code)return ""+(shift?high:low).charAt(i);
        return "";
    }
    static void send(int code,int mods,boolean text){
        String c=character(code,(mods&SHIFT)!=0,false);
        if((text||c.equals("<")||c.equals(">"))&&c.length()>0&&(mods&~SHIFT)==0) Game.typeText(c.getBytes(StandardCharsets.UTF_8));
        else Game.shortcut(code,mods);
    }
    interface Pick {void accept(int code,int mods,boolean text);}
    final Controls ui;
    final Pick pick;
    final FrameLayout panel;
    final java.util.ArrayList<Line> lines=new java.util.ArrayList<>();
    static final class Line {
        float weight;
        final java.util.ArrayList<Cell> cells=new java.util.ArrayList<>();
    }
    static final class Cell {
        final TextView view;
        final float weight;
        final KeyStyle skin;
        Cell(TextView view,float weight,KeyStyle skin){this.view=view;this.weight=weight;this.skin=skin;}
    }
    final int height;
    int mods;
    boolean extra,caps,text,top;
    Board(Controls ui,Pick pick){
        this.ui=ui;this.pick=pick;
        text=pick==null&&ui.game.profileMode!=0&&Game.profileInput()!=0;
        // The keyboard owns the overlay while open. Do not pass taps through to hidden controls.
        ui.cancelInput();ui.layer.removeAllViews();
        panel=new FrameLayout(ui.game);
        panel.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol||b-t!=ob-ot)layoutKeys(r-l,b-t);
        });
        height=Math.min(ui.unit*ui.style.vals[9]/100,ui.layer.getHeight()/8);
        panel.setBackground(ui.shape(0xff000000|ui.style.vals[0],0xff000000|ui.style.vals[1],10));
        panel.setPadding(6,5,6,5);
        panel.setClickable(true);
        top=ui.prefs.getBoolean("top",false);
        panel.getBackground().setAlpha(ui.prefs.getInt("boardAlpha",95)*255/100);
        draw();
    }
    void close(){ui.layer.removeView(panel);ui.board=null;ui.render();}
    void place(){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,height*lines.size()+10,(top?Gravity.TOP:Gravity.BOTTOM)|Gravity.CENTER_HORIZONTAL);
        p.setMargins(8,8,8,8);
        if(panel.getParent()==null) ui.layer.addView(panel,p); else panel.setLayoutParams(p);
    }
    Line row(){Line r=new Line();lines.add(r);return r;}
    void layoutKeys(int width,int total){
        int avail=width-12;
        if(avail<=0||total<=10)return;
        for(int j=0;j<lines.size();j++){
            Line r=lines.get(j);float units=0;
            for(Cell cell:r.cells){
                int start=Math.round(avail*units/r.weight);units+=cell.weight;
                int base=Math.max(1,Math.round(avail*units/r.weight)-start);
                KeyStyle skin=cell.skin;
                int w=Math.min(avail,Math.max(1,(base-6)*skin.width/100));
                int h=Math.min(total-10,Math.max(1,(height-6)*skin.height/100));
                int x=start+(base-w)/2+skin.dx*avail/100;
                int y=j*height+(height-h)/2+skin.dy*(total-10)/100;
                FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,h,Gravity.LEFT|Gravity.TOP);
                p.leftMargin=Math.max(0,Math.min(avail-w,x));p.topMargin=Math.max(0,Math.min(total-10-h,y));
                cell.view.setLayoutParams(p);
                TouchOptions.fit(cell.view,w,h,.38f);
            }
        }
    }
    void cap(Line r,String id,String name,float weight,boolean lit,Runnable action){
        KeyStyle skin=KeyStyle.keyboard(ui,id);
        boolean edit=ui.deck.editing&&pick==null;
        Runnable customize=()->ui.options.keyboardText(id,name,this::draw);
        boolean navigation=id.startsWith("kb")||id.equals("key225")||id.equals("fnKey225")||id.equals("key57");
        TextView v=ui.button(ui.options.text(id,name),height,edit&&!navigation?customize:action);
        v.setContentDescription(Deep.t("键盘 · ")+name);
        if(edit){
            v.setOnLongClickListener(key->{customize.run();return true;});
            dragKey(v,id,skin);
        }else ui.fixedTap(v);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        skin.paint(ui,v,height,lit);
        r.weight+=weight;r.cells.add(new Cell(v,weight,skin));panel.addView(v,1,1);
    }
    // Keep a keyboard key in its own panel. The live and edit layouts both use
    // layoutKeys(), so committing a drag uses exactly the same rounding as reload.
    private void dragKey(TextView key,String id,KeyStyle skin){
        key.setOnTouchListener(new View.OnTouchListener(){
            final int slop=ViewConfiguration.get(ui.game).getScaledTouchSlop();
            float x,y;
            int initialX,initialY;
            boolean moving;
            public boolean onTouch(View v,MotionEvent e){
                switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    moving=false;x=e.getRawX();y=e.getRawY();initialX=skin.dx;initialY=skin.dy;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if(!moving&&Math.hypot(e.getRawX()-x,e.getRawY()-y)<=slop)return false;
                    moving=true;v.cancelLongPress();v.setPressed(false);
                    int w=panel.getWidth(),h=panel.getHeight();
                    skin.dx=Math.max(-100,Math.min(100,initialX+Math.round(100*(e.getRawX()-x)/Math.max(1,w-12))));
                    skin.dy=Math.max(-100,Math.min(100,initialY+Math.round(100*(e.getRawY()-y)/Math.max(1,h-10))));
                    layoutKeys(w,h);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_UP:
                    if(!moving)return false;
                    if(e.getActionMasked()==MotionEvent.ACTION_UP){
                        ui.prefs.edit().putString("keyStyle-"+id,skin.pack().toString()).apply();
                    }else{
                        skin.dx=initialX;skin.dy=initialY;layoutKeys(panel.getWidth(),panel.getHeight());
                    }
                    moving=false;
                    return true;
                default:return moving;
                }
            }
        });
    }
    void key(Line row,int n){
        int bit=n==224?CTRL:n==225?SHIFT:n==226?ALT:n==227?META:0;
        boolean active=bit!=0?(mods&bit)!=0:n==57&&caps;
        String val=character(n,(mods&SHIFT)!=0,caps);
        String label=val.isEmpty()||n==44||n==86?names[n]:val;
        boolean shifted=!val.isEmpty()&&!val.equals(character(n,false,false));
        cap(row,(extra?"fnKey":"key")+n+(shifted?"Shift":""),label,n==44?4:n==40||n==42||n==225?1.65f:1,active,()->{
            if(bit!=0){mods^=bit;draw();return;}
            if(n==57){caps=!caps;draw();return;}
            int m=mods^((caps&&n>=4&&n<=29)?SHIFT:0);
            if(pick!=null){close();pick.accept(n,m,text);return;}
            send(n,m,text);
            if(mods!=0){mods=0;draw();}
        });
    }
    void keys(int...codes){Line r=row();for(int n:codes)key(r,n);}
    void draw(){
        panel.removeAllViews();lines.clear();
        Line head=row();
        cap(head,pick==null?"kbCommand":"kbBindKey",pick==null?Deep.t("指令"):Deep.t("绑定按键"),1.6f,!text,()->{text=false;draw();});
        cap(head,pick==null?"kbType":"kbBindChar",pick==null?Deep.t("打字"):Deep.t("绑定字符"),1.6f,text,()->{text=true;draw();});
        cap(head,extra?"kbABC":"kbFn",extra?"ABC":"Fn / Num",1.7f,extra,()->{extra=!extra;draw();});
        cap(head,top?"kbBottom":"kbTop",top?Deep.t("移到底部"):Deep.t("移到顶部"),1.65f,false,()->{top=!top;ui.prefs.edit().putBoolean("top",top).apply();draw();});
        if(pick==null)cap(head,"kbSystemIme",new MenuLanguage(ui.game).text("系统输入法"),1.9f,false,()->{close();ui.input();});
        int opacity=ui.prefs.getInt("boardAlpha",95);
        cap(head,"kbOpacity",Deep.t("透 ")+opacity+"%",1.55f,false,()->{
            int a=opacity>85?70:opacity>60?45:95;
            panel.getBackground().setAlpha(a*255/100);ui.prefs.edit().putInt("boardAlpha",a).apply();draw();
        });
        cap(head,"kbClose",Deep.t("关闭"),1.3f,false,()->{close();if(pick!=null)pick.accept(-1,0,false);});
        if(extra){
            keys(41,58,59,60,61,62,63,64,65,66,67,68,69);
            keys(70,71,72,73,74,75,83,84,85,86);
            keys(43,101,42,76,77,78,95,96,97,87);
            keys(224,225,226,227,82,40,92,93,94,88);
            keys(44,80,81,79,89,90,91,98,99);
        }else{
            keys(41,53,30,31,32,33,34,35,36,37,38,39,45,46,42);
            keys(43,20,26,8,21,23,28,24,12,18,19,47,48,49);
            keys(57,4,22,7,9,10,11,13,14,15,51,52,40);
            keys(225,29,27,6,25,5,17,16,54,55,56,82,76);
            keys(224,226,227,44,80,81,79);
        }
        place();layoutKeys(panel.getWidth(),panel.getHeight());
    }
}
