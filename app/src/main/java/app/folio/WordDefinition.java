package app.folio;

import android.content.Context;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static app.folio.Reader.*;

/** Compact dictionary sheet, without replacing the reading screen. */
final class WordDefinition {
    final Reader r;final String word;final ExecutorService worker=Executors.newSingleThreadExecutor();
    FolioSheet dialog;TextView status,answer,save,source;Spinner language;List<String> codes;int generation;boolean closed;
    WordDefinition(Reader r,String word){this.r=r;this.word=word;}
    void show(){
        LinearLayout panel=r.box(true);
        codes=Languages.dictionaryCodes();language=new Spinner(r);language.setAdapter(new ArrayAdapter<>(r,android.R.layout.simple_spinner_dropdown_item,Languages.labels(codes)));
        String bookLang=r.n==null||r.n.id==null?"":Locale.forLanguageTag(r.n.language(r.n.id)).getLanguage();
        language.setSelection(Languages.preferredIndex(codes,bookLang));panel.addView(language,-1,r.dp(50));
        status=r.label("",14,MUTED,true);r.pad(status,0,7);panel.addView(status,-1,-2);
        answer=r.label("",19,INK,false);answer.setTextIsSelectable(true);answer.setLineSpacing(r.dp(3),1.08f);answer.setMaxLines(12);answer.setEllipsize(android.text.TextUtils.TruncateAt.END);panel.addView(answer,-1,-2);
        LinearLayout actions=r.box(false);panel.addView(actions,-1,-2);
        r.flex(actions,r.actionButton(tr("Pronounce","Pronunciar","Pronunță","Prononcer"),()->r.pronounceInLanguage(word,Locale.forLanguageTag(codes.get(language.getSelectedItemPosition()))),false));
        save=r.actionButton(tr("Save word","Guardar","Salvează","Enregistrer"),()->{},false);r.flex(actions,save);save.setEnabled(false);
        source=r.actionButton(tr("Full definition","Definición completa","Definiție completă","Définition complète"),()->{String code=codes.get(language.getSelectedItemPosition());dialog.dismiss();r.dictionary(word,code);},false);panel.addView(source,-1,-2);
        TextView download=r.actionButton(tr("Offline dictionary","Diccionario sin conexión","Dicționar offline","Dictionnaire hors ligne"),()->LanguageResources.offerDictionary(r,codes.get(language.getSelectedItemPosition())),false);panel.addView(download,-1,-2);
        dialog=new FolioSheet.Builder(r).setTitle(word).setView(panel).setPositiveButton(Ui.s(R.string.ui_done),null).create();
        dialog.setOnDismissListener(d->{closed=true;generation++;worker.shutdownNow();});dialog.show();
        language.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){
                String code=codes.get(i);download.setVisibility(DictionaryPack.available(code)&&!DictionaryPack.installed(r,code)?View.VISIBLE:View.GONE);lookup(code);
            }
            public void onNothingSelected(AdapterView<?> p){}
        });
        // Spinner may not dispatch its initial selection until the next layout.
        language.post(()->{if(!closed&&generation==0&&language.getSelectedItemPosition()>=0)lookup(codes.get(language.getSelectedItemPosition()));});
    }
    Future<?> task;
    void lookup(String code){
        if(closed)return;if(task!=null)task.cancel(true);int ticket=++generation;status.setText(tr("Looking up…","Buscando…","Se caută…","Recherche…"));answer.setText("");save.setEnabled(false);
        Context c=r.getApplicationContext();
        task=worker.submit(()->{
            WordLookup.Result result=null;String error=null;
            try{result=WordLookup.find(c,code,word);}catch(Exception e){error=tr("Unable to connect. Try an offline dictionary.","No se pudo conectar.","Conexiunea nu este disponibilă.","Connexion impossible.");}
            final WordLookup.Result found=result;final String problem=error;
            r.runOnUiThread(()->{
                if(closed||ticket!=generation||r.isDestroyed())return;
                if(found==null){status.setText(problem!=null?problem:tr("No definition found","No se encontró una definición","Nicio definiție găsită","Aucune définition trouvée"));answer.setText(tr("Try the base form of the word or a different language in the full dictionary.","Prueba otra forma o idioma.","Încearcă forma de bază sau altă limbă.","Essayez une autre forme ou langue."));return;}
                status.setText(Languages.label(code)+" · "+(found.offline?tr("Offline","Sin conexión","Offline","Hors ligne"):"Wiktionary")+" · CC BY-SA");
                String text=found.text;int max=Math.min(text.length(),1600);
                answer.setText(text.substring(0,max)+(max<text.length()?"…":""));save.setEnabled(true);save.setOnClickListener(v->VocabularyScreen.save(r,code,word,found.text));
            });
        });
    }
}
