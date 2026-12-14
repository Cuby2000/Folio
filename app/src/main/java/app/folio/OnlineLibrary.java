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
    final Reader r;ExecutorService executor=Executors.newFixedThreadPool(8);
    final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    Runnable deadline;ProgressBar spinner;List<BookSource> localMatches;
    int source=-1,revision;String language="",query="",cursor="";boolean loading,closed;
    final List<Future<?>> tasks=new ArrayList<>();final Map<Integer,String> cursors=new LinkedHashMap<>();int outstanding,failed,cachedCount;EditText search;TextView sourceButton,languageButton,status,more;LinearLayout rows;ScrollView scroll;
    final Set<String> seen=new HashSet<>();final Map<BookSource,TextView> bookButtons=new LinkedHashMap<>();
    OnlineLibrary(Reader r){super(r);this.r=r;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);root.setBackground(GlassUI.backdrop(r));r.pad(root,16,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left+r.dp(16),i.top+r.dp(12),i.right+r.dp(16),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Online library",26,INK,true));head.addView(r.actionButton("Back",this::dismiss,false));
        sourceButton=r.actionButton("All sources ▾",this::chooseSource,false);root.addView(sourceButton,-1,-2);
        LinearLayout input=r.box(false);root.addView(input,-1,-2);search=Controls.input(r);search.setSingleLine(true);search.setHint("Title, author or topic");search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);r.flex(input,search);
        input.addView(r.actionButton("Search",this::restart,true));search.setOnEditorActionListener((v,i,event)->{restart();return true;});
        languageButton=r.actionButton("All languages ▾",this::chooseLanguage,false);root.addView(languageButton,-1,-2);
        LinearLayout state=r.box(false);root.addView(state,-1,-2);spinner=new ProgressBar(r);spinner.setVisibility(View.GONE);state.addView(spinner,r.dp(24),r.dp(24));status=r.label("",14,MUTED,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);r.pad(status,8,7);r.flex(state,status);
        scroll=new ScrollView(r);rows=r.box(true);rows.setGravity(Gravity.TOP);scroll.addView(rows,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        more=r.actionButton("Load more",()->load(false),false);root.addView(more,-1,-2);more.setVisibility(View.GONE);
        setContentView(root);root.setFocusableInTouchMode(true);root.requestFocus();restart();
    }
    void chooseSource(){
        String[] labels=new String[OnlineCatalog.NAMES.length+1];labels[0]="All sources";System.arraycopy(OnlineCatalog.NAMES,0,labels,1,OnlineCatalog.NAMES.length);
        new FolioSheet.Builder(r).setTitle("Optional source filter").setSingleChoiceItems(labels,source+1,(d,i)->{source=i-1;sourceButton.setText(labels[i]+" ▾");restart();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void chooseLanguage(){
        ArrayList<String> codes=new ArrayList<>(Arrays.asList(OnlineCatalog.WIKI_LANGS));codes.add(0,"");
        String[] labels=new String[codes.size()];for(int i=0;i<codes.size();i++)labels[i]=codes.get(i).isEmpty()?"All languages":Languages.label(codes.get(i));
        new FolioSheet.Builder(r).setTitle("Book language").setSingleChoiceItems(labels,Math.max(0,codes.indexOf(language)),(d,i)->{language=codes.get(i);languageButton.setText(labels[i]+" ▾");restart();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void restart(){
        String value=search.getText().toString().trim();if(value.length()>180){status.setText("Use a shorter search.");return;}
        cancelRequest();revision++;loading=false;localMatches=null;query=value;cursor="";seen.clear();bookButtons.clear();rows.removeAllViews();scroll.scrollTo(0,0);cursors.clear();
        search.clearFocus();r.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        for(int p=0;p<OnlineCatalog.NAMES.length;p++)if((source<0||source==p)&&(!(p==3||p==5)||!query.isEmpty()))cursors.put(p,"");
        if(cursors.isEmpty()){status.setText("Enter a title, author or research topic.");more.setVisibility(View.GONE);return;}load(true);
    }
    void cancelRequest(){
        if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}
        for(Future<?> f:tasks)f.cancel(true);tasks.clear();executor.shutdownNow();executor=Executors.newFixedThreadPool(8);
        if(spinner!=null)spinner.setVisibility(View.GONE);
    }
    void load(boolean initial){
        if(closed||loading||cursors.isEmpty())return;
        loading=true;int ticket=++revision;String q=query,lang=language;
        Map<Integer,String> round=new LinkedHashMap<>(cursors);outstanding=round.size();failed=0;cachedCount=0;
        status.setText("Searching "+outstanding+" catalogs…");spinner.setVisibility(View.VISIBLE);more.setVisibility(View.GONE);
        Set<Integer> pending=new HashSet<>(round.keySet());
        deadline=()->{if(closed||ticket!=revision)return;failed+=pending.size();revision++;cancelRequest();finishRound();};
        main.postDelayed(deadline,22000);
        for(Map.Entry<Integer,String> item:round.entrySet()){
            int provider=item.getKey();String start=item.getValue();
            tasks.add(executor.submit(()->{
                OnlineCatalog.Page page=null;boolean cached=false;
                try{
                    if(provider==0){List<BookSource> matches=CatalogCache.matches(r.getApplicationContext(),q,lang);page=CatalogCache.page(matches,start);}
                    else{
                        page=OnlineCatalog.load(provider,q,lang,start);
                        CatalogCache.write(r.getApplicationContext(),provider,q,lang,start,page);
                    }
                }catch(Exception error){if(provider!=0){page=CatalogCache.read(r.getApplicationContext(),provider,q,lang,start);cached=page!=null;}}
                final OnlineCatalog.Page found=page;final boolean offline=cached;
                main.post(()->{
                    if(closed||ticket!=revision||r.isDestroyed()||!pending.remove(provider))return;
                    if(found==null)failed++;
                    else{
                        if(offline)cachedCount++;
                        for(BookSource book:found.books)if((lang.isEmpty()||book.lang.isEmpty()||Arrays.asList(book.lang.split(",")).contains(lang))&&seen.add(book.id))card(book);
                        if(found.next.isEmpty()||found.next.equals(start))cursors.remove(provider);else cursors.put(provider,found.next);
                    }
                    outstanding--;status.setText(seen.size()+" books and articles · "+outstanding+" catalogs loading");
                    if(outstanding==0){if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}tasks.clear();finishRound();}
                });
            }));
        }
    }
    void finishRound(){
        loading=false;spinner.setVisibility(View.GONE);more.setEnabled(true);
        status.setText(seen.size()+" results"+(cachedCount>0?" · "+cachedCount+" cached catalogs":"")+(failed>0?" · "+failed+" unavailable (retry)":""));
        more.setText(failed>0?"Load more / retry":"Load more");more.setVisibility(cursors.isEmpty()?View.GONE:View.VISIBLE);
        if(seen.isEmpty()&&cursors.isEmpty())status.setText("No matching books. Try another search.");
    }
    void card(BookSource b){
        LinearLayout card=r.box(true);r.pad(card,12,10);GlassUI.raised(r,card,20);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=r.dp(8);rows.addView(card,lp);
        LinearLayout header=r.box(false);card.addView(header,-1,-2);
        header.addView(CoverArt.view(r,b.id,b.coverUrl()),r.dp(58),r.dp(82));header.addView(new Space(r),r.dp(10),1);
        LinearLayout text=r.box(true);r.flex(header,text);
        text.addView(r.label(b.title,19,INK,true));if(!b.author.isEmpty())text.addView(r.label(b.author,14,MUTED,false));
        text.addView(r.label(b.provider()+(b.lang.isEmpty()?"":" · "+Languages.label(b.lang)),12,MUTED,false));
        if(b.id.startsWith("ug:")){
            card.addView(r.actionButton("Open free edition",()->Discover.openExternal(r,"https://unglue.it/api/id/work/"+b.id.substring(3)+"/"),true),-1,-2);return;
        }
        if(b.id.startsWith("ol:")){
            card.addView(r.actionButton("Find downloadable editions",()->{source=-1;language="";sourceButton.setText("All sources ▾");languageButton.setVisibility(View.VISIBLE);languageButton.setText("All languages ▾");search.setText(b.title);restart();},true),-1,-2);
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
    @Override public void dismiss(){closed=true;revision++;if(deadline!=null)main.removeCallbacks(deadline);for(Future<?> f:tasks)f.cancel(true);tasks.clear();executor.shutdownNow();super.dismiss();}
}
