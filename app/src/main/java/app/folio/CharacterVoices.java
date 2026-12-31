package app.folio;
import android.os.Bundle;
import android.graphics.Color;
import android.media.AudioManager;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import static app.folio.Reader.*;

/** Per-book Qwen character cards with independent preview and voice assignment. */
final class CharacterVoices extends FolioScreen {
    final Reader r;final Narrator n;final String book;
    LinearLayout list;TextView status,summary;EditText search;boolean previewing,customOnly;
    volatile boolean closed;volatile int serial;
    private final RecordedPreview recorded=new RecordedPreview();
    private boolean stockPreview;
    String playingCharacter="";int playingVoice=-1;
    Map<String,Cast.Part> found=new LinkedHashMap<>();Map<String,Integer> counts=new HashMap<>();
    CharacterVoices(Reader r){super(r);this.r=r;n=r.n;book=n.id;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);n.pause();n.choosing=true;n.previewFinished=this::stopPreview;
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);setContentView(root);
        LinearLayout header=r.box(false);root.addView(header,-1,-2);
        TextView title=r.label(n.studioSingle()?"Narrator voice":"Character voices",28,INK,true);title.setTypeface(r.display);r.flex(header,title);header.addView(r.chip(Ui.t("Done"),this::dismiss));
        TextView intro=r.label(RecordedPreview.hint(),13,MUTED,false);r.pad(intro,0,8);root.addView(intro);
        summary=r.label("",13,INK,true);root.addView(summary,-1,-2);
        if(!n.studioSingle()){
            search=new EditText(r);search.setSingleLine(true);search.setHint(Ui.t("Search characters or voices"));search.setTextSize(14);search.setTextColor(INK);search.setHintTextColor(MUTED);search.setBackground(r.round(MINT,14));r.pad(search,12,9);root.addView(search,-1,-2);
            LinearLayout filters=r.box(false);root.addView(filters,-1,-2);TextView all=r.chip(Ui.t("All speakers"),()->{if(customOnly){customOnly=false;render();FolioMotion.reveal(list,0,6);}});TextView custom=r.chip(Ui.t("Customized"),()->{if(!customOnly){customOnly=true;render();FolioMotion.reveal(list,0,6);}});r.flex(filters,all);r.flex(filters,custom);
            search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){render();}public void afterTextChanged(android.text.Editable e){}});
        }
        LinearLayout previewRow=r.box(false);previewRow.setGravity(Gravity.CENTER_VERTICAL);root.addView(previewRow,-1,-2);
        previewPulse=new ActivityPulse(r);previewRow.addView(previewPulse,r.dp(30),r.dp(18));
        status=r.label("",13,MUTED,true);r.flex(previewRow,status);
        ScrollView scroll=new ScrollView(r);list=r.box(true);scroll.addView(list,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);root.setFocusableInTouchMode(true);root.requestFocus();render();
    }
    ActivityPulse previewPulse;
    boolean sampleLoading;
    final Map<Integer,TextView> chooserPreviews=new HashMap<>();
    TextView chooserStatus;
    ActivityPulse chooserPulse;
    void sampleFeedback(String text,boolean loading){sampleLoading=loading;status.setText(text);previewPulse.active(loading);if(chooserStatus!=null){chooserStatus.setText(text);chooserPulse.active(loading);}for(Map.Entry<Integer,TextView> entry:chooserPreviews.entrySet())entry.getValue().setText(previewing&&entry.getKey()==playingVoice?(loading?"Loading… · Stop":"Playing · Stop"):"Preview");}
    void render(){
        if(closed||!book.equals(n.id))return;list.removeAllViews();
        found.clear();counts.clear();
        for(List<Cast.Part> row:n.castPlan())for(Cast.Part part:row){found.putIfAbsent(part.character,part);counts.put(part.character,counts.getOrDefault(part.character,0)+1);}
        Map<String,Integer> overrides=n.assignedVoices();
        summary.setText(found.size()+(found.size()==1?" speaker":" speakers")+" · "+overrides.size()+" customized");
        ArrayList<Cast.Part> sorted=new ArrayList<>(found.values());
        sorted.sort(Comparator.comparingInt((Cast.Part p)->"Narrator".equals(p.character)?0:1).thenComparing((Cast.Part p)->-counts.get(p.character)).thenComparing(p->p.character,String.CASE_INSENSITIVE_ORDER));
        String query=search==null?"":search.getText().toString().trim().toLowerCase(Locale.ROOT);
        boolean narratorHeader=false,characterHeader=false;int shown=0;
        for(Cast.Part part:sorted){
            String who=part.character;boolean custom=overrides.containsKey(who);
            if(customOnly&&!custom||!(who+" "+ModelVoices.label(ModelVoices.partRef(part))).toLowerCase(Locale.ROOT).contains(query))continue;
            if("Narrator".equals(who)&&!narratorHeader){heading("Narrator");narratorHeader=true;}
            else if(!"Narrator".equals(who)&&!characterHeader){heading("Characters · most dialogue first");characterHeader=true;}
            LinearLayout card=card(r,who,ModelVoices.label(ModelVoices.partRef(part))+(custom?" · Custom":" · Automatic"),counts.get(who),part.text);
            LinearLayout buttons=r.box(false);card.addView(buttons,-1,-2);
            TextView play=r.actionButton(previewing&&who.equals(playingCharacter)?(sampleLoading?"Loading… · Stop":"Stop sample"):"Play sample",()->previewRecording(part),false);
            play.setOnLongClickListener(v->{stopPreview();preview(part);return true;});
            r.flex(buttons,play);buttons.addView(new Space(r),r.dp(8),1);
            r.flex(buttons,r.actionButton(Ui.t("Change voice"),()->select(part),true));list.addView(card,-1,-2);list.addView(new Space(r),1,r.dp(8));shown++;
        }
        if(shown==0)list.addView(r.label(Ui.t("No matching speakers."),15,MUTED,false));
    }
    void heading(String value){TextView title=r.label(value,13,MUTED,true);r.pad(title,2,9);list.addView(title,-1,-2);}
    static LinearLayout card(Reader r,String who,String voice,int count,String sample){
        LinearLayout card=r.box(true);GlassUI.raised(r,card,20);r.pad(card,12,12);
        LinearLayout head=r.box(false);card.addView(head,-1,-2);
        Icons avatar=new Icons(r,"Narrator".equals(who)?"Book":"Person",GlassUI.deep());avatar.setFocusable(false);avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);avatar.setBackground(r.round(GlassUI.tint(),16));head.addView(avatar,r.dp(48),r.dp(48));head.addView(new Space(r),r.dp(12),1);
        LinearLayout words=r.box(true);r.flex(head,words);words.addView(r.label(who,18,INK,true));words.addView(r.label(voice+" · "+count+(count==1?" line":" lines"),13,MUTED,false));
        TextView quote=r.label(sample,14,MUTED,false);quote.setMaxLines(2);quote.setEllipsize(android.text.TextUtils.TruncateAt.END);r.pad(quote,0,10);card.addView(quote,-1,-2);
        return card;
    }
    void select(Cast.Part part){
        if(n.rendering()){status.setText(Ui.t("Stop background generation before changing voices."));return;}
        stopPreview();
        LinearLayout options=r.box(true);
        chooserPreviews.clear();LinearLayout feedback=r.box(false);feedback.setGravity(Gravity.CENTER_VERTICAL);options.addView(feedback,-1,-2);
        chooserPulse=new ActivityPulse(r);feedback.addView(chooserPulse,r.dp(32),r.dp(20));chooserStatus=r.label("",13,MUTED,true);r.flex(feedback,chooserStatus);
        int assigned=ModelVoices.normalized(n.assignedVoices().getOrDefault(part.character,-1));
        final FolioSheet[] dialog=new FolioSheet[1];
        int current=ModelVoices.partRef(part);String lang=n.studioLanguage();
        TextView hint=r.label(Ui.t("Similar voices are matched by language and voice type, not an exact sound match."),13,MUTED,false);r.pad(hint,0,8);options.addView(hint);
        options.addView(r.actionButton("Automatic assignment"+(assigned<0?" ✓":""),()->{stopPreview();n.assignQwenVoice(part.character,-1);dialog[0].dismiss();render();},assigned<0),-1,-2);
        for(int model:ModelVoices.supported(lang)){
            TextView section=r.label(ModelVoices.MODELS[model],18,INK,true);r.pad(section,4,12);options.addView(section);
            java.util.List<Integer> ids=ModelVoices.similar(current,model,lang);
            for(int k=0;k<ids.size();k++){
                int id=ids.get(k);boolean ready=modelReady(id);
                LinearLayout row=r.box(false);row.setGravity(Gravity.CENTER_VERTICAL);r.pad(row,4,6);options.addView(row,-1,-2);
                String name=ModelVoices.name(id)+(k==0&&model!=ModelVoices.model(current)&&ModelVoices.gender(id).equals(ModelVoices.gender(current))?" · Suggested":"")+(id==current?" ✓":"")+(ready?"":" · Download");
                TextView choice=r.actionButton(name,()->{
                    stopPreview();if(!modelReady(id)){
                        if(ModelVoices.model(id)==ModelVoices.QWEN){sampleFeedback("Prepare Qwen in the Voice Library first.",false);return;}
                        new FolioSheet.Builder(r).setTitle("Download "+ModelVoices.engine(id)+" model?")
                            .setMessage("The chosen voice will be assigned. Existing recordings are kept.")
                            .setPositiveButton("Download",(d,i)->{DownloadWork.voice(r,ModelVoices.raw(id));n.assignQwenVoice(part.character,id);dialog[0].dismiss();render();})
                            .setNegativeButton("Cancel",null).show();return;
                    }
                    n.assignQwenVoice(part.character,id);dialog[0].dismiss();render();
                },id==current);r.flex(row,choice);
                row.addView(new Space(r),r.dp(6),1);TextView play=r.chip(Ui.t("Preview"),()->previewRecording(ModelVoices.withRef(part,id,lang)));
                play.setMinHeight(r.dp(48));
                play.setOnLongClickListener(v->{stopPreview();preview(ModelVoices.withRef(part,id,lang));return true;});
                row.addView(play);chooserPreviews.put(id,play);
            }
        }
        dialog[0]=new FolioSheet.Builder(r).setTitle(part.character+" · Choose voice").setView(options).setNegativeButton(Ui.t("Done"),null).create();
        dialog[0].setOnDismissListener(d->{stopPreview();chooserPreviews.clear();chooserStatus=null;chooserPulse=null;render();});dialog[0].show();
    }
    boolean modelReady(int ref){return ModelVoices.model(ref)==ModelVoices.QWEN?Studio.installed(r):VoicePacks.installed(r.getNoBackupFilesDir(),ModelVoices.raw(ref));}
    void previewRecording(Cast.Part part){
        int ref=ModelVoices.partRef(part);
        if(previewing){
            boolean same=part.character.equals(playingCharacter)&&ref==playingVoice;
            stopPreview();
            if(same)return;
        }
        String path=RecordedPreview.forVoice(ref,part.language);
        if(!RecordedPreview.useRecording(n.neural.smoothing(null),path)){
            if(path!=null&&ModelVoices.model(ref)!=ModelVoices.QWEN&&!modelReady(ref))
                previewProcessedSample(part,path);
            else preview(part);
            return;
        }
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            sampleFeedback(Ui.t("Audio is in use."),false);return;
        }
        previewing=stockPreview=true;
        playingCharacter=part.character;
        playingVoice=ref;
        int request=++serial;
        sampleFeedback(ModelVoices.label(ref),true);
        render();
        Runnable retry=()->{
            if(request!=serial||closed)return;
            stopPreview();
            preview(part);
        };
        boolean opened=recorded.play(r,path,()->{
            if(request==serial){sampleFeedback(RecordedPreview.playing()+" · "+ModelVoices.label(ref),false);render();}
        },()->{if(request==serial)stopPreview();},retry);
        if(!opened)retry.run();
    }

    private void previewProcessedSample(Cast.Part part,String path){
        int ref=ModelVoices.partRef(part),id=ModelVoices.raw(ref);
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            sampleFeedback(Ui.t("Audio is in use."),false);return;
        }
        previewing=true;playingCharacter=part.character;playingVoice=ref;
        int request=++serial;
        sampleFeedback("Preparing voice sample…",true);render();
        new Thread(()->{
            try{
                File root=new File(r.getNoBackupFilesDir(),"voice-preview-cache");
                File file=VoicePreviewCache.cached(root,id);
                if(file==null){
                    try(InputStream in=r.getAssets().open(path)){
                        file=VoicePreviewCache.save(root,id,in,()->request!=serial||closed);
                    }
                }
                File sample=file;
                n.main.post(()->{
                    if(request!=serial||closed||!previewing)return;
                    n.neural.previewSampleFile(sample,id,"",n.speed,hit->{
                        if(request==serial){sampleFeedback("Playing processed sample · "+part.character,false);render();}
                    },()->{if(request==serial)stopPreview();},()->{
                        if(request==serial){stopPreview();sampleFeedback("Voice preview failed · try again",false);}
                    });
                });
            }catch(IOException error){n.main.post(()->{
                if(request==serial&&!closed){stopPreview();sampleFeedback("Voice sample unavailable",false);}
            });}
        },"Folio styled character sample").start();
    }

    void preview(Cast.Part part){
        int ref=ModelVoices.partRef(part);
        if(n.rendering()){status.setText(Ui.t("Pause background generation first to preview a voice."));return;}
        
        if(previewing){boolean same=part.character.equals(playingCharacter)&&ref==playingVoice;stopPreview();if(same){render();return;}}
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){status.setText(Ui.t("Audio is in use."));return;}
        previewing=true;playingCharacter=part.character;playingVoice=ref;int request=++serial;long began=android.os.SystemClock.elapsedRealtime();String estimateKey="preview.model."+ref;long learned=n.prefs.getLong(estimateKey,-1);sampleFeedback("Preparing sample · "+part.character+" · "+ModelVoices.label(ModelVoices.partRef(part))+" · "+RemainingTime.format(learned),true);render();
        n.main.postDelayed(()->{if(previewing&&sampleLoading&&request==serial)sampleFeedback("Still preparing voice · tap Stop to cancel",true);},12000);
        String sample=part.text.length()>180?part.text.substring(0,180):part.text;
        Cast.Part shortPart=new Cast.Part(sample,part.character,part.voice,1f,1f,part.context);shortPart.direction=part.direction;shortPart.language=part.language;
        if(!modelReady(ref)&&!n.neural.hasCastPreview(Collections.singletonList(shortPart))){stopPreview();sampleFeedback("Download "+ModelVoices.engine(ref)+" to preview this voice.",false);return;}
        n.neural.demo(Collections.singletonList(shortPart),false,(i,hit)->{if(previewing&&request==serial&&!n.neural.waiting){long measured=android.os.SystemClock.elapsedRealtime()-began;n.prefs.edit().putLong(estimateKey,learned<0?measured:(learned*3+measured)/4).apply();sampleFeedback((hit?"Playing saved sample · ":"Playing · ")+part.character,false);render();}},()->{if(request==serial)stopPreview();},()->{if(request==serial){stopPreview();sampleFeedback("Voice preview failed · try again",false);}});
    }
    void stopPreview(){serial++;if(previewing){previewing=false;playingCharacter="";playingVoice=-1;recorded.stop();if(!stockPreview)n.neural.stop();stockPreview=false;n.audio.abandonAudioFocusRequest(n.focus);}if(status!=null&&previewPulse!=null)sampleFeedback("",false);if(!closed&&list!=null)render();}
    @Override public void dismiss(){if(closed)return;closed=true;stopPreview();n.choosing=false;n.previewFinished=null;super.dismiss();n.refresh();}
}
