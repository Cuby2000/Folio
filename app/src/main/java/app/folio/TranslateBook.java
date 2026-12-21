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

final class TranslateBook extends FolioScreen {
    final Reader r;
    final Narrator n;
    final String sourceId,root,base,known;
    final List<String> sources=new ArrayList<>(),targets=new ArrayList<>();
    final Map<String,String> localVoices=new HashMap<>();
    final Map<String,String> versions=new HashMap<>();
    TextView from,to;
    TextView status,listen,save,close,notice,downloadLanguages;
    Controls.Meter bar;
    volatile boolean canceled;
    boolean running;
    TranslateBook(Reader reader){
        super(reader);
        r=reader;n=r.n;sourceId=n.id;root=n.family(sourceId);
        base=BookEditions.title(n,sourceId);
        known=n.language(sourceId);
        sources.addAll(Languages.translations());
        for(Voice v:n.voices){
            String code=v.getLocale().getLanguage();
            if(sources.contains(code))localVoices.putIfAbsent(code,v.getName());
        }
        targets.addAll(sources);
        for(String key:n.books.getAll().keySet()){
            if(!key.equals(sourceId) && n.family(key).equals(root) && !n.language(key).isEmpty())versions.put(n.language(key),key);
        }
        if(root.equals(Narrator.SAMPLE))versions.put("en",root);
    }
    void heading(LinearLayout box,String text){
        TextView label=r.label(text,12,MUTED,true);label.setLetterSpacing(.12f);
        r.pad(label,2,10);box.addView(label,-1,-2);
    }
    TextView field(LinearLayout box,List<String> codes,String choice){
        String[] labels=new String[codes.size()];
        for(int i=0;i<labels.length;i++)labels[i]=language(codes.get(i));
        int initial=Math.max(0,codes.indexOf(choice));
        TextView value=r.label(labels[initial]+"   ⌄",17,INK,true);
        value.setTag(codes.get(initial));value.setBackground(r.round(MINT,14));r.pad(value,16,16);
        value.setOnClickListener(v->new FolioSheet.Builder(r)
            .setTitle(Ui.s(codes==sources?R.string.ui_book_language:R.string.ui_listen_in))
            .setSingleChoiceItems(labels,codes.indexOf(value.getTag()),(d,index)->{
                value.setTag(codes.get(index));value.setText(labels[index]+"   ⌄");describe();
            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show());
        box.addView(value,-1,-2);
        return value;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        Window w=getWindow();w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(Themes.dark()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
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
        String target=n.prefs.getString("to",Ui.preferred().getLanguage());
        if(target.equals(start)||!targets.contains(target))target=targets.stream().filter(code->!code.equals(start)).findFirst().orElse("en");
        heading(body,Ui.s(R.string.ui_book_language));from=field(body,sources,start);
        from.setEnabled(root.equals(sourceId)&&!sourceId.equals(Narrator.SAMPLE));
        heading(body,Ui.s(R.string.ui_listen_in));to=field(body,targets,target);
        notice=r.label("",15,INK,true);r.pad(notice,4,16);body.addView(notice,-1,-2);
        bar=new Controls.Meter(r,false);
        body.addView(bar,-1,r.dp(14));bar.setVisibility(View.GONE);
        status=r.label("",14,MUTED,false);r.pad(status,4,12);body.addView(status,-1,-2);
        listen=r.chip(Ui.s(R.string.ui_translate_listen),()->start(true));listen.setTextSize(16);listen.setTextColor(Color.WHITE);
        listen.setBackground(r.round(INK,28));r.pad(listen,4,16);body.addView(listen,-1,-2);
        body.addView(new Space(r),1,r.dp(10));
        save=r.chip(Ui.s(R.string.ui_save_translated_text),()->start(false));r.pad(save,4,14);body.addView(save,-1,-2);
        downloadLanguages=r.actionButton(Reader.tr("Download languages for offline use","Descargar idiomas sin conexión","Descarcă limbile pentru utilizare offline","Télécharger les langues hors ligne"),()->{
            if(source().equals(target()))return;
            DownloadWork.language(r,source(),target());
            r.downloads();
        },false);body.addView(downloadLanguages,-1,-2);
        TextView help=r.label(Ui.s(R.string.ui_translated_by_google_on_this_phone_t),14,MUTED,false);
        r.pad(help,4,18);body.addView(help,-1,-2);describe();
    }
    String source(){return (String)from.getTag();}
    String target(){return (String)to.getTag();}
    int speaker(String code){
        String existing=versions.get(code);
        int fallback=TranslationJob.speaker(code);
        if(fallback<0 && !localVoices.containsKey(code))fallback=Catalog.recommended(code);
        if(existing==null)return fallback;
        int prev=n.prefs.getInt("speaker."+existing,fallback);
        if(prev>=0&&Narrator.voiceLanguage(prev).equals(code))return prev;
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
            Reader.tr("The translation is saved under this book. Choose a reading language whenever you open it.","La traducción se guarda en este libro. Elige el idioma al abrirlo.","Traducerea este salvată în această carte. Alege limba la deschidere.","La traduction est enregistrée avec ce livre. Choisissez la langue à l’ouverture."));
        listen.setText(exists?Ui.s(R.string.ui_open_listen):Ui.s(R.string.ui_translate_listen));
        save.setText(exists?Ui.s(R.string.ui_open_book):Reader.tr("Translate & read","Traducir y leer","Tradu și citește","Traduire et lire"));
        save.setSingleLine(false);save.setTextSize(17);
        save.setEnabled(!same);listen.setEnabled(!same&&(voice>=0||localVoices.containsKey(code)));downloadLanguages.setEnabled(!same);listen.setAlpha(same?.5f:1);
    }
    void update(String label,int percent){
        n.main.post(()->{
            if(canceled || !running)return;
            n.translationProgress(label,percent);
            if(!isShowing()||r.isDestroyed())return;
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
        List<String> lines=new ArrayList<>(n.lines);
        String sourceLayout=n.layout;float sourceSpeed=n.speed;
        canceled=false;
        if(!n.beginTranslation("Translating · "+base,()->canceled=true)){n.message("Finish the active audiobook or other task before translating.");return;}
        running=true;
        n.prefs.edit().putString("from",src).putString("to",dst).putString("lang."+sourceId,src).apply();
        from.setEnabled(false);to.setEnabled(false);close.setText(Reader.tr("Continue in background","Continuar en segundo plano","Continuă în fundal","Continuer en arrière-plan"));
        listen.setVisibility(View.GONE);save.setVisibility(View.GONE);downloadLanguages.setVisibility(View.GONE);bar.setVisibility(View.VISIBLE);
        
        update(Ui.s(R.string.ui_preparing_language_models),-1);
        n.worker.execute(()->{
            String book=existing;
            String error=null;
            try{
                if(book==null){
                    TranslatorOptions settings=new TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build();
                    File log=new File(n.getFilesDir(),"translation-"+sourceId+"-"+src+"-"+dst+"-"+sourceLayout);
                    String result;
                    RemainingTime eta=new RemainingTime();
                    try(Translator translator=Translation.getClient(settings)){
                        await(translator.downloadModelIfNeeded((Ui.prefs().getBoolean("wifiDownloads",false)?new DownloadConditions.Builder().requireWifi():new DownloadConditions.Builder()).build()),600);
                        result=TranslationJob.run(log,lines,
                            text->{long started=SystemClock.elapsedRealtime();String translated=await(translator.translate(text),90);eta.sample(SystemClock.elapsedRealtime()-started,1);return translated;},
                            ()->canceled,i->update(Ui.s(R.string.ui_translating_sentence)+i+Ui.s(R.string.ui_of)+lines.size()+" · "+eta.label(lines.size()-i),(int)(i*100L/lines.size())));
                    }
                    if(canceled)throw new CancellationException();
                    book=Documents.save(n,base+" · "+language(dst),result);
                    n.prefs.edit().putString("family."+book,root).putString("base."+book,base)
                        .putString("lang."+book,dst).putInt("speaker."+book,voice)
                        .putString("phone."+book,localVoices.get(dst)).putFloat("rate."+book,sourceSpeed).commit();
                    log.delete();
                }
                if(play && !canceled){
                    if(!VoicePacks.installed(n.getNoBackupFilesDir(),voice)){
                        update(Ui.s(R.string.ui_getting)+Neural.name(voice)+"…",0);
                        RemainingTime downloadEta=new RemainingTime();downloadEta.progress(SystemClock.elapsedRealtime(),0);
                        VoicePacks.download(n.getNoBackupFilesDir(),voice,p->{
                            if(canceled)throw new CancellationException();
                            downloadEta.progress(SystemClock.elapsedRealtime(),p);update(Ui.s(R.string.ui_downloading)+Neural.name(voice)+" · "+p+"% · "+downloadEta.label(100-p),p);
                        });
                    }
                    android.content.SharedPreferences.Editor edit=n.prefs.edit().putInt("speaker."+book,voice).putBoolean("voice.manual."+book,true);
                    if(voice<0)edit.putString("phone."+book,localVoices.get(dst));
                    edit.apply();
                }
            }catch(Exception e){
                error=book==null?Ui.s(R.string.ui_translation_stopped_check_your_conne):
                    Ui.s(R.string.ui_text_saved_voice_download_failed)+VoicePacks.failure(e);
            }
            String key=book,problem=error;
            n.main.post(()->{
                running=false;
                if(!n.translating())return;
                n.finishTranslation(canceled?"Translation progress saved. Choose the same languages to resume.":problem!=null?problem:"Translation saved in your library.");
                if(r.isDestroyed()||!isShowing())return;
                boolean visible=getWindow()!=null&&getWindow().getDecorView().hasWindowFocus();
                dismiss();
                if(!canceled&&visible&&key!=null)n.open(key,play&&problem==null);
            });
        });
    }
    public void dismiss(){
        // Closing the dialog leaves its foreground job running. Pause from the notification.
        super.dismiss();
    }
}
