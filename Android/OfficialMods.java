package org.tome.mobilelab;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;

/** Public te4.org catalog. Uses neither player cookies nor credentials. */
final class OfficialMods {
    static final String ORIGIN="https://te4.org";
    static final String LIST=ORIGIN+"/addons/tome";
    static final int MAX_FILE=256*1024*1024;
    private static final int MAX_PAGE=2*1024*1024;
    private static final Pattern FILE=Pattern.compile("/download-addon/[0-9]{1,12}/tome[-/]([a-zA-Z0-9_-]{1,96})");
    private static final Pattern ROW=Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr\\s*>");
    private static final Pattern CELL=Pattern.compile("(?is)<td\\b[^>]*>(.*?)</td\\s*>");
    private static final Pattern LINK=Pattern.compile("(?is)<a\\s+[^>]*?\\bhref\\s*=\\s*['\"]([^'\"<>]+)['\"][^>]*>(.*?)</a>");
    private static final Pattern ENTITY=Pattern.compile("&#(x[0-9A-Fa-f]{1,6}|[0-9]{1,7});");
    private static final Pattern TAG=Pattern.compile("<[^>]{0,1024}>");
    private static final Pattern MORE=Pattern.compile("(?i)class=['\"][^'\"]*\\bpager-next\\b");
    private static final Pattern VERSION=Pattern.compile("1\\.[0-7]\\.[0-9]+");
    static final class Entry {
        final String title,version,author,details,path,id;
        final long updated;
        final double rating;
        final long gameCode;
        Entry(String title,String version,String author,String details,String path,String id){
            this(title,version,author,details,path,id,-1,-1);
        }
        Entry(String title,String version,String author,String details,String path,String id,long updated,double rating){
            this.title=title;this.version=version;this.author=author;
            this.details=details;this.path=path;this.id=id;
            this.updated=updated;this.rating=rating;
            gameCode=ModInfo.versionCode(version);
        }
        String key(){return id.toLowerCase(Locale.ROOT);}
        boolean supported(){return VERSION.matcher(version).matches();}
    }
    static final class Page {
        final List<Entry> list=new ArrayList<>();
        int skipped;
        boolean more;
    }
    static boolean site(String address){
        if(address==null||address.length()>4096||address.indexOf('\\')>=0)return false;
        try{
            URI uri=new URI(address);
            return "https".equalsIgnoreCase(uri.getScheme())&&"te4.org".equalsIgnoreCase(uri.getRawAuthority())
                &&"te4.org".equalsIgnoreCase(uri.getHost())&&uri.getRawUserInfo()==null;
        }catch(URISyntaxException invalid){return false;}
    }
    static String fileId(String path){
        if(path==null)return null;
        Matcher m=FILE.matcher(path);
        return m.matches()?m.group(1):null;
    }
    static Entry fromLink(String address){
        if(!site(address)||!address.startsWith(ORIGIN+"/"))return null;
        String path=address.substring(ORIGIN.length()),id=fileId(path);
        return id==null?null:new Entry("tome-"+id+".teaa","","","",path,id);
    }
    static String query(String title,String tag,int page)throws IOException{
        if(title.length()>96||tag.length()>96||page<0||page>9999)throw new IOException(Deep.t("请缩短搜索内容"));
        return LIST+"?s="+URLEncoder.encode(title.trim(),"UTF-8")+"&tag="+
            URLEncoder.encode(tag.trim(),"UTF-8")+"&page="+page;
    }
    static String text(String html,int max){
        String s=TAG.matcher(html).replaceAll(" ").replace("&nbsp;"," ").replace("&quot;","\"")
            .replace("&apos;","'").replace("&lt;","<").replace("&gt;",">");
        Matcher m=ENTITY.matcher(s);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String number=m.group(1);
            int code=number.startsWith("x")?Integer.parseInt(number.substring(1),16):Integer.parseInt(number);
            String value=Character.isValidCodePoint(code)?new String(Character.toChars(code)):"";
            m.appendReplacement(out,Matcher.quoteReplacement(value));
        }
        s=m.appendTail(out).toString().replace("&amp;","&").replaceAll("[\\p{Cc}\\p{Cf}\\s]+"," ").trim();
        if(s.length()<=max)return s;
        int end=Character.isHighSurrogate(s.charAt(max-1))?max-1:max;
        return s.substring(0,end)+"…";
    }
    private static String text(String html){return text(html,170);}
    static Page parse(String html)throws IOException{
        if(html.length()>MAX_PAGE||!html.contains("addons/tome")||!html.contains("Search by title"))
            throw new IOException(Deep.t("官网返回了无法识别的页面，请稍后重试或打开官网"));
        Page result=new Page();
        long now=System.currentTimeMillis();
        Set<String> seen=new HashSet<>();
        Matcher rows=ROW.matcher(html);
        while(rows.find()&&result.list.size()<100){
            String row=rows.group(1);
            if(row.length()>32768)continue;
            String[] cells=new String[6];
            Matcher m=CELL.matcher(row);
            int count=0;
            while(count<cells.length&&m.find())cells[count++]=m.group(1);
            if(count<5)continue;
            Matcher title=LINK.matcher(cells[0]),link=LINK.matcher(cells[4]);
            if(!title.find()||!link.find())continue;
            String detail=title.group(1),path=link.group(1),id=fileId(path);
            String label=text(title.group(2));
            if(id==null||label.isEmpty()||!detail.matches("/games/addons/tome/[a-zA-Z0-9_-]{1,128}")||
               !text(link.group(2)).equalsIgnoreCase("tome-"+id+".teaa")){
                result.skipped++;
                continue;
            }
            if(!seen.add(path))continue;
            result.list.add(new Entry(label,text(cells[1]),text(cells[3]),detail,path,id,
                ModInfo.updated(text(cells[2]),now),ModInfo.rating(count>5?cells[5]:"")));
        }
        if(result.list.isEmpty()&&html.contains("data-downloadid-name=\""))
            throw new IOException(Deep.t("模组目录结构有变化，未找到可验证的下载地址"));
        result.more=MORE.matcher(html).find();
        return result;
    }

    // The generation also invalidates queued requests, including "load all"
    // callbacks left over from before a quick off/on transition.
    private static volatile long networkGeneration;
    private static final Set<Request> active=new HashSet<>();
    static boolean enabled(){return (networkGeneration&1L)!=0;}
    static synchronized void network(boolean allow){
        if(enabled()==allow)return;
        networkGeneration++;
        if(!allow)for(Request task:active)task.cancel();
    }
    interface Progress {void bytes(int count,int total);}
    static final class Request {
        private final long generation=networkGeneration;
        private volatile boolean cancelled;
        private volatile HttpsURLConnection current;
        private final long start=System.nanoTime();
        void cancel(){
            cancelled=true;
            HttpsURLConnection c=current;
            if(c!=null)new Thread(c::disconnect,"CancelModRequest").start();
        }
        boolean cancelled(){return cancelled||generation!=networkGeneration||!enabled();}
        private void check()throws IOException{
            if(cancelled())throw new InterruptedIOException(enabled()?Deep.t("已取消"):Deep.t("联网开关已关闭"));
            if(System.nanoTime()-start>240000000000L)throw new SocketTimeoutException(Deep.t("下载超时"));
        }
        private void copy(String url,OutputStream out,int limit,Progress progress)throws IOException{
            check();
            if(!site(url))throw new IOException(Deep.t("只接受 te4.org 安全连接"));
            HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
            try{
                synchronized(OfficialMods.class){check();current=c;active.add(this);}
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                c.setConnectTimeout(12000);c.setReadTimeout(20000);
                c.setRequestProperty("User-Agent","ToME-Mobile/0.05 Android");
                c.setRequestProperty("Accept-Encoding","identity");
                check();
                int code=c.getResponseCode();
                if(code!=200)throw new IOException("官网响应 "+code+Deep.t("，请稍后重试"));
                long length=c.getContentLengthLong();
                if(length>limit)throw new IOException(Deep.t("官网文件过大，已停止下载"));
                byte[] buf=new byte[32768];
                int size=0;
                try(InputStream in=c.getInputStream()){
                    for(int n;(n=in.read(buf))!=-1;){
                        check();
                        if((size+=n)>limit)throw new IOException(Deep.t("超过允许的下载大小"));
                        out.write(buf,0,n);
                        if(progress!=null)progress.bytes(size,(int)length);
                    }
                }
                check();
                if(size==0||length>=0&&size!=length)throw new IOException(Deep.t("下载不完整，请重试"));
            }finally{
                synchronized(OfficialMods.class){current=null;active.remove(this);}
                c.disconnect();
            }
        }
        ModInfo.Preview preview(Entry entry)throws IOException{
            if(!entry.details.matches("/games/addons/tome/[a-zA-Z0-9_-]{1,128}"))
                throw new IOException(Deep.t("官网详情地址异常"));
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            copy(ORIGIN+entry.details,out,MAX_PAGE,null);
            return ModInfo.parse(out.toString("UTF-8"),entry);
        }
        byte[] image(String url)throws IOException{
            if(!url.equals(ModInfo.picture(url)))throw new IOException(Deep.t("无效的图片地址"));
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            copy(url,out,3*1024*1024,null);
            return out.toByteArray();
        }
        Page search(String name,String tag,int page)throws IOException{
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            copy(query(name,tag,page),out,MAX_PAGE,null);
            return parse(new String(out.toByteArray(),StandardCharsets.UTF_8));
        }
        void download(Entry e,File file,Progress progress)throws IOException{
            if(!e.id.equals(fileId(e.path)))throw new IOException(Deep.t("下载地址无效"));
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
                copy(ORIGIN+e.path,out,MAX_FILE,progress);
            }
            try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
                if(in.readInt()!=0x504b0304)throw new IOException(Deep.t("下载结果不是有效的 TEAA 文件"));
            }
        }
    }
}
