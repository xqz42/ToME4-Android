package org.tome.mobilelab;

import android.app.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class ModFilters {
    private static final String[] RANGES={"全部日期","近 7 天","近 30 天","近 90 天","近一年","近三年","自定义日期"};
    private static final int CUSTOM=RANGES.length-1;
    private final SimpleDateFormat date=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
    private int order,range,score,history,version;
    private String author="";
    int order(){return order;}
    void sortDialog(Game game,Runnable update){
        String[] labels=new String[ModInfo.MENU.length];
        int checked=0;
        for(int i=0;i<labels.length;i++){
            labels[i]=Deep.t(ModInfo.ORDER[ModInfo.MENU[i]]);
            if(order==ModInfo.MENU[i])checked=i;
        }
        new AlertDialog.Builder(game).setTitle(Deep.t("排序方式"))
            .setSingleChoiceItems(labels,checked,(d,n)->{order=ModInfo.MENU[n];d.dismiss();update.run();})
            .setNegativeButton(Deep.t("取消"),null).show();
    }
    boolean applied(){return range!=0||score!=0||history!=0||version!=0||!author.isEmpty();}
    private long start,end;

    static String score(OfficialMods.Entry mod){
        return mod.rating<0?Deep.t("暂无评分"):String.format(Locale.ROOT,"★ %.1f",mod.rating);
    }
    String stamp(OfficialMods.Entry mod){
        return mod.updated<0?Deep.t("更新日期未知"):Deep.t("约 ")+date.format(new Date(mod.updated));
    }
    String label(){
        return Deep.t(ModInfo.ORDER[order])+"   ·   "+(range==CUSTOM?
            date.format(new Date(start))+Deep.t(" 至 ")+date.format(new Date(end)):Deep.t(RANGES[range]))+
            (score!=0?"   ·   "+Deep.t(ModInfo.SCORES[score]):"")+(version!=0||history!=0||!author.isEmpty()?Deep.t("   ·   已筛选"):"");
    }
    private static Calendar day(long time){
        Calendar c=Calendar.getInstance();
        c.setTimeInMillis(time);
        c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);
        c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);return c;
    }
    List<OfficialMods.Entry> select(Collection<OfficialMods.Entry> all,ContentStore store){
        Calendar c=day(System.currentTimeMillis());
        long from=0,until=0;
        if(range==CUSTOM){
            from=start;
            c=day(end);c.add(Calendar.DAY_OF_MONTH,1);until=c.getTimeInMillis();
        }else if(range>0){
            if(range>=4)c.add(Calendar.YEAR,range==4?-1:-3);
            else c.add(Calendar.DAY_OF_MONTH,1-new int[]{0,7,30,90}[range]);
            from=c.getTimeInMillis();
        }
        return ModInfo.select(all,order,from,until,score,history,version,author,new ModInfo.History(){
            public int downloads(String id){return store.downloads(id);}
            public int imported(String id){return store.value("mod.",id).isEmpty()?0:store.enabled(id)?1:2;}
        });
    }
    private Spinner spinner(LinearLayout layout,String[] choices,int selected){
        choices=choices.clone();
        for(int i=0;i<choices.length;i++)choices[i]=Deep.t(choices[i]);
        Spinner s=new Spinner(layout.getContext(),Spinner.MODE_DIALOG);
        ArrayAdapter<String> a=new ArrayAdapter<>(layout.getContext(),android.R.layout.simple_spinner_item,choices);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);s.setSelection(selected);
        layout.addView(s,new LinearLayout.LayoutParams(0,-2,1));return s;
    }
    private void choose(Game game,Button b,long[] dates,int index,Spinner ranges){
        Calendar current=day(dates[index]);
        DatePickerDialog dialog=new DatePickerDialog(game,(v,y,m,d)->{
            current.set(y,m,d);
            dates[index]=current.getTimeInMillis();
            b.setText(date.format(current.getTime()));ranges.setSelection(CUSTOM);
        },current.get(Calendar.YEAR),current.get(Calendar.MONTH),current.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }
    void show(Game game,Runnable update){
        LinearLayout form=new LinearLayout(game);form.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(game.getResources().getDisplayMetrics().density*16);
        form.setPadding(pad,pad/2,pad,pad/2);
        LinearLayout top=new LinearLayout(game);form.addView(top);
        Spinner ranges=spinner(top,RANGES,range);
        ranges.setPrompt(Deep.t("更新日期"));
        Spinner scores=spinner(top,ModInfo.SCORES,score);scores.setPrompt(Deep.t("评分"));
        LinearLayout extra=new LinearLayout(game);form.addView(extra);
        Spinner local=spinner(extra,ModInfo.LOCAL,history);local.setPrompt(Deep.t("下载与导入记录"));
        Spinner versions=spinner(extra,ModInfo.VERSIONS,version);versions.setPrompt(Deep.t("适用游戏版本"));
        EditText name=new EditText(game);name.setText(author);name.setSingleLine();name.setHint(Deep.t("作者关键词"));
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        form.addView(name,new LinearLayout.LayoutParams(-1,-2));
        Calendar c=day(System.currentTimeMillis());
        long[] dates={0,end==0?c.getTimeInMillis():end};
        c.add(Calendar.DAY_OF_MONTH,-29);
        dates[0]=start==0?c.getTimeInMillis():start;
        LinearLayout pair=new LinearLayout(game);form.addView(pair);
        for(int i=0;i<2;i++){
            final int n=i;
            if(i>0){TextView to=new TextView(game);to.setText(Deep.t(" 至 "));pair.addView(to);}
            Button b=new Button(game);b.setText(date.format(new Date(dates[n])));
            b.setContentDescription(n==0?Deep.t("开始日期"):Deep.t("结束日期"));
            b.setOnClickListener(v->choose(game,b,dates,n,ranges));
            pair.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        }
        TextView note=new TextView(game);
        note.setText(Deep.t("点日期可选择起止两天，目录按官网相对更新时间估算。条件可组合，作用于已载入结果。官网目录未提供总下载量，本机只统计下载并校验成功的次数。"));
        form.addView(note);
        ScrollView scroll=new ScrollView(game);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(game).setTitle(Deep.t("筛选模组")).setView(scroll)
            .setNegativeButton(Deep.t("取消"),null)
            .setNeutralButton(Deep.t("重置"),(d,n)->{range=score=history=version=0;author="";start=end=0;update.run();})
            .setPositiveButton(Deep.t("应用"),null).create();
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(ranges.getSelectedItemPosition()==CUSTOM&&dates[0]>dates[1]){
                note.setText(Deep.t("开始日期不能晚于结束日期，请重新选择。"));return;
            }
            range=ranges.getSelectedItemPosition();
            score=scores.getSelectedItemPosition();history=local.getSelectedItemPosition();
            version=versions.getSelectedItemPosition();author=name.getText().toString().trim();
            start=dates[0];end=dates[1];dialog.dismiss();update.run();
        });
    }
}
