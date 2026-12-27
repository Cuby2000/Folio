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
    private boolean active, focusHeld, closed, paused;
    private int serial, cursor;
    private List<Cast.Part> parts=Collections.emptyList();
    private List<String> sceneLines=Collections.emptyList();
    private Soundscape soundscape;
    private android.content.SharedPreferences soundPrefs;
    private int narrator;
    private void soundUpdate(){if(soundscape!=null)soundscape.update(sceneLines,cursor,active);}
    private void soundToggle(LinearLayout parent,String label,String key){
        Switch toggle=Controls.toggle(r);toggle.setText(label);toggle.setTextColor(INK);toggle.setTextSize(15);
        toggle.setMinHeight(r.dp(48));toggle.setChecked(soundPrefs.getBoolean(key,false));parent.addView(toggle,-1,-2);
        toggle.setOnCheckedChangeListener((v,on)->{soundPrefs.edit().putBoolean(key,on).apply();soundUpdate();});
    }
    CastLab(Reader r,Narrator n,String lang){super(r);this.r=r;this.n=n;this.lang=lang;}
    protected void onCreate(Bundle b){
        super.onCreate(b);
        n.pause();n.choosing=true;n.previewFinished=this::stop;
        soundPrefs=r.getSharedPreferences("soundscape.demo",android.content.Context.MODE_PRIVATE);
        soundscape=new Soundscape(r,main,soundPrefs);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);
        if(android.os.Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(12),i.top+r.dp(8),i.right+r.dp(12),i.bottom+r.dp(8));return in;
        });
        setContentView(root);
        ScrollView scroll=new ScrollView(r);LinearLayout contents=r.box(true);scroll.addView(contents);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout top=r.box(false);contents.addView(top,-1,-2);
        TextView title=r.label(Ui.s(R.string.test_cast),25,INK,true);
        title.setTypeface(r.display);r.flex(top,title);
        top.addView(r.chip(Ui.s(R.string.ui_close),this::dismiss));
        LinearLayout langs=r.box(false);contents.addView(langs,-1,-2);
        english=r.chip("English",()->choose("en"));spanish=r.chip("Español",()->choose("es"));
        r.flex(langs,english);r.flex(langs,spanish);
        engineLabel=r.label("",13,MUTED,true);r.pad(engineLabel,3,12);contents.addView(engineLabel);
        contents.addView(r.chip(Ui.s(R.string.model_choice),this::modelChoice));
        TextView help=r.label(Ui.s(R.string.lab_help),15,MUTED,false);
        contents.addView(help);
        input=new EditText(r);input.setContentDescription(Ui.s(R.string.dialogue));input.setTextColor(INK);input.setTextSize(16);
        input.setGravity(android.view.Gravity.TOP);input.setMinLines(7);input.setMaxLines(12);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setBackground(r.round(android.graphics.Color.WHITE,14));r.pad(input,14,12);
        contents.addView(input,-1,-2);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int d){}
            public void onTextChanged(CharSequence s,int a,int b,int c){if(active||paused)stop();}
            public void afterTextChanged(android.text.Editable s){if(roles!=null)analyze();}
        });
        contents.addView(r.chip(Ui.s(R.string.reset_example),()->choose(lang)));
        contents.addView(r.chip(Ui.s(R.string.scene),()->{
            stop();
            input.setText("es".equals(lang)?Cast.ES_TEXT+"\n\nLa lluvia golpeaba suavemente el techo de la cabaña. Mara escuchó el fuego crepitar en la chimenea. Por primera vez en mucho tiempo, sintió una profunda calma.\n\nMara susurró: «Quédate conmigo. Ya estamos a salvo.»\n\nLeo exclamó: «¡Lo conseguimos!»\n\nEsteban recordó con tristeza los días que había pasado lejos de su familia.":Cast.EN_TEXT+"\n\nRain fell gently against the cabin roof. The fire crackled in the fireplace. For the first time in weeks, Mara felt calm.\n\nMara whispered, “Stay with me. We are safe now.”\n\nLeo exclaimed, “We made it!”\n\nEsteban recalled with sorrow the days he had spent away from his family.");
            input.setSelection(0);
        }));
        TextView soundHelp=r.label(Ui.s(R.string.sound_help),13,MUTED,false);
        r.pad(soundHelp,3,8);contents.addView(soundHelp);
        soundToggle(contents,Ui.s(R.string.ambience),Soundscape.AMBIENCE);
        soundToggle(contents,Ui.s(R.string.music),Soundscape.MUSIC);
        TextView detected=r.label(Ui.s(R.string.detected),15,INK,true);r.pad(detected,2,12);contents.addView(detected);
        roles=r.box(true);contents.addView(roles,-1,-2);
        status=r.label("",14,MUTED,true);r.pad(status,4,6);status.setMaxLines(2);root.addView(status);
        LinearLayout controls=r.box(false);root.addView(controls,-1,-2);
        action=r.chip(Ui.s(R.string.ui_play),()->{if(active)pause();else play();});
        action.setTextColor(android.graphics.Color.WHITE);action.setBackground(r.round(ORANGE,14));
        r.flex(controls,action);r.flex(controls,r.chip(Ui.s(R.string.ui_stop),this::stop));
        choose(lang);
    }
    void choose(String language){
        if(closed||input==null)return;
        stop();lang=language;
        narrator=VoicePolicy.select(lang,true,null,n::installed);
        input.setText("es".equals(lang)?Cast.ES_TEXT:Cast.EN_TEXT);
        input.setSelection(0);
        for(TextView t:new TextView[]{english,spanish}){
            boolean on=t==("es".equals(lang)?spanish:english);
            t.setSelected(on);t.setBackground(r.round(on?INK:MINT,12));t.setTextColor(on?android.graphics.Color.WHITE:INK);
        }
        analyze();updateEngine();
    }
    private void modelChoice(){
        String requested=lang;
        List<Integer> models=VoicePolicy.models(lang);
        String[] labels=new String[models.size()+1];
        labels[0]=Ui.s(R.string.automatic);
        for(int i=0;i<models.size();i++){
            int id=models.get(i);
            labels[i+1]=n.installed(id)?Ui.voice(id):ReadingTools.downloadLabel(id);
        }
        new FolioSheet.Builder(r).setTitle(Ui.s(R.string.model_choice)).setItems(labels,(d,index)->{
            Integer explicit=index==0?null:models.get(index-1);
            Runnable use=()->{
                if(closed||!requested.equals(lang))return;
                stop();narrator=VoicePolicy.select(lang,true,explicit,n::installed);
                analyze();updateEngine();
            };
            if(explicit!=null&&!n.installed(explicit))new ReadingTools(r).download(explicit,use);
            else use.run();
        }).show();
    }
    private void updateEngine(){
        if(closed||action==null)return;
        engineLabel.setText(Ui.s(R.string.narrator)+" · "+Ui.voice(narrator));
        action.setText(Ui.s(active?R.string.ui_pause:R.string.ui_play));
    }
    private List<Cast.Part> parse(){
        String text=input.getText().toString();
        if(text.length()>12000)return Collections.emptyList();
        List<Cast.Part> all=new ArrayList<>();
        for(List<Cast.Part> line:Cast.plan(Passages.split(text),lang,VoicePolicy.pool(narrator,n::installed)))all.addAll(line);
        return all;
    }
    private void analyze(){
        if(closed||roles==null)return;
        roles.removeAllViews();
        Map<String,Cast.Part> found=new LinkedHashMap<>();
        for(Cast.Part p:parse())if(!found.containsKey(p.character))found.put(p.character,p);
        for(Cast.Part p:found.values()){
            String who=p.character.equals("Narrator")?Ui.s(R.string.narrator):p.character;
            String style=Ui.voice(p.voice);
            if(p.variation>0)style+=" · "+Ui.s(R.string.variation)+" "+p.variation+" · "+Ui.s(p.tone<0?R.string.warm:R.string.bright);
            TextView row=r.label(who+" · "+style,14,INK,true);r.pad(row,5,6);roles.addView(row);
        }
        int extra=VoicePolicy.optional(lang,narrator,n::installed);
        if(extra>=0&&found.values().stream().anyMatch(p->p.variation>0))
            roles.addView(r.chip(ReadingTools.downloadLabel(extra),()->new ReadingTools(r).download(extra,this::analyze)));
        if(found.isEmpty())roles.addView(r.label(Ui.s(R.string.limit),14,MUTED,false));
    }
    private void play(){
        if(closed||active)return;
        if(!paused){parts=parse();cursor=0;}
        if(parts.isEmpty()){status.setText(Ui.s(R.string.limit));return;}
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){status.setText(Ui.s(R.string.in_use));return;}
        focusHeld=true;active=true;paused=false;
        sceneLines=new ArrayList<>();for(Cast.Part p:parts)sceneLines.add(p.text);
        input.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard=r.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        updateEngine();next(++serial);
    }
    private void next(int request){
        if(closed||!active||request!=serial)return;
        if(cursor>=parts.size()){stop();status.setText(Ui.s(R.string.complete));return;}
        soundUpdate();
        Cast.Part p=parts.get(cursor);
        status.setText((p.character.equals("Narrator")?Ui.s(R.string.narrator):p.character)+" · "+(cursor+1)+"/"+parts.size()+"\n"+p.text);
        n.neural.speakCast(null,0,Collections.singletonList(p),null,1f,()->{},()->{
                if(request==serial&&active){cursor++;next(request);}
            },()->{if(request==serial&&active)fail(Ui.s(R.string.failed));},()->{});
    }
    private void fail(String msg){stop();status.setText(msg);}
    private void pause(){
        stop();paused=true;status.setText(Ui.s(R.string.ui_paused));
    }
    private void stop(){
        serial++;paused=false;
        if(soundscape!=null)soundscape.stop();
        if(active)n.neural.stop();
        active=false;
        if(focusHeld){focusHeld=false;n.audio.abandonAudioFocusRequest(n.focus);}
        updateEngine();
        if(status!=null)status.setText(Ui.s(R.string.ready_test));
    }
    public void dismiss(){
        if(closed)return;
        stop();closed=true;
        if(soundscape!=null)soundscape.close();
        n.previewFinished=null;n.choosing=false;
        super.dismiss();n.refresh();
    }
}
