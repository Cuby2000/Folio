package app.folio;
import android.os.Bundle;
import android.graphics.Color;
import android.media.AudioManager;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

/** Per-book Qwen character cards with independent preview and voice assignment. */
final class CharacterVoices extends FolioScreen {
    final Reader r;final Narrator n;final String book;
    LinearLayout list;TextView status;boolean previewing,closed;int serial;
    CharacterVoices(Reader r){super(r);this.r=r;n=r.n;book=n.id;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);n.pause();n.choosing=true;n.previewFinished=this::stopPreview;
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);setContentView(root);
        LinearLayout header=r.box(false);root.addView(header,-1,-2);
        TextView title=r.label(n.studioSingle()?"Narrator voice":"Character voices",28,INK,true);title.setTypeface(r.display);r.flex(header,title);header.addView(r.chip("Done",this::dismiss));
        TextView intro=r.label("Choose a voice for each speaker. Changes create a separate audiobook edition, preserving previously saved audio.",14,MUTED,false);r.pad(intro,0,10);root.addView(intro);
        status=r.label("",13,MUTED,true);root.addView(status,-1,-2);
        ScrollView scroll=new ScrollView(r);list=r.box(true);scroll.addView(list,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));render();
    }
    void render(){
        if(closed||!book.equals(n.id))return;list.removeAllViews();
        Map<String,Cast.Part> found=new LinkedHashMap<>();Map<String,Integer> counts=new HashMap<>();
        for(List<Cast.Part> row:n.castPlan())for(Cast.Part part:row){found.putIfAbsent(part.character,part);counts.put(part.character,counts.getOrDefault(part.character,0)+1);}
        Map<String,Integer> overrides=n.assignedVoices();
        for(Cast.Part part:found.values()){
            String who=part.character;boolean custom=overrides.containsKey(who);
            LinearLayout card=card(r,who,Director.displayVoice(part.voice)+(custom?" · Custom":" · Automatic"),counts.get(who),part.text);
            LinearLayout buttons=r.box(false);card.addView(buttons,-1,-2);
            r.flex(buttons,r.actionButton(previewing?"Play sample":"Play sample",()->preview(part),false));buttons.addView(new Space(r),r.dp(8),1);
            r.flex(buttons,r.actionButton("Change voice",()->select(part),true));list.addView(card,-1,-2);list.addView(new Space(r),1,r.dp(10));
        }
        if(found.isEmpty())list.addView(r.label("No speakers found.",15,MUTED,false));
    }
    static LinearLayout card(Reader r,String who,String voice,int count,String sample){
        LinearLayout card=r.box(true);GlassUI.raised(r,card,20);r.pad(card,12,12);
        LinearLayout head=r.box(false);card.addView(head,-1,-2);
        Icons avatar=new Icons(r,"Narrator".equals(who)?"Book":"Person",GlassUI.deep());avatar.setFocusable(false);avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);avatar.setBackground(r.round(GlassUI.tint(),16));head.addView(avatar,r.dp(48),r.dp(48));head.addView(new Space(r),r.dp(12),1);
        LinearLayout words=r.box(true);r.flex(head,words);words.addView(r.label(who,18,INK,true));words.addView(r.label(voice+" · "+count+(count==1?" line":" lines"),13,MUTED,false));
        TextView quote=r.label(sample,14,MUTED,false);quote.setMaxLines(2);quote.setEllipsize(android.text.TextUtils.TruncateAt.END);r.pad(quote,0,10);card.addView(quote,-1,-2);
        return card;
    }
    void select(Cast.Part part){
        if(n.rendering()){status.setText("Stop background generation before changing voices.");return;}
        stopPreview();String[] items=new String[Director.selectable.length+1];items[0]="Automatic assignment";int selected=0;
        Map<String,Integer> overrides=n.assignedVoices();
        for(int i=0;i<Director.selectable.length;i++){int voice=Director.selectable[i];items[i+1]=Director.displayVoice(voice);if(overrides.getOrDefault(part.character,-1)==voice)selected=i+1;}
        new FolioSheet.Builder(r).setTitle(part.character+" · Choose voice").setSingleChoiceItems(items,selected,(d,i)->{n.assignQwenVoice(part.character,i==0?-1:Director.selectable[i-1]);render();}).setNegativeButton("Cancel",null).show();
    }
    void preview(Cast.Part part){
        if(n.rendering()){status.setText("Pause background generation first to preview a voice.");return;}
        if(!Studio.installed(r)){status.setText("Download the Qwen model first.");return;}
        if(previewing){stopPreview();return;}
        if(n.audio.requestAudioFocus(n.focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){status.setText("Audio is in use.");return;}
        previewing=true;int request=++serial;status.setText("Generating sample · "+part.character+" · "+Director.displayVoice(part.voice));
        String sample=part.text.length()>180?part.text.substring(0,180):part.text;
        Cast.Part shortPart=new Cast.Part(sample,part.character,part.voice,1f,1f,part.context);shortPart.direction=part.direction;
        n.neural.demo(Collections.singletonList(shortPart),false,i->{if(previewing&&request==serial)status.setText("Playing · "+part.character);},()->{if(request==serial)stopPreview();},()->{if(request==serial){stopPreview();status.setText("Voice preview failed.");}});
    }
    void stopPreview(){serial++;if(previewing){previewing=false;n.neural.stop();n.audio.abandonAudioFocusRequest(n.focus);}if(status!=null)status.setText("");}
    @Override public void dismiss(){if(closed)return;closed=true;stopPreview();n.choosing=false;n.previewFinished=null;super.dismiss();n.refresh();}
}
