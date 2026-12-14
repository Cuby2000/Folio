package app.folio;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static app.folio.Reader.*;

final class Flashcards extends FolioScreen {
    final Reader r; final List<String> due=new ArrayList<>();int index,reviewed;boolean revealed;
    TextView title,definition,progress,reveal;LinearLayout grades;
    Flashcards(Reader r){super(r);this.r=r;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Vocabulary practice",24,INK,true));head.addView(r.actionButton("Back",this::dismiss,false));
        for(Map.Entry<String,?> e:VocabularyScreen.store(r).getAll().entrySet())try{JSONObject card=new JSONObject((String)e.getValue());if(card.optLong("due",0)<=System.currentTimeMillis())due.add(e.getKey());}catch(Exception ignored){}
        Collections.shuffle(due);
        progress=r.label("",16,MUTED,false);r.pad(progress,0,12);root.addView(progress,-1,-2);
        ScrollView scroll=new ScrollView(r);LinearLayout body=r.box(true);body.setGravity(Gravity.TOP);scroll.addView(body,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        title=r.label("",30,INK,true);title.setGravity(Gravity.CENTER);body.addView(title,-1,-2);
        definition=r.label("",20,INK,false);r.pad(definition,4,20);body.addView(definition,-1,-2);
        reveal=r.actionButton("Show definition",()->{revealed=true;render();},true);root.addView(reveal,-1,-2);
        grades=r.box(true);root.addView(grades,-1,-2);
        grades.addView(r.actionButton("Again — tomorrow",()->grade(false),false),-1,-2);
        grades.addView(r.actionButton("Remembered — review later",()->grade(true),true),-1,-2);
        setContentView(root);render();
    }
    JSONObject card(){try{return new JSONObject(VocabularyScreen.store(r).getString(due.get(index),""));}catch(Exception e){return null;}}
    void render(){
        progress.setText(reviewed+" reviewed · "+Math.max(0,due.size()-index)+" remaining");
        if(index>=due.size()){title.setText("All caught up");definition.setText("Save more dictionary words or return when your next review is due.");reveal.setVisibility(View.GONE);grades.setVisibility(View.GONE);return;}
        JSONObject card=card();if(card==null){index++;render();return;}
        title.setText(card.optString("word")+"\n"+Languages.label(card.optString("lang")));definition.setText(revealed?card.optString("definition"):"Try to recall the meaning before revealing it.");
        reveal.setVisibility(revealed?View.GONE:View.VISIBLE);grades.setVisibility(revealed?View.VISIBLE:View.GONE);
    }
    void grade(boolean known){
        if(!revealed||index>=due.size())return;JSONObject card=card();
        if(card!=null)try{
            int interval=known?Math.max(2,Math.min(120,card.optInt("interval",1)*2)):1;
            card.put("interval",interval).put("due",System.currentTimeMillis()+interval*86400000L);
            VocabularyScreen.store(r).edit().putString(due.get(index),card.toString()).apply();
        }catch(JSONException ignored){}
        reviewed++;index++;revealed=false;render();
    }
}
