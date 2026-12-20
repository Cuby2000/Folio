package app.folio;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

final class Bookshelf extends FolioScreen {
    private final Reader r;
    private final Narrator n;
    private LinearLayout list;
    private ScrollView scroll;
    private EditText search;
    private TextView recent,stars,az;
    private int mode;
    private String collection="";
    private TextView collectionButton;
    private Icons playingIcon;
    private TextView playingStatus;
    private View gauge;
    private TextView listStyle,shelfStyle,libraryOptions,savedAudioButton;
    private LinearLayout utilities,importActions;
    private boolean wooden;
    private int shelfWidth;
    private static final String STYLE_KEY="library.view.style";

    Bookshelf(Reader r,Narrator n){
        super(r);
        this.r=r;this.n=n;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        wooden="bookshelf".equals(n.prefs.getString(STYLE_KEY,"list"));
        Window w=getWindow();
        w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,8);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(8),i.right+r.dp(18),i.bottom+r.dp(8));return in;
        });
        setContentView(root);
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        TextView heading=r.label(Ui.s(R.string.ui_my_library),29,INK,true);heading.setTypeface(r.display);
        r.flex(top,heading);
        TextView close=r.actionButton(Reader.tr("Back","Volver","Înapoi","Retour"),this::dismiss,false);top.addView(close);
        LinearLayout styles=r.box(false);r.pad(styles,0,4);root.addView(styles,-1,-2);
        listStyle=r.actionButton(tr("List","Lista","Listă","Liste"),()->changeStyle(false),false);r.flex(styles,listStyle);
        styles.addView(new Space(r),r.dp(6),1);
        shelfStyle=r.actionButton(tr("Bookshelf","Estantería","Bibliotecă","Bibliothèque"),()->changeStyle(true),false);r.flex(styles,shelfStyle);
        styles.addView(new Space(r),r.dp(6),1);
        libraryOptions=r.actionButton(tr("Manage","Gestionar","Gestionare","Gérer"),this::libraryOptions,false);styles.addView(libraryOptions);
        utilities=r.box(true);root.addView(utilities,-1,-2);
        utilities.addView(r.actionButton("Online library",r::catalog,true),-1,-2);
        utilities.addView(r.actionButton("Scan phone downloads",()->DownloadScanner.launch(r),false),-1,-2);
        search=Controls.input(r);search.setTypeface(r.regular);search.setHint(Ui.s(R.string.ui_search_your_library));search.setTextSize(16);
        search.setHintTextColor(MUTED);search.setTextColor(INK);search.setSingleLine();
        search.setBackground(r.round(MINT,16));r.pad(search,16,12);root.addView(search,-1,-2);
        LinearLayout tabs=r.box(false);r.pad(tabs,0,10);root.addView(tabs,-1,-2);
        recent=filter(tabs,Ui.s(R.string.ui_recent),0);stars=filter(tabs,Ui.s(R.string.ui_saved),1);az=filter(tabs,"A–Z",2);
        collectionButton=r.actionButton("Collections: All books",this::chooseCollection,false);root.addView(collectionButton,-1,-2);
        savedAudioButton=r.actionButton("Saved audiobooks",()->{dismiss();r.audioLibrary();},false);root.addView(savedAudioButton,-1,-2);
        scroll=new ScrollView(r);scroll.setVerticalScrollBarEnabled(false);list=r.box(true);
        scroll.addView(list,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=r.box(false);importActions=actions;r.pad(actions,0,8);root.addView(actions,-1,-2);
        TextView file=r.chip(Ui.s(R.string.ui_open_file),()->{dismiss();r.pickFile();});
        file.setBackground(r.round(INK,12));file.setTextColor(Color.WHITE);file.setTextSize(15);
        r.pad(file,4,14);r.flex(actions,file);
        actions.addView(new Space(r),r.dp(10),1);
        TextView paste=r.chip(Ui.s(R.string.ui_paste_text),()->{dismiss();r.pasteText();});
        paste.setTextSize(15);r.pad(paste,4,14);r.flex(actions,paste);
        LinearLayout nav=r.mainNavigation(1,this::dismiss);root.addView(nav,-1,-2);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){render();}
        });
        list.addOnLayoutChangeListener((v,l,t,rr,bb,oldL,oldT,oldR,oldB)->{
            int measured=rr-l;
            if(wooden&&measured>0&&measured!=shelfWidth){shelfWidth=measured;list.post(()->{if(isShowing()&&wooden)render();});}
        });
        applyStyle();render();
    }
    private void changeStyle(boolean shelf){
        if(wooden==shelf)return;
        wooden=shelf;n.prefs.edit().putString(STYLE_KEY,shelf?"bookshelf":"list").apply();
        applyStyle();render();
    }
    private void applyStyle(){
        for(TextView t:new TextView[]{listStyle,shelfStyle}){
            boolean on=t==(wooden?shelfStyle:listStyle);
            t.setSelected(on);
            t.setBackground(GlassUI.ripple(r,GlassUI.solid(r,on?0xff654326:0xfff0ece6,12)));
            t.setTextColor(on?0xffffedc8:0xff493322);
        }
        utilities.setVisibility(wooden?View.GONE:View.VISIBLE);
        importActions.setVisibility(wooden?View.GONE:View.VISIBLE);
        savedAudioButton.setVisibility(wooden?View.GONE:View.VISIBLE);
        collectionButton.setVisibility(wooden?View.GONE:View.VISIBLE);
        libraryOptions.setContentDescription(collection.isEmpty()?"Manage library":"Manage library · Collection: "+collection);
        list.setGravity(Gravity.TOP);
        scroll.setFillViewport(wooden);
        scroll.setBackgroundColor(wooden?LibraryShelf.WOOD:Color.TRANSPARENT);
    }
    private void libraryOptions(){
        String[] names={"Online library","Scan phone downloads","Open file","Paste text","Saved audiobooks","Collections"};
        Runnable[] actions={r::catalog,()->DownloadScanner.launch(r),()->{dismiss();r.pickFile();},()->{dismiss();r.pasteText();},()->{dismiss();r.audioLibrary();},this::chooseCollection};
        new FolioSheet.Builder(r).setTitle("Manage library").setItems(names,(d,i)->actions[i].run()).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
    private void openSpine(String id,boolean play){
        if(n.making&&!id.equals(n.id)){Ui.notifyUser("This book is still generating. Pause the task before switching books.");return;}
        dismiss();r.openReader();
        if(id.equals(n.id)){if(play)n.play();}
        else n.open(id,play);
    }
    private void spineOptions(String id){
        ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> ops=new ArrayList<>();
        names.add("Open book");ops.add(()->openSpine(id,false));
        names.add("Listen");ops.add(()->openSpine(id,true));
        names.add(starred(id)?"Remove from favorites":"Add to favorites");ops.add(()->{n.prefs.edit().putBoolean("star."+id,!starred(id)).apply();render();});
        if(!Narrator.SAMPLE.equals(id)){
            names.add(Ui.s(R.string.ui_rename));ops.add(()->rename(id));
            names.add("Collections");ops.add(()->assignCollection(id));
            names.add(Ui.s(R.string.ui_remove_from_library));ops.add(()->remove(id));
        }
        new FolioSheet.Builder(r).setTitle(title(id)).setMessage(progress(id)).setItems(names.toArray(new String[0]),(d,i)->ops.get(i).run()).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
    private TextView filter(LinearLayout tabs,String title,int which){
        TextView t=r.chip(title,()->{mode=which;render();});
        r.pad(t,3,11);r.flex(tabs,t);return t;
    }
    private String title(String id){return n.books.getString(id,"The Lighthouse Keeper");}
    private boolean starred(String id){return n.prefs.getBoolean("star."+id,false);}
    private String progress(String id){
        if(n.prefs.getBoolean("done."+id,false))return Ui.s(R.string.ui_finished_replay);
        int pos=n.prefs.getInt(id,0),size=n.prefs.getInt("count."+id,0);
        if(size==0)return pos>0?Ui.s(R.string.ui_sentence)+(pos+1):Ui.s(R.string.ui_not_started);
        return Math.round(100f*pos/size)+"%  ·  "+(pos+1)+Ui.s(R.string.ui_of)+size;
    }
    private void render(){
        int i=0;
        for(TextView t:new TextView[]{recent,stars,az}){
            boolean on=i++==mode;
            t.setBackground(r.round(on?INK:PAPER,12));t.setTextColor(on?Color.WHITE:MUTED);t.setSelected(on);
        }
        playingIcon=null;playingStatus=null;gauge=null;
        list.removeAllViews();scroll.scrollTo(0,0);
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<String> ids=new ArrayList<>(n.books.getAll().keySet());if(!ids.contains(Narrator.SAMPLE))ids.add(Narrator.SAMPLE);
        ids.removeIf(key->(mode==1 && !starred(key)) || !title(key).toLowerCase(Locale.ROOT).contains(query)||(!collection.isEmpty()&&!n.prefs.getStringSet("collection."+collection,Collections.emptySet()).contains(key)));
        Comparator<String> byTitle=Comparator.comparing(this::title,String.CASE_INSENSITIVE_ORDER);
        if(mode==2)ids.sort(byTitle);
        else ids.sort(Comparator.comparingLong((String k)->n.prefs.getLong("recent."+k,0L)).reversed().thenComparing(byTitle));
        if(wooden){
            TextView count=r.label(ids.size()+" "+tr(ids.size()==1?"book":"books","libros","cărți","livres")+(collection.isEmpty()?"":" · "+collection),13,LibraryShelf.GOLD,true);r.pad(count,10,9);
            list.addView(count,-1,-2);
            if(ids.isEmpty()){
                TextView empty=r.label(tr("No matching books","No hay libros coincidentes","Nicio carte găsită","Aucun livre trouvé"),16,LibraryShelf.GOLD,false);empty.setGravity(Gravity.CENTER);r.pad(empty,12,30);list.addView(empty,-1,-2);
            }else{
                int width=list.getWidth();if(width<=0)width=r.dp(Math.max(1,r.getResources().getConfiguration().screenWidthDp-36));
                shelfWidth=width;
                LibraryShelf.fill(r,list,ids,width,this::title,this::starred,n.id,id->openSpine(id,false),this::spineOptions);
                TextView hint=r.label(tr("Tap a spine to read · Hold for book options","Toca un lomo para leer · Mantén pulsado para opciones","Atinge cotorul pentru lectură · Ține apăsat pentru opțiuni","Touchez un dos pour lire · Maintenez pour les options"),12,LibraryShelf.GOLD,false);
                r.pad(hint,10,12);hint.setGravity(Gravity.CENTER);list.addView(hint,-1,-2);
            }
            return;
        }
        if(mode==0 && query.isEmpty() && ids.remove(n.id))feature();
        if(!ids.isEmpty()){
            TextView count=r.label(mode==0 && query.isEmpty()?Ui.s(R.string.ui_more_to_read):Ui.s(R.string.ui_books)+ids.size(),11,MUTED,true);
            count.setLetterSpacing(.12f);r.pad(count,4,12);list.addView(count);
            for(String id:ids)book(id);
        }else{
            String hint=!query.isEmpty()?Ui.s(R.string.ui_no_local_match_tap_discover_books_to):mode==1?
                Ui.s(R.string.ui_tap_the_star_on_a_book_to_save_it_he):Ui.s(R.string.ui_open_a_pdf_epub_or_text_document_or);
            TextView t=r.label(hint,16,MUTED,false);r.pad(t,12,26);t.setGravity(Gravity.CENTER);list.addView(t);
        }
        update();
    }
    void update(){
        if(playingIcon==null)return;
        playingIcon.type=n.playing?"Pause":"Play";
        playingIcon.setContentDescription(Ui.icon(playingIcon.type)+" "+n.title);playingIcon.invalidate();
        playingStatus.setText((n.playing?Ui.s(R.string.ui_playing):"")+progress(n.id));
        gauge.setScaleX(n.prefs.getBoolean("done."+n.id,false)?1f:(float)n.pos/Math.max(1,n.lines.size()));
    }
    private void feature(){
        String id=n.id;
        LinearLayout card=r.box(true);card.setBackground(r.round(INK,22));r.pad(card,18,12);
        list.addView(card,-1,-2);card.setOnClickListener(v->{dismiss();r.openReader();});
        LinearLayout tools=r.box(false);card.addView(tools,-1,-2);
        TextView label=r.label(Ui.s(R.string.ui_current_book),11,0xffd9e6fa,true);label.setLetterSpacing(.14f);r.flex(tools,label);
        actions(tools,id,true);
        LinearLayout core=r.box(false);card.addView(core,-1,-2);
        core.addView(CoverArt.saved(r,id),r.dp(52),r.dp(72));
        LinearLayout words=r.box(true);r.pad(words,12,6);r.flex(core,words);
        TextView name=r.label(n.title,23,Color.WHITE,true);name.setTypeface(r.display);
        name.setMaxLines(3);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
        playingStatus=r.label("",13,0xffe8edf4,false);r.pad(playingStatus,0,8);words.addView(playingStatus);
        playingIcon=r.icon(core,"Play",54,0xffe4edff,INK,()->{if(n.playing)n.pause();else{n.play();dismiss();r.openReader();}});
        FrameLayout meter=new FrameLayout(r);meter.setBackground(r.round(0xff7399c6,4));card.addView(meter,-1,r.dp(5));
        gauge=new View(r);gauge.setBackground(r.round(0xffe4edff,4));gauge.setPivotX(0);meter.addView(gauge,-1,-1);
        card.addView(new Space(r),1,r.dp(7));
    }
    private List<String> collections(){
        List<String> names=new ArrayList<>();for(String key:n.prefs.getAll().keySet())if(key.startsWith("collection."))names.add(key.substring(11));
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);return names;
    }
    private void chooseCollection(){
        List<String> names=collections();names.add(0,"All books");
        new FolioSheet.Builder(r).setTitle("Collections").setItems(names.toArray(new String[0]),(d,i)->{collection=i==0?"":names.get(i);collectionButton.setText("Collections: "+names.get(i));applyStyle();render();}).setNeutralButton("New collection",(d,i)->newCollection(null)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    private void newCollection(String book){
        EditText name=Controls.input(r);name.setSingleLine(true);name.setHint("Collection name");
        new FolioSheet.Builder(r).setTitle("New collection").setView(name).setPositiveButton("Create",(d,i)->{
            String value=name.getText().toString().trim();if(value.isEmpty()||value.length()>80)return;
            Set<String> ids=new HashSet<>(n.prefs.getStringSet("collection."+value,Collections.emptySet()));if(book!=null)ids.add(book);
            n.prefs.edit().putStringSet("collection."+value,ids).apply();collection=value;collectionButton.setText("Collections: "+value);applyStyle();render();
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    private void assignCollection(String key){
        List<String> names=collections();String[] labels=new String[names.size()];
        for(int i=0;i<labels.length;i++)labels[i]=(n.prefs.getStringSet("collection."+names.get(i),Collections.emptySet()).contains(key)?"✓ ":"")+names.get(i);
        new FolioSheet.Builder(r).setTitle("Add / remove from collection").setItems(labels,(d,i)->{
            String name=names.get(i);Set<String> ids=new HashSet<>(n.prefs.getStringSet("collection."+name,Collections.emptySet()));if(!ids.remove(key))ids.add(key);
            n.prefs.edit().putStringSet("collection."+name,ids).apply();render();
        }).setNeutralButton("New collection",(d,i)->newCollection(key)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    private void actions(LinearLayout l,String key,boolean dark){
        TextView star=r.label(starred(key)?"★":"☆",24,dark?0xffe4edff:INK,false);
        star.setGravity(Gravity.CENTER);star.setContentDescription(starred(key)?Ui.s(R.string.ui_unsave):Ui.s(R.string.ui_save_to_favorites));
        l.addView(star,r.dp(48),r.dp(48));
        star.setOnClickListener(v->{
            boolean on=!starred(key);n.prefs.edit().putBoolean("star."+key,on).apply();
            if(mode==1)render();else{star.setText(on?"★":"☆");star.setContentDescription(on?Ui.s(R.string.ui_unsave):Ui.s(R.string.ui_save_to_favorites));}
        });
        if(Narrator.SAMPLE.equals(key))return;
        TextView menu=r.label("⋮",23,dark?Color.WHITE:INK,true);menu.setGravity(Gravity.CENTER);
        menu.setContentDescription(Ui.s(R.string.ui_options_for)+title(key));l.addView(menu,r.dp(48),r.dp(48));
        menu.setOnClickListener(v->{
            new FolioSheet.Builder(r).setTitle(title(key))
                .setItems(new String[]{Ui.s(R.string.ui_rename),"Collections",Ui.s(R.string.ui_remove_from_library)},(d,i)->{
                    if(i==0)rename(key);else if(i==1)assignCollection(key);else remove(key);
                }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
        });
    }
    private void book(String key){
        LinearLayout card=r.box(true);r.pad(card,10,6);
        GlassUI.raised(r,card,24);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.bottomMargin=r.dp(9);list.addView(card,params);
        LinearLayout core=r.box(false);card.addView(core,-1,-2);
        String title=title(key);
        View cover=CoverArt.saved(r,key);
        core.addView(cover,r.dp(46),r.dp(62));
        LinearLayout words=r.box(true);r.pad(words,12,4);r.flex(core,words);
        TextView name=r.label(title,17,INK,true);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
        TextView info=r.label(progress(key),13,MUTED,false);r.pad(info,0,3);words.addView(info);
        card.setOnClickListener(v->{dismiss();r.openReader();if(!key.equals(n.id))n.open(key);});
        r.icon(core,"Play",48,MINT,INK,()->{dismiss();r.openReader();if(key.equals(n.id))n.play();else n.open(key,true);});
        LinearLayout footer=r.box(false);card.addView(footer,-1,-2);
        int speaker=n.prefs.getInt("speaker."+key,n.prefs.getInt("neuralVoice",n.speaker));
        float rate=n.prefs.getFloat("rate."+key,n.prefs.getFloat("speed",1f));
        String lang=n.language(key);
        r.flex(footer,r.label((lang.isEmpty()?"":Ui.language(lang)+" · ")+Ui.voice(speaker)+"  ·  "+r.rate(rate),13,MUTED,true));actions(footer,key,false);
    }
    private void rename(String key){
        EditText input=Controls.input(r);input.setSingleLine();input.setText(title(key));input.selectAll();
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.ui_rename_book)).setView(input).setNegativeButton(Ui.s(R.string.ui_cancel),null)
            .setPositiveButton(Ui.s(R.string.ui_save),(d,i)->{
                String text=input.getText().toString().trim();if(text.isEmpty())return;
                n.books.edit().putString(key,text).apply();
                if(key.equals(n.id)){n.title=text;r.shown=null;n.metadata();n.refresh();}
                render();
            }).show();
    }
    private void remove(String key){
        new FolioSheet.Builder(r).setTitle("Move "+title(key)+" to recently removed?")
            .setMessage("Your text and notes will be kept until you permanently delete the book from Recently removed.")
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).setPositiveButton("Move to trash",(d,i)->{
                String name=title(key);
                if(!r.getSharedPreferences("bookTrash",0).edit().putString(key,name).commit())return;
                if(!n.books.edit().remove(key).commit()){r.getSharedPreferences("bookTrash",0).edit().remove(key).apply();return;}
                if(key.equals(n.id)){n.prefs.edit().putString("last",Narrator.SAMPLE).apply();dismiss();r.openReader();n.open(Narrator.SAMPLE);}
                else if(isShowing())render();
                Ui.notifyUser("Book moved to Recently removed. You can restore it there.");
            }).show();
    }
}
