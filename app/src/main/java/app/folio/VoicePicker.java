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
    private boolean installedOnly;
    private int downloading=-1,percent;
    private androidx.lifecycle.LiveData<java.util.List<androidx.work.WorkInfo>> jobs;
    private androidx.lifecycle.Observer<java.util.List<androidx.work.WorkInfo>> jobObserver;
    private TextView installed;

    private int selected;
    private Voice device;
    private MediaPlayer sample;
    private Icons active;

    private TextView natural,system,use,description,settings;
    private LinearLayout rows;
    private ScrollView scroll;
    private EditText search;
    private String selection;
    private final Map<View,String> options=new LinkedHashMap<>();

    private boolean global;
    private String languageFilter="";
    private String readinessSnapshot="";
    private TextView languageButton,advancedButton,tuningButton;
    private Runnable advancedDestination;
    private int bg,ink,muted,surface,accent,onAccent,selectedBg,divider;
    // The newer engine supplies its own screen; never mix its controls into standard voice rows.
    VoicePicker advanced(Runnable openAdvanced){advancedDestination=openAdvanced;return this;}
    private void colors(){
        Themes.Theme t=Themes.current();bg=Themes.neutral(t)?0xfffcfbf9:t.surface;
        boolean dark=Color.luminance(bg)<.35f;
        ink=dark?0xfffaf3e9:0xff211b17;muted=dark?0xffc9beb2:0xff62574e;
        surface=Themes.mix(bg,ink,dark?.075f:.045f);accent=dark?0xfff2ce9d:0xff684323;
        onAccent=dark?0xff291c12:0xfffff5e8;selectedBg=Themes.mix(bg,accent,.17f);divider=Themes.mix(bg,ink,.14f);
    }
    private TextView control(String title,Runnable action){
        TextView t=r.chip(title,action);t.setTextColor(ink);t.setBackground(GlassUI.ripple(r,GlassUI.solid(r,surface,12)));return t;
    }
    private void chooseLanguage(){
        stop();ArrayList<String> codes=new ArrayList<>(LanguagePack.codes());
        if(phone){codes.clear();for(Voice v:n.voices){String code=v.getLocale().getLanguage();if(!codes.contains(code))codes.add(code);}codes.sort(Comparator.comparing(LanguagePack::nativeName,String.CASE_INSENSITIVE_ORDER));}
        String[] labels=new String[codes.size()+1];labels[0]="All languages";for(int i=0;i<codes.size();i++)labels[i+1]=LanguagePack.nativeName(codes.get(i));
        new FolioSheet.Builder(r).setTitle("Voice language").setSingleChoiceItems(labels,codes.indexOf(languageFilter)+1,(d,i)->{languageFilter=i==0?"":codes.get(i-1);d.dismiss();updateLanguage();list();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    private void updateLanguage(){languageButton.setText(languageFilter.isEmpty()?"All languages  ▾":LanguagePack.nativeName(languageFilter)+"  ▾");}
    private void tuning(){
        stop();new FolioSheet.Builder(r).setTitle("Voice settings").setItems(new String[]{"Spanish smoothing · "+VoiceSmooth.label(n.prefs.getInt("spanish.smoothing",1)),"Spanish expression · "+VoiceExpression.label(n.prefs.getInt("spanish.expression",2)),"Manage language packs and storage"},(d,i)->{
            if(i==0)new FolioSheet.Builder(r).setTitle("Spanish smoothing").setSingleChoiceItems(new String[]{"Off","Light","Balanced","Strong"},VoiceSmooth.clamp(n.prefs.getInt("spanish.smoothing",1)),(s,j)->{n.prefs.edit().putInt("spanish.smoothing",j).apply();s.dismiss();}).setNegativeButton("Back",(s,j)->tuning()).show();
            else if(i==1)new FolioSheet.Builder(r).setTitle("Spanish expression").setSingleChoiceItems(new String[]{"Original","Gentle","Expressive"},VoiceExpression.clamp(n.prefs.getInt("spanish.expression",2)),(s,j)->{n.prefs.edit().putInt("spanish.expression",j).apply();s.dismiss();}).setNegativeButton("Back",(s,j)->tuning()).show();
            else {dismiss();r.languageResources();}
        }).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
    private boolean languageMatches(String code){return languageFilter.isEmpty()||languageFilter.equals(code);}
    void searchFor(String query){installedOnly=false;languageFilter="";tab(false);search.setText(query);}
    VoicePicker(Reader r,Narrator n,boolean global){this(r,n);this.global=global;}
    VoicePicker(Reader r,Narrator n){
        super(r);
        this.r=r;this.n=n;
        resume=n.playing;
        selected=n.speaker;device=n.voice;
        selection=selected<0?Ui.s(R.string.ui_phone_voice):Neural.name(selected);
    }
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        colors();
        String bookLanguage=Locale.forLanguageTag(n.language(n.id)).getLanguage();
        if(LanguagePack.codes().contains(bookLanguage))languageFilter=bookLanguage;
        n.choosing=true;n.pause();
        n.previewFinished=this::stop;
        n.voicesUpdated=()->{if(phone)list();};
        Window w=getWindow();
        w.setStatusBarColor(bg);w.setNavigationBarColor(bg);
        w.getDecorView().setSystemUiVisibility(Color.luminance(bg)>.35f?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);root.setBackground(GlassUI.solid(r,bg,0));r.pad(root,18,10);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(10),i.right+r.dp(18),i.bottom+r.dp(10));return in;
        });
        setContentView(root);
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        TextView title=r.label(Ui.s(R.string.ui_voice_library),28,ink,true);title.setTypeface(r.display);r.flex(top,title);
        TextView cancel=r.label(Ui.s(R.string.ui_cancel),14,muted,true);r.pad(cancel,6,14);top.addView(cancel);
        cancel.setOnClickListener(v->dismiss());
        if(advancedDestination!=null){
            advancedButton=control(LanguagePack.ULTRA_NATURAL_LABEL+"  ›",()->{Runnable open=advancedDestination;dismiss();open.run();});
            advancedButton.setTextColor(onAccent);advancedButton.setBackground(GlassUI.ripple(r,GlassUI.solid(r,accent,14)));root.addView(advancedButton,-1,-2);
            root.addView(new Space(r),1,r.dp(8));
        }
        LinearLayout tabs=r.box(false);root.addView(tabs,-1,-2);
        natural=control("All",()->{installedOnly=false;tab(false);});
        installed=control("Offline",()->{installedOnly=true;tab(false);});
        system=control("Phone",()->tab(true));
        for(TextView t:new TextView[]{natural,installed,system}){r.pad(t,4,10);r.flex(tabs,t);}
        description=r.label("",13,muted,false);r.pad(description,4,7);root.addView(description,-1,-2);
        LinearLayout filters=r.box(false);root.addView(filters,-1,-2);
        languageButton=control("",this::chooseLanguage);r.flex(filters,languageButton);updateLanguage();
        filters.addView(new Space(r),r.dp(8),1);
        tuningButton=control("Voice settings",this::tuning);r.flex(filters,tuningButton);
        root.addView(new Space(r),1,r.dp(6));
        search=new EditText(r);search.setHint(Ui.s(R.string.ui_search_language_region_or_voice));search.setTextSize(15);
        search.setTypeface(r.regular);search.setSingleLine();search.setTextColor(ink);search.setHintTextColor(muted);
        search.setBackground(GlassUI.solid(r,surface,12));r.pad(search,14,12);
        root.addView(search,-1,-2);
        search.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){stop();list();}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        scroll=new ScrollView(r);rows=r.box(true);scroll.addView(rows,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        settings=r.label(Ui.s(R.string.ui_android_voice_settings),14,ink,true);settings.setGravity(Gravity.CENTER);
        r.pad(settings,8,12);root.addView(settings,-1,-2);
        settings.setOnClickListener(v->{
            r.checkingVoices=true;dismiss();
            try{r.startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}
            catch(ActivityNotFoundException e){r.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
        });
        use=r.chip("",this::apply);use.setTextColor(onAccent);use.setTextSize(16);r.pad(use,12,15);use.setSingleLine(false);use.setMaxLines(2);
        use.setBackground(GlassUI.ripple(r,GlassUI.solid(r,accent,14)));root.addView(use,-1,-2);
        tab(false);
        jobs=androidx.work.WorkManager.getInstance(r).getWorkInfosByTagLiveData(DownloadWork.TAG);
        jobObserver=infos->{
            if(!isShowing()||r.isDestroyed()||active!=null)return;
            ArrayList<String> states=new ArrayList<>();if(infos!=null)for(androidx.work.WorkInfo w:infos){String key=DownloadWork.label(w,DownloadWork.ITEM);if(key.startsWith("voice:"))states.add(key+":"+w.getState());}
            Collections.sort(states);String snapshot=states.toString();if(snapshot.equals(readinessSnapshot))return;readinessSnapshot=snapshot;
            int y=scroll.getScrollY();list();scroll.post(()->scroll.scrollTo(0,y));
        };
        jobs.observeForever(jobObserver);
    }
    private void tab(boolean phoneTab){
        stop();phone=phoneTab;updateLanguage();
        for(TextView t:new TextView[]{natural,installed,system}){
            boolean on=t==(phone?system:installedOnly?installed:natural);
            t.setBackground(GlassUI.ripple(r,GlassUI.solid(r,on?accent:surface,12)));t.setTextColor(on?onAccent:ink);t.setSelected(on);
        }
        description.setText(phone?"Voices installed on your phone":installedOnly?"Ready to use offline":"Standard voices · select or preview");
        tuningButton.setVisibility(phone?View.GONE:View.VISIBLE);
        settings.setVisibility(phone?View.VISIBLE:View.GONE);
        list();
    }
    private boolean matches(String value){
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        return value.toLowerCase(Locale.ROOT).contains(q);
    }
    private boolean local(int id){return VoicePacks.installed(r.getNoBackupFilesDir(),id);}
    private void list(){
        options.clear();rows.removeAllViews();scroll.scrollTo(0,0);
        if(!phone){
            String bookLanguage=Locale.forLanguageTag(n.language(n.id)).getLanguage();
            ArrayList<String> codes=new ArrayList<>(LanguagePack.codes());
            if(codes.remove(bookLanguage))codes.add(0,bookLanguage);
            for(String lang:codes){
                if(!languageMatches(lang))continue;
                int start=rows.getChildCount(),before=options.size();
                if("es".equals(lang)&&matches("Lola Spanish Español Pocket TTS native natural")&&(!installedOnly||local(230)))row("Lola","Pocket Spanish",230,null);
                if("en".equals(lang)||"es".equals(lang)){
                    for(int j=0;j<10;j++){
                        int id=("es".equals(lang)?210:200)+j;
                        if(matches(PremiumVoice.name(id)+" "+LanguagePack.nativeName(lang)+" Supertonic")&&(!installedOnly||local(id)))row((j<5?"F"+(j+1):"M"+(j-4)),"Supertonic",id,null);
                    }
                }
                for(int id:NaturalVoices.IDS){
                    if(!lang.equals(NaturalVoices.language(id))||installedOnly&&!local(id))continue;
                    Locale locale=Locale.forLanguageTag(NaturalVoices.locale(id));
                    String region=locale.getDisplayName(Ui.locale());
                    if(matches(Neural.name(id)+" "+region+" "+locale.getDisplayName(locale)+" Kokoro"))row(Neural.name(id),region+" · Kokoro",id,null);
                }
                for(int id:VoicePacks.IDS){
                    if(!lang.equals(id==103?"ro":"es")||installedOnly&&!local(id))continue;
                    if(matches(Neural.name(id)+" "+LanguagePack.nativeName(lang)+" Piper"))row(Neural.name(id),"Piper",id,null);
                }
                List<Catalog> sorted=new ArrayList<>(Catalog.packs.values());sorted.sort(Comparator.comparing(p->p.name));
                for(Catalog pack:sorted){
                    if(!lang.equals(pack.locale.getLanguage())||installedOnly&&!local(pack.base))continue;
                    String region=pack.locale.getDisplayName(Ui.locale());
                    if(!matches(region+" "+pack.locale.getDisplayName(pack.locale)+" "+pack.key+" "+pack.name+" Piper"))continue;
                    int id=Catalog.of(selected)==pack?selected:pack.base;
                    row(pack.count>1?(Catalog.of(selected)==pack?Neural.name(id):pack.name):Neural.name(id),region+(pack.count>1?" · "+pack.count+" voices":" · Piper"),id,null);
                }
                if(options.size()>before){
                    TextView h=r.label(LanguagePack.nativeName(lang)+(lang.equals(bookLanguage)?" · This book":""),13,accent,true);
                    r.pad(h,4,11);rows.addView(h,start,new LinearLayout.LayoutParams(-1,-2));
                }
            }
            if(options.isEmpty()){TextView empty=r.label("No matching voices. Try another language or choose All.",15,muted,false);r.pad(empty,6,24);rows.addView(empty);}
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
                if(!languageMatches(v.getLocale().getLanguage()))continue;
                String title=names.get(v.getName());
                String sub=v.getQuality()>=Voice.QUALITY_HIGH?Ui.s(R.string.ui_high_quality):Ui.s(R.string.ui_standard);
                if((title+" "+v.getName()+" "+sub).toLowerCase(Locale.ROOT).contains(q))
                    row(title,sub,-1,v);
            }
            if(options.isEmpty()){
                TextView empty=r.label(n.voices.isEmpty()?(n.error==null?Ui.s(R.string.ui_checking_installed_voices):n.error):Ui.s(R.string.ui_no_match_try_another_language_or_reg),15,muted,false);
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
        LinearLayout line=r.box(false);line.setGravity(Gravity.CENTER_VERTICAL);r.pad(line,8,7);line.setMinimumHeight(r.dp(65));
        rows.addView(line,-1,-2);
        View rule=new View(r);rule.setBackgroundColor(divider);rows.addView(rule,-1,r.dp(1));
        options.put(line,v==null?"#"+id:v.getName());
        LinearLayout words=r.box(true);r.pad(words,4,0);r.flex(line,words);
        TextView heading=r.label(name,16,ink,true);heading.setMaxLines(2);heading.setEllipsize(TextUtils.TruncateAt.END);words.addView(heading);
        String status=v!=null?"":ready?" · Offline":" · "+(VoicePacks.size(id)+999999)/1000000+" MB";
        TextView sub=r.label(detail+status,12,muted,false);sub.setMaxLines(2);words.addView(sub);
        TextView check=r.label("✓",18,accent,true);r.pad(check,3,0);line.addView(check);
        Runnable choose=()->{
            stop();selected=id;device=v;selection=v==null?Neural.name(id):name;paint();
        };
        line.setOnClickListener(b->{
            choose.run();
            if(ready && pack!=null && pack.count>1){
                speakers(pack,id);
            }
        });
        if(v==null)line.setOnLongClickListener(b->{
            String url=id==230?"https://kyutai-labs.github.io/pocket-tts/":PremiumVoice.is(id)?"https://k2-fsa.github.io/sherpa/onnx/tts/supertonic.html":pack==null?"https://github.com/Cuby2000/Folio#speech-and-privacy":pack.source()+"/tree/main";
            try{r.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
            catch(ActivityNotFoundException e){n.message(Ui.s(R.string.ui_no_browser_available));}
            return true;
        });
        if(!ready){
            Icons down=r.icon(line,"Download",48,surface,ink,()->{
                if(downloading>=0){n.message(Ui.s(R.string.ui_a_voice_is_downloading));return;}
                DownloadWork.voice(r,id);n.message("Voice download queued · Downloads");
            });
            down.setContentDescription(Ui.s(R.string.ui_download_216)+name);
        }
        if(!ready && (pack!=null || (id>=0 && id<100 && !legacyPreview(id))))return;
        Icons play=r.icon(line,"Play",48,0,ink,null);
        play.setContentDescription(Ui.s(R.string.ui_preview)+name);
        play.setOnClickListener(b->{
            if(active==play){stop();return;}
            choose.run();preview(play,id,v);
        });
    }
    private void paint(){
        String key=selected>=0?"#"+selected:device==null?"":device.getName();
        for(Map.Entry<View,String> item:options.entrySet()){
            LinearLayout row=(LinearLayout)item.getKey();
            boolean picked=item.getValue().equals(key);
            row.setBackground(GlassUI.solid(r,picked?selectedBg:bg,12));
            row.getChildAt(1).setVisibility(picked?View.VISIBLE:View.INVISIBLE);row.setSelected(picked);
        }
        boolean enabled=options.containsValue(key);
        use.setEnabled(enabled && downloading<0);use.setAlpha(enabled?1:.65f);
        boolean local=VoicePacks.installed(r.getNoBackupFilesDir(),selected);
        use.setText(downloading>=0?Ui.s(R.string.ui_downloading)+Neural.name(downloading)+" · "+percent+"%":
            !enabled?Ui.s(R.string.ui_select_a_voice):local?"Use "+selection:Ui.s(R.string.ui_download_use)+(VoicePacks.size(selected)+999999)/1000000+" MB");
    }
    private static boolean legacyPreview(int id){
        for(int old:Neural.IDS)if(old==id)return true;
        for(int old:VoicePacks.IDS)if(old==id)return true;
        return false;
    }
    private String sampleText(int id){
        String lang=id==230?"es":PremiumVoice.is(id)?PremiumVoice.lang(id):id>=10000?Catalog.of(id).locale.getLanguage():NaturalVoices.language(id);
        if(id==230||PremiumVoice.studio(id))return "La noche era tranquila. De pronto, oyó un ruido. ¿Estás ahí? ¡Qué alegría volver a verte! Al fin, sonrió y cerró los ojos.";
        if(lang.equals(n.language(n.id))&&!n.lines.isEmpty())return n.lines.get(n.pos);
        switch(lang){
            case "es":return "Cuando abrió la ventana, una brisa suave llenó la habitación. ¿Qué aventuras le esperaban hoy?";
            case "pt":return "Quando abriu a janela, uma brisa suave entrou no quarto. Que aventuras o esperavam hoje?";
            case "fr":return "Elle ouvrit la fenêtre. Une brise légère traversa la pièce. Que lui réservait cette journée ?";
            case "it":return "Aprì la finestra e una brezza leggera entrò nella stanza. Che cosa sarebbe successo oggi?";
            default:return "She opened the window and felt the gentle morning breeze. What adventures would today bring?";
        }
    }
    private void preview(Icons icon,int id,Voice voice){
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){n.message(Ui.s(R.string.ui_audio_in_use));return;}
        active=icon;icon.type="Pause";icon.invalidate();icon.setContentDescription(Ui.s(R.string.ui_stop_preview));
        if(id==230 || PremiumVoice.is(id) || id>=10000 || (id>=0&&id<100&&local(id))){
            String passage=(id==230||PremiumVoice.is(id)||id<100)?sampleText(id):(n.lines.isEmpty()?"Welcome to Folio.":n.lines.get(n.pos));
            if(!PremiumVoice.studio(id)&&passage.length()>200)passage=passage.substring(0,200);
            n.neural.speak(null,0,false,passage,null,id,n.speed,()->{},(index,timing,sample)->{},this::stop,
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
        active.type="Play";active.setContentDescription(Ui.s(R.string.ui_preview)+selection);active.invalidate();active=null;
    }
    private void apply(){
        stop();
        if(!VoicePacks.installed(r.getNoBackupFilesDir(),selected)){
            int id=selected;
            DownloadWork.voice(r,id);
            n.message("Voice download queued. You can close this screen and select the voice when it is ready.");
            dismiss();r.downloads();
            return;
        }
        if(selected<0){
            if(device==null || n.engine.setVoice(device)!=0){n.message(Ui.s(R.string.ui_choose_another_voice));return;}
            n.voice=device;n.ready=true;n.prefs.edit().putString("voice",device.getName()).apply();
            n.neural.close();
        }else if(!resume)n.neural.warm(selected);
        if(global){n.setDefaultSpeaker(selected);dismiss();if(resume)n.play();return;}
        n.speaker=selected;n.prefs.edit().putBoolean("cast.on."+n.id,false).putBoolean("voice.manual."+n.id,true).apply();n.saveSettings();
        dismiss();
        if(resume)n.play();
    }
    public void dismiss(){
        if(jobs!=null&&jobObserver!=null)jobs.removeObserver(jobObserver);
        stop();
        n.previewFinished=null;n.voicesUpdated=null;n.choosing=false;
        if(n.engine!=null && n.voice!=null)n.engine.setVoice(n.voice);
        super.dismiss();n.refresh();
    }
}
