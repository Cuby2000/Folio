package app.folio;

import android.app.Dialog;
import android.content.*;
import android.graphics.*;

import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.net.URL;
import static app.folio.Reader.*;

final class VoicePicker extends FolioScreen {
    private final Reader r;
    private final Narrator n;
    private final boolean resume;
    private boolean phone;
    private boolean installedOnly;
    private boolean lastKokoroReady, qwenPreparing;
    private String qwenLanguage;
    private String modelFilter="all",languageFilter="";
    private TextView modelButton,languageButton;
    private static final String[] MODELS={"all","qwen","kokoro","supertonic","pocket","piper"};
    private static final String[] MODEL_NAMES={"All models","Qwen","Kokoro","Supertonic","Pocket TTS","Piper"};
    private int downloading=-1,percent;private boolean deleting;
    private TextView installed;

    private int selected;
    private Voice device;
    private MediaPlayer sample;
    private final RecordedPreview recorded=new RecordedPreview();
    private boolean stockPreview;
    private CharSequence originalLabel;
    private Icons active;
    private ActivityPulse previewPulse;
    private TextView previewStatus;
    private volatile int previewSerial;
    private boolean previewLoading;
    private boolean playingCachedSample;
    private long previewBegan;
    private String previewEstimateKey;

    private TextView natural,system,use,description,settings;
    private LinearLayout rows;
    private ScrollView scroll;
    private EditText search;
    private String selection;
    private final Map<View,String> options=new LinkedHashMap<>();

    private boolean global;
    void searchFor(String query){installedOnly=false;modelFilter="all";languageFilter="";tab(false);search.setText(query);}
    VoicePicker(Reader r,Narrator n,boolean global){this(r,n);this.global=global;}
    VoicePicker(Reader r,Narrator n){
        super(r);
        this.r=r;this.n=n;
        resume=n.playing;
        selected=n.speaker;device=n.voice;
        qwenLanguage=Director.supports(n.studioLanguage())?n.studioLanguage():"en";
        selection=selected<0?Ui.s(R.string.ui_phone_voice):Neural.name(selected);
    }
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        n.choosing=true;n.pause();
        n.previewFinished=this::stop;
        n.voicesUpdated=()->{if(phone)list();};
        Window w=getWindow();
        w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(Themes.dark()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,10);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(10),i.right+r.dp(18),i.bottom+r.dp(10));return in;
        });
        setContentView(root);
        LinearLayout top=r.box(false);root.addView(top,-1,-2);
        TextView title=r.label(Ui.s(R.string.ui_voice_library),28,INK,true);title.setTypeface(r.display);r.flex(top,title);
        TextView cancel=r.label(Ui.s(R.string.ui_cancel),14,MUTED,true);r.pad(cancel,6,14);top.addView(cancel);
        cancel.setOnClickListener(v->dismiss());
        LinearLayout tabs=r.box(false);root.addView(tabs,-1,-2);
        natural=r.chip(Ui.s(R.string.ui_explore),()->{installedOnly=false;tab(false);});
        installed=r.chip(Ui.s(R.string.ui_downloaded),()->{installedOnly=true;tab(false);});
        system=r.chip(Ui.s(R.string.ui_phone),()->tab(true));
        for(TextView t:new TextView[]{natural,installed,system}){
            r.pad(t,2,10);r.flex(tabs,t);
        }
        description=r.label("",14,MUTED,false);r.pad(description,4,7);root.addView(description,-1,-2);
        VoiceSoundControls.add(r,n,root,this::stop,()->{});
        LinearLayout filterBar=r.box(false);root.addView(filterBar,-1,-2);
        modelButton=r.chip("",this::chooseModel);r.flex(filterBar,modelButton);filterBar.addView(new Space(r),r.dp(6),1);
        languageButton=r.chip("",this::chooseLanguage);r.flex(filterBar,languageButton);
        r.pad(modelButton,4,7);r.pad(languageButton,4,7);

        search=new EditText(r);search.setHint(Ui.s(R.string.ui_search_language_region_or_voice));search.setTextSize(15);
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
        LinearLayout feedback=r.box(false);feedback.setGravity(Gravity.CENTER_VERTICAL);root.addView(feedback,-1,-2);
        previewPulse=new ActivityPulse(r);feedback.addView(previewPulse,r.dp(34),r.dp(22));
        previewStatus=r.label("",13,MUTED,true);previewStatus.setVisibility(View.GONE);r.flex(feedback,previewStatus);
        settings=r.label(Ui.s(R.string.ui_android_voice_settings),14,INK,true);settings.setGravity(Gravity.CENTER);
        r.pad(settings,8,12);root.addView(settings,-1,-2);
        settings.setOnClickListener(v->{
            r.checkingVoices=true;dismiss();
            try{r.startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}
            catch(ActivityNotFoundException e){r.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
        });
        use=r.chip("",this::apply);use.setTextColor(Color.WHITE);use.setTextSize(16);r.pad(use,12,15);
        use.setBackground(r.round(INK,14));root.addView(use,-1,-2);
        tab(false);
    }
    private void tab(boolean phoneTab){
        stop();phone=phoneTab;
        for(TextView t:new TextView[]{natural,installed,system}){
            boolean on=t==(phone?system:installedOnly?installed:natural);
            t.setBackground(r.round(on?INK:PAPER,12));t.setTextColor(on?Color.WHITE:INK);t.setSelected(on);
        }
        description.setText(phone?"Browse installed device voices by language.":RecordedPreview.hint());
        modelButton.setVisibility(phone?View.GONE:View.VISIBLE);
        if(!languageFilter.isEmpty()&&!languages().contains(languageFilter))languageFilter="";
        settings.setVisibility(phone?View.VISIBLE:View.GONE);
        list();
    }
    private boolean matches(String value){
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        return value.toLowerCase(Locale.ROOT).contains(q);
    }
    private boolean local(int id){return VoicePacks.installed(r.getNoBackupFilesDir(),id);}
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused&&rows!=null&&search!=null&&!phone&&active==null&&local(3)!=lastKokoroReady){
            int y=scroll.getScrollY();list();scroll.post(()->scroll.scrollTo(0,y));
        }
    }
    private boolean model(String key){return modelFilter.equals("all")||modelFilter.equals(key);}
    private boolean language(String code){return languageFilter.isEmpty()||languageFilter.equals(code);}
    private String languageName(String code){return Locale.forLanguageTag(code).getDisplayLanguage(Ui.locale());}
    private String modelName(){for(int i=0;i<MODELS.length;i++)if(MODELS[i].equals(modelFilter))return MODEL_NAMES[i];return "All models";}
    private void heading(String title){TextView h=r.label(title,16,GlassUI.accent(),true);r.pad(h,4,12);rows.addView(h,-1,-2);}
    private SortedSet<String> languages(){
        SortedSet<String> codes=new TreeSet<>(Comparator.comparing((String c)->languageName(c),String.CASE_INSENSITIVE_ORDER).thenComparing(c->c));
        if(phone){for(Voice v:n.voices)codes.add(v.getLocale().getLanguage());}
        else{
            if(model("qwen")&&(!installedOnly||Studio.installed(r)))codes.addAll(Arrays.asList(Director.LANGUAGES));
            if(model("supertonic")){for(int id=200;id<220;id++)if(!installedOnly||local(id))codes.add(PremiumVoice.lang(id));}
            if(model("kokoro"))for(int id:NaturalVoices.IDS)if(!installedOnly||local(id))codes.add(NaturalVoices.language(id));
            if(model("pocket")&&(!installedOnly||local(230)))codes.add("es");
            if(model("piper")){
                for(int id:new int[]{101,100,102,103})if(!installedOnly||local(id))codes.add(id==103?"ro":"es");
                for(Catalog pack:Catalog.packs.values())if(!installedOnly||local(pack.base))codes.add(pack.locale.getLanguage());
            }
        }
        codes.remove("");return codes;
    }
    private void chooseModel(){
        stop();String[] labels=MODEL_NAMES.clone();
        new FolioSheet.Builder(r).setTitle("Voice model").setItems(labels,(d,i)->{modelFilter=MODELS[i];if(!languageFilter.isEmpty()&&!languages().contains(languageFilter))languageFilter="";list();}).show();
    }
    private void chooseLanguage(){
        stop();ArrayList<String> codes=new ArrayList<>();codes.add("");codes.addAll(languages());
        String[] names=new String[codes.size()];names[0]="All languages";
        for(int i=1;i<codes.size();i++){String code=codes.get(i);Locale loc=Locale.forLanguageTag(code);String name=languageName(code),nativeName=loc.getDisplayLanguage(loc);names[i]=name+(name.equalsIgnoreCase(nativeName)?"":" · "+nativeName);}
        new FolioSheet.Builder(r).setTitle("Voice language").setItems(names,(d,i)->{languageFilter=codes.get(i);if(Director.supports(languageFilter))qwenLanguage=languageFilter;list();}).show();
    }
    private void category(String key,String detail,String icon,boolean available){
        if(!available)return;
        int index=Arrays.asList(MODELS).indexOf(key);
        LinearLayout card=r.box(false);card.setGravity(Gravity.CENTER_VERTICAL);GlassUI.raised(r,card,17);r.pad(card,12,12);
        Icons glyph=new Icons(r,icon,GlassUI.accent());glyph.setFocusable(false);glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);card.addView(glyph,r.dp(32),r.dp(32));card.addView(new Space(r),r.dp(10),1);
        LinearLayout words=r.box(true);r.flex(card,words);words.addView(r.label(MODEL_NAMES[index],18,INK,true));words.addView(r.label(detail,13,MUTED,false));
        TextView arrow=r.label("›",26,MUTED,false);card.addView(arrow);
        card.setOnClickListener(v->{stop();modelFilter=key;list();});card.setContentDescription(MODEL_NAMES[index]+", "+detail);rows.addView(card,-1,-2);rows.addView(new Space(r),1,r.dp(7));
    }
    private boolean overview(){
        if(phone||!modelFilter.equals("all")||!search.getText().toString().trim().isEmpty()||!languageFilter.isEmpty())return false;
        heading("Voice models");
        category("qwen","9 voices · 10 languages · "+(Studio.installed(r)?"Ready offline":"Expressive narration"),"Person",!installedOnly||Studio.installed(r));
        category("kokoro",NaturalVoices.IDS.length+" voices · 7 languages · "+(local(3)?"Ready offline":"Shared model"),"Saved audio",!installedOnly||local(3));
        category("supertonic","20 voices · English and Spanish","Voice",!installedOnly||local(200)||local(210));
        category("pocket","Lola · Spanish","Person",!installedOnly||local(230));
        int collections=0;for(Catalog pack:Catalog.packs.values())if(!installedOnly||local(pack.base))collections++;
        for(int id:new int[]{101,100,102,103})if(!installedOnly||local(id))collections++;
        category("piper",collections+" voice collections · many languages","Book",collections>0);
        return true;
    }
    private void list(){
        lastKokoroReady=local(3);
        options.clear();rows.removeAllViews();scroll.scrollTo(0,0);
        modelButton.setText(modelName()+" ▾");languageButton.setText((languageFilter.isEmpty()?"All languages":languageName(languageFilter))+" ▾");
        if(overview()){paint();return;}
        if(!phone){
            boolean qwenShown=false;
            if(model("qwen")&&(languageFilter.isEmpty()||Director.supports(languageFilter))){
                if(!languageFilter.isEmpty())qwenLanguage=languageFilter;
                qwenShown=qwenVoicesSection();
            }
            if(model("kokoro"))kokoroSection();
            if(model("supertonic")){
                boolean heading=false;String bookLanguage=n.language(n.id);
                for(int pass=0;pass<2;pass++){
                    String lang=(pass==0&&"es".equals(bookLanguage)||pass==1&&!"es".equals(bookLanguage))?"es":"en";
                    if(!language(lang))continue;
                    boolean group=false;
                    for(int j=0;j<10;j++){
                        int id=("es".equals(lang)?210:200)+j;String region="es".equals(lang)?"Español · Spanish":"English";
                        if(matches(PremiumVoice.name(id)+" "+region+" Supertonic premium")&&(!installedOnly||local(id))){
                            if(!heading){heading("Supertonic");heading=true;}
                            if(!group){heading(languageName(lang));group=true;}
                            row(PremiumVoice.name(id),region+" · Included",id,null);
                        }
                    }
                }
            }
            if(model("pocket")&&language("es")&&matches("Lola Spanish Español Pocket TTS native natural")&&(!installedOnly||local(230))){
                heading("Pocket TTS");row("Lola","Español · Pocket TTS · Included",230,null);
            }
            if(model("piper")){
                boolean group=false;
                for(int id:new int[]{101,100,102,103}){
                    String region=id==103?Ui.s(R.string.ui_romanian_rom_n):Ui.s(R.string.ui_spanish_spain_espa_a);
                    if(language(id==103?"ro":"es")&&matches(Neural.name(id)+" "+region+" Piper")&&(!installedOnly||local(id))){
                        if(!group){heading("Piper");group=true;}row(Neural.name(id),region+" · Piper",id,null);
                    }
                }
                List<Catalog> sorted=new ArrayList<>(Catalog.packs.values());
                sorted.sort(Comparator.comparing(a->a.locale.getDisplayName(Ui.locale())+" "+a.name));
                String last="";
                for(Catalog a:sorted){
                    String region=a.locale.getDisplayName(Ui.locale());
                    if(!language(a.locale.getLanguage())||!matches(region+" "+a.locale.getDisplayName(a.locale)+" "+a.key+" "+a.name+" Piper Hugging Face"))continue;
                    if(installedOnly&&!local(a.base))continue;
                    if(!group){heading("Piper");group=true;}if(!region.equals(last)){heading(region);last=region;}
                    int id=Catalog.of(selected)==a?selected:a.base;
                    row(a.count>1&&!local(id)?a.name:Neural.name(id),region+(a.count>1?" · "+a.count+Ui.s(R.string.ui_speakers):""),id,null);
                }
            }
            if(options.isEmpty()&&!qwenShown&&rows.getChildCount()==0){
                TextView empty=r.label(installedOnly?"No downloaded voices match these filters.":"No voices match these filters.",15,MUTED,false );r.pad(empty,6,24);rows.addView(empty);
                rows.addView(r.actionButton("Clear filters",()->{modelFilter="all";languageFilter="";search.setText("");list();},false),-1,-2);
            }
        }else{
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            Map<String,Integer> count=new HashMap<>();
            List<Voice> sorted=new ArrayList<>(n.voices);
            sorted.sort(Comparator.comparing((Voice v)->v.getLocale().getDisplayName(Ui.locale())).thenComparing(Voice::getName));
            String last="";
            for(Voice v:sorted){
                String locale=v.getLocale().getDisplayName(Ui.locale());int index=count.getOrDefault(locale,0)+1;count.put(locale,index);
                String title=locale+" · "+index;
                String sub=v.getQuality()>=Voice.QUALITY_HIGH?Ui.s(R.string.ui_high_quality):Ui.s(R.string.ui_standard);
                if(language(v.getLocale().getLanguage())&&(title+" "+v.getName()+" "+sub).toLowerCase(Locale.ROOT).contains(q)){
                    if(!locale.equals(last)){heading(locale);last=locale;}row(title,sub,-1,v);
                }
            }
            if(options.isEmpty()){TextView empty=r.label(n.voices.isEmpty()?(n.error==null?Ui.s(R.string.ui_checking_installed_voices):n.error):"No device voices match these filters.",15,MUTED,false);r.pad(empty,8,22);rows.addView(empty);}
        }
        paint();
    }
    private boolean qwenVoicesSection(){
        boolean ready=Studio.installed(r);
        if(installedOnly&&!ready)return false;
        List<Integer> voices=new ArrayList<>();
        for(int ref:ModelVoices.options(ModelVoices.QWEN,qwenLanguage))
            if(matches(ModelVoices.label(ref)+" Qwen Ultra Natural "+Director.languageList()))voices.add(ref);
        if(voices.isEmpty())return false;
        LinearLayout card=r.box(true);r.pad(card,12,12);GlassUI.raised(r,card,18);rows.addView(card,-1,-2);
        card.addView(r.label("Qwen · Ultra Natural voices",20,INK,true));
        card.addView(r.label((voices.size()==9?"9 voices":voices.size()+" of 9 voices")+" · "+(ready?"Ready offline":Studio.bundled(r)?"Included · prepare once":"Shared model · 1.57 GB download"),13,MUTED,false));
        if(languageFilter.isEmpty())card.addView(r.actionButton("Sample language · "+Director.languageName(qwenLanguage)+" ▾",()->{
            String[] labels=Arrays.stream(Director.LANGUAGES).map(Director::languageName).toArray(String[]::new);
            new FolioSheet.Builder(r).setTitle("Qwen preview language").setItems(labels,(d,i)->{stop();qwenLanguage=Director.LANGUAGES[i];list();}).show();
        },false),-1,-2);
        if(!global&&n.archive==null&&Director.supports(n.studioLanguage())){
            LinearLayout modes=r.box(false);card.addView(modes,-1,-2);
            r.flex(modes,r.actionButton("Single narrator",()->{dismiss();r.chooseQwenMode(true,r::characterVoices);},true));modes.addView(new Space(r),r.dp(6),1);
            r.flex(modes,r.actionButton("Character voices",()->{dismiss();r.chooseQwenMode(false,r::characterVoices);},false));
        }
        if(Studio.preparedBytes(r)>0)card.addView(r.chip("Remove shared model",()->removeVoice(-2,VoiceStorage.NAME)),-1,-2);
        if(!ready)card.addView(r.actionButton(qwenPreparing?"Preparing Qwen…":"Prepare Qwen model",this::prepareQwenVoices,false),-1,-2);
        for(int ref:voices){
            LinearLayout line=r.box(false);line.setGravity(Gravity.CENTER_VERTICAL);r.pad(line,8,10);rows.addView(line,-1,-2);
            LinearLayout words=r.box(true);r.flex(line,words);String name=ModelVoices.name(ref);
            words.addView(r.label(name,17,INK,true));words.addView(r.label(ModelVoices.gender(ref)+" · Qwen · "+Director.languageName(qwenLanguage),13,MUTED,false));
            if(!global&&n.archive==null&&Director.supports(n.studioLanguage())){
                TextView select=r.chip("Use",()->{
                    if(n.rendering()||n.making){n.message("Stop generation before switching voices.");return;}
                    stop();dismiss();r.chooseQwenMode(true,()->n.assignQwenVoice("Narrator",ref));
                });r.pad(select,5,5);line.addView(select);
            }
            Icons play=r.icon(line,"Play",48,0,INK,null);play.setContentDescription("Preview "+name+" (Qwen)");
            Runnable live=()->{
                stop();
                if(n.rendering()){n.message("Pause book generation before previewing.");return;}
                previewQwen(play,ref);
            };
            play.setOnClickListener(v->{
                if(active==play){stop();return;}
                stop();
                String path=RecordedPreview.forVoice(ref,qwenLanguage);
                if(RecordedPreview.useRecording(n.neural.smoothing(null),path))
                    previewRecording(play,path,name+" · Qwen",live);
                else live.run();
            });
            play.setOnLongClickListener(v->{live.run();return true;});
            View rule=new View(r);rule.setBackgroundColor(MINT);rows.addView(rule,-1,r.dp(1));
        }
        return true;
    }
    private void prepareQwenVoices(){
        if(qwenPreparing||Studio.installed(r))return;
        if(n.rendering()||n.castDownloading){n.message("Wait for current model activity to finish.");return;}
        new FolioSheet.Builder(r).setTitle("Prepare Qwen voices?")
            .setMessage("Allow at least 1.8 GB of free storage. All nine Qwen voices share a model; no book settings will change.")
            .setPositiveButton("Prepare",(d,i)->{
                stop();qwenPreparing=true;n.castDownloading=true;list();feedback("Preparing Qwen model…",true);
                new Thread(()->{
                    try{
                        Studio.install(r.getApplicationContext(),pct->n.main.post(()->{if(isShowing())feedback("Preparing Qwen · "+pct+"%",true);}));
                        n.main.post(()->{qwenPreparing=false;n.castDownloading=false;if(isShowing()){list();feedback("Qwen ready. Tap Play to preview.",false);}n.refresh();});
                    }catch(Exception|LinkageError e){n.main.post(()->{qwenPreparing=false;n.castDownloading=false;if(isShowing()){list();feedback("Qwen preparation failed · "+VoiceStorage.display(e.getMessage()),false);}n.refresh();});}
                },"Qwen library model preparation").start();
            }).setNegativeButton("Cancel",null).show();
    }
    private void previewQwen(Icons icon,int ref){
        String lang=qwenLanguage;String passage=VoiceSampleText.forLanguage(lang);
        if(passage==null)passage=ModelVoices.sample(lang);
        if(passage.length()>180){int end=passage.lastIndexOf('.',180);passage=passage.substring(0,end>40?end+1:180);}
        Cast.Part part=ModelVoices.withRef(new Cast.Part(passage,"Narrator",ModelVoices.raw(ref),1f,1f),ref,lang);
        List<Cast.Part> parts=Collections.singletonList(part);
        if(!Studio.installed(r)&&!n.neural.hasCastPreview(parts)){prepareQwenVoices();return;}
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){n.message("Audio is in use.");return;}
        active=icon;int request=++previewSerial;previewLoading=true;playingCachedSample=false;icon.type="Pause";icon.invalidate();
        icon.setContentDescription("Loading Qwen sample · tap to cancel");
        previewBegan=android.os.SystemClock.elapsedRealtime();previewEstimateKey="preview.time.qwen."+ref+"."+lang;
        final String voiceName=ModelVoices.name(ref)+" · Qwen";feedback("Preparing "+voiceName+" · "+RemainingTime.format(n.prefs.getLong(previewEstimateKey,-1)),true);
        n.neural.demo(parts,false,(index,hit)->{
            if(request==previewSerial&&active!=null&&!n.neural.waiting){playingCachedSample=hit;previewPlaying(request);feedback((hit?"Playing saved sample · ":"Playing · ")+voiceName,false);}
        },()->{if(request==previewSerial)stop();},()->{if(request==previewSerial)previewFailed("Qwen sample failed · retry");});
    }
    private void kokoroSection(){
        ArrayList<Integer> voices=new ArrayList<>();
        for(int id:NaturalVoices.IDS){
            Locale loc=Locale.forLanguageTag(NaturalVoices.locale(id));
            String region=loc.getDisplayName(Ui.locale());
            if(language(loc.getLanguage())&&matches(Neural.name(id)+" "+region+" "+loc.getDisplayName(loc)+" "+loc.toLanguageTag()+" "+NaturalVoices.gender(id)+" Kokoro")&&(!installedOnly||local(id)))voices.add(id);
        }
        if(voices.isEmpty())return;
        boolean ready=local(3);
        LinearLayout card=r.box(true);r.pad(card,12,12);GlassUI.raised(r,card,18);rows.addView(card,-1,-2);
        card.addView(r.label("Kokoro · multilingual voices",20,INK,true));
        card.addView(r.label(NaturalVoices.IDS.length+" voices · English, Spanish, French, Hindi, Italian, Portuguese and Mandarin Chinese · "+(ready?"Shared model ready offline":"One 88 MB download unlocks all voices"),13,MUTED,false));
        if(!ready)card.addView(r.actionButton("Download shared Kokoro model",()->{DownloadWork.voice(r,3);r.downloads();},false),-1,-2);
        String language=n.language(n.id);
        voices.sort(Comparator.comparingInt((Integer id)->NaturalVoices.language(id).equals(language)?0:1).thenComparing(NaturalVoices::locale));
        String last="";
        for(int id:voices){
            Locale loc=Locale.forLanguageTag(NaturalVoices.locale(id));
            String region=loc.getDisplayName(Ui.locale());
            if(!loc.toLanguageTag().equals(last)){TextView heading=r.label(region,15,GlassUI.accent(),true);r.pad(heading,4,12);rows.addView(heading);last=loc.toLanguageTag();}
            row(Neural.name(id),NaturalVoices.gender(id)+" · "+region+" · Kokoro",id,null);
        }
    }
    void removeVoice(int id,String name){
        if(n.rendering()||n.making||n.castDownloading||downloading>=0||deleting){n.message("Stop generation or voice downloads before deleting a model.");return;}
        long bytes=id==-2?Studio.preparedBytes(r):VoiceStorage.bytes(r,id);
        String note=id==-2||id==230||PremiumVoice.is(id)?"The included model remains in the APK and can be prepared again offline.":"All voices sharing this downloaded model will need to be downloaded again.";
        new FolioSheet.Builder(r).setTitle("Delete voice files?").setMessage(name+" · "+Reader.mb(bytes)+"\n"+note+"\nPreviously saved audio and books will not be deleted.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,i)->{
                if(n.rendering()||n.making||n.castDownloading||downloading>=0||deleting)return;
                stop();n.pause();deleting=true;use.setEnabled(false);
                if(id>=0)Ui.prefs().edit().putBoolean("autoVoiceSkip."+DownloadWork.voiceKey(id),true).apply();
                n.neural.removeVoice(id,error->{deleting=false;if(error!=null)n.message(error);else{
                    if(id==-2&&n.studio())n.useStudio(false,false);
                    n.message("Voice files removed. Saved audio kept.");
                }if(isShowing())list();});
            }).show();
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
        LinearLayout line=r.box(false);r.pad(line,8,10);
        rows.addView(line,-1,-2);
        View rule=new View(r);rule.setBackgroundColor(MINT);rows.addView(rule,-1,r.dp(1));
        options.put(line,v==null?"#"+id:v.getName());
        LinearLayout words=r.box(true);r.pad(words,4,0);r.flex(line,words);
        TextView heading=r.label(name,17,INK,true);words.addView(heading);
        String source=id==230||PremiumVoice.is(id)?"Included in app":id<100?"Shared Kokoro model":pack==null?"GitHub":"Hugging Face";
        words.addView(r.label(detail,13,MUTED,false));
        if(v==null)words.addView(r.label((ready?Ui.s(R.string.ui_on_device_210):(VoicePacks.size(id)+999999)/1000000+" MB")+"  ·  "+source,12,MUTED,false));
        TextView check=r.label("✓",18,INK,true);r.pad(check,3,0);line.addView(check);
        Runnable choose=()->{
            stop();selected=id;device=v;selection=name;paint();
        };
        line.setOnClickListener(b->{
            choose.run();
            if(pack!=null && pack.count>1){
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
            Icons down=r.icon(line,"Download",48,MINT,INK,()->{
                if(downloading>=0){n.message(Ui.s(R.string.ui_a_voice_is_downloading));return;}
                choose.run();apply();
            });
            down.setContentDescription(Ui.s(R.string.ui_download_216)+name);
        }
        if(v==null&&VoiceStorage.hasCopy(r,id)){TextView remove=r.chip("Delete",()->removeVoice(id,name));r.pad(remove,5,5);line.addView(remove);}
        else if(v!=null){TextView manage=r.chip("Manage",()->settings.performClick());r.pad(manage,5,5);line.addView(manage);}
        Icons play=r.icon(line,"Play",48,0,INK,null);
        play.setContentDescription(Ui.s(R.string.ui_preview)+name);
        play.setOnClickListener(b->{
            if(active==play){stop();return;}
            choose.run();
            String path=v==null?RecordedPreview.standard(id):null;
            if(RecordedPreview.useRecording(n.neural.smoothing(null),path))
                previewRecording(play,path,name,()->preview(play,id,v,true));
            else preview(play,id,v,n.neural.smoothing(null)==0);
        });
        if(v==null&&(RecordedPreview.standard(id)!=null||ready))
            play.setOnLongClickListener(b->{choose.run();preview(play,id,null,false);return true;});
    }
    private void paint(){
        String key=selected>=0?"#"+selected:device==null?"":device.getName();
        for(Map.Entry<View,String> item:options.entrySet()){
            LinearLayout row=(LinearLayout)item.getKey();
            boolean picked=item.getValue().equals(key);
            row.setBackgroundColor(picked?GlassUI.tint():PAPER);
            row.getChildAt(1).setVisibility(picked?View.VISIBLE:View.INVISIBLE);row.setSelected(picked);
        }
        boolean enabled=options.containsValue(key);
        use.setEnabled(enabled && downloading<0&&!deleting);use.setAlpha(enabled?1:.65f);use.setVisibility(enabled||downloading>=0||deleting?View.VISIBLE:View.GONE);
        boolean local=VoicePacks.installed(r.getNoBackupFilesDir(),selected);
        use.setText(downloading>=0?Ui.s(R.string.ui_downloading)+Neural.name(downloading)+" · "+percent+"%":
            !enabled?Ui.s(R.string.ui_select_a_voice):local?Ui.s(R.string.ui_use)+selection:Ui.s(R.string.ui_download_use)+(VoicePacks.size(selected)+999999)/1000000+" MB");
    }
    private void previewRecording(Icons icon,String path,String name,Runnable fallback){
        if(path==null){fallback.run();return;}
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            n.message(Ui.s(R.string.ui_audio_in_use));return;
        }
        active=icon;
        originalLabel=icon.getContentDescription();
        stockPreview=true;
        int request=++previewSerial;
        icon.type="Pause";icon.invalidate();
        icon.setContentDescription(Ui.s(R.string.ui_stop_preview)+" "+name);
        Runnable retry=()->{
            if(request!=previewSerial)return;
            stop();
            if(isShowing())fallback.run();
        };
        boolean opened=recorded.play(r,path,()->{
            if(request==previewSerial)feedback(RecordedPreview.playing()+" · "+name,false);
        },()->{if(request==previewSerial)stop();},retry);
        if(!opened)retry.run();
    }
    private String sampleText(int id){
        String lang=id==230?"es":PremiumVoice.is(id)?PremiumVoice.lang(id):id>=10000?Catalog.of(id).locale.getLanguage():id==103?"ro":id>=100?"es":NaturalVoices.language(id);
        if(id==230||PremiumVoice.studio(id))return "La noche era tranquila. De pronto, oyó un ruido. ¿Estás ahí? ¡Qué alegría volver a verte! Al fin, sonrió y cerró los ojos.";
        String passage=VoiceSampleText.forLanguage(lang);
        return passage==null?VoiceSampleText.forLanguage("en"):passage;
    }
    private void preview(Icons icon,int id,Voice voice,boolean preferRecording){
        if(deleting)return;
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){n.message(Ui.s(R.string.ui_audio_in_use));return;}
        active=icon;int request=++previewSerial;previewLoading=true;playingCachedSample=false;icon.type="Pause";icon.invalidate();icon.setContentDescription("Loading preview · tap to cancel");
        previewBegan=android.os.SystemClock.elapsedRealtime();previewEstimateKey="preview.time."+id+"."+(voice==null?"local":"phone");
        long learned=n.prefs.getLong(previewEstimateKey,-1);feedback("Preparing voice · "+selection+" · "+RemainingTime.format(learned),true);
        n.main.postDelayed(()->{if(request==previewSerial&&previewLoading&&active!=null)feedback("Still preparing "+selection+" · "+(learned>12000?RemainingTime.format(learned-12000):"Estimating time…")+" · tap Pause to cancel",true);},12000);
        java.util.function.Consumer<Boolean> playing=hit->{
            if(request==previewSerial&&active!=null){playingCachedSample=hit;previewPlaying(request);}
        };
        Runnable done=()->{if(request==previewSerial)stop();};
        Runnable failed=()->{if(request==previewSerial)previewFailed(Ui.s(R.string.ui_could_not_preview_this_voice));};
        if(voice!=null){
            if(n.engine==null){failed.run();return;}
            String code=voice.getLocale().getLanguage();
            String passage=VoiceSampleText.forLanguage(code);
            if(passage==null)passage=code.equals(n.language(n.id))&&!n.lines.isEmpty()?n.lines.get(n.pos):"Hello, welcome to Folio.";
            if(passage.length()>200)passage=passage.substring(0,200);
            n.neural.previewPhone(passage,n.engine.getDefaultEngine(),voice.getName(),voice.getLocale().toLanguageTag(),n.speed,playing,done,failed);
            return;
        }
        if(id<0){failed.run();return;}
        String passage=sampleText(id);
        if(!PremiumVoice.studio(id)&&passage.length()>200)passage=passage.substring(0,200);
        if(preferRecording&&Catalog.of(id)!=null&&local(id)){
            // A pack may have been installed after its sample was cached. Reuse it
            // without making a new network request for an installed voice.
            new Thread(()->{
                File clip=VoicePreviewCache.cached(previewDirectory(),id);
                n.main.post(()->{
                    if(request!=previewSerial||active!=icon||!isShowing())return;
                    if(clip!=null)playCached(clip,id,request,true);
                    else{stop();preview(icon,id,null,false);}
                });
            },"Folio cached Piper sample").start();
            return;
        }
        if(!local(id)&&!n.neural.hasNarratorPreview(id,passage,n.speed)){previewUndownloaded(id,request);return;}
        n.neural.preview(passage,id,n.speed,playing,done,()->{
            if(request!=previewSerial)return;
            if(!local(id))previewUndownloaded(id,request);else failed.run();
        });
    }
    private File previewDirectory(){return new File(r.getNoBackupFilesDir(),"voice-preview-cache");}
    private void previewUndownloaded(int id,int request){
        File root=previewDirectory();
        new Thread(()->{
            File cached=VoicePreviewCache.cached(root,id);
            try{
                final boolean hit=cached!=null;
                if(cached==null){
                    String asset=id<100?"previews/kokoro/"+id+".mp3":"previews/"+id+".mp3";
                    InputStream bundled=null;
                    try{bundled=r.getApplicationContext().getAssets().open(asset);}catch(IOException missing){}
                    if(bundled!=null){
                        try(InputStream in=bundled){cached=VoicePreviewCache.save(root,id,in,()->request!=previewSerial);}
                    }else{
                        Catalog pack=Catalog.of(id);
                        if(pack==null)throw new IOException("Sample not included for this voice");
                        String[] parts=pack.key.split("-");
                        String path=pack.locale.getLanguage()+"/"+parts[0]+"/"+parts[1]+"/"+parts[2]+"/samples/speaker_"+(id-pack.base)+".mp3";
                        cached=VoicePreviewCache.fetch(root,id,new URL("https://huggingface.co/rhasspy/piper-voices/resolve/main/"+path),()->request!=previewSerial);
                    }
                }
                File file=cached;
                n.main.post(()->{if(request==previewSerial&&active!=null&&isShowing())playCached(file,id,request,hit);});
            }catch(Exception error){n.main.post(()->{if(request==previewSerial&&active!=null)previewFailed("Voice sample unavailable. Check your connection and retry.");});}
        },"Folio voice sample").start();
    }
    private void playCached(File file,int id,int request,boolean hit){
        if(n.neural.smoothing(null)!=0){
            n.neural.previewSampleFile(file,id,"",n.speed,processedHit->{if(request==previewSerial){playingCachedSample=hit&&processedHit;previewPlaying(request);}},()->{if(request==previewSerial)stop();},()->{if(request==previewSerial)previewFailed("Styled sample unavailable · retry");});
            return;
        }
        try{
            playingCachedSample=hit;
            sample=new MediaPlayer();
            sample.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            sample.setDataSource(file.getAbsolutePath());
            sample.setOnCompletionListener(p->{if(sample==p)stop();});
            sample.setOnErrorListener((p,a,b)->{if(sample==p){file.delete();previewFailed("Sample could not be played. Tap again to retry.");}return true;});
            sample.setOnPreparedListener(p->{if(sample==p&&request==previewSerial){try{p.start();previewPlaying(request);}catch(RuntimeException e){previewFailed("Sample could not be played.");}}});
            sample.prepareAsync();
        }catch(Exception e){file.delete();previewFailed("Sample could not be played. Tap again to retry.");}
    }
    private void feedback(String text,boolean loading){if(previewStatus==null)return;previewStatus.setText(text);previewStatus.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);previewPulse.active(loading);}
    private void previewPlaying(int request){if(request!=previewSerial||active==null)return;previewLoading=false;long measured=android.os.SystemClock.elapsedRealtime()-previewBegan;long previous=n.prefs.getLong(previewEstimateKey,measured);n.prefs.edit().putLong(previewEstimateKey,(previous*3+measured)/4).apply();active.setContentDescription(Ui.s(R.string.ui_stop_preview));feedback((playingCachedSample?"Playing saved sample · ":"Playing · ")+selection,false);}
    private void previewFailed(String message){stop();feedback(message,false);}
    private void stop(){
        previewSerial++;previewLoading=false;n.previewStarted=null;n.previewError=null;feedback("",false);
        if(active==null)return;
        recorded.stop();
        if(!stockPreview)n.neural.stop();
        stockPreview=false;
        if(sample!=null){sample.release();sample=null;}
        if(n.previewToken!=null){n.previewToken=null;n.engine.stop();}
        n.audio.abandonAudioFocusRequest(n.focus);
        active.type="Play";active.setContentDescription(originalLabel!=null?originalLabel:Ui.s(R.string.ui_preview)+selection);originalLabel=null;active.invalidate();active=null;
    }
    private void apply(){
        if(deleting)return;
        stop();
        if(!VoicePacks.installed(r.getNoBackupFilesDir(),selected)){
            int id=selected;
            downloading=id;percent=0;paint();feedback("Downloading voice · 0% · Estimating time…",true);
            RemainingTime eta=new RemainingTime();eta.progress(android.os.SystemClock.elapsedRealtime(),0);
            new Thread(()->{
                try{
                    VoicePacks.download(r.getNoBackupFilesDir(),id,p->n.main.post(()->{
                        if(isShowing() && downloading==id){percent=p;use.setText(Ui.s(R.string.ui_downloading)+Neural.name(id)+" · "+p+"%");eta.progress(android.os.SystemClock.elapsedRealtime(),p);feedback("Downloading voice · "+p+"% · "+eta.label(100-p),true);}
                    }));
                    n.main.post(()->{
                        downloading=-1;feedback("",false);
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
                        downloading=-1;feedback("Voice download failed · retry available",false);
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
        if(global){n.setDefaultSpeaker(selected);dismiss();if(resume)n.play();return;}
        n.speaker=selected;n.prefs.edit().remove("cast.model."+n.id).putBoolean("cast.on."+n.id,false).putBoolean("voice.manual."+n.id,true).apply();n.saveSettings();
        dismiss();
        if(resume)n.play();
    }
    public void dismiss(){
        if(deleting){n.message("Removing voice files…");return;}
        stop();
        n.previewFinished=null;n.voicesUpdated=null;n.choosing=false;
        if(n.engine!=null && n.voice!=null)n.engine.setVoice(n.voice);
        super.dismiss();n.refresh();
    }
}
