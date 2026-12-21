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
    private LibraryLayoutSwitch layouts;

    Bookshelf(Reader r,Narrator n){
        super(r);
        this.r=r;this.n=n;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        Window w=getWindow();
        w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(Themes.dark()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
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
        r.icon(top,"Add document",38,0,INK,()->{dismiss();r.add();});
        r.icon(top,"More",38,0,INK,()->new FolioSheet.Builder(r).setTitle("Library")
            .setItems(new String[]{"Open file","Paste text","Scan phone downloads","Saved audiobooks","Online library","Library layout"},(d,i)->{
                if(i!=5)dismiss();
                switch(i){
                    case 0:r.pickFile();break;
                    case 1:r.pasteText();break;
                    case 2:DownloadScanner.launch(r);break;
                    case 3:r.audioLibrary();break;
                    case 4:r.catalog();break;
                    case 5:r.libraryLayout();break;
                }
            }).show());
        r.icon(top,"Close",36,0,INK,this::dismiss);
        search=Controls.input(r);search.setTypeface(r.regular);search.setHint(Ui.s(R.string.ui_search_your_library));search.setTextSize(16);
        search.setHintTextColor(MUTED);search.setTextColor(INK);search.setSingleLine();
        search.setBackground(r.round(MINT,16));r.pad(search,16,12);root.addView(search,-1,-2);
        LinearLayout tabs=r.box(false);r.pad(tabs,0,4);root.addView(tabs,-1,-2);
        recent=filter(tabs,Ui.s(R.string.ui_recent),0);stars=filter(tabs,Ui.s(R.string.ui_saved),1);az=filter(tabs,"A–Z",2);
        collectionButton=r.chip("Collections",this::chooseCollection);
        r.pad(collectionButton,4,6);r.flex(tabs,collectionButton);
        layouts=new LibraryLayoutSwitch(r);LinearLayout.LayoutParams layoutParams=new LinearLayout.LayoutParams(-1,-2);layoutParams.bottomMargin=r.dp(7);root.addView(layouts,layoutParams);
        scroll=new ScrollView(r);scroll.setVerticalScrollBarEnabled(false);list=r.box(true);
        scroll.addView(list,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        list.addOnLayoutChangeListener((v,l,t,right,bottom,oldL,oldT,oldRight,oldBottom)->{
            if(right-l!=oldRight-oldL&&right-l>0)list.post(()->{if(isShowing())render();});
        });
        LinearLayout nav=r.mainNavigation(1,this::dismiss);root.addView(nav,-1,-2);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){render();}
        });
        render();
    }
    private TextView filter(LinearLayout tabs,String title,int which){
        TextView t=r.chip(title,()->{mode=which;render();});
        r.pad(t,3,6);r.flex(tabs,t);return t;
    }
    private String title(String id){return BookEditions.title(n,id);}
    private boolean starred(String id){return BookEditions.members(n,id).stream().anyMatch(k->n.prefs.getBoolean("star."+k,false));}
    private String progress(String id){
        if(n.prefs.getBoolean("done."+id,false))return Ui.s(R.string.ui_finished_replay);
        int pos=n.prefs.getInt(id,0),size=n.prefs.getInt("count."+id,0);
        if(size==0)return pos>0?Ui.s(R.string.ui_sentence)+(pos+1):Ui.s(R.string.ui_not_started);
        return Math.round(100f*pos/size)+"%  ·  "+(pos+1)+Ui.s(R.string.ui_of)+size;
    }
    void refreshLayout(){render();}
    private void render(){
        int i=0;
        for(TextView t:new TextView[]{recent,stars,az}){
            boolean on=i++==mode;
            t.setBackground(r.round(on?INK:PAPER,12));t.setTextColor(on?Color.WHITE:MUTED);t.setSelected(on);
        }
        layouts.refresh();
        playingIcon=null;playingStatus=null;gauge=null;
        list.removeAllViews();scroll.scrollTo(0,0);
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<String> ids=BookEditions.groups(n,true);
        ids.removeIf(key->(mode==1 && !starred(key)) || !BookEditions.matches(n,key,query)||(!collection.isEmpty()&&Collections.disjoint(BookEditions.members(n,key),n.prefs.getStringSet("collection."+collection,Collections.emptySet()))));
        Comparator<String> byTitle=Comparator.comparing(this::title,String.CASE_INSENSITIVE_ORDER);
        if(mode==2)ids.sort(byTitle);
        else ids.sort(Comparator.comparingLong((String k)->BookEditions.recentTime(n,k)).reversed().thenComparing(byTitle));
        String layout=LibraryLayoutSwitch.selected();
        boolean antique=LibraryArrangement.SHELF.equals(layout),grid=LibraryArrangement.GRID.equals(layout);
        boolean featured=!antique&&!grid&&mode==0&&query.isEmpty()&&n.archive==null&&ids.remove(BookEditions.representative(n,n.id));
        if(featured)feature();
        if(!ids.isEmpty()){
            TextView count=r.label(featured?Ui.s(R.string.ui_more_to_read):ids.size()+(ids.size()==1?" book":" books"),11,MUTED,true);
            count.setLetterSpacing(.12f);r.pad(count,4,12);list.addView(count);
            int width=list.getWidth()>0?list.getWidth():r.getResources().getDisplayMetrics().widthPixels-r.dp(36);
            if(antique){
                LibraryShelf.fill(r,list,ids,width,this::title,this::starred,BookEditions.representative(n,n.id),id->{dismiss();r.selectBook(id,false);},this::spineOptions);
            }else if(grid){
                LibraryShelf.grid(r,list,ids,width,this::title,this::starred,BookEditions.representative(n,n.id),
                    id->{dismiss();r.selectBook(id,false);},id->{dismiss();r.selectBook(id,true);},this::spineOptions);
            }else for(String id:ids)book(id);
        }else if(!featured){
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
        list.addView(card,-1,-2);card.setOnClickListener(v->{dismiss();r.selectBook(id,false);});
        LinearLayout tools=r.box(false);card.addView(tools,-1,-2);
        TextView label=r.label(Ui.s(R.string.ui_current_book),11,0xffd9e6fa,true);label.setLetterSpacing(.14f);r.flex(tools,label);
        actions(tools,BookEditions.representative(n,id),true);
        LinearLayout core=r.box(false);card.addView(core,-1,-2);
        core.addView(CoverArt.saved(r,id),r.dp(76),r.dp(104));
        LinearLayout words=r.box(true);r.pad(words,12,6);r.flex(core,words);
        TextView name=r.label(title(id),23,Color.WHITE,true);name.setTypeface(r.display);
        name.setMaxLines(3);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
        TextView recording=r.label("",12,0xfff3cf9d,true);words.addView(recording);r.recorded.bind(recording,id);
        playingStatus=r.label("",13,0xffe8edf4,false);r.pad(playingStatus,0,8);words.addView(playingStatus);
        playingIcon=r.icon(core,"Play",48,0xfff3cf9d,0xff211c17,()->{if(n.playing)n.pause();else{dismiss();r.selectBook(id,true);}});
        FrameLayout meter=new FrameLayout(r);meter.setBackground(r.round(0xff74685e,4));card.addView(meter,-1,r.dp(5));
        gauge=new View(r);gauge.setBackground(r.round(0xfff3cf9d,4));gauge.setPivotX(0);meter.addView(gauge,-1,-1);
        card.addView(new Space(r),1,r.dp(7));
    }
    private List<String> collections(){
        List<String> names=new ArrayList<>();for(String key:n.prefs.getAll().keySet())if(key.startsWith("collection."))names.add(key.substring(11));
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);return names;
    }
    private void chooseCollection(){
        List<String> names=collections();names.add(0,"All books");
        new FolioSheet.Builder(r).setTitle("Collections").setItems(names.toArray(new String[0]),(d,i)->{collection=i==0?"":names.get(i);collectionButton.setText(i==0?"Collections":names.get(i));render();}).setNeutralButton("New collection",(d,i)->newCollection(null)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    private void newCollection(String book){
        EditText name=Controls.input(r);name.setSingleLine(true);name.setHint("Collection name");
        new FolioSheet.Builder(r).setTitle("New collection").setView(name).setPositiveButton("Create",(d,i)->{
            String value=name.getText().toString().trim();if(value.isEmpty()||value.length()>80)return;
            Set<String> ids=new HashSet<>(n.prefs.getStringSet("collection."+value,Collections.emptySet()));if(book!=null)ids.add(book);
            n.prefs.edit().putStringSet("collection."+value,ids).apply();collection=value;collectionButton.setText(value);render();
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
    void spineOptions(String key){
        new FolioSheet.Builder(r).setTitle(title(key))
            .setItems(new String[]{"Open book","Play audiobook",starred(key)?"Remove from favorites":"Add to favorites","Rename","Collections","Delete book"},(d,i)->{
                if(i==0||i==1){dismiss();r.selectBook(key,i==1);}
                else if(i==2){android.content.SharedPreferences.Editor edit=n.prefs.edit();boolean on=!starred(key);for(String id:BookEditions.members(n,key))edit.putBoolean("star."+id,on);edit.apply();render();}
                else if(i==3)rename(key);else if(i==4)assignCollection(key);else chooseRemoval(key);
            }).setNegativeButton("Cancel",null).show();
    }
    private void actions(LinearLayout l,String key,boolean dark){
        TextView star=r.label(starred(key)?"★":"☆",24,dark?0xfff3cf9d:INK,false);
        star.setGravity(Gravity.CENTER);star.setContentDescription(starred(key)?Ui.s(R.string.ui_unsave):Ui.s(R.string.ui_save_to_favorites));
        l.addView(star,r.dp(48),r.dp(48));
        star.setOnClickListener(v->{
            boolean on=!starred(key);android.content.SharedPreferences.Editor edit=n.prefs.edit();for(String id:BookEditions.members(n,key))edit.putBoolean("star."+id,on);edit.apply();
            if(mode==1)render();else{star.setText(on?"★":"☆");star.setContentDescription(on?Ui.s(R.string.ui_unsave):Ui.s(R.string.ui_save_to_favorites));}
        });
        if(Narrator.SAMPLE.equals(key))return;
        TextView delete=r.chip("Delete",()->chooseRemoval(key));r.pad(delete,8,4);l.addView(delete);
        TextView menu=r.label("⋮",23,dark?Color.WHITE:INK,true);menu.setGravity(Gravity.CENTER);
        menu.setContentDescription(Ui.s(R.string.ui_options_for)+title(key));l.addView(menu,r.dp(48),r.dp(48));
        menu.setOnClickListener(v->{
            new FolioSheet.Builder(r).setTitle(title(key))
                .setItems(new String[]{Ui.s(R.string.ui_rename),"Collections","Delete book"},(d,i)->{
                    if(i==0)rename(key);else if(i==1)assignCollection(key);else chooseRemoval(key);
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
        core.addView(cover,r.dp(74),r.dp(102));
        LinearLayout words=r.box(true);r.pad(words,12,4);r.flex(core,words);
        TextView name=r.label(title,18,INK,true);name.setTypeface(r.display);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
        if(!CoverArt.author(key).isEmpty())words.addView(r.label(CoverArt.author(key),13,MUTED,false));
        TextView info=r.label(progress(BookEditions.recent(n,key)),13,MUTED,false);r.pad(info,0,3);words.addView(info);
        TextView recording=r.label("",12,GlassUI.accent(),true);words.addView(recording);r.recorded.bind(recording,key);
        card.setOnClickListener(v->{dismiss();r.selectBook(key,false);});
        r.icon(core,"Play",48,MINT,INK,()->{dismiss();r.selectBook(key,true);});
        LinearLayout footer=r.box(false);card.addView(footer,-1,-2);
        int speaker=n.prefs.getInt("speaker."+key,n.prefs.getInt("neuralVoice",n.speaker));
        float rate=n.prefs.getFloat("rate."+key,n.prefs.getFloat("speed",1f));
        String lang=n.language(key);
        r.flex(footer,r.label(BookEditions.members(n,key).size()>1?BookEditions.languages(n,key):(lang.isEmpty()?"":Ui.language(lang)+" · ")+Ui.voice(speaker)+"  ·  "+r.rate(rate),13,MUTED,true));actions(footer,key,false);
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
    private void chooseRemoval(String key){BookEditions.choose(r,key,false,this::remove);}
    private void remove(String key){
        if(n.making||n.rendering()&&key.equals(n.renderJob.recording.book)){n.message("Stop audiobook generation before deleting this book.");return;}
        new FolioSheet.Builder(r).setTitle("Delete "+title(key)+" · "+BookEditions.language(n,key)+"?")
            .setMessage("The book moves to Recently removed. You can restore it or delete it permanently there. Saved audio and notes are kept.")
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).setPositiveButton("Move to trash",(d,i)->{
                if(n.making||n.rendering()&&key.equals(n.renderJob.recording.book)){n.message("Stop generation before deleting this book.");return;}
                String name=n.books.getString(key,title(key));
                if(!r.getSharedPreferences("bookTrash",0).edit().putString(key,name).commit())return;
                if(!n.books.edit().remove(key).commit()){r.getSharedPreferences("bookTrash",0).edit().remove(key).apply();return;}
                if(key.equals(n.id)){n.prefs.edit().putString("last",Narrator.SAMPLE).apply();dismiss();r.openReader();n.open(Narrator.SAMPLE);}
                else if(isShowing())render();
                Ui.notifyUser("Book moved to Recently removed. You can restore it there.");
            }).show();
    }
}
