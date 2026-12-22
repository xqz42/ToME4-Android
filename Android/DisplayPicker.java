package org.tome.mobilelab;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

/** The launcher and in-game settings share the same display options. */
final class DisplayPicker extends Dialog {
    interface Listener {void accept(ScreenFit.Choice choice,boolean safe);}
    private static final int INK=0xffedf4ef, MUTED=0xffb4c6c8, GOLD=0xffffda93, TEAL=0xff77dfca;
    private static final int BG=0xff101e26, PANEL=0xff182b34, LINE=0xff37505b;
    private final Activity owner;
    private final ScreenFit fit;
    private final boolean startup;
    private final Listener listener;
    private final ArrayList<TextView> sizes=new ArrayList<>();
    private final float density;
    private final LinearLayout body,content,columns,actions,options,presets;
    private final ScrollView scroll;
    private final SeekBar scale;
    private final TextView value,range,example,restore,area;
    private final CheckBox ask,safe;
    private int mode,zoom,width,height;
    private boolean changed,busy;
    private final View.OnLayoutChangeListener layout=(v,l,t,r,b,ol,ot,or,ob)->{
        if(r-l!=or-ol||b-t!=ob-ot)resize();
    };

    DisplayPicker(Activity a,ScreenFit fit,boolean startup,Listener listener){
        super(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        this.owner=a;this.fit=fit;this.startup=startup;this.listener=listener;
        density=a.getResources().getDisplayMetrics().density;
        mode=fit.originalMode;zoom=fit.originalZoom;
        width=fit.areaWidth;height=fit.areaHeight;
        setOwnerActivity(a);
        setCanceledOnTouchOutside(!startup);
        if(startup)setOnCancelListener(d->a.finish());
        Window window=getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setDimAmount(startup?.91f:.65f);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        body=stack(false);
        body.setPadding(dp(18),dp(14),dp(18),dp(12));
        body.setBackground(tile(BG,LINE,16));
        LinearLayout top=stack(true);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(label("分辨率与显示",21,GOLD,true),weight());
        DisplayPlan device=fit.standard;
        String profile=device.tablet?"平板":"手机";
        top.addView(label(profile+"  ·  "+device.nativeWidth+" × "+device.nativeHeight,14,MUTED,false));
        body.addView(top);
        scroll=new ScrollView(a);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setPadding(0,0,dp(7),0);
        content=stack(false);
        scroll.addView(content);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView intro=label(startup?"先调屏幕边缘，再选清晰度和游戏文字大小。":"保存后完全退出游戏，重新打开生效。",14,MUTED,false);
        intro.setPadding(0,dp(3),0,dp(8));
        content.addView(intro);
        area=action("",false);
        area.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        area.setTextColor(TEAL);
        area.setOnClickListener(v->new AreaEditor().open());
        content.addView(area,-1,-2);
        columns=stack(true);
        content.addView(columns);
        LinearLayout left=stack(false),right=stack(false);
        columns.addView(left);columns.addView(right);
        TextView caption=label("游戏分辨率",16,INK,true);
        caption.setMinHeight(dp(32));caption.setGravity(Gravity.CENTER_VERTICAL);
        left.addView(caption);
        presets=stack(false);
        left.addView(presets);
        TextView tip=label("分辨率越高，画面越清晰。降低分辨率可减轻渲染负担。",13,MUTED,false);
        tip.setPadding(0,dp(3),0,dp(5));left.addView(tip);
        LinearLayout heading=stack(true);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(label("游戏 UI 大小",16,INK,true),weight());
        value=label("",18,TEAL,true);
        heading.addView(value);
        heading.setMinimumHeight(dp(32));
        right.addView(heading);
        scale=new SeekBar(a);
        scale.setContentDescription("游戏 UI 大小");
        scale.setProgressTintList(ColorStateList.valueOf(TEAL));
        scale.setThumbTintList(ColorStateList.valueOf(TEAL));
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean user){
                if(!user||busy)return;
                zoom=plan(mode).minimum+progress;
                changed=true;refresh();
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        right.addView(scale,-1,dp(44));
        restore=label("",14,GOLD,false);restore.setGravity(Gravity.CENTER_VERTICAL);
        restore.setMinHeight(dp(36));restore.setFocusable(true);
        restore.setOnClickListener(v->{zoom=DisplayPlan.AUTO;changed=true;refresh();});
        right.addView(restore);
        example=label("背包   技能   任务日志",16,INK,true);
        example.setGravity(Gravity.CENTER);example.setMinHeight(dp(58));
        example.setPadding(dp(4),dp(8),dp(4),dp(8));
        example.setBackground(tile(PANEL,LINE,9));right.addView(example);
        range=label("",13,MUTED,false);range.setPadding(0,dp(6),0,dp(4));right.addView(range);
        options=stack(true);
        ask=check("每次启动时询问",fit.prefs.getBoolean(ScreenFit.ASK,false));
        safe=check("安全渲染（重启生效）",a.getSharedPreferences("ui",0).getBoolean("safe",false));
        options.addView(ask);
        if(!startup)options.addView(safe);
        content.addView(options);
        actions=stack(true);
        actions.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        body.addView(actions);
        TextView reset=action("自动推荐",false);
        reset.setOnClickListener(v->{width=height=ScreenArea.AUTO;mode=zoom=DisplayPlan.AUTO;changed=true;rebuild();});
        actions.addView(reset);
        if(startup){
            TextView account=action("游戏联机 · "+ProfileLink.label(ProfileLink.mode(a)),false);
            account.setOnClickListener(v->ProfileLink.show(a,()->account.setText("游戏联机 · "+ProfileLink.label(ProfileLink.mode(a)))));
            actions.addView(account);
        }
        actions.addView(new View(a),new LinearLayout.LayoutParams(0,1,1));
        if(!startup){
            TextView cancel=action("取消",false);
            cancel.setOnClickListener(v->dismiss());
            actions.addView(cancel);
        }
        TextView ok=action(startup?"进入游戏":"保存设置",true);
        ok.setOnClickListener(v->{
            if(!isShowing())return;
            v.setEnabled(false);
            dismiss();
            listener.accept(new ScreenFit.Choice(mode,zoom,width,height,ask.isChecked(),changed),safe.isChecked());
        });
        LinearLayout.LayoutParams finalButton=new LinearLayout.LayoutParams(-2,-2);
        finalButton.leftMargin=dp(10);actions.addView(ok,finalButton);
        setContentView(body);
        rebuild();
    }
    private DisplayPlan plan(int quality){return fit.plan(quality,width,height);}
    private void rebuild(){
        ScreenArea.Frame frame=fit.area.frame(width,height);
        String name=width==ScreenArea.AUTO?"自动避让":width==ScreenArea.FULL?"铺满屏幕":"自定义";
        area.setText("显示范围    "+name+"   "+frame.size()+"     ·   调整宽高  ›");
        area.setContentDescription("调整显示宽高");
        presets.removeAllViews();sizes.clear();
        DisplayPlan device=plan(DisplayPlan.AUTO);
        for(int edge:device.choices){
            int option=edge==device.choices[0]?DisplayPlan.NATIVE:edge;
            DisplayPlan p=plan(option);
            String suffix=(option==DisplayPlan.NATIVE?"原生":"");
            if(edge==device.edge)suffix+=suffix.isEmpty()?"推荐":" · 推荐";
            else if(edge==device.choices[device.choices.length-1]&&option!=DisplayPlan.NATIVE)suffix="省电";
            TextView row=label(p.resolution()+(suffix.isEmpty()?"":"   "+suffix),15,INK,false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(13),dp(4),dp(8),dp(4));
            row.setMinHeight(dp(43));row.setFocusable(true);
            row.setOnClickListener(v->{
                mode=option;zoom=DisplayPlan.AUTO;changed=true;refresh();
            });
            row.setTag(edge);
            sizes.add(row);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.bottomMargin=dp(6);
            presets.addView(row,lp);
        }
        refresh();resize();
    }
    /** Draft only. The parent dialog commits all display choices together. */
    private final class AreaEditor {
        final ScreenArea bounds=fit.area;
        final Dialog dialog=new Dialog(owner,android.R.style.Theme_Material_Dialog_NoActionBar);
        final TextView result=label("",15,TEAL,true),accept=action("确定",true);
        final TextView auto=action("自动避让",false),full=action("铺满屏幕",false);
        final EditText[] values=new EditText[2];
        final SeekBar[] bars=new SeekBar[2];
        int selection=width;
        boolean updating;
        void open(){
            LinearLayout box=stack(false);
            box.setPadding(dp(18),dp(14),dp(18),dp(10));
            box.setBackground(tile(BG,LINE,16));
            box.addView(label("调整显示宽高",19,GOLD,true));
            LinearLayout inputs=stack(false);
            ScrollView scroll=new ScrollView(owner);
            scroll.addView(inputs);
            box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            TextView intro=label("游戏画面与触控按键一起居中。缩小宽高可以避开圆角，输入奇数会向下取偶。",14,MUTED,false);
            intro.setPadding(0,dp(6),0,dp(8));inputs.addView(intro);
            axis(inputs,0,"宽度",bounds.minWidth,bounds.maxWidth);
            axis(inputs,1,"高度",bounds.minHeight,bounds.maxHeight);
            result.setPadding(0,dp(4),0,dp(10));
            inputs.addView(result);
            LinearLayout choices=stack(true);
            choices.addView(auto,weight());choices.addView(full,weight());inputs.addView(choices);
            auto.setOnClickListener(v->select(ScreenArea.AUTO,ScreenArea.AUTO));
            full.setOnClickListener(v->select(ScreenArea.FULL,ScreenArea.FULL));
            LinearLayout row=stack(true);
            row.setPadding(0,dp(8),0,0);
            TextView cancel=action("取消",false);
            cancel.setOnClickListener(v->dialog.dismiss());
            row.addView(cancel);row.addView(new View(owner),new LinearLayout.LayoutParams(0,1,1));
            row.addView(accept);box.addView(row);
            select(width,height);
            accept.setOnClickListener(v->{
                int w=selection<=0?selection:bounds.width(read(0));
                int h=selection<=0?selection:bounds.height(read(1));
                if(w!=width||h!=height){
                    width=w;height=h;
                    mode=w>0?DisplayPlan.NATIVE:DisplayPlan.AUTO;
                    zoom=DisplayPlan.AUTO;changed=true;rebuild();
                }
                dialog.dismiss();
            });
            dialog.setOwnerActivity(owner);
            dialog.setContentView(box);
            Window win=dialog.getWindow();
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            dialog.show();
            View host=owner.getWindow().getDecorView();
            win.setLayout(Math.min(dp(542),host.getWidth()*94/100),Math.min(dp(356),host.getHeight()*94/100));
        }
        int read(int index){
            try{return Integer.parseInt(values[index].getText().toString());}
            catch(NumberFormatException bad){return -1;}
        }
        void axis(LinearLayout parent,int index,String title,int min,int max){
            LinearLayout row=stack(true);row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(label(title,15,INK,true));
            SeekBar bar=bars[index]=new SeekBar(owner);
            bar.setMax((max-min)/2);bar.setEnabled(max>min);
            bar.setContentDescription(title+"滑块");
            bar.setThumbTintList(ColorStateList.valueOf(TEAL));
            bar.setProgressTintList(ColorStateList.valueOf(TEAL));
            row.addView(bar,new LinearLayout.LayoutParams(0,dp(48),1));
            EditText field=values[index]=new EditText(owner);
            field.setTextColor(INK);field.setTextSize(16);
            field.setContentDescription("显示"+title);
            field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
            field.setSingleLine(true);field.setSelectAllOnFocus(true);
            field.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI|
                    (index==0?android.view.inputmethod.EditorInfo.IME_ACTION_NEXT:android.view.inputmethod.EditorInfo.IME_ACTION_DONE));
            field.setGravity(Gravity.CENTER);
            row.addView(field,dp(90),dp(48));row.addView(label("px",14,MUTED,false));
            parent.addView(row);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar b,int progress,boolean user){
                    if(!user||updating)return;
                    field.setText(String.valueOf(min+2*progress));
                    field.setSelection(field.length());
                }
                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){}
            });
            field.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int old,int count){}
                public void onTextChanged(CharSequence s,int start,int old,int count){}
                public void afterTextChanged(android.text.Editable text){
                    if(!updating){selection=1;preview();}
                }
            });
        }
        void select(int w,int h){
            updating=true;selection=w;
            ScreenArea.Frame frame=bounds.frame(w,h);
            values[0].setText(String.valueOf(frame.width));
            values[1].setText(String.valueOf(frame.height));
            updating=false;preview();
        }
        void preview(){
            auto.setTextColor(selection==ScreenArea.AUTO?TEAL:INK);
            full.setTextColor(selection==ScreenArea.FULL?TEAL:INK);
            int w=read(0),h=read(1);
            boolean valid=w>=bounds.minWidth&&w<=bounds.maxWidth+1&&h>=bounds.minHeight&&h<=bounds.maxHeight+1;
            accept.setEnabled(valid);accept.setAlpha(valid?1:.45f);
            if(!valid){
                result.setText("宽度 "+bounds.minWidth+"–"+bounds.maxWidth+"，高度 "+bounds.minHeight+"–"+bounds.maxHeight+" px");
                return;
            }
            ScreenArea.Frame f=bounds.frame(w,h);
            bars[0].setProgress((f.width-bounds.minWidth)/2);
            bars[1].setProgress((f.height-bounds.minHeight)/2);
            result.setText("实际 "+f.size()+"   ·   左右留边 "+f.left+" / "+(bounds.windowWidth-f.width-f.left)
                    +"   上下 "+f.top+" / "+(bounds.windowHeight-f.height-f.top)+" px");
        }
    }
    private void refresh(){
        busy=true;
        DisplayPlan p=plan(mode);
        for(TextView row:sizes){
            boolean on=(Integer)row.getTag()==p.edge;
            row.setSelected(on);row.setTextColor(on?TEAL:INK);
            row.setTypeface(Typeface.DEFAULT,on?Typeface.BOLD:Typeface.NORMAL);
            row.setBackground(tile(on?0xff1e423f:PANEL,on?TEAL:LINE,9));
        }
        int z=p.value(zoom);
        scale.setMax(p.limit-p.minimum);scale.setEnabled(p.limit>p.minimum);
        scale.setProgress(z-p.minimum);
        value.setText(z+"%");
        restore.setText("推荐 "+p.recommended+"%"+(zoom==0||z==p.recommended?"  ·  已采用":"  ·  点此采用"));
        range.setText("可见区域约 "+p.viewport(zoom)+"   ·   文字大小示意");
        // Sample the on-screen size, including the compositor's buffer enlargement.
        example.setTextSize(TypedValue.COMPLEX_UNIT_PX,17f*z/100*p.nativeHeight/p.height);
        busy=false;
    }
    private void resize(){
        if(!isShowing())return;
        View host=owner.getWindow().getDecorView();
        int w=host.getWidth(),h=host.getHeight();
        if(w<=0||h<=0)return;
        int width=Math.min(dp(765),w*96/100);
        boolean wide=width>=dp(545)&&owner.getResources().getConfiguration().fontScale<1.5f;
        columns.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        options.setOrientation(width>=dp(440)?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        // On short, wide phones keep the checkboxes above the bottom edge.
        // Use actual measured text widths so a large system font can fall back
        // to the scrollable area without pushing a confirmation button off-screen.
        int required=dp(72);
        options.measure(0,0);
        required+=options.getMeasuredWidth();
        for(int i=0;i<actions.getChildCount();i++){
            View child=actions.getChildAt(i);
            if(child instanceof TextView){child.measure(0,0);required+=child.getMeasuredWidth();}
        }
        boolean inline=h<dp(460)&&wide&&required<=width;
        if(inline&&options.getParent()==content){
            content.removeView(options);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);
            lp.leftMargin=dp(12);
            actions.addView(options,1,lp);
        }else if(!inline&&options.getParent()==actions){
            actions.removeView(options);
            content.addView(options,new LinearLayout.LayoutParams(-1,-2));
        }
        for(int i=0;i<2;i++){
            LinearLayout.LayoutParams lp=wide?weight():new LinearLayout.LayoutParams(-1,-2);
            if(wide&&i==1)lp.leftMargin=dp(24);
            columns.getChildAt(i).setLayoutParams(lp);
        }
        int preferred=wide?Math.max(422,285+49*sizes.size()):610;
        getWindow().setLayout(width,Math.min(dp(preferred),h*94/100));
    }
    @Override public void show(){
        super.show();
        owner.getWindow().getDecorView().addOnLayoutChangeListener(layout);
        resize();
    }
    @Override public void dismiss(){
        owner.getWindow().getDecorView().removeOnLayoutChangeListener(layout);
        super.dismiss();
    }
    private int dp(int n){return Math.round(density*n);}
    private LinearLayout stack(boolean horizontal){
        LinearLayout l=new LinearLayout(owner);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView label(String text,int sp,int color,boolean bold){
        TextView t=new TextView(owner);
        t.setTextColor(color);t.setTextSize(sp);t.setText(text);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private GradientDrawable tile(int fill,int edge,int radius){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(fill);shape.setStroke(Math.max(1,dp(1)),edge);shape.setCornerRadius(dp(radius));
        return shape;
    }
    private TextView action(String text,boolean primary){
        TextView t=label(text,15,primary?BG:INK,true);
        t.setFocusable(true);
        t.setPadding(dp(13),dp(6),dp(13),dp(6));t.setMinHeight(dp(44));t.setMinWidth(dp(76));
        t.setGravity(Gravity.CENTER);t.setBackground(tile(primary?GOLD:PANEL,primary?GOLD:LINE,9));
        return t;
    }
    private CheckBox check(String text,boolean checked){
        CheckBox button=new CheckBox(owner);
        button.setText(text);button.setTextSize(14);button.setTextColor(INK);button.setMinHeight(dp(44));
        button.setButtonTintList(ColorStateList.valueOf(TEAL));
        button.setChecked(checked);
        return button;
    }
}
