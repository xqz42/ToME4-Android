from pathlib import Path
import subprocess as sp
base=Path('Build/menu-lang/stub')
src={
'android/content/Context':'''package android.content;
public abstract class Context {
 public static int MODE_PRIVATE=0;
 public abstract SharedPreferences getSharedPreferences(String name,int mode);
 public Context getResources(){return this;}
 public Context getConfiguration(){return this;}
 public Context getLocales(){return this;}
 public java.util.Locale get(int n){return java.util.Locale.getDefault();}
}''',
'android/content/SharedPreferences':'''package android.content;
public interface SharedPreferences {
 String getString(String k,String fallback);
 SharedPreferences edit();
 SharedPreferences putString(String k,String v);
 void apply();
}''',
'android/app/AlertDialog':'''package android.app;
import android.content.Context;
public class AlertDialog {
 public void dismiss(){}
 public interface Handler {void click(AlertDialog d,int index);}
 public static int choice;
 public static class Builder {
  public Builder(Context c){}
  public Builder setTitle(String s){return this;}
  public Builder setSingleChoiceItems(String[] labels,int i,Handler h){
   h.click(new AlertDialog(),choice); return this;
  }
  public Builder setNegativeButton(String label,Handler h){return this;}
  public void show(){}
 }
}''',
'org/tome/mobilelab/LanguageTest':'''package org.tome.mobilelab;
import android.content.*;
import android.app.AlertDialog;
import java.util.Locale;
public class LanguageTest extends Context implements SharedPreferences {
 private String value;
 public SharedPreferences getSharedPreferences(String n,int m){return this;}
 public String getString(String k,String fallback){return value==null?fallback:value;}
 public SharedPreferences edit(){return this;}
 public SharedPreferences putString(String k,String v){value=v;return this;}
 public void apply(){}
 void check(String guide,String title){
  MenuLanguage lang=new MenuLanguage(this);
  Deep.init(this);
  int col=guide.equals("controls")?0:guide.endsWith("_ja")?2:1;
  String[][] probes={
    {"导出完整备份","Export full backup","完全バックアップを出力"},
    {"筛选模组","Filter mods","MOD を絞り込む"},
    {"开发者模式","Developer mode","開発者モード"},
    {"删除资料片","Remove DLC","DLC を削除"},
    {"调整方向键","Adjust D-pad","方向キー設定"},
    {"排序方式","Sort by","並び順"},
    {"应用设置","App settings","アプリ設定"}
  };
  for(String[] row:probes)if(!Deep.t(row[0]).equals(row[col])||!lang.text(row[0]).equals(row[col]))throw new AssertionError(row[0]+" => "+Deep.t(row[0]));
  if(!lang.guideResource().equals(guide)||!lang.text("用户手册").equals(title))throw new AssertionError();
 }
 void select(int i){
  AlertDialog.choice=i;
  new MenuLanguage(this).choose(()->{});
 }
 public static void main(String[] args){
  LanguageTest t=new LanguageTest();
  Locale.setDefault(Locale.CHINA);t.check("controls","用户手册");
  Locale.setDefault(Locale.TAIWAN);t.check("controls","用户手册");
  Locale.setDefault(Locale.UK);t.check("controls_en","User guide");
  Locale.setDefault(new Locale("es","ES"));t.check("controls_en","User guide");
  Locale.setDefault(Locale.JAPAN);t.check("controls_ja","操作ガイド");
  Locale.setDefault(Locale.CHINA);
  t.select(3);t.check("controls_ja","操作ガイド");
  t.select(1);t.check("controls","用户手册");
  t.select(2);t.check("controls_en","User guide");
  t.select(0);t.check("controls","用户手册");
  Locale.setDefault(new Locale("es","MX"));t.check("controls_en","User guide");
  Locale.setDefault(Locale.FRANCE);t.check("controls_en","User guide");
  System.out.println("11 host language checks passed");
 }
}'''
}
paths=[]
for name,s in src.items():
 p=base/(name+'.java')
 p.parent.mkdir(parents=True,exist_ok=True)
 p.write_text(s,encoding='utf8')
 paths.append(str(p))
jdk=next(Path('Tools').glob('zulu*/bin'))
sp.run([str(jdk/'javac.exe'),'-encoding','UTF-8','-d',str(base),'TouchUI/MenuLanguage.java','TouchUI/Deep.java',*paths],check=True)
sp.run([str(jdk/'java.exe'),'-cp',str(base),'org.tome.mobilelab.LanguageTest'],check=True)
