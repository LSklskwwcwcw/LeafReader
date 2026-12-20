package cn.leaf.reader;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;
import java.util.regex.*;
import java.text.BreakIterator;

public class Reader extends Activity {
    final int paper=0xfffaf8f1,ink=0xff202f2b,green=0xff145b4e,muted=0xff5c7069;
    SharedPreferences p;
    LinearLayout root,page;
    ScrollView scroll;
    TextView status,today,saved;
    JSONObject current;
    boolean library,busy;
    Engine engine;
    Lexicon lexicon;
    int request,edition;
    int modeIndex;
    static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}]+(?:['’‐-][\\p{L}\\p{M}]+)*");
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean vertical){
        LinearLayout b=new LinearLayout(this); b.setOrientation(vertical?1:0);b.setGravity(Gravity.CENTER_VERTICAL);return b;
    }
    TextView label(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setPadding(0,dp(5),0,dp(5));return t;
    }
    GradientDrawable fill(int c){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(14));return d;}
    TextView button(String s,Runnable r){
        TextView t=label(s,15,green);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));
        t.setTypeface(Typeface.DEFAULT_BOLD);t.setPadding(dp(10),0,dp(10),0);t.setOnClickListener(v->r.run());return t;
    }
    void flex(LinearLayout row,View v){row.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    protected void onCreate(Bundle state){
        super.onCreate(state);p=Daily.prefs(this);engine=new Engine(this);lexicon=new Lexicon(getAssets());
        root=box(true);root.setBackgroundColor(paper);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(20)+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop()+dp(10),
              dp(20)+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()+dp(8));return i;});
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout bar=box(false);TextView brand=label("一页外刊",21,green);brand.setTypeface(Typeface.DEFAULT_BOLD);flex(bar,brand);
        today=button("今日",()->home());saved=button("收藏夹",()->list());
        modeIndex=p.getInt("readingMode",0);
        bar.addView(button("查词",this::query));
        bar.addView(today);bar.addView(saved);root.addView(bar);
        status=label("",13,muted);root.addView(status);
        scroll=new ScrollView(this){
            @Override public void requestChildFocus(View child,View focused){
                // Keep the tapped word in place when a selectable paragraph gains focus.
                int y=getScrollY();
                super.requestChildFocus(child,focused);
                if(focused instanceof TextView && ((TextView)focused).isTextSelectable() && isInTouchMode())
                    scrollTo(0,y);
            }
        };page=box(true);page.setPadding(0,dp(12),0,dp(24));scroll.addView(page);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);Daily.schedule(this);home();
    }
    protected void onResume(){super.onResume();if(!library&&!busy&&!Daily.today().equals(p.getString("day","")))home();}
    protected void onStop(){engine.silence();super.onStop();}
    protected void onDestroy(){request++;edition++;lexicon.close();engine.close();super.onDestroy();}
    void query(){
        EditText field=new EditText(this);
        field.setHint("输入英文单词或句子");field.setMaxLines(5);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});
        LinearLayout wrap=box(true);wrap.setPadding(dp(22),dp(12),dp(22),0);
        wrap.addView(field);
        wrap.addView(label("内置英汉词典与英中模型。仅在手动选择联网查询时，才会用浏览器搜索选词。",14,muted));
        wrap.addView(button("开源组件与许可",this::licenses));
        new AlertDialog.Builder(this).setTitle("离线查词与翻译").setView(wrap)
          .setPositiveButton("查询",(d,w)->{String s=field.getText().toString().trim();if(!s.isEmpty())translate(s,0,s.length());})
          .setNeutralButton("试译",(d,w)->{String s="There are "+(10+new Random().nextInt(90))+" books on the table.";translate(s,0,s.length());})
          .setNegativeButton("取消",null).show();
    }
    void licenses(){
        StringBuilder b=new StringBuilder();
        for(String name:new String[]{"NOTICE.txt","ECDICT-LICENSE.txt","MPL.txt","PICO-LICENSE.txt"}){
            try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(getAssets().open(name),"UTF-8"))){
                String s;while((s=reader.readLine())!=null)b.append(s).append('\n');
            }catch(java.io.IOException ignored){}
        }
        new AlertDialog.Builder(this).setTitle("开源组件与许可").setMessage(b).setPositiveButton("关闭",null).show();
    }
    void browseWord(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
        catch(ActivityNotFoundException e){toast("找不到浏览器，请复制选词查询");}
    }
    JSONObject decode(String s){try{return new JSONObject(s);}catch(Exception e){return null;}}
    void clear(boolean lib){
        edition++;
        status.setOnClickListener(null);library=lib;current=null;page.removeAllViews();scroll.scrollTo(0,0);
        today.setBackground(fill(lib?paper:0xffdcece4));saved.setBackground(fill(lib?0xffdcece4:paper));
        status.setText(lib?"本机收藏  /  离线可读":Daily.today()+"   /   每日一篇");
    }
    void home(){
        clear(false);
        JSONObject a=decode(p.getString("article",""));
        if(a!=null)read(a);
        if(a!=null && Daily.today().equals(p.getString("day","")))return;
        status.setText("正在获取今日外刊…");
        if(busy)return;
        busy=true;
        Daily.queue.execute(()->{
            boolean ok=Daily.refresh(getApplicationContext());
            runOnUiThread(()->{
                busy=false;if(isDestroyed()||library)return;
                if(ok){home();return;}
                status.setText(current==null?"暂未获取到新文章 · 点击重试":"正在阅读上次缓存 · 点击重试更新");
                status.setOnClickListener(v->home());
                if(current==null){
                    page.addView(label("暂时没有新文章",25,ink));
                    page.addView(label("请检查网络，或稍后等待来源更新。已收藏的文章仍可阅读。",16,muted));
                    page.addView(button("重新获取",this::home));
                }
            });
        });
    }
    void list(){
        clear(true);ArrayList<String> keys=new ArrayList<>();
        for(String key:p.getAll().keySet())if(key.startsWith("fav:"))keys.add(key);
        keys.sort((a,b)->Long.compare(p.getLong("time"+b,0),p.getLong("time"+a,0)));
        if(keys.isEmpty())page.addView(label("在今日文章中点「收藏」，就能在这里重读。",17,muted));
        for(String key:keys){
            JSONObject a=decode(p.getString(key,""));if(a==null)continue;
            TextView t=label(a.optString("title"),21,ink);t.setTypeface(Typeface.SERIF,Typeface.BOLD);
            t.setOnClickListener(v->{clear(true);read(a);});
            page.addView(label(a.optString("source")+"    ↗",14,green));page.addView(t);
            divider();
        }
    }
    void divider(){
        View line=new View(this);line.setBackgroundColor(0xffcbd7cf);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.setMargins(0,dp(15),0,dp(15));page.addView(line,lp);
    }
    void read(JSONObject a){
        current=a;
        if(page.getWidth()==0){
            int token=edition;
            page.post(()->{if(token==edition&&current==a)read(a);});
            return;
        }
        boolean bilingual=modeIndex!=2;
        ArrayList<String> english=new ArrayList<>();
        ArrayList<TextView> chinese=new ArrayList<>();
        TextView progress=label("",13,green);
        String url=a.optString("url"),key="fav:"+url;
        if(library)page.addView(button("‹  返回收藏列表",this::list));
        String date=a.optString("date").split("T[0-9]")[0];
        try{date=java.time.ZonedDateTime.parse(date,java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate().toString();}catch(java.time.format.DateTimeParseException ignored){}
        page.addView(label(a.optString("source")+"   /   "+date,13,green));
        selectable(a.optString("title"),27,true);
        if(bilingual)pair(english,chinese,a.optString("title"),true);
        if(!a.optString("author").isEmpty())page.addView(label(a.optString("author"),14,muted));
        LinearLayout actions=box(false);
        TextView fav=button(p.contains(key)?"★ 已收藏":"☆ 收藏",()->{});
        fav.setOnClickListener(v->{
            if(p.contains(key)){
                p.edit().remove(key).remove("time"+key).apply();fav.setText("☆ 收藏");
            }else{
                p.edit().putString(key,a.toString()).putLong("time"+key,System.currentTimeMillis()).apply();fav.setText("★ 已收藏");
            }
        });flex(actions,fav);
        if(!library)flex(actions,button("不感兴趣",()->{
            if(busy)return;
            if(a.toString().equals(p.getString("article","")))p.edit().remove("day").remove("article").apply();
            home();
        }));
        flex(actions,button("原文 ↗",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("未找到浏览器");}}));
        page.addView(actions);divider();
        LinearLayout mode=box(false);
        String[] modes={"逐行对照","逐段对照","仅看英文"};
        for(int j=0;j<modes.length;j++){
            final int choice=j;
            TextView toggle=button(modes[j],()->{
                if(modeIndex==choice)return;
                modeIndex=choice;p.edit().putInt("readingMode",choice).apply();
                clear(library);read(a);
            });
            if(j==modeIndex)toggle.setBackground(fill(0xffdcece4));
            flex(mode,toggle);
        }
        page.addView(mode);
        page.addView(label(modeIndex==0?"点词听整句  ·  跨行选文请切换逐段对照":"点词查译  ·  长按选段翻译或朗读",13,muted));
        if(bilingual){
            page.addView(progress);
            for(String part:a.optString("body").split("\\n+")){
                String para=part.trim();if(para.isEmpty())continue;
                if(modeIndex==0)alignedRows(para,english,chinese);
                else {selectable(para,19,false);pair(english,chinese,para,false);}
            }
            SharedPreferences cache=getSharedPreferences("translations_mozilla",MODE_PRIVATE);
            String prefix=url+(modeIndex==0?"|row|":"|");
            for(int i=0;i<english.size();i++){
                String k=prefix+i;
                if(english.get(i).equals(cache.getString(k+"en",null)))
                    {chinese.get(i).setText(cache.getString(k+"zh",""));chinese.get(i).setVisibility(View.VISIBLE);}
            }
            Runnable start=()->parallelText(++edition,english,chinese,progress,cache,prefix,0);
            progress.setOnClickListener(v->start.run());
            start.run();
        }else selectable(a.optString("body"),19,false);
        divider();page.addView(button("回到开头 ↑",()->scroll.smoothScrollTo(0,0)));
    }
    void alignedRows(String para,List<String> text,List<TextView> views){
        android.text.TextPaint paint=new android.text.TextPaint(label("",19,ink).getPaint());
        paint.setTypeface(Typeface.SERIF);paint.setTextLocale(Locale.US);
        int width=Math.max(dp(60),page.getWidth()-page.getPaddingLeft()-page.getPaddingRight()-dp(3));
        int start=0;
        while(start<para.length()){
            int end=start+paint.breakText(para,start,para.length(),true,width,null);
            if(end<para.length()){
                int boundary=end;
                while(boundary>start&&!Character.isWhitespace(para.charAt(boundary)))boundary--;
                if(boundary>start)end=boundary;
                if(end>start&&Character.isLowSurrogate(para.charAt(end)))end--;
                // Prefer punctuation near the edge so short clauses stay intact.
                for(int pos=end-1;pos>start+(end-start)*2/3;pos--){
                    if(Character.isWhitespace(para.charAt(pos))&&".?!,;:".indexOf(para.charAt(pos-1))>=0){
                        end=pos;break;
                    }
                }
            }
            if(end<=start)end=para.offsetByCodePoints(start,1);
            String row=para.substring(start,end).trim();
            if(!row.isEmpty()){
                selectable(row,19,false,para,start);
                pair(text,views,row,false);
            }
            start=end;
            while(start<para.length()&&Character.isWhitespace(para.charAt(start)))start++;
        }
        if(!views.isEmpty())views.get(views.size()-1).setPadding(0,0,0,dp(17));
    }
    void pair(List<String> text,List<TextView> views,String source,boolean title){
        TextView zh=label("",title?19:16,green);
        zh.setLineSpacing(dp(3),1.16f);zh.setTextLocale(Locale.SIMPLIFIED_CHINESE);
        zh.setPadding(0,0,0,dp(title?6:modeIndex==0?5:18));
        zh.setVisibility(View.GONE);zh.setTextIsSelectable(true);page.addView(zh);
        text.add(source);views.add(zh);
    }
    void parallelText(int id,List<String> text,List<TextView> views,TextView progress,
                      SharedPreferences cache,String prefix,int from){
        if(id!=edition||isDestroyed())return;
        int next=from;
        while(next<text.size() && views.get(next).length()>0)next++;
        if(next==text.size()){
            progress.setText("英中对照  ·  "+engine.credit());
            progress.setClickable(false);return;
        }
        final int i=next;
        String k=prefix+i,src=text.get(i);
        progress.setClickable(false);
        progress.setText(i==0?engine.hint():"正在翻译  "+i+" / "+(text.size()-1));
        TextView target=views.get(i);
        Runnable retry=()->{
            if(id!=edition)return;
            progress.setText(engine.error()+"  点此重试");progress.setClickable(true);
        };
        Runnable timeout=()->{
            if(id==edition){progress.setText("正在等待本机模型，点此重试");progress.setClickable(true);}
        };
        progress.postDelayed(timeout,45000);
        engine.translate(src,out->{
            progress.removeCallbacks(timeout);
            if(id!=edition)return;
            if(out==null||out.trim().isEmpty()){retry.run();return;}
            cache.edit().putString(k+"en",src).putString(k+"zh",out).apply();
            int height=target.getHeight();
            boolean above=page.getChildAt(page.indexOfChild(target)-1).getBottom()<scroll.getScrollY();
            target.setText(out.trim());target.setVisibility(View.VISIBLE);
            if(above)target.post(()->{if(id==edition)scroll.scrollBy(0,target.getHeight()-height);});
            progress.post(()->parallelText(id,text,views,progress,cache,prefix,i+1));
        },()->{progress.removeCallbacks(timeout);retry.run();});
    }
    void selectable(String text,int size,boolean bold){
        selectable(text,size,bold,text,0);
    }
    void selectable(String text,int size,boolean bold,String original,int offset){
        TextView t=label(text,size,ink);t.setTypeface(Typeface.SERIF,bold?Typeface.BOLD:Typeface.NORMAL);
        t.setTextLocale(Locale.US);t.setLineSpacing(dp(4),1.2f);t.setTextIsSelectable(true);t.setHighlightColor(0x5545a68e);
        if(!bold&&modeIndex==0)t.setPadding(0,dp(4),0,0);
        GestureDetector taps=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e){return true;}
            public boolean onSingleTapConfirmed(MotionEvent e){
                int at=t.getOffsetForPosition(e.getX(),e.getY());
                Matcher m=WORD.matcher(text);
                while(m.find() && m.start()<=at)if(m.end()>=at){translate(original,offset+m.start(),offset+m.end());break;}
                return true;
            }
        });
        t.setOnTouchListener((v,e)->{taps.onTouchEvent(e);return false;});
        t.setCustomSelectionActionModeCallback(new ActionMode.Callback(){
            public boolean onCreateActionMode(ActionMode mode,Menu menu){
                menu.add(0,774,0,"朗读").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);menu.add(0,773,0,"翻译").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);return true;}
            public boolean onPrepareActionMode(ActionMode m,Menu menu){return false;}
            public void onDestroyActionMode(ActionMode m){}
            public boolean onActionItemClicked(ActionMode mode,MenuItem item){
                if(item.getItemId()!=773&&item.getItemId()!=774)return false;
                int l=t.getSelectionStart(),r=t.getSelectionEnd();mode.finish();
                if(l>=0&&r>=0&&l!=r)translate(original,offset+Math.min(l,r),offset+Math.max(l,r),item.getItemId()==774);return true;
            }
        });
        page.addView(t);
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void translate(String text,int l,int r){translate(text,l,r,false);}
    void translate(String text,int l,int r,boolean autoplay){
        String selected=text.substring(l,r).trim();if(selected.isEmpty())return;
        BreakIterator it=BreakIterator.getSentenceInstance(Locale.US);it.setText(text);
        int first=it.preceding(l+1),last=it.following(r-1);
        String context=text.substring(Math.max(first,0),last<0?text.length():last).trim();
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout pane=box(true);pane.setPadding(dp(20),dp(18),dp(20),dp(16));
        pane.setBackground(fill(0xf21a3933));
        TextView src=label(selected,21,0xffffe6b6);src.setTypeface(Typeface.SERIF,Typeface.BOLD);pane.addView(src);
        boolean word=selected.length()<=80 && selected.matches("[A-Za-z0-9][A-Za-z0-9'’‐.\\-]*");
        LinearLayout row=box(false);
        row.setBackground(fill(0xff29534a));
        pane.addView(row);
        TextView halt=button("停止",engine::silence);
        halt.setTextColor(0xffffdfad);
        halt.setEnabled(false);halt.setAlpha(.45f);
        java.util.function.Consumer<String> play=value->{
            engine.silence();
            halt.setEnabled(true);halt.setAlpha(1f);
            engine.speak(value,1f,error->{
                halt.setEnabled(false);halt.setAlpha(.45f);
                if(error)toast("英语朗读失败，请检查系统 WebView 后重试");
            });
        };
        TextView single=button(word?"▶ 单词":"▶ 选文",()->play.accept(selected));
        single.setTextColor(Color.WHITE);flex(row,single);
        if(!context.equals(selected)){
            TextView whole=button("▶ 整句",()->play.accept(context));
            whole.setTextColor(Color.WHITE);flex(row,whole);
        }
        flex(row,halt);
        TextView definition=label("正在查本地词典…",16,0xffeef6ef);
        if(word)pane.addView(definition);
        TextView result=label(engine.hint(),17,Color.WHITE);pane.addView(result);
        TextView sentence=label("",16,0xffd4eae0);pane.addView(sentence);
        if(word){
            LinearLayout online=box(false);
            TextView dict=button("有道查词 ↗",()->browseWord("https://dict.youdao.com/result?word="+Uri.encode(selected)+"&lang=en"));
            TextView search=button("搜索用法 ↗",()->browseWord("https://cn.bing.com/search?q="+Uri.encode("\""+selected+"\" 英文含义 用法")));
            dict.setTextColor(0xffffe6b6);search.setTextColor(0xffffe6b6);
            flex(online,dict);flex(online,search);pane.addView(online);
            pane.addView(label("联网查询将用浏览器打开，仅提交上方单词。",12,0xffbed9ce));
        }
        LinearLayout tools=box(false);
        TextView copy=button("复制选文",()->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("选文",selected));toast("已复制");
        });
        TextView send=button("用其他应用打开",()->{
            Intent intent=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,selected);
            startActivity(Intent.createChooser(intent,"分享选文"));
        });
        copy.setTextColor(0xffffe6b6);send.setTextColor(0xffffe6b6);flex(tools,copy);flex(tools,send);pane.addView(tools);
        TextView close=button(engine.credit()+"    ·    关闭",dialog::dismiss);close.setTextColor(0xffbed9ce);pane.addView(close);
        ScrollView container=new ScrollView(this);container.addView(pane);dialog.setContentView(container);
        Window w=dialog.getWindow();w.setBackgroundDrawableResource(android.R.color.transparent);w.setDimAmount(.13f);
        int id=++request;dialog.setOnDismissListener(d->{request++;engine.silence();});
        dialog.show();if(autoplay)play.accept(selected);result.postDelayed(()->{if(id==request && result.getText().toString().equals(engine.hint()))result.setText("仍在等待翻译服务，可复制选文或稍后重试。");},18000);w.setLayout((int)(root.getWidth()*.91),-2);
        if(word)lexicon.find(selected,hit->{
            if(id!=request)return;
            if(hit==null)definition.setText("本地词典未收录 · 可联网核对");
            else if(hit.isEmpty())definition.setText("本地词典读取失败 · 可联网核对");
            else definition.setText("ECDICT  "+hit.trim());
        });
        if(!context.equals(selected)){
            sentence.setText("正在翻译所在句…");
            engine.translate(context,ctx->{if(id==request)sentence.setText("所在句\n"+ctx);},()->{if(id==request)sentence.setText("所在句翻译失败，可缩短选段重试。");});
        }
        engine.translate(selected,out->{
            if(id!=request)return;
            if(word)result.setText(Pattern.compile("[一-鿿]").matcher(out).find()?"模型参考 · "+out:"模型未给出中文释义，可联网查询");
            else result.setText(out);
        },()->{if(id==request)result.setText(engine.error());});
    }
}






