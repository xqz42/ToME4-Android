package org.tome.mobilelab;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.ByteArrayInputStream;

/** Private HTTPS view. The site owns the form, sign-in and session.
 * No JavaScript bridge, password extraction, file picker or Lua access. */
public final class OfficialSite extends Activity {
    static final int PICK=723;
    private WebView web;
    private String first;
    private TextView status;
    private boolean failed;

    static void open(Game game,String path){
        if(!ProfileLink.requireNetwork(game))return;
        game.startActivityForResult(new Intent(game,OfficialSite.class).putExtra("path",path),PICK);
    }
    static void details(Game game,OfficialMods.Entry entry){
        if(!ProfileLink.requireNetwork(game))return;
        Intent i=new Intent(game,OfficialSite.class).putExtra("path",entry.details);
        if(entry.supported())i.putExtra("catalogFile",OfficialMods.ORIGIN+entry.path);
        game.startActivityForResult(i,PICK);
    }
    private Button button(LinearLayout row,String text,Runnable action){
        Button b=new Button(this);b.setText(text);
        b.setMinWidth(0);b.setMinimumWidth(0);
        b.setOnClickListener(v->action.run());row.addView(b);return b;
    }
    private void outside(){
        if(!ProfileLink.requireNetwork(this))return;
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(first)));}
        catch(ActivityNotFoundException missing){status.setText(Deep.t("没有可用的系统浏览器"));}
    }
    private void visit(String url){
        if(!ProfileLink.requireNetwork(this))return;
        if(web==null){outside();return;}
        if(OfficialMods.site(url)){failed=false;web.loadUrl(url);}
    }
    private void deny(){
        status.setText(Deep.t("此处只打开 te4.org 安全页面"));
    }
    private void offer(String url){
        OfficialMods.Entry entry=OfficialMods.fromLink(url);
        if(entry==null){status.setText(Deep.t("仅支持官网的 ToME 模组文件"));return;}
        setResult(RESULT_OK,new Intent().putExtra("download",url));finish();
    }
    private void logout(){
        if(web==null)return;
        new AlertDialog.Builder(this).setTitle(Deep.t("清除此应用的官网登录状态？"))
            .setMessage(Deep.t("会清除本应用内的网页 Cookie。系统浏览器、游戏角色和已安装模组不受影响。"))
            .setNegativeButton(Deep.t("取消"),null)
            .setPositiveButton(Deep.t("清除"),(d,i)->{
                web.stopLoading();web.loadUrl("about:blank");web.clearCache(true);web.clearHistory();
                CookieManager.getInstance().removeAllCookies(ok->{
                    CookieManager.getInstance().flush();
                    if(!isDestroyed()&&!isFinishing())finish();
                });
            }).show();
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(!OfficialMods.enabled()){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        String path=getIntent().getStringExtra("path");
        if(path==null||!path.matches("/(?:user/login|user/register|addons/tome|games/addons/tome/[A-Za-z0-9_-]{1,128})")){
            finish();return;
        }
        first=OfficialMods.ORIGIN+path;
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(0xff102431);
        button(row,Deep.t("返回游戏"),this::finish);
        status=new TextView(this);status.setTextColor(0xffffdf9f);
        status.setText("https://te4.org");status.setTextSize(14);status.setMaxLines(2);
        row.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        String initialFile=getIntent().getStringExtra("catalogFile");
        Button download=button(row,Deep.t("下载此版"),()->{
            if(web!=null&&first.equals(web.getUrl()))offer(initialFile);
        });
        download.setVisibility(View.GONE);
        button(row,Deep.t("账号首页"),()->visit(OfficialMods.ORIGIN+"/user"));
        button(row,Deep.t("官网模组"),()->visit(OfficialMods.LIST));
        button(row,Deep.t("清除登录"),this::logout);
        button(row,Deep.t("浏览器"),this::outside);
        layout.addView(row);
        if(path.startsWith("/user/")){
            TextView note=new TextView(this);
            note.setText(Deep.t("  官方网站账号  ·  登录由 te4.org 处理。网页会话独立于游戏角色、聊天和成就。"));
            note.setPadding(10,6,10,6);note.setTextSize(13);layout.addView(note);
        }
        setContentView(layout);
        try{web=new WebView(this);}
        catch(RuntimeException unavailable){
            status.setText(Deep.t("网页组件不可用"));
            button(layout,Deep.t("使用系统浏览器打开官网"),this::outside);return;
        }
        layout.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        WebSettings cfg=web.getSettings();
        cfg.setAllowFileAccess(false);cfg.setAllowContentAccess(false);
        cfg.setAllowFileAccessFromFileURLs(false);cfg.setAllowUniversalAccessFromFileURLs(false);
        cfg.setJavaScriptEnabled(false);cfg.setDomStorageEnabled(false);cfg.setSaveFormData(false);
        cfg.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        cfg.setBuiltInZoomControls(true);cfg.setDisplayZoomControls(false);
        cfg.setUseWideViewPort(true);cfg.setLoadWithOverviewMode(true);
        cfg.setCacheMode(WebSettings.LOAD_NO_CACHE);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setDownloadListener((url,agent,disposition,type,length)->offer(url));
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                String url=r.getUrl().toString();
                if(!OfficialMods.site(url)){deny();return true;}
                if(r.isForMainFrame()&&OfficialMods.fromLink(url)!=null){offer(url);return true;}
                return false;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                if(OfficialMods.enabled()&&OfficialMods.site(r.getUrl().toString())&&
                   ("GET".equals(r.getMethod())||"HEAD".equals(r.getMethod())||
                    "POST".equals(r.getMethod())&&r.isForMainFrame()))return null;
                return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",
                    java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){
                download.setVisibility(View.GONE);
                failed=false;status.setText(Deep.t("te4.org · 正在连接…"));
            }
            @Override public void onPageCommitVisible(WebView v,String url){
                if(!failed&&OfficialMods.site(url))status.setText(OfficialMods.ORIGIN);
                if(!failed&&first.equals(url)&&OfficialMods.fromLink(initialFile)!=null)download.setVisibility(View.VISIBLE);
            }
            @Override public void onReceivedSslError(WebView v,SslErrorHandler handler,android.net.http.SslError error){
                handler.cancel();failed=true;status.setText(Deep.t("证书验证失败，已停止连接"));
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                if(r.isForMainFrame()){failed=true;status.setText(Deep.t("连接失败，请检查网络或使用浏览器"));}
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse response){
                if(r.isForMainFrame()){failed=true;status.setText(Deep.t("官网响应 ")+response.getStatusCode());}
            }
            @Override public void onPageFinished(WebView v,String url){
                if(!failed&&OfficialMods.site(url))status.setText("https://te4.org");
            }
        });
        visit(first);
    }
    @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else finish();}
    @Override protected void onDestroy(){
        if(web!=null){
            web.stopLoading();((ViewGroup)web.getParent()).removeView(web);
            web.destroy();web=null;
        }
        super.onDestroy();
    }
}
