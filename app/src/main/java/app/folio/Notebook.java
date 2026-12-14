package app.folio;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import static app.folio.Reader.*;
import static app.folio.Ui.s;
import static app.folio.NoteStore.*;

final class Notebook extends FolioScreen {
    static final int LIST=-2,EXPORT=63;
    static final int[] light={0xffffedb7,0xffc9eddb,0xffe1d8fb};
    static final int[] ink={0xffc38913,0xff248466,0xff8052c6};
    static final int[] names={R.string.note_yellow,R.string.note_mint,R.string.note_violet};
    final Reader r;
    final NoteStore store;
    final Handler main=new Handler(Looper.getMainLooper());
    final List<Entry> entries=new ArrayList<>();
    final Map<Integer,Entry> visible=new HashMap<>();
    String source,query="",exportBook,exportQuery,restore;
    boolean ready,all,fromList;
    Entry pending;
    Editor editor;
    LinearLayout root;
    Runnable waiting;
    Notebook(Reader r,Bundle state){
        super(r);
        this.r=r;store=new NoteStore(r.getFilesDir());
        if(state!=null){
            exportBook=state.getString("exportBook");exportQuery=state.getString("exportQuery","");
            restore=state.getString("notes");all=state.getBoolean("allNotes");query=state.getString("noteQuery","");
        }
        IO.execute(()->{
            Result result=store.load();
            main.post(()->{
                if(r.isDestroyed())return;
                entries.addAll(result.entries);ready=true;
                if(result.damaged)Ui.notifyUser(s(R.string.note_read_error));
                refresh();
                if(waiting!=null){Runnable task=waiting;waiting=null;task.run();}
            });
        });
    }
    void state(Bundle b){
        b.putString("exportBook",exportBook);b.putString("exportQuery",exportQuery);
        if(isShowing()){
            b.putBoolean("allNotes",all);b.putString("noteQuery",query);
            b.putString("notes",editor==null?"list":editor.entry.key());
        }
    }
    void reloadAfterRestore(){
        IO.execute(()->{NoteStore.Result result=store.load();main.post(()->{if(r.isDestroyed())return;entries.clear();entries.addAll(result.entries);ready=true;refresh();if(isShowing()&&editor==null)list();});});
    }
    void refresh(){
        Narrator n=r.n;
        if(!ready||n==null||n.loading||n.id==null||r.shown==null||!r.shown.equals(n.id))return;
        source=n.archive==null?n.id:n.archive.book;
        visible.clear();
        for(Entry e:entries)if(e.book.equals(source)){
            int index=n.order==null?e.position:Arrays.binarySearch(n.order,e.position);
            if(index>=0 && index<n.lines.size() && n.lines.get(index).equals(e.quote))visible.put(index,e);
        }
        for(int i=0;i<r.rows.size();i++){
            Entry note=visible.get(r.page*PAGE+i);
            TextView line=r.rows.get(i);
            GradientDrawable mark=null;
            if(note!=null){
                mark=r.round(r.night?light[note.color]:ink[note.color],3);
                mark.setBounds(0,0,r.dp(4),r.dp(26));
            }
            if(line!=r.current)shade(line,r.page*PAGE+i);
            line.setCompoundDrawablePadding(r.dp(7));
            line.setCompoundDrawables(null,null,mark,null);
        }
        if(restore!=null){
            String key=restore;restore=null;
            main.post(()->{
                if(r.isDestroyed()||isShowing())return;
                open(LIST);
                for(Entry e:entries)if(e.key().equals(key)&&isShowing()){edit(e,true);break;}
            });
        }
    }
    void shade(TextView line,int index){
        Entry e=visible.get(index);
        int[] dark={0xff493a20,0xff1b4037,0xff3a3055};
        line.setBackground(e==null?null:r.round(r.night?dark[e.color]:light[e.color],9));
    }
    Entry at(int index){
        if(index==BOOK){
            for(Entry e:entries)if(e.book.equals(source)&&e.position==BOOK)return e;
        }else if(visible.containsKey(index))return visible.get(index);
        Narrator n=r.n;
        int pos=index==BOOK||n.order==null?index:n.order[index];
        return new Entry(source,n.books.getString(source,n.archive==null?n.title:n.archive.title),
            pos,index==BOOK?"":n.lines.get(index),"",0,0);
    }
    void open(int index){
        if(r.n==null||r.n.loading||r.busy||r.n.making||r.n.lines.isEmpty())return;
        if(!ready){waiting=()->open(index);return;}
        if(index>=r.n.lines.size())return;
        r.n.pause();refresh();if(source==null)return;
        if(!isShowing())show();
        if(index==LIST)list();else edit(at(index),false);
    }
    protected void onCreate(Bundle state){
        super.onCreate(state);setCanceledOnTouchOutside(false);
        Window w=getWindow();w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,10);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(10),i.right+r.dp(18),i.bottom+r.dp(10));return in;
        });
        setContentView(root);
    }
    public void cancel(){onBackPressed();}
    public void onBackPressed(){
        if(editor==null)dismiss();
        else editor.leave(fromList?this::list:this::dismiss);
    }
    void heading(String text){
        root.removeAllViews();
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        TextView title=r.label(text,25,INK,true);title.setTypeface(r.display);r.flex(top,title);
        TextView done=r.chip(s(R.string.ui_done),this::onBackPressed);
        done.setTextColor(Color.WHITE);done.setBackground(r.round(INK,14));top.addView(done);
    }
    String title(Entry e){return r.getSharedPreferences("books",0).getString(e.book,e.title);}
    Entry named(Entry e){
        String current=title(e);
        return current.equals(e.title)?e:new Entry(e.book,current,e.position,e.quote,e.text,e.color,e.modified);
    }
    String locator(Entry e){return e.position==BOOK?s(R.string.note_book):s(R.string.ui_sentence)+(e.position+1);}
    EditText input(int hint,int size){
        EditText v=new EditText(r);v.setTypeface(r.regular);v.setTextSize(size);v.setHint(hint);
        v.setTextColor(INK);v.setHintTextColor(MUTED);v.setBackground(r.round(Color.WHITE,12));r.pad(v,12,12);
        return v;
    }
    static void watch(EditText view,Runnable change){
        view.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable text){change.run();}
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
        });
    }
    void list(){
        r.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);
        editor=null;heading(s(R.string.notes));
        LinearLayout tabs=r.box(false);r.pad(tabs,0,10);root.addView(tabs,-1,-2);
        for(boolean scope:new boolean[]{false,true}){
            TextView t=r.chip(s(scope?R.string.note_all:R.string.note_current),()->{all=scope;list();});
            t.setBackground(r.round(scope==all?MINT:PAPER,12));r.flex(tabs,t);
        }
        EditText search=input(R.string.note_search,15);search.setSingleLine();search.setText(query);
        root.addView(search,-1,-2);
        root.addView(r.actionButton("Saved drawings in current book",()->{dismiss();r.drawings();},false),-1,-2);
        root.addView(r.actionButton("Recently removed notes",this::removed,false),-1,-2);
        ScrollView scroll=new ScrollView(r);LinearLayout results=r.box(true);scroll.addView(results,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=r.box(false);root.addView(bottom,-1,-2);
        for(int index:new int[]{r.n.pos,BOOK}){
            TextView button=r.chip(s(index==BOOK?R.string.note_book:R.string.note_here),()->edit(at(index),true));
            button.setSingleLine(false);r.pad(button,4,8);r.flex(bottom,button);
        }
        TextView export=r.chip(s(R.string.ui_export),this::exportNotes);export.setBackgroundColor(PAPER);bottom.addView(export);
        LinearLayout nav=r.mainNavigation(3,this::dismiss);root.addView(nav,-1,-2);if(GlassUI.blur()){root.removeView(bottom);root.removeView(nav);LinearLayout footer=r.box(true);root.addView(footer,-1,-2);GlassUI.floatBar(r,bottom);footer.addView(bottom,-1,-2);footer.addView(nav,-1,-2);LiquidSurface.mount(r,root,scroll,footer);}
        Runnable filter=()->{
            query=search.getText().toString();results.removeAllViews();scroll.scrollTo(0,0);
            for(Entry e:entries){
                if((!all&&!e.book.equals(source))||!named(e).matches(query))continue;
                LinearLayout card=r.box(true);r.pad(card,12,12);card.setBackground(r.round(light[e.color],12));
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=r.dp(10);
                results.addView(card,params);
                TextView meta=r.label(title(e)+" · "+locator(e),12,INK,true);meta.setMaxLines(2);card.addView(meta);
                if(!e.quote.isEmpty()){
                    TextView quote=r.label("“"+e.quote+"”",16,INK,false);quote.setTypeface(r.prose);quote.setMaxLines(2);
                    quote.setEllipsize(TextUtils.TruncateAt.END);r.pad(quote,0,5);card.addView(quote);
                }
                if(!e.text.isEmpty()){
                    TextView text=r.label(e.text,15,INK,true);text.setMaxLines(4);text.setEllipsize(TextUtils.TruncateAt.END);card.addView(text);
                }
                card.setOnClickListener(v->edit(e,true));
            }
            export.setEnabled(results.getChildCount()>0);export.setAlpha(export.isEnabled()?1:.45f);
            if(!export.isEnabled()){
                TextView empty=r.label(s(query.isEmpty()?R.string.note_empty:R.string.ui_no_matches_found),16,MUTED,false);
                r.pad(empty,8,22);results.addView(empty);
            }
        };
        watch(search,filter);filter.run();
    }
    void removed(){
        IO.execute(()->{List<Entry> gone=store.removed();main.post(()->{
            if(!isShowing()||r.isDestroyed())return;
            if(gone.isEmpty()){Ui.notifyUser("No recently removed notes");return;}
            String[] titles=new String[gone.size()];for(int i=0;i<titles.length;i++){Entry e=gone.get(i);titles[i]=title(e)+" · "+locator(e)+"\n"+e.text.substring(0,Math.min(100,e.text.length()));}
            new FolioSheet.Builder(r).setTitle("Restore a removed note").setItems(titles,(d,i)->{
                Entry e=gone.get(i);IO.execute(()->{try{store.restore(e);main.post(()->{entries.add(0,e);refresh();if(isShowing()&&editor==null)list();Ui.notifyUser("Note restored");});}catch(IOException ex){Ui.notifyUser("Could not restore; a newer note may already exist.");}});
            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
        });});
    }
    void edit(Entry e,boolean backToList){
        fromList=backToList;editor=new Editor(e);
    }
    void jump(Entry e){
        dismiss();r.openReader();
        if(!source.equals(e.book)){
            if(!r.n.books.contains(e.book)&&!Narrator.SAMPLE.equals(e.book)){
                pending=null;Ui.notifyUser(s(R.string.note_lost));return;
            }
            r.n.open(e.book);
            pending=e;
        }else{pending=e;follow();}
    }
    void follow(){
        if(pending==null||r.n.loading)return;
        Entry e=pending;pending=null;
        int i=e.book.equals(source)?e.locate(r.n.lines,r.n.order):-2;
        if(i>=0)r.jump(i);
        else if(i==-2){
            if(r.n.archive!=null && (r.n.books.contains(e.book)||Narrator.SAMPLE.equals(e.book))){
                r.n.open(e.book);pending=e;
            }else Ui.notifyUser(s(R.string.note_lost));
        }
    }
    void exportNotes(){
        exportBook=all?"":source;exportQuery=query;
        Intent pick=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"Folio "+s(R.string.notes)+".txt");
        try{r.startActivityForResult(pick,EXPORT);}
        catch(ActivityNotFoundException ex){Ui.notifyUser(s(R.string.ui_export_failed_check_available_space));}
    }
    void write(Uri uri){
        String book=exportBook,filter=exportQuery;
        if(book==null)return;
        IO.execute(()->{
            try{
                Result result=store.load();
                if(result.damaged)throw new IOException();
                result.entries.replaceAll(this::named);
                result.entries.removeIf(e->(!book.isEmpty()&&!e.book.equals(book))||!e.matches(filter));
                if(result.entries.isEmpty())throw new IOException();
                try(OutputStream out=r.getContentResolver().openOutputStream(uri,"wt")){
                    NoteStore.export(out,result.entries,s(R.string.note_book),s(R.string.ui_sentence));
                }
                main.post(()->Ui.notifyUser(s(R.string.note_exported)));
            }catch(Exception e){main.post(()->Ui.notifyUser(s(R.string.ui_export_failed_check_available_space)));}
        });
    }
    final class Editor {
        final Entry entry;
        final TextView status,quote,remove;
        final EditText body;
        final TextView[] colors=new TextView[3];
        int color;
        volatile int revision;
        boolean saved,dirty,failed,deleting,queued;
        Runnable after;
        final Runnable commit=()->write(false);
        Editor(Entry e){
            entry=e;color=e.color;saved=e.modified!=0;
            heading(locator(e));
            ScrollView scroll=new ScrollView(r);LinearLayout page=r.box(true);scroll.addView(page,-1,-2);
            root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            TextView name=r.label(title(e),14,MUTED,true);r.pad(name,2,9);name.setMaxLines(2);page.addView(name);
            quote=r.label(e.quote.isEmpty()?s(R.string.note_book):"“"+e.quote+"”",17,INK,false);
            quote.setTypeface(r.prose);quote.setMaxLines(4);quote.setEllipsize(TextUtils.TruncateAt.END);
            quote.setOnClickListener(v->quote.setMaxLines(quote.getMaxLines()==4?100:4));
            r.pad(quote,12,12);page.addView(quote,-1,-2);
            LinearLayout palette=r.box(false);r.pad(palette,0,6);page.addView(palette,-1,-2);
            for(int i=0;i<3;i++){
                int which=i;
                colors[i]=r.chip("●",()->{color=which;paint();changed();});
                colors[i].setTextSize(21);colors[i].setTextColor(ink[i]);
                colors[i].setContentDescription(s(R.string.note_highlight)+" · "+s(names[i]));
                palette.addView(colors[i],r.dp(48),r.dp(48));
            }
            status=r.label("",13,MUTED,true);r.pad(status,8,0);r.flex(palette,status);
            status.setOnClickListener(v->{if(failed)write(deleting);});
            body=input(R.string.note_hint,17);body.setGravity(Gravity.TOP|Gravity.START);
            body.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            body.setMinLines(6);body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(50000)});
            body.setText(e.text);body.setSelection(body.length());page.addView(body,-1,-2);
            watch(body,this::changed);
            page.addView(r.actionButton(tr("Write by hand","Escribir a mano","Scrie de mână","Écrire à la main"),()->{
                Handwriting hand=new Handwriting(r,text->{if(editor!=this||!isShowing())return;int start=Math.max(0,body.getSelectionStart()),end=Math.max(0,body.getSelectionEnd());body.getText().replace(Math.min(start,end),Math.max(start,end),text+" ");});hand.show();
            },false),-1,-2);
            page.addView(r.actionButton(tr("Dictionary","Diccionario","Dicționar","Dictionnaire"),()->{int a=body.getSelectionStart(),b=body.getSelectionEnd();r.dictionary(a>=0&&b>=0&&a!=b?body.getText().subSequence(Math.min(a,b),Math.max(a,b)).toString():"");},false),-1,-2);
            LinearLayout actions=r.box(false);r.pad(actions,0,5);root.addView(actions,-1,-2);
            TextView listButton=r.chip(s(R.string.notes),()->leave(Notebook.this::list));r.flex(actions,listButton);
            if(e.position!=BOOK){
                TextView go=r.chip(s(R.string.note_jump),()->leave(()->jump(entry)));r.flex(actions,go);
            }
            remove=r.chip(s(R.string.ui_delete_137),this::confirmDelete);
            remove.setTextColor(0xff992d21);remove.setBackgroundColor(PAPER);r.flex(actions,remove);
            for(int i=0;i<actions.getChildCount();i++){
                TextView action=(TextView)actions.getChildAt(i);action.setSingleLine(false);r.pad(action,3,8);
            }
            if(e.position!=BOOK&&source.equals(e.book)){
                TextView bookmark=r.chip(s(R.string.ui_bookmarks_114),()->leave(()->{
                    int i=e.locate(r.n.lines,r.n.order);
                    if(i<0){Ui.notifyUser(s(R.string.note_lost));return;}
                    dismiss();r.jump(i);new ReadingTools(r).bookmarks();
                }));
                bookmark.setBackgroundColor(PAPER);page.addView(bookmark);
            }
            paint();indicator();
        }
        void paint(){
            quote.setBackground(r.round(light[color],10));
            for(int i=0;i<3;i++){
                colors[i].setSelected(i==color);colors[i].setText(i==color?"✓":"●");
                colors[i].setBackground(r.round(color==i?light[i]:PAPER,24));
            }
        }
        void indicator(){
            status.setText(s(failed?R.string.note_failed:dirty?R.string.note_saving:saved?R.string.note_saved:R.string.note_auto));
            status.setTextColor(failed?ORANGE:MUTED);
            remove.setEnabled(saved||dirty);remove.setAlpha(remove.isEnabled()?1:.4f);
        }
        void changed(){
            if(deleting)return;
            revision++;failed=false;dirty=true;queued=true;indicator();
            main.removeCallbacks(commit);main.postDelayed(commit,250);
        }
        void leave(Runnable next){
            if(deleting&&!failed)return;
            if(failed){
                new FolioSheet.Builder(r).setMessage(s(R.string.note_failed))
                    .setPositiveButton(s(R.string.ui_retry),(d,i)->{after=next;write(deleting);})
                    .setNegativeButton(s(R.string.note_discard),(d,i)->next.run()).show();return;
            }
            if(!dirty){next.run();return;}
            after=next;if(queued)write(false);
        }
        void confirmDelete(){
            new FolioSheet.Builder(r).setTitle(s(R.string.note_remove))
                .setNegativeButton(s(R.string.ui_cancel),null)
                .setPositiveButton(s(R.string.ui_delete_137),(d,i)->{
                    after=fromList?Notebook.this::list:Notebook.this::dismiss;
                    write(true);
                }).show();
        }
        void write(boolean delete){
            main.removeCallbacks(commit);queued=false;
            int ticket=++revision;
            deleting=delete;dirty=true;failed=false;indicator();
            if(delete)body.setEnabled(false);
            Entry snapshot=new Entry(entry.book,title(entry),entry.position,entry.quote,body.getText().toString(),color,System.currentTimeMillis());
            IO.execute(()->{
                if(ticket!=revision)return;
                try{
                    if(delete)store.delete(snapshot);else store.save(snapshot);
                    main.post(()->{
                        if(ticket!=revision||r.isDestroyed())return;
                        dirty=false;saved=!delete;
                        String key=entry.key();entries.removeIf(x->x.key().equals(key));
                        if(saved)entries.add(0,snapshot);
                        refresh();indicator();
                        if(after!=null){Runnable task=after;after=null;task.run();}
                    });
                }catch(IOException|SecurityException error){
                    main.post(()->{
                        if(ticket!=revision)return;
                        failed=true;after=null;indicator();
                        Ui.notifyUser(s(R.string.note_failed));
                    });
                }
            });
        }
    }
    void flush(){
        if(editor!=null&&editor.dirty&&!editor.failed&&!editor.deleting&&editor.queued)editor.write(false);
    }
    public void dismiss(){
        flush();editor=null;
        super.dismiss();
    }
}
