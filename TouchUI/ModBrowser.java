package org.tome.mobilelab;

import android.app.AlertDialog;
import android.graphics.Color;
import android.text.InputFilter;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/** A single cancellable public query per dialog. No requests during game startup. */
final class ModBrowser {
    private final Game game;
    private final ContentMenu menu;
    private final ContentStore store;
    private final AlertDialog dialog;
    private final EditText term,tag;
    private final TextView status;
    private final ListView list;
    private final Button next,all,search;
    private final Button filter,sort;
    private final boolean compact;
    private final Map<String,OfficialMods.Entry> entries=new LinkedHashMap<>();
    private final ModFilters filters=new ModFilters();
    private boolean more,draining;
    private int skipped;
    private int page;
    private String title="",category="";
    private OfficialMods.Request loading;

    ModBrowser(Game game,ContentMenu menu,ContentStore store){
        this(game,menu,store,"");
    }
    ModBrowser(Game game,ContentMenu menu,ContentStore store,String query){
        this.game=game;this.menu=menu;this.store=store;
        LinearLayout content=new LinearLayout(game);
        content.setOrientation(LinearLayout.VERTICAL);
        int width=Math.min(dp(850),game.getResources().getDisplayMetrics().widthPixels*96/100);
        compact=width<dp(685);
        content.setPadding(dp(7),dp(4),dp(7),dp(3));
        LinearLayout inputs=row(content);
        term=field(inputs,compact?Deep.t("名称"):Deep.t("模组名称"),1.85f);
        term.setText(query);
        tag=field(inputs,Deep.t("标签"),1.18f);
        search=button(inputs,Deep.t("搜索"),()->refresh());
        sort=button(inputs,Deep.t("排序"),()->filters.sortDialog(game,()->render(false)));
        filter=button(inputs,Deep.t("筛选"),()->filters.show(game,()->render(false)));
        next=button(inputs,compact?Deep.t("更多"):Deep.t("加载更多"),this::load);
        next.setContentDescription(Deep.t("加载更多"));
        all=button(inputs,compact?Deep.t("全部"):Deep.t("加载全部"),this::toggleAll);
        button(inputs,Deep.t("官网"),()->OfficialSite.open(game,"/addons/tome"));
        button(inputs,Deep.t("关闭"),this::dismiss);
        highlight();
        list=new ListView(game);
        content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        status=new TextView(game);
        status.setGravity(Gravity.CENTER);status.setTextSize(13);
        status.setPadding(dp(4),dp(4),dp(4),dp(4));
        status.setTextColor(0xffd9be8d);
        content.addView(status,new LinearLayout.LayoutParams(-1,-2));
        dialog=new AlertDialog.Builder(game).setView(content).create();
        dialog.setOnDismissListener(d->{draining=false;if(loading!=null)loading.cancel();loading=null;});
        dialog.show();
        Window window=dialog.getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|
                                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        android.util.DisplayMetrics screen=game.getResources().getDisplayMetrics();
        window.setLayout(width,screen.heightPixels*94/100);
        refresh();
    }
    private void dismiss(){dialog.dismiss();}
    private void highlight(){
        filter.setTextColor(filters.applied()?0xffffd98a:Color.WHITE);
        filter.setContentDescription(filters.applied()?Deep.t("筛选 · 已应用"):Deep.t("筛选"));
        sort.setContentDescription(Deep.t("排序 · ")+Deep.t(ModInfo.ORDER[filters.order()]));
        sort.setTextColor(filters.order()==0?Color.WHITE:0xffffd98a);
    }
    private int dp(int n){return Math.round(n*game.getResources().getDisplayMetrics().density);}
    private LinearLayout row(LinearLayout parent){
        LinearLayout r=new LinearLayout(game);r.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
    }
    private Button button(LinearLayout parent,String text,Runnable action){
        Button b=new Button(game);b.setText(text);b.setSingleLine(true);b.setTextSize(compact?13:14);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);
        b.setOnClickListener(v->action.run());
        parent.addView(b,new LinearLayout.LayoutParams(0,dp(48),text.length()>2?1.52f:1f));return b;
    }
    private EditText field(LinearLayout row,String hint,float weight){
        EditText f=new EditText(game);f.setSingleLine(true);f.setTextSize(compact?14:15);f.setHint(hint);
        f.setMinWidth(0);f.setMinimumWidth(0);f.setHorizontallyScrolling(true);
        f.setFilters(new InputFilter[]{new InputFilter.LengthFilter(96)});
        f.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        f.setOnEditorActionListener((v,key,e)->{submit();return true;});
        row.addView(f,new LinearLayout.LayoutParams(0,-2,weight));return f;
    }
    private void submit(){search.performClick();}
    private void refresh(){
        if(loading!=null)loading.cancel();
        draining=false;page=0;skipped=0;more=true;
        entries.clear();list.setAdapter(new ArrayAdapter<String>(game,android.R.layout.simple_list_item_1));
        title=term.getText().toString().trim();
        category=tag.getText().toString().trim();
        InputMethodManager ime=(InputMethodManager)game.getSystemService(Game.INPUT_METHOD_SERVICE);
        if(ime!=null)ime.hideSoftInputFromWindow(term.getWindowToken(),0);
        load();
    }
    private void toggleAll(){
        if(draining){
            draining=false;
            if(loading!=null)loading.cancel();
            loading=null;render(true);
        }else if(more&&loading==null){
            new AlertDialog.Builder(game).setTitle(Deep.t("继续加载后面的所有结果？"))
                .setMessage(Deep.t("按官网顺序逐页读取，只获取目录。排序和日期筛选将应用到合并后的结果。可以随时停止，已载入的内容会保留。"))
                .setNegativeButton(Deep.t("取消"),null)
                .setPositiveButton(Deep.t("继续加载"),(d,n)->{draining=true;load();}).show();
        }
    }
    private void controls(){
        next.setEnabled(loading==null&&more&&!draining);
        all.setEnabled(draining||loading==null&&more);
        all.setText(compact?(draining?Deep.t("停止"):Deep.t("全部")):(draining?Deep.t("停止加载"):Deep.t("加载全部")));
        all.setContentDescription(draining?Deep.t("停止加载"):Deep.t("加载全部"));
    }
    private void load(){
        if(!dialog.isShowing()||!more)return;
        final int number=page;
        final String q=title,t=category;
        OfficialMods.Request task=new OfficialMods.Request();loading=task;
        controls();
        status.setText(Deep.t("正在读取 te4.org 第 ")+(page+1)+Deep.t(" 页    ·    已载入 ")+entries.size()+Deep.t(" 项"));
        new Thread(()->{
            try{
                OfficialMods.Page result=task.search(q,t,number);
                game.runOnUiThread(()->{
                    if(!active(task))return;
                    loading=null;
                    int previous=entries.size();
                    for(OfficialMods.Entry mod:result.list)entries.put(mod.path,mod);
                    skipped+=result.skipped;
                    boolean repeated=previous==entries.size()&&result.more&&result.skipped==0;
                    page++;more=result.more&&!repeated;
                    if(!more)draining=false;
                    if(!draining||page%5==0)render(number>0);
                    if(repeated)status.setText(Deep.t("官网重复返回同一页，已停止。本次载入 ")+entries.size()+Deep.t(" 项。"));
                    if(draining){
                        status.setText(Deep.t("已载入 ")+entries.size()+Deep.t(" 项    ·    正在逐页读取剩余目录…"));
                        list.postDelayed(()->{if(draining&&page==number+1&&loading==null)load();},550);
                    }
                });
            }catch(Exception failure){
                game.runOnUiThread(()->{
                    if(!active(task))return;
                    loading=null;draining=false;render(true);
                    status.setText(ContentMenu.problem(failure)+(page==0?Deep.t("。点搜索重试。"):Deep.t("。结果已保留，点加载更多重试。")));
                });
            }
        },"Te4Catalog").start();
    }
    private boolean active(OfficialMods.Request task){
        return loading==task&&!task.cancelled()&&dialog.isShowing()&&!game.isDestroyed()&&!game.isFinishing();
    }
    private void render(boolean preserve){
        highlight();
        controls();
        List<OfficialMods.Entry> visible=filters.select(entries.values(),store);
        String state=visible.isEmpty()?Deep.t("无符合项"):visible.size()+Deep.t(" 项");
        status.setText(filters.label()+"   ·   "+state+" / "+(more?Deep.t("已载入 "):Deep.t("全部 "))+entries.size()+
                (skipped==0?"":Deep.t("   ·   另有 ")+skipped+Deep.t(" 项格式不支持"))+
                (visible.isEmpty()&&more?Deep.t("，请加载更多或重设日期"):""));
        int first=list.getFirstVisiblePosition();
        int top=list.getChildCount()==0?0:list.getChildAt(0).getTop();
        list.setAdapter(new ArrayAdapter<OfficialMods.Entry>(game,android.R.layout.simple_list_item_1,visible){
            @Override public View getView(int i,View recycled,ViewGroup parent){
                TextView v=recycled instanceof TextView?(TextView)recycled:new TextView(game);
                OfficialMods.Entry mod=getItem(i);
                boolean exists=!store.value("mod.",mod.key()).isEmpty();
                String title=mod.title+(exists?(store.enabled(mod.key())?Deep.t("  ·  已导入"):Deep.t("  ·  已停用")):"");
                int count=store.downloads(mod.key());
                String info="ToME "+mod.version+"   ·   "+filters.stamp(mod)+"   ·   "+ModFilters.score(mod)+
                    (count>0?Deep.t("   ·   本机下载 ")+count+Deep.t(" 次"):"")+"   ·   "+mod.author;
                android.text.SpannableString label=new android.text.SpannableString(title+"\n"+info);
                int from=title.length()+1;
                label.setSpan(new android.text.style.ForegroundColorSpan(0xffaccbd4),from,label.length(),0);
                label.setSpan(new android.text.style.RelativeSizeSpan(.82f),from,label.length(),0);
                v.setText(label);v.setTextSize(16);v.setSingleLine(false);v.setMaxLines(3);
                v.setTextColor(Color.WHITE);v.setPadding(dp(8),dp(8),dp(8),dp(8));
                v.setGravity(Gravity.CENTER_VERTICAL);return v;
            }
        });
        list.setOnItemClickListener((p,v,i,id)->{
            if(i>=0&&i<visible.size())new ModPreview(game,menu,visible.get(i),this::dismiss);
        });
        if(preserve&&first>=0&&first<visible.size())list.setSelectionFromTop(first,top);
    }
}
