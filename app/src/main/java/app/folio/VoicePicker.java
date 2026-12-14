package app.folio;

import android.app.Dialog;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

final class VoicePicker extends Dialog {
    private final Reader r;
    private final Narrator n;
    private final boolean resume;
    private boolean phone;
    private int language,downloading=-1,percent;
    private LinearLayout languages;
    private final String[] labels={"English","Español","Română"};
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

    VoicePicker(Reader r,Narrator n){
        super(r,android.R.style.Theme_Material_Light_NoActionBar);
        this.r=r;this.n=n;
        resume=n.playing;
        selected=n.speaker;device=n.voice;
        language=selected==103?2:selected>=100?1:0;
        if(selected<0 && "es".equals(n.language(n.id)))language=1;
        if(selected<0 && "ro".equals(n.language(n.id)))language=2;
        selection=selected<0?"Phone voice":Neural.name(selected);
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
        TextView title=r.label("Choose a voice",25,INK,true);title.setTypeface(Typeface.SERIF,1);r.flex(top,title);
        TextView cancel=r.label("Cancel",14,MUTED,true);r.pad(cancel,6,14);top.addView(cancel);
        cancel.setOnClickListener(v->dismiss());
        LinearLayout tabs=r.box(false);tabs.setBackground(r.round(MINT,28));r.pad(tabs,4,4);
        root.addView(tabs,-1,-2);
        natural=r.chip("Natural · 12",()->tab(false));r.flex(tabs,natural);
        system=r.chip("Phone voices",()->tab(true));r.flex(tabs,system);
        languages=r.box(false);
        for(int i=0;i<labels.length;i++){
            int index=i;
            TextView t=r.chip(labels[i],()->{language=index;tab(false);});
            r.pad(t,2,11);r.flex(languages,t);
        }
        root.addView(languages,-1,-2);
        description=r.label("",14,MUTED,false);r.pad(description,4,12);root.addView(description,-1,-2);
        search=new EditText(r);search.setHint("Search language, region or voice");search.setTextSize(15);
        search.setSingleLine();search.setTextColor(INK);search.setHintTextColor(MUTED);
        search.setBackground(r.round(0xfff3f1e9,14));r.pad(search,14,12);
        root.addView(search,-1,-2);
        search.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){stop();list();}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        scroll=new ScrollView(r);rows=r.box(true);scroll.addView(rows,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        settings=r.label("Android voice settings",14,INK,true);settings.setGravity(Gravity.CENTER);
        r.pad(settings,8,12);root.addView(settings,-1,-2);
        settings.setOnClickListener(v->{
            r.checkingVoices=true;dismiss();
            try{r.startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}
            catch(ActivityNotFoundException e){r.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
        });
        use=r.chip("",this::apply);use.setTextColor(Color.WHITE);use.setTextSize(16);r.pad(use,12,15);
        use.setBackground(r.round(INK,30));root.addView(use,-1,-2);
        tab(false);
    }
    private void tab(boolean phoneTab){
        stop();phone=phoneTab;
        natural.setBackground(r.round(phone?MINT:INK,24));natural.setTextColor(phone?INK:Color.WHITE);
        system.setBackground(r.round(phone?INK:MINT,24));system.setTextColor(phone?Color.WHITE:INK);
        languages.setVisibility(phone?View.GONE:View.VISIBLE);
        for(int i=0;i<labels.length;i++){
            TextView chip=(TextView)languages.getChildAt(i);
            chip.setBackground(r.round(i==language?0xffffdfbc:PAPER,22));
            chip.setSelected(i==language);
        }
        description.setText(phone?"Search installed offline voices. Tap play to hear the current sentence.":
            language==0?"English · Preview voices before using the shared offline pack.":language==1?
            "Spanish from Spain · Preview first. Luna and Sol share one offline download.":
            "Romanian · Preview Mihai before downloading for offline listening.");
        settings.setVisibility(phone?View.VISIBLE:View.GONE);
        search.setVisibility(settings.getVisibility());
        if(!phone){
            search.clearFocus();
            r.getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(),0);
        }
        list();
    }
    private void list(){
        options.clear();rows.removeAllViews();scroll.scrollTo(0,0);
        if(!phone){
            if(language!=0){
                for(int id:VoicePacks.IDS){
                    if((id==103)!=(language==2))continue;
                    String region=id==103?"România":"España";
                    String status=VoicePacks.installed(r.getNoBackupFilesDir(),id)?"On device":(VoicePacks.size(id)+999999)/1000000+" MB";
                    row(Neural.name(id),region+" · "+(id==101?"Female":"Male")+" · "+status,id,null);
                }
            }else for(int id:Neural.IDS){
                boolean female=id<11 || (id>=20 && id<24);
                row(Neural.name(id),(id<20?"American":"British")+" English  ·  "+(female?"Female":"Male"),id,null);
            }
        }else{
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            Map<String,Integer> count=new HashMap<>();
            List<Voice> sorted=new ArrayList<>(n.voices);
            sorted.sort(Comparator.comparing((Voice v)->v.getLocale().getDisplayName()).thenComparing(Voice::getName));
            Map<String,String> names=new HashMap<>();
            for(Voice v:sorted){
                String locale=v.getLocale().getDisplayName();
                int index=count.getOrDefault(locale,0)+1;count.put(locale,index);
                names.put(v.getName(),locale+" · "+index);
            }
            for(Voice v:n.voices){
                String title=names.get(v.getName());
                String sub=v.getQuality()>=Voice.QUALITY_HIGH?"High quality":"Standard";
                if((title+" "+v.getName()+" "+sub).toLowerCase(Locale.ROOT).contains(q))
                    row(title,sub,-1,v);
            }
            if(options.isEmpty()){
                TextView empty=r.label(n.voices.isEmpty()?(n.error==null?"Checking installed voices…":n.error):"No match. Try another language or region.",15,MUTED,false);
                r.pad(empty,8,22);rows.addView(empty);
            }
        }
        paint();
    }
    private void row(String name,String detail,int id,Voice v){
        LinearLayout line=r.box(false);r.pad(line,12,10);
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
        layout.setMargins(0,r.dp(4),0,r.dp(4));rows.addView(line,layout);
        options.put(line,v==null?"#"+id:v.getName());
        LinearLayout words=r.box(true);r.pad(words,4,0);r.flex(line,words);
        words.addView(r.label(name,17,INK,true));words.addView(r.label(detail,13,MUTED,false));
        TextView check=r.label("✓",20,INK,true);r.pad(check,8,0);line.addView(check);
        Icons play=r.icon(line,"Play",48,0xffffd9b6,INK,null);
        play.setContentDescription("Preview "+name);
        Runnable choose=()->{
            stop();selected=id;device=v;selection=name;paint();
        };
        line.setOnClickListener(b->choose.run());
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
            GradientDrawable card=r.round(picked?MINT:Color.WHITE,18);
            card.setStroke(r.dp(picked?2:1),picked?INK:0xffe7e4da);row.setBackground(card);
            row.getChildAt(1).setVisibility(picked?View.VISIBLE:View.INVISIBLE);row.setSelected(picked);
        }
        boolean enabled=options.containsValue(key);
        use.setEnabled(enabled && downloading<0);use.setAlpha(enabled?1:.65f);
        boolean local=VoicePacks.installed(r.getNoBackupFilesDir(),selected);
        use.setText(downloading>=0?"Downloading "+Neural.name(downloading)+" · "+percent+"%":
            !enabled?"Select a voice":local?"Use "+selection:"Download & use · "+(VoicePacks.size(selected)+999999)/1000000+" MB");
    }
    private void preview(Icons icon,int id,Voice voice){
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){n.message("Audio in use");return;}
        active=icon;icon.type="Pause";icon.invalidate();icon.setContentDescription("Stop preview");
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
            }catch(Exception e){stop();n.message("Preview unavailable");return;}
        }
        n.previewToken="preview"+System.nanoTime();
        String passage=n.lines.isEmpty()?"Hello, welcome to Folio.":n.lines.get(n.pos);
        n.engine.setSpeechRate(n.speed);
        if(n.engine.setVoice(voice)!=0 || n.engine.speak(passage,TextToSpeech.QUEUE_FLUSH,null,n.previewToken)!=0){
            stop();n.message("Preview unavailable");
        }
    }
    private void stop(){
        if(active==null)return;
        if(sample!=null){sample.release();sample=null;}
        if(n.previewToken!=null){n.previewToken=null;n.engine.stop();}
        n.audio.abandonAudioFocusRequest(n.focus);
        active.type="Play";active.setContentDescription("Preview "+selection);active.invalidate();active=null;
    }
    private void apply(){
        stop();
        if(!VoicePacks.installed(r.getNoBackupFilesDir(),selected)){
            int id=selected;
            downloading=id;percent=0;paint();
            new Thread(()->{
                try{
                    VoicePacks.download(r.getNoBackupFilesDir(),id,p->n.main.post(()->{
                        if(isShowing() && downloading==id){percent=p;paint();}
                    }));
                    n.main.post(()->{
                        downloading=-1;
                        if(!isShowing())return;
                        if(selected==id && !phone && options.containsValue("#"+id))apply();
                        else {stop();list();}
                    });
                }catch(Exception error){
                    n.main.post(()->{
                        downloading=-1;
                        if(isShowing()){paint();n.message("Download failed. Check your connection and storage, then retry.");}
                    });
                }
            },"Voice download").start();
            return;
        }
        if(selected<0){
            if(device==null || n.engine.setVoice(device)!=0){n.message("Choose another voice");return;}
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
