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
import static app.folio.Ui.s;

final class Discover extends FolioScreen {
    final Reader r;
    final Narrator n;
    final ExecutorService local=Executors.newSingleThreadExecutor(),network=Executors.newFixedThreadPool(4);
    final ArrayList<Future<?>> requests=new ArrayList<>();
    final Set<String> seen=new HashSet<>();
    final Map<String,ArrayList<BookSource>> editionsByWork=new LinkedHashMap<>();
    final Map<String,TextView> alternateButtons=new HashMap<>();
    final List<String> failed=new ArrayList<>();
    List<BookSource> index;
    EditText field;
    TextView info,action,notice,open,clear;
    Controls.Meter meter;
    LinearLayout transfer;
    HorizontalScrollView strip;
    final Map<String,Runnable> repaint=new HashMap<>();
    static final int DOWNLOADS=-1;
    String lastSaved;
    LinearLayout tabs,rows;
    ScrollView scroll;
    int revision,pending,shelf;
    String query="";
    boolean fetching,articles;
    String languageFilter="";
    TextView mode,languageControl,categoryControl,sourceControl;
    String category="",sourceFilter="all",sort="popular";
    static final String[] genres={"All categories","Classics","Fiction","Short stories","Mystery","Thriller","Romance","Fantasy","Science fiction","Horror","Adventure","Biography","Memoir","History","Philosophy","Religion","Self-help","Psychology","Business","Economics","Politics","Science","Technology","Language learning","Poetry","Drama","Children"};
    static final String[] topics={"","classic","fiction","short stories","detective","thriller","romance","fantasy","science fiction","horror","adventure","biography","memoir","history","philosophy","religion","self-help","psychology","business","economics","politics","science","technology","language","poetry","drama","children"};
    FolioSheet problem;

    Discover(Reader r){
        super(r);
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
        TextView title=r.label(s(R.string.ui_discover),30,INK,true);title.setTypeface(r.display);r.flex(head,title);
        title.setSingleLine();title.setAutoSizeTextTypeUniformWithConfiguration(16,30,1,2);
        TextView more=r.chip(s(R.string.ui_sources),this::sources);more.setBackgroundColor(PAPER);head.addView(more);
        head.addView(r.actionButton(Reader.tr("Back","Volver","Înapoi","Retour"),this::dismiss,false));
        LinearLayout search=r.box(false);search.setBackground(r.round(Color.WHITE,16));r.pad(search,4,4);
        root.addView(search,-1,-2);
        root.setFocusableInTouchMode(true);root.requestFocus();
        field=Controls.input(r);field.setSingleLine();field.setHint(s(R.string.catalog_search));
        field.setBackgroundColor(Color.TRANSPARENT);field.setTextSize(15);r.pad(field,9,10);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);r.flex(search,field);
        clear=r.chip("×",()->{if(!fetching){field.setText("");submit();}});clear.setBackgroundColor(Color.TRANSPARENT);
        clear.setTextSize(21);clear.setContentDescription(s(R.string.clear_search));clear.setVisibility(View.GONE);
        search.addView(clear,r.dp(48),r.dp(48));
        Notebook.watch(field,()->clear.setVisibility(field.length()>0?View.VISIBLE:View.GONE));
        action=r.chip(s(R.string.ui_search),this::submit);action.setBackground(r.round(INK,12));action.setTextColor(Color.WHITE);
        search.addView(action);
        field.setOnFocusChangeListener((v,focus)->{
            if(focus && !fetching){
                info.setText(s(R.string.ui_search_sends_your_query_to_gutendex));info.setVisibility(View.VISIBLE);
            }
        });
        field.setOnEditorActionListener((v,i,e)->{submit();return true;});
        LinearLayout filters=r.box(false);root.addView(filters,-1,-2);
        mode=r.chip(Reader.tr("Books / articles","Libros / artículos","Cărți / articole","Livres / articles"),this::chooseMode);mode.setSingleLine(false);mode.setTextSize(15);r.flex(filters,mode);
        filters.addView(new Space(r),r.dp(6),1);
        languageControl=r.chip("",this::chooseLanguage);languageControl.setSingleLine(false);languageControl.setTextSize(15);r.flex(filters,languageControl);
        LinearLayout categories=r.box(false);root.addView(categories,-1,-2);
        categoryControl=r.actionButton("Categories",this::chooseCategory,false);r.flex(categories,categoryControl);
        sourceControl=r.actionButton("Source / sort",this::chooseSource,false);r.flex(categories,sourceControl);updateFilters();
        strip=new HorizontalScrollView(r);strip.setHorizontalScrollBarEnabled(false);
        tabs=r.box(false);strip.addView(tabs);r.pad(strip,0,8);root.addView(strip,-1,-2);
        tab(0,R.string.browse);tab(DOWNLOADS,R.string.downloaded_books);
        for(int i=1;i<Ui.shelves.length;i++)tab(i,Ui.shelves[i]);
        info=r.label("",14,MUTED,true);r.pad(info,3,8);root.addView(info,-1,-2);
        info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        info.setOnClickListener(v->{if(!failed.isEmpty())submit();});
        scroll=new ScrollView(r);rows=r.box(true);scroll.addView(rows,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        transfer=r.box(true);transfer.setBackground(r.round(INK,16));r.pad(transfer,14,10);
        root.addView(transfer,-1,-2);transfer.setVisibility(View.GONE);
        LinearLayout status=r.box(false);transfer.addView(status,-1,-2);
        notice=r.label("",14,Color.WHITE,true);notice.setMaxLines(3);notice.setEllipsize(TextUtils.TruncateAt.END);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);r.flex(status,notice);
        open=r.chip(s(R.string.ui_open),()->{if(lastSaved!=null){dismiss();r.openReader();n.open(lastSaved);}});
        status.addView(open);
        meter=new Controls.Meter(r,true);transfer.addView(meter,-1,r.dp(12));meter.setIndeterminate(true);
        root.addView(r.mainNavigation(2,this::dismiss),-1,-2);
        submit();
    }
    void tab(int id,int label){
        TextView t=r.chip(s(label),()->{
            if(!fetching){articles=false;category="";sourceFilter="all";languageFilter="";updateFilters();shelf=id;field.setText("");submit();}
        });
        t.setTag(id);tabs.addView(t);r.pad(t,13,8);
    }
    void updateFilters(){
        mode.setText(articles?Reader.tr("Articles ▾","Artículos ▾","Articole ▾","Articles ▾"):Reader.tr("Books ▾","Libros ▾","Cărți ▾","Livres ▾"));
        languageControl.setText((languageFilter.isEmpty()?Reader.tr("All languages","Todos los idiomas","Toate limbile","Toutes les langues"):Ui.language(languageFilter))+" ▾");
        languageControl.setVisibility(articles?View.GONE:View.VISIBLE);
        categoryControl.setVisibility(articles?View.GONE:View.VISIBLE);sourceControl.setVisibility(articles?View.GONE:View.VISIBLE);
        int at=Arrays.asList(topics).indexOf(category);categoryControl.setText((at<0?"Categories":genres[at])+" ▾");
    }
    void chooseCategory(){
        new FolioSheet.Builder(r).setTitle("Browse book categories").setSingleChoiceItems(genres,Math.max(0,Arrays.asList(topics).indexOf(category)),(d,i)->{category=topics[i];shelf=0;articles=false;sourceFilter=category.isEmpty()?"all":"gutenberg";updateFilters();submit();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void chooseSource(){
        new FolioSheet.Builder(r).setTitle("Catalog and order").setItems(new String[]{"All sources","Project Gutenberg","Wikisource (English)","Popular first","Gutenberg ID ascending","Gutenberg ID descending"},(d,i)->{
            if(i<3){sourceFilter=new String[]{"all","gutenberg","wiki"}[i];if(i==2){category="";languageFilter="";}}
            else{sort=new String[]{"popular","ascending","descending"}[i-3];sourceFilter="gutenberg";}updateFilters();submit();
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void chooseMode(){
        if(fetching)return;
        new FolioSheet.Builder(r).setTitle(Reader.tr("Search for","Buscar","Caută","Rechercher"))
            .setSingleChoiceItems(new String[]{Reader.tr("Books","Libros","Cărți","Livres"),Reader.tr("Scientific articles","Artículos científicos","Articole științifice","Articles scientifiques")},articles?1:0,(d,i)->{
                articles=i==1;shelf=0;category="";sourceFilter="all";languageFilter="";updateFilters();submit();
            }).show();
    }
    void chooseLanguage(){
        if(fetching)return;
        String[] codes={"","en","es","ro","fr","de","it","pt","ar","ru","zh","ja","nl","sv","pl","fi","el","hu","tr","uk"};
        String[] names=new String[codes.length];names[0]=Reader.tr("All languages","Todos los idiomas","Toate limbile","Toutes les langues");
        int selected=0;for(int i=1;i<codes.length;i++){names[i]=Ui.language(codes[i]);if(codes[i].equals(languageFilter))selected=i;}
        new FolioSheet.Builder(r).setTitle(Reader.tr("Book language","Idioma del libro","Limba cărții","Langue du livre"))
            .setSingleChoiceItems(names,selected,(d,i)->{languageFilter=codes[i];shelf=0;updateFilters();submit();}).show();
    }
    static void openExternal(Reader r,String url){
        try{r.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(android.content.ActivityNotFoundException e){r.n.message(Ui.s(R.string.ui_no_browser_available_242));}
    }
    static void editions(Reader r,String title){
        String[] codes={"","eng","spa","rum","fre","ger","ita","por","ara","rus","chi","jpn","hin"};
        String[] labels=new String[codes.length];labels[0]=Reader.tr("All languages","Todos los idiomas","Toate limbile","Toutes les langues");
        String[] display={"","en","es","ro","fr","de","it","pt","ar","ru","zh","ja","hi"};
        for(int i=1;i<codes.length;i++)labels[i]=Ui.language(display[i]);
        new FolioSheet.Builder(r).setTitle(Reader.tr("Find editions in another language","Buscar ediciones en otro idioma","Caută ediții în altă limbă","Chercher des éditions dans une autre langue"))
            .setItems(labels,(d,i)->findEditions(r,title,codes[i],display[i]))
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    static void findEditions(Reader r,String title,String code,String language){
        String query=title+(code.isEmpty()?"":" language:"+code);
        String browser="https://openlibrary.org/search?q="+android.net.Uri.encode(query);
        FolioSheet waiting=new FolioSheet.Builder(r).setTitle("Open Library")
            .setMessage(Reader.tr("Finding editions…","Buscando ediciones…","Se caută ediții…","Recherche d’éditions…"))
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
        new Thread(()->{
            ArrayList<String> names=new ArrayList<>(),keys=new ArrayList<>(),titles=new ArrayList<>();
            try{
                String url="https://openlibrary.org/search.json?limit=10&q="+BookSource.encode(query)+
                    "&fields=key,title,author_name,editions,editions.key,editions.title,editions.language,editions.ebook_access";
                org.json.JSONArray docs=new org.json.JSONObject(BookSource.get(url,2000000,15000)).getJSONArray("docs");
                for(int i=0;i<docs.length();i++){
                    org.json.JSONObject work=docs.getJSONObject(i),ed=work.optJSONObject("editions");
                    if(ed==null)continue;
                    org.json.JSONArray list=ed.optJSONArray("docs");
                    if(list==null)continue;
                    for(int j=0;j<list.length();j++){
                        org.json.JSONObject item=list.getJSONObject(j);String key=item.optString("key"),name=item.optString("title");
                        if(!key.matches("/books/OL[0-9]+M")||name.isEmpty()||keys.contains(key))continue;
                        org.json.JSONArray langs=item.optJSONArray("language");
                        boolean match=code.isEmpty();
                        if(langs!=null)for(int k=0;k<langs.length();k++)if(code.equals(langs.optString(k)))match=true;
                        if(!match)continue;
                        String access=item.optString("ebook_access");
                        String note="public".equals(access)?Reader.tr("Public ebook","Libro público","Carte publică","Livre public"):
                            "borrowable".equals(access)?Reader.tr("Borrow from library","Préstamo de biblioteca","Împrumut","Emprunt"):Reader.tr("Check availability","Ver disponibilidad","Verifică disponibilitatea","Vérifier la disponibilité");
                        org.json.JSONArray authors=work.optJSONArray("author_name");
                        names.add(name+"\n"+(authors==null?"":authors.optString(0)+" · ")+note);
                        keys.add(key);titles.add(name);
                    }
                }
            }catch(Exception ignored){}
            r.runOnUiThread(()->{
                if(r.isDestroyed()||r.isFinishing()||!waiting.isShowing())return;
                waiting.dismiss();
                if(names.isEmpty()){
                    new FolioSheet.Builder(r).setTitle("Open Library")
                        .setMessage(Reader.tr("No matching editions returned. Try the full catalog in your browser.","No se encontraron ediciones. Prueba el catálogo en el navegador.","Nu s-au găsit ediții. Încearcă în browser.","Aucune édition trouvée. Essayez le catalogue dans le navigateur."))
                        .setPositiveButton("Open Library",(d,i)->openExternal(r,browser)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();return;
                }
                new FolioSheet.Builder(r).setTitle(Reader.tr("Matching editions","Ediciones encontradas","Ediții găsite","Éditions trouvées"))
                    .setItems(names.toArray(new String[0]),(d,i)->{
                        new FolioSheet.Builder(r).setTitle(titles.get(i))
                            .setItems(new String[]{Reader.tr("Search free downloads in Folio","Buscar descargas libres en Folio","Caută descărcări libere în Folio","Chercher des téléchargements libres dans Folio"),"Open Library"},(dialog,j)->{
                                if(j==1){openExternal(r,"https://openlibrary.org"+keys.get(i));return;}
                                if(r.discover!=null&&r.discover.isShowing())r.discover.dismiss();
                                r.discover(titles.get(i));
                                if(r.discover!=null&&r.discover.isShowing()){r.discover.languageFilter=language;r.discover.updateFilters();r.discover.submit();}
                            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
                    }).setNeutralButton("Open Library",(d,i)->openExternal(r,browser)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
            });
        },"Open Library editions").start();
    }
    void sources(){
        if(fetching)return;
        String q=field.getText().toString().trim(),encoded=android.net.Uri.encode(q);
        String[] choices={"Open Library · "+Reader.tr("Other editions","Otras ediciones","Alte ediții","Autres éditions"),
            "Standard Ebooks · EPUB","ManyBooks · EPUB","Europe PMC · "+Reader.tr("Open-access articles","Artículos de acceso abierto","Articole cu acces deschis","Articles en libre accès"),
            "arXiv · "+Reader.tr("Research preprints","Prepublicaciones","Prepublicări","Prépublications"),"WeLib · "+Reader.tr("Browser only","Solo navegador","Doar browser","Navigateur uniquement"),Ui.s(R.string.ui_open_file_239)};
        problem=new FolioSheet.Builder(r).setTitle(Ui.s(R.string.ui_book_sources))
            .setMessage(Reader.tr("Open a catalog in your browser. Download available, authorized files, then import them into Folio.","Abre un catálogo en el navegador. Descarga los archivos autorizados e impórtalos en Folio.","Deschide un catalog în browser. Descarcă fișierele autorizate și importă-le în Folio.","Ouvre un catalogue dans le navigateur. Télécharge les fichiers autorisés et importe-les dans Folio."))
            .setItems(choices,(d,i)->{
                switch(i){
                    case 0:editions(r,q);break;
                    case 1:openExternal(r,"https://standardebooks.org/ebooks"+(q.isEmpty()?"":"?query="+encoded));break;
                    case 2:openExternal(r,"https://manybooks.net/");break;
                    case 3:articles=true;shelf=0;languageFilter="";updateFilters();submit();break;
                    case 4:openExternal(r,q.isEmpty()?"https://arxiv.org/":"https://arxiv.org/search/?query="+encoded+"&searchtype=all");break;
                    case 5:openExternal(r,"https://welib.org/");break;
                    case 6:dismiss();r.pickFile();break;
                }
            }).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
    void submit(){
        if(fetching)return;
        String q=field.getText().toString().trim();
        if(q.length()>180){n.message(Ui.s(R.string.ui_shorten_your_search_to_180_character));return;}
        field.clearFocus();
        r.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(),0);
        query=q;
        int token=++revision,section=shelf;
        for(Future<?> f:requests)f.cancel(true);
        requests.clear();repaint.clear();transfer.setVisibility(View.GONE);info.setVisibility(View.VISIBLE);failed.clear();seen.clear();editionsByWork.clear();alternateButtons.clear();rows.removeAllViews();scroll.scrollTo(0,0);
        for(int i=0;i<tabs.getChildCount();i++){
            TextView tab=(TextView)tabs.getChildAt(i);
            boolean selected=q.isEmpty()&&section==(Integer)tab.getTag();
            tab.setBackground(r.round(selected?INK:PAPER,12));tab.setSelected(selected);
            tab.setTextColor(selected?Color.WHITE:MUTED);
            if(selected)strip.post(()->strip.smoothScrollTo(Math.max(0,tab.getLeft()-r.dp(12)),0));
        }
        if(articles){
            if(q.isEmpty()){pending=0;info.setText(Reader.tr("Enter a topic or article title to search Europe PMC.","Escribe un tema o título para buscar en Europe PMC.","Introdu un subiect sau titlu pentru Europe PMC.","Saisissez un sujet ou titre pour Europe PMC."));return;}
            pending=1;info.setText("Europe PMC…");request(token,"Europe PMC",network,()->ResearchSource.search(q));return;
        }
        final String lang=languageFilter,topic=category,order=sort;
        if("wiki".equals(sourceFilter)){if(q.isEmpty()){pending=0;info.setText("Enter a title to search Wikisource.");return;}pending=1;request(token,"Wikisource",network,()->BookSource.online(q,true));return;}
        if(!topic.isEmpty()||!lang.isEmpty()&&q.isEmpty()||"gutenberg".equals(sourceFilter)){pending=1;info.setText("Searching Project Gutenberg…");request(token,"Gutendex",network,()->BookSource.browse(q,topic,lang,order));return;}
        pending=q.isEmpty()?1:lang.isEmpty()?3:2;
        info.setText(q.isEmpty()?Ui.s(R.string.ui_opening_collection):Ui.s(R.string.ui_searching_three_catalogs));
        request(token,"Project Gutenberg",local,()->{
            if(index==null)index=BookSource.catalog(r.getAssets().open("books/index.pack"));
            if(q.isEmpty()&&section==DOWNLOADS)return downloaded();
            if(q.isEmpty()&&section==0)return BookSource.featured(index);
            if(lang.isEmpty())return BookSource.find(index,q,section);
            List<BookSource> filtered=new ArrayList<>();for(BookSource book:index)if(Arrays.asList(book.lang.split(",")).contains(lang))filtered.add(book);
            return BookSource.find(filtered,q,section);
        });
        if(!q.isEmpty()){
            request(token,"Gutendex",network,()->BookSource.online(q,false,lang));
            if(lang.isEmpty())request(token,"Wikisource",network,()->BookSource.online(q,true));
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
                for(BookSource b:found)if(seen.add(b.id)){
                    if(query.isEmpty()&&shelf==0&&category.isEmpty()&&languageFilter.isEmpty()&&"all".equals(sourceFilter)){
                        if(b.id.equals("2680")){feature(b);continue;}
                        if(b.id.equals("4507"))heading(s(R.string.offline_books));
                        if(b.id.equals("35"))heading(s(R.string.more_books));
                    }
                    if(!b.id.startsWith("pmc:")&&!b.author.trim().isEmpty()){
                        String key=workKey(b);ArrayList<BookSource> group=editionsByWork.get(key);
                        if(group!=null){group.add(b);TextView button=alternateButtons.get(key);if(button!=null){button.setText("Available editions · "+group.size());button.setVisibility(View.VISIBLE);}continue;}
                        group=new ArrayList<>();group.add(b);editionsByWork.put(key,group);
                    }
                    row(b);
                }
                pending--;
                if(!fetching)status();
            });
        }));
    }
    List<BookSource> downloaded(){
        Map<String,String> keys=new HashMap<>();
        for(Map.Entry<String,?> pair:n.prefs.getAll().entrySet()){
            if(!pair.getKey().startsWith("catalog.")||!(pair.getValue() instanceof String))continue;
            String key=(String)pair.getValue();
            if(n.books.contains(key)&&new File(r.getFilesDir(),key).isFile())keys.put(pair.getKey().substring(8),key);
        }
        Map<String,String> authors=new HashMap<>();
        for(BookSource book:index)if(keys.containsKey(book.id))authors.put(book.id,book.author);
        List<BookSource> books=new ArrayList<>();
        for(String id:keys.keySet()){
            String key=keys.get(id);
            books.add(new BookSource(id,n.books.getString(key,""),authors.getOrDefault(id,""),n.language(key)));
        }
        books.sort(Comparator.comparingLong((BookSource b)->n.prefs.getLong("acquired."+b.id,0)).reversed());
        return books;
    }
    void status(){
        String msg="";
        if(pending>0)msg=seen.size()+s(R.string.ui_found_still_searching);
        else if(seen.isEmpty())msg=s(query.isEmpty()&&shelf==DOWNLOADS?R.string.download_hint:R.string.ui_no_downloadable_edition_found_try_an);
        else if(!query.isEmpty())msg=Ui.format(R.string.search_count,seen.size());
        else if(shelf!=0)msg=Ui.format(R.string.book_count,seen.size());
        if(field.hasFocus()&&query.isEmpty())msg=s(R.string.ui_search_sends_your_query_to_gutendex);
        if(!failed.isEmpty())msg+="\n"+TextUtils.join(", ",failed)+s(R.string.ui_unavailable_tap_here_to_retry);
        info.setVisibility(msg.isEmpty()?View.GONE:View.VISIBLE);
        info.setText(msg);info.setTextColor(failed.isEmpty()?MUTED:ORANGE);
    }
    void heading(String name){
        TextView h=r.label(name,22,INK,true);h.setTypeface(r.display);
        h.setPadding(0,r.dp(19),0,r.dp(5));rows.addView(h,-1,-2);
    }
    void feature(BookSource b){
        LinearLayout card=r.box(false);card.setBackground(r.round(INK,20));r.pad(card,17,19);rows.addView(card,-1,-2);
        LinearLayout text=r.box(true);r.flex(card,text);
        TextView badge=r.label(s(R.string.pick),11,0xffffbd91,true);badge.setLetterSpacing(.10f);text.addView(badge);
        TextView title=r.label(b.title,25,Color.WHITE,true);title.setTypeface(r.display);
        title.setSingleLine();title.setAutoSizeTextTypeUniformWithConfiguration(14,25,1,2);text.addView(title,-1,r.dp(40));
        TextView desc=r.label(s(R.string.pick_copy),14,0xffe1e7f0,false);r.pad(desc,0,9);text.addView(desc);
        TextView button=r.chip("",()->get(b));button.setBackground(r.round(0xffffc49b,13));button.setSingleLine(false);text.addView(button);
        card.addView(new Space(r),r.dp(14),1);
        FeaturedCover cover=new FeaturedCover(r);
        int wide=r.getResources().getConfiguration().screenWidthDp>365?94:68;
        card.addView(cover,r.dp(wide),r.dp(wide*144/100));
        card.setOnClickListener(v->get(b));
        repaint.put(b.id,()->button.setText(s(saved(b)!=null?R.string.ui_open:R.string.ui_download)));
        repaint.get(b.id).run();
    }
    String saved(BookSource b){
        String key=n.prefs.getString("catalog."+b.id,null);
        return key!=null && n.books.contains(key) && new File(r.getFilesDir(),key).isFile()?key:null;
    }
    static String workKey(BookSource b){return BookSource.norm(b.title).trim()+"\n"+BookSource.norm(b.author).trim()+"\n"+b.lang;}
    void chooseEdition(String key){ArrayList<BookSource> group=editionsByWork.get(key);if(group==null)return;
        String[] names=new String[group.size()];for(int i=0;i<names.length;i++){BookSource b=group.get(i);names[i]=(b.wiki()?"Wikisource":"Project Gutenberg #"+b.id)+(saved(b)!=null?" · In library":"");}
        new FolioSheet.Builder(r).setTitle("Available editions").setItems(names,(d,i)->get(group.get(i))).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();}
    void row(BookSource b){
        LinearLayout line=r.box(false);r.pad(line,GlassUI.enabled()?10:1,14);
        LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(-1,-2);if(GlassUI.enabled()){GlassUI.raised(r,line,24);cardParams.bottomMargin=r.dp(10);}rows.addView(line,cardParams);
        line.addView(new Artwork(r,"book"+b.id),r.dp(64),r.dp(89));
        LinearLayout text=r.box(true);r.pad(text,13,0);r.flex(line,text);
        String lang=Locale.forLanguageTag(b.lang.split(",")[0]).getDisplayLanguage(Ui.locale());
        TextView title=r.label(b.title,19,INK,true);title.setTypeface(r.display);
        title.setMaxLines(3);title.setEllipsize(TextUtils.TruncateAt.END);text.addView(title);
        if(!b.author.isEmpty()){
            TextView author=r.label(b.author,14,MUTED,false);author.setMaxLines(2);author.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(author);
        }
        LinearLayout footer=r.box(false);text.addView(footer,-1,-2);
        TextView meta=r.label("",12,MUTED,true);r.flex(footer,meta);
        TextView button=r.chip("",()->get(b));r.pad(button,9,6);button.setSingleLine(false);button.setMaxLines(2);
        button.setMaxWidth(r.dp(118));footer.addView(button);
        repaint.put(b.id,()->{
            boolean inLibrary=saved(b)!=null,available=inLibrary||b.included();
            String tag=inLibrary?s(R.string.ui_in_library):b.included()?s(R.string.ui_included):b.id.startsWith("pmc:")?"Europe PMC · "+b.id.substring(4):b.wiki()?"Wikisource":"Gutenberg #"+b.id;
            meta.setMaxLines(3);meta.setEllipsize(TextUtils.TruncateAt.END);meta.setText(tag+(lang.isEmpty()?"":"\n"+lang));meta.setTextColor(available?ORANGE:MUTED);
            button.setText(available?s(R.string.ui_open):"↓  "+s(R.string.ui_download));
            button.setBackground(r.round(available?MINT:INK,12));button.setTextColor(available?INK:Color.WHITE);
            button.setContentDescription(button.getText()+" · "+b.title);
        });
        repaint.get(b.id).run();
        TextView other=r.chip(Reader.tr("Other languages","Otros idiomas","Alte limbi","Autres langues"),()->editions(r,b.title));other.setSingleLine(false);other.setTextSize(14);if(!b.id.startsWith("pmc:"))text.addView(other,-1,-2);
        if(!b.id.startsWith("pmc:")&&!b.author.trim().isEmpty()){String key=workKey(b);TextView alternate=r.actionButton("Available editions",()->chooseEdition(key),false);alternate.setVisibility(View.GONE);text.addView(alternate,-1,-2);alternateButtons.put(key,alternate);}
        line.setOnClickListener(v->get(b));
        if(!GlassUI.enabled()){View rule=new View(r);rule.setBackgroundColor(0xffdcdedc);rows.addView(rule,-1,r.dp(1));}
    }
    void get(BookSource b){
        String known=saved(b);
        if(known!=null){dismiss();r.openReader();n.open(known);return;}
        DownloadWork.book(r,b);
        n.message(Reader.tr("Download added. You can leave Folio.","Descarga añadida.","Descărcare adăugată.","Téléchargement ajouté."));
        r.downloads();
    }
    public void dismiss(){
        revision++;
        if(problem!=null && problem.isShowing())problem.dismiss();
        local.shutdownNow();network.shutdownNow();
        super.dismiss();
    }
}
