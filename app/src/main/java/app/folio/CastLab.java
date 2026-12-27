package app.folio;

import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import android.content.SharedPreferences;
import java.io.File;
import java.util.*;
import java.util.concurrent.CancellationException;
import static app.folio.Reader.*;

/** Demo-only model comparison. Each model keeps its own audio; replacement is atomic and isolated. */
final class CastLab extends FolioScreen {
    final Reader r;final Narrator n;final Handler main=new Handler(Looper.getMainLooper());
    String lang;int model,mood,level=72,cursor;volatile int serial;
    boolean paused,active,focusHeld,closed,preparing,regenerating,choosingLanguage;
    EditText input;TextView pause,status,action,engineLabel,modelChoice,languageChoice,emotion,intensity,regenerate,ambienceStatus;
    LinearLayout roles,emotionPanel;ActivityPulse pulse;SeekBar amount;
    SharedPreferences settings,soundPrefs;Soundscape soundscape;
    List<Cast.Part> parts=Collections.emptyList();AmbienceTimeline sceneTimeline=AmbienceTimeline.empty(0);
    CastLab(Reader r,Narrator n,String lang){super(r);this.r=r;this.n=n;this.lang=lang;}
    String words(String en,String es){return "es".equals(Ui.locale().getLanguage())?es:en;}
    DemoAudioStore store(){return new DemoAudioStore(new File(r.getNoBackupFilesDir(),"demo-audio-v1"),lang);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);n.pause();n.choosing=true;n.previewFinished=this::stop;
        settings=r.getSharedPreferences("demo.comparison",0);soundPrefs=r.getSharedPreferences("soundscape.demo",0);
        soundscape=new Soundscape(r,main,soundPrefs);soundscape.listener(this::refreshAmbience);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);setContentView(root);
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        TextView title=r.label(Reader.tr("Test character voices","Probar voces de personajes","Testează vocile personajelor","Tester les voix des personnages"),26,INK,true);title.setTypeface(r.display);r.flex(top,title);
        top.addView(r.chip(words("Close","Cerrar"),this::dismiss));
        LinearLayout selectors=r.box(false);root.addView(selectors,-1,-2);
        languageChoice=r.chip("",this::selectLanguage);r.flex(selectors,languageChoice);selectors.addView(new Space(r),r.dp(8),1);
        modelChoice=r.chip("",this::selectModel);r.flex(selectors,modelChoice);
        ScrollView scroll=new ScrollView(r);LinearLayout contents=r.box(true);scroll.addView(contents);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        engineLabel=r.label("",14,GlassUI.accent(),true);r.pad(engineLabel,2,12);contents.addView(engineLabel,-1,-2);
        regenerate=r.actionButton("",this::confirmRegenerate,true);contents.addView(regenerate,-1,-2);

        emotionPanel=r.box(true);contents.addView(emotionPanel,-1,-2);
        emotion=r.chip("",()->new FolioSheet.Builder(r).setTitle("Qwen emotion").setSingleChoiceItems(Director.LABELS,mood,(d,i)->{stop();mood=i;settings.edit().putInt("mood."+lang,i).apply();analyze();updateEngine();}).show());emotionPanel.addView(emotion);
        intensity=r.label("",13,MUTED,true);emotionPanel.addView(intensity);
        amount=new SeekBar(r);amount.setMax(100);amount.setProgress(level);emotionPanel.addView(amount);
        amount.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){stop();}
            public void onStopTrackingTouch(SeekBar bar){settings.edit().putInt("level."+lang,level).apply();analyze();updateEngine();}
            public void onProgressChanged(SeekBar bar,int value,boolean user){if(user){level=value;intensity.setText("Emotion intensity · "+level+"%");}}
        });
        input=new EditText(r);input.setTextColor(INK);input.setTextSize(16);input.setGravity(Gravity.TOP);
        input.setMinLines(5);input.setMaxLines(10);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setBackground(r.round(MINT,14));r.pad(input,12,12);contents.addView(input,-1,-2);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int after){}
            public void onTextChanged(CharSequence s,int a,int b,int c){if(!choosingLanguage&&(active||preparing||regenerating))stop();}
            public void afterTextChanged(android.text.Editable s){if(!choosingLanguage&&s.length()<=12000){settings.edit().putString("text."+lang,s.toString()).apply();analyze();updateEngine();}}
        });
        LinearLayout examples=r.box(false);contents.addView(examples,-1,-2);r.flex(examples,r.chip(words("Reset example","Restaurar ejemplo"),()->{stop();input.setText(ModelVoices.sample(lang));input.setSelection(0);}));
        r.flex(examples,r.chip(words("Test scene","Escena de prueba"),this::sceneExample));
        TextView help=r.label("Each model keeps its generated demo audio. Replaying uses saved samples; regenerating replaces only this demo.",13,MUTED,false);r.pad(help,2,10);contents.addView(help);
        Switch ambience=Controls.toggle(r);ambience.setText(words("Contextual ambience","Sonido ambiental"));ambience.setTextColor(INK);ambience.setChecked(soundPrefs.getBoolean(Soundscape.AMBIENCE,false));contents.addView(ambience);
        ambience.setOnCheckedChangeListener((v,on)->{soundPrefs.edit().putBoolean(Soundscape.AMBIENCE,on).apply();soundUpdate();});
        ambienceStatus=r.label("",13,GlassUI.accent(),true);contents.addView(ambienceStatus);refreshAmbience();
        TextView volume=r.label("Background volume · "+soundPrefs.getInt(Soundscape.AMBIENCE_VOLUME,40)+"%",13,MUTED,false);contents.addView(volume);
        SeekBar vol=new SeekBar(r);vol.setMax(100);vol.setProgress(soundPrefs.getInt(Soundscape.AMBIENCE_VOLUME,40));contents.addView(vol);
        vol.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean user){if(user){soundPrefs.edit().putInt(Soundscape.AMBIENCE_VOLUME,v).apply();volume.setText("Background volume · "+v+"%");soundUpdate();}}});
        TextView heading=r.label("Detected speakers",18,INK,true);r.pad(heading,2,12);contents.addView(heading);roles=r.box(true);contents.addView(roles,-1,-2);
        LinearLayout feedback=r.box(false);feedback.setGravity(Gravity.CENTER_VERTICAL);root.addView(feedback,-1,-2);pulse=new ActivityPulse(r);feedback.addView(pulse,r.dp(34),r.dp(22));status=r.label("",14,MUTED,true);r.pad(status,4,8);r.flex(feedback,status);
        LinearLayout controls=r.box(false);root.addView(controls,-1,-2);
        pause=r.actionButton("",()->{
            paused=!paused;n.neural.pausePreview(paused);soundUpdate();updateEngine();
        },false);r.flex(controls,pause);
        action=r.actionButton("",()->{if(active||preparing||regenerating)stop();else play();},true);r.flex(controls,action);
        choose(lang);
    }
    void selectLanguage(){
        LinkedHashSet<String> all=new LinkedHashSet<>(Arrays.asList("en","es","fr","de","it","pt","hi","ru","zh","ja","ko"));
        String[] codes=all.toArray(new String[0]),names=Arrays.stream(codes).map(c->Locale.forLanguageTag(c).getDisplayLanguage(Ui.locale())).toArray(String[]::new);
        new FolioSheet.Builder(r).setTitle("Demo language").setItems(names,(d,i)->choose(codes[i])).show();
    }
    void choose(String code){
        stop();if(ModelVoices.supported(code).isEmpty())code="en";lang=code;
        model=n.bestModel(lang,true);
        if(!ModelVoices.supports(model,lang))model=ModelVoices.supported(lang).get(0);
        mood=Math.max(0,Math.min(Director.LABELS.length-1,settings.getInt("mood."+lang,0)));level=settings.getInt("level."+lang,72);
        choosingLanguage=true;amount.setProgress(level);input.setText(settings.getString("text."+lang,ModelVoices.sample(lang)));input.setSelection(0);choosingLanguage=false;analyze();updateEngine();
    }
    void selectModel(){
        if(preparing||regenerating)return;
        String[] labels=new String[3];for(int i=0;i<3;i++)labels[i]=ModelVoices.MODELS[i]+(ModelVoices.supports(i,lang)?"":" · not supported");
        new FolioSheet.Builder(r).setTitle("Demo voice model").setSingleChoiceItems(labels,model,(d,i)->{
            if(!ModelVoices.supports(i,lang)){status.setText(ModelVoices.MODELS[i]+" voices are not available for "+lang);return;}
            stop();model=i;analyze();updateEngine();
        }).show();
    }
    List<String> textLines(){String text=input.getText().toString();if(text.trim().isEmpty()||text.length()>12000)return Collections.emptyList();return Passages.split(text);}
    List<Cast.Part> plan(int engine){
        List<String> lines=textLines();if(lines.isEmpty())return Collections.emptyList();
        Map<String,Integer> overrides=new HashMap<>();String prefix="voice."+lang+"."+engine+".";
        for(Map.Entry<String,?> item:settings.getAll().entrySet())if(item.getKey().startsWith(prefix)&&item.getValue() instanceof Integer)overrides.put(item.getKey().substring(prefix.length()),(Integer)item.getValue());
        return ModelVoices.demo(lines,lang,engine,mood,level,overrides);
    }
    void updateEngine(){
        if(closed||engineLabel==null||input==null||action==null)return;
        languageChoice.setText(Locale.forLanguageTag(lang).getDisplayLanguage(Ui.locale())+" ▾");modelChoice.setText(ModelVoices.MODELS[model]+" ▾");
        emotionPanel.setVisibility(model==ModelVoices.QWEN?View.VISIBLE:View.GONE);emotion.setText("Emotion · "+Director.LABELS[mood]);intensity.setText("Emotion intensity · "+level+"%");
        List<Cast.Part> current=plan(model);
        boolean saved=n.neural.demoSaved(store().active(),current);
        engineLabel.setText(ModelVoices.MODELS[model]+" · "+(saved?"Saved demo audio":ready(current)?"Generate once, then replay":"Model preparation required"));
        regenerate.setText("Regenerate all "+ModelVoices.supported(lang).size()+" models");regenerate.setEnabled(!preparing&&!regenerating&&!active&&!current.isEmpty());
        pause.setVisibility(active?View.VISIBLE:View.GONE);
        pause.setText(paused?Reader.tr("Resume","Reanudar","Reia","Reprendre"):Reader.tr("Pause","Pausa","Pauză","Pause"));
        action.setText(active?Reader.tr("Stop","Detener","Oprește","Arrêter"):preparing||regenerating?Ui.t("Cancel"):Reader.tr("Play","Reproducir","Redă","Lire"));
        pulse.active(preparing||regenerating||active&&n.neural.waiting);
    }
    boolean ready(List<Cast.Part> plan){for(Cast.Part part:plan)if(part.direction!=null?!Studio.installed(r):!VoicePacks.installed(r.getNoBackupFilesDir(),part.voice))return false;return true;}
    void analyze(){
        if(closed||roles==null)return;roles.removeAllViews();List<Cast.Part> parsed=plan(model);
        Map<String,Cast.Part> found=new LinkedHashMap<>();Map<String,Integer> counts=new HashMap<>();for(Cast.Part part:parsed){found.putIfAbsent(part.character,part);counts.put(part.character,counts.getOrDefault(part.character,0)+1);}
        for(Cast.Part p:found.values()){
            LinearLayout card=CharacterVoices.card(r,p.character,ModelVoices.label(ModelVoices.partRef(p))+(p.pitch==1f?"":String.format(Locale.ROOT," · %+.1f%%",100*(p.pitch-1f))),counts.get(p.character),p.text);
            LinearLayout buttons=r.box(false);card.addView(buttons);r.flex(buttons,r.actionButton("Play sample",()->{if(n.rendering()){status.setText("Pause book generation first.");return;}stop();playRequested(Collections.singletonList(p));},false));
            buttons.addView(new Space(r),r.dp(8),1);r.flex(buttons,r.actionButton("Change voice",()->selectRole(p),false));roles.addView(card,-1,-2);roles.addView(new Space(r),1,r.dp(8));
        }
        if(found.isEmpty())roles.addView(r.label("Enter up to 12,000 characters.",14,MUTED,false));
    }
    void selectRole(Cast.Part part){
        stop();List<Integer> ids=ModelVoices.similar(ModelVoices.partRef(part),model,lang);
        String[] labels=new String[ids.size()+1];labels[0]="Automatic";
        for(int i=0;i<ids.size();i++)labels[i+1]=ModelVoices.label(ids.get(i))+(ids.get(i)==ModelVoices.partRef(part)?" ✓":"");
        new FolioSheet.Builder(r).setTitle(part.character+" · "+ModelVoices.MODELS[model]).setItems(labels,(d,i)->{
            String key="voice."+lang+"."+model+"."+part.character;if(i==0)settings.edit().remove(key).apply();else settings.edit().putInt(key,ids.get(i-1)).apply();
            analyze();updateEngine();
        }).setNegativeButton("Cancel",null).show();
    }
    void sceneExample(){
        String[] names={"Rain","Cafe","Birds","Fireplace","Ocean","Crowd"};
        String[] en={"Rain fell gently against the roof.\nMara: “Shall we stay here?”\nLeo: “Yes, listen to the rain.”","They entered a cafe.\nMara: “Would you like a coffee?”","Birds chirped in the garden.","The fire crackled in the fireplace.","Ocean waves broke on the beach.","There was a crowd of people talking nearby."};
        String[] es={"La lluvia golpeaba suavemente el techo.\nMara: «¿Nos quedamos aquí?»","Entraron en la cafetería.\nMara: «¿Quieres un café?»","Los pájaros cantaban en el jardín.","El fuego crepitaba en la chimenea.","Las olas del mar rompían en la playa.","La multitud murmuraba."};
        if(!"en".equals(lang)&&!"es".equals(lang)){input.setText(ModelVoices.sample(lang));return;}
        new FolioSheet.Builder(r).setTitle("Choose a test scene").setItems(names,(d,i)->input.setText(("es".equals(lang)?es:en)[i])).show();
    }
    void play(){if(n.rendering()){status.setText("Pause book generation first.");return;}playRequested(plan(model));}
    void playRequested(List<Cast.Part> requested){
        if(requested.isEmpty()){status.setText("Enter some dialogue first.");return;}
        if(n.neural.demoSaved(store().active(),requested)||ready(requested)){startPlayback(requested);return;}
        long bytes=model==ModelVoices.QWEN?(Studio.bundled(r)?0:Studio.SIZE):VoicePacks.size(requested.get(0).voice);
        new FolioSheet.Builder(r).setTitle("Prepare "+ModelVoices.MODELS[model]+"?")
            .setMessage(bytes==0?"Included · prepare offline":((bytes+999999)/1000000)+" MB")
            .setPositiveButton("Prepare & play",(d,i)->prepare(Collections.singletonList(requested),()->startPlayback(requested))).setNegativeButton("Cancel",null).show();
    }
    void startPlayback(List<Cast.Part> requested){
        if(closed)return;parts=requested;
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){status.setText("Audio is in use.");return;}
        focusHeld=true;active=true;cursor=0;List<String> lines=new ArrayList<>();for(Cast.Part p:parts)lines.add(p.text);sceneTimeline=AmbienceTimeline.compile(lines);
        input.clearFocus();android.view.inputmethod.InputMethodManager ime=r.getSystemService(android.view.inputmethod.InputMethodManager.class);if(ime!=null)ime.hideSoftInputFromWindow(input.getWindowToken(),0);
        updateEngine();int request=++serial;status.setText("Preparing demo audio…");pulse.active(true);
        n.neural.playDemo(store().active(),parts,(index,hit)->{
            if(closed||!active||request!=serial)return;cursor=index;boolean buffering=n.neural.waiting;soundUpdate();pulse.active(buffering);
            status.setText((hit&&!buffering?"Saved audio · ":buffering?"Preparing · ":"Playing · ")+parts.get(index).character+" · "+(index+1)+"/"+parts.size());
        },()->{if(request==serial&&active){stop();status.setText("Demo saved. Replay without regeneration.");}},()->{if(request==serial&&active){stop();status.setText("Demo playback failed · retry or regenerate.");}});
    }
    void confirmRegenerate(){
        if(active||preparing||regenerating||n.rendering()){status.setText("Stop current generation first.");return;}
        Map<Integer,List<Cast.Part>> plans=new LinkedHashMap<>();List<String> names=new ArrayList<>();
        for(int engine:ModelVoices.supported(lang)){List<Cast.Part> p=plan(engine);if(!p.isEmpty()){plans.put(engine,p);names.add(ModelVoices.MODELS[engine]);}}
        if(plans.isEmpty()){status.setText("Enter some dialogue first.");return;}
        new FolioSheet.Builder(r).setTitle("Regenerate "+names.size()+" model demos?")
            .setMessage(String.join(", ",names)+". Prepare any missing models, generate each version and replace this language's saved demo only after all versions finish. Your saved books and other voice samples stay unchanged.")
            .setPositiveButton("Generate all",(d,i)->prepare(plans.values(),()->regenerate(plans))).setNegativeButton("Cancel",null).show();
    }
    void prepare(Collection<List<Cast.Part>> plans,Runnable done){
        if(closed||preparing||regenerating)return;
        Set<Integer> missing=new LinkedHashSet<>();boolean qwen=false;
        for(List<Cast.Part> plan:plans)for(Cast.Part p:plan){if(p.direction!=null){qwen|=!Studio.installed(r);}else if(!VoicePacks.installed(r.getNoBackupFilesDir(),p.voice))missing.add(p.voice);}
        if(!qwen&&missing.isEmpty()){done.run();return;}
        final boolean needQwen=qwen;final int request=++serial;preparing=true;updateEngine();status.setText("Preparing missing models…");
        new Thread(()->{
            try{
                for(int id:missing){if(request!=serial)throw new CancellationException();VoicePacks.download(r.getNoBackupFilesDir(),id,pct->{if(request!=serial)throw new CancellationException();main.post(()->{if(request==serial)status.setText(Neural.name(id)+" · "+pct+"%");});});}
                if(needQwen){if(request!=serial)throw new CancellationException();Studio.install(r.getApplicationContext(),pct->{if(request!=serial)throw new CancellationException();main.post(()->{if(request==serial)status.setText("Qwen model · "+pct+"%");});});}
                main.post(()->{if(request==serial&&!closed){preparing=false;updateEngine();done.run();}});
            }catch(Exception|LinkageError e){main.post(()->{if(request==serial&&!closed){preparing=false;updateEngine();status.setText("Model preparation failed · "+VoiceStorage.display(e.getMessage()));}});}
        },"Folio demo model preparation").start();
    }
    void regenerate(Map<Integer,List<Cast.Part>> plans){
        if(closed)return;regenerating=true;int request=++serial;updateEngine();status.setText("Generating all selected demo models…");
        n.neural.regenerateDemo(store(),plans,(done,total)->{if(request==serial)status.setText("Saving demo audio · "+done+"/"+total+" segments");},
            ()->{if(request==serial&&!closed){regenerating=false;updateEngine();status.setText("All "+plans.size()+" model demos saved. Choose a model and play.");}},
            error->{if(request==serial&&!closed){regenerating=false;updateEngine();status.setText("Regeneration failed; previous demo kept. "+error);}});
    }
    void soundUpdate(){if(soundscape!=null){soundscape.update(sceneTimeline.at(cursor),active&&!paused&&!n.neural.waiting);refreshAmbience();}}
    void refreshAmbience(){if(ambienceStatus!=null&&soundscape!=null)ambienceStatus.setText("Background · "+soundscape.status());}
    void stop(){paused=false;serial++;if(soundscape!=null)soundscape.stop();if(active||regenerating)n.neural.stop();active=false;preparing=false;regenerating=false;if(focusHeld){focusHeld=false;n.audio.abandonAudioFocusRequest(n.focus);}if(status!=null){updateEngine();status.setText("Ready");}}
    @Override public void dismiss(){if(closed)return;stop();closed=true;if(soundscape!=null)soundscape.close();n.previewFinished=null;n.choosing=false;super.dismiss();n.refresh();}
}
