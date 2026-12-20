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
    private TextView status, action, english, spanish, engineLabel, savedInfo, wordPreview;
    private Recording demoRecording;
    private int highlightedIndex=-1,highlightedWord=-2;
    private boolean generating;
    private LinearLayout roles;
    private boolean active, focusHeld, closed, waitingForModels;
    private int serial, cursor;
    private List<Cast.Part> parts=Collections.emptyList();
    private List<String> sceneLines=Collections.emptyList();
    private Soundscape soundscape;
    private android.content.SharedPreferences soundPrefs;
    private boolean previous;
    private Switch lola;
    private boolean pocket(){return "es".equals(lang)&&(previous||lola.isChecked());}
    private void soundUpdate(){if(soundscape!=null)soundscape.update(sceneLines,cursor,active&&!n.neural.waiting,demoRecording==null?null:demoRecording.scene(cursor));}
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
        soundscape=new Soundscape(r,main,soundPrefs);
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
        TextView help=r.label(words("The default Spanish scene is pre-rendered. Edit the text to hear live synthesis.","La escena inicial en español está pregenerada. Edita el texto para escuchar la síntesis en directo."),15,MUTED,false);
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
            input.setText("es".equals(lang)?Cast.ES_TEXT+"\n\nLa lluvia golpeaba suavemente el techo de la cabaña. Mara escuchó el fuego crepitar en la chimenea. Por primera vez en mucho tiempo, sintió una profunda calma.\n\nMara susurró: «Quédate conmigo. Ya estamos a salvo.»\n\nLeo exclamó: «¡Lo conseguimos!»\n\nEsteban recordó con tristeza los días que había pasado lejos de su familia.":Cast.EN_TEXT+"\n\nRain fell gently against the cabin roof. The fire crackled in the fireplace. For the first time in weeks, Mara felt calm.\n\nMara whispered, “Stay with me. We are safe now.”\n\nLeo exclaimed, “We made it!”\n\nEsteban recalled with sorrow the days he had spent away from his family.");
            input.setSelection(0);
        }));
        TextView soundHelp=r.label(words("Optional background sound · downloads as needed; demo settings are separate from books.","Sonido de fondo opcional · descarga según el contexto; ajustes separados de los libros."),13,MUTED,false);
        r.pad(soundHelp,3,8);contents.addView(soundHelp);
        soundToggle(contents,words("Contextual ambience","Sonidos del entorno"),Soundscape.AMBIENCE);
        savedInfo=r.label("",13,MUTED,false);contents.addView(savedInfo,-1,-2);
        contents.addView(r.chip(words("Generate test audio in background","Generar audio de prueba en segundo plano"),this::generateDemo));
        wordPreview=r.label("",17,INK,false);r.pad(wordPreview,4,12);contents.addView(wordPreview,-1,-2);
        TextView detected=r.label(words("Detected speakers","Personajes detectados"),15,INK,true);r.pad(detected,2,12);contents.addView(detected);
        roles=r.box(true);contents.addView(roles,-1,-2);
        status=r.label("",14,MUTED,true);r.pad(status,4,12);root.addView(status);
        action=r.chip(words("Play test","Escuchar prueba"),()->{if(active)stop();else if(waitingForModels)stop();else play();});
        action.setTextColor(android.graphics.Color.WHITE);action.setBackground(r.round(ORANGE,14));
        r.pad(action,12,15);root.addView(action,-1,-2);
        choose(lang);
    }
    void choose(String language){
        if(closed||input==null)return;
        stop();lang=language;
        lola.setVisibility(!previous&&"es".equals(lang)?View.VISIBLE:View.GONE);
        input.setText("es".equals(lang)?Cast.ES_TEXT:Cast.EN_TEXT);
        input.setSelection(0);
        for(TextView t:new TextView[]{english,spanish}){
            boolean on=t==("es".equals(lang)?spanish:english);
            t.setSelected(on);t.setBackground(r.round(on?INK:MINT,12));t.setTextColor(on?android.graphics.Color.WHITE:INK);
        }
        analyze();updateEngine();
    }
    private boolean models(){
        for(int id:Cast.packs(lang,pocket()))if(!VoicePacks.installed(r.getNoBackupFilesDir(),id))return false;
        return true;
    }
    private void updateEngine(){
        if(closed||engineLabel==null)return;
        boolean installed=models();
        engineLabel.setText((previous?words("Previous · ","Anterior · "):words("Contextual · ","Contextual · "))+(installed?words("Natural neural voices · ready","Voces neuronales naturales · listas"):
            words("Natural voice download required · no robotic voices","Descarga de voces naturales necesaria · sin voces robóticas")));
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
        for(List<Cast.Part> line:Cast.plan(lines,lang,pocket()))all.addAll(line);
        return all;
    }
    private void analyze(){
        if(closed||roles==null)return;
        roles.removeAllViews();
        Map<String,Cast.Part> found=new LinkedHashMap<>();
        for(Cast.Part p:parse())if(!found.containsKey(p.character))found.put(p.character,p);
        for(Cast.Part p:found.values()){
            String who=p.character.equals("Narrator")?words("Narrator","Narrador"):p.character;
            String style=Neural.name(p.voice);
            TextView row=r.label(who+" · "+style,14,INK,true);r.pad(row,5,6);roles.addView(row);
        }
        if(savedInfo!=null)showSaved(parse());
        if(found.isEmpty())roles.addView(r.label(words("Enter up to 12,000 characters.","Escribe hasta 12.000 caracteres."),14,MUTED,false));
    }
    private void play(){
        if(closed||active)return;
        parts=parse();
        Recording requestedRecording=recording(parts);AudiobookRender job=n.audiobook;
        boolean growing=job!=null&&job.recording.dir.equals(requestedRecording.dir);
        if(n.making&&!growing){status.setText(n.jobStatus);return;}
        if(parts.isEmpty()){status.setText(words("Enter some dialogue first (max 12,000 characters).","Escribe un diálogo primero (máx. 12.000 caracteres)."));return;}
        if(!models()){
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
        focusHeld=true;active=true;cursor=0;highlightedIndex=-1;highlightedWord=-2;
        sceneLines=new ArrayList<>();for(Cast.Part p:parts)sceneLines.add(p.text);
        action.setText(words("Stop test","Detener prueba"));
        input.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard=r.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        updateEngine();
        int request=++serial;
        boolean builtIn="es".equals(lang)&&!pocket()&&Cast.ES_TEXT.equals(input.getText().toString());
        demoRecording=recording(parts);
        java.util.function.IntConsumer position=index->{
            if(closed||!active||request!=serial)return;
            cursor=index;soundUpdate();
            Cast.Part p=parts.get(index);
            status.setText(p.character+" · "+(index+1)+"/"+parts.size()+"\n"+p.text);
        };
        Neural.WordProgress wordProgress=(index,timing,sample)->{
            if(closed||!active||request!=serial)return;
            int word=timing.word(sample);if(index==highlightedIndex&&word==highlightedWord)return;highlightedIndex=index;highlightedWord=word;String line=parts.get(index).text;
            android.text.SpannableString s=new android.text.SpannableString(line);
            if(word>=0&&timing.ends[word]<=line.length()){s.setSpan(new android.text.style.BackgroundColorSpan(0xffffd5a5),timing.starts[word],timing.ends[word],android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);s.setSpan(new android.text.style.ForegroundColorSpan(0xff291c12),timing.starts[word],timing.ends[word],android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}
            wordPreview.setText(s);
        };
        Runnable done=()->{if(request!=serial||!active)return;stop();showSaved(parts);status.setText(words("Test complete. Play again or change the text.","Prueba completa. Repite o cambia el texto."));};
        Runnable failed=()->{if(request==serial&&active)fail(words("Playback reached unavailable audio. Generate or retry.","Audio no disponible. Genera o reintenta."));};
        if(growing)n.neural.readGrowing(demoRecording,sceneLines,0,()->n.audiobook==job&&!job.canceled,position,wordProgress,done,failed);
        else n.neural.demo(demoRecording,parts,previous,builtIn,position,wordProgress,done,failed);
    }
    private Recording recording(List<Cast.Part> list){
        List<String> lines=new ArrayList<>(),signature=new ArrayList<>();
        for(Cast.Part part:list){lines.add(part.text);signature.add(part.voice+"|"+part.character+"|"+part.text);}
        String key=Recording.key("demo",lang,1f,signature);
        return new Recording(new java.io.File(r.getFilesDir(),"demo-recordings"),"demo-"+lang,"Voice demo","Demo · "+lang+" · "+previous+" · "+Ui.prefs().getInt("spanish.smoothing",1)+" · "+Ui.prefs().getInt("spanish.expression",2),1f,lines.size(),key).withText(lines);
    }
    private void showSaved(List<Cast.Part> list){if(savedInfo==null||list.isEmpty())return;Recording rec=recording(list);int[] order=rec.indices();savedInfo.setText(order.length+"/"+list.size()+" saved · "+android.text.format.Formatter.formatFileSize(r,rec.bytes(order))+" · Opus when supported");}
    private void generateDemo(){
        if(n.making){status.setText(n.jobStatus);return;}
        if(!models()){for(int id:Cast.packs(lang,pocket()))DownloadWork.voice(r,id);status.setText("Download voices first, then generate.");return;}
        stop();List<Cast.Part> list=parse();if(list.isEmpty())return;
        Recording rec=recording(list);List<List<Cast.Part>> cast=new ArrayList<>();for(Cast.Part part:list)cast.add(Collections.singletonList(part));
        if(n.startDemoRender(rec,cast,previous)){status.setText("Generating test audio in background");main.post(new Runnable(){public void run(){if(closed)return;if(n.making){status.setText(n.jobStatus);main.postDelayed(this,500);}else{showSaved(list);status.setText("Generation stopped or complete · Play test to listen");}}});}
    }
    private void fail(String msg){stop();status.setText(msg);}
    private void stop(){
        serial++;waitingForModels=false;main.removeCallbacks(downloadCheck);
        if(soundscape!=null)soundscape.stop();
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
