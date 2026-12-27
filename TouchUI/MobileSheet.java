package org.tome.mobilelab;

import android.app.Dialog;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.graphics.drawable.GradientDrawable;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class MobileSheet {
    final int[] defaults={0x101416,0x1d2427,0x384345,0xb18b53,0xe8c787,0xe9e4d6,0xa3b5b3,0x603926,0xa33c32,0x91d0bc};
    final int[] palette=defaults.clone();
    final android.content.SharedPreferences prefs;
    final TextView hero,health;
    TextView active;
    final Map<Integer,byte[]> art=new java.util.concurrent.ConcurrentHashMap<>();
    volatile int iconTicket;
    String branch="";
    boolean busy,dirty;
    String chosen="";
    final Set<String> folded=new HashSet<>();
    final List<String[]> stats=new ArrayList<>();
    final TextView minus,save,undo;
    int addOp;
    void leave(Runnable after){
        if(busy)return;
        if(!dirty){after.run();return;}
        new android.app.AlertDialog.Builder(g).setTitle(t("确认本次加点？","Apply point changes?","ポイントを確定しますか？"))
          .setPositiveButton(t("确认","Apply","決定"),(d,i)->change(16,0,after))
          .setNegativeButton(t("撤销","Discard","取り消す"),(d,i)->change(17,0,after))
          .setNeutralButton(t("继续编辑","Keep editing","編集を続ける"),null).show();
    }
    void change(int op,int index,Runnable after){
        if(busy)return;
        busy=true;dialog.setCancelable(false);
        ask(op,index,response->{
            busy=false;
            if(response.isEmpty()){ui.note(t("无法确认操作，请检查点数","Check your points","Check your points"));return;}
            boolean done=response.equals("ok");
            if(!done)ui.note(response);
            if(op>=16&&!done)return;
            dirty=op<16;
            if(after!=null)after.run();else refresh(scroll.getScrollY());
        });
    }
    void attributes(){
        heading.setText(pointName(0)+"   "+balances[0]);
        info.setText(t("点击 + 分配属性点，− 撤回本次分配。括号内为基础值。","Use + to allocate and − to undo this allocation. Base values in parentheses.","Use + to allocate and − to undo this allocation. Base values in parentheses."));
        action.setVisibility(View.INVISIBLE);minus.setVisibility(View.INVISIBLE);
        for(String[] r:stats){
            LinearLayout line=box(false);int id=Integer.parseInt(r[1]);
            TextView label=label(r[2]+"   "+r[3]+"  ("+r[4]+")"+(r[5].equals("0")?"":"  +"+r[5]),16);
            line.addView(label,weight(1));
            line.addView(button("−",()->change(11,id,null)),ui.sheetSize("stats",48),-1);
            line.addView(button("+",()->change(10,id,null)),ui.sheetSize("stats",48),-1);
            list.addView(line,-1,ui.sheetSize("stats",42));
        }
    }
    final TextView[] points=new TextView[4];
    final String[] balances={"0","0","0","0"};
    int filter=-1;
    String pointName(int i){
        return translate(new String[]{"unused_stats","unused_talents","unused_talents_types","unused_generics"}[i]);
    }
    void filterPoints(int i){
        if(busy)return;
        filter=filter==i?-1:i;chosen="";folded.clear();search.setText("");render();
        pointLabels();
    }
    void pointLabels(){
        for(int i=0;i<4;i++){
            TextView v=points[i];
            v.setText(pointName(i)+"   "+balances[i]);
            v.setTextColor(c(balances[i].equals("0")?6:4));
            skin(v,c(filter==i?7:1),c(filter==i?3:2));
        }
    }
    final LinearLayout tree;
    final ScrollView nav;
    LinearLayout body;
    int c(int i){return palette[i]|0xff000000;}
    void adjust(){
        String[] keys={"header","icon","footer","stats","totals","bagRows","bagSplit"};
        String[] names=t("顶部标签和关闭键|技能图标|加点按钮|属性行高|点数栏高度|背包物品行高|背包详情高度",
            "Tabs and close|Talent icons|Point controls|Attribute rows|Points bar|Item rows|Item details",
            "タブと閉じるボタン|スキルアイコン|ポイント操作|能力値の行|ポイント欄|アイテムの行|アイテム詳細").split("[|]");
        int[] values=new int[keys.length];
        LinearLayout body=ui.style.body();
        Button palette=buttonForColors();
        body.addView(palette);
        for(int i=0;i<keys.length;i++){
            int k=i;values[i]=prefs.getInt(keys[i],100);
            ui.deck.slider(body,names[i],i==5?85:75,i==6?130:145,values[i],v->values[k]=v);
        }
        TextView hint=label(t("背包行高和详情高度下次打开背包时生效。","Item rows and details update next time you open the bag.","Item rows and details update next time you open the bag."),14);
        hint.setTextColor(0xff888888);body.addView(hint);
        ScrollView sc=new ScrollView(g);sc.addView(body);
        android.app.AlertDialog settings=new android.app.AlertDialog.Builder(g).setTitle(t("背包与技能调整","Inventory and talents","所持品とスキルの設定")).setView(sc)
            .setPositiveButton(Deep.t("应用"),(d,n)->resize(keys,values))
            .setNeutralButton(Deep.t("恢复默认"),(d,n)->{Arrays.fill(values,100);resize(keys,values);})
            .setNegativeButton(Deep.t("取消"),null).create();
        palette.setOnClickListener(v->{settings.dismiss();colors();});settings.show();
    }
    Button buttonForColors(){
        Button v=new Button(g);v.setText(t("配色","Colors","配色"));return v;
    }
    void resize(String[] keys,int[] values){
        android.content.SharedPreferences.Editor e=prefs.edit();
        for(int i=0;i<keys.length;i++)e.putInt(keys[i],values[i]);
        e.apply();reopen();
    }
    void reopen(){
        if(page==1){ui.render();return;}
        dialog.dismiss();ui.layer.post(()->new MobileSheet(ui).show(page));
    }
    void colors(){
        int[] draft=palette.clone();LinearLayout body=ui.style.body();
        String[] titles=t("底色|按键|分区|边框|标题|正文|次要文字|选中背景|生命底色|属性数值",
            "Background|Buttons|Sections|Border|Heading|Body|Secondary|Selection|Health|Values",
            "Background|Buttons|Sections|Border|Heading|Body|Secondary|Selection|Health|Values").split("[|]");
        ui.style.colors(body,draft,draft.length,()->{},titles,defaults);
        ScrollView sc=new ScrollView(g);sc.addView(body);
        new android.app.AlertDialog.Builder(g).setTitle(t("窗口配色","Window colors","ウィンドウ配色")).setView(sc)
          .setPositiveButton(Deep.t("应用"),(d,n)->recolor(draft))
          .setNeutralButton(t("经典预设","Classic","クラシック"),(d,n)->recolor(defaults))
          .setNegativeButton(Deep.t("取消"),null).show();
    }
    void recolor(int[] values){
        android.content.SharedPreferences.Editor e=prefs.edit();
        for(int i=0;i<values.length;i++)e.putInt("color"+i,values[i]);e.apply();reopen();
    }
    void highlight(TextView v){
        if(active!=null){active.setBackgroundColor(c(1));active.setTextColor(c(5));}
        active=v;skin(v,c(7),c(3));v.setTextColor(c(4));
    }
    final Controls ui;
    final Game g;
    final int lang;
    final Dialog dialog;
    final LinearLayout tabs,list,root,left,right,footer;

    final TextView heading,info,action,classic;
    final EditText search;
    final List<String[]> rows=new ArrayList<>();
    final ScrollView scroll,details;
    int page,serial,selected;
    String t(String z,String e,String s){return lang<0?z:lang==1?s:e;}
    static String title(Controls u){int c=new MenuLanguage(u.game).column();return c<0?"背包 · 技能":c==1?"所持品 · スキル":"Inventory · Talents";}
    int dp(int n){return Math.round(n*g.getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean vertical){
        LinearLayout l=new LinearLayout(g);l.setOrientation(vertical?1:0);return l;
    }
    void skin(View v,int color,int edge){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setStroke(dp(1),edge);bg.setCornerRadius(dp(5));v.setBackground(bg);
    }
    TextView label(String title,int size){
        TextView v=new TextView(g);v.setText(title);v.setTextSize(size);v.setTextColor(c(4));
        v.setPadding(dp(10),dp(7),dp(10),dp(7));v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    TextView button(String name,Runnable fn){
        TextView v=label(name,18);v.setMaxLines(2);if(android.os.Build.VERSION.SDK_INT>=26)v.setAutoSizeTextTypeUniformWithConfiguration(12,18,1,2);v.setGravity(Gravity.CENTER);v.setMinHeight(0);v.setPadding(dp(4),0,dp(4),0);
        skin(v,c(1),c(3));v.setOnClickListener(x->fn.run());return v;
    }
    LinearLayout.LayoutParams weight(float w){return new LinearLayout.LayoutParams(0,-1,w);}
    LinearLayout.LayoutParams fill(){return new LinearLayout.LayoutParams(-1,0,1);}
    void addTools(LinearLayout header,Runnable close){
        int h=ui.tabHeight();
        for(TextView v:new TextView[]{button(Deep.t("调整"),()->leave(this::adjust)),button("×",close)}){
            v.setPadding(0,0,0,0);v.setMinHeight(0);v.setSingleLine();v.setIncludeFontPadding(false);
            if(android.os.Build.VERSION.SDK_INT>=26)v.setAutoSizeTextTypeUniformWithConfiguration(10,Math.max(12,(int)(h*.82f)),1,0);
            header.addView(v,v.getText().length()==1?ui.toolWidth()*2/5:ui.toolWidth()-ui.toolWidth()*2/5,-1);
        }
    }
    MobileSheet(Controls controls){
        ui=controls;g=ui.game;prefs=g.getSharedPreferences("sheet_colors",0);
        for(int i=0;i<palette.length;i++)palette[i]=prefs.getInt("color"+i,defaults[i]);lang=new MenuLanguage(g).column();dialog=new Dialog(g,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        root=box(true);skin(root,c(0),c(3));
        int h=ui.tabHeight();
        LinearLayout header=box(false);root.addView(header,-1,h);
        ImageView portrait=new ImageView(g);portrait.setImageBitmap(ui.player.sheetPortrait());skin(portrait,c(0),c(3));
        header.addView(portrait,h,-1);
        hero=label("",14);health=label("",14);
        for(TextView v:new TextView[]{hero,health}){
            v.setPadding(0,0,0,0);v.setSingleLine();v.setGravity(Gravity.CENTER);header.addView(v,weight(1));
        }
        health.setTextColor(c(9));
        addTools(header,()->leave(dialog::dismiss));
        android.util.SparseArray<Runnable> actions=new android.util.SparseArray<>();
        for(int i=1;i<=2;i++){int n=i;actions.put(i,()->{if(n!=page)leave(()->load(n));});}
        tabs=ui.pageTabs(actions);header.addView(tabs,ui.tabWidth(),h);
        LinearLayout totals=box(false);root.addView(totals,-1,ui.sheetSize("totals",35));
        for(int i=0;i<4;i++){
            int k=i;TextView v=points[i]=button(pointName(i),()->filterPoints(k));
            v.setMinHeight(0);v.setPadding(dp(2),0,dp(2),0);v.setSingleLine();
            totals.addView(v,weight(1));
        }
        body=box(false);root.addView(body,fill());
        nav=new ScrollView(g);tree=box(true);nav.addView(tree);nav.setBackgroundColor(c(1));body.addView(nav,weight(24));
        left=box(true);right=box(true);body.addView(left,weight(43));body.addView(right,weight(57));
        search=new EditText(g);search.setSingleLine();search.setTextSize(17);search.setTextColor(c(5));
        search.setHint(t("搜索名称或类别","Search name or category","名前・カテゴリー検索"));search.setHintTextColor(c(6));
        left.addView(search,-1,ui.sheetSize("totals",42));
        scroll=new ScrollView(g);scroll.setVerticalScrollBarEnabled(true);scroll.setScrollbarFadingEnabled(false);scroll.setSmoothScrollingEnabled(true);list=box(true);scroll.addView(list);left.addView(scroll,fill());
        right.setPadding(dp(9),dp(6),dp(2),0);
        heading=label("",19);heading.setTypeface(android.graphics.Typeface.SERIF,1);heading.setBackgroundColor(c(2));right.addView(heading);heading.setMaxLines(2);
        details=new ScrollView(g);details.setScrollbarFadingEnabled(false);details.setVerticalScrollBarEnabled(true);info=label("",17);info.setTextColor(c(5));info.setLineSpacing(dp(4),1);details.addView(info);right.addView(details,fill());
        footer=box(false);right.addView(footer,-1,ui.sheetSize("footer",42));
        minus=button("−",()->change(addOp+1,selected,null));
        save=button(t("确认","Apply","決定"),()->change(16,0,null));
        undo=button(t("撤销","Undo","取り消す"),()->change(17,0,null));
        action=button("",()->change(addOp,selected,null));classic=button("",()->leave(()->openClassic(7)));
        footer.addView(minus,weight(.65f));
        footer.addView(action,weight(1));footer.addView(save,weight(1));footer.addView(undo,weight(1));footer.addView(classic,weight(1));
        save.setVisibility(View.GONE);undo.setVisibility(View.GONE);minus.setVisibility(View.GONE);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){render();}
        });
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnKeyListener((d,k,e)->{
            if(k!=KeyEvent.KEYCODE_BACK)return false;
            if(e.getAction()==KeyEvent.ACTION_UP)leave(dialog::dismiss);
            return true;
        });
        dialog.setContentView(root);dialog.setOnDismissListener(d->{if(ui.sheet==this){ui.sheet=null;Game.sheetRequest(-1,0);}if(g.skillWindow==this)g.skillWindow=null;serial++;});
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    static boolean shortcut(Controls ui,int key,int mods,boolean text){
        if(text||mods!=0||(key!=16&&key!=19)||ui.deck.editing||!Game.camera(0,0,0,0,1,false))return false;
        new MobileSheet(ui).show(2);
        return true;
    }
    void show(){show(1);}
    void show(int initial){

        if(initial==1){Game.shortcut(12,0);return;}
        Window window=dialog.getWindow();
        window.getDecorView().setSystemUiVisibility(5894);
        if(android.os.Build.VERSION.SDK_INT>=28){
            WindowManager.LayoutParams lp=window.getAttributes();
            lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }
        ui.sheet=this;dialog.show();window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(c(0)));
        dialog.getWindow().setLayout(-1,-1);load(initial);
    }
    interface Reply{void receive(String data);}
    void ask(int op,int row,Reply fn){
        int id=Game.sheetRequest(op,row),token=++serial;
        if(op==2){iconTicket=id;art.clear();g.skillWindow=this;}
        list.post(new Runnable(){int tries;
            public void run(){
                if(!dialog.isShowing()||token!=serial)return;
                byte[] bytes=Game.sheetRead(id);
                if(bytes==null&&tries++<65){list.postDelayed(this,32);return;}
                fn.receive(bytes==null?"":new String(bytes,StandardCharsets.UTF_8));
            }
        });
    }
    void original(int key){dialog.dismiss();Game.shortcut(key,0);}
    String fallback(){return t("当前不可用，请打开原版界面。","Unavailable. Open the original view.","Unavailable. Open the original view.");}
    void load(int n){

        if(n==1){original(12);return;}page=n;filter=n==3?0:-1;branch="";active=null;
        nav.setVisibility(View.GONE);
        left.setLayoutParams(weight(n==2?49:43));right.setLayoutParams(weight(n==2?51:57));
        rows.clear();search.setText("");selected=0;
        ui.markPage(tabs,n);
        heading.setText("…");info.setText("");action.setVisibility(View.GONE);
        classic.setText(n==2?t("技能绑定","Key bindings","Key bindings"):t("原版界面","Original view","Original view"));
        refresh(0);
    }
    void refresh(int y){
        busy=true;
        ask(2,0,data->{
            busy=false;
            save.setVisibility(dirty?View.VISIBLE:View.INVISIBLE);
            undo.setVisibility(dirty?View.VISIBLE:View.GONE);
            classic.setVisibility(dirty?View.GONE:View.VISIBLE);
            if(data.isEmpty()){ui.note(fallback());return;}
            stats.clear();rows.clear();
            for(String line:data.split("\n")){
                String[] r=line.split("\t",-1);if(r.length==5 && r[0].equals("points")){
                    System.arraycopy(r,1,balances,0,4);pointLabels();continue;
                }
                if(r[0].equals("stat")&&r.length==6){stats.add(r);continue;}if(r.length!=4 && r.length!=13)continue;
                if(r[0].equals("0")){hero.setText(page==1?r[1]:r[1]+"  ·  Lv."+r[2]);health.setText((page==1?t("物品栏 · 负重  ","Inventory · Weight  ","Inventory · Weight  "):t("负重 ","Weight ","Weight "))+r[3]);continue;}
                if(r.length!=13)continue;if(page!=1)r[1]=translate(r[1]);if(page==3)r[2]=translate(r[2]);rows.add(r);
            }
            if(page==2)rows.sort(Comparator.comparing((String[] a)->a[7]).thenComparing(a->a[5]).thenComparing(a->a[2]));
            render();scroll.post(()->scroll.scrollTo(0,y));
        });
    }
    String translate(String s){
        String[] key="bag gear stat resource base STR DEX MAG WIL CUN CON life mana stamina psi vim positive negative hate equilibrium paradox level money unused_stats unused_talents unused_generics unused_talents_types".split(" ");
        String[] names=t("背包|装备|属性|资源|角色|力量|敏捷|魔法|意志|灵巧|体质|生命|法力|体力|灵能|活力|正能量|负能量|仇恨|平衡|紊乱|等级|金币|属性点|职业点|通用点|技能树点",
          "Inventory|Equipment|Stats|Resources|Character|Strength|Dexterity|Magic|Willpower|Cunning|Constitution|Life|Mana|Stamina|Psi|Vim|Positive|Negative|Hate|Equilibrium|Paradox|Level|Gold|Stat points|Class points|Generic points|Category points",
          "所持品|装備|能力値|資源|キャラクター|腕力|機敏|魔力|意志|賢さ|耐久|生命|マナ|スタミナ|Psi|活力|陽光|陰光|憎悪|調和|逆説|レベル|所持金|能力値ポイント|クラスポイント|汎用ポイント|カテゴリー").split("[|]");
        for(int i=0;i<key.length;i++)if(key[i].equals(s))return names[i];return s;
    }
    String mode(String m){
        if(m.equals("passive"))return t("被动","Passive","パッシブ");
        if(m.equals("sustained"))return t("持续","Sustained","持続");
        return t("主动","Active","アクティブ");
    }
    void compactHeading(TextView v){
        v.setIncludeFontPadding(false);
        v.setMinHeight(0);
        v.setPadding(dp(10),dp(2),dp(10),dp(2));
    }
    void talents(String q){
        tree.removeAllViews();active=null;
        Map<String,List<String[]>> groups=new LinkedHashMap<>();
        for(String[] r:rows)if((filter<0 || (filter==2?!r[9].equals("-1"):r[9].equals(""+filter))) && (r[4]+" "+r[1]+" "+r[2]).toLowerCase(Locale.ROOT).contains(q))
            groups.computeIfAbsent(r[7],k->new ArrayList<>()).add(r);
        if(groups.isEmpty()){
            serial++;heading.setText(rows.isEmpty()?fallback():t("无匹配项","No matches","該当なし"));
            info.setText("");action.setVisibility(View.GONE);return;
        }
        String[] first=null;
        for(int pool:new int[]{1,3,-1}){
            List<List<String[]>> schools=new ArrayList<>();
            for(List<String[]> items:groups.values())if(Integer.parseInt(items.get(0)[9])==pool)schools.add(items);
            if(schools.isEmpty())continue;
            boolean expanded=!folded.contains("pool"+pool);
            String name=pool==1?t("职业技能","Class talents","クラススキル"):pool==3?t("通用技能","Generic talents","汎用スキル"):t("其他能力","Other abilities","その他");
            TextView top=button((expanded?"▾   ":"▸   ")+name+"    "+schools.size(),()->{fold("pool"+pool);});
            top.setGravity(Gravity.CENTER_VERTICAL);top.setTypeface(android.graphics.Typeface.SERIF,1);
            top.setBackgroundColor(expanded?c(7):c(2));compactHeading(top);list.addView(top,-1,-2);
            if(!expanded)continue;
            for(List<String[]> items:schools){
                String[] head=items.get(0);
                boolean locked=head[8].equals("0"),shown=!folded.contains(head[7]);
                String lock=locked?t("  ·  未解锁","  ·  Locked","  ·  未解放"):"";
                TextView sub=label((shown?"−   ":"+   ")+head[4]+" / "+head[1]+lock+"  ×"+head[12],16);
                sub.setTextColor(locked?c(6):c(9));compactHeading(sub);
                sub.setOnClickListener(x->{fold(head[7]);});
                sub.setBackgroundColor(shown?c(2):c(1));list.addView(sub,-1,-2);
                if(!shown)continue;

                LinearLayout line=null;
                int cols=Math.max(2,Math.min(6,(int)(ui.layer.getWidth()*.49/ui.sheetSize("icon",55))));
                int column=0;
                for(String[] r:items){
                    if(column==0){line=box(false);list.addView(line,-1,-2);}
                    TextView v=label(r[3]+(r.length>10&&!r[10].isEmpty()?" / "+r[10]:""),15);
                    v.setGravity(Gravity.CENTER);v.setPadding(dp(2),dp(3),dp(2),dp(2));v.setTextSize(13);
                    v.setBackgroundColor(c(1));v.setTextColor(r[3].equals("0")?c(6):c(9));
                    byte[] png=art.get(Integer.parseInt(r[0]));
                    android.graphics.Bitmap bm=png==null?null:SkillIcons.decode(png);
                    if(bm!=null){
                        android.graphics.drawable.BitmapDrawable icon=new android.graphics.drawable.BitmapDrawable(g.getResources(),bm);
                        icon.setBounds(0,0,ui.sheetSize("icon",40),ui.sheetSize("icon",40));v.setCompoundDrawables(null,icon,null,null);
                    }else v.setText(r[2]+"\n"+v.getText());
                    v.setContentDescription(r[2]+" "+r[3]);
                    v.setOnClickListener(x->{highlight(v);select(r);});
                    line.addView(v,new LinearLayout.LayoutParams(0,-2,1));
                    if(first==null||r[11].equals(chosen)){first=r;highlight(v);}
                    column=(column+1)%cols;
                }
                if(column!=0)line.setWeightSum(cols);
            }
        }
        if(first!=null)select(first);
    }
    void fold(String key){
        if(busy)return;
        int y=scroll.getScrollY();
        if(!folded.add(key))folded.remove(key);
        render();scroll.post(()->scroll.scrollTo(0,y));
    }
    void render(){
        if(busy)return;
        serial++;minus.setVisibility(View.GONE);action.setVisibility(View.GONE);
        heading.setText("");info.setText("");

        list.removeAllViews();scroll.scrollTo(0,0);String group="",q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        if(filter==0)attributes();else talents(q);
    }
    void select(String[] row){
        if(busy)return;chosen=row[11];
        selected=Integer.parseInt(row[0]);int pool=Integer.parseInt(row[9]);
        String cost=pool<0?"":row[8].equals("0")?t("解锁需技能树点","Category locked","未解放"):pointName(pool)+" × 1";
        heading.setText(row[2]+"  ·  "+mode(row[6])+(cost.isEmpty()?"":"    ·    "+cost));info.setText("…");details.scrollTo(0,0);
        action.setVisibility(View.INVISIBLE);minus.setVisibility(View.INVISIBLE);
        ask(4,selected,s->{info.setText(s.isEmpty()?fallback():rich(s));
            addOp=filter==2||row[8].equals("0")?14:12;
            action.setText(addOp==12?t("+ 技能","+ Talent","＋スキル"):row[8].equals("0")?t("解锁","Unlock","解除"):t("+ 精通","+ Mastery","＋熟練度"));
            int visible=pool<0||s.isEmpty()?View.INVISIBLE:View.VISIBLE;
            action.setVisibility(visible);minus.setVisibility(visible);});
    }
    CharSequence rich(String value){
        SpannableStringBuilder out=new SpannableStringBuilder();
        java.util.regex.Matcher tags=java.util.regex.Pattern.compile("#([0-9A-Fa-f]{6}|LAST|[{][a-z_]+[}])#").matcher(value);
        ArrayDeque<Integer> stack=new ArrayDeque<>();
        int pos=0,style=0;
        while(true){
            boolean found=tags.find();
            int start=out.length();
            out.append(value,pos,found?tags.start():value.length());
            if(out.length()>start){
                if(!stack.isEmpty())out.setSpan(new android.text.style.ForegroundColorSpan(stack.peek()),start,out.length(),33);
                if(style!=0)out.setSpan(new android.text.style.StyleSpan(style),start,out.length(),33);
            }
            if(!found)break;
            String tag=tags.group(1);
            if(tag.equals("LAST")){if(!stack.isEmpty())stack.pop();}
            else if(tag.startsWith("{"))style=(tag.contains("bold")?1:0)|(tag.contains("italic")?2:0);
            else stack.push(0xff000000|Integer.parseInt(tag,16));
            pos=tags.end();
        }
        return out;
    }

    void openClassic(int op){
        ask(op,0,result->{
            if(result.equals("opened")){
                dialog.dismiss();
            }else ui.note(fallback());
        });
    }
}
