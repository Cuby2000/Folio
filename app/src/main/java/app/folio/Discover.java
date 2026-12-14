package app.folio;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;
import static app.folio.Reader.*;

final class Discover extends Dialog {
    final Reader r;
    final Narrator n;
    final ExecutorService local=Executors.newSingleThreadExecutor(),network=Executors.newFixedThreadPool(4);
    final ArrayList<Future<?>> requests=new ArrayList<>();
    final Set<String> seen=new HashSet<>();
    final List<String> failed=new ArrayList<>();
    List<BookSource> index;
    EditText field;
    TextView info,action;
    LinearLayout tabs,rows;
    ScrollView scroll;
    int revision,pending,shelf;
    String query="";
    boolean fetching;
    AlertDialog problem;

    Discover(Reader r){
        super(r,android.R.style.Theme_Material_Light_NoActionBar);
        this.r=r;n=r.n;
    }
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        Window w=getWindow();
        w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);r.pad(root,18,8);root.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(8),i.right+r.dp(18),i.bottom+r.dp(8));return in;
        });
        setContentView(root);
        LinearLayout head=r.box(false);root.addView(head,-1,-2);
        TextView title=r.label("Discover",30,INK,true);title.setTypeface(r.display);r.flex(head,title);
        TextView more=r.chip("Sources",this::sources);more.setBackgroundColor(PAPER);head.addView(more);
        TextView close=r.chip("Done",this::dismiss);close.setBackgroundColor(PAPER);head.addView(close);
        LinearLayout search=r.box(false);root.addView(search,-1,-2);
        field=new EditText(r);field.setSingleLine();field.setHint("Title or author");field.setTextColor(INK);
        field.setTextSize(16);field.setHintTextColor(MUTED);field.setTypeface(r.regular);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);field.setBackground(r.round(MINT,12));r.pad(field,12,13);
        r.flex(search,field);search.addView(new Space(r),r.dp(8),1);
        action=r.chip("Search",this::submit);action.setBackground(r.round(INK,12));action.setTextColor(Color.WHITE);search.addView(action);
        field.setOnEditorActionListener((v,i,e)->{submit();return true;});
        HorizontalScrollView strip=new HorizontalScrollView(r);strip.setHorizontalScrollBarEnabled(false);
        tabs=r.box(false);strip.addView(tabs);r.pad(strip,0,10);root.addView(strip,-1,-2);
        for(int i=0;i<BookSource.shelves.length;i++){
            int which=i;
            tabs.addView(r.chip(BookSource.shelves[i],()->{
                if(!fetching){shelf=which;field.setText("");submit();}
            }));
        }
        info=r.label("",13,MUTED,false);r.pad(info,3,6);root.addView(info,-1,-2);
        info.setOnClickListener(v->{if(!failed.isEmpty())submit();});
        scroll=new ScrollView(r);rows=r.box(true);scroll.addView(rows,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView note=r.label("Search sends your query to Gutendex and English Wikisource. Check local copyright before downloading.",12,MUTED,false);
        r.pad(note,2,6);root.addView(note,-1,-2);
        submit();
    }
    void sources(){
        if(fetching)return;
        problem=new AlertDialog.Builder(r).setTitle("Book sources")
            .setMessage("Search checks a local Project Gutenberg catalog, Gutendex and English Wikisource. Gutenberg downloads use the first complete copy from two servers.\n\nWeLib requires browser access. If you have a book file you can use, import it with Open file.")
            .setNegativeButton("Close",null)
            .setNeutralButton("Open file",(d,i)->{dismiss();r.pickFile();})
            .setPositiveButton("Visit WeLib",(d,i)->{
                try{r.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://welib.org/")));}
                catch(android.content.ActivityNotFoundException e){n.message("No browser available.");}
            }).show();
    }
    void submit(){
        if(fetching)return;
        String q=field.getText().toString().trim();
        if(q.length()>180){n.message("Shorten your search to 180 characters.");return;}
        field.clearFocus();
        r.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(),0);
        query=q;
        int token=++revision,section=shelf;
        for(Future<?> f:requests)f.cancel(true);
        requests.clear();failed.clear();seen.clear();rows.removeAllViews();scroll.scrollTo(0,0);
        for(int i=0;i<tabs.getChildCount();i++){
            TextView tab=(TextView)tabs.getChildAt(i);
            boolean selected=q.isEmpty()&&section==i;
            tab.setBackground(r.round(selected?MINT:PAPER,10));tab.setSelected(selected);
        }
        pending=q.isEmpty()?1:3;
        info.setText(q.isEmpty()?"Opening collection…":"Searching three catalogs…");
        request(token,"Project Gutenberg",local,()->{
            if(index==null)index=BookSource.catalog(r.getAssets().open("books/index.pack"));
            return BookSource.find(index,q,section);
        });
        if(!q.isEmpty()){
            request(token,"Gutendex",network,()->BookSource.online(q,false));
            request(token,"Wikisource",network,()->BookSource.online(q,true));
        }
    }
    void request(int token,String source,ExecutorService executor,Callable<List<BookSource>> work){
        requests.add(executor.submit(()->{
            List<BookSource> found=new ArrayList<>();
            boolean ok=true;
            try{found.addAll(work.call());}catch(Exception e){ok=false;}
            boolean success=ok;
            n.main.post(()->{
                if(token!=revision || !isShowing())return;
                if(!success)failed.add(source);
                for(BookSource b:found)if(seen.add(b.id))row(b);
                pending--;
                if(!fetching)status();
            });
        }));
    }
    void status(){
        String msg=query.isEmpty()&&shelf==0&&!seen.isEmpty()?"Three full books included · Available offline":
            seen.isEmpty()&&pending==0?"No downloadable edition found. Try another title or author.":
            seen.size()+" editions shown · Tap a title to open or download";
        if(pending>0)msg=seen.size()+" found · Still searching…";
        if(!failed.isEmpty())msg+="\n"+TextUtils.join(", ",failed)+" unavailable. Tap here to retry.";
        info.setText(msg);
    }
    String saved(BookSource b){
        String key=n.prefs.getString("catalog."+b.id,null);
        return key!=null && n.books.contains(key) && new File(r.getFilesDir(),key).isFile()?key:null;
    }
    void row(BookSource b){
        LinearLayout line=r.box(false);r.pad(line,2,12);rows.addView(line,-1,-2);
        line.addView(new Artwork(r,"book"+b.id),r.dp(49),r.dp(68));
        LinearLayout text=r.box(true);r.pad(text,12,0);r.flex(line,text);
        String lang=Locale.forLanguageTag(b.lang.split(",")[0]).getDisplayLanguage(Locale.ENGLISH);
        TextView title=r.label(b.title,18,INK,true);title.setTypeface(r.display);
        title.setMaxLines(3);title.setEllipsize(TextUtils.TruncateAt.END);text.addView(title);
        if(!b.author.isEmpty()){
            TextView author=r.label(b.author,13,MUTED,false);author.setMaxLines(2);author.setEllipsize(TextUtils.TruncateAt.END);text.addView(author);
        }
        boolean available=saved(b)!=null||b.included();
        String tag=saved(b)!=null?"In library":b.included()?"Included":b.wiki()?"Wikisource":"Gutenberg #"+b.id;
        text.addView(r.label(tag+"  ·  "+lang,12,available?ORANGE:MUTED,true));
        Runnable open=()->get(b);
        if(available)line.addView(r.chip("Open",open));
        else r.icon(line,"Download",48,MINT,INK,open).setContentDescription("Download "+b.title);
        line.setOnClickListener(v->open.run());
        View rule=new View(r);rule.setBackgroundColor(MINT);rows.addView(rule,-1,r.dp(1));
    }
    void get(BookSource b){
        if(fetching){n.message("A book is already downloading.");return;}
        String known=saved(b);
        if(known!=null){dismiss();n.open(known);return;}
        fetching=true;action.setEnabled(false);field.setEnabled(false);
        info.setText((b.included()?"Opening ":b.wiki()?"Getting Wikisource edition of ":"Checking both download servers for ")+b.title+"…");
        network.submit(()->{
            try{
                String text;
                if(b.included())text=b.body(Documents.read(new GZIPInputStream(r.getAssets().open("books/"+b.id+".pack")),2000000));
                else text=b.wiki()?b.wikiText(r.getCacheDir()):b.gutenberg();
                if(Thread.currentThread().isInterrupted())return;
                if(r.getFilesDir().getUsableSpace()<text.length()*4L+1000000L)throw new IOException("No storage");
                String key=Documents.save(r,b.title,text);
                n.prefs.edit().putString("catalog."+b.id,key).putString("lang."+key,b.lang.split(",")[0]).apply();
                n.main.post(()->{if(isShowing()){dismiss();n.open(key);}});
            }catch(Exception e){
                boolean storage="No storage".equals(e.getMessage());
                n.main.post(()->{
                    if(!isShowing())return;
                    fetching=false;action.setEnabled(true);field.setEnabled(true);status();
                    String why=b.wiki()?"Wikisource could not supply a readable EPUB. Try a specific edition instead of an index page.":
                        b.included()?"Could not save this included book.":"Neither server supplied a complete, readable copy of this edition.";
                    problem=new AlertDialog.Builder(r).setTitle("Couldn’t open "+b.title)
                        .setMessage(storage?"Free some storage, then retry.":why+" Check your connection and free space, or try another edition.")
                        .setNegativeButton("Close",null).setPositiveButton("Retry",(d,i)->get(b)).show();
                });
            }
        });
    }
    public void dismiss(){
        revision++;
        if(problem!=null && problem.isShowing())problem.dismiss();
        local.shutdownNow();network.shutdownNow();
        super.dismiss();
    }
}
