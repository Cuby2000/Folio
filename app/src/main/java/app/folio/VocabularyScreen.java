package app.folio;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static app.folio.Reader.*;

final class VocabularyScreen extends FolioScreen {
    final Reader r;LinearLayout rows;EditText search;
    VocabularyScreen(Reader r){super(r);this.r=r;}
    static android.content.SharedPreferences store(Reader r){return r.getSharedPreferences("vocabulary",0);}
    static void save(Reader r,String lang,String word,String definition){
        try{String key=lang+"\n"+word;JSONObject item;try{item=new JSONObject(store(r).getString(key,"{}"));}catch(JSONException damaged){item=new JSONObject();}item.put("lang",lang).put("word",word).put("definition",definition.substring(0,Math.min(24000,definition.length())));
            store(r).edit().putString(key,item.toString()).apply();Ui.notifyUser("Word saved to vocabulary.");
        }catch(JSONException ignored){}
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,18,12);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Vocabulary notebook",25,INK,true));head.addView(r.actionButton("Back",this::dismiss,false));
        search=Controls.input(r);search.setSingleLine();search.setHint("Search saved words");root.addView(search,-1,-2);
        root.addView(r.actionButton("Practice vocabulary",()->new Flashcards(r).show(),true),-1,-2);
        ScrollView sc=new ScrollView(r);rows=r.box(true);rows.setGravity(Gravity.TOP);sc.addView(rows,-1,-2);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);Notebook.watch(search,this::render);render();
    }
    void render(){
        rows.removeAllViews();String q=BookSource.norm(search.getText().toString().trim());
        ArrayList<String> keys=new ArrayList<>(store(r).getAll().keySet());Collections.sort(keys);
        for(String key:keys)try{
            JSONObject item=new JSONObject(store(r).getString(key,""));String word=item.getString("word"),lang=item.getString("lang"),def=item.getString("definition");
            if(!BookSource.norm(word+" "+def).contains(q))continue;
            LinearLayout card=r.box(true);r.pad(card,12,12);card.setBackground(r.round(android.graphics.Color.WHITE,14));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=r.dp(8);rows.addView(card,lp);
            card.addView(r.label(word,22,INK,true));card.addView(r.label(Languages.label(lang),14,MUTED,false));TextView text=r.label(def,16,INK,false);text.setMaxLines(6);text.setOnClickListener(v->text.setMaxLines(text.getMaxLines()==6?Integer.MAX_VALUE:6));card.addView(text);
            card.addView(r.label("Wiktionary · CC BY-SA",12,MUTED,false));card.addView(r.actionButton("Source",()->Discover.openExternal(r,"https://"+lang+".wiktionary.org/wiki/"+android.net.Uri.encode(word)),false),-1,-2);
            card.addView(r.actionButton("Remove word",()->new FolioSheet.Builder(r).setTitle("Remove "+word+"?").setPositiveButton("Remove",(d,i)->{store(r).edit().remove(key).apply();render();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show(),false),-1,-2);
        }catch(JSONException ignored){}
        if(rows.getChildCount()==0)rows.addView(r.label("No matching saved words. Save a definition in Dictionary to start.",16,MUTED,false));
    }
}
