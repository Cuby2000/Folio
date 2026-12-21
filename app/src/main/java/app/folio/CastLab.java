package app.folio;

import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

/** Self-contained in-app preview. No reading position, notes or audio edition is changed. */
final class CastLab extends FolioScreen {
    private final Reader r;
    private final Narrator n;
    private final Handler main=new Handler(Looper.getMainLooper());
    private String lang;
    private EditText input;
    private TextView status, action, english, spanish, engineLabel;
    private LinearLayout roles;
    private ActivityPulse pulse;
    private boolean active, focusHeld, closed, waitingForModels;
    private int serial, cursor;
    private List<Cast.Part> parts=Collections.emptyList();
    private List<String> sceneLines=Collections.emptyList();
    private AmbienceTimeline sceneTimeline=AmbienceTimeline.empty(0);
    private Soundscape soundscape;
    private TextView ambienceStatus;
    private android.content.SharedPreferences soundPrefs;
    private boolean previous;
    private Switch lola,studio;
    private LinearLayout studioPanel;
    private TextView emotion,intensity,download;
    private int mood=0,level=72;
    private boolean installing;
    private boolean multilingualOnly(){return !"es".equals(lang)&&!"en".equals(lang);}
    private boolean directed(){return Director.supports(lang)&&(multilingualOnly()||!previous&&studio.isChecked());}
    private void installStudio(){
        if(installing)return;
        if(Studio.installed(r)){studio.setChecked(!studio.isChecked());return;}
        if(Studio.bundled(r)){prepareStudio();return;}
        new FolioSheet.Builder(r).setTitle("Ultra Natural Voices · 1.57 GB")
            .setMessage(words("Offline voice model. Allow 1.8 GB of free storage. Use Wi-Fi for this optional download.",
                "Modelo sin conexión. Necesita 1,8 GB libres. Usa wifi para la descarga opcional."))
            .setNegativeButton(words("Cancel","Cancelar"),null).setPositiveButton(words("Download","Descargar"),(dialog,i)->prepareStudio()).show();
    }
    private void prepareStudio(){
        if(installing)return;
        stop();installing=true;
        final boolean local=Studio.bundled(r);
        final String label=local?words("Preparing included Ultra Natural Voices","Preparando Ultra Natural Voices incluidas"):words("Downloading Ultra Natural Voices","Descargando Ultra Natural Voices");
        download.setText(label+" · 0%");status.setText(label+" · 0%");updateEngine();
        new Thread(()->{
            try{
                Studio.install(r.getApplicationContext(),pct->main.post(()->{
                    if(!closed){download.setText(label+" · "+pct+"%");status.setText(label+" · "+pct+"%");}
                }));
                main.post(()->{if(!closed){installing=false;studio.setChecked(true);updateEngine();status.setText(words("Ultra Natural Voices ready offline","Ultra Natural Voices listas sin conexión"));}});
            }catch(Exception e){main.post(()->{if(!closed){installing=false;updateEngine();status.setText("Ultra Natural Voices · "+VoiceStorage.display(e.getMessage())+" · "+words("Tap to retry","Pulsa para reintentar"));}});}
        },"Qwen model preparation").start();
    }
    private boolean pocket(){return "es".equals(lang)&&!directed()&&lola.isChecked();}
    private void soundUpdate(){if(soundscape!=null){soundscape.update(sceneTimeline.at(cursor),active&&!n.neural.waiting);refreshAmbience();}}
    private void refreshAmbience(){if(ambienceStatus!=null&&soundscape!=null)ambienceStatus.setText(words("Background · ","Fondo · ")+soundscape.status());}
    private void soundToggle(LinearLayout parent,String label,String key){
        Switch toggle=Controls.toggle(r);toggle.setText(label);toggle.setTextColor(INK);toggle.setTextSize(15);
        toggle.setChecked(soundPrefs.getBoolean(key,false));parent.addView(toggle,-1,-2);
        toggle.setOnCheckedChangeListener((v,on)->{soundPrefs.edit().putBoolean(key,on).apply();soundUpdate();});
    }
    private final Runnable downloadCheck=new Runnable(){
        public void run(){
            if(closed||!waitingForModels)return;
            if(models()){
                waitingForModels=false;updateEngine();play();
            }else if(n.castDownloading){
                status.setText(n.castStatus);
                main.postDelayed(this,500);
            }else{
                waitingForModels=false;updateEngine();
                status.setText(words("Download incomplete. Tap to retry.","Descarga incompleta. Pulsa para reintentar."));
            }
        }
    };
    private boolean esUi(){return Ui.locale().getLanguage().equals("es");}
    private String words(String en,String es){return esUi()?es:en;}
    CastLab(Reader r,Narrator n,String lang){super(r);this.r=r;this.n=n;this.lang=lang;}
    protected void onCreate(Bundle b){
        super.onCreate(b);
        n.pause();n.choosing=true;n.previewFinished=this::stop;
        soundPrefs=r.getSharedPreferences("soundscape.demo",android.content.Context.MODE_PRIVATE);
        soundscape=new Soundscape(r,main,soundPrefs);soundscape.listener(this::refreshAmbience);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);
        setContentView(root);
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        TextView title=r.label(words("Character voice test","Prueba de voces"),25,INK,true);
        title.setTypeface(r.display);r.flex(top,title);
        top.addView(r.chip(words("Close","Cerrar"),this::dismiss));
        LinearLayout langs=r.box(false);root.addView(langs,-1,-2);
        english=r.chip("English",()->choose("en"));spanish=r.chip("Español",()->choose("es"));
        r.flex(langs,english);r.flex(langs,spanish);
        r.flex(langs,r.chip("More languages",()->{String[] names=Arrays.stream(Director.LANGUAGES).map(Director::languageName).toArray(String[]::new);new FolioSheet.Builder(r).setTitle("Demo language").setItems(names,(dialog,i)->choose(Director.LANGUAGES[i])).show();}));
        ScrollView scroll=new ScrollView(r);LinearLayout contents=r.box(true);scroll.addView(contents);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        engineLabel=r.label("",13,MUTED,true);r.pad(engineLabel,3,12);contents.addView(engineLabel);
        Switch compare=Controls.toggle(r);
        compare.setText(words("Compare with previous delivery","Comparar con la lectura anterior"));
        compare.setTextColor(INK);contents.addView(compare,-1,-2);
        lola=Controls.toggle(r);
        lola.setText(words("Mara · Lola (Pocket Spanish)","Mara · Lola (Pocket en español)"));
        lola.setTextColor(INK);contents.addView(lola,-1,-2);
        compare.setOnCheckedChangeListener((v,on)->{
            stop();previous=on;lola.setVisibility(!previous&&"es".equals(lang)?View.VISIBLE:View.GONE);
            analyze();updateEngine();
        });
        lola.setOnCheckedChangeListener((v,on)->{stop();analyze();updateEngine();});
        studioPanel=r.box(true);contents.addView(studioPanel,-1,-2);
        download=r.chip("",this::installStudio);studioPanel.addView(download);
        studio=Controls.toggle(r);studio.setText("Ultra Natural Voices");studio.setTextColor(INK);
        studio.setChecked(Studio.installed(r));studioPanel.addView(studio);
        studio.setOnCheckedChangeListener((v,on)->{stop();analyze();updateEngine();});
        emotion=r.chip("",()->new FolioSheet.Builder(r).setTitle(words("Emotion · Ultra Natural Voices","Emoción · Ultra Natural Voices"))
            .setSingleChoiceItems(Director.LABELS,mood,(dialog,i)->{dialog.dismiss();stop();mood=i;updateEngine();}).show());
        studioPanel.addView(emotion);
        intensity=r.label("",14,INK,true);studioPanel.addView(intensity);
        SeekBar amount=new SeekBar(r);amount.setMax(100);amount.setProgress(level);studioPanel.addView(amount);
        amount.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar v,int value,boolean user){level=value;updateEngine();}
            public void onStartTrackingTouch(SeekBar v){stop();}
            public void onStopTrackingTouch(SeekBar v){}
        });
        studioPanel.addView(r.chip("Language sample",()->input.setText(Director.sample(lang))));
        studioPanel.addView(r.chip("Usar en el libro actual",()->{
            if(n.id==null||n.making||n.archive!=null||previous){status.setText("Abre un libro editable y desactiva la comparación.");return;}
            stop();n.useStudio(directed());status.setText(directed()?words("Book · automatic Ultra Natural Voices","Libro · Ultra Natural Voices automáticas"):words("Book · compact cast","Libro · reparto compacto"));
        }));
        TextView help=r.label(words("Live generation. Emotion controls require Ultra Natural Voices. Books use automatic direction.",
            "Síntesis en directo. Las emociones requieren Ultra Natural Voices. Los libros usan dirección automática."),15,MUTED,false);
        contents.addView(help);
        input=new EditText(r);input.setTextColor(INK);input.setTextSize(16);
        input.setGravity(android.view.Gravity.TOP);input.setMinLines(7);input.setMaxLines(12);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setBackground(r.round(android.graphics.Color.WHITE,14));r.pad(input,14,12);
        contents.addView(input,-1,-2);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int d){}
            public void onTextChanged(CharSequence s,int a,int b,int c){if(active)stop();}
            public void afterTextChanged(android.text.Editable s){if(roles!=null)analyze();}
        });
        contents.addView(r.chip(words("Reset example","Restaurar ejemplo"),()->choose(lang)));
        contents.addView(r.chip(words("Try a soundscape scene","Probar una escena sonora"),()->{
            stop();
            boolean spanish="es".equals(lang);
            String[] names=spanish?new String[]{"Lluvia","Café","Pájaros","Chimenea","Playa","Conversaciones"}:new String[]{"Rain","Café","Birds","Fireplace","Ocean","Crowd"};
            String[] examples=spanish?new String[]{
                "La lluvia golpeaba suavemente el techo.\nMara: «¿Nos quedamos aquí?»\nLeo: «Sí, escucha la lluvia.»",
                "Entraron en la cafetería.\nMara: «¿Quieres un café?»\nLeo: «Por supuesto.»",
                "Los pájaros cantaban en el jardín.\nMara: «Qué mañana tan bonita.»\nLeo: «Vamos a caminar.»",
                "El fuego crepitaba en la chimenea.\nMara: «Quédate conmigo.»\nLeo: «Aquí hace calor.»",
                "Las olas del mar rompían en la playa.\nMara: «Escucha el agua.»\nLeo: «Es muy tranquilo.»",
                "La multitud murmuraba.\nMara: «¿Puedes oírme?»\nLeo: «Sí, estoy aquí.»"
            }:new String[]{
                "Rain fell gently against the roof.\nMara: “Shall we stay here?”\nLeo: “Yes, listen to the rain.”",
                "They entered a cafe.\nMara: “Would you like a coffee?”\nLeo: “Of course.”",
                "Birds chirped in the garden.\nMara: “What a lovely morning.”\nLeo: “Let's walk.”",
                "The fire crackled in the fireplace.\nMara: “Stay with me.”\nLeo: “It's warm here.”",
                "Ocean waves broke on the beach.\nMara: “Listen to the water.”\nLeo: “It's peaceful.”",
                "There was a crowd of people talking nearby.\nMara: “Can you hear me?”\nLeo: “Yes, I'm here.”"
            };
            new FolioSheet.Builder(r).setTitle(words("Choose a test scene","Elige una escena")).setItems(names,(d,i)->{input.setText(examples[i]);input.setSelection(0);}).setNegativeButton(words("Cancel","Cancelar"),null).show();
            input.setSelection(0);
        }));
        TextView soundHelp=r.label(words("Optional offline ambience. Selects only matching scenes; otherwise silence. Demo settings are separate from books.","Ambiente sin conexión. Solo usa sonidos apropiados. Ajustes separados de los libros."),13,MUTED,false);
        r.pad(soundHelp,3,8);contents.addView(soundHelp);
        soundToggle(contents,words("Contextual ambience (off by default)","Sonidos del entorno (desactivado por defecto)"),Soundscape.AMBIENCE);
        ambienceStatus=r.label("",13,GlassUI.accent(),true);contents.addView(ambienceStatus,-1,-2);refreshAmbience();
        contents.addView(r.label(Soundscape.library(r,"es".equals(lang)),12,MUTED,false));
        TextView ambienceLevel=r.label(words("Background volume · ","Volumen del fondo · ")+soundPrefs.getInt(Soundscape.AMBIENCE_VOLUME,40)+"%",13,MUTED,false);contents.addView(ambienceLevel);
        SeekBar ambienceSlider=new SeekBar(r);ambienceSlider.setMax(100);ambienceSlider.setProgress(soundPrefs.getInt(Soundscape.AMBIENCE_VOLUME,40));contents.addView(ambienceSlider,-1,-2);
        ambienceSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int value,boolean user){ambienceLevel.setText(words("Background volume · ","Volumen del fondo · ")+value+"%");if(user){soundPrefs.edit().putInt(Soundscape.AMBIENCE_VOLUME,value).apply();soundUpdate();}}});
        TextView detected=r.label(words("Detected speakers","Personajes detectados"),15,INK,true);r.pad(detected,2,12);contents.addView(detected);
        roles=r.box(true);contents.addView(roles,-1,-2);
        LinearLayout feedback=r.box(false);feedback.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(feedback,-1,-2);
        pulse=new ActivityPulse(r);feedback.addView(pulse,r.dp(34),r.dp(22));status=r.label("",14,MUTED,true);r.pad(status,4,12);r.flex(feedback,status);
        action=r.chip(words("Play test","Escuchar prueba"),()->{if(active)stop();else if(waitingForModels)stop();else play();});
        action.setTextColor(android.graphics.Color.WHITE);action.setBackground(r.round(ORANGE,14));
        r.pad(action,12,15);root.addView(action,-1,-2);
        choose(lang);
    }
    void choose(String language){
        if(closed||input==null)return;
        stop();lang=language;
        lola.setVisibility(!previous&&"es".equals(lang)?View.VISIBLE:View.GONE);
        input.setText(Director.sample(lang));
        input.setSelection(0);
        for(TextView t:new TextView[]{english,spanish}){
            boolean on=t==("es".equals(lang)?spanish:english);
            t.setSelected(on);t.setBackground(r.round(on?INK:MINT,12));t.setTextColor(on?android.graphics.Color.WHITE:INK);
        }
        analyze();updateEngine();
    }
    private boolean models(){
        if(directed())return Studio.installed(r);
        for(int id:Cast.packs(lang,pocket()))if(!VoicePacks.installed(r.getNoBackupFilesDir(),id))return false;
        return true;
    }
    private void updateEngine(){
        if(closed||engineLabel==null)return;
        if(pulse!=null)pulse.active(installing||waitingForModels||active&&n.neural.waiting);
        boolean installed=models();
        studioPanel.setVisibility(Director.supports(lang)?View.VISIBLE:View.GONE);
        boolean ready=Studio.installed(r);
        studio.setVisibility(ready?View.VISIBLE:View.GONE);
        studio.setEnabled(!previous&&!multilingualOnly());
        if(!installing)download.setText(ready?(studio.isChecked()?words("Switch to compact voices","Cambiar a voces compactas"):words("Switch to Ultra Natural Voices","Cambiar a Ultra Natural Voices")):Studio.bundled(r)?words("Prepare included voices · offline","Preparar voces incluidas · sin conexión"):words("Download Ultra Natural Voices · 1.57 GB","Descargar Ultra Natural Voices · 1,57 GB"));
        download.setEnabled((!previous||multilingualOnly())&&!installing&&(!multilingualOnly()||!ready));
        emotion.setText(words("Emotion · ","Emoción · ")+Director.LABELS[mood]);
        emotion.setEnabled(directed());
        intensity.setText(words("Emotion intensity · ","Intensidad de emoción · ")+level+"%");
        lola.setVisibility(!previous&&!directed()&&"es".equals(lang)?View.VISIBLE:View.GONE);
        engineLabel.setText((previous?words("Previous · ","Anterior · "):words("Contextual · ","Contextual · "))+(installed?words("Natural neural voices · ready","Voces neuronales naturales · listas"):
            words("Natural voice download required · no robotic voices","Descarga de voces naturales necesaria · sin voces robóticas")));
        if(directed())engineLabel.setText("Ultra Natural · "+Director.languageName(lang)+" · "+(ready?"Ready":"Prepare model first"));
        if(!active&&action!=null)action.setText(waitingForModels?words("Cancel auto-play","Cancelar reproducción automática"):
            installed?words("Play test","Escuchar prueba"):words("Download natural voices & play","Descargar voces naturales y escuchar"));
    }
    private List<Cast.Part> parse(){
        String text=input.getText().toString();
        if(text.length()>12000)return Collections.emptyList();
        List<Cast.Part> all=new ArrayList<>();
        // Keep each short turn intact in the built-in scripts. Edited books
        // and free-form demo text retain their normal sentence boundaries.
        List<String> lines=text.equals(Cast.ES_TEXT)||text.equals(Cast.EN_TEXT)?
            Arrays.asList(text.split("\\n\\n")):Passages.split(text);
        List<List<Cast.Part>> plan=directed()?Director.multilingualCast(lines,lang,false):Cast.plan(lines,lang,pocket());
        if(directed())Director.plan(plan,mood,level);
        for(List<Cast.Part> line:plan)all.addAll(line);
        return all;
    }
    private void analyze(){
        if(closed||roles==null)return;
        roles.removeAllViews();
        Map<String,Cast.Part> found=new LinkedHashMap<>();
        List<Cast.Part> parsed=parse();
        for(Cast.Part p:parsed)if(!found.containsKey(p.character))found.put(p.character,p);
        for(Cast.Part p:found.values()){
            String who=p.character.equals("Narrator")?words("Narrator","Narrador"):p.character;
            String style=directed()?Director.speaker(p.voice):Neural.name(p.voice);
            int count=0;for(Cast.Part item:parsed)if(item.character.equals(p.character))count++;
            LinearLayout card=CharacterVoices.card(r,who,style,count,p.text);
            card.addView(r.actionButton(words("Play sample","Escuchar muestra"),()->previewPart(p),false),-1,-2);
            roles.addView(card,-1,-2);roles.addView(new Space(r),1,r.dp(8));
        }
        if(found.isEmpty())roles.addView(r.label(words("Enter up to 12,000 characters.","Escribe hasta 12.000 caracteres."),14,MUTED,false));
    }
    private void previewPart(Cast.Part p){
        if(n.rendering()){status.setText("Stop audiobook generation first to preview a voice.");return;}
        stop();if(!directed()&&!models()){play();return;}
        parts=Collections.singletonList(p);playParts();
    }
    private void play(){
        if(closed||active||installing)return;
        parts=parse();playParts();
    }
    private void playParts(){
        if(parts.isEmpty()){status.setText(words("Enter some dialogue first (max 12,000 characters).","Escribe un diálogo primero (máx. 12.000 caracteres)."));return;}
        if(directed()&&!Studio.installed(r)){installStudio();return;}
        if(!directed()&&!models()){
            long bytes=0;
            for(int id:Cast.packs(lang,pocket()))if(!VoicePacks.installed(r.getNoBackupFilesDir(),id))bytes+=VoicePacks.size(id);
            final String requested=lang;
            new FolioSheet.Builder(r).setTitle(words("Download natural voices","Descargar voces naturales"))
                .setMessage(((bytes+999999)/1000000)+" MB · "+words("Downloads once and works offline. Playback starts when ready.","Se descarga una vez y funciona sin conexión. La reproducción comienza al terminar."))
                .setNegativeButton(words("Cancel","Cancelar"),null)
                .setPositiveButton(words("Download & play","Descargar y escuchar"),(d,i)->{
                    if(closed||!requested.equals(lang))return;
                    waitingForModels=true;updateEngine();
                    n.downloadCast(requested);
                    main.post(downloadCheck);
                }).show();
            return;
        }
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){status.setText(words("Audio is in use.","Audio en uso."));return;}
        focusHeld=true;active=true;cursor=0;
        sceneLines=new ArrayList<>();for(Cast.Part p:parts)sceneLines.add(p.text);sceneTimeline=AmbienceTimeline.compile(sceneLines);
        action.setText(words("Stop test","Detener prueba"));
        input.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard=r.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        updateEngine();
        int request=++serial;
        status.setText(words("Preparing voice sample…","Preparando muestra de voz…"));pulse.active(true);action.setText(words("Loading · Stop","Cargando · Detener"));
        n.neural.demo(parts,previous&&!directed(),(index,hit)->{
            if(closed||!active||request!=serial)return;
            boolean buffering=n.neural.waiting;pulse.active(buffering);action.setText(buffering?words("Loading · Stop","Cargando · Detener"):words("Stop test","Detener prueba"));cursor=index;soundUpdate();
            Cast.Part p=parts.get(index);
            status.setText((hit&&!buffering?words("Saved sample · ","Muestra guardada · "):"")+p.character+" · "+(index+1)+"/"+parts.size()+"\n"+p.text);
        },()->{
            if(request!=serial||!active)return;
            stop();status.setText(words("Test complete. Play again or change the text.","Prueba completa. Repite o cambia el texto."));
        },()->{if(request==serial&&active)fail(words("Neural playback failed. Check the voice download.","Error de voz neuronal. Comprueba la descarga."));});
    }
    private void fail(String msg){stop();status.setText(msg);}
    private void stop(){
        serial++;waitingForModels=false;main.removeCallbacks(downloadCheck);
        if(soundscape!=null){soundscape.stop();refreshAmbience();}
        if(active)n.neural.stop();
        active=false;
        if(focusHeld){focusHeld=false;n.audio.abandonAudioFocusRequest(n.focus);}
        updateEngine();
        if(status!=null)status.setText(words("Ready to test","Listo para probar"));
    }
    public void dismiss(){
        if(closed)return;
        stop();closed=true;
        if(soundscape!=null)soundscape.close();
        n.previewFinished=null;n.choosing=false;
        super.dismiss();n.refresh();
    }
}
