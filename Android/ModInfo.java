package org.tome.mobilelab;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Extract only public text and first-party images. No HTML is executed. */
final class ModInfo {
    static final long DAY=86400000L;
    static final String[] ORDER={"最近更新","最早更新","评分从高到低","名称 A–Z","本机下载次数从多到少","作者 A–Z",
        "评分从低到高","名称 Z–A","本机下载次数从少到多","作者 Z–A","游戏版本从新到旧","游戏版本从旧到新",
        "已导入优先","未导入优先","官网顺序"};
    static final int[] MENU={0,1,2,6,3,7,10,11,4,8,5,9,12,13,14};
    static long versionCode(String version){
        if(!version.matches("[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,4}"))return -1;
        long n=0;
        for(String s:version.split("\\."))n=n*10000+Integer.parseInt(s);
        return n;
    }
    static final String[] SCORES={"不限评分","4.5 分及以上","4 分及以上","3 分及以上","仅有评分","暂无评分"};
    static final String[] LOCAL={"全部模组","本机下载过","本机未下载","已导入","未导入","仅已停用"};
    static final String[] VERSIONS={"全部游戏版本","仅 1.7.6","仅 1.7 系列","仅 1.6 及更早"};
    private static final Pattern TIME=Pattern.compile("(\\d{1,4}) (years?|months?|weeks?|days?|hours?|minutes?|mins?|seconds?|secs?)");
    private static final Pattern SCORE=Pattern.compile("(?i)<span class=\"on\">([0-5](?:\\.\\d{1,9})?)</span>");
    private static final Pattern VOTES=Pattern.compile("(?i)\\(\\s*(\\d{1,8})\\s+votes?\\s*\\)");
    private static final Pattern PIC=Pattern.compile("(?i)<img\\b[^>]{0,1536}?\\ssrc=[\"']([^\"']{1,1024})[\"']");
    private static final Pattern CHANGED=Pattern.compile("(?i)views-field-changed[\"']>\\s*(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2})");
    private static final Pattern HEADING=Pattern.compile("(?is)^\\s*<h2\\b[^>]*>.*?</h2>");
    private static final Pattern CODE=Pattern.compile("(?is)<(script|style)\\b[^>]*>.*?</\\1\\s*>|<!--.*?-->");
    static long updated(String raw,long now){
        // Drupal displays a rounded age (e.g. "4 years 18 weeks ago"), not a timestamp.
        String s=raw.toLowerCase(Locale.ROOT);
        if(s.equals("just now")||s.equals("now"))return now;
        if(!s.endsWith(" ago"))return -1;
        s=s.substring(0,s.length()-4);
        Matcher m=TIME.matcher(s);
        long seconds=0;
        int end=0;
        while(m.find()){
            if(!s.substring(end,m.start()).trim().isEmpty())return -1;
            String unit=m.group(2);
            long n=Integer.parseInt(m.group(1));
            seconds+=n*(unit.startsWith("y")?31536000:unit.startsWith("mo")?2592000:
                unit.startsWith("w")?604800:unit.startsWith("d")?86400:
                unit.startsWith("h")?3600:unit.startsWith("mi")?60:1);
            end=m.end();
        }
        return end>0&&end==s.length()&&seconds<=100L*365*86400?now-1000L*seconds:-1;
    }
    static double rating(String html){
        Matcher m=SCORE.matcher(html);
        if(!m.find())return -1;
        double d=Double.parseDouble(m.group(1));
        return d<=5?d:-1;
    }
    interface History{
        int downloads(String id);
        int imported(String id); // 0 missing, 1 imported, 2 disabled
    }
    static List<OfficialMods.Entry> select(Collection<OfficialMods.Entry> all,int order,long after,long before,
            int score,int local,int version,String author,History history){
        List<OfficialMods.Entry> shown=new ArrayList<>();
        String match=author.trim().toLowerCase(Locale.ROOT);
        for(OfficialMods.Entry e:all){
            if((after!=0||before!=0)&&(e.updated<0||e.updated<after||before!=0&&e.updated>=before))continue;
            if(score==1&&e.rating<4.5||score==2&&e.rating<4||score==3&&e.rating<3||
               score==4&&e.rating<0||score==5&&e.rating>=0)continue;
            if(local==1&&history.downloads(e.key())==0||local==2&&history.downloads(e.key())>0||
               local==3&&history.imported(e.key())==0||local==4&&history.imported(e.key())!=0||
               local==5&&history.imported(e.key())!=2)continue;
            if(version==1&&!e.version.equals("1.7.6")||version==2&&!e.version.startsWith("1.7.")||
               version==3&&(!e.supported()||e.version.startsWith("1.7.")))continue;
            if(!match.isEmpty()&&!e.author.toLowerCase(Locale.ROOT).contains(match))continue;
            shown.add(e);
        }
        if(order==14)return shown;
        final java.text.Collator names=java.text.Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
        names.setStrength(java.text.Collator.SECONDARY);
        Collections.sort(shown,(a,b)->{
            if(order==3||order==7)return order==3?names.compare(a.title,b.title):names.compare(b.title,a.title);
            if(order==5||order==9)return order==5?names.compare(a.author,b.author):names.compare(b.author,a.author);
            if(order==4||order==8){
                int c=Integer.compare(history.downloads(b.key()),history.downloads(a.key()));
                if(c!=0)return order==4?c:-c;
            }
            if(order==2||order==6){
                int c=Double.compare(b.rating,a.rating);
                if(c!=0)return order==2||a.rating<0||b.rating<0?c:-c;
            }
            if(order==10||order==11){
                int c=Long.compare(b.gameCode,a.gameCode);
                if(c!=0)return order==10||a.gameCode<0||b.gameCode<0?c:-c;
            }
            if(order==12||order==13){
                int c=Boolean.compare(history.imported(b.key())!=0,history.imported(a.key())!=0);
                if(c!=0)return order==12?c:-c;
            }
            if(a.updated<0||b.updated<0)return Long.compare(b.updated,a.updated);
            return order==1?Long.compare(a.updated,b.updated):Long.compare(b.updated,a.updated);
        });
        return shown;
    }
    static final class Preview {
        final String intro,picture,changed;
        final int votes;
        Preview(String intro,String picture,String changed,int votes){
            this.intro=intro;this.picture=picture;this.changed=changed;this.votes=votes;
        }
    }
    static String picture(String src){
        if(src.startsWith("/"))src=OfficialMods.ORIGIN+src;
        src=src.replace("&amp;","&");
        if(!OfficialMods.site(src)||src.contains("..")||src.indexOf('%')>=0)return "";
        return src.matches("(?i)https://te4\\.org/sites/(?:default|te4\\.org)/files/[\\w./-]+\\.(?:png|jpe?g|webp)(?:\\?[\\w=&-]{1,160})?")?src:"";
    }
    static Preview parse(String html,OfficialMods.Entry entry)throws IOException{
        int section=html.indexOf("<div id=\"content\">");
        int node=html.indexOf("class=\"node ",section);
        String marker="<div class=\"content\">";
        int start=html.indexOf(marker,node);
        if(section<0||node<section||node>section+300||start<node)
            throw new IOException(Deep.t("官网暂无可用简介"));
        start+=marker.length();
        int end=Math.min(start+65536,html.length());
        for(String stop:new String[]{"See addon usage in the","<div class=\"fivestar","<div class=\"view ","<div id=\"comments\"","<div class=\"links","</div>"}){
            int pos=html.indexOf(stop,start);
            if(pos>=0)end=Math.min(end,pos);
        }
        String body=CODE.matcher(html.substring(start,end)).replaceAll(" ");
        body=HEADING.matcher(body).replaceFirst("");
        String intro=OfficialMods.text(body,460);
        Matcher pics=PIC.matcher(body);
        String picture="";
        while(picture.isEmpty()&&pics.find())picture=picture(pics.group(1));
        String date="";
        int file=html.indexOf("href=\""+entry.path.replace("/tome/","/tome-")+"\"",start);
        if(file>0){
            int row=html.lastIndexOf("<tr",file);
            if(row>=start&&file-row<8192){
                Matcher m=CHANGED.matcher(html.substring(row,file));
                if(m.find())date=m.group(1);
            }
        }
        int rating=html.indexOf("class=\"fivestar-static-form-item\"",end);
        int votes=-1;
        if(rating>=0){
            Matcher m=VOTES.matcher(OfficialMods.text(html.substring(rating,Math.min(rating+2200,html.length())),600));
            if(m.find())votes=Integer.parseInt(m.group(1));
        }
        return new Preview(intro,picture,date,votes);
    }
}
