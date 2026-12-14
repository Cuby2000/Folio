package app.folio;

import android.app.Dialog;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;

import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

final class VoicePicker extends FolioScreen {
    private final Reader r;
    private final Narrator n;
    private final boolean resume;
    private boolean phone;
    private boolean installedOnly, favoritesOnly;
    private String languageFilter="";
    private TextView languageButton, favoritesButton;
    private final Set<String> favorites=new HashSet<>();
    private int downloading=-1,percent;
    private TextView installed;

    private int selected;
    private Voice device;
    private MediaPlayer sample;
    private Icons active;
    private String activeName="";

    private TextView natural,system,use,description,settings;
    private LinearLayout rows;
    private ScrollView scroll;
    private EditText search;
    private String selection;
    private final Map<View,String> options=new LinkedHashMap<>();

    VoicePicker(Reader r,Narrator n){
        super(r);
        this.r=r;this.n=n;
        resume=n.playing;
        selected=n.speaker;device=n.voice;
        installedOnly=selected>=0 && local(selected);
        favorites.addAll(n.prefs.getStringSet("favoriteVoices",Collections.emptySet()));
        selection=selected<0?Ui.s(R.string.ui_phone_voice):Neural.name(selected);
    }
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        n.choosing=true;n.pause();
        n.previewFinished=this::stop;
        n.voicesUpdated=()->{if(phone)list();};
        Window w=getWindow();
        w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,10);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(10),i.right+r.dp(18),i.bottom+r.dp(10));return in;
        });
        setContentView(root);
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        TextView title=r.label(Ui.s(R.string.ui_voice_library),25,INK,true);title.setTypeface(r.display);r.flex(top,title);
        TextView cancel=r.label(Ui.s(R.string.ui_cancel),14,MUTED,true);r.pad(cancel,10,14);cancel.setMinHeight(r.dp(48));top.addView(cancel);
        cancel.setOnClickListener(v->dismiss());
        LinearLayout tabs=r.box(false);root.addView(tabs,-1,-2);
        natural=r.chip(Ui.s(R.string.ui_explore),()->{installedOnly=false;tab(false);});
        installed=r.chip(Ui.s(R.string.ui_downloaded),()->{installedOnly=true;tab(false);});
        system=r.chip(Ui.s(R.string.ui_phone),()->tab(true));
        for(TextView t:new TextView[]{natural,installed,system}){
            r.pad(t,4,10);t.setSingleLine(false);t.setTextSize(15);r.flex(tabs,t);
        }
        description=r.label("",15,MUTED,false);r.pad(description,4,8);root.addView(description,-1,-2);
        LinearLayout filters=r.box(false);root.addView(filters,-1,-2);
        languageButton=r.chip("",this::chooseLanguage);languageButton.setSingleLine(false);languageButton.setTextSize(15);r.flex(filters,languageButton);
        filters.addView(new Space(r),r.dp(8),1);
        favoritesButton=r.chip("",()->{stop();favoritesOnly=!favoritesOnly;list();});favoritesButton.setTextSize(15);favoritesButton.setSingleLine(false);r.flex(filters,favoritesButton);
        root.addView(new Space(r),1,r.dp(8));
        search=Controls.input(r);search.setHint(Ui.s(R.string.ui_search_language_region_or_voice));search.setTextSize(16);search.setContentDescription(Ui.s(R.string.ui_search_language_region_or_voice));
        search.setTypeface(r.regular);search.setSingleLine();search.setTextColor(INK);search.setHintTextColor(MUTED);
        search.setBackground(r.round(MINT,12));r.pad(search,14,12);
        root.addView(search,-1,-2);
        search.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){stop();list();}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        scroll=new ScrollView(r);rows=r.box(true);scroll.addView(rows,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        settings=r.label(Ui.s(R.string.ui_android_voice_settings),14,INK,true);settings.setGravity(Gravity.CENTER);
        r.pad(settings,8,12);root.addView(settings,-1,-2);
        settings.setOnClickListener(v->{
            r.checkingVoices=true;dismiss();
            try{r.startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}
            catch(ActivityNotFoundException e){r.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
        });
        use=r.chip("",this::apply);use.setSingleLine(false);use.setTextColor(Color.WHITE);use.setTextSize(17);r.pad(use,12,15);
        use.setBackground(r.round(INK,14));root.addView(use,-1,-2);
        tab(selected<0 && device!=null);
    }
    private void tab(boolean phoneTab){
        stop();phone=phoneTab;languageFilter="";
        for(TextView t:new TextView[]{natural,installed,system}){
            boolean on=t==(phone?system:installedOnly?installed:natural);
            t.setBackground(r.round(on?INK:PAPER,12));t.setTextColor(on?Color.WHITE:INK);t.setSelected(on);
        }
        description.setText(phone?Ui.s(R.string.ui_offline_voices_from_your_android_spe):
            installedOnly?Ui.s(R.string.ui_tap_play_to_preview_tap_a_collection):
            Ui.s(R.string.ui_tap_to_download_hold_a_collection_fo));
        settings.setVisibility(phone?View.VISIBLE:View.GONE);
        list();
    }
    private static String tr(String en,String es,String ro,String fr){
        switch(Ui.locale().getLanguage()){case "es":return es;case "ro":return ro;case "fr":return fr;default:return en;}
    }
    private static String normalized(String text){
        return java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);
    }
    private boolean matches(String value){
        String hay=normalized(value);
        for(String term:normalized(search.getText().toString()).trim().split("\\s+"))if(!hay.contains(term))return false;
        return true;
    }
    private Locale localeOf(int id){
        Catalog pack=Catalog.of(id);
        return pack!=null?pack.locale:Locale.forLanguageTag(id==103?"ro-RO":id>=100?"es-ES":id<20?"en-US":"en-GB");
    }
    private boolean languageMatches(Locale locale){return languageFilter.isEmpty() || languageFilter.equals(locale.getLanguage());}
    private String favoriteKey(int id,Voice voice){
        Catalog pack=Catalog.of(id);
        return voice!=null?"phone:"+voice.getName():"#"+(pack==null?id:pack.base);
    }
    private boolean allowed(int id,Voice voice){
        return languageMatches(voice==null?localeOf(id):voice.getLocale()) &&
            (!favoritesOnly || favorites.contains(favoriteKey(id,voice)));
    }
    private String languageLabel(String code){return code.isEmpty()?tr("All languages","Todos los idiomas","Toate limbile","Toutes les langues"):Ui.language(code);}
    private void chooseLanguage(){
        Set<String> codes=new HashSet<>();
        if(phone){for(Voice v:n.voices)codes.add(v.getLocale().getLanguage());}
        else{
            for(int id:new int[]{3,16,21,26,2,14,22,24,101,100,102,103})if(!installedOnly||local(id))codes.add(localeOf(id).getLanguage());
            for(Catalog pack:Catalog.packs.values())if(!installedOnly||local(pack.base))codes.add(pack.locale.getLanguage());
        }
        codes.remove("");
        List<String> ordered=new ArrayList<>(codes);
        ordered.sort(Comparator.comparing(this::languageLabel,String.CASE_INSENSITIVE_ORDER));ordered.add(0,"");
        String[] labels=new String[ordered.size()];
        for(int i=0;i<labels.length;i++)labels[i]=languageLabel(ordered.get(i));
        new FolioSheet.Builder(r).setTitle(tr("Choose a language","Elige un idioma","Alege o limbă","Choisir une langue"))
            .setSingleChoiceItems(labels,ordered.indexOf(languageFilter),(d,i)->{stop();languageFilter=ordered.get(i);list();})
            .setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    private String knownGender(int id){
        // Kokoro v1 speaker IDs are documented upstream; do not infer gender for other models.
        switch(id){
            case 101:case 2:case 3:case 21:case 22:return tr("Female","Femenina","Feminină","Féminine");
            case 100:case 14:case 16:case 24:case 26:return tr("Male","Masculina","Masculină","Masculine");
            default:return "";
        }
    }
    private boolean local(int id){return VoicePacks.installed(r.getNoBackupFilesDir(),id);}
    private void list(){
        options.clear();rows.removeAllViews();scroll.scrollTo(0,0);
        languageButton.setText(languageLabel(languageFilter)+" ▾");
        favoritesButton.setText((favoritesOnly?"★ ":"☆ ")+tr("Favorites","Favoritas","Favorite","Favoris"));
        favoritesButton.setSelected(favoritesOnly);favoritesButton.setBackground(r.round(favoritesOnly?0xffffe7d7:MINT,12));
        if(!phone){
            for(int id:new int[]{3,16,21,26,2,14,22,24,101,100,102,103}){
                String region=id==103?Ui.s(R.string.ui_romanian_rom_n):id>=100?Ui.s(R.string.ui_spanish_spain_espa_a):id<20?Ui.s(R.string.ui_english_united_states):Ui.s(R.string.ui_english_united_kingdom);
                if(allowed(id,null) && matches(Neural.name(id)+" "+region+" "+localeOf(id).getDisplayName(localeOf(id))+" "+knownGender(id)+" "+(id<20?"US":id<100?"UK":"")+" "+(id<100?"Kokoro":"Piper")+" GitHub") && (!installedOnly || local(id)))
                    row(Neural.name(id),region+(knownGender(id).isEmpty()?"":" · "+knownGender(id)),id,null);
            }
            List<Catalog> sorted=new ArrayList<>(Catalog.packs.values());
            sorted.sort(Comparator.comparing(a->a.locale.getDisplayName(Ui.locale())+" "+a.name));
            for(Catalog a:sorted){
                String region=a.locale.getDisplayName(Ui.locale());
                if(!matches(region+" "+a.locale.getDisplayName(a.locale)+" "+a.key+" "+a.name+" Piper Hugging Face"))continue;
                if((installedOnly && !local(a.base)) || !allowed(a.base,null))continue;
                int id=Catalog.of(selected)==a?selected:a.base;
                row(a.count>1 && !local(id)?a.name:Neural.name(id),
                    region+(a.count>1?" · "+a.count+Ui.s(R.string.ui_speakers):""),id,null);
            }
            if(options.isEmpty()){
                TextView empty=r.label(installedOnly?Ui.s(R.string.ui_no_matching_downloads_browse_explore):Ui.s(R.string.ui_no_match_try_a_language_or_a_region),15,MUTED,false);
                r.pad(empty,6,24);rows.addView(empty);
            }
        }else{
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            Map<String,Integer> count=new HashMap<>();
            List<Voice> sorted=new ArrayList<>(n.voices);
            sorted.sort(Comparator.comparing((Voice v)->v.getLocale().getDisplayName(Ui.locale())).thenComparing(Voice::getName));
            Map<String,String> names=new HashMap<>();
            for(Voice v:sorted){
                String locale=v.getLocale().getDisplayName(Ui.locale());
                int index=count.getOrDefault(locale,0)+1;count.put(locale,index);
                names.put(v.getName(),locale+" · "+index);
            }
            for(Voice v:sorted){
                String title=names.get(v.getName());
                String sub=v.getQuality()>=Voice.QUALITY_HIGH?Ui.s(R.string.ui_high_quality):Ui.s(R.string.ui_standard);
                if(allowed(-1,v) && matches(title+" "+v.getLocale().getDisplayName(v.getLocale())+" "+v.getName()+" "+sub))
                    row(title,sub,-1,v);
            }
            if(options.isEmpty()){
                TextView empty=r.label(n.voices.isEmpty()?(n.error==null?Ui.s(R.string.ui_checking_installed_voices):n.error):Ui.s(R.string.ui_no_match_try_another_language_or_reg),15,MUTED,false);
                r.pad(empty,8,22);rows.addView(empty);
            }
        }
        paint();
    }
    private void speakers(Catalog pack,int id){
        String[] speakers=new String[pack.count];
        for(int i=0;i<speakers.length;i++)speakers[i]=pack.title(pack.base+i);
        new FolioSheet.Builder(r).setTitle(pack.name+Ui.s(R.string.ui_speakers))
            .setSingleChoiceItems(speakers,id-pack.base,(dialog,index)->{
                stop();selected=pack.base+index;selection=Neural.name(selected);
                dialog.dismiss();int y=scroll.getScrollY();list();scroll.post(()->scroll.scrollTo(0,y));
            }).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    private void row(String name,String detail,int id,Voice v){
        boolean ready=local(id);
        Catalog pack=Catalog.of(id);
        LinearLayout line=r.box(false);r.pad(line,8,12);line.setMinimumHeight(r.dp(76));
        rows.addView(line,-1,-2);
        View rule=new View(r);rule.setBackgroundColor(0xffdfe2e4);rows.addView(rule,-1,r.dp(1));
        options.put(line,v==null?"#"+id:v.getName());
        LinearLayout words=r.box(true);r.pad(words,4,0);r.flex(line,words);
        TextView heading=r.label(name,19,INK,true);words.addView(heading);
        String source=pack==null?"GitHub":"Hugging Face";
        words.addView(r.label(detail,15,MUTED,false));
        if(ready && pack!=null && pack.count>1)words.addView(r.label(tr("Tap to choose speaker ›","Toca para elegir voz ›","Atinge pentru a alege vocea ›","Toucher pour choisir une voix ›"),14,ORANGE,true));
        if(v==null)words.addView(r.label((ready?Ui.s(R.string.ui_on_device_210):(VoicePacks.size(id)+999999)/1000000+" MB")+"  ·  "+source,12,MUTED,false));
        TextView check=r.label("✓",18,INK,true);r.pad(check,3,0);line.addView(check);
        String key=favoriteKey(id,v);
        TextView star=r.label(favorites.contains(key)?"★":"☆",24,ORANGE,true);star.setGravity(Gravity.CENTER);line.addView(star,r.dp(48),r.dp(48));
        star.setContentDescription(tr("Toggle favorite: ","Cambiar favorita: ","Schimbă favorita: ","Modifier le favori : ")+name);
        star.setSelected(favorites.contains(key));
        star.setOnClickListener(b->{
            if(!favorites.remove(key))favorites.add(key);
            n.prefs.edit().putStringSet("favoriteVoices",new HashSet<>(favorites)).apply();
            if(favoritesOnly){stop();list();}else{star.setText(favorites.contains(key)?"★":"☆");star.setSelected(favorites.contains(key));}
        });
        Runnable choose=()->{
            stop();selected=id;device=v;selection=name;paint();
        };
        line.setOnClickListener(b->{
            choose.run();
            if(ready && pack!=null && pack.count>1){
                speakers(pack,id);
            }
        });
        if(v==null)line.setOnLongClickListener(b->{
            String url=pack==null?"https://github.com/Cuby2000/Folio#speech-and-privacy":pack.source()+"/tree/main";
            try{r.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
            catch(ActivityNotFoundException e){n.message(Ui.s(R.string.ui_no_browser_available));}
            return true;
        });
        if(!ready){
            Icons down=r.icon(line,"Download",48,MINT,INK,()->{
                if(downloading>=0){n.message(Ui.s(R.string.ui_a_voice_is_downloading));return;}
                choose.run();apply();
            });
            down.setContentDescription(Ui.s(R.string.ui_download_216)+name);
        }
        if(!ready && pack!=null)return;
        Icons play=r.icon(line,"Play",48,0,INK,null);
        play.setContentDescription(Ui.s(R.string.ui_preview)+name);
        play.setOnClickListener(b->{
            if(active==play){stop();return;}
            stop();activeName=name;preview(play,id,v);
        });
    }
    private void paint(){
        String key=selected>=0?"#"+selected:device==null?"":device.getName();
        for(Map.Entry<View,String> item:options.entrySet()){
            LinearLayout row=(LinearLayout)item.getKey();
            boolean picked=item.getValue().equals(key);
            row.setBackgroundColor(picked?0xffffe7d7:PAPER);
            row.getChildAt(1).setVisibility(picked?View.VISIBLE:View.INVISIBLE);row.setSelected(picked);
        }
        boolean enabled=options.containsValue(key);
        use.setEnabled(enabled && downloading<0);use.setAlpha(enabled?1:.65f);
        boolean local=VoicePacks.installed(r.getNoBackupFilesDir(),selected);
        use.setText(downloading>=0?Ui.s(R.string.ui_downloading)+Neural.name(downloading)+" · "+percent+"%":
            !enabled?Ui.s(R.string.ui_select_a_voice):local?Ui.s(R.string.ui_use)+selection:Ui.s(R.string.ui_download_use)+selection+" · "+(VoicePacks.size(selected)+999999)/1000000+" MB");
    }
    private void preview(Icons icon,int id,Voice voice){
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){n.message(Ui.s(R.string.ui_audio_in_use));return;}
        active=icon;icon.type="Pause";icon.invalidate();icon.setContentDescription(Ui.s(R.string.ui_stop_preview));
        if(id>=10000){
            String passage=n.lines.isEmpty()?"Welcome to Folio.":n.lines.get(n.pos);
            if(passage.length()>200)passage=passage.substring(0,200);
            n.neural.speak(null,0,false,passage,null,id,n.speed,()->{},this::stop,
                ()->{stop();n.message(Ui.s(R.string.ui_could_not_preview_this_voice));},()->{});
            return;
        }
        if(voice==null){
            try(AssetFileDescriptor file=r.getAssets().openFd("previews/"+id+".mp3")){
                sample=new MediaPlayer();
                sample.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                sample.setDataSource(file.getFileDescriptor(),file.getStartOffset(),file.getLength());
                sample.setOnCompletionListener(p->{if(sample==p)stop();});
                sample.setOnErrorListener((p,a,b)->{if(sample==p)stop();return true;});
                sample.prepare();sample.start();
                return;
            }catch(Exception e){stop();n.message(Ui.s(R.string.ui_preview_unavailable));return;}
        }
        n.previewToken="preview"+System.nanoTime();
        String passage=n.lines.isEmpty()?"Hello, welcome to Folio.":n.lines.get(n.pos);
        n.engine.setSpeechRate(n.speed);
        if(n.engine.setVoice(voice)!=0 || n.engine.speak(passage,TextToSpeech.QUEUE_FLUSH,null,n.previewToken)!=0){
            stop();n.message(Ui.s(R.string.ui_preview_unavailable));
        }
    }
    private void stop(){
        if(active==null)return;
        n.neural.stop();
        if(sample!=null){sample.release();sample=null;}
        if(n.previewToken!=null){n.previewToken=null;n.engine.stop();}
        n.audio.abandonAudioFocusRequest(n.focus);
        active.type="Play";active.setContentDescription(Ui.s(R.string.ui_preview)+activeName);active.invalidate();active=null;
    }
    private void apply(){
        stop();
        if(!VoicePacks.installed(r.getNoBackupFilesDir(),selected)){
            int id=selected;
            downloading=id;percent=0;paint();
            new Thread(()->{
                try{
                    VoicePacks.download(r.getNoBackupFilesDir(),id,p->n.main.post(()->{
                        if(isShowing() && downloading==id){percent=p;use.setText(Ui.s(R.string.ui_downloading)+Neural.name(id)+" · "+p+"%");}
                    }));
                    n.main.post(()->{
                        downloading=-1;
                        if(!isShowing())return;
                        if(selected==id && !phone && options.containsValue("#"+id) && Catalog.of(id)!=null && Catalog.of(id).count>1){
                            int y=scroll.getScrollY();
                            selection=Neural.name(id);list();scroll.post(()->scroll.scrollTo(0,y));
                            speakers(Catalog.of(id),id);
                        }
                        else if(selected==id && !phone && options.containsValue("#"+id))apply();
                        else {stop();list();}
                    });
                }catch(Exception error){
                    n.main.post(()->{
                        downloading=-1;
                        String title=Ui.s(R.string.ui_couldn_t_download)+Neural.name(id);
                        String reason=VoicePacks.failure(error);
                        if(!isShowing() || r.isDestroyed() || r.isFinishing()){
                            Ui.notifyUser(title+". "+reason);return;
                        }
                        paint();
                        new FolioSheet.Builder(r).setTitle(title).setMessage(reason)
                            .setNegativeButton(Ui.s(R.string.ui_cancel),null).setPositiveButton(Ui.s(R.string.ui_retry),(dialog,index)->{
                                selected=id;selection=Neural.name(id);device=null;tab(false);apply();
                            }).show();
                    });
                }
            },"Voice download").start();
            return;
        }
        if(selected<0){
            if(device==null || n.engine.setVoice(device)!=0){n.message(Ui.s(R.string.ui_choose_another_voice));return;}
            n.voice=device;n.ready=true;n.prefs.edit().putString("voice",device.getName()).apply();
            n.neural.close();
        }else if(!resume)n.neural.warm(selected);
        n.speaker=selected;n.saveSettings();
        dismiss();
        if(resume)n.play();
    }
    public void dismiss(){
        stop();
        n.previewFinished=null;n.voicesUpdated=null;n.choosing=false;
        if(n.engine!=null && n.voice!=null)n.engine.setVoice(n.voice);
        super.dismiss();n.refresh();
    }
}
