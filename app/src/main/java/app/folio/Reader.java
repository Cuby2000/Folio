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
    static int PAPER=0xffffffff,INK=0xff171717,MUTED=0xff626262,MINT=0xfff1f1f3,ORANGE=0xffb42318;
    static final int PAGE=30;
    Narrator n;
    AudioLibrary recordings;
    TranslateBook translator;
    void translate(){
        if(n==null || n.id==null || n.loading || busy || n.making)return;
        if(n.archive!=null){n.message(Ui.s(R.string.ui_open_the_source_book_to_translate_it));return;}
        openReader();translator=new TranslateBook(this);translator.show();
    }
    Notebook notes;
    String exportDir;
    boolean night;
    HomeScreen home;
    DownloadsScreen downloadScreen;
    androidx.lifecycle.LiveData<List<androidx.work.WorkInfo>> downloadData;
    androidx.lifecycle.Observer<List<androidx.work.WorkInfo>> downloadObserver;
    int runningDownloads,queuedDownloads;
    String downloadsLabel(){int total=runningDownloads+queuedDownloads;return tr("Downloads","Descargas","Descărcări","Téléchargements")+(total>0?" · "+total:"");}
    void observeDownloads(){
        downloadData=androidx.work.WorkManager.getInstance(this).getWorkInfosByTagLiveData(DownloadWork.TAG);
        downloadObserver=jobs->{runningDownloads=0;queuedDownloads=0;if(jobs!=null)for(androidx.work.WorkInfo job:jobs){if(job.getState()==androidx.work.WorkInfo.State.RUNNING)runningDownloads++;else if(!job.getState().isFinished())queuedDownloads++;}if(home!=null){home.refreshDownloads();if(showingHome&&n!=null&&!n.loading)home.refresh();}if(onlineLibrary!=null&&onlineLibrary.isShowing())onlineLibrary.refreshDownloads();getWindow().getDecorView().post(this::maybeApplyInterface);};
        downloadData.observeForever(downloadObserver);
    }
    boolean openDownloadsOnConnect;
    FrameLayout navigationRoot;
    LinearLayout readerScreen;
    boolean showingHome;
    TextView returnPosition;
    LinearLayout highlights;
    LinearLayout readerTop,readerShortcuts,readerPanel,readingViewport;
    ScrollView sideControls;
    View playerHandle,playerInfo,playerSound;
    TextView ambienceButton;
    String ambienceLabel(){return Ui.t(n!=null&&n.prefs.getBoolean(Soundscape.AMBIENCE,false)?"Ambience on":"Ambience off");}
    void toggleAmbience(){if(n==null)return;n.prefs.edit().putBoolean(Soundscape.AMBIENCE,!n.prefs.getBoolean(Soundscape.AMBIENCE,false)).apply();n.updateSoundscape();n.refresh();}
    void refreshAmbienceButton(TextView button){if(button==null)return;boolean on=n!=null&&n.prefs.getBoolean(Soundscape.AMBIENCE,false);button.setText(ambienceLabel());button.setTextColor(on?GlassUI.accent():MUTED);button.setContentDescription(ambienceLabel()+" · tap to toggle");}
    LinearLayout qwenGeneration;
    TextView qwenGenerate,qwenListen,qwenCount,qwenPercent,qwenState,qwenSavedTime,qwenReadyTime,qwenActivity;
    ProgressBar qwenGenerationBar;
    GenerationMap qwenMap;
    ActivityPulse generationPulse,readerLoadingPulse;
    TextView readerLoadingText;
    LinearLayout readerLoadingRow;
    AudioTimeline coverageTimeline;
    GenerationCoverage coverage;
    ListeningScreen listening;
    boolean audio;
    Icons readPlay;
    TextView chapterLabel;
    AudioTimeline timeline;
    final RecordedStatus recorded=new RecordedStatus(this);
    File editionDir;
    boolean indexing;
    long nextScan;
    final java.util.concurrent.ExecutorService indexWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    final Runnable ticker=new Runnable(){
        public void run(){
            recorded.refresh();
            if(n!=null&&!n.loading&&n.id!=null&&!showingHome){
                updateIndex();updateReaderLoading();
                if(audio)listening.tick();
                else if(!dragging&&!n.neural.waiting&&!n.castDownloading&&n.playbackFailure.isEmpty()
                        &&timeline!=null&&timeline.count>0&&!n.lines.isEmpty()){
                    long at=playhead();
                    counter.setText(AudioTimeline.clock(at)+"   −"+AudioTimeline.clock(timeline.total()-at)+" saved");
                }
            }
            navigationRoot.postDelayed(this,audio?350:1200);
        }
    };
    void updateIndex(){
        if(isDestroyed())return;
        if(n==null||n.loading||n.id==null||n.lines.isEmpty())return;
        Recording rec=n.archive==null?n.edition():n.archive;
        if(!rec.dir.equals(editionDir)){
            editionDir=rec.dir;timeline=null;nextScan=0;
        }
        long now=SystemClock.elapsedRealtime();
        if(indexing||now<nextScan)return;
        nextScan=now+(n.playing||n.rendering()?2400:12000);
        indexing=true;
        int[] order=n.archive==null?null:n.order;
        AudioTimeline old=timeline;
        indexWorker.execute(()->{
            AudioTimeline result=null;
            try{if(rec.dir.isDirectory())result=new AudioTimeline(rec,order,old);}
            catch(IOException|RuntimeException ignored){}
            AudioTimeline ready=result;
            runOnUiThread(()->{
                indexing=false;
                if(isDestroyed()||n==null||n.loading||!rec.dir.equals(editionDir))return;
                timeline=ready;updateQwenGeneration();
                if(audio)listening.tick();
            });
        });
    }
    long playhead(){
        if(timeline==null||n.pos+1>=timeline.millis.length)return n.elapsedMs();
        return timeline.millis[n.pos]+n.elapsedMs();
    }
    void seekTime(long ms){
        if(timeline==null||timeline.total()==0)return;
        long target=Math.max(0,Math.min(ms,timeline.total()-1));
        int i=timeline.locate(target);
        jump(i,target-timeline.millis[i]);
    }
    void skip(int seconds){
        if(n==null||n.loading)return;
        if(timeline==null||timeline.count==0||n.phoneSpeech()){
            Ui.notifyUser("15-second skipping needs saved audio");return;
        }
        long target=playhead()+seconds*1000L;
        if(target>=timeline.total()&&seconds>0&&timeline.count<n.lines.size()){
            Ui.notifyUser("End of generated audio");return;
        }
        seekTime(target);
    }
    String chapterName(){
        for(int i=n.chapters.size()-1;i>=0;i--){
            Chapters.Entry e=n.chapters.get(i);
            if(e.position>=0&&e.position<=n.pos){
                if(e.bible&&e.level==3){
                    for(int parent=i-1;parent>=0;parent--){
                        Chapters.Entry book=n.chapters.get(parent);
                        if(book.level==2)return book.title+" "+e.title;
                    }
                }
                return e.title;
            }
        }
        return n.chapters.isEmpty()?"Section "+(1+n.pos/PAGE):"Opening";
    }
    void chapterStep(int dir){
        if(n.chapters.isEmpty()){jump((n.pos/PAGE+dir)*PAGE);return;}
        int target=0;
        for(Chapters.Entry e:n.chapters){
            if(dir>0&&e.position>n.pos){jump(e.position);return;}
            if(e.position>=0&&e.position<n.pos)target=Math.max(target,e.position);
        }
        if(dir<0)jump(target);else Ui.notifyUser("Last chapter");
    }
    void audioMode(){
        if(n==null||n.loading||n.id==null||audio)return;
        saveVisibleReading();track();focusedReading=false;
        showingHome=false;audio=true;
        if(home!=null)home.setVisibility(View.GONE);
        readerScreen.setVisibility(View.GONE);
        if(listening==null){
            listening=new ListeningScreen(this);navigationRoot.addView(listening,-1,-1);
        }
        ((ViewGroup)qwenGeneration.getParent()).removeView(qwenGeneration);
        listening.details.addView(qwenGeneration,-1,-2);
        listening.setVisibility(View.VISIBLE);updateReadingBars();show();
        FolioMotion.enter(listening,0,dp(12));
    }
    void leaveAudio(){
        if(!audio)return;
        audio=false;listening.setVisibility(View.GONE);listening.details.removeView(qwenGeneration);
        readerPanel.addView(qwenGeneration,-1,-2);readerScreen.setVisibility(View.VISIBLE);
    }
    void readAlong(){
        leaveAudio();track();updateReadingBars();shown=null;show();center();
        FolioMotion.enter(readerScreen,0,dp(10));
    }
    static void playIcon(Icons button,boolean playing){
        button.type=playing?"Pause":"Play";button.setContentDescription(Ui.icon(button.type));button.invalidate();
    }
    void gap(LinearLayout row){flex(row,new Space(this));}
    Icons transport(LinearLayout row,int size){
        boolean full=size>52;
        icon(row,full?"Previous sentence":"Chapters",34,0,INK,()->{if(full)jump(n.pos-1);else sections();});
        gap(row);
        Icons back=icon(row,"Back 15 seconds",42,0,INK,()->skip(-15));
        back.setOnLongClickListener(v->{jump(n.pos-1);return true;});
        gap(row);
        Icons button=icon(row,"Play",size,0,GlassUI.onAccent(),()->{
            if(n==null||n.loading)return;
            if(n.playing)n.pause();
            else{saveVisibleReading();track();listenNow();if(!audio)center();}
        });
        GradientDrawable gold=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Themes.dark()?0xffffe6c3:GlassUI.accent(),GlassUI.accent()});
        gold.setShape(GradientDrawable.OVAL);button.setBackground(GlassUI.ripple(this,gold));
        button.setElevation(dp(4));GlassUI.pressMotion(button);
        gap(row);
        Icons forward=icon(row,"Forward 15 seconds",42,0,INK,()->skip(15));
        forward.setOnLongClickListener(v->{jump(n.pos+1);return true;});
        gap(row);
        icon(row,full?"Next sentence":"Focus",34,0,INK,()->{if(full)jump(n.pos+1);else focusReading();});
        return button;
    }
    int highlightMode(){return Ui.prefs().getInt("highlightMode",1);}
    void highlight(SpannableString text,int base,int sentenceLength){
        int mode=highlightMode();
        if(mode==0||!n.playing)return;
        boolean sentence=mode==2||mode==1&&(n.end<=n.start||
            (n.archive==null||n.archive.bibleAudio())&&n.bible.changed(n.sourceIndex(n.pos),n.lines.get(n.pos)));
        int a=sentence?0:n.start,b=sentence?sentenceLength:n.end;
        if(b<=a||a<0||b>sentenceLength)return;
        int from=Math.max(0,base+a),to=Math.min(text.length(),base+b);
        if(from>=to)return;
        int color=sentence?(night?0xff59452e:0xffffe5b9):0xffffd293;
        text.setSpan(new BackgroundColorSpan(color),from,to,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if(!sentence)text.setSpan(new android.text.style.ForegroundColorSpan(0xff25190c),from,to,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    void highlightControls(LinearLayout parent){
        LinearLayout row=box(false);parent.addView(row,-1,-2);
        String[] labels={"Off","Words","Sentences"};
        for(int i=0;i<3;i++){
            int mode=i;
            TextView t=chip(labels[i],()->{
                Ui.prefs().edit().putInt("highlightMode",mode).apply();
                parent.removeAllViews();highlightControls(parent);pageBook.resetAnchor();show();
                if(mode==1&&n!=null&&n.studio()&&!QwenAlignment.installed(this))installQwenAlignment();
            });
            pad(t,3,4);t.setMinHeight(dp(34));t.setTextSize(12);
            if(mode==highlightMode()){t.setBackground(round(GlassUI.accent(),18));t.setTextColor(GlassUI.onAccent());}
            flex(row,t);
        }
        LinearLayout karaoke=box(false);pad(karaoke,4,2);parent.addView(karaoke,-1,-2);
        LinearLayout explain=box(true);flex(karaoke,explain);
        explain.addView(label(Ui.t("Follow letters (Karaoke)"),13,INK,false));
        explain.addView(label(Ui.t("Requires character timings"),11,MUTED,false));
        Switch sw=Controls.toggle(this);sw.setContentDescription("Karaoke");sw.setChecked(Ui.prefs().getBoolean("karaoke",false));
        sw.setOnCheckedChangeListener((v,on)->Ui.prefs().edit().putBoolean("karaoke",on).apply());
        karaoke.addView(sw);karaoke.setMinimumHeight(dp(40));
    }
    void updateQwenGeneration(){
        if(qwenGeneration==null)return;
        boolean source=n!=null&&n.id!=null&&n.archive==null&&!n.loading&&!n.making;
        boolean visible=source&&(audio||sidePanel||playerLevel==2);
        qwenGeneration.setVisibility(visible?View.VISIBLE:View.GONE);
        if(!source||!visible)return;
        QwenJob job=n.renderJob;
        Recording rec=n.edition();
        boolean active=job!=null&&rec!=null&&job.recording.dir.equals(rec.dir);
        boolean other=job!=null&&!active;
        int total=n.lines.size();
        AudioTimeline current=rec!=null&&timeline!=null&&rec.dir.equals(timeline.dir)?timeline:null;
        if(current!=coverageTimeline){coverageTimeline=current;coverage=current==null?null:new GenerationCoverage(current.millis,48);}
        int saved=Math.min(total,Math.max(active?job.completed:0,current==null?0:current.count));
        long duration=active?job.bytes*500/Math.max(1,job.recording.hz==0?24000:job.recording.hz):0;
        if(current!=null)duration=Math.max(duration,current.total());
        long ready=coverage==null?0:coverage.readyFrom(n.pos,n.elapsedMs());
        qwenGenerationBar.setMax(Math.max(1,total));FolioMotion.progress(qwenGenerationBar,saved);
        String pct=String.format(java.util.Locale.ROOT,"%.1f%%",100.0*saved/Math.max(1,total));
        qwenPercent.setText(pct);
        String state=other?"Other book generating":active?(job.canceled?"Stopping…":"Generating audio"):saved==total&&total>0?"Audiobook ready":saved>0?"Saved progress":"Ready to generate";
        qwenState.setText(n.castDownloading?n.castStatus:Ui.t(state));generationPulse.active(n.castDownloading||active&&!job.canceled);
        qwenCount.setText(saved+" / "+total+" "+Ui.t("sentences saved"));
        qwenSavedTime.setText(AudioTimeline.clock(duration));
        qwenReadyTime.setText(coverage==null&&saved>0?"…":AudioTimeline.clock(ready));
        int working=active?job.processing:-1;
        qwenMap.update(coverage,total,n.pos,working);
        qwenActivity.setText(active?(working>=0?Ui.t("Processing sentence")+" "+(working+1)+" / "+total+" · "+job.estimate():Ui.t("Checking saved audio…")+" · "+job.estimate()):other?Ui.t("Finish the other generation job first."):saved>0?Ui.t("Saved audio can be played without regeneration."):Ui.t("Generate audio to listen offline."));
        qwenGenerate.setText(Ui.t(active?(job.canceled?"Stopping…":"Stop generation"):other?"Other book generating":saved==total&&total>0?"Optimize audio":saved>0?"Resume generation":"Generate Audio"));
        qwenGenerate.setEnabled(!n.castDownloading&&!other&&(!active||!job.canceled));
        qwenListen.setText(Ui.t(n.playing?(n.neural.waiting?"Buffering · Pause":"Pause listening"):"Listen Now"));
        qwenListen.setEnabled(!n.castDownloading);
    }
    void requestQwenNotifications(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("askedQwenNotifications",false)){
            getPreferences(0).edit().putBoolean("askedQwenNotifications",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},73);
        }
    }
    void qwenQuick(boolean listen){
        if(n==null||n.loading||n.making||n.archive!=null)return;
        if(!n.rendering())requestQwenNotifications();
        if(n.studio()&&!Studio.installed(this)){
            chooseQwenMode(n.studioSingle(),()->{if(listen)listenNow();else n.startRender();});return;
        }
        if(listen){if(n.playing)n.pause();else listenNow();}
        else if(n.rendering()){
            if(n.renderJob.recording.dir.equals(n.edition().dir))n.stopQwenRender();
            else n.message("Another audiobook is generating.");
        }else n.startRender();
    }
    int playerLevel=0;
    float playerDragY;
    int playerDragStart;
    void refreshPlayerPanel(){
        if(playerHandle==null||playerInfo==null||playerSound==null||qwenProgress==null)return;
        boolean expanded=sidePanel||playerLevel==2,details=expanded||playerLevel==1;
        playerHandle.setVisibility(sidePanel?View.GONE:View.VISIBLE);
        playerHandle.setContentDescription(playerLevel==2?"Collapse audio player":"Expand audio player");
        playerInfo.setVisibility(details?View.VISIBLE:View.GONE);
        bar.setVisibility(details?View.VISIBLE:View.GONE);
        highlights.setVisibility(expanded?View.VISIBLE:View.GONE);
        playerSound.setVisibility(View.VISIBLE);
        boolean source=n!=null&&n.id!=null&&n.archive==null&&!n.loading;
        qwenButton.setVisibility(expanded&&source?View.VISIBLE:View.GONE);
        qwenProgress.setVisibility(View.GONE);
        updateReturnPosition();updateQwenGeneration();
    }
    void setPlayerLevel(int value){
        int next=Math.max(0,Math.min(2,value));
        if(next==playerLevel)return;
        FolioMotion.panel(readerScreen);
        playerLevel=next;getPreferences(MODE_PRIVATE).edit().putInt("playerLevel",next).apply();
        refreshPlayerPanel();
        if(bookPages())pageBook.post(pageBook::sync);
        else if(n!=null&&tracking&&n.playing)center();
    }
    boolean sidePanel,landscapeRequested;
    void updateBookOrientation(){
        if(n==null||n.loading)return;
        boolean landscape=!audio&&!showingHome&&twoPages();
        if(landscape!=landscapeRequested){landscapeRequested=landscape;
            setRequestedOrientation(landscape?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
        updateBookControls();
    }
    void updateBookControls(){
        if(readerPanel==null||readingViewport==null)return;
        boolean side=!audio&&!showingHome&&(navigationRoot.getWidth()>0
            ?navigationRoot.getWidth()>navigationRoot.getHeight()
            :getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE);
        if(side!=sidePanel){
            sidePanel=side;ViewGroup parent=(ViewGroup)readerPanel.getParent();if(parent!=null)parent.removeView(readerPanel);
            if(side){
                sideControls=new ScrollView(this);sideControls.setFillViewport(false);sideControls.setVerticalScrollBarEnabled(false);
                sideControls.addView(readerPanel,new FrameLayout.LayoutParams(-1,-2));
                LinearLayout.LayoutParams sideParams=new LinearLayout.LayoutParams(dp(236),-1);sideParams.setMargins(dp(4),0,dp(6),0);
                readingViewport.addView(sideControls,sideParams);
                pad(readerPanel,8,6);
            }else{
                if(sideControls!=null){readingViewport.removeView(sideControls);sideControls=null;}
                LinearLayout.LayoutParams floating=new LinearLayout.LayoutParams(-1,-2);floating.setMargins(dp(8),dp(4),dp(8),dp(8));readerScreen.addView(readerPanel,floating);pad(readerPanel,12,6);
            }
        }
        refreshPlayerPanel();updateReaderChrome();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);if(listening!=null)listening.resize();
        if(pageBook!=null){pageBook.cancelTurn();pageBook.resetAnchor();}
        updateBookControls();updateReadingBars();if(n!=null&&!n.loading){show();if(pageBook!=null)pageBook.post(pageBook::sync);}
    }
    InkTools ink;
    boolean focusedReading;
    float gestureX,gestureY;
    long gestureTime;
    boolean gestureReading,gestureMultitouch,gestureTop,gestureBottom;
    FeatureGuide guide;
    VocabularyScreen vocabularyScreen;

    Bitmap paperTile;
    int paperKey=-1;
    void audioLibrary(){
        if(n==null || busy || n.loading || n.id==null || n.making)return;
        recordings=new AudioLibrary(this);
        recordings.show();
    }
    void chapters(){
        if(n==null||n.loading||n.making)return;
        boolean es=Ui.locale().getLanguage().equals("es");
        List<Chapters.Entry> entries=n.chapters;
        if(entries.isEmpty()){
            new FolioSheet.Builder(this).setTitle(es?"Capítulos":"Chapters")
                .setMessage(es?"No se detectaron encabezados claros en este documento. Puedes buscar un título en Ajustes.":"No clear chapter headings were detected in this document. You can search for a title in Settings.")
                .setPositiveButton(Ui.s(R.string.ui_done),null).show();return;
        }
        if(entries.get(0).book!=null){chapterBooks(entries,es);return;}
        new ChapterBrowser(this,entries).show();
    }
    void chapterBooks(List<Chapters.Entry> entries,boolean es){
        ArrayList<String> names=new ArrayList<>();
        ArrayList<List<Chapters.Entry>> groups=new ArrayList<>();
        for(Chapters.Entry entry:entries){
            if(entry.book==null)return;
            if(names.isEmpty()||!names.get(names.size()-1).equals(entry.book)){
                names.add(entry.book);groups.add(new ArrayList<>());
            }
            groups.get(groups.size()-1).add(entry);
        }
        final String book=n.id;
        new FolioSheet.Builder(this).setTitle(es?"Libros de la Biblia":"Bible books")
            .setItems(names.toArray(new String[0]),(d,i)->{
                if(n!=null&&book.equals(n.id)&&i>=0&&i<groups.size())chapterEntries(groups.get(i),es,entries);
            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void chapterEntries(List<Chapters.Entry> entries,boolean es,List<Chapters.Entry> parent){
        String[] labels=new String[entries.size()];
        int currentChapter=-1;
        for(int i=0;i<labels.length;i++){Chapters.Entry e=entries.get(i);labels[i]=e.title;if(e.position<=n.pos)currentChapter=i;}
        if(parent!=null){
            Chapters.Entry current=null;
            for(Chapters.Entry e:parent)if(e.position<=n.pos)current=e;
            if(currentChapter>=0&&entries.get(currentChapter)!=current)currentChapter=-1;
        }
        if(currentChapter>=0)labels[currentChapter]+="\n"+(es?"Capítulo actual":"Current chapter");
        final String book=n.id;
        FolioSheet.Builder sheet=new FolioSheet.Builder(this).setTitle(parent==null?(es?"Capítulos":"Chapters"):entries.get(0).book).setSingleChoiceItems(labels,currentChapter,(d,i)->{if(n!=null&&book.equals(n.id)&&i>=0&&i<entries.size()){int at=entries.get(i).position;if(at>=0&&at<n.lines.size()){jump(at);if(!audio&&!bookPages())restoreReadingPosition();}}});
        if(parent!=null)sheet.setNeutralButton(es?"Volver a los libros":"Back to books",(d,i)->{if(n!=null&&book.equals(n.id))chapterBooks(parent,es);});
        sheet.setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void tools(){
        if(n!=null && !n.loading && n.id!=null && !n.making)new ReadingTools(this).show();
    }
    protected void onSaveInstanceState(Bundle out){
        notes.state(out);
        out.putBoolean("launchLibrary",launchLibrary||shelf!=null&&shelf.isShowing());
        out.putString("export",exportDir);out.putBoolean("homeVisible",showingHome);out.putBoolean("readerFocused",focusedReading);super.onSaveInstanceState(out);
    }
    LinearLayout body;
    ScrollView scroll;
    PageBook pageBook;
    int readingMode(){return n==null||n.id==null||n.archive!=null?0:Math.max(0,Math.min(2,n.prefs.getInt("readingMode."+n.id,n.prefs.getBoolean("bookPages."+n.id,false)?1:0)));}
    boolean bookPages(){return readingMode()!=0;}
    boolean twoPages(){return readingMode()==2;}
    String layoutName(){return new String[]{"Infinite scroll","Single page","Open book · two pages"}[readingMode()];}
    TextView counter,percent,voice,speed,current,follow,qwenButton,qwenProgress;
    SeekBar bar;
    String shown;
    int page=-1,selected=-1;
    boolean dragging,busy,tracking=true,checkingVoices,exporting;
    final ArrayList<TextView> rows=new ArrayList<>();
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable round(int color,int radius){
        return GlassUI.surface(this,color,radius);
    }
    void pad(View v,int h,int y){v.setPadding(dp(h),dp(y),dp(h),dp(y));}
    LinearLayout box(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;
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
        if(action!=null){v.setOnClickListener(b->action.run());GlassUI.pressMotion(v);}
        l.addView(v,dp(size),dp(size));return v;
    }
    TextView chip(String s,Runnable action){
        TextView v=label(s,13,INK,true);v.setGravity(Gravity.CENTER);v.setBackground(round(MINT,12));pad(v,12,10);v.setMinHeight(dp(48));
        v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22708098),null,round(Color.WHITE,12)));
        v.setOnClickListener(b->action.run());GlassUI.pressMotion(v);return v;
    }
    protected void attachBaseContext(Context base){super.attachBaseContext(Ui.localized(base));}
    protected void onCreate(Bundle b){
        super.onCreate(b);
        Ui.refresh();
        boolean dark=Themes.dark();
        PAPER=dark?0xff201d1c:0xffffffff;
        INK=dark?0xfffaf3e9:0xff201d1c;
        MUTED=dark?0xffc9beb5:0xff625c56;
        MINT=dark?0xff36312e:0xfff1efec;
        if(Ui.prefs().getBoolean("languageSetupComplete",false))DownloadWork.firstLanguage(this);
        // The previous release inserted the painting automatically. Keep explicitly selected artwork,
        // but clear that inherited default once. The gallery remains available.
        if(!Ui.prefs().getBoolean("neutralBackgroundMigration",false)){
            android.content.SharedPreferences.Editor edit=Ui.prefs().edit().putBoolean("neutralBackgroundMigration",true);
            if(!Ui.prefs().getBoolean("visualBackdropChosen",false)&&"openbook".equals(Ui.prefs().getString("visualBackdrop","")))edit.putString("visualBackdrop","");
            edit.apply();
        }
        display=face("serif",500);prose=face("serif",400);
        regular=face("sans",400);strong=face("sans",650);
        if(b!=null)exportDir=b.getString("export");
        getWindow().setStatusBarColor(Themes.current().start);getWindow().setNavigationBarColor(Themes.current().end);
        getWindow().getDecorView().setSystemUiVisibility(Themes.dark()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        navigationRoot=new FrameLayout(this);navigationRoot.setBackground(GlassUI.backdrop(this));
        LinearLayout root=box(true);root.setGravity(Gravity.TOP);root.setBackground(GlassUI.backdrop(this));readerScreen=root;
        if(Build.VERSION.SDK_INT>=35)navigationRoot.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(focusedReading&&!showingHome?WindowInsets.Type.displayCutout():WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return in;
        });
        navigationRoot.addOnLayoutChangeListener((v,l,t,right,bottom,ol,ot,or,ob)->{
            if(right-l!=or-ol||bottom-t!=ob-ot)v.post(()->{
                updateBookControls();
                if(listening!=null)listening.resize();
            });
        });
        navigationRoot.addView(root,new FrameLayout.LayoutParams(-1,-1));setContentView(navigationRoot);
        LinearLayout top=box(false);readerTop=top;pad(top,15,8);root.addView(top,-1,-2);
        top.addView(mainNavigation(-1,()->{}),-1,-2);
        LinearLayout shortcuts=box(false);readerShortcuts=shortcuts;pad(shortcuts,12,1);root.addView(shortcuts,-1,-2);
        chapterLabel=label("",16,GlassUI.accent(),false);chapterLabel.setTypeface(prose);chapterLabel.setGravity(Gravity.CENTER);
        chapterLabel.setSingleLine();chapterLabel.setEllipsize(TextUtils.TruncateAt.END);
        chapterLabel.setOnClickListener(v->sections());flex(shortcuts,chapterLabel);
        chapterLabel.setMinHeight(dp(48));chapterLabel.setVisibility(View.GONE);
        flex(shortcuts,chip(tr("Notes","Notas","Notițe","Notes"),()->{if(n!=null&&!n.loading)notes.open(Notebook.LIST);}));
        flex(shortcuts,chip(Ui.t("Read Along"),()->setPlayerLevel(playerLevel==2?0:2)));
        for(int i=0;i<shortcuts.getChildCount();i++)shortcuts.getChildAt(i).setMinimumHeight(dp(48));
        ink=new InkTools(this,()->{if(n!=null)n.pause();tracking=false;});
        ink.onMode=on->{if(on&&bookPages()){n.prefs.edit().putInt("readingMode."+n.id,0).putBoolean("bookPages."+n.id,false).apply();shown=null;show();}ink.bar.setVisibility(on?View.VISIBLE:View.GONE);updateReaderChrome();};root.addView(ink.bar,-1,-2);ink.bar.setVisibility(View.GONE);
        readingViewport=box(false);root.addView(readingViewport,new LinearLayout.LayoutParams(-1,0,1));
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        readingViewport.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        pageBook=new PageBook(this);readingViewport.addView(pageBook,new LinearLayout.LayoutParams(0,-1,1));pageBook.setVisibility(View.GONE);
        body=box(true);pad(body,16,6);scroll.addView(body,-1,-2);
        scroll.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE && n!=null){
                tracking=false;
                if(n.playing){manualReadingScroll=false;follow.setVisibility(View.VISIBLE);}
                else if(n.archive==null&&!ink.drawing){manualReadingScroll=true;queueReadingCheckpoint();}
            }
            return false;
        });
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{
            if(y!=oldY&&!adjustingScroll){if(manualReadingScroll)queueReadingCheckpoint();extendScrollWindow();}
        });
        LinearLayout panel=box(true);readerPanel=panel;GlassUI.floatBar(this,panel);pad(panel,12,6);
        LinearLayout.LayoutParams floating=new LinearLayout.LayoutParams(-1,-2);floating.setMargins(dp(8),dp(4),dp(8),dp(8));root.addView(panel,floating);
        playerLevel=Math.max(0,Math.min(2,getPreferences(MODE_PRIVATE).getInt("playerLevel",0)));
        FrameLayout handle=new FrameLayout(this);playerHandle=handle;
        View grip=new View(this);grip.setBackground(round(0xff929292,3));
        FrameLayout.LayoutParams gripParams=new FrameLayout.LayoutParams(dp(42),dp(5),Gravity.CENTER);
        handle.addView(grip,gripParams);panel.addView(handle,-1,dp(28));
        handle.setFocusable(true);handle.setOnClickListener(v->setPlayerLevel(playerLevel==2?0:playerLevel+1));
        handle.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN: playerDragY=e.getRawY();playerDragStart=playerLevel;v.getParent().requestDisallowInterceptTouchEvent(true);return true;
                case MotionEvent.ACTION_MOVE: {
                    float delta=playerDragY-e.getRawY();
                    if(Math.abs(delta)>dp(35))setPlayerLevel(playerDragStart+(delta>0?1:-1)*(Math.abs(delta)>dp(130)?2:1));
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    float delta=playerDragY-e.getRawY();v.getParent().requestDisallowInterceptTouchEvent(false);
                    if(Math.abs(delta)<=dp(12))v.performClick();
                    else if(Math.abs(delta)>dp(25))setPlayerLevel(playerDragStart+(delta>0?1:-1)*(Math.abs(delta)>dp(130)?2:1));
                    return true;
                }
                case MotionEvent.ACTION_CANCEL: v.getParent().requestDisallowInterceptTouchEvent(false);return true;
                default:return true;
            }
        });
        readerLoadingRow=box(false);readerLoadingRow.setGravity(Gravity.CENTER_VERTICAL);panel.addView(readerLoadingRow,-1,-2);
        readerLoadingPulse=new ActivityPulse(this);readerLoadingRow.addView(readerLoadingPulse,dp(32),dp(18));readerLoadingText=label("",12,MUTED,true);flex(readerLoadingRow,readerLoadingText);readerLoadingRow.setVisibility(View.GONE);
        LinearLayout info=box(false);playerInfo=info;panel.addView(info,-1,-2);
        counter=label(Ui.s(R.string.ui_opening),12,MUTED,true);flex(info,counter);
        follow=label(Ui.s(R.string.ui_follow_text),13,INK,true);pad(follow,8,4);follow.setVisibility(View.GONE);
        follow.setOnClickListener(v->{track();center();});info.addView(follow);
        percent=label("",13,INK,true);info.addView(percent);
        bar=new SeekBar(this);Controls.slider(this,bar);
        bar.setContentDescription(Ui.s(R.string.ui_reading_position));panel.addView(bar,-1,dp(30));
        returnPosition=actionButton(Ui.t("↶ Return to previous place"),this::undoReadingJump,false);
        returnPosition.setMinHeight(dp(38));pad(returnPosition,8,5);returnPosition.setTextSize(14);panel.addView(returnPosition,-1,-2);returnPosition.setVisibility(View.GONE);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onStopTrackingTouch(SeekBar b){dragging=false;jump(b.getProgress());}
            public void onProgressChanged(SeekBar b,int i,boolean user){
                if(user && n!=null){if(dragging)progress(i);else jump(i);}
            }
        });
        LinearLayout controls=box(false);controls.setGravity(Gravity.CENTER);panel.addView(controls,-1,-2);
        readPlay=transport(controls,48);
        highlights=box(true);panel.addView(highlights,1,new LinearLayout.LayoutParams(-1,-2));
        highlightControls(highlights);
        LinearLayout sound=box(false);playerSound=sound;pad(sound,0,6);panel.addView(sound,-1,-2);
        voice=actionButton(Ui.t("Voices"),this::voiceHub,false);flex(sound,voice);
        sound.addView(new Space(this),dp(8),1);
        speed=actionButton(tr("Speed","Velocidad","Viteză","Vitesse")+" · 1×",this::speedMenu,false);flex(sound,speed);
        sound.addView(new Space(this),dp(8),1);
        ambienceButton=actionButton("Ambience off",this::toggleAmbience,false);flex(sound,ambienceButton);
        ambienceButton.setOnLongClickListener(v->{new ReadingTools(this).soundscape();return true;});
        for(TextView control:new TextView[]{voice,speed,ambienceButton}){
            control.setSingleLine();control.setEllipsize(TextUtils.TruncateAt.END);
            control.setTextSize(13);pad(control,6,6);
        }
        qwenButton=actionButton(Ui.t("Ultra Natural · Audiobook"),this::qwenBookMenu,false);panel.addView(qwenButton,-1,-2);
        qwenProgress=label("",13,MUTED,false);pad(qwenProgress,4,4);qwenProgress.setVisibility(View.GONE);panel.addView(qwenProgress,-1,-2);
        qwenGeneration=box(true);pad(qwenGeneration,10,8);GlassUI.raised(this,qwenGeneration,18);panel.addView(qwenGeneration,-1,-2);
        LinearLayout generationHeader=box(false);generationHeader.setGravity(Gravity.CENTER_VERTICAL);qwenGeneration.addView(generationHeader,-1,-2);
        LinearLayout generationTitle=box(true);flex(generationHeader,generationTitle);
        generationTitle.addView(label(Ui.t("Audiobook generation"),14,INK,true),-1,-2);
        LinearLayout stateRow=box(false);stateRow.setGravity(Gravity.CENTER_VERTICAL);generationTitle.addView(stateRow,-1,-2);
        generationPulse=new ActivityPulse(this);stateRow.addView(generationPulse,dp(30),dp(16));
        qwenState=label("",12,GlassUI.accent(),true);flex(stateRow,qwenState);
        qwenPercent=label("0.0%",24,GlassUI.accent(),true);generationHeader.addView(qwenPercent,-2,-2);
        qwenCount=label("",12,MUTED,false);qwenGeneration.addView(qwenCount,-1,-2);
        qwenGenerationBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        qwenGenerationBar.setIndeterminate(false);qwenGenerationBar.setProgressTintList(ColorStateList.valueOf(GlassUI.accent()));
        qwenGenerationBar.setContentDescription("Audiobook generation progress");qwenGeneration.addView(qwenGenerationBar,-1,dp(10));
        qwenMap=new GenerationMap(this);qwenGeneration.addView(qwenMap,-1,dp(28));
        qwenGeneration.addView(label(Ui.t("Gold: saved · Line: listening position · Dot: processing"),10,MUTED,false),-1,-2);
        LinearLayout generationStats=box(false);pad(generationStats,0,4);qwenGeneration.addView(generationStats,-1,-2);
        LinearLayout savedStat=box(true);flex(generationStats,savedStat);savedStat.addView(label(Ui.t("Audio saved"),11,MUTED,false));qwenSavedTime=label("0:00:00",17,INK,true);savedStat.addView(qwenSavedTime);
        LinearLayout readyStat=box(true);flex(generationStats,readyStat);readyStat.addView(label(Ui.t("Ready from here"),11,MUTED,false));qwenReadyTime=label("0:00:00",17,GlassUI.accent(),true);readyStat.addView(qwenReadyTime);
        qwenActivity=label("",11,MUTED,false);qwenGeneration.addView(qwenActivity,-1,-2);
        LinearLayout qwenActions=box(false);qwenGeneration.addView(qwenActions,-1,-2);
        qwenGenerate=actionButton(Ui.t("Generate Audio"),()->qwenQuick(false),false);qwenGenerate.setTextSize(13);flex(qwenActions,qwenGenerate);
        qwenActions.addView(new Space(this),dp(6),1);
        qwenListen=actionButton(Ui.t("Listen Now"),()->qwenQuick(true),true);qwenListen.setTextSize(13);flex(qwenActions,qwenListen);
        for(TextView control:new TextView[]{qwenGenerate,qwenListen}){
            control.setCompoundDrawables(null,null,null,null);pad(control,4,6);
        }
        refreshPlayerPanel();
        // Keep both reading layouts in the same weighted viewport, with controls outside it.
        notes=new Notebook(this,b);
        openDownloadsOnConnect=DownloadWork.OPEN.equals(getIntent().getAction());
        launchLibrary=b==null?Intent.ACTION_MAIN.equals(getIntent().getAction()):b.getBoolean("launchLibrary");
        if(b!=null&&b.getBoolean("homeVisible",false)){showHomeNow();}else{focusedReading=b!=null&&b.getBoolean("readerFocused",false);updateReaderChrome();updateReadingBars();}
        observeDownloads();
        importJobs=new ImportProgress(this);importJobs.restore();
        if(ImportWork.OPEN.equals(getIntent().getAction()))importJobs.open(getIntent());
        bindService(new Intent(this,Narrator.class),connection,BIND_AUTO_CREATE);
    }
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder link){
            n=((Narrator.Link)link).get();n.update=Reader.this::show;show();if(openDownloadsOnConnect){openDownloadsOnConnect=false;downloads();}
        }
        public void onServiceDisconnected(ComponentName name){n=null;}
    };
    ImportScreen importProgress;
    ImportProgress importJobs;
    String openImportedWhenConnected;
    boolean importForeground(){return resumed;}
    void openImportedBook(String book){
        if(n==null){openImportedWhenConnected=book;Ui.notifyUser("Opening book…");return;}
        if(n.loading||n.making){openImportedWhenConnected=book;Ui.notifyUser("Opening book when the current task finishes…");return;}
        openReader();n.open(book);
    }
    String importingBookId;
    void finishSingleImport(){if(importingBookId==null||n==null||n.loading)return;importingBookId=null;busy=false;if(importProgress!=null){importProgress.dismiss();importProgress=null;}}
    protected void onDestroy(){
        navigationRoot.removeCallbacks(ticker);indexWorker.shutdownNow();
        if(pageBook!=null)pageBook.cancelTurn();
        if(downloadData!=null&&downloadObserver!=null)downloadData.removeObserver(downloadObserver);
        if(importJobs!=null)importJobs.close();
        if(characterScreen!=null&&characterScreen.isShowing())characterScreen.dismiss();
        if(castLab!=null&&castLab.isShowing())castLab.dismiss();
        if(onlineLibrary!=null&&onlineLibrary.isShowing())onlineLibrary.dismiss();
        if(wordSpeaker!=null){wordSpeaker.shutdown();wordSpeaker=null;}
        if(visualGallery!=null&&visualGallery.isShowing())visualGallery.dismiss();
        if(themeStudio!=null&&themeStudio.isShowing())themeStudio.dismiss();
        if(guide!=null&&guide.isShowing())guide.dismiss();
        if(vocabularyScreen!=null&&vocabularyScreen.isShowing())vocabularyScreen.dismiss();
        if(dictionaryScreen!=null&&dictionaryScreen.isShowing())dictionaryScreen.dismiss();
        if(setupScreen!=null&&setupScreen.isShowing())setupScreen.dismiss();
        if(languageScreen!=null&&languageScreen.isShowing())languageScreen.dismiss();
        if(downloadScreen!=null&&downloadScreen.isShowing())downloadScreen.dismiss();
        if(picker!=null&&picker.isShowing())picker.dismiss();
        if(notes.isShowing())notes.dismiss();
        if(importProgress!=null)importProgress.dismiss();
        if(translator!=null && translator.isShowing())translator.dismiss();
        if(recordings!=null && recordings.isShowing())recordings.dismiss();
        if(discover!=null && discover.isShowing())discover.dismiss();
        if(shelf!=null && shelf.isShowing())shelf.dismiss();
        if(n!=null)n.update=null;
        unbindService(connection);super.onDestroy();
    }
    // Save silent reading independently of programmatic scrolling and audio following.
    boolean manualReadingScroll,adjustingScroll;
    int scrollGeneration;
    final Runnable readingCheckpoint=this::saveVisibleReading;
    void queueReadingCheckpoint(){
        scroll.removeCallbacks(readingCheckpoint);
        scroll.postDelayed(readingCheckpoint,180);
    }
    void saveVisibleReading(){
        if(bookPages()||scroll==null||adjustingScroll)return;
        scroll.removeCallbacks(readingCheckpoint);
        if(!manualReadingScroll||showingHome||n==null||n.loading||n.playing||n.making||n.archive!=null||
            !Objects.equals(shown,n.id)||rows.isEmpty()||page<0)return;
        int line=scroll.getScrollY()+dp(12),visible=0;
        for(int i=0;i<rows.size();i++){
            View row=rows.get(i);View outer=row.getParent() instanceof FrameLayout?(View)row.getParent():row;
            visible=i;
            if(outer.getBottom()>line)break;
        }
        int index=Math.min(n.lines.size()-1,page*PAGE+visible);
        if(index!=n.pos)n.seek(index);
    }
    void track(){manualReadingScroll=false;if(scroll!=null)scroll.removeCallbacks(readingCheckpoint);tracking=true;follow.setVisibility(View.GONE);}
    String historyKey(){return "readingHistory."+n.id;}
    List<Integer> readingHistory(){
        if(n==null||n.id==null||n.lines.isEmpty())return Collections.emptyList();
        return PositionHistory.decode(n.prefs.getString(historyKey(),""),n.lines.size());
    }
    void updateReturnPosition(){
        if(returnPosition==null)return;
        List<Integer> history=readingHistory();
        boolean available=n!=null&&!n.loading&&!n.making&&!history.isEmpty();
        returnPosition.setVisibility(available&&(sidePanel||playerLevel>0)?View.VISIBLE:View.GONE);
        if(available) returnPosition.setText(tr("↶ Return to page ","↶ Volver a la página ","↶ Înapoi la pagina ","↶ Revenir à la page ")+pageNumber(history.get(0)));
    }
    private boolean chapterJump;
    void jumpChapter(Chapters.Entry entry){
        chapterJump=true;
        try{jump(entry.position);}finally{chapterJump=false;}
        if(audio)return;
        if(bookPages()){
            if(!n.playing){
                n.prefs.edit().putString("pageAnchor."+n.id,entry.position+":"+entry.character).apply();
                pageBook.sync();
            }
            return;
        }
        String book=n.id;
        scroll.post(()->{
            if(n==null||!book.equals(n.id)||n.pos!=entry.position||manualReadingScroll)return;
            int row=entry.position-page*PAGE;
            if(row<0||row>=rows.size())return;
            TextView text=rows.get(row);
            if(text.getLayout()==null)return;
            int character=Math.min(entry.character,text.length());
            int y=outerRow(row).getTop()+text.getPaddingTop()+text.getLayout().getLineTop(
                text.getLayout().getLineForOffset(character));
            scroll.scrollTo(0,Math.max(0,y-dp(12)));
        });
    }

    void jump(int i){jump(i,0);}
    void jump(int i,long offset){
        if(n==null||n.loading||n.making||n.lines.isEmpty())return;
        saveVisibleReading();
        int next=Math.max(0,Math.min(i,n.lines.size()-1));
        if(next!=n.pos)n.prefs.edit().putString(historyKey(),PositionHistory.push(readingHistory(),n.pos)).apply();
        if(bookPages()){n.prefs.edit().remove("pageAnchor."+n.id).apply();pageBook.cancelTurn();pageBook.resetAnchor();}
        track();n.seek(next,offset);center();updateReturnPosition();
    }
    void undoReadingJump(){
        List<Integer> history=readingHistory();if(!history.isEmpty())restoreHistory(history.get(0));
    }
    void restoreHistory(int at){
        if(n==null||n.loading||n.making||at<0||at>=n.lines.size())return;
        saveVisibleReading();
        List<Integer> history=readingHistory();
        if(!history.contains(at))return;
        n.prefs.edit().putString(historyKey(),PositionHistory.remove(history,at)).apply();
        if(bookPages()){n.prefs.edit().remove("pageAnchor."+n.id).apply();pageBook.cancelTurn();pageBook.resetAnchor();}
        track();n.seek(at);
        if(!n.playing)restoreReadingPosition();else center();
        updateReturnPosition();
    }
    void readingHistoryMenu(){
        if(n==null||n.loading||n.making)return;
        saveVisibleReading();
        List<Integer> history=readingHistory();
        if(history.isEmpty()){Ui.notifyUser("No previous jumps yet.");return;}
        final String book=n.id;
        String[] options=new String[history.size()];
        for(int k=0;k<history.size();k++){
            int at=history.get(k);String snippet=n.lines.get(at);
            options[k]="Section "+(at/PAGE+1)+" · Sentence "+(at+1)+"\n"+snippet.substring(0,Math.min(100,snippet.length()));
        }
        new FolioSheet.Builder(this).setTitle(Ui.t("Reading history")).setItems(options,(d,k)->{
            if(n!=null&&book.equals(n.id))restoreHistory(history.get(k));
        }).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
    void pageTurnTo(int sentence,int offset){
        if(!bookPages()||n.loading||n.making)return;
        if(sentence!=n.pos)n.prefs.edit().putString(historyKey(),PositionHistory.push(readingHistory(),n.pos)).apply();
        n.prefs.edit().putString("pageAnchor."+n.id,sentence+":"+offset).apply();
        track();n.seek(sentence);updateReturnPosition();
    }
    void readingLayout(){
        if(n==null||n.loading||n.archive!=null)return;
        new FolioSheet.Builder(this).setTitle(Ui.t("Reading layout")).setSingleChoiceItems(new String[]{"Infinite scroll · default\nRead continuously","Single page\nTurn a page with a paper curl","Open book · two pages\nTurn a leaf across the center binding"},readingMode(),(d,i)->{
            saveVisibleReading();if(ink.drawing)ink.setDrawing(false);if(wordSelection!=null)wordSelection.finish();
            pageBook.cancelTurn();pageBook.resetAnchor();
            n.prefs.edit().putInt("readingMode."+n.id,i).putBoolean("bookPages."+n.id,i!=0).apply();shown=null;manualReadingScroll=false;
            if(i==2){focusedReading=true;updateReadingBars();}else if(focusedReading){focusedReading=false;updateReadingBars();}
            show();
            if(i!=0)Ui.notifyUser(i==2?"Landscape open book. Swipe to turn pages; tap the page or press Back for controls.":"Drag to turn pages. Narration turns them automatically.");
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    int pageNumber(int position){
        if(n.pdfPages.total==0)return Math.max(0,position)/PAGE+1;
        int sentence=n.archive!=null&&n.order!=null&&position>=0&&position<n.order.length?n.order[position]:position;
        return n.pdfPages.at(sentence);
    }

    void progress(int i){
        int count=n.lines.size();
        int total=n.pdfPages.total>0?n.pdfPages.total:Math.max(1,(count+PAGE-1)/PAGE);
        String label=n.pdfPages.total>0?tr("Page ","Página ","Pagina ","Page "):
            tr("Reading page ","Página de lectura ","Pagina de lectură ","Page de lecture ");
        counter.setText(label+pageNumber(i)+Ui.s(R.string.ui_of)+total);
        percent.setText(Math.round(i*100f/Math.max(1,count-1))+"%");
    }
    void updateReaderLoading(){
        if(readerLoadingRow==null||n==null)return;
        String message=n.castDownloading?n.castStatus:busy?(exporting?"Exporting audio…":"Processing book…"):n.loading?"Opening book…":n.playing&&n.neural.waiting?"Preparing audio · tap Pause to cancel":"";
        readerLoadingRow.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);readerLoadingText.setText(message);readerLoadingPulse.active(!message.isEmpty());
    }
    void show(){
        if(n==null)return;
        if(openImportedWhenConnected!=null&&!n.loading&&!n.making){String book=openImportedWhenConnected;openImportedWhenConnected=null;openImportedBook(book);return;}
        finishSingleImport();
        completeLaunch();
        updateBookOrientation();
        if(shelf!=null && shelf.isShowing())shelf.update();
        playIcon(readPlay,n.playing);
        updateReaderLoading();refreshAmbienceButton(ambienceButton);
        if(!n.loading&&n.id!=null){
            if(!showingHome)updateIndex();
            chapterLabel.setVisibility(n.chapters.isEmpty()?View.GONE:View.VISIBLE);
            chapterLabel.setText(tr("Chapters","Capítulos","Capitole","Chapitres"));
            chapterLabel.setContentDescription(chapterLabel.getText()+" · "+chapterName());
            if(audio)listening.refresh();
        }
        if(showingHome&&home!=null)home.refresh();
        if(qwenButton!=null){
            boolean source=n.id!=null&&n.archive==null&&!n.loading;
            qwenButton.setVisibility(source&&(sidePanel||playerLevel==2)?View.VISIBLE:View.GONE);
            qwenButton.setText(n.studio()?n.studioLabel():"Ultra Natural · Audiobook");
            String render=n.renderStatus();qwenProgress.setVisibility(View.GONE);qwenProgress.setText(render);updateQwenGeneration();
        }

        if(n.playing && n.prefs.getBoolean("awake",true))getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        speed.setText(n.archive==null?tr("Speed","Velocidad","Viteză","Vitesse")+" · "+rate(n.speed):Ui.s(R.string.ui_saved_audio));
        night=PaperPatterns.dark(pageTheme());
        if(busy||n.loading||n.lines.isEmpty()){counter.setText(exporting?Ui.s(R.string.ui_exporting_wav):busy?Ui.s(R.string.ui_importing):Ui.s(R.string.ui_opening));return;}
        updateReturnPosition();

        if(dragging)return;
        bar.setMax(n.lines.size()-1);bar.setProgress(n.pos);progress(n.pos);
        if(n.neural.waiting && n.archive==null)counter.setText(n.studio()?tr("Preparing Ultra Natural audio buffer…","Preparando audio Ultra Natural…","Se pregătește audio Ultra Natural…","Préparation audio Ultra Natural…"):Ui.s(R.string.ui_preparing)+Ui.voice(n.speaker)+"…");
        if(n.prefs.getStringSet("marks."+n.id,Collections.emptySet()).contains(""+n.pos))counter.setText("★ "+counter.getText());
        if(n.sleepAt>0 || n.afterSentence)percent.setText(Ui.s(R.string.ui_timer)+percent.getText());
        String voiceLabel=n.archive!=null?Ui.s(R.string.ui_source):n.studio()?n.studioLabel():n.castEnabled()?tr("Character cast","Personajes","Personaje","Personnages"):tr("Voice","Voz","Voce","Voix")+" · "+Ui.voice(n.speaker);
        if(n.castDownloading)counter.setText(n.castStatus);
        else if(!n.playbackFailure.isEmpty())counter.setText(Ui.t("Playback failed · Settings → Voice test"));
        String voiceCaption=sidePanel?"Voices":n.studio()?(n.studioSingle()?"Voices · Narrator":"Voices · Characters"):voiceLabel;
        if(!voiceCaption.contentEquals(voice.getText()))voice.setText(voiceCaption);
        voice.setContentDescription(voiceLabel);
        if(audio)return;
        if(bookPages()){
            scroll.setVisibility(View.GONE);pageBook.setVisibility(View.VISIBLE);
            boolean newBook=!n.id.equals(shown);shown=n.id;page=n.pos/PAGE;
            if(newBook){rows.clear();selected=-1;current=null;notes.refresh();}
            pageBook.sync();notes.follow();return;
        }
        if(pageBook.getVisibility()==View.VISIBLE){pageBook.cancelTurn();pageBook.setVisibility(View.GONE);scroll.setVisibility(View.VISIBLE);shown=null;}
        boolean reopening=!n.id.equals(shown);
        if(reopening||n.pos<page*PAGE||n.pos>=page*PAGE+rows.size()){
            shown=n.id;page=Math.max(0,n.pos/PAGE-1);selected=-1;current=null;track();render();notes.refresh();
        }
        if(wordSelection!=null)return;
        boolean changed=selected!=n.pos;
        if(changed){
            if(selected>=0&&selected<n.lines.size()&&current!=null){
                notes.shade(current,selected);current.setTextColor(night?0xfff6eddf:0xff222222);current.setText(styledPassage(selected));
            }
            int row=n.pos-page*PAGE;
            if(row<0||row>=rows.size()){shown=null;return;}
            selected=n.pos;current=rows.get(row);
            notes.shade(current,selected);
        }
        SpannableString s=styledPassage(selected);
        highlight(s,0,s.length());
        if(!TextUtils.equals(current.getText(),s)||changed||n.playing||n.end>0||(current.getText() instanceof Spanned&&((Spanned)current.getText()).getSpans(0,current.length(),BackgroundColorSpan.class).length>0))current.setText(s);
        if((reopening||!manualReadingScroll&&changed&&n.pos==page*PAGE)&&!n.playing&&n.archive==null)restoreReadingPosition();
        else if(tracking && (changed || n.end>0))center();
        notes.follow();
    }
    void restoreReadingPosition(){
        if(bookPages()){pageBook.sync();return;}
        final String book=n.id;final int at=n.pos;
        scroll.post(()->{
            if(n==null||n.loading||n.playing||!book.equals(n.id)||n.pos!=at||manualReadingScroll||
                at<page*PAGE||at-page*PAGE>=rows.size())return;
            if(at==0){scroll.scrollTo(0,0);return;}
            View row=rows.get(at-page*PAGE);View outer=row.getParent() instanceof FrameLayout?(View)row.getParent():row;
            scroll.scrollTo(0,Math.max(0,outer.getTop()-dp(12)));
        });
    }
    void center(){
        if(chapterJump)return;
        if(bookPages()){pageBook.sync();return;}
        scroll.post(()->{
            if(current==null || n==null || current.getLayout()==null || !tracking)return;
            int y=current.getTop()+(current.getParent() instanceof FrameLayout?((View)current.getParent()).getTop():0)+current.getPaddingTop()+current.getLayout().getLineTop(
                current.getLayout().getLineForOffset(Math.min(current.length(),Math.max(0,n.start))));
            int local=y-scroll.getScrollY(),height=scroll.getHeight();
            if(selected==0 && n.start==0 && y<height-40)scroll.scrollTo(0,0);
            else if(local<8 || local>height*.65f)scroll.smoothScrollTo(0,Math.max(0,y-height/4));
        });
    }
    static String tr(String en,String es,String ro,String fr){
        if(UiTranslation.active())return Ui.t(en);
        switch(Ui.locale().getLanguage()){case "es":return es;case "ro":return ro;case "fr":return fr;default:return en;}
    }
    TextView actionButton(String label,Runnable action,boolean primary){
        TextView t=chip(label,action);t.setSingleLine(false);t.setEllipsize(null);t.setTextSize(14);
        t.setMinHeight(dp(44));pad(t,9,7);
        t.setBackground(GlassUI.ripple(this,GlassUI.themed(this,Themes.current(),primary,19)));t.setTextColor(primary?GlassUI.onAccent():INK);
        t.setFocusable(true);GlassUI.pressMotion(t);MenuArt.attach(this,t,MenuArt.type(label),primary?GlassUI.onAccent():INK);return t;
    }
    void homeMenu(){
        if(n==null||n.loading||busy||n.making&&!n.translating()||n.id==null)return;
        showHomeNow();
    }
    private void showHomeNow(){
        leaveAudio();saveVisibleReading();manualReadingScroll=false;
        if(pageBook!=null)pageBook.cancelTurn();
        boolean wasReader=!showingHome;
        focusedReading=false;updateReaderChrome();
        if(home==null){home=new HomeScreen(this);navigationRoot.addView(home,new FrameLayout.LayoutParams(-1,-1));}
        if(wordSelection!=null)wordSelection.finish();
        if(ink!=null&&ink.drawing)ink.setDrawing(false);
        showingHome=true;readerScreen.setVisibility(View.GONE);home.setVisibility(View.VISIBLE);home.signature=null;home.refresh();updateReadingBars();if(wasReader)FolioMotion.enter(home,0,dp(10));
        updateBookOrientation();
        home.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
    }
    void selectBook(String key,boolean listen){
        BookEditions.choose(this,key,false,id->openEdition(id,listen));
    }
    void openEdition(String id,boolean listen){
        if(n==null||n.loading||n.making)return;
        if(listen)audioMode();else{if(audio)readAlong();openReader();}
        if(!id.equals(n.id)||n.archive!=null)n.open(id,listen);else if(listen&&!n.playing)listenNow();
    }
    void bookLanguages(){
        if(n==null||n.id==null||n.archive!=null)return;
        BookEditions.choose(this,n.id,true,id->openEdition(id,audio));
    }
    void openReader(){
        if(n==null||n.loading)return;
        if(!showingHome)return;
        showingHome=false;if(home!=null)home.setVisibility(View.GONE);
        if(twoPages())focusedReading=true;
        readerScreen.setVisibility(View.VISIBLE);updateReaderChrome();updateReadingBars();if(n!=null&&!n.loading){shown=null;show();center();}FolioMotion.enter(readerScreen,0,dp(12));
        readerScreen.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
    }
    @Override public void onBackPressed(){
        if(audio){readAlong();return;}
        if(!showingHome&&ink!=null&&ink.drawing){ink.setDrawing(false);return;}
        if(focusedReading&&!showingHome){focusReading();return;}
        if(showingHome){openReader();return;}

        super.onBackPressed();
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(ImportWork.OPEN.equals(intent.getAction())&&importJobs!=null)importJobs.open(intent);
        if(DownloadWork.OPEN.equals(intent.getAction())){if(n==null)openDownloadsOnConnect=true;else downloads();}
        launchLibrary=Intent.ACTION_MAIN.equals(intent.getAction());
        if(launchLibrary&&shelf!=null&&shelf.isShowing())shelf.dismiss();
        completeLaunch();
    }
    void downloads(){
        if(downloadScreen!=null&&downloadScreen.isShowing())return;
        downloadScreen=new DownloadsScreen(this);downloadScreen.show();
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("askedDownloadNotifications",false)){
            getPreferences(0).edit().putBoolean("askedDownloadNotifications",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},72);
        }
    }
    void articles(){
        discover("");if(discover!=null&&discover.isShowing()){
            discover.articles=true;discover.updateFilters();discover.submit();
        }
    }
    LanguageSetup setupScreen;
    boolean applyingInterface;
    void languageSetup(boolean first){if(isDestroyed()||isFinishing()||setupScreen!=null&&setupScreen.isShowing())return;setupScreen=new LanguageSetup(this,first);setupScreen.show();}
    void maybeApplyInterface(){
        if(isDestroyed()||isFinishing()||applyingInterface||busy||!hasWindowFocus()||setupScreen!=null&&setupScreen.isShowing()||n!=null&&n.playing)return;
        String code=Ui.interfaceCode();if(Ui.prefs().getBoolean("machineInterface",false)&&UiTranslation.ready(this,code)&&!code.equals(UiTranslation.loadedCode())){Ui.refresh();if(code.equals(UiTranslation.loadedCode())){applyingInterface=true;recreate();}}
    }
    LanguageResources languageScreen;
    void languageResources(){if(languageScreen!=null&&languageScreen.isShowing())return;languageScreen=new LanguageResources(this);languageScreen.show();}
    DictionaryScreen dictionaryScreen;
    ActionMode wordSelection;
    TextView selectedWordView;
    void defineSelection(String word){String clean=WordLookup.clean(word);if(!WordLookup.valid(clean)){Ui.notifyUser(tr("Select a word or short phrase","Selecciona una palabra o frase breve","Selectează un cuvânt sau o expresie","Sélectionnez un mot ou une expression"));return;}if(n!=null)n.pause();tracking=false;new WordDefinition(this,clean).show();}
    void installWordSelection(TextView t,int index){
        t.setTextIsSelectable(true);
        t.setHighlightColor(night?0xff516e8b:0xffc3ddeb);
        t.setCustomSelectionActionModeCallback(new ActionMode.Callback(){
            public boolean onCreateActionMode(ActionMode mode,Menu menu){
                wordSelection=mode;selectedWordView=t;tracking=false;Ui.prefs().edit().putBoolean("wordToolsSeen",true).apply();if(n!=null)n.pause();
                menu.add(0,7001,0,tr("Dictionary","Diccionario","Dicționar","Dictionnaire")).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                menu.add(0,7002,1,tr("Translate","Traducir","Tradu","Traduire")).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
                menu.add(0,7003,2,tr("Pronounce","Pronunciar","Pronunță","Prononcer"));
                menu.add(0,7004,3,tr("Note / highlight","Nota / resaltar","Notiță / evidențiere","Note / surligner"));return true;
            }
            public boolean onPrepareActionMode(ActionMode mode,Menu menu){return false;}
            public boolean onActionItemClicked(ActionMode mode,MenuItem item){
                int action=item.getItemId();if(action<7001||action>7004)return false;
                int a=t.getSelectionStart(),b=t.getSelectionEnd();if(a<0||b<0||a==b)return true;
                String word=t.getText().subSequence(Math.min(a,b),Math.max(a,b)).toString().trim();
                int noteIndex=pageBook!=null&&pageBook.owns(t)?pageBook.sentenceAt(t,Math.min(a,b)):index;mode.finish();
                t.post(()->{if(isDestroyed()||n==null)return;switch(action){case 7001:defineSelection(word);break;case 7002:if(!word.isEmpty())wordTranslation(word);break;case 7003:pronounce(word);break;case 7004:notes.open(noteIndex);break;}});return true;
            }
            public void onDestroyActionMode(ActionMode mode){if(wordSelection==mode){wordSelection=null;selectedWordView=null;}}
        });
    }
    void dictionary(String word){dictionary(word,null);}
    void dictionary(String word,String preferredLanguage){
        if(dictionaryScreen!=null&&dictionaryScreen.isShowing())dictionaryScreen.dismiss();
        dictionaryScreen=new DictionaryScreen(this,word,preferredLanguage);dictionaryScreen.show();
    }
    void sentenceTools(int index,String word){
        Ui.prefs().edit().putBoolean("wordToolsSeen",true).apply();
        String[] labels=word.isEmpty()?new String[]{"Add note / highlight","Dictionary"}:new String[]{"Define · "+word,"Translate word","Highlight / add note","Pronounce","Copy word"};
        new FolioSheet.Builder(this).setTitle(Ui.t("Reading tools")).setItems(labels,(d,i)->{
            if(word.isEmpty()){if(i==0)notes.open(index);else dictionary("");return;}
            switch(i){case 0:defineSelection(word);break;case 1:wordTranslation(word);break;case 2:notes.open(index);break;case 3:pronounce(word);break;
                case 4:((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Word",word));Ui.notifyUser("Word copied");break;}
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void wordTranslation(String word){
        List<String> codes=Languages.translations();if(codes.size()<2)return;
        String preferred=n==null?"":n.language(n.id);if(!codes.contains(preferred))preferred=codes.contains(Ui.phone().getLanguage())?Ui.phone().getLanguage():"en";
        LinearLayout panel=box(true);Spinner from=new Spinner(this),to=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Languages.labels(codes));
        from.setAdapter(adapter);to.setAdapter(adapter);from.setSelection(Math.max(0,codes.indexOf(preferred)));to.setSelection(codes.indexOf(preferred)==0?1:0);
        panel.addView(label(Ui.t("From"),16,INK,true));panel.addView(from,-1,dp(54));panel.addView(label(Ui.t("To"),16,INK,true));panel.addView(to,-1,dp(54));
        new FolioSheet.Builder(this).setTitle(Ui.t("Translate: ")+word).setView(panel).setPositiveButton(Ui.t("Translate"),(d,i)->{
            String src=codes.get(from.getSelectedItemPosition()),dst=codes.get(to.getSelectedItemPosition());if(src.equals(dst)){Ui.notifyUser("Choose different languages");return;}
            com.google.mlkit.nl.translate.Translator client=com.google.mlkit.nl.translate.Translation.getClient(new com.google.mlkit.nl.translate.TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build());
            client.translate(word).addOnCompleteListener(t->{client.close();if(isFinishing()||isDestroyed())return;
                if(t.isSuccessful())new FolioSheet.Builder(this).setTitle(word).setMessage(t.getResult()).setPositiveButton(Ui.s(R.string.ui_done),null).show();
                else new FolioSheet.Builder(this).setTitle(Ui.t("Translation model needed")).setMessage(Ui.t("Download the selected languages to translate offline.")).setPositiveButton(Ui.t("Download"),(a,k)->{DownloadWork.language(this,src,dst);downloads();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
            });
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    android.speech.tts.TextToSpeech wordSpeaker;
    void pronounce(String word){String lang=n==null?"":n.language(n.id);pronounceInLanguage(word,lang.isEmpty()?Ui.phone():Locale.forLanguageTag(lang));}
    void pronounceInLanguage(String word,Locale locale){
        if(n!=null)n.pause();
        if(wordSpeaker!=null){wordSpeaker.shutdown();wordSpeaker=null;}
        wordSpeaker=new android.speech.tts.TextToSpeech(this,status->{
            if(wordSpeaker==null||isDestroyed())return;
            if(status!=android.speech.tts.TextToSpeech.SUCCESS||wordSpeaker.setLanguage(locale)<0){Ui.notifyUser("No installed phone voice for this language");return;}
            wordSpeaker.speak(word,android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,"folio-word");
        });
    }
    static String wordAt(String text,int offset){
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("[\\p{L}\\p{M}]+(?:['’][\\p{L}\\p{M}]+)*").matcher(text);
        while(m.find())if(offset>=m.start()&&offset<=m.end())return m.group();
        return "";
    }
    void allTools(){
        if(n==null||busy||n.loading||n.making)return;if(audio)readAlong();openReader();
        new BookToolsMenu(this).open(0);
    }
    void help(){if(guide!=null&&guide.isShowing())return;guide=new FeatureGuide(this,false);guide.show();}
    void tutorial(){if(guide!=null&&guide.isShowing())guide.dismiss();guide=new FeatureGuide(this,true);guide.show();}
    void listenNow(){if(n==null||n.loading)return;openReader();if(n.playing)return;if(n.castEnabled()&&!n.castReady())prepareCastForReading();else if(!n.castEnabled()&&n.speaker>=0&&!Neural.assetsReady(this,n.speaker)){DownloadWork.voice(this,n.speaker);downloads();}else n.play();}
    VisualGallery visualGallery;
    void visuals(){if(visualGallery!=null&&visualGallery.isShowing())return;visualGallery=new VisualGallery(this);visualGallery.show();}
    ThemeStudio themeStudio;
    void interfaceStyle(){if(themeStudio!=null&&themeStudio.isShowing())return;themeStudio=new ThemeStudio(this);themeStudio.show();}
    void updateReaderChrome(){
        if(readerTop==null||readerShortcuts==null||readerPanel==null)return;
        int v=focusedReading||(ink!=null&&ink.drawing)?View.GONE:View.VISIBLE;
        readerTop.setVisibility(v);readerShortcuts.setVisibility(sidePanel?View.GONE:v);readerPanel.setVisibility(v);
        if(sideControls!=null)sideControls.setVisibility(v);
    }
    void updateReadingBars(){
        boolean full=focusedReading&&!showingHome;
        Window w=getWindow();
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=w.getInsetsController();
            if(c!=null){
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if(full)c.hide(WindowInsets.Type.systemBars());else c.show(WindowInsets.Type.systemBars());
            }
        }else{
            w.getDecorView().setSystemUiVisibility(full?
                View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY:
                Themes.dark()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        if(navigationRoot!=null)navigationRoot.requestApplyInsets();
    }
    View outerRow(int i){
        View row=rows.get(i);
        while(row.getParent() instanceof View&&row.getParent()!=body)row=(View)row.getParent();
        return row;
    }
    void focusReading(){
        if(n==null||n.loading||busy||n.making)return;
        openReader();if(ink.drawing)ink.setDrawing(false);
        if(bookPages()){
            if(wordSelection!=null)wordSelection.finish();pageBook.cancelTurn();focusedReading=!focusedReading;updateReaderChrome();updateReadingBars();pageBook.sync();return;
        }
        saveVisibleReading();
        final String book=n.id;final int section=page;
        int y=scroll.getScrollY(),idx=0;
        for(int k=0;k<rows.size();k++){idx=k;if(outerRow(k).getBottom()>y+dp(8))break;}
        final int anchor=page*PAGE+idx,offset=rows.isEmpty()?0:Math.max(0,y-outerRow(idx).getTop());
        boolean followed=tracking;
        if(wordSelection!=null)wordSelection.finish();
        focusedReading=!focusedReading;manualReadingScroll=false;
        updateReaderChrome();updateReadingBars();
        shown=null;show();tracking=followed;
        scroll.post(()->{
            if(n!=null&&!n.loading&&book.equals(n.id)&&anchor>=page*PAGE&&anchor-page*PAGE<rows.size()&&!manualReadingScroll)
                scroll.scrollTo(0,Math.max(0,outerRow(anchor-page*PAGE).getTop()+offset));
        });
        FolioMotion.enter(body,0,dp(4));
        if(!focusedReading){FolioMotion.enter(readerTop,0,-dp(10));FolioMotion.enter(readerShortcuts,0,-dp(7));FolioMotion.enter(readerPanel,0,dp(14));}
        if(focusedReading&&!Ui.prefs().getBoolean("focusHint.v2",false)){
            Ui.prefs().edit().putBoolean("focusHint.v2",true).apply();
            Ui.notifyUser(tr("Tap the page or press Back for controls. Swipe left/right for sections.",
                "Toca la página o vuelve atrás para los controles. Desliza para cambiar de sección.",
                "Atinge pagina sau apasă Înapoi. Glisează pentru secțiuni.",
                "Touchez la page ou revenez en arrière. Balayez pour changer de section."));
        }
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            gestureReading=false;gestureMultitouch=false;
            if(!audio&&!bookPages()&&!showingHome&&scroll!=null&&n!=null&&!n.loading&&ink!=null&&!ink.drawing){
                int[] loc=new int[2];scroll.getLocationInWindow(loc);
                float x=e.getX(),y=e.getY();
                gestureReading=x>=loc[0]&&x<loc[0]+scroll.getWidth()&&y>=loc[1]&&y<loc[1]+scroll.getHeight();
                gestureX=x;gestureY=y;gestureTime=e.getEventTime();
                gestureTop=!scroll.canScrollVertically(-1);gestureBottom=!scroll.canScrollVertically(1);
            }
        }else if(action==MotionEvent.ACTION_POINTER_DOWN)gestureMultitouch=true;
        else if(action==MotionEvent.ACTION_MOVE&&gestureReading&&!gestureMultitouch&&n!=null&&
            Math.abs(e.getY()-gestureY)>ViewConfiguration.get(this).getScaledTouchSlop()&&Math.abs(e.getY()-gestureY)>Math.abs(e.getX()-gestureX)){
            tracking=false;
            if(n.playing){manualReadingScroll=false;if(follow!=null)follow.setVisibility(View.VISIBLE);}
            else if(n.archive==null){manualReadingScroll=true;queueReadingCheckpoint();}
        }else if(action==MotionEvent.ACTION_UP&&gestureReading&&focusedReading&&!gestureMultitouch&&wordSelection==null&&n!=null&&!n.loading){
            gestureReading=false;
            int direction=ReadingGesture.classify((e.getX()-gestureX)/getResources().getDisplayMetrics().density,
                (e.getY()-gestureY)/getResources().getDisplayMetrics().density,e.getEventTime()-gestureTime,false,false);
            if(direction==ReadingGesture.TAP){
                MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                if(direction==ReadingGesture.TAP)focusReading();
                else{
                    int first=page*PAGE;
                    if(direction==ReadingGesture.NEXT&&first+PAGE<n.lines.size())turnSection(first+PAGE,1);
                    else if(direction==ReadingGesture.PREVIOUS&&first>0)turnSection(first-1,-1);
                }
                return true;
            }
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)gestureReading=false;
        return super.dispatchTouchEvent(e);
    }
    void sections(){
        if(n==null||n.loading)return;
        if(!n.chapters.isEmpty()){chapters();return;}
        openReader();
        ArrayList<String> titles=new ArrayList<>();ArrayList<Integer> positions=new ArrayList<>();
        if(titles.size()<2){titles.clear();positions.clear();int step=Math.max(PAGE,((n.lines.size()+99)/100+PAGE-1)/PAGE*PAGE);
            for(int i=0;i<n.lines.size();i+=step){titles.add("Section "+(i/PAGE+1)+" · "+n.lines.get(i).substring(0,Math.min(65,n.lines.get(i).length())));positions.add(i);}}
        new FolioSheet.Builder(this).setTitle(Ui.t("Chapters / reading sections")).setItems(titles.toArray(new String[0]),(d,i)->jump(positions.get(i))).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void compareTranslation(){
        if(n==null||n.loading||n.archive!=null)return;String root=n.family(n.id),currentId=n.id;
        ArrayList<String> ids=new ArrayList<>();for(String key:n.books.getAll().keySet())if(!key.equals(currentId)&&n.family(key).equals(root))ids.add(key);if(Narrator.SAMPLE.equals(root)&&!currentId.equals(root)&&!ids.contains(root))ids.add(root);
        if(ids.isEmpty()){Ui.notifyUser("Translate this book first to compare versions.");return;}
        String[] names=new String[ids.size()];for(int i=0;i<names.length;i++)names[i]=n.books.getString(ids.get(i),"Original text");
        new FolioSheet.Builder(this).setTitle(Ui.t("Compare language versions")).setItems(names,(d,i)->comparison(ids.get(i),currentId)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void comparison(String other,String currentId){
        if(!currentId.equals(n.id))return;List<String> currentLines=new ArrayList<>(n.lines);String currentName=n.title,otherName=n.books.getString(other,"Original text");int position=n.pos;
        new Thread(()->{try{
            if(Narrator.SAMPLE.equals(other)){Ui.notifyUser("Open the original sample separately to compare it.");return;}
            List<String> otherLines=Passages.split(Documents.read(openFileInput(other),Documents.MAX*4));if(otherLines.isEmpty())throw new IOException();
            runOnUiThread(()->{if(isDestroyed()||!currentId.equals(n.id))return;
                LinearLayout panel=box(true);panel.addView(label(Ui.t("Approximate matching sections; sentences can split differently after translation."),14,MUTED,false));
                SeekBar seek=new SeekBar(this);seek.setMax(Math.max(0,(currentLines.size()-1)/8));seek.setProgress(position/8);panel.addView(seek,-1,dp(48));
                LinearLayout columns=box(false);panel.addView(columns,-1,-2);TextView left=label("",17,INK,false),right=label("",17,INK,false);pad(left,8,8);pad(right,8,8);left.setTextIsSelectable(true);right.setTextIsSelectable(true);flex(columns,left);flex(columns,right);
                Runnable update=()->{int start=seek.getProgress()*8;int otherStart=(int)((long)start*otherLines.size()/Math.max(1,currentLines.size()));left.setText(currentName+"\n\n"+String.join("\n\n",currentLines.subList(start,Math.min(start+8,currentLines.size()))));right.setText(otherName+"\n\n"+String.join("\n\n",otherLines.subList(Math.min(otherStart,otherLines.size()-1),Math.min(otherStart+8,otherLines.size()))));};
                seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean user){update.run();}});update.run();ScrollView sc=new ScrollView(this);sc.addView(panel,-1,-2);new FolioSheet.Builder(this).setTitle(Ui.t("Compare versions")).setView(sc).setPositiveButton(Ui.s(R.string.ui_done),null).show();
            });
        }catch(Exception e){Ui.notifyUser("Could not open the other edition.");}},"Compare versions").start();
    }
    void vocabulary(){if(vocabularyScreen!=null&&vocabularyScreen.isShowing())return;vocabularyScreen=new VocabularyScreen(this);vocabularyScreen.show();}
    static long bytes(File f){if(f.isFile())return f.length();long total=0;File[] list=f.listFiles();if(list!=null)for(File child:list)total+=bytes(child);return total;}
    void storageSummary(){
        new Thread(()->{
            long documents=0,dict=0;File[] files=getFilesDir().listFiles();
            if(files!=null)for(File f:files){if(f.getName().startsWith("dictionary"))dict+=bytes(f);else documents+=bytes(f);}
            long models=bytes(getNoBackupFilesDir()),cache=bytes(getCacheDir()),free=getFilesDir().getUsableSpace();
            String result="Books, notes and other files: "+mb(documents)+"\\nDictionaries: "+mb(dict)+"\\nModels and other private resources: "+mb(models)+"\\nTemporary cache: "+mb(cache)+"\\nAvailable device storage: "+mb(free);
            runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())new FolioSheet.Builder(this).setTitle(Ui.t("Storage")).setMessage(result).setPositiveButton(Ui.s(R.string.ui_done),null).show();});
        },"Folio storage").start();
    }
    static String mb(long n){return String.format(Locale.getDefault(),"%.1f MB",n/1000000.0);}
    LinearLayout mainNavigation(int active,Runnable close){
        LinearLayout outer=box(true);pad(outer,3,3);
        if(active>0)outer.addView(new NavigationMini(this),-1,-2);
        LinearLayout bar=box(false);pad(bar,4,4);GlassUI.floatBar(this,bar);
        outer.addView(bar,-1,-2);
        String[] names={tr("Library","Biblioteca","Bibliotecă","Bibliothèque"),Ui.t("Audio"),tr("Tools","Herramientas","Instrumente","Outils"),tr("+ Add","+ Añadir","+ Adaugă","+ Ajouter")};
        String[] symbols={"Library","Saved audio","Reading tools","Add document"};
        for(int i=0;i<names.length;i++){
            final int dest=i;boolean chosen=active==1&&i==0;
            LinearLayout item=box(true);item.setGravity(Gravity.CENTER);pad(item,2,5);item.setMinimumHeight(dp(54));
            if(chosen&&!Themes.dark())item.setBackground(GlassUI.ripple(this,GlassUI.enabled()?GlassUI.gradient(this,GlassUI.radius(Themes.current(),25),0x90ffffff,GlassUI.alpha(GlassUI.tint(),62)):GlassUI.gradient(this,GlassUI.radius(Themes.current(),22),0xfffbfbfb,GlassUI.tint())));
            else item.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24245843),null,GlassUI.solid(this,Color.WHITE,20)));
            Icons icon=new Icons(this,symbols[i],chosen?GlassUI.accent():INK);icon.setFocusable(false);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.addView(icon,dp(27),dp(27));
            TextView caption=label(names[i],11,chosen?GlassUI.accent():MUTED,chosen);caption.setSingleLine();caption.setAutoSizeTextTypeUniformWithConfiguration(9,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);caption.setGravity(Gravity.CENTER);caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(caption,-1,-2);
            item.setSelected(chosen);item.setContentDescription(names[i]);item.setFocusable(true);item.setOnClickListener(v->{
                if(n==null||n.loading){Ui.notifyUser(Ui.s(R.string.ui_opening));return;}
                close.run();openReader();switch(dest){case 0:if(!chosen)library();break;case 1:audioLibrary();break;case 2:allTools();break;case 3:add();break;}
            });
            GlassUI.pressMotion(item);flex(bar,item);
        }
        return outer;
    }
    void findVoices(String query){voices();if(picker!=null&&picker.isShowing())picker.searchFor(query);}
    void backup(){new FolioSheet.Builder(this).setTitle(Ui.t("Backup and restore")).setItems(new String[]{"Export backup","Restore backup"},(d,i)->{if(i==0)BackupTools.export(this);else BackupTools.chooseRestore(this);}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();}
    void bookTrash(){
        if(n==null)return;SharedPreferences trash=getSharedPreferences("bookTrash",0);ArrayList<String> keys=new ArrayList<>(trash.getAll().keySet());Collections.sort(keys);
        if(keys.isEmpty()){Ui.notifyUser("No recently removed books.");return;}
        String[] labels=new String[keys.size()];for(int i=0;i<labels.length;i++)labels[i]=trash.getString(keys.get(i),"Book");
        new FolioSheet.Builder(this).setTitle(Ui.t("Recently removed books")).setItems(labels,(d,i)->{
            String key=keys.get(i);new FolioSheet.Builder(this).setTitle(labels[i]).setItems(new String[]{"Restore","Delete permanently"},(a,k)->{
                if(k==0){if(new File(getFilesDir(),key).isFile()&&n.books.edit().putString(key,labels[i]).commit()){trash.edit().remove(key).apply();Ui.notifyUser("Book restored");}else Ui.notifyUser("Book file unavailable");}
                else new FolioSheet.Builder(this).setTitle(Ui.t("Permanently delete this book?")).setMessage(Ui.t("The local text will be removed. Notes are kept.")).setPositiveButton(Ui.t("Delete"),(x,y)->{if(deleteFile(key)||!new File(getFilesDir(),key).exists()){deleteFile("original-"+key+".pdf");deleteFile("outline-"+key);deleteFile("pdfpages-"+key);Documents.clearReadCache(this,key);trash.edit().remove(key).apply();Ui.notifyUser("Book deleted");}}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void moreMenu(){new SettingsScreen(this).show();}
    void libraryLayout(){
        new FolioSheet.Builder(this).setTitle("Library layout")
            .setSingleChoiceItems(new String[]{"Grid · original covers","Bookshelf · leather-bound spines","List · details and recordings"},LibraryArrangement.index(LibraryLayoutSwitch.selected()),(d,i)->setLibraryLayout(LibraryArrangement.VALUES[i]))
            .setNegativeButton("Cancel",null).show();
    }
    void setLibraryLayout(String layout){
        if(!LibraryLayoutSwitch.selected().equals(layout))LibraryLayoutSwitch.save(layout);
        if(home!=null)home.refreshLibrary();if(shelf!=null&&shelf.isShowing())shelf.refreshLayout();
    }
    void allVoices(){
        if(n==null||busy||n.choosing||n.making||n.loading)return;
        if(n.archive!=null){defaultVoiceMenu();return;}
        picker=new VoicePicker(this,n);picker.show();
    }
    void manageStorage(){new FolioSheet.Builder(this).setTitle("Manage storage").setItems(new String[]{"Books · delete or restore","Voices · remove local models","Saved audio · delete recordings","Recently removed books","Storage usage"},(d,i)->{if(i==0)library();else if(i==1)voices();else if(i==2)audioLibrary();else if(i==3)bookTrash();else storageSummary();}).setNegativeButton("Close",null).show();}
    void motionSettings(){new FolioSheet.Builder(this).setTitle("Motion and animations").setSingleChoiceItems(new String[]{"Smooth animations","Reduce motion"},Ui.prefs().getBoolean("reduceMotion",false)?1:0,(d,i)->{Ui.prefs().edit().putBoolean("reduceMotion",i==1).apply();d.dismiss();recreate();}).setNegativeButton("Cancel",null).show();}
    void defaultVoiceMenu(){
        if(n==null||n.loading||n.making||n.choosing)return;
        String current=n.defaultSpeaker()<0?"Automatic · phone language":Neural.name(n.defaultSpeaker());
        new FolioSheet.Builder(this).setTitle(Ui.t("Default voice · ")+current)
            .setItems(new String[]{"Choose natural voice","Automatic · match phone / book language"},(d,i)->{
                if(i==0){picker=new VoicePicker(this,n,true);picker.show();}
                else{n.setDefaultSpeaker(-1);Ui.notifyUser("Automatic narrator restored");}
            }).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
    void voiceTestMenu(){
        if(n==null||n.loading||n.making)return;
        int id=n.castEnabled()?n.castNarrator():n.speaker;
        if(id<0){Ui.notifyUser("Choose a natural voice to test it.");defaultVoiceMenu();return;}
        if(!VoicePacks.installed(getNoBackupFilesDir(),id)){DownloadWork.voice(this,id);downloads();return;}
        String language=Narrator.voiceLanguage(id);
        String sample=language.equals("es")?"Hola, esta es una prueba de voz.":language.equals("ro")?"Bună, aceasta este o probă de voce.":language.equals("fr")?"Bonjour, ceci est un test de voix.":language.equals("ar")?"مرحباً، هذا اختبار للصوت.":language.equals("en")?"This is a voice test.":n.lines.isEmpty()?"Folio":n.lines.get(Math.min(n.pos,n.lines.size()-1));
        n.pause();
        TextView status=label(Ui.t("Preparing ")+Neural.name(id)+" and testing speech synthesis…",16,INK,false);pad(status,12,12);
        FolioSheet dialog=new FolioSheet.Builder(this).setTitle(Ui.t("Voice engine test")).setView(status).setNegativeButton(Ui.s(R.string.ui_close),null).create();
        dialog.show();n.neural.check(id,sample,message->{if(dialog.isShowing())status.setText(message);});
    }
    OnlineLibrary onlineLibrary;
    void catalog(){if(n==null||busy||n.loading||n.making)return;if(onlineLibrary!=null&&onlineLibrary.isShowing())return;onlineLibrary=new OnlineLibrary(this);onlineLibrary.show();}
    static final String[] FONT_NAMES={"Source Serif 4","DM Sans","Serif","Sans serif","Monospace","Classic serif italic","Sans condensed","Sans light","Sans medium","Sans condensed medium","Serif bold"};
    int readerFont(){return Math.max(0,Math.min(FONT_NAMES.length-1,n.prefs.getInt("readerTypeface",n.prefs.getBoolean("serif",true)?0:1)));}
    Typeface readingFace(int i){
        switch(i){case 1:return regular;case 2:return Typeface.SERIF;
            case 3:return Typeface.create("sans-serif",Typeface.NORMAL);
            case 4:return Typeface.MONOSPACE;case 5:return Typeface.create("serif",Typeface.ITALIC);case 6:return Typeface.create("sans-serif-condensed",Typeface.NORMAL);case 7:return Typeface.create("sans-serif-light",Typeface.NORMAL);case 8:return Typeface.create("sans-serif-medium",Typeface.NORMAL);case 9:return Typeface.create("sans-serif-condensed-medium",Typeface.NORMAL);case 10:return Typeface.create("serif",Typeface.BOLD);default:return prose;}
    }
    void drawings(){if(n==null||n.loading||n.archive!=null)return;String book=n.id;List<String> files=InkStore.locations(getFilesDir(),book);if(files.isEmpty()){Ui.notifyUser("No drawings yet. Tap Draw on page while reading.");return;}
        String[] names=new String[files.size()];for(int i=0;i<names.length;i++){String[] parts=files.get(i).split("_");names[i]=(parts[1].equals("pdf")?"PDF page ":"Sentence ")+(Integer.parseInt(parts[2])+1);}
        new FolioSheet.Builder(this).setTitle(Ui.t("Saved page drawings")).setItems(names,(d,i)->{String[] parts=files.get(i).split("_");int at=Integer.parseInt(parts[2]);if(parts[1].equals("pdf")){if(OriginalPdf.available(this,book)){Ui.prefs().edit().putInt("pdfPage."+book,at).apply();new OriginalPdf(this,book).show();}else Ui.notifyUser("Original PDF unavailable.");}else if(at<n.lines.size()&&files.get(i).equals(InkStore.key(book,"text",at,n.lines.get(at)))){openReader();jump(at);ink.setDrawing(true);scroll.post(()->{if(n!=null&&book.equals(n.id)&&at>=page*PAGE&&at-page*PAGE<rows.size()){View row=rows.get(at-page*PAGE);View parent=(View)row.getParent();scroll.scrollTo(0,parent instanceof FrameLayout?parent.getTop():row.getTop());}});}else Ui.notifyUser("The text changed; original drawing is preserved in backup.");}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void repairPdf(){
        if(n==null||n.loading||n.making||busy||n.archive!=null||!OriginalPdf.available(this,n.id))return;
        String source=n.id;
        String title=n.title+tr(" (rescanned)"," (reescaneado)"," (rescanat)"," (renumérisé)");
        new FolioSheet.Builder(this)
            .setTitle(tr("Rescan saved PDF","Reescanear PDF guardado","Rescanează PDF-ul salvat","Renumériser le PDF enregistré"))
            .setMessage(tr("Run a detailed offline scan of both columns. This can take longer. Your notes and recordings stay with the original copy.",
                "Escanea ambas columnas sin conexión y con más detalle. Puede tardar más. Tus notas y grabaciones quedan en la copia original.",
                "Scanează ambele coloane offline, cu mai multe detalii. Poate dura mai mult. Notițele și înregistrările rămân în copia originală.",
                "Numérise les deux colonnes hors ligne avec plus de détail. Cela peut prendre plus de temps. Vos notes et enregistrements restent dans l’original."))
            .setPositiveButton(tr("Rescan","Reescanear","Rescanează","Renumériser"),(d,i)->
                importBook(title,p->Documents.rescan(getApplicationContext(),source,title,p)))
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }

    void openPdfDestination(Chapters.Entry entry){
        String source=n.archive==null?n.id:n.archive.book;
        if(OriginalPdf.available(this,source))new OriginalPdf(this,source,entry.pdfPage,entry.pdfTop).show();
    }

    void reviewPdfPage(int page){
        if(n==null)return;
        String source=n.archive==null?n.id:n.archive.book;
        if(OriginalPdf.available(this,source))new OriginalPdf(this,source,Math.max(0,page),0).show();
    }

    String pdfCoverage(){
        if(n==null||n.archive!=null)return null;
        String[] values=n.prefs.getString("pdfCoverage."+n.id,"").split(":");
        if(values.length!=4)return null;
        if(Boolean.parseBoolean(values[3]))return tr("Text extraction stopped at page ","La extracción terminó en la página ",
            "Extragerea s-a oprit la pagina ","L’extraction s’est arrêtée à la page ")+values[0]+Ui.s(R.string.ui_of)+values[1];
        if(!values[1].equals(values[2]))return tr("Pages with readable text ","Páginas con texto legible ",
            "Pagini cu text lizibil ","Pages avec du texte lisible ")+values[2]+"/"+values[1];
        return null;
    }

    void originalPdf(){if(n==null||n.loading)return;String id=n.archive==null?n.id:n.archive.book;if(!OriginalPdf.available(this,id)){Ui.notifyUser("Original PDF unavailable. Import the PDF again to keep its original pages.");return;}new OriginalPdf(this,id).show();}
    void appearance(){
        if(n==null || n.loading || n.making)return;
        openReader();if(!InkStore.locations(getFilesDir(),n.id).isEmpty())Ui.notifyUser("Changing text layout may shift handwritten ink. Original PDF markings retain page coordinates.");LinearLayout panel=box(true);pad(panel,4,8);
        FolioSheet dialog=new FolioSheet.Builder(this).setTitle(tr("Text and paper","Texto y papel","Text și hârtie","Texte et papier"))
            .setView(panel).setPositiveButton(Ui.s(R.string.ui_done),null).create();
        TextView font=actionButton(Ui.t("Font · ")+FONT_NAMES[readerFont()],()->{dialog.dismiss();fontMenu();},false);panel.addView(font,-1,-2);
        font.setTypeface(readingFace(readerFont()));
        if(n.archive==null)panel.addView(actionButton(Ui.t("Reading layout · ")+layoutName(),()->{dialog.dismiss();readingLayout();},false),-1,-2);
        LinearLayout size=box(false);panel.addView(size,-1,-2);
        TextView number=label(n.prefs.getInt("font",20)+" sp",18,INK,true);number.setGravity(Gravity.CENTER);
        size.addView(chip(Ui.t("A −"),()->resizeReading(-2,number)));flex(size,number);size.addView(chip(Ui.t("A +"),()->resizeReading(2,number)));
        TextView theme=actionButton(Ui.t("Paper · ")+PaperPatterns.NAMES[pageTheme()],()->{dialog.dismiss();paperMenu();},false);panel.addView(theme,-1,-2);
        LinearLayout margins=box(false);panel.addView(margins,-1,-2);
        TextView margin=label(Ui.t("Margins · ")+n.prefs.getInt("readerMargin",16)+" dp",16,INK,true);margin.setGravity(Gravity.CENTER);margins.addView(chip("−",()->adjustMargin(-4,margin)));flex(margins,margin);margins.addView(chip("+",()->adjustMargin(4,margin)));
        String[] alignments={"Left aligned","Justified"};
        panel.addView(actionButton(Ui.t("Text alignment"),()->new FolioSheet.Builder(this).setTitle(Ui.t("Text alignment")).setSingleChoiceItems(alignments,n.prefs.getBoolean("justifyText",false)?1:0,(d,i)->{n.prefs.edit().putBoolean("justifyText",i==1).apply();shown=null;show();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show(),false),-1,-2);
        dialog.show();
    }
    void fontMenu(){
        LinearLayout panel=box(true);
        TextView preview=label(Ui.t("The best stories stay with us.\nAa Bb Cc 123"),22,INK,false);preview.setTypeface(readingFace(readerFont()));pad(preview,8,12);panel.addView(preview,-1,-2);
        TextView selectedFont=label(Ui.t("Selected: ")+FONT_NAMES[readerFont()],15,MUTED,true);panel.addView(selectedFont);
        for(int i=0;i<FONT_NAMES.length;i++){
            final int index=i;TextView choice=actionButton(FONT_NAMES[i],()->{
                n.prefs.edit().putInt("readerTypeface",index).putBoolean("serif",index==0||index==2||index==5||index==10).apply();
                preview.setTypeface(readingFace(index));selectedFont.setText(Ui.t("Selected: ")+FONT_NAMES[index]);redrawReading();
            },false);choice.setTypeface(readingFace(i));choice.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);panel.addView(choice,-1,-2);
        }
        new FolioSheet.Builder(this).setTitle(Ui.t("Fonts · available offline")).setView(panel).setPositiveButton(Ui.s(R.string.ui_done),null).show();
    }
    void redrawReading(){saveVisibleReading();boolean following=tracking;shown=null;show();tracking=following;if(!bookPages())restoreReadingPosition();}
    void adjustMargin(int delta,TextView number){int value=Math.max(4,Math.min(36,n.prefs.getInt("readerMargin",16)+delta));n.prefs.edit().putInt("readerMargin",value).apply();number.setText(Ui.t("Margins · ")+value+" dp");redrawReading();}
    void resizeReading(int delta,TextView number){
        int value=Math.min(40,Math.max(14,n.prefs.getInt("font",20)+delta));
        n.prefs.edit().putInt("font",value).apply();number.setText(value+" sp");redrawReading();
    }
    void turnSection(int index,int direction){saveVisibleReading();jump(index);FolioMotion.enter(body,direction*dp(36),0);if(focusedReading&&!n.playing){if(direction>0)scroll.post(()->scroll.scrollTo(0,0));else restoreReadingPosition();}}
    int pageTheme(){return PaperPatterns.clamp(n.prefs.getInt("pageTheme",Themes.dark()?10:n.prefs.getBoolean("night",false)?3:n.prefs.getBoolean("paperTexture",true)?1:0));}
    int paperIntensity(){return Math.max(0,Math.min(2,n.prefs.getInt("paperIntensity",1)));}
    Drawable paperDrawable(int style,int intensity){
        Bitmap bitmap=Bitmap.createBitmap(PaperPatterns.pixels(style,intensity),PaperPatterns.SIZE,PaperPatterns.SIZE,Bitmap.Config.ARGB_8888);
        BitmapDrawable tile=new BitmapDrawable(getResources(),bitmap);tile.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);return tile;
    }
    void paperMenu(){
        LinearLayout panel=box(true);
        TextView preview=label(Ui.t("A good book is a quiet place.\nEvery page brings a new story."),21,PaperPatterns.dark(pageTheme())?0xfff6eddf:INK,false);preview.setTypeface(readingFace(readerFont()));pad(preview,16,22);preview.setBackground(paperDrawable(pageTheme(),paperIntensity()));panel.addView(preview,-1,-2);
        TextView heading=label(Ui.t("Paper texture strength"),16,INK,true);pad(heading,0,8);panel.addView(heading);
        LinearLayout strength=box(false);panel.addView(strength,-1,-2);
        String[] names={"Off","Low","Medium"};TextView[] choices=new TextView[3];ArrayList<TextView> swatches=new ArrayList<>();
        Runnable refresh=()->{
            preview.setBackground(paperDrawable(pageTheme(),paperIntensity()));preview.setTextColor(PaperPatterns.dark(pageTheme())?0xfff6eddf:INK);
            for(int k=0;k<3;k++){if(choices[k]!=null){choices[k].setText((k==paperIntensity()?"✓ ":"")+names[k]);choices[k].setSelected(k==paperIntensity());}}
            for(int k=0;k<swatches.size();k++){TextView v=swatches.get(k);v.setText((k==pageTheme()?"✓  ":"")+PaperPatterns.NAMES[k]);v.setBackground(paperDrawable(k,paperIntensity()));}
            paperTile=null;paperKey=-1;redrawReading();
        };
        for(int i=0;i<3;i++){final int j=i;choices[i]=actionButton(names[i],()->{n.prefs.edit().putInt("paperIntensity",j).apply();refresh.run();},false);flex(strength,choices[i]);}
        for(int i=0;i<PaperPatterns.NAMES.length;i++){
            final int j=i;TextView v=label(PaperPatterns.NAMES[i],19,PaperPatterns.dark(i)?0xfff6eddf:INK,true);v.setMinHeight(dp(54));v.setGravity(Gravity.CENTER_VERTICAL);pad(v,14,12);v.setFocusable(true);
            v.setOnClickListener(view->{n.prefs.edit().putInt("pageTheme",j).putBoolean("night",PaperPatterns.dark(j)).putBoolean("paperTexture",j!=0).apply();Ui.prefs().edit().remove("visualPaper").apply();refresh.run();});
            swatches.add(v);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);panel.addView(v,lp);
        }
        refresh.run();new FolioSheet.Builder(this).setTitle(Ui.t("Paper · included offline")).setView(panel).setPositiveButton(Ui.s(R.string.ui_done),null).show();
    }
    Drawable paper(){
        int style=pageTheme(),intensity=paperIntensity(),key=style*3+intensity;
        if(paperTile==null||paperKey!=key){
            Drawable photo=style==1&&intensity>0?VisualAssets.paper(this,false):null;
            paperTile=photo instanceof BitmapDrawable?((BitmapDrawable)photo).getBitmap():Bitmap.createBitmap(PaperPatterns.pixels(style,intensity),PaperPatterns.SIZE,PaperPatterns.SIZE,Bitmap.Config.ARGB_8888);
            paperKey=key;
        }
        BitmapDrawable tile=new BitmapDrawable(getResources(),paperTile);tile.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);return tile;
    }
    void render(){
        scroll.setBackground(paper());
        if(wordSelection!=null)wordSelection.finish();
        body.removeAllViews();rows.clear();ink.reset();ink.bar.setVisibility(n.archive==null&&ink.drawing?View.VISIBLE:View.GONE);if(n.archive!=null&&ink.drawing)ink.setDrawing(false);pad(body,n.prefs.getInt("readerMargin",16),6);
        int first=page*PAGE,last=Math.min(n.lines.size(),first+PAGE*3);
        for(int i=first;i<last;i++)insertReadingRow(i,false);
        scrollGeneration++;adjustingScroll=false;scroll.scrollTo(0,0);
    }
    SpannableString styledPassage(int index){
        SpannableString text=new SpannableString(n.displayLine(index));
        BibleLabels.apply(text,0,n,index);
        return text;
    }
    void insertReadingRow(int index,boolean prepend){
        TextView t=label("",n.prefs.getInt("font",20),night?0xfff6eddf:0xff222222,false);
        t.setText(styledPassage(index));
        t.setTypeface(readingFace(readerFont()));t.setJustificationMode(n.prefs.getBoolean("justifyText",false)?android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD:android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE);
        installWordSelection(t,index);t.setLineSpacing(dp(n.prefs.getBoolean("spacing",false)?10:4),1.05f);pad(t,5,5);if(n.verseStart(index))t.setPadding(dp(5),dp(14),dp(5),dp(5));t.setIncludeFontPadding(false);
        if(!n.chapters.isEmpty()&&(n.chapters.get(0).bible?Chapters.standaloneBibleHeading(n.lines.get(index)):
            n.chapters.stream().anyMatch(entry->entry.position==index&&n.lines.get(index).trim().equalsIgnoreCase(entry.title.trim())))){
            if(n.chapters.stream().anyMatch(entry->entry.position==index)){
                t.setTypeface(readingFace(readerFont()),Typeface.BOLD);
                t.setGravity(Gravity.CENTER);
                t.setAccessibilityHeading(true);
                pad(t,5,16);
            }
        }
        t.setOnClickListener(v->{if(wordSelection!=null||t.hasSelection()||ink.drawing)return;if(focusedReading){focusReading();return;}jump(index);if(!n.playing)n.play();});
        View outer=t;
        if(n.archive==null){
            FrameLayout layer=new FrameLayout(this);layer.addView(t,new FrameLayout.LayoutParams(-1,-2));
            if(!focusedReading)layer.addView(ink.layer(InkStore.key(n.id,"text",index,n.lines.get(index))),new FrameLayout.LayoutParams(-1,-1));
            outer=layer;
        }
        String bookTitle=n.bookHeading(index);
        if(!bookTitle.isEmpty()){
            LinearLayout group=box(true);
            TextView heading=label(bookTitle,n.prefs.getInt("font",20),night?0xfff6eddf:0xff222222,true);
            heading.setGravity(Gravity.CENTER);heading.setAccessibilityHeading(true);pad(heading,5,16);
            group.addView(heading,-1,-2);group.addView(outer,-1,-2);outer=group;
        }
        if(prepend){body.addView(outer,0,new LinearLayout.LayoutParams(-1,-2));rows.add(0,t);}
        else{body.addView(outer,-1,-2);rows.add(t);}
    }
    void extendScrollWindow(){
        if(adjustingScroll||bookPages()||showingHome||n==null||n.loading||rows.isEmpty()||!Objects.equals(n.id,shown)||wordSelection!=null||ink.drawing)return;
        int y=scroll.getScrollY(),h=scroll.getHeight(),first=page*PAGE,last=first+rows.size();
        if(h<=0)return;
        boolean top=y<Math.max(dp(100),h/2)&&first>0;
        boolean bottom=body.getHeight()-y-h<Math.max(dp(100),h/2)&&last<n.lines.size();
        if(!top&&!bottom)return;
        int visible=0;while(visible<rows.size()-1&&outerRow(visible).getBottom()<=y+dp(8))visible++;
        View anchor=outerRow(visible);int offset=y-anchor.getTop();
        adjustingScroll=true;int ticket=++scrollGeneration;
        if(bottom){
            for(int i=last;i<Math.min(n.lines.size(),last+PAGE);i++)insertReadingRow(i,false);
            if(rows.size()>PAGE*5&&visible>=PAGE*2&&selected>=first+PAGE){
                for(int i=0;i<PAGE;i++){body.removeView(outerRow(0));rows.remove(0);}
                page++;
                // Header artwork is only at the start of the book.
                while(body.getChildCount()>rows.size())body.removeViewAt(0);
            }
        }else{
            int newFirst=Math.max(0,first-PAGE);
            for(int i=first-1;i>=newFirst;i--)insertReadingRow(i,true);
            page=newFirst/PAGE;
            if(rows.size()>PAGE*5&&selected<first+PAGE*3){
                for(int i=0;i<PAGE;i++){int k=rows.size()-1;body.removeView(outerRow(k));rows.remove(k);}
            }
        }
        notes.refresh();
        scroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){
                if(scroll.getViewTreeObserver().isAlive())scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                if(ticket==scrollGeneration){if(anchor.getParent()==body)scroll.scrollTo(0,Math.max(0,anchor.getTop()+offset));adjustingScroll=false;if(manualReadingScroll)queueReadingCheckpoint();}
                return true;
            }
        });
        scroll.requestLayout();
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
        if(focused){FolioScreen.focus(this,getWindow());updateReadingBars();getWindow().getDecorView().post(this::maybeApplyInterface);}
    }
    private boolean launchLibrary,resumed;
    // The service can finish opening the last book before or after onResume.
    private void completeLaunch(){
        if(!launchLibrary||!resumed||isFinishing()||isDestroyed())return;
        if(!Ui.prefs().getBoolean("languageSetupComplete",false)){
            if(setupScreen==null)languageSetup(true);
            return;
        }
        if(setupScreen!=null&&setupScreen.first||n==null||n.id==null||n.loading||busy||n.making)return;
        launchLibrary=false;
        if(shelf!=null&&shelf.isShowing())shelf.dismiss();
        library();
    }
    protected void onResume(){
        super.onResume();resumed=true;completeLaunch();navigationRoot.removeCallbacks(ticker);navigationRoot.post(ticker);
        if(importJobs!=null)importJobs.resume();
        if(checkingVoices && n!=null){
            n.scanVoices();
            show();
        }
        checkingVoices=false;
    }
    CastLab castLab;
    void testCast(String lang){
        if(castLab!=null&&castLab.isShowing()){castLab.choose(lang);return;}
        if(n==null||n.loading||n.making||n.choosing||isFinishing())return;
        castLab=new CastLab(this,n,lang);castLab.show();
    }
    CharacterVoices characterScreen;
    void voiceHub(){
        if(n==null||n.id==null||n.loading||n.making||n.choosing){Ui.notifyUser(Ui.s(R.string.ui_opening));return;}
        if(n.archive!=null){voices();return;}
        String current=n.studio()?n.studioLabel():n.castEnabled()?"Character cast":"Single voice · "+Ui.voice(n.speaker);
        LinearLayout panel=box(true);
        FolioSheet dialog=new FolioSheet.Builder(this).setTitle(Ui.t("Voices · ")+current).setView(panel)
            .setNegativeButton(Ui.t("Close"),null).create();
        String lang=n.bookCode(n.id);
        if(n.studio()||"es".equals(lang)||"en".equals(lang)){
            Switch detect=Controls.toggle(this);
            detect.setText(tr("Detect characters and assign voices","Detectar personajes y asignar voces","Detectează personajele și atribuie voci","Détecter les personnages et attribuer les voix"));
            detect.setTextColor(INK);detect.setMinHeight(dp(52));detect.setChecked(n.detecting());detect.setEnabled(!n.rendering());
            panel.addView(detect,-1,-2);
            panel.addView(label(tr("Automatically recognize dialogue and give each character a different voice.","Reconoce el diálogo y da una voz distinta a cada personaje.","Recunoaște dialogul și dă fiecărui personaj o voce diferită.","Reconnaît les dialogues et donne une voix différente à chaque personnage."),14,MUTED,false));
            detect.setOnCheckedChangeListener((v,on)->{dialog.dismiss();n.detect(on);});
        }
        panel.addView(actionButton(tr("Narrator voice","Voz del narrador","Voce narator","Voix du narrateur"),()->{dialog.dismiss();voices();},false));
        if(Director.supports(lang))panel.addView(actionButton("Qwen · "+(Studio.installed(this)?Ui.t("Voices"):Studio.bundled(this)?Ui.t("Included"):"1.57 GB"),()->{
            dialog.dismiss();chooseQwenMode(!n.detecting(),this::characterVoices);
        },false));
        if(n.detecting()&&!n.studio()&&"en".equals(lang)&&!VoicePacks.installed(getNoBackupFilesDir(),3)){
            panel.addView(actionButton("Kokoro · "+Ui.t("Download")+" · 88 MB",()->{dialog.dismiss();DownloadWork.voice(this,3);downloads();},false));
        }
        panel.addView(actionButton(Ui.t("Audiobook settings"),()->{dialog.dismiss();qwenBookMenu();},false));
        dialog.show();
    }
    void characterVoices(){
        if(n==null||n.loading||!n.studio()||n.archive!=null||n.making)return;
        if(characterScreen!=null&&characterScreen.isShowing())return;
        characterScreen=new CharacterVoices(this);characterScreen.show();
    }
    void qwenBookMenu(){
        if(n==null||n.id==null||n.loading||n.archive!=null||n.making)return;
        String[] items={"Ultra Natural · Single narrator"+(n.studioSingle()?" ✓":""),"Ultra Natural · Character voices"+(n.studio()&&!n.studioSingle()?" ✓":""),"Generate / optimize full audiobook","Listen from saved reading position","Saved audio / export WAV","Stop background generation",QwenAlignment.installed(this)?"Word highlighting · model installed":"Enable word highlighting · 488 MB model","Character voice assignments\nChoose and preview individual voices"};
        new FolioSheet.Builder(this).setTitle(Ui.t("Ultra Natural · Audiobook"))
            .setMessage(Ui.t("Audio is saved sentence by sentence, without a duration limit. You can pause listening or use other apps while it generates. ")+n.renderStatus())
            .setMenuArt(true).setItems(items,(d,i)->{
                if(i==0||i==1)chooseQwenMode(i==0);
                else if(i==2||i==3){
                    if(!n.studio()||!Studio.installed(this)){chooseQwen();return;}
                    if(i==2)n.startQwenRender();else listenNow();
                }else if(i==4)audioLibrary();else if(i==5)n.stopQwenRender();else if(i==6)installQwenAlignment();else{if(n.studio())characterVoices();else chooseQwen();}
            }).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
    boolean installingAlignment;
    void installQwenAlignment(){
        if(QwenAlignment.installed(this)){n.message("Word alignment is ready. Generate / optimize the audiobook to align existing audio.");return;}
        if(installingAlignment)return;
        new FolioSheet.Builder(this).setTitle(Ui.t("Offline word highlighting"))
            .setMessage(Ui.t("Download a separate 488 MB multilingual Parakeet speech recognition model. It analyzes generated audio locally to time words. Unmatched words are not highlighted."))
            .setNegativeButton(Ui.t("Cancel"),null).setPositiveButton(Ui.t("Download"),(d,i)->{
                installingAlignment=true;final Narrator target=n;
                new Thread(()->{try{QwenAlignment.install(getApplicationContext(),pct->target.main.post(()->{if(!target.rendering()){target.lastRenderStatus="Word model download · "+pct+"%";target.refresh();}}));
                    target.main.post(()->{installingAlignment=false;target.lastRenderStatus="Word alignment ready · generate / optimize audiobook";target.refresh();target.message(target.lastRenderStatus);});
                }catch(Exception e){target.main.post(()->{installingAlignment=false;target.message("Word model download failed: "+e.getMessage());});}},"Folio alignment download").start();
            }).show();
    }
    void chooseQwen(){
        if(n==null||n.id==null||n.loading||n.making||n.archive!=null||n.castDownloading)return;
        new FolioSheet.Builder(this).setTitle(Ui.t("Ultra Natural narration mode")).setItems(new String[]{"Single narrator · one voice throughout","Character voices · different speakers"},(d,i)->chooseQwenMode(i==0)).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void chooseQwenMode(boolean single){chooseQwenMode(single,null);}
    void chooseQwenMode(boolean single,Runnable ready){
        if(n==null||n.id==null||n.loading||n.making||n.archive!=null||n.castDownloading)return;
        if(!Director.supports(n.studioLanguage())){n.message("Ultra Natural Voices supports "+Director.languageList()+". Choose a compatible book edition or standard voice.");return;}
        final Narrator target=n;final String book=n.id;
        if(target.rendering()&&(!target.studio()||target.studioSingle()!=single)){target.message("Stop generation before changing narration modes. Saved audio is kept.");return;}
        if(Studio.installed(this)){target.useStudio(true,single);if(ready!=null)ready.run();else target.message(target.studioLabel()+" selected. Play or generate the full audiobook.");return;}
        if(Studio.bundled(this)){prepareQwenMode(target,book,single,ready);return;}
        new FolioSheet.Builder(this).setTitle(Ui.t("Ultra Natural Voices · 1.57 GB"))
            .setMessage(Ui.t("Offline voices. Allow 1.8 GB free storage. Download once using Wi-Fi if the model is not included."))
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).setPositiveButton(Ui.s(R.string.ui_download),(dialog,i)->prepareQwenMode(target,book,single,ready)).show();
    }
    void prepareQwenMode(Narrator target,String book,boolean single,Runnable ready){
        if(target.castDownloading)return;
        final String label=Studio.bundled(this)?"Preparing Ultra Natural Voices":"Downloading Ultra Natural Voices";
        RemainingTime eta=new RemainingTime();eta.progress(android.os.SystemClock.elapsedRealtime(),0);
        target.castDownloading=true;target.castStatus=label+" · 0% · Estimating time…";target.refresh();target.message(target.castStatus);
        new Thread(()->{
            try{
                Studio.install(target.getApplicationContext(),pct->target.main.post(()->{eta.progress(android.os.SystemClock.elapsedRealtime(),pct);target.castStatus=label+" · "+pct+"% · "+eta.label(100-pct);target.refresh();}));
                target.main.post(()->{
                    target.castDownloading=false;target.castStatus="";
                    if(book.equals(target.id)&&!target.making&&target.archive==null){target.useStudio(true,single);if(ready!=null)ready.run();}
                    target.refresh();if(ready==null)target.message("Ultra Natural Voices ready offline. Tap Play.");
                });
            }catch(Exception e){target.main.post(()->{target.castDownloading=false;target.castStatus="";target.refresh();target.message("Ultra Natural Voices: "+VoiceStorage.display(e.getMessage())+" · Try again.");});}
        },"Qwen model preparation").start();
    }

    void prepareCastForReading(){
        if(n==null)return;
        if(n.studio()){if(n.queueMissingCharacterVoices())downloads();else chooseQwen();return;}
        String lang=n.castLang();
        n.downloadCast(lang);downloads();
    }
    void confirmCastDownload(String lang){
        long bytes=0;
        if(!"es".equals(lang))for(int v:Cast.packs("en"))if(!VoicePacks.installed(getNoBackupFilesDir(),v))bytes+=VoicePacks.size(v);
        if(!"en".equals(lang))for(int v:Cast.packs("es"))if(!VoicePacks.installed(getNoBackupFilesDir(),v))bytes+=VoicePacks.size(v);
        if(bytes==0){n.message("Character voices ready");return;}
        boolean es=Ui.locale().getLanguage().equals("es");
        new FolioSheet.Builder(this).setTitle(es?"Descargar voces":"Download character voices")
            .setMessage(((bytes+999999)/1000000)+" MB · "+(es?"Funcionan sin internet después de la descarga.":"Works offline after download."))
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).setPositiveButton(Ui.s(R.string.ui_download),(d,i)->n.downloadCast(lang)).show();
    }
    VoicePicker picker;
    void voices(){
        if(n==null || busy || n.choosing || n.making)return;
        if(n.archive!=null){
            if(n.books.contains(n.archive.book) || Narrator.SAMPLE.equals(n.archive.book))n.open(n.archive.book);
            else n.message(Ui.s(R.string.ui_the_source_book_was_removed_your_sav));
            return;
        }
        openReader();picker=new VoicePicker(this,n);
        picker.show();
    }
    protected void onPause(){resumed=false;saveVisibleReading();notes.flush();super.onPause();}
    protected void onStop(){
        // Android may foreground an existing launcher task without a new intent.
        if(!isChangingConfigurations()&&!isFinishing()&&!busy&&!Imports.active.get())launchLibrary=true;
        navigationRoot.removeCallbacks(ticker);
        if(castLab!=null&&castLab.isShowing())castLab.dismiss();
        if(translator!=null && translator.isShowing() && translator.running)translator.dismiss();
        if(picker!=null && picker.isShowing())picker.dismiss();
        // Background audio generation is owned by Narrator, not the saved-audio dialog.
        if(notes!=null)BackupTools.automatic(this);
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
        if(shelf!=null&&shelf.isShowing())return;
        shelf=new Bookshelf(this,n);
        shelf.show();
    }
    View pdfOptions(){
        LinearLayout panel=box(true);
        pad(panel,8,8);
        Switch scan=Controls.toggle(this);
        scan.setText(tr("Read text in PDF images","Leer texto de imágenes en PDF",
            "Citește textul din imaginile PDF","Lire le texte des images PDF"));
        scan.setTextSize(16);
        scan.setTextColor(INK);
        scan.setMinHeight(dp(48));
        scan.setChecked(Ui.prefs().getBoolean(PdfOcr.KEY,true));
        scan.setOnCheckedChangeListener((v,on)->{
            if(v.isEnabled())Ui.prefs().edit().putBoolean(PdfOcr.KEY,on).apply();
        });
        panel.addView(scan,-1,-2);
        String detail=tr("PDF size depends on free storage. Offline OCR adds text from images and scanned pages to new imports. This may take longer.",
            "El tamaño del PDF depende del espacio libre. El OCR sin conexión añade texto de imágenes y páginas escaneadas a las nuevas importaciones. Puede tardar más.",
            "Dimensiunea PDF depinde de spațiul liber. OCR offline adaugă textul din imagini și pagini scanate la importurile noi. Poate dura mai mult.",
            "La taille du PDF dépend de l’espace libre. La reconnaissance hors ligne ajoute le texte des images et des pages numérisées aux nouveaux imports. Cela peut prendre plus de temps.");
        panel.addView(label(detail,13,MUTED,false),-1,-2);
        Switch columns=Controls.toggle(this);
        columns.setText(tr("Restore two-column PDF scans","Ordenar escaneos PDF de dos columnas",
            "Reordonează scanările PDF pe două coloane","Réordonner les PDF numérisés à deux colonnes"));
        columns.setTextColor(INK);columns.setMinHeight(dp(48));
        columns.setChecked(Ui.prefs().getBoolean(PdfColumns.KEY,false));
        columns.setOnCheckedChangeListener((v,on)->{
            if(v.isEnabled())Ui.prefs().edit().putBoolean(PdfColumns.KEY,on).apply();
        });
        panel.addView(columns,-1,-2);
        panel.addView(label(tr("For scans like old Bibles. Reimport the original PDF to rebuild the text.",
            "Para escaneos como Biblias antiguas. Vuelve a importar el PDF original para reconstruir el texto.",
            "Pentru scanări precum Bibliile vechi. Importă din nou PDF-ul original pentru a reface textul.",
            "Pour les anciennes Bibles numérisées, par exemple. Réimportez le PDF original pour reconstruire le texte."),13,MUTED,false),-1,-2);
        Switch detailed=Controls.toggle(this);
        detailed.setText(tr("Detailed PDF scan","Escaneo detallado de PDF",
            "Scanare PDF detaliată","Numérisation PDF détaillée"));
        detailed.setTextColor(INK);
        detailed.setMinHeight(dp(48));
        detailed.setChecked(Ui.prefs().getBoolean(PdfOcr.DETAILED_KEY,false));
        Runnable update=()->{
            boolean on=detailed.isChecked();
            scan.setEnabled(false);
            columns.setEnabled(false);
            scan.setChecked(on||Ui.prefs().getBoolean(PdfOcr.KEY,true));
            columns.setChecked(on||Ui.prefs().getBoolean(PdfColumns.KEY,false));
            scan.setEnabled(!on);
            columns.setEnabled(!on);
        };
        detailed.setOnCheckedChangeListener((v,on)->{
            Ui.prefs().edit().putBoolean(PdfOcr.DETAILED_KEY,on).apply();
            update.run();
        });
        panel.addView(detailed,0,new LinearLayout.LayoutParams(-1,-2));
        panel.addView(label(tr(
            "This first import may take much longer, especially for large PDFs. Folio reads image text, restores two-column order, and checks small headings offline.",
            "La primera importación puede tardar mucho más, sobre todo con PDF grandes. Folio lee texto de imágenes, ordena las columnas y revisa encabezados pequeños sin conexión.",
            "Primul import poate dura mult mai mult, mai ales pentru PDF-uri mari. Folio citește textul din imagini, ordonează coloanele și verifică titlurile mici offline.",
            "Le premier import peut être nettement plus long, surtout pour les gros PDF. Folio lit le texte des images, réordonne les colonnes et vérifie les petits titres hors ligne."),
            13,MUTED,false),1,new LinearLayout.LayoutParams(-1,-2));
        update.run();
        return panel;
    }
    void add(){
        if(n==null || busy || n.making)return;
        new FolioSheet.Builder(this).setTitle(Ui.s(R.string.ui_add_to_library)).setImportArt(pdfOptions())
            .setItems(new String[]{Ui.s(R.string.ui_open_a_file_npdf_epub_docx_odt_html),Ui.s(R.string.ui_paste_text),Ui.s(R.string.ui_discover_books),"Scan phone downloads",Ui.s(R.string.files),Ui.s(R.string.folder)},(d,i)->{
                if(i==0)pickFile();else if(i==1)pasteText();else if(i==2)catalog();else if(i==3)DownloadScanner.launch(this);else Imports.choose(this,i==5);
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
            importBook(title.isEmpty()?Ui.s(R.string.ui_untitled):title,p->{p.update(title,2,"Saving text to library…",0,0);return Documents.save(getApplicationContext(),title.isEmpty()?Ui.s(R.string.ui_untitled):title,s);});
        }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    protected void onActivityResult(int request,int result,Intent data){
        // Returning from a system picker continues the import or export.
        launchLibrary=false;
        super.onActivityResult(request,result,data);
        if(request==DownloadScanner.ACCESS){if(DownloadScanner.permitted(this))DownloadScanner.launch(this);else Ui.notifyUser("Permission not granted. You can still choose files or folders.");return;}
        if(request==BackupTools.EXPORT&&result==RESULT_OK&&data!=null&&data.getData()!=null)BackupTools.write(this,data.getData());
        if(request==BackupTools.IMPORT&&result==RESULT_OK&&data!=null&&data.getData()!=null)BackupTools.restore(this,data.getData());
        if(request==Notebook.EXPORT && result==RESULT_OK && data!=null && data.getData()!=null)notes.write(data.getData());
        if((request==41 || request==42) && result==RESULT_OK && data!=null)Imports.start(this,request,data);
        if(request==13 && result==RESULT_OK && data!=null && data.getData()!=null && exportDir!=null){
            AudioLibrary.write(this,exportDir,data.getData());exportDir=null;
        }
        if(request==7 && result==RESULT_OK && data!=null && data.getData()!=null){
            Uri uri=data.getData();
            try{
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                String session=importJobs.begin(false,1);
                importJobs.queued(ImportWork.enqueue(getApplicationContext(),uri,session));
            }catch(SecurityException e){
                new FolioSheet.Builder(this).setTitle("Cannot import in the background")
                    .setMessage("This file provider did not grant lasting access. Save the file on your device and select it again.")
                    .setPositiveButton(Ui.t("OK"),null).show();
            }
        }
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==74&&importJobs!=null)importJobs.notificationChanged();
        if(request==DownloadScanner.LEGACY&&DownloadScanner.permitted(this))DownloadScanner.launch(this);
    }
    interface ImportTask {String run(Documents.Progress progress)throws Exception;}
    void importBook(String name,ImportTask task){
        if(busy||!Imports.active.compareAndSet(false,true)){Ui.notifyUser("An import is already running.");return;}
        busy=true;if(n!=null)n.pause();
        final ImportScreen screen=new ImportScreen(this,false,null);importProgress=screen;screen.show();screen.update(name,0,"Opening document…",0,0);
        new Thread(()->{
            try{
                String id=task.run((file,stage,message,done,total)->runOnUiThread(()->{if(!isDestroyed()&&screen.isShowing())screen.update(file,stage,message,done,total);}));
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()){Ui.notifyUser(Ui.s(R.string.ui_saved_to_library));return;}
                    if(n!=null){
                        screen.update(n.books.getString(id,name),3,"Finding chapters and opening book…",0,0);
                        openReader();n.open(id);importingBookId=id;
                        if(!n.loading)finishSingleImport();
                    }else{busy=false;screen.dismiss();importProgress=null;Ui.notifyUser(Ui.s(R.string.ui_saved_to_library));}
                });
            }catch(Exception|StackOverflowError|OutOfMemoryError e){
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    busy=false;importingBookId=null;screen.dismiss();importProgress=null;show();
                    new FolioSheet.Builder(this).setTitle(Ui.t("Import could not finish")).setMessage(Documents.describe(e)).setPositiveButton(Ui.t("OK"),null).show();
                });
            }finally{Imports.active.set(false);}
        },"Folio single book import").start();
    }
}
