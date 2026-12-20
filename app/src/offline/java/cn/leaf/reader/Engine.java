package cn.leaf.reader;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONArray;

// The isolated WebView loads only packaged files. A dedicated worker runs the model.
final class Engine {
    static final String BASE="https://appassets.androidplatform.net/mt/";
    final Handler ui=new Handler(Looper.getMainLooper());
    final ArrayDeque<Job> queue=new ArrayDeque<>();
    WebView web;
    Job current;
    boolean ready,broken,closed;
    int serial;
    static final class Job {
        int id;
        String text;
        Consumer<String> done;
        Runnable fail;
        Job(int i,String t,Consumer<String> d,Runnable f){id=i;text=t;done=d;fail=f;}
    }
    Engine(Context c){
        try{
            web=new WebView(c);
            WebSettings settings=web.getSettings();
            settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
            settings.setJavaScriptEnabled(true);settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            web.setWebViewClient(new WebViewClient(){
                public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
                public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                    String url=r.getUrl().toString();
                    if(url.startsWith(BASE)){
                        String file=url.substring(BASE.length());
                        if(file.matches("[a-z]+[.](html|js|wasm|bin)")){
                            String mime=file.endsWith(".js")?"application/javascript":file.endsWith(".html")?"text/html":
                                file.endsWith(".wasm")?"application/wasm":"application/octet-stream";
                            try{return new WebResourceResponse(mime,mime.startsWith("text/")||file.endsWith(".js")?"UTF-8":null,
                                c.getAssets().open("mt/"+file));}catch(IOException ignored){}
                        }
                    }
                    return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
                }
                public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){
                    web=null;complete(speechId,true);v.destroy();stop();return true;
                }
            });
            web.addJavascriptInterface(new Bridge(),"LeafBridge");
            web.loadUrl(BASE+"index.html");
            ui.postDelayed(()->{if(!ready&&!closed)stop();},60000);
        }catch(RuntimeException | LinkageError e){stop();}
    }
    private int speechId;
    private Consumer<Boolean> finished;
    void silence(){
        speechId++;
        if(finished==null)return;
        Consumer<Boolean> cb=finished;finished=null;
        if(web!=null)web.evaluateJavascript("window.stopReading && stopReading()",null);
        cb.accept(false);
    }
    void speak(String text,float rate,Consumer<Boolean> done){
        silence();
        if(web==null||closed){done.accept(true);return;}
        int id=++speechId;
        finished=done;
        String args=new JSONArray().put(text).toString();
        web.evaluateJavascript("typeof readEnglish==='function' && (readEnglish("+id+","+args+"[0],"+rate+"),true)",
            result->{if(!"true".equals(result))complete(id,true);});
    }
    void complete(int id,boolean error){
        if(id!=speechId||finished==null)return;
        Consumer<Boolean> cb=finished;finished=null;cb.accept(error);
    }
    final class Bridge {
        @JavascriptInterface public void speech(int id,boolean error){ui.post(()->complete(id,error));}
        @JavascriptInterface public void reply(int id,String value,String error){
            ui.post(()->{
                if(closed||broken)return;
                if(id==0){
                    if(!"ready".equals(value)){android.util.Log.w("Leaf","Offline engine: "+error);stop();return;}
                    ready=true;next();return;
                }
                if(current==null||current.id!=id)return;
                Job j=current;current=null;
                if(!error.isEmpty()||value.trim().isEmpty())j.fail.run();else j.done.accept(value);
                next();
            });
        }
    }
    String hint(){return ready?"正在本机翻译…":"正在加载内置英中模型…";}
    String error(){return "本机翻译未完成，请检查系统 WebView 或重新打开应用。";}
    String credit(){return "本地翻译 · Mozilla";}
    void translate(String text,Consumer<String> done,Runnable failed){
        if(closed)return;
        if(broken){failed.run();return;}
        queue.addLast(new Job(++serial,text,done,failed));next();
    }
    void next(){
        if(!ready||closed||broken||current!=null||queue.isEmpty())return;
        Job j=current=queue.removeFirst();
        JSONArray chunks=new JSONArray();
        String src=j.text;
        while(src.length()>650){
            int end=src.lastIndexOf(". ",640);
            if(end<300)end=src.lastIndexOf(' ',640);
            if(end<1)end=630;
            if(Character.isHighSurrogate(src.charAt(end)))end--;
            chunks.put(src.substring(0,end+1));src=src.substring(end+1).trim();
        }
        if(!src.isEmpty())chunks.put(src);
        web.evaluateJavascript("window.translateLocal("+j.id+","+chunks+");",null);
        ui.postDelayed(()->{if(current==j&&!closed){current=null;j.fail.run();next();}},45000);
    }
    void stop(){
        broken=true;
        if(current!=null){Job j=current;current=null;j.fail.run();}
        while(!queue.isEmpty())queue.removeFirst().fail.run();
    }
    void close(){
        silence();closed=true;queue.clear();current=null;ui.removeCallbacksAndMessages(null);
        if(web!=null){web.removeJavascriptInterface("LeafBridge");web.destroy();web=null;}
    }
}

