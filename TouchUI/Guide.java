package org.tome.mobilelab;
import android.app.AlertDialog;
import android.widget.TextView;
import android.view.View;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.io.*;

final class Guide {
    static void show(Game game){
        MenuLanguage lang=new MenuLanguage(game);
        int id=game.getResources().getIdentifier(lang.guideResource(),"raw",game.getPackageName());
        StringBuilder text=new StringBuilder();
        String title=lang.text("用户手册");
        ArrayList<String> chapters=new ArrayList<>();
        ArrayList<Integer> starts=new ArrayList<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(game.getResources().openRawResource(id),"UTF-8"))){
            for(String line;(line=r.readLine())!=null;){
                if(line.startsWith("## 验证"))break;
                if(line.startsWith("# 触控操作 · "))continue;
                else if(line.startsWith("## ")){
                    chapters.add(line.substring(3));
                    starts.add(text.length());
                    text.append("【").append(line.substring(3)).append("】\n");
                }else text.append(line).append('\n');
            }
        }catch(IOException e){text.append(e.getMessage());}
        int gap=Math.round(game.getResources().getDisplayMetrics().density*20);
        ScrollView scroll=new ScrollView(game);
        TextView body=new TextView(game);
        body.setText(text.toString());
        body.setLineSpacing(0,1.14f);
        body.setTextSize(16);
        scroll.setPadding(gap,0,gap,0);
        scroll.addView(body);
        AlertDialog guide=new AlertDialog.Builder(game).setTitle(title).setView(scroll)
            .setPositiveButton(lang.text("关闭"),null).setNeutralButton(lang.text("目录"),null).show();
        View index=guide.getButton(AlertDialog.BUTTON_NEUTRAL);
        index.setEnabled(!chapters.isEmpty());
        index.setOnClickListener(v->new AlertDialog.Builder(game).setTitle(lang.text("手册目录"))
            .setItems(chapters.toArray(new String[0]),(d,i)->body.post(()->{
                android.text.Layout layout=body.getLayout();
                if(layout!=null)scroll.scrollTo(0,layout.getLineTop(layout.getLineForOffset(starts.get(i))));
            })).setNegativeButton(lang.text("返回"),null).show());
    }
}
