package org.tome.mobilelab;

import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import android.text.*;
import java.util.ArrayList;
import org.json.*;

/** The draft is isolated from the last saved layout until Apply. */
final class Deck {
    static final class Item {
        String label;
        int mouse,code,mods,group,alpha=83,size=100,width=100,radius=-1,stroke=-1,font=-1;
        float x,y;
        boolean text,hidden;
        int[] color={-1,-1,-1};
        Item(String label,int code,int group,float x,float y){
            this.label=label;this.code=code;this.group=group;this.x=x;this.y=y;
        }
        String binding(){return mouse==0?Board.binding(code,mods):MousePad.actionName(mouse);}
        JSONArray pack(){
            JSONArray row=new JSONArray().put(label).put(code).put(mods).put(group).put((Object)x).put((Object)y)
                .put(alpha).put(size).put(width).put(text).put(color[0]).put(color[1]).put(color[2]);
            row.put(hidden).put(2);
            if(mouse!=0)return row.put(radius).put(stroke).put(font).put(mouse);
            return radius<0&&stroke<0&&font<0?row:row.put(radius).put(stroke).put(font); // v2 widths are independent of height
        }
        Item(JSONArray a){
            mouse=a.optInt(18,0);radius=a.optInt(15,-1);stroke=a.optInt(16,-1);font=a.optInt(17,-1);
            label=a.optString(0);code=a.optInt(1);mods=a.optInt(2);group=a.optInt(3);
            x=(float)a.optDouble(4);y=(float)a.optDouble(5);
            alpha=a.optInt(6);size=a.optInt(7);width=a.length()>=15?a.optInt(8):Math.round(a.optInt(8)*size/100f);text=a.optBoolean(9);hidden=a.optBoolean(13,false);for(int i=0;i<3;i++)color[i]=a.optInt(10+i,-1);
        }
    }
    static void applyStyle(Item source,Item target){
        target.width=source.width;target.size=source.size;target.alpha=source.alpha;
        target.color=source.color.clone();target.radius=source.radius;
        target.stroke=source.stroke;target.font=source.font;
    }
    final Controls ui;
    Item brush;
    void paint(Item item){
        if(brush==null)edit(item,new Item(item.pack()));
        else {applyStyle(brush,item);ui.render();}
    }
    final ArrayList<Item> items=new ArrayList<>();
    int slot;
    boolean editing,barBottom;
    int w,h;
    Deck(Controls ui){this.ui=ui;slot=ui.prefs.getInt("slot",1);}
    String id(){return "deck-v1-"+slot;}
    int spaceX(int width){return Math.max(1,w-width);}
    int spaceY(int height){return Math.max(1,h-height);}
    float clamp(float n){return Math.max(0,Math.min(1,n));}
    void preset(String label,int code,int group,float px,float py,int unit){
        Item b=new Item(label,code,group,clamp(px/spaceX(unit)),clamp(py/spaceY(unit)));
        b.alpha=ui.prefs.getInt("opacity",83);b.width=b.size=ui.prefs.getInt("size",100);
        items.add(b);
    }
    void addDirections(){
        int unit=ui.unit*ui.prefs.getInt("size",100)/100;
        boolean left=ui.prefs.getBoolean("left",false);
        String[] names={"↖","↑","↗","←","·","→","↙","↓","↘"};
        for(int i=0;i<9;i++){
            int code=95-i/3*3+i%3;
            preset(names[i],code,1,(left?w-3.2f*unit:.2f*unit)+i%3*unit,h-4.5f*ui.unit+i/3*unit,unit);
        }
    }
    // Two compact banks. Keep the movement area clear and reserve the
    // outer right lane for launchers, the minimap and the native toolbar.
    void defaults(){
        items.clear();
        boolean mirror=ui.prefs.getBoolean("left",false);
        String[] labels={Deep.t("背包"),Deep.t("拾取"),Deep.t("探索"),Deep.t("休息"),
            Deep.t("楼梯"),Deep.t("等一回合"),"Esc",Deep.t("确认")};
        int[] codes={12,10,29,21,55,93,41,40};
        for(int i=0;i<8;i++){
            sideKey(labels[i],codes[i],0,!mirror,true,mirror?1-i%2:i%2,i/2);
            if(i==4){
                Item stairs=items.get(items.size()-1);stairs.mods=1;stairs.text=true;
            }
        }
    }
    private void sideKey(String label,int code,int group,boolean onLeft,boolean move,int column,int row){
        int unit=Math.max(1,ui.unit*ui.style.vals[6]/100);
        int gap=Math.max(2,ui.unit/20);
        int rows=move?4:5;
        int bottom=move?h-Math.round(4.65f*ui.unit):h-Math.round(2.05f*ui.unit);
        int top=Math.round((onLeft?2.8f:3.85f)*ui.unit);
        int limit=Math.max(1,(bottom-top-(rows-1)*gap)/rows);
        int percent=Math.max(60,Math.min(ui.prefs.getInt("size",100),100*limit/unit));
        int px=Math.max(1,unit*percent/100);
        int inset=Math.round((onLeft?.20f:1.45f)*ui.unit)+column*(px+gap);
        int x=onLeft?inset:w-inset-px;
        int y=bottom-(rows-row)*(px+gap)+gap;
        preset(label,code,group,x,y,px);
        Item key=items.get(items.size()-1);
        key.width=key.size=percent;
    }
    void load(){
        String data=ui.prefs.getString(id(),null);
        if(data==null){defaults();return;}
        try{
            JSONArray a=new JSONArray(data);items.clear();
            for(int i=0;i<a.length();i++){
                Item b=new Item(a.getJSONArray(i));
                // V0.02 also grouped exploration, inventory and stairs with movement.
                // Keep those shortcuts visible in both modes after upgrading.
                if(a.getJSONArray(i).length()<15&&b.group==1
                        &&(b.code<89||b.code>97||b.mods!=0||b.text))b.group=0;
                if(b.group==2&&!ui.prefs.getBoolean("skills",true)&&!ui.prefs.getBoolean("skillsInitialized",false))b.hidden=true;
                items.add(b);
            }
        }catch(JSONException ex){defaults();}
    }
    void save(){
        if(!ui.prefs.contains(id())&&!ui.prefs.contains(ui.strips.key()))ui.strips.ensureSkills();
        JSONArray a=new JSONArray();for(Item b:items)a.put(b.pack());
        android.content.SharedPreferences.Editor e=ui.prefs.edit().putString(id(),a.toString()).putBoolean("skillsInitialized",true);
        for(Item b:items)if(b.group==1){e.putBoolean("gridDefined",true);break;}
        e.apply();
        if(!ui.prefs.save()){ui.note(Deep.t("面板未写入，请检查剩余空间后重试"));return;}
        brush=null;editing=false;ui.render();ui.note(Deep.t("已保存 · ")+name(slot));
    }
    void begin(){
        if(editing)return;
        measure();load();ui.prefs.begin();editing=true;
        barBottom=!ui.prefs.getBoolean("hidden",false);
        ui.render();
    }
    void cancel(){
        ui.prefs.cancel();brush=null;editing=false;ui.style.read();ui.render();
    }
    String name(int n){return ui.prefs.getString("name-"+n,Deep.t("面板 ")+n);}
    String[] ids(){return ui.prefs.getString("panels","1,2,3").split(",");}
    void select(int n){
        slot=n;ui.prefs.select(n);ui.prefs.edit().putInt("slot",slot).apply();ui.style.read();ui.render();
        ui.note(Deep.t("当前面板 · ")+name(n));
    }
    void label(boolean create,boolean copy){
        EditText input=new EditText(ui.game);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        int dest=create?ui.prefs.getInt("nextPanel",4):slot;
        input.setText(!create?name(slot):copy?name(slot)+Deep.t(" 副本"):Deep.t("面板 ")+dest);
        input.setSelectAllOnFocus(true);
        new AlertDialog.Builder(ui.game).setTitle(!create?Deep.t("重命名"):copy?Deep.t("复制当前面板"):Deep.t("新建空白面板")).setView(input)
            .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("确定"),(d,i)->{
                String s=input.getText().toString().trim();if(s.isEmpty())s=Deep.t("面板 ")+dest;
                android.content.SharedPreferences.Editor e=ui.prefs.edit().putString("name-"+dest,s);
                if(create){
                    String id="deck-v1-"+dest;
                    e.putString("panels",ui.prefs.getString("panels","1,2,3")+","+dest).putInt("nextPanel",dest+1);
                    ui.prefs.create(e,dest,copy);
                    JSONArray arr=new JSONArray();
                    if(copy){
                        ui.strips.load();e.putString("strips-"+dest,ui.strips.snapshot());
                        e.putString("move-"+dest,ui.movement.snapshot());
                        measure();load();for(Item item:items)arr.put(item.pack());
                        for(int k=0;k<Appearance.key.length;k++)e.putInt("style-"+dest+"-"+Appearance.key[k],ui.style.vals[k]);
                    }
                    e.putString(id,arr.toString());
                }
                e.apply();select(dest);if(create&&!copy)begin();
            }).show();
    }
    private void deleteCurrent(){
        if(ids().length==1){ui.note(Deep.t("至少保留一个面板"));return;}
        new AlertDialog.Builder(ui.game).setMessage(Deep.t("确定删除「")+name(slot)+Deep.t("」和它的全部按键？"))
          .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("删除"),(a,b)->{
            ArrayList<String> list=new ArrayList<>(java.util.Arrays.asList(ids()));list.remove(""+slot);
            android.content.SharedPreferences.Editor e=ui.prefs.edit().remove("name-"+slot).remove("strips-"+slot).remove("move-"+slot).remove(id());
            ui.prefs.removePanel(e);
            for(String k:Appearance.key)e.remove("style-"+slot+"-"+k);
            e.putString("panels",TextUtils.join(",",list)).apply();select(Integer.parseInt(list.get(0)));
        }).show();
    }
    void slots(){
        String[] ids=ids(),labels=new String[ids.length];int cur=0;
        for(int i=0;i<ids.length;i++){
            int n=Integer.parseInt(ids[i]);labels[i]=name(n);if(n==slot)cur=i;
        }
        LinearLayout head=ui.style.body(),actions=new LinearLayout(ui.game);
        TextView active=new TextView(ui.game);
        active.setText(Deep.t("当前面板 · ")+name(slot));active.setTextSize(17);
        active.setTextColor(0xffffdc98);active.setSingleLine();active.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(active,-1,ui.unit);active.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(actions,-1,ui.unit);
        TextView choose=new TextView(ui.game);choose.setText(Deep.t("轻点下方名称切换面板"));
        choose.setPadding(0,ui.unit/5,0,0);head.addView(choose);
        AlertDialog picker=new AlertDialog.Builder(ui.game).setCustomTitle(head).setSingleChoiceItems(labels,cur,(d,i)->{
            d.dismiss();select(Integer.parseInt(ids[i]));
        }).setNegativeButton(Deep.t("关闭"),null).create();
        String[] words={Deep.t("新建空白"),Deep.t("复制当前"),Deep.t("重命名"),Deep.t("删除当前")};
        Runnable[] jobs={()->label(true,false),()->label(true,true),()->label(false,false),this::deleteCurrent};
        for(int i=0;i<words.length;i++){
            Runnable job=jobs[i];
            TextView action=ui.button(words[i],ui.unit,()->{picker.dismiss();job.run();});
            action.setAlpha(1);action.setTextSize(15);
            if(i==3)action.setTextColor(0xffffb6a3);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.setMargins(2,0,2,0);actions.addView(action,lp);
        }
        picker.show();
    }

    boolean visible(Item b){
        return !b.hidden&&(b.group==0||b.group==1&&ui.prefs.getBoolean("pad",true)&&ui.movement.grid()
            ||b.group==2);
    }
    void measure(){
        w=ui.layer.getWidth()-ui.layer.getPaddingLeft()-ui.layer.getPaddingRight();
        h=ui.layer.getHeight()-ui.layer.getPaddingTop()-ui.layer.getPaddingBottom();
    }
    void draw(){
        measure();
        if(w<=0||h<=0)return;
        if(!editing)load();
        if(ui.prefs.getBoolean("hidden",false))return;
        if(ui.movement.grid()&&ui.prefs.getBoolean("pad",true)&&!ui.prefs.getBoolean("gridDefined",false)){
            boolean any=false;
            for(Item b:items)if(b.group==1){any=true;break;}
            if(!any&&items.size()<=4096-9)addDirections();
        }
        int unit=ui.unit*ui.style.vals[6]/100;
        for(Item b:items){
            if(!visible(b))continue;
            int height=Math.min(h,Math.max(1,unit*b.size/100)),width=Math.min(w,Math.max(1,unit*b.width/100));
            int digit=ui.icons.register(b);
            TextView v=ui.button(b.label,height,()->{
                if(digit!=0&&ui.icons.empty(digit)){
                    ui.note(Deep.t("该位置未绑定技能。可在「角色与任务 → 技能」中设置快捷键。"));
                    return;
                }
                if(b.mouse!=0)ui.pointer.clickAction(b.mouse);
                else if(b.group==1&&b.code>=89&&b.code<=97&&b.mods==0&&!b.text)Game.move(b.code);
                else if(!MobileSheet.shortcut(ui,b.code,b.mods,b.text))Board.send(b.code,b.mods,b.text);
            },digit);
            TouchOptions.fit(v,width,height,.42f*(b.font<0?ui.style.vals[8]:b.font)/100);
            ui.style.apply(v,height,b.color,false);
            android.graphics.drawable.GradientDrawable shape=(android.graphics.drawable.GradientDrawable)v.getBackground();
            if(b.radius>=0)shape.setCornerRadius(height*b.radius/100f);
            if(b.stroke>=0)shape.setStroke(Math.round(b.stroke*ui.unit/70f),0xff000000|(b.color[1]<0?ui.style.vals[1]:b.color[1]));
            v.setAlpha(b.alpha/100f);
            v.setContentDescription(b.label+" · "+Board.binding(b.code,b.mods));
            if(editing)ui.editable(v,()->paint(b),(x,y)->{b.x=x;b.y=y;});
            else {
                ui.fixedTap(v);
                if(b.group==2)v.setOnLongClickListener(view->{SkillDetail.show(ui,b);return true;});
            }
            ui.layer.addView(v,new FrameLayout.LayoutParams(width,height,Gravity.LEFT|Gravity.TOP));
            v.setTranslationX(b.x*(w-width));v.setTranslationY(b.y*(h-height));
        }
    }
    void tools(){
        LinearLayout row=new LinearLayout(ui.game);
        row.setGravity(Gravity.CENTER);row.setBackground(ui.shape(0xfa11212a,0xffb79859,14));
        tool(row,Deep.t("全部控件"),()->new PanelControls(ui).show());
        tool(row,Deep.t(brush==null?"格式刷":"停止刷样式"),()->{if(brush!=null){brush=null;ui.render();}else new KeyTools(this).source();});
        tool(row,Deep.t("＋ 新增"),this::addButton);
        tool(row,barBottom?Deep.t("工具栏上移"):Deep.t("工具栏下移"),()->{barBottom=!barBottom;ui.render();});
        tool(row,Deep.t("取消"),this::cancel);tool(row,Deep.t("保存"),this::save);
        ui.add(row,Gravity.CENTER_HORIZONTAL|(barBottom?Gravity.BOTTOM:Gravity.TOP),-2,-2,8);
    }
    void pickKey(){
        if(items.size()>=4096){ui.note(Deep.t("当前面板按键已满"));return;}
        ui.board=new Board(ui,(code,mods,text)->{
            if(code<0)return;
            Item item=new Item(Board.binding(code,mods),code,0,.5f,.5f);
            item.mods=mods;item.text=text;edit(null,item);
        });
    }
    void addButton(){
        if(items.size()>=4096){ui.note(Deep.t("当前面板按键已满"));return;}
        new KeyTools(this).add();
    }
    void keyList(int group,String title){
        ArrayList<Item> shown=new ArrayList<>();
        for(Item item:items)if(item.group==group)shown.add(item);
        if(shown.isEmpty()){
            if(group==0)addButton();
            else if(group==1)ui.movement.recoverCenter(true);
            else SkillBar.open(ui);
            return;
        }
        String[] rows=new String[shown.size()];
        for(int i=0;i<rows.length;i++){
            Item item=shown.get(i);
            String prefix=item.hidden?Deep.t("[已隐藏] "):!visible(item)||ui.prefs.getBoolean("hidden",false)?Deep.t("[未显示] "):"";
            rows[i]=prefix+item.label+"    "+Board.binding(item.code,item.mods);
        }
        new AlertDialog.Builder(ui.game).setTitle(title).setItems(rows,(d,i)->{
            Item item=shown.get(i);
            edit(item,new Item(item.pack()));
        }).setNegativeButton(Deep.t("关闭"),null).show();
    }
    void tool(LinearLayout row,String label,Runnable action){
        TextView v=ui.button(label,ui.unit,action);v.setAlpha(1);
        v.setTextColor(label.equals(Deep.t("保存"))?0xff92e1c4:0xffffdea6);
        int width=Math.min(Math.max(1,(w-ui.unit)/6),ui.unit*2);
        TouchOptions.fit(v,width,ui.unit,.29f);
        row.addView(v,width,ui.unit);
    }
    interface Change{void set(int n);}
    void slider(LinearLayout body,String name,int min,int max,int value,Change fn){
        String suffix=name.equals(Deep.t("连续移动间隔"))?" ms":(name.equals(Deep.t("边框粗细"))||name.equals(Deep.t("排列位置")))?"":"%";
        slider(body,name,min,max,value,suffix,fn);
    }
    SeekBar slider(LinearLayout body,String name,int min,int max,int value,String suffix,Change fn){
        LinearLayout row=new LinearLayout(ui.game);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView tag=new TextView(ui.game);tag.setText(name+"  "+value+suffix);row.addView(tag,ui.unit*3,-2);
        SeekBar s=new SeekBar(ui.game);s.setMax(max-min);s.setProgress(value-min);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar v,int i,boolean user){tag.setText(name+"  "+(i+min)+suffix);fn.set(i+min);}
            public void onStartTrackingTouch(SeekBar v){}
            public void onStopTrackingTouch(SeekBar v){}
        });
        row.addView(s,new LinearLayout.LayoutParams(0,ui.unit,1));body.addView(row);
        return s;
    }
    void position(LinearLayout body,float x,float y,Controls.Position update){
        TextView note=new TextView(ui.game);
        note.setText(Deep.t("在面板编辑画面中拖动调整位置"));
        body.addView(note);
    }
    void edit(Item original,Item draft){edit(original,draft,-1);}
    void edit(Item original,Item draft,int strip){
        int from=strip<0?-1:ui.strips.list.get(strip).keys.indexOf(original);
        edit(original,draft,strip,from,strip<0?0:from<0?ui.strips.list.get(strip).keys.size():from);
    }
    void edit(Item original,Item draft,int strip,int from,int place){
        int[] dest={place};
        LinearLayout body=new LinearLayout(ui.game);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(ui.unit/2,6,ui.unit/2,6);
        EditText name=new EditText(ui.game);name.setSingleLine(true);name.setHint(Deep.t("按钮文字"));name.setText(draft.label);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});name.setSelectAllOnFocus(true);body.addView(name);
        Button bind=new Button(ui.game);bind.setAllCaps(false);
        bind.setText(Deep.t("更换绑定    ")+draft.binding()+(draft.text?Deep.t("   · 字符"):""));body.addView(bind);
        Spinner groups=new Spinner(ui.game);
        groups.setAdapter(new ArrayAdapter<String>(ui.game,android.R.layout.simple_spinner_dropdown_item,new String[]{Deep.t("常驻按钮"),Deep.t("方向键组"),Deep.t("技能栏组")}));
        groups.setSelection(draft.group);
        CheckBox show=new CheckBox(ui.game);show.setText(Deep.t("显示此按键"));show.setChecked(!draft.hidden);
        show.setOnCheckedChangeListener((v,checked)->draft.hidden=!checked);body.addView(show);
        if(strip<0){
            body.addView(groups,-1,ui.unit);
            Button skill=new Button(ui.game);skill.setText(Deep.t("技能键"));
            skill.setOnClickListener(v->ui.icons.pick((code,mods)->{
                String label=name.getText().toString().trim();
                if(label.equals(draft.binding())||original==null&&label.equals(Deep.t("背包")))
                    name.setText(Board.binding(code,mods));
                draft.mouse=0;draft.code=code;draft.mods=mods;draft.text=false;
                bind.setText(Deep.t("更换绑定    ")+Board.binding(code,mods));
                groups.setSelection(2);
            }));
            body.addView(skill);
        }else{
            int count=ui.strips.list.get(strip).keys.size()+(from<0?1:0);
            if(count>1)slider(body,Deep.t("排列位置"),1,count,place+1,i->dest[0]=i-1);
        }
        slider(body,Deep.t("高度"),60,190,draft.size,i->draft.size=i);
        slider(body,Deep.t("宽度"),40,570,draft.width,i->draft.width=i);
        slider(body,Deep.t("不透明度"),12,100,draft.alpha,i->draft.alpha=i);
        if(strip<0)position(body,draft.x,draft.y,(x,y)->{draft.x=x;draft.y=y;});
        else{
            slider(body,Deep.t("键前留白"),0,100,Math.round(draft.x*100),v->draft.x=v/100f);
            slider(body,Deep.t("栏内垂直位置"),0,100,Math.round(draft.y*100),v->draft.y=v/100f);
        }
        slider(body,Deep.t("圆角"),0,50,draft.radius<0?ui.style.vals[5]:draft.radius,n->draft.radius=n);
        slider(body,Deep.t("边框粗细"),0,8,draft.stroke<0?ui.style.vals[4]:draft.stroke,n->draft.stroke=n);
        slider(body,Deep.t("文字大小"),60,160,draft.font<0?ui.style.vals[8]:draft.font,n->draft.font=n);
        ui.style.colors(body,draft.color,3,()->{});
        if(original!=null&&strip<0){
            Button duplicate=new Button(ui.game);duplicate.setText(Deep.t("复制按键"));
            body.addView(duplicate);
            duplicate.setTag("duplicate");
        }
        ScrollView scroll=new ScrollView(ui.game);scroll.addView(body);
        AlertDialog.Builder b=new AlertDialog.Builder(ui.game).setTitle(original==null?Deep.t("新增按钮"):Deep.t("编辑按钮")).setView(scroll)
            .setNegativeButton(Deep.t("取消"),null).setPositiveButton(Deep.t("应用"),(d,i)->{
                draft.label=name.getText().toString().trim();if(strip<0)draft.group=groups.getSelectedItemPosition();
                if(strip>=0){
                    ArrayList<Item> buttons=ui.strips.list.get(strip).keys;
                    if(from>=0)buttons.remove(from);buttons.add(dest[0],draft);
                    if(from<0){ui.strips.list.get(strip).show=true;ui.strips.reveal(strip);}
                    ui.strips.save();ui.render();if(from>=0)ui.strips.manage(strip);return;
                }
                if(original!=null)items.set(items.indexOf(original),draft);
                else if(items.size()>=4096){ui.note(Deep.t("当前面板按键已满"));return;}
                else items.add(draft);
                ui.render();
            });
        if(original!=null)b.setNeutralButton(Deep.t("恢复默认"),(d,i)->{
            int code=original.code,mods=original.mods,mouse=original.mouse,group=original.group;draft.label=original.label;
            boolean text=original.text;
            draft.x=.5f;draft.y=.5f;draft.width=100;draft.size=100;draft.alpha=83;
            draft.color=new int[]{-1,-1,-1};draft.radius=-1;draft.stroke=-1;draft.font=-1;draft.hidden=false;
            draft.code=code;draft.mods=mods;draft.mouse=mouse;draft.group=group;draft.text=text;
            if(strip>=0){ui.strips.list.get(strip).keys.set(from,draft);ui.strips.save();ui.render();ui.strips.manage(strip);}
            else {items.set(items.indexOf(original),draft);ui.render();}
        });
        if(original!=null)b.setNegativeButton(Deep.t("移除"),(d,i)->{
            if(strip>=0){ui.strips.list.get(strip).keys.remove(from);ui.strips.save();ui.render();ui.strips.manage(strip);}
            else{
                if(original.group==1)ui.prefs.edit().putBoolean("gridDefined",true).apply();
                items.remove(original);ui.render();
            }
        });
        AlertDialog dialog=b.create();
        View duplicate=body.findViewWithTag("duplicate");
        if(duplicate!=null)duplicate.setOnClickListener(v->{
            if(items.size()>=4096){ui.note(Deep.t("当前面板按键已满"));return;}
            draft.label=name.getText().toString().trim();if(strip<0)draft.group=groups.getSelectedItemPosition();
            draft.x=clamp(draft.x+(draft.x>.8f?-.1f:.1f));
            items.add(draft);dialog.dismiss();ui.render();
        });
        bind.setOnClickListener(v->{
            draft.label=name.getText().toString().trim();if(strip<0)draft.group=groups.getSelectedItemPosition();dialog.dismiss();
            ui.board=new Board(ui,(code,mods,text)->{
                if(code>=0){
                    if(draft.label.equals(draft.binding())||original==null&&draft.label.equals(Deep.t("背包")))
                        draft.label=Board.binding(code,mods);
                    draft.mouse=0;draft.code=code;draft.mods=mods;draft.text=text;
                }
                edit(original,draft,strip,from,dest[0]);
            });
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
    }
}
