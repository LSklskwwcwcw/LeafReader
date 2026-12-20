package cn.leaf.reader;
import android.content.res.AssetManager;
import android.content.res.AssetFileDescriptor;
import java.io.*;
import java.util.*;
import java.util.zip.InflaterInputStream;
import java.util.concurrent.*;
import java.util.function.Consumer;
import android.os.*;
import org.json.*;

final class Lexicon {
    final AssetManager assets;
    final ExecutorService thread=Executors.newSingleThreadExecutor();
    final Handler main=new Handler(Looper.getMainLooper());
    final TreeMap<String,int[]> index=new TreeMap<>();
    final android.util.LruCache<String,JSONObject> blocks=new android.util.LruCache<>(10);
    Lexicon(AssetManager a){assets=a;}
    void close(){thread.shutdownNow();}
    JSONArray entry(String word)throws Exception{
        if(index.isEmpty()){
            try(BufferedReader r=new BufferedReader(new InputStreamReader(assets.open("words.idx"),"UTF-8"))){
                for(String s;(s=r.readLine())!=null;){
                    String[] f=s.split("\t");index.put(f[0],new int[]{Integer.parseInt(f[1]),Integer.parseInt(f[2])});
                }
            }
        }
        Map.Entry<String,int[]> e=index.floorEntry(word);
        if(e==null)return null;
        JSONObject data=blocks.get(e.getKey());
        if(data==null){
            int[] loc=e.getValue();
            try(AssetFileDescriptor fd=assets.openFd("words.lex");
                FileInputStream f=new FileInputStream(fd.getFileDescriptor())){
                java.nio.ByteBuffer raw=java.nio.ByteBuffer.allocate(loc[1]);
                while(raw.hasRemaining()){
                    int n=f.getChannel().read(raw,fd.getStartOffset()+loc[0]+raw.position());
                    if(n<=0)throw new EOFException();
                }
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                try(InflaterInputStream zip=new InflaterInputStream(new ByteArrayInputStream(raw.array()))){
                    byte[] buf=new byte[8192];for(int n;(n=zip.read(buf))!=-1;)out.write(buf,0,n);
                }
                data=new JSONObject(out.toString("UTF-8"));blocks.put(e.getKey(),data);
            }
        }
        return data.optJSONArray(word);
    }
    String lookup(String query)throws Exception{
        String w=query.toLowerCase(Locale.US).replace('’',(char)39).replace('‐','-');
        JSONArray hit=entry(w);
        if(hit!=null){
            String phon=hit.optString(0),lemma=hit.optString(2);
            return (phon.isEmpty()?"":"/"+phon+"/  ")+(lemma.isEmpty()?"":"原形 "+lemma)
                +"\n"+hit.getString(1);
        }
        Set<String> options=new LinkedHashSet<>();
        if(w.endsWith("'s"))options.add(w.substring(0,w.length()-2));
        if(w.endsWith("ies")||w.endsWith("ied"))options.add(w.substring(0,w.length()-3)+"y");
        for(String suffix:new String[]{"ing","ed","es","s","er","est"}){
            if(!w.endsWith(suffix)||w.length()<suffix.length()+3)continue;
            String stem=w.substring(0,w.length()-suffix.length());
            options.add(stem);
            if(!suffix.equals("s")){
                options.add(stem+"e");
                int n=stem.length();
                if(stem.charAt(n-1)==stem.charAt(n-2))options.add(stem.substring(0,n-1));
            }
        }
        for(String candidate:options){
            JSONArray maybe=entry(candidate);
            if(maybe!=null)return "可能的原形 · "+candidate+"\n"+maybe.getString(1);
        }
        return null;
    }
    void find(String query,Consumer<String> callback){
        thread.execute(()->{
            String result;
            try{result=lookup(query);}catch(Exception e){result="";}
            final String found=result;
            main.post(()->callback.accept(found));
        });
    }
}
