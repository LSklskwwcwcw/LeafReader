package cn.leaf.reader;

import android.app.job.*;
import android.content.*;
import android.text.Html;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.time.LocalDate;
import java.util.concurrent.*;

public class Daily extends JobService {
    static final ExecutorService queue = Executors.newSingleThreadExecutor();
    static final String[] feeds={"https://theconversation.com/us/articles.atom","https://news.mit.edu/rss/feed"};
    static final String[] names={"The Conversation","MIT News"};
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("leaf",MODE_PRIVATE);}
    static String today(){return LocalDate.now().toString();}
    static void schedule(Context c){
        JobScheduler j=c.getSystemService(JobScheduler.class);
        if(j.getPendingJob(31)==null) j.schedule(new JobInfo.Builder(31,new ComponentName(c,Daily.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(6*3600000L).setPersisted(true).build());
    }
    Future<?> job;
    public boolean onStartJob(JobParameters params){
        job=queue.submit(()->{try { refresh(this); } finally {jobFinished(params,false);} });
        return true;
    }
    public boolean onStopJob(JobParameters params){if(job!=null) job.cancel(true);return true;}

    static boolean refresh(Context c){
        SharedPreferences p=prefs(c);
        String date=today();
        if(date.equals(p.getString("day","")) && p.contains("article"))return true;
        int first=p.getInt("next",0);
        for(int k=0;k<2;k++){
            int n=(first+k)%2;
            try {
                HttpURLConnection h=(HttpURLConnection)new URL(feeds[n]).openConnection();
                h.setConnectTimeout(12000);h.setReadTimeout(16000);
                h.setRequestProperty("User-Agent","LeafReader/0.1 Android RSS");
                JSONObject a;
                try(InputStream in=h.getInputStream()){a=parse(in,n,p);} finally {h.disconnect();}
                if(a==null)continue;
                String link=a.getString("url");
                return p.edit().putString("article",a.toString()).putString("day",date)
                        .putBoolean("seen:"+link,true).putInt("next",1-n).commit();
            }catch(Exception ignored){}
        }
        return false;
    }
    static String plain(String s){
        return Html.fromHtml(s.replaceAll("(?is)<(figure|script|style|iframe)\\b[^>]*>.*?</\\1>","")
          .replaceAll("(?is)<img\\b[^>]*>",""),Html.FROM_HTML_MODE_LEGACY)
          .toString().replace('\u00a0',' ').replaceAll("\\n{3,}","\n\n").trim();
    }
    static JSONObject parse(InputStream in,int n,SharedPreferences p)throws Exception{
        XmlPullParser x=Xml.newPullParser();
        x.setInput(in,"UTF-8");
        int depth=-1;
        String title="",url="",body="",author="",date="";
        for(int event=x.next();event!=XmlPullParser.END_DOCUMENT;event=x.next()){
            String tag=x.getName();
            if(event==XmlPullParser.START_TAG){
                if("item".equals(tag)||"entry".equals(tag)){
                    depth=x.getDepth();title=url=body=author=date="";continue;
                }
                if(depth<0)continue;
                if(x.getDepth()==depth+2 && "name".equals(tag)){
                    String name=x.nextText().trim();
                    author+=author.isEmpty()?name:" · "+name;
                }
                if(x.getDepth()!=depth+1)continue;
                switch(tag){
                    case "title":title=plain(x.nextText());break;
                    case "link":
                        String href=x.getAttributeValue(null,"href");
                        if(href==null)url=x.nextText().trim();
                        else if("alternate".equals(x.getAttributeValue(null,"rel")))url=href;
                        break;
                    case "content":if(n==0)body=plain(x.nextText());break;
                    case "encoded":case "content:encoded":if(n==1)body=plain(x.nextText());break;
                    case "published":case "pubDate":date=x.nextText().trim();break;
                    case "creator":case "dc:creator":author=x.nextText().trim();break;
                }
            }else if(event==XmlPullParser.END_TAG && depth==x.getDepth() && ("item".equals(tag)||"entry".equals(tag))){
                depth=-1;
                if(body.length()>650 && !title.isEmpty() && url.startsWith("https://") && !p.contains("seen:"+url))
                    return new JSONObject().put("source",names[n]).put("title",title).put("url",url)
                      .put("author",author).put("date",date).put("body",body);
            }
        }
        return null;
    }
}

