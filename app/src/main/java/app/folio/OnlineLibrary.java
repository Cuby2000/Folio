package app.folio;

import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static app.folio.Reader.*;

/** Browse complete available result pages, without loading a whole remote catalog at once. */
final class OnlineLibrary extends FolioScreen {
    final Reader r;ExecutorService executor=Executors.newSingleThreadExecutor();
    final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    Runnable deadline;ProgressBar spinner;List<BookSource> localMatches;
    int source=0,revision;String language="",query="",cursor="";boolean loading,closed;
    Future<?> task;EditText search;TextView sourceButton,languageButton,status,more;LinearLayout rows;ScrollView scroll;
    final Set<String> seen=new HashSet<>();final Map<BookSource,TextView> bookButtons=new LinkedHashMap<>();
    OnlineLibrary(Reader r){super(r);this.r=r;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);root.setBackground(GlassUI.backdrop(r));r.pad(root,16,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left+r.dp(16),i.top+r.dp(12),i.right+r.dp(16),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Online library",26,INK,true));head.addView(r.actionButton("Back",this::dismiss,false));
        sourceButton=r.actionButton(OnlineCatalog.NAMES[0]+" ▾",this::chooseSource,false);root.addView(sourceButton,-1,-2);
        LinearLayout input=r.box(false);root.addView(input,-1,-2);search=Controls.input(r);search.setSingleLine(true);search.setHint("Title, author or topic");search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);r.flex(input,search);
        input.addView(r.actionButton("Search",this::restart,true));search.setOnEditorActionListener((v,i,event)->{restart();return true;});
        languageButton=r.actionButton("All languages ▾",this::chooseLanguage,false);root.addView(languageButton,-1,-2);
        LinearLayout state=r.box(false);root.addView(state,-1,-2);spinner=new ProgressBar(r);spinner.setVisibility(View.GONE);state.addView(spinner,r.dp(24),r.dp(24));status=r.label("",14,MUTED,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);r.pad(status,8,7);r.flex(state,status);
        scroll=new ScrollView(r);rows=r.box(true);rows.setGravity(Gravity.TOP);scroll.addView(rows,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        more=r.actionButton("Load more",()->load(false),false);root.addView(more,-1,-2);more.setVisibility(View.GONE);
        setContentView(root);root.setFocusableInTouchMode(true);root.requestFocus();restart();
    }
    void chooseSource(){new FolioSheet.Builder(r).setTitle("Book catalog").setSingleChoiceItems(OnlineCatalog.NAMES,source,(d,i)->{source=i;language=i==1?"en":"";sourceButton.setText(OnlineCatalog.NAMES[i]+" ▾");languageButton.setVisibility(i<2?View.VISIBLE:View.GONE);languageButton.setText(language.isEmpty()?"All languages ▾":Languages.label(language)+" ▾");restart();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();}
    void chooseLanguage(){
        ArrayList<String> codes=new ArrayList<>(Arrays.asList(OnlineCatalog.WIKI_LANGS));if(source==0)codes.add(0,"");
        String[] labels=new String[codes.size()];for(int i=0;i<codes.size();i++)labels[i]=codes.get(i).isEmpty()?"All languages":Languages.label(codes.get(i));
        new FolioSheet.Builder(r).setTitle("Book language").setSingleChoiceItems(labels,Math.max(0,codes.indexOf(language)),(d,i)->{language=codes.get(i);languageButton.setText(labels[i]+" ▾");restart();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void restart(){
        String value=search.getText().toString().trim();if(value.length()>180){status.setText("Use a shorter search.");return;}
        cancelRequest();revision++;loading=false;localMatches=null;query=value;cursor="";seen.clear();bookButtons.clear();rows.removeAllViews();scroll.scrollTo(0,0);
        search.clearFocus();r.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        if((source==3||source==5)&&query.isEmpty()){status.setText(source==5?"Enter a research topic or paper title.":"Enter a title or author. Open Library lists editions; availability depends on the provider.");spinner.setVisibility(View.GONE);more.setVisibility(View.GONE);return;}load(true);
    }
    void cancelRequest(){
        if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}
        if(task!=null){task.cancel(true);task=null;}
        // A stuck network request must not block a different source or retry.
        executor.shutdownNow();executor=Executors.newSingleThreadExecutor();
        if(spinner!=null)spinner.setVisibility(View.GONE);
    }
    void load(boolean initial){
        if(closed||loading)return;loading=true;int ticket=++revision,provider=source;String q=query,lang=language,start=cursor;
        final List<BookSource> previous=localMatches;
        status.setText(provider==0?"Opening saved Gutenberg catalog…":"Loading "+OnlineCatalog.NAMES[source]+"…");spinner.setVisibility(View.VISIBLE);more.setEnabled(false);more.setVisibility(View.GONE);
        final java.util.concurrent.atomic.AtomicReference<OnlineCatalog.Page> backup=new java.util.concurrent.atomic.AtomicReference<>();
        deadline=()->{
            if(closed||ticket!=revision)return;
            revision++;cancelRequest();loading=false;more.setEnabled(true);more.setText("Retry");more.setVisibility(View.VISIBLE);
            OnlineCatalog.Page saved=backup.get();
            if(saved!=null){for(BookSource b:saved.books)if(seen.add(b.id))card(b);cursor=saved.next.equals(start)?"":saved.next;status.setText(seen.size()+" results loaded · Cached (server timed out)");more.setText("Load more");more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);}
            else status.setText("Catalog request timed out. Try again or choose another source.");
        };main.postDelayed(deadline,15000);
        task=executor.submit(()->{
            OnlineCatalog.Page page=null;List<BookSource> matches=previous;boolean cached=false;String failure="";
            try{
                if(provider==0){if(matches==null)matches=CatalogCache.matches(r.getApplicationContext(),q,lang);page=CatalogCache.page(matches,start);}
                else{backup.set(CatalogCache.read(r.getApplicationContext(),provider,q,lang,start));page=OnlineCatalog.load(provider,q,lang,start);CatalogCache.write(r.getApplicationContext(),provider,q,lang,start,page);}
            }catch(Exception error){
                failure=error.getMessage()==null?"":error.getMessage();
                if(provider!=0){page=backup.get();cached=page!=null;}
            }
            final OnlineCatalog.Page found=page;final List<BookSource> all=matches;final boolean offline=cached;final String reason=failure;
            main.post(()->{
                if(closed||ticket!=revision||r.isDestroyed())return;
                if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}
                loading=false;spinner.setVisibility(View.GONE);more.setEnabled(true);
                if(found==null){status.setText("Could not load catalog. "+(reason.startsWith("Server returned HTTP")?reason+". ":"")+"Check your connection or switch source.");more.setText("Retry");more.setVisibility(View.VISIBLE);return;}
                if(provider==0)localMatches=all;
                for(BookSource b:found.books)if(seen.add(b.id))card(b);
                cursor=found.next.equals(start)?"":found.next;
                status.setText(seen.size()+" results loaded"+(provider==0?" of "+all.size()+" · Offline catalog":offline?" · Cached results":source==1?" · Wikisource texts":source==3?" · Edition listings":source==4?" · Public new releases only":""));
                more.setText("Load more");more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);
                if(seen.isEmpty()&&cursor.isEmpty())status.setText(source==4?"No matching recent releases.":"No matching results. Try a different search.");
            });
        });
    }
    void card(BookSource b){
        LinearLayout card=r.box(true);r.pad(card,12,10);GlassUI.raised(r,card,20);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=r.dp(8);rows.addView(card,lp);
        card.addView(r.label(b.title,19,INK,true));if(!b.author.isEmpty())card.addView(r.label(b.author,14,MUTED,false));
        if(!b.lang.isEmpty())card.addView(r.label(Languages.label(b.lang),13,MUTED,false));
        if(b.id.startsWith("ol:")){
            card.addView(r.actionButton("Find downloadable editions",()->{source=0;language="";sourceButton.setText(OnlineCatalog.NAMES[0]+" ▾");languageButton.setVisibility(View.VISIBLE);languageButton.setText("All languages ▾");search.setText(b.title);restart();},true),-1,-2);
            card.addView(r.actionButton("Check availability",()->Discover.openExternal(r,"https://openlibrary.org"+b.id.substring(3)),false),-1,-2);return;
        }
        TextView button=r.actionButton(saved(b)!=null?"Read":"Download",()->{
            String id=saved(b);
            if(id!=null){dismiss();if(r.shelf!=null&&r.shelf.isShowing())r.shelf.dismiss();r.openReader();r.n.open(id);}
            else{DownloadWork.book(r,b);Ui.notifyUser(b.included()?"Opening included book":"Added to downloads");r.downloads();}
        },true);card.addView(button,-1,-2);bookButtons.put(b,button);
    }
    String saved(BookSource b){String id=Ui.prefs().getString("catalog."+b.id,null);return id!=null&&r.getSharedPreferences("books",0).contains(id)&&new File(r.getFilesDir(),id).isFile()?id:null;}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&!closed)for(Map.Entry<BookSource,TextView> e:bookButtons.entrySet())e.getValue().setText(saved(e.getKey())!=null?"Read":"Download");}
    @Override public void dismiss(){closed=true;revision++;if(deadline!=null)main.removeCallbacks(deadline);if(task!=null)task.cancel(true);executor.shutdownNow();super.dismiss();}
}
