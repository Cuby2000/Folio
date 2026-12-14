package app.folio;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.speech.tts.Voice;
import android.view.*;
import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.tasks.Task;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static app.folio.Reader.*;
import static app.folio.Ui.language;

final class TranslateBook extends Dialog {
    final Reader r;
    final Narrator n;
    final String sourceId,root,base,known;
    final List<String> sources=new ArrayList<>(),targets=new ArrayList<>();
    final Map<String,String> localVoices=new HashMap<>();
    final Map<String,String> versions=new HashMap<>();
    Spinner from,to;
    TextView status,listen,save,close,notice;
    ProgressBar bar;
    volatile boolean canceled;
    boolean running;
    TranslateBook(Reader reader){
        super(reader,android.R.style.Theme_Material_Light_NoActionBar);
        r=reader;n=r.n;sourceId=n.id;root=n.family(sourceId);
        base=n.books.getString(root,n.prefs.getString("base."+sourceId,n.title));
        known=n.language(sourceId);
        sources.addAll(TranslateLanguage.getAllLanguages());
        sources.sort(Comparator.comparing(Ui::language));
        for(Voice v:n.voices){
            String code=v.getLocale().getLanguage();
            if(sources.contains(code))localVoices.putIfAbsent(code,v.getName());
        }
        targets.addAll(Arrays.asList("en","es","ro"));
        for(String code:sources)if((localVoices.containsKey(code) || Catalog.recommended(code)>=0) && !targets.contains(code))targets.add(code);
        for(String key:n.books.getAll().keySet()){
            if(!key.equals(sourceId) && n.family(key).equals(root) && !n.language(key).isEmpty())versions.put(n.language(key),key);
        }
        if(root.equals(Narrator.SAMPLE))versions.put("en",root);
    }
    void heading(LinearLayout box,String text){
        TextView label=r.label(text,12,MUTED,true);label.setLetterSpacing(.12f);
        r.pad(label,2,10);box.addView(label,-1,-2);
    }
    Spinner field(LinearLayout box,List<String> codes,String choice){
        List<String> names=new ArrayList<>();
        for(String code:codes)names.add(language(code));
        Spinner spinner=new Spinner(getContext());
        ArrayAdapter<String> choices=new ArrayAdapter<>(getContext(),android.R.layout.simple_spinner_item,names);
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(choices);spinner.setSelection(Math.max(0,codes.indexOf(choice)));
        LinearLayout frame=r.box(false);frame.setBackground(r.round(MINT,16));r.pad(frame,6,0);
        frame.addView(spinner,-1,r.dp(52));box.addView(frame,-1,-2);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){if(to!=null&&!running)describe();}
            public void onNothingSelected(AdapterView<?> p){}
        });
        return spinner;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        Window w=getWindow();w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll=new ScrollView(r);scroll.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return in;
        });
        LinearLayout body=r.box(true);r.pad(body,20,16);scroll.addView(body,-1,-2);setContentView(scroll);
        LinearLayout top=r.box(false);body.addView(top,-1,-2);
        TextView title=r.label(Ui.s(R.string.ui_translate_book),25,INK,true);title.setTypeface(r.display);r.flex(top,title);
        close=r.chip(Ui.s(R.string.ui_close),this::dismiss);top.addView(close);
        TextView name=r.label(n.title,18,MUTED,false);name.setMaxLines(2);r.pad(name,2,14);body.addView(name,-1,-2);
        String start=known.isEmpty()?n.prefs.getString("from","en"):known;
        String target=n.prefs.getString("to","es");
        if(target.equals(start)||!targets.contains(target))target=start.equals("en")?"es":"en";
        heading(body,Ui.s(R.string.ui_book_language));from=field(body,sources,start);
        from.setEnabled(root.equals(sourceId)&&!sourceId.equals(Narrator.SAMPLE));
        heading(body,Ui.s(R.string.ui_listen_in));to=field(body,targets,target);
        notice=r.label("",15,INK,true);r.pad(notice,4,16);body.addView(notice,-1,-2);
        bar=new ProgressBar(r,null,android.R.attr.progressBarStyleHorizontal);
        body.addView(bar,-1,r.dp(14));bar.setVisibility(View.GONE);
        status=r.label("",14,MUTED,false);r.pad(status,4,12);body.addView(status,-1,-2);
        listen=r.chip(Ui.s(R.string.ui_translate_listen),()->start(true));listen.setTextSize(16);listen.setTextColor(Color.WHITE);
        listen.setBackground(r.round(INK,28));r.pad(listen,4,16);body.addView(listen,-1,-2);
        body.addView(new Space(r),1,r.dp(10));
        save=r.chip(Ui.s(R.string.ui_save_translated_text),()->start(false));r.pad(save,4,14);body.addView(save,-1,-2);
        TextView help=r.label(Ui.s(R.string.ui_translated_by_google_on_this_phone_t),14,MUTED,false);
        r.pad(help,4,18);body.addView(help,-1,-2);describe();
    }
    String source(){return sources.get(from.getSelectedItemPosition());}
    String target(){return targets.get(to.getSelectedItemPosition());}
    int speaker(String code){
        String existing=versions.get(code);
        int fallback=TranslationJob.speaker(code);
        if(fallback<0 && !localVoices.containsKey(code))fallback=Catalog.recommended(code);
        if(existing==null)return fallback;
        int prev=n.prefs.getInt("speaker."+existing,fallback);
        if(prev>=10000 && Catalog.of(prev).locale.getLanguage().equals(code))return prev;
        if(code.equals("es") && prev>=100 && prev<=102)return prev;
        if(code.equals("en") && prev>=0 && prev<100)return prev;
        return fallback;
    }
    void describe(){
        String code=target();
        boolean same=code.equals(source()),exists=versions.containsKey(code);
        int voice=speaker(code);
        String name=voice<0?Ui.s(R.string.ui_phone_voice):Neural.name(voice);
        boolean available=VoicePacks.installed(r.getNoBackupFilesDir(),voice);
        notice.setText(language(code)+"  ·  "+name+(available?Ui.s(R.string.ui_on_device):"  ·  "+((VoicePacks.size(voice)+999999)/1000000)+Ui.s(R.string.ui_mb_voice)));
        status.setText(same?Ui.s(R.string.ui_choose_a_different_language):exists?Ui.s(R.string.ui_this_version_is_already_in_your_libr):
            Ui.s(R.string.ui_a_new_copy_will_be_saved_your_origin));
        listen.setText(exists?Ui.s(R.string.ui_open_listen):Ui.s(R.string.ui_translate_listen));
        save.setText(exists?Ui.s(R.string.ui_open_book):Ui.s(R.string.ui_save_translated_text));
        save.setEnabled(!same);listen.setEnabled(!same);listen.setAlpha(same?.5f:1);
    }
    void update(String label,int percent){
        r.runOnUiThread(()->{
            if(canceled || !running)return;
            status.setText(label);bar.setIndeterminate(percent<0);if(percent>=0)bar.setProgress(percent);
        });
    }
    private <T> T await(Task<T> task,int seconds)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+seconds*1000L;
        while(!canceled){
            try{return Tasks.await(task,500,TimeUnit.MILLISECONDS);}
            catch(TimeoutException wait){if(SystemClock.elapsedRealtime()>=deadline)throw wait;}
        }
        throw new CancellationException();
    }
    void start(boolean play){
        if(running || !sourceId.equals(n.id))return;
        String src=source(),dst=target(),existing=versions.get(dst);
        if(src.equals(dst))return;
        int voice=speaker(dst);
        List<String> lines=n.lines;
        n.pause();n.finishSession();n.making=true;running=true;
        n.prefs.edit().putString("from",src).putString("to",dst).putString("lang."+sourceId,src).apply();
        from.setEnabled(false);to.setEnabled(false);close.setText(Ui.s(R.string.ui_pause));
        listen.setVisibility(View.GONE);save.setVisibility(View.GONE);bar.setVisibility(View.VISIBLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        update(Ui.s(R.string.ui_preparing_language_models),-1);
        n.worker.execute(()->{
            String book=existing;
            String error=null;
            try{
                if(book==null){
                    TranslatorOptions settings=new TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build();
                    File log=new File(r.getFilesDir(),"translation-"+sourceId+"-"+src+"-"+dst+"-"+n.layout);
                    String result;
                    try(Translator translator=Translation.getClient(settings)){
                        await(translator.downloadModelIfNeeded(new DownloadConditions.Builder().build()),600);
                        result=TranslationJob.run(log,lines,
                            text->await(translator.translate(text),90),
                            ()->canceled,i->update(Ui.s(R.string.ui_translating_sentence)+i+Ui.s(R.string.ui_of)+lines.size(),(int)(i*100L/lines.size())));
                    }
                    if(canceled)throw new CancellationException();
                    book=Documents.save(r,base+" · "+language(dst),result);
                    n.prefs.edit().putString("family."+book,root).putString("base."+book,base)
                        .putString("lang."+book,dst).putInt("speaker."+book,voice)
                        .putString("phone."+book,localVoices.get(dst)).putFloat("rate."+book,n.speed).commit();
                    log.delete();
                }
                if(play && !canceled){
                    if(!VoicePacks.installed(r.getNoBackupFilesDir(),voice)){
                        update(Ui.s(R.string.ui_getting)+Neural.name(voice)+"…",0);
                        VoicePacks.download(r.getNoBackupFilesDir(),voice,p->{
                            if(canceled)throw new CancellationException();
                            update(Ui.s(R.string.ui_downloading)+Neural.name(voice)+" · "+p+"%",p);
                        });
                    }
                    android.content.SharedPreferences.Editor edit=n.prefs.edit().putInt("speaker."+book,voice);
                    if(voice<0)edit.putString("phone."+book,localVoices.get(dst));
                    edit.apply();
                }
            }catch(Exception e){
                error=book==null?Ui.s(R.string.ui_translation_stopped_check_your_conne):
                    Ui.s(R.string.ui_text_saved_voice_download_failed)+VoicePacks.failure(e);
            }
            String key=book,problem=error;
            n.main.post(()->{
                n.making=false;running=false;
                if(canceled || r.isDestroyed() || !isShowing())return;
                dismiss();
                if(problem!=null)n.message(problem);
                if(key!=null)n.open(key,play && problem==null);
            });
        });
    }
    public void dismiss(){
        if(running){canceled=true;n.message(Ui.s(R.string.ui_pausing_choose_the_same_languages_to));}
        super.dismiss();
    }
}
