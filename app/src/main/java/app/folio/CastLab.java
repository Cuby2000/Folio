package app.folio;

import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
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
    private TextToSpeech phone;
    private boolean ready, active, focusHeld, closed, neuralMode;
    private int serial, cursor;
    private String pendingToken;
    private List<Cast.Part> parts=Collections.emptyList();
    private List<Voice> voices=Collections.emptyList();
    private Map<String,Voice> assignments=new HashMap<>();
    private boolean esUi(){return Ui.locale().getLanguage().equals("es");}
    private String words(String en,String es){return esUi()?es:en;}
    CastLab(Reader r,Narrator n,String lang){super(r);this.r=r;this.n=n;this.lang=lang;}
    protected void onCreate(Bundle b){
        super.onCreate(b);
        n.pause();n.choosing=true;n.previewFinished=this::stop;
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
        ScrollView scroll=new ScrollView(r);LinearLayout contents=r.box(true);scroll.addView(contents);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        engineLabel=r.label("",13,MUTED,true);r.pad(engineLabel,3,12);contents.addView(engineLabel);
        TextView help=r.label(words("Listen to the example or edit the text. Folio finds speakers and reads each part aloud.","Escucha el ejemplo o edita el texto. Folio identifica los personajes y lee cada parte."),15,MUTED,false);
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
        TextView detected=r.label(words("Detected speakers","Personajes detectados"),15,INK,true);r.pad(detected,2,12);contents.addView(detected);
        roles=r.box(true);contents.addView(roles,-1,-2);
        status=r.label("",14,MUTED,true);r.pad(status,4,12);root.addView(status);
        action=r.chip(words("Play test","Escuchar prueba"),()->{if(active)stop();else play();});
        action.setTextColor(android.graphics.Color.WHITE);action.setBackground(r.round(ORANGE,14));
        r.pad(action,12,15);root.addView(action,-1,-2);
        choose(lang);
        phone=new TextToSpeech(r.getApplicationContext(),result->main.post(()->{
            if(closed||phone==null)return;
            ready=result==TextToSpeech.SUCCESS;
            if(ready){
                phone.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
                phone.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    public void onStart(String token){}
                    public void onDone(String token){main.post(()->{if(active&&token.equals(pendingToken)){cursor++;next(serial);}});}
                    public void onError(String token){main.post(()->{if(active&&token.equals(pendingToken))fail(words("Voice playback failed.","Error de reproducción."));});}
                    public void onStop(String token,boolean interrupted){}
                });
                Set<Voice> set=phone.getVoices();
                List<Voice> available=new ArrayList<>();
                if(set!=null)for(Voice v:set)if(!v.isNetworkConnectionRequired()&&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))available.add(v);
                available.sort(Comparator.comparingInt(Voice::getQuality).reversed().thenComparing(Voice::getName));
                voices=available;
            }
            updateEngine();
        }));
    }
    void choose(String language){
        if(closed||input==null)return;
        stop();lang=language;
        input.setText("es".equals(lang)?Cast.ES_TEXT:Cast.EN_TEXT);
        input.setSelection(0);
        for(TextView t:new TextView[]{english,spanish}){
            boolean on=t==("es".equals(lang)?spanish:english);
            t.setSelected(on);t.setBackground(r.round(on?INK:MINT,12));t.setTextColor(on?android.graphics.Color.WHITE:INK);
        }
        analyze();updateEngine();
    }
    private boolean models(){
        for(int id:Cast.packs(lang))if(!VoicePacks.installed(r.getNoBackupFilesDir(),id))return false;
        return true;
    }
    private List<Voice> matching(){
        List<Voice> match=new ArrayList<>();
        for(Voice v:voices)if(lang.equals(v.getLocale().getLanguage()))match.add(v);
        return match;
    }
    private void updateEngine(){
        if(closed||engineLabel==null)return;
        if(models())engineLabel.setText(words("Folio neural voices · ready","Voces neuronales de Folio · listas"));
        else if(!ready)engineLabel.setText(words("Checking phone voices…","Buscando voces del teléfono…"));
        else if(matching().isEmpty())engineLabel.setText(words("No offline phone voice for this language","No hay voz sin conexión para este idioma"));
        else engineLabel.setText(words("Instant preview · Android voices (pitch and speed adjusted)","Prueba rápida · voces de Android (tono y velocidad ajustados)"));
    }
    private List<Cast.Part> parse(){
        String text=input.getText().toString();
        if(text.length()>12000)return Collections.emptyList();
        List<Cast.Part> all=new ArrayList<>();
        for(List<Cast.Part> line:Cast.plan(Passages.split(text),lang))all.addAll(line);
        return all;
    }
    private void analyze(){
        if(closed||roles==null)return;
        roles.removeAllViews();
        Map<String,Cast.Part> found=new LinkedHashMap<>();
        for(Cast.Part p:parse())if(!found.containsKey(p.character))found.put(p.character,p);
        for(Cast.Part p:found.values()){
            String who=p.character.equals("Narrator")?words("Narrator","Narrador"):p.character;
            String style=p.pitch>1.04f?words("Younger style","Estilo joven"):p.pitch<.96f?words("Older style","Estilo mayor"):words("Natural style","Estilo natural");
            TextView row=r.label(who+" · "+style,14,INK,true);r.pad(row,5,6);roles.addView(row);
        }
        if(found.isEmpty())roles.addView(r.label(words("Enter up to 12,000 characters.","Escribe hasta 12.000 caracteres."),14,MUTED,false));
    }
    private void play(){
        if(closed||active)return;
        parts=parse();
        if(parts.isEmpty()){status.setText(words("Enter some dialogue first (max 12,000 characters).","Escribe un diálogo primero (máx. 12.000 caracteres)."));return;}
        neuralMode=models();List<Voice> available=matching();
        if(!neuralMode&&available.isEmpty()){
            status.setText(words("Install an offline phone voice or download the Folio cast.","Instala una voz sin conexión o descarga las voces de Folio."));
            new FolioSheet.Builder(r).setTitle(words("Voice needed","Se necesita una voz"))
                .setMessage(words("Use Android voice settings or download Folio's neural voice pack from Character voices.","Usa los ajustes de voz de Android o descarga las voces neuronales de Folio."))
                .setNegativeButton(words("Close","Cerrar"),null)
                .setPositiveButton(words("Voice settings","Ajustes de voz"),(d,i)->{
                    try{r.startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception ignored){r.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
                }).show();return;
        }
        assignments.clear();
        if(!neuralMode){
            // Android does not expose verified age/gender metadata. Distinct available voices
            // are assigned consistently, then adjusted using the detected character style.
            for(Cast.Part p:parts)if(!assignments.containsKey(p.character))assignments.put(p.character,available.get(assignments.size()%available.size()));
        }
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){status.setText(words("Audio is in use.","Audio en uso."));return;}
        focusHeld=true;active=true;cursor=0;
        action.setText(words("Stop test","Detener prueba"));
        input.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard=r.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        updateEngine();next(++serial);
    }
    private void next(int request){
        if(closed||!active||request!=serial)return;
        if(cursor>=parts.size()){stop();status.setText(words("Test complete. Play again or change the text.","Prueba completa. Repite o cambia el texto."));return;}
        Cast.Part p=parts.get(cursor);
        status.setText(p.character+" · "+(cursor+1)+"/"+parts.size()+"\n"+p.text);
        if(neuralMode){
            n.neural.speakCast(null,0,Collections.singletonList(p),null,1f,()->{},()->{
                if(request==serial&&active){cursor++;next(request);}
            },()->{if(request==serial&&active)fail(words("Neural playback failed. Check the voice download.","Error de voz neuronal. Comprueba la descarga."));},()->{});
        }else{
            Voice selected=assignments.get(p.character);
            if(phone==null||selected==null||phone.setVoice(selected)!=TextToSpeech.SUCCESS){fail(words("Voice unavailable.","Voz no disponible."));return;}
            phone.setSpeechRate(p.pace);phone.setPitch(p.pitch);
            pendingToken="cast-lab-"+request+"-"+cursor;
            if(phone.speak(p.text,TextToSpeech.QUEUE_FLUSH,null,pendingToken)!=TextToSpeech.SUCCESS)fail(words("Voice playback failed.","Error de reproducción."));
        }
    }
    private void fail(String msg){stop();status.setText(msg);}
    private void stop(){
        serial++;pendingToken=null;
        if(active&&neuralMode)n.neural.stop();
        active=false;
        if(phone!=null)phone.stop();
        if(focusHeld){focusHeld=false;n.audio.abandonAudioFocusRequest(n.focus);}
        if(action!=null)action.setText(words("Play test","Escuchar prueba"));
        if(status!=null)status.setText(words("Ready to test","Listo para probar"));
    }
    public void dismiss(){
        if(closed)return;
        stop();closed=true;
        if(phone!=null){phone.shutdown();phone=null;}
        n.previewFinished=null;n.choosing=false;
        super.dismiss();n.refresh();
    }
}
