package app.folio;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;

import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class Reader extends Activity {
    static final int PAPER=0xfffaf8f3,INK=0xff17263a,MUTED=0xff596376,MINT=0xffe7ebef,ORANGE=0xffbe4326;
    static final int PAGE=30;
    Narrator n;
    AudioLibrary recordings;
    TranslateBook translator;
    void translate(){
        if(n==null || n.id==null || n.loading || busy || n.making)return;
        if(n.archive!=null){n.message(Ui.s(R.string.ui_open_the_source_book_to_translate_it));return;}
        translator=new TranslateBook(this);translator.show();
    }
    Notebook notes;
    String exportDir;
    boolean night;
    void audioLibrary(){
        if(n==null || busy || n.loading || n.id==null || n.making)return;
        recordings=new AudioLibrary(this);
        recordings.show();
    }
    void chapters(){
        if(n==null||n.loading||n.making||n.archive!=null)return;
        List<Chapters.Entry> entries=n.chapters;
        if(entries.isEmpty())return;
        String[] labels=new String[entries.size()];
        for(int i=0;i<labels.length;i++){Chapters.Entry e=entries.get(i);labels[i]=e.title+" · "+Math.round(100f*e.position/Math.max(1,n.lines.size()))+"%";}
        final String book=n.id;
        new FolioSheet.Builder(this).setTitle(Ui.s(R.string.chapters)).setItems(labels,(d,i)->{if(n!=null&&book.equals(n.id))jump(entries.get(i).position);})
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void tools(){
        if(n!=null && !n.loading && n.id!=null && !n.making)new ReadingTools(this).show();
    }
    protected void onSaveInstanceState(Bundle out){
        notes.state(out);
        out.putString("export",exportDir);super.onSaveInstanceState(out);
    }
    LinearLayout body;
    ScrollView scroll;
    TextView counter,percent,voice,speed,current,follow;
    SeekBar bar;
    Icons play;
    String shown;
    int page=-1,selected=-1;
    boolean dragging,busy,tracking=true,checkingVoices,exporting;
    final ArrayList<TextView> rows=new ArrayList<>();
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    void pad(View v,int h,int y){v.setPadding(dp(h),dp(y),dp(h),dp(y));}
    LinearLayout box(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    Typeface display,prose,regular,strong;
    Typeface face(String name,int weight){
        Typeface font=new Typeface.Builder(getAssets(),"fonts/"+name+".ttf")
            .setFontVariationSettings("'wght' "+weight).build();
        return font==null?Typeface.DEFAULT:font;
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(bold?strong:regular);
        return t;
    }
    void flex(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    Icons icon(LinearLayout l,String type,int size,int bg,int fg,Runnable action){
        Icons v=new Icons(this,type,fg);if(action!=null)v.setTooltipText(Ui.icon(type));
        if(bg!=0)v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33777777),round(bg,size),null));
        if(action!=null)v.setOnClickListener(b->action.run());
        l.addView(v,dp(size),dp(size));return v;
    }
    Icons previous,next;
    LinearLayout navigation;
    void destination(int label,Runnable action){
        TextView t=chip(Ui.s(label),action);pad(t,2,6);t.setSingleLine(false);t.setMinHeight(dp(48));
        boolean add=label==R.string.nav_add;
        t.setBackground(round(add?INK:PAPER,12));t.setTextColor(add?Color.WHITE:INK);
        navigation.addView(t,new LinearLayout.LayoutParams(0,-2,1));
    }
    TextView chip(String s,Runnable action){
        TextView v=label(s,13,INK,true);v.setGravity(Gravity.CENTER);v.setBackground(round(MINT,12));pad(v,12,10);v.setMinHeight(dp(48));
        v.setSingleLine(true);v.setMinimumHeight(dp(48));v.setEllipsize(TextUtils.TruncateAt.END);
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22708098),null,round(Color.WHITE,12)));
        v.setOnClickListener(b->action.run());return v;
    }
    protected void attachBaseContext(Context base){super.attachBaseContext(Ui.localized(base));}
    protected void onCreate(Bundle b){
        super.onCreate(b);
        Ui.refresh();
        display=face("serif",650);prose=face("serif",400);
        regular=face("sans",400);strong=face("sans",650);
        if(b!=null)exportDir=b.getString("export");
        getWindow().setStatusBarColor(PAPER);getWindow().setNavigationBarColor(PAPER);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=box(true);root.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return in;
        });
        setContentView(root);
        navigation=box(false);pad(navigation,6,4);root.addView(navigation,-1,-2);
        destination(R.string.ui_library,this::library);
        destination(R.string.nav_audio,this::audioLibrary);
        destination(R.string.nav_tools,this::tools);
        destination(R.string.nav_add,this::add);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=box(true);pad(body,16,6);scroll.addView(body,-1,-2);
        scroll.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_MOVE && n!=null && n.playing){
                tracking=false;follow.setVisibility(View.VISIBLE);
            }
            return false;
        });
        LinearLayout panel=box(true);panel.setBackgroundColor(Color.WHITE);panel.setElevation(dp(5));pad(panel,10,5);
        root.addView(panel,-1,-2);
        LinearLayout info=box(false);panel.addView(info,-1,-2);
        counter=label(Ui.s(R.string.ui_opening),12,MUTED,true);flex(info,counter);
        follow=label(Ui.s(R.string.ui_follow_text),13,INK,true);pad(follow,8,4);follow.setVisibility(View.GONE);
        follow.setMinHeight(dp(48));follow.setOnClickListener(v->{track();center();});info.addView(follow);
        percent=label("",13,INK,true);info.addView(percent);
        bar=new SeekBar(this);Controls.slider(this,bar);
        bar.setContentDescription(Ui.s(R.string.ui_reading_position));panel.addView(bar,-1,dp(48));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onStopTrackingTouch(SeekBar b){dragging=false;jump(b.getProgress());}
            public void onProgressChanged(SeekBar b,int i,boolean user){
                if(user && n!=null){if(dragging)progress(i);else jump(i);}
            }
        });
        LinearLayout controls=box(false);controls.setGravity(Gravity.CENTER);panel.addView(controls,-1,-2);
        speed=chip("1×",this::speedMenu);speed.setBackgroundColor(Color.TRANSPARENT);speed.setTextSize(16);pad(speed,2,8);flex(controls,speed);
        previous=icon(controls,"Previous sentence",48,0,INK,()->{if(n!=null)jump(n.pos-1);});
        play=icon(controls,"Play",68,ORANGE,Color.WHITE,()->{
            if(n==null)return;
            if(n.playing)n.pause();
            else if(!n.castEnabled()&&!VoicePacks.installed(getNoBackupFilesDir(),n.speaker))voices();
            else{track();n.play();center();}
        });
        next=icon(controls,"Next sentence",48,0,INK,()->{if(n!=null)jump(n.pos+1);});
        voice=chip(Ui.s(R.string.ui_voice),()->{if(n!=null&&n.archive==null)new ReadingTools(this).voices();else voices();});
        voice.setBackgroundColor(Color.TRANSPARENT);pad(voice,3,6);voice.setSingleLine(false);voice.setMaxLines(2);
        voice.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,2);flex(controls,voice);
        notes=new Notebook(this,b);
        show();
        bindService(new Intent(this,Narrator.class),connection,BIND_AUTO_CREATE);
    }
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder link){
            n=((Narrator.Link)link).get();n.update=Reader.this::show;show();
        }
        public void onServiceDisconnected(ComponentName name){n=null;}
    };
    FolioSheet importProgress;
    protected void onDestroy(){
        if(castLab!=null&&castLab.isShowing())castLab.dismiss();
        if(notes.isShowing())notes.dismiss();
        if(importProgress!=null)importProgress.dismiss();
        if(translator!=null && translator.isShowing())translator.dismiss();
        if(recordings!=null && recordings.isShowing())recordings.dismiss();
        if(discover!=null && discover.isShowing())discover.dismiss();
        if(shelf!=null && shelf.isShowing())shelf.dismiss();
        if(n!=null)n.update=null;
        unbindService(connection);super.onDestroy();
    }
    void track(){tracking=true;follow.setVisibility(View.GONE);}
    void jump(int i){if(n!=null){track();n.seek(i);center();}}
    void progress(int i){
        int count=n.lines.size();
        counter.setText(Ui.s(R.string.ui_sentence)+(i+1)+Ui.s(R.string.ui_of)+count);
        percent.setText(Math.round(i*100f/Math.max(1,count-1))+"%");
    }
    void show(){
        boolean available=n!=null&&!busy&&!n.loading&&!n.making&&n.id!=null;
        for(int i=0;i<navigation.getChildCount();i++)navigation.getChildAt(i).setEnabled(available);
        for(View control:new View[]{play,bar,speed,voice})control.setEnabled(available);
        previous.setEnabled(available&&n.pos>0);next.setEnabled(available&&n.pos+1<n.lines.size());
        previous.setAlpha(previous.isEnabled()?1f:.35f);next.setAlpha(next.isEnabled()?1f:.35f);
        if(n==null)return;
        if(shelf!=null && shelf.isShowing())shelf.update();
        play.type=n.playing?"Pause":"Play";play.setContentDescription(Ui.icon(play.type));play.invalidate();
        if(n.playing && n.prefs.getBoolean("awake",true))getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        speed.setVisibility(n.archive==null?View.VISIBLE:View.INVISIBLE);
        speed.setText(rate(n.speed));speed.setContentDescription(Ui.s(R.string.ui_reading_speed)+" "+rate(n.speed));
        night=n.prefs.getBoolean("night",false);
        if(busy||n.loading||n.lines.isEmpty()){counter.setText(exporting?Ui.s(R.string.ui_exporting_wav):busy?Ui.s(R.string.ui_importing):Ui.s(R.string.ui_opening));return;}
        if(dragging)return;
        bar.setMax(n.lines.size()-1);bar.setProgress(n.pos);progress(n.pos);
        if(n.neural.waiting && n.archive==null)counter.setText(Ui.s(R.string.ui_preparing)+Ui.voice(n.speaker)+"…");
        if(n.prefs.getStringSet("marks."+n.id,Collections.emptySet()).contains(""+n.pos))counter.setText("★ "+counter.getText());
        if(n.sleepAt>0 || n.afterSentence)percent.setText(Ui.s(R.string.ui_timer)+percent.getText());
        String voiceLabel=n.archive!=null?Ui.s(R.string.ui_source):n.castEnabled()?Ui.s(R.string.cast_label):Ui.s(R.string.ui_voice_n)+Ui.voice(n.speaker);

        if(!voiceLabel.contentEquals(voice.getText()))voice.setText(voiceLabel);
        voice.setContentDescription(n.archive==null?Ui.s(R.string.ui_choose_voice)+Ui.voice(n.speaker):Ui.s(R.string.ui_open_source_book));
        if(!n.id.equals(shown)||page!=n.pos/PAGE){
            shown=n.id;page=n.pos/PAGE;selected=-1;track();render();notes.refresh();
        }
        boolean changed=selected!=n.pos;
        if(changed){
            if(selected>=0){
                notes.shade(current,selected);current.setTextColor(night?0xffe6eee9:0xff333b49);current.setText(n.lines.get(selected));
            }
            selected=n.pos;current=rows.get(selected%PAGE);
            current.setBackground(round(night?0xff33445b:0xffffe8d5,9));current.setTextColor(night?Color.WHITE:INK);
        }
        SpannableString s=new SpannableString(n.lines.get(selected));
        if(n.end>n.start && n.start>=0 && n.end<=s.length())
            s.setSpan(new BackgroundColorSpan(night?0xffa53e28:0xffffb480),n.start,n.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        current.setText(s);
        if(tracking && (changed || n.end>0))center();
        notes.follow();
    }
    void center(){
        scroll.post(()->{
            if(current==null || n==null || current.getLayout()==null || !tracking)return;
            int y=current.getTop()+current.getPaddingTop()+current.getLayout().getLineTop(
                current.getLayout().getLineForOffset(Math.min(current.length(),Math.max(0,n.start))));
            int local=y-scroll.getScrollY(),height=scroll.getHeight();
            if(selected==0 && n.start==0 && y<height-40)scroll.scrollTo(0,0);
            else if(local<8 || local>height*.65f)scroll.smoothScrollTo(0,Math.max(0,y-height/4));
        });
    }
    void render(){
        scroll.setBackgroundColor(night?0xff101b2a:PAPER);
        body.removeAllViews();rows.clear();
        int first=page*PAGE,last=Math.min(n.lines.size(),first+PAGE);
        LinearLayout art=box(false);pad(art,10,10);body.addView(art,-1,-2);
        art.addView(new Artwork(this,n.id),dp(64),dp(90));
        LinearLayout captions=box(true);pad(captions,18,6);
        TextView tag=label(n.id.equals(Narrator.SAMPLE)?Ui.s(R.string.ui_folio_original):Ui.s(R.string.ui_now_reading),11,night?0xffffbc96:ORANGE,true);
        tag.setLetterSpacing(.13f);captions.addView(tag);
        TextView title=label(n.title,24,night?Color.WHITE:INK,true);title.setTypeface(display);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        captions.addView(title);
        flex(art,captions);
        String hintText=n.archive!=null?Ui.s(R.string.ui_saved_audio_30)+Ui.recordingVoice(n.archive)+" · "+rate(n.speed):
            !n.family(n.id).equals(n.id)?Ui.language(n.language(n.id))+Ui.s(R.string.ui_translated_by_google):Ui.s(R.string.ui_tap_a_sentence_to_listen);
        TextView hint=label(hintText,13,night?0xffc0d6cf:MUTED,false);pad(hint,8,6);body.addView(hint,-1,-2);
        LinearLayout options=box(false);pad(options,2,4);body.addView(options,-1,-2);
        TextView notebook=chip(Ui.s(R.string.notes),()->notes.open(Notebook.LIST));
        notebook.setSingleLine(false);flex(options,notebook);
        if(n.archive==null&&!n.chapters.isEmpty()){
            TextView chapters=chip(Ui.s(R.string.chapters),this::chapters);chapters.setSingleLine(false);
            options.addView(new Space(this),dp(5),1);flex(options,chapters);
        }
        if(first>0)body.addView(chip(Ui.s(R.string.ui_previous_section),()->jump(first-1)));
        for(int i=first;i<last;i++){
            final int index=i;
            TextView t=label(n.lines.get(i),n.prefs.getInt("font",20),night?0xffe6eee9:0xff333b49,false);
            t.setTypeface(n.prefs.getBoolean("serif",true)?prose:regular);
            t.setOnLongClickListener(v->{notes.open(index);return true;});
            t.setLineSpacing(dp(n.prefs.getBoolean("spacing",false)?10:4),1.05f);pad(t,13,9);
            t.setOnClickListener(v->{jump(index);if(!n.playing)n.play();});
            body.addView(t,-1,-2);rows.add(t);
        }
        if(last<n.lines.size())body.addView(chip(Ui.s(R.string.ui_next_section),()->jump(last)));
        body.addView(new Space(this),1,dp(40));scroll.scrollTo(0,0);
    }
    String rate(float f){return (f==1?"1":Float.toString(f))+"×";}
    void speedMenu(){
        if(n==null)return;
        if(n.archive!=null){audioLibrary();return;}
        float[] rates={.6f,.75f,.9f,1,1.1f,1.25f,1.5f,1.75f,2};
        String[] names=new String[rates.length];int sel=0;
        for(int i=0;i<rates.length;i++){names[i]=rate(rates[i]);if(rates[i]==n.speed)sel=i;}
        new FolioSheet.Builder(this).setTitle(Ui.s(R.string.ui_reading_speed)).setSingleChoiceItems(names,sel,(d,i)->{
            n.speed=rates[i];n.saveSettings();n.seek(n.pos);d.dismiss();
        }).show();
    }
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)FolioScreen.focus(this,getWindow());
    }
    protected void onResume(){
        super.onResume();
        if(checkingVoices && n!=null){
            n.scanVoices();
            show();
        }
        checkingVoices=false;
    }
    CastLab castLab;
    VoicePicker picker;
    void testCast(String lang){
        if(n==null||n.loading||n.making||n.choosing||isFinishing())return;
        if(castLab!=null&&castLab.isShowing()){castLab.choose(lang);return;}
        castLab=new CastLab(this,n,lang);castLab.show();
    }
    void voices(){voices(false);}
    void voices(boolean downloaded){
        if(n==null || busy || n.choosing || n.making)return;
        if(n.archive!=null){
            if(n.books.contains(n.archive.book) || Narrator.SAMPLE.equals(n.archive.book))n.open(n.archive.book);
            else n.message(Ui.s(R.string.ui_the_source_book_was_removed_your_sav));
            return;
        }
        picker=new VoicePicker(this,n);
        picker.installedOnly=downloaded;picker.show();
    }
    protected void onPause(){notes.flush();super.onPause();}
    protected void onStop(){
        if(castLab!=null&&castLab.isShowing())castLab.dismiss();
        if(translator!=null && translator.isShowing() && translator.running)translator.dismiss();
        if(picker!=null && picker.isShowing())picker.dismiss();
        if(recordings!=null && recordings.isShowing() && recordings.running)recordings.dismiss();
        super.onStop();
    }
    Discover discover;
    void discover(String query){
        if(n==null || busy || n.loading || n.making)return;
        discover=new Discover(this);
        discover.show();
        if(!query.isEmpty()){discover.field.setText(query);discover.submit();}
    }
    Bookshelf shelf;
    void library(){
        if(n==null || busy || n.id==null || n.loading || n.making)return;
        shelf=new Bookshelf(this,n);
        shelf.show();
    }
    void add(){
        if(n==null || busy || n.making)return;
        new FolioSheet.Builder(this).setTitle(Ui.s(R.string.ui_add_to_library))
            .setItems(new String[]{Ui.s(R.string.ui_open_a_file_npdf_epub_docx_odt_html),Ui.s(R.string.files),Ui.s(R.string.folder),Ui.s(R.string.ui_paste_text),Ui.s(R.string.ui_discover_books)},(d,i)->{
                if(i==0)pickFile();else if(i==1||i==2)Imports.choose(this,i==2);else if(i==3)pasteText();else discover("");
            }).show();
    }
    void pickFile(){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        startActivityForResult(pick,7);
    }
    void pasteText(){
        LinearLayout l=box(true);pad(l,0,6);
        EditText name=Controls.input(this);name.setHint(Ui.s(R.string.ui_title));name.setSingleLine();l.addView(name,-1,-2);l.addView(new Space(this),1,dp(10));
        EditText text=Controls.input(this);text.setHint(Ui.s(R.string.ui_paste_or_type_here));text.setMinLines(4);text.setMaxLines(8);
        l.addView(text,-1,-2);
        new FolioSheet.Builder(this).setTitle(Ui.s(R.string.ui_new_text)).setView(l).setPositiveButton(Ui.s(R.string.ui_save),(a,b)->{
            String title=name.getText().toString().trim(),s=text.getText().toString();
            importBook(()->Documents.save(getApplicationContext(),title.isEmpty()?Ui.s(R.string.ui_untitled):title,s));
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==Notebook.EXPORT && result==RESULT_OK && data!=null && data.getData()!=null)notes.write(data.getData());
        if((request==41 || request==42) && result==RESULT_OK && data!=null)Imports.start(this,request,data);
        if(request==13 && result==RESULT_OK && data!=null && data.getData()!=null && exportDir!=null){
            AudioLibrary.write(this,exportDir,data.getData());exportDir=null;
        }
        if(request==7 && result==RESULT_OK && data!=null && data.getData()!=null){
            Uri uri=data.getData();
            importBook(()->Documents.load(getApplicationContext(),uri));
        }
    }
    void importBook(java.util.concurrent.Callable<String> task){
        busy=true;if(n!=null)n.pause();
        new Thread(()->{
            try{
                String id=task.call();
                runOnUiThread(()->{busy=false;if(n!=null)n.open(id);else Ui.notifyUser(Ui.s(R.string.ui_saved_to_library));});
            }catch(Exception | StackOverflowError | OutOfMemoryError e){
                android.util.Log.w("FolioImport","Import failed",e);
                runOnUiThread(()->{
                    busy=false;
                    if(isDestroyed()||isFinishing())return;
                    show();
                    String detail=e instanceof OutOfMemoryError?"Not enough memory to import this document":Documents.describe(e);
                    new FolioSheet.Builder(this).setTitle(Ui.s(R.string.ui_cannot_read_this_file_try_an_unlocke))
                        .setMessage(detail).setPositiveButton(Ui.s(R.string.ui_done),null).show();
                });
            }
        }).start();
    }
}
