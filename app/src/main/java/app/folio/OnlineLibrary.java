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
    final Reader r;ExecutorService executor=Executors.newFixedThreadPool(12);
    final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    Runnable deadline;ProgressBar spinner;List<BookSource> localMatches;
    int source=-1,revision;boolean popular=true;String language="",query="",cursor="";boolean loading,closed;
    final List<Future<?>> tasks=new ArrayList<>();final Map<Integer,String> cursors=new LinkedHashMap<>();int outstanding,failed,cachedCount;EditText search;TextView sourceButton,languageButton,status,more;LinearLayout rows;ScrollView scroll;
    final Set<String> seen=new HashSet<>();final Map<BookSource,TextView> bookButtons=new LinkedHashMap<>();
    TextView downloadsShortcut,popularTab,searchTab;LinearLayout searchBox;
    void refreshDownloads(){if(downloadsShortcut!=null)downloadsShortcut.setText(r.downloadsLabel());}
    OnlineLibrary(Reader r){super(r);this.r=r;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);root.setBackground(GlassUI.backdrop(r));r.pad(root,16,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left+r.dp(16),i.top+r.dp(12),i.right+r.dp(16),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Online library",26,INK,true));head.addView(r.actionButton("Back",this::dismiss,false));
        TextView catalogInfo=r.label("Free books · all catalogs in one place",13,MUTED,true);r.pad(catalogInfo,2,5);root.addView(catalogInfo,-1,-2);
        downloadsShortcut=r.actionButton(r.downloadsLabel(),r::downloads,false);root.addView(downloadsShortcut,-1,-2);
        LinearLayout tabs=r.box(false);root.addView(tabs,-1,-2);
        popularTab=r.actionButton("Popular books",()->switchMode(true),true);r.flex(tabs,popularTab);tabs.addView(new Space(r),r.dp(6),1);
        searchTab=r.actionButton("Search all books",()->switchMode(false),false);r.flex(tabs,searchTab);
        LinearLayout input=r.box(false);searchBox=input;root.addView(input,-1,-2);input.setVisibility(View.GONE);search=Controls.input(r);search.setSingleLine(true);search.setHint("Title, author or topic");search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);r.flex(input,search);
        input.addView(r.actionButton("Search",this::restart,true));search.setOnEditorActionListener((v,i,event)->{restart();return true;});
        languageButton=r.actionButton("All languages ▾",this::chooseLanguage,false);root.addView(languageButton,-1,-2);
        LinearLayout state=r.box(false);root.addView(state,-1,-2);spinner=new ProgressBar(r);spinner.setVisibility(View.GONE);state.addView(spinner,r.dp(24),r.dp(24));status=r.label("",14,MUTED,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);r.pad(status,8,7);r.flex(state,status);
        scroll=new ScrollView(r);rows=r.box(true);rows.setGravity(Gravity.TOP);scroll.addView(rows,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        more=r.actionButton("Load more",()->load(false),false);root.addView(more,-1,-2);more.setVisibility(View.GONE);
        setContentView(root);root.setFocusableInTouchMode(true);root.requestFocus();restart();refreshBooks.run();
    }
    void switchMode(boolean value){
        if(popular==value)return;popular=value;searchBox.setVisibility(value?View.GONE:View.VISIBLE);updateTabs();restart();
        if(!value){search.requestFocus();r.getSystemService(InputMethodManager.class).showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);}
    }
    void updateTabs(){
        popularTab.setSelected(popular);searchTab.setSelected(!popular);
        popularTab.setBackground(GlassUI.ripple(r,r.round(popular?INK:MINT,22)));popularTab.setTextColor(popular?android.graphics.Color.WHITE:INK);
        searchTab.setBackground(GlassUI.ripple(r,r.round(popular?MINT:INK,22)));searchTab.setTextColor(popular?INK:android.graphics.Color.WHITE);
    }
    void chooseLanguage(){
        ArrayList<String> codes=new ArrayList<>(Arrays.asList(OnlineCatalog.WIKI_LANGS));codes.add(0,"");
        String[] labels=new String[codes.size()];for(int i=0;i<codes.size();i++)labels[i]=codes.get(i).isEmpty()?"All languages":Languages.label(codes.get(i));
        new FolioSheet.Builder(r).setTitle("Book language").setSingleChoiceItems(labels,Math.max(0,codes.indexOf(language)),(d,i)->{language=codes.get(i);languageButton.setText(labels[i]+" ▾");restart();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void restart(){
        String value=popular?"":search.getText().toString().trim();if(value.length()>180){status.setText("Use a shorter search.");return;}
        cancelRequest();revision++;loading=false;localMatches=null;query=value;cursor="";seen.clear();bookButtons.clear();rows.removeAllViews();scroll.scrollTo(0,0);cursors.clear();
        search.clearFocus();r.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        if(popular)cursors.put(-1,"");else for(int p=0;p<OnlineCatalog.NAMES.length;p++)if(!(p==3||p==5)||!query.isEmpty())cursors.put(p,"");
        if(cursors.isEmpty()){status.setText("Enter a title, author or research topic.");more.setVisibility(View.GONE);return;}load(true);
    }
    void cancelRequest(){
        if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}
        for(Future<?> f:tasks)f.cancel(true);tasks.clear();executor.shutdownNow();executor=Executors.newFixedThreadPool(12);
        if(spinner!=null)spinner.setVisibility(View.GONE);
    }
    void load(boolean initial){
        if(closed||loading||cursors.isEmpty())return;
        loading=true;int ticket=++revision;String q=query,lang=language;boolean ranked=popular;
        Map<Integer,String> round=new LinkedHashMap<>(cursors);outstanding=round.size();failed=0;cachedCount=0;
        status.setText(ranked?"Loading most-downloaded classics…":"Searching "+outstanding+" catalogs…");spinner.setVisibility(View.VISIBLE);more.setVisibility(View.GONE);
        Set<Integer> pending=new HashSet<>(round.keySet());
        deadline=()->{if(closed||ticket!=revision)return;failed+=pending.size();revision++;cancelRequest();finishRound();};
        main.postDelayed(deadline,22000);
        for(Map.Entry<Integer,String> item:round.entrySet()){
            int provider=item.getKey();String start=item.getValue();
            tasks.add(executor.submit(()->{
                OnlineCatalog.Page page=null;boolean cached=false;
                try{
                    if(provider==-1){page=PopularBooks.load(r.getApplicationContext(),lang,start);}
                    else if(provider==0){List<BookSource> matches=CatalogCache.matches(r.getApplicationContext(),q,lang);page=CatalogCache.page(matches,start);}
                    else if(provider==8||provider==9){page=OpenBookCatalog.search(r.getApplicationContext(),provider,q,start);}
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
                    outstanding--;status.setText(ranked?"Popular books · "+seen.size()+" titles":seen.size()+" books and articles · "+outstanding+" catalogs loading");
                    if(outstanding==0){if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}tasks.clear();finishRound();}
                });
            }));
        }
    }
    void finishRound(){
        loading=false;spinner.setVisibility(View.GONE);more.setEnabled(true);
        status.setText((popular?"Popular classics · ":"")+seen.size()+" results"+(cachedCount>0?" · "+cachedCount+" cached catalogs":"")+(failed>0?" · "+failed+" unavailable (retry)":""));
        more.setText(failed>0?"Load more / retry":popular?"More popular books":"Load more");more.setVisibility(cursors.isEmpty()?View.GONE:View.VISIBLE);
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
        TextView button=r.actionButton(saved(b)!=null?"Read":"Download",()->{
            String id=saved(b);
            if(id!=null){dismiss();if(r.shelf!=null&&r.shelf.isShowing())r.shelf.dismiss();r.openReader();r.n.open(id);}
            else{DownloadWork.book(r,b);Ui.notifyUser(b.included()?"Opening included book":"Downloading to My library");TextView pending=bookButtons.get(b);if(pending!=null)pending.setText("Downloading…");}
        },true);card.addView(button,-1,-2);bookButtons.put(b,button);
    }
    final Runnable refreshBooks=new Runnable(){public void run(){if(closed)return;for(Map.Entry<BookSource,TextView> e:bookButtons.entrySet())if(saved(e.getKey())!=null)e.getValue().setText("Read");main.postDelayed(this,1500);}};
    String saved(BookSource b){String id=Ui.prefs().getString("catalog."+b.id,null);return id!=null&&r.getSharedPreferences("books",0).contains(id)&&new File(r.getFilesDir(),id).isFile()?id:null;}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&!closed)for(Map.Entry<BookSource,TextView> e:bookButtons.entrySet())e.getValue().setText(saved(e.getKey())!=null?"Read":"Download");}
    @Override public void dismiss(){closed=true;revision++;main.removeCallbacks(refreshBooks);if(deadline!=null)main.removeCallbacks(deadline);for(Future<?> f:tasks)f.cancel(true);tasks.clear();executor.shutdownNow();super.dismiss();}
}
