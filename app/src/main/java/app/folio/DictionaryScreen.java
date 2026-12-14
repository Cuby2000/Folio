package app.folio;

import android.os.Bundle;
import android.text.Html;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.*;
import org.json.*;
import static app.folio.Reader.*;

/** In-app dictionary using the selected language edition of Wiktionary.
 * Only the requested word is sent to the service, never the surrounding note or book. */
final class DictionaryScreen extends FolioScreen {
    final Reader r;
    final String initial,preferredLanguage;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    EditText field;
    Spinner language;
    java.util.List<String> codes;
    TextView download;
    TextView answer,status,source,saveWord;
    int generation;
    DictionaryScreen(Reader r,String initial){this(r,initial,null);}
    DictionaryScreen(Reader r,String initial,String preferredLanguage){super(r);this.r=r;this.initial=initial;this.preferredLanguage=preferredLanguage;}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;
        });
        LinearLayout head=r.box(false);root.addView(head,-1,-2);
        r.flex(head,r.label(tr("Dictionary","Diccionario","Dicționar","Dictionnaire"),26,INK,true));
        head.addView(r.actionButton(tr("Back","Volver","Înapoi","Retour"),this::dismiss,false));
        codes=Languages.dictionaryCodes();language=new Spinner(r);language.setAdapter(new ArrayAdapter<>(r,android.R.layout.simple_spinner_dropdown_item,Languages.labels(codes)));
        String lang=r.n==null||r.n.id==null?"":Locale.forLanguageTag(r.n.language(r.n.id)).getLanguage();
        language.setSelection(Languages.preferredIndex(codes,preferredLanguage!=null?preferredLanguage:initial==null||initial.isEmpty()?Ui.phone().getLanguage():lang));
        root.addView(language,-1,r.dp(54));
        download=r.actionButton(tr("Download offline dictionary","Descargar diccionario sin conexión","Descarcă dicționar offline","Télécharger le dictionnaire hors ligne"),()->LanguageResources.offerDictionary(r,codes.get(language.getSelectedItemPosition())),false);root.addView(download,-1,-2);
        language.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){refreshDownload();}public void onNothingSelected(AdapterView<?> p){}});refreshDownload();
        field=Controls.input(r);field.setSingleLine(true);field.setTextSize(20);field.setHint(tr("Enter a word","Escribe una palabra","Introdu un cuvânt","Saisissez un mot"));
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);root.addView(field,-1,-2);
        field.setText(initial==null?"":initial);
        field.setOnEditorActionListener((v,i,e)->{lookup();return true;});
        root.addView(r.actionButton(tr("Find definition","Buscar definición","Caută definiția","Chercher la définition"),this::lookup,true),-1,-2);
        status=r.label(tr("Download a supported offline dictionary, or look up words online. Saved entries also work offline.","Las palabras nuevas necesitan internet. Las guardadas se pueden leer sin conexión.","Cuvintele noi necesită internet.","Les nouvelles recherches nécessitent internet."),15,MUTED,false);
        r.pad(status,0,12);root.addView(status,-1,-2);
        ScrollView scroll=new ScrollView(r);LinearLayout content=r.box(true);content.setGravity(Gravity.TOP);scroll.addView(content,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        answer=r.label("",18,INK,false);answer.setTextIsSelectable(true);answer.setLineSpacing(r.dp(4),1.1f);content.addView(answer,-1,-2);
        source=r.actionButton("Wiktionary · CC BY-SA",()->{},false);source.setVisibility(View.GONE);content.addView(source,-1,-2);
        saveWord=r.actionButton("Save to vocabulary",()->{},false);saveWord.setVisibility(View.GONE);content.addView(saveWord,-1,-2);
        setContentView(root);root.setFocusableInTouchMode(true);root.requestFocus();
        if(initial!=null&&!initial.trim().isEmpty())lookup();
    }
    void refreshDownload(){String code=codes.get(language.getSelectedItemPosition());download.setEnabled(DictionaryPack.available(code)&&!DictionaryPack.installed(r,code));download.setText(DictionaryPack.installed(r,code)?tr("Offline dictionary installed","Diccionario instalado","Dicționar instalat","Dictionnaire installé"):DictionaryPack.available(code)?tr("Download offline dictionary","Descargar diccionario sin conexión","Descarcă dicționar offline","Télécharger le dictionnaire hors ligne"):tr("Online dictionary only","Solo diccionario en línea","Doar dicționar online","Dictionnaire en ligne uniquement"));}
    void lookup(){
        String word=field.getText().toString().trim();
        if(word.isEmpty())return;
        if(word.length()>80||!word.matches("[\\p{L}\\p{M}][\\p{L}\\p{M}’' -]*")){
            status.setText(tr("Enter a word or short dictionary phrase.","Escribe una palabra o frase breve.","Introdu un cuvânt sau o expresie scurtă.","Saisissez un mot ou une expression courte."));return;
        }
        String lang=codes.get(language.getSelectedItemPosition());
        String url="https://"+lang+".wiktionary.org/wiki/"+android.net.Uri.encode(word);
        int token=++generation;
        r.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(),0);
        status.setText(tr("Searching…","Buscando…","Se caută…","Recherche…"));answer.setText("");source.setVisibility(View.GONE);saveWord.setVisibility(View.GONE);
        worker.execute(()->{
            WordLookup.Result result=null;String error=null;
            try{result=WordLookup.find(r.getApplicationContext(),lang,word);}
            catch(Exception e){error=tr("Could not connect. Check your internet.","No se pudo conectar. Comprueba internet.","Verifică internetul.","Vérifiez votre connexion.");}
            String text=result==null?null:result.text,problem=error;boolean cached=result!=null&&result.offline;
            String entry=result==null?word:result.sourceWord;
            r.runOnUiThread(()->{
                if(!isShowing()||token!=generation||r.isDestroyed())return;
                if(text==null){status.setText(problem!=null?problem:tr("No entry found in this language. Try the base form or another language.","No se encontró una entrada. Prueba la forma básica u otro idioma.","Nu s-a găsit cuvântul.","Aucune entrée. Essayez une autre forme."));return;}
                status.setText(cached?tr("Offline entry","Entrada sin conexión","Intrare offline","Entrée hors ligne"):"Wiktionary · "+lang.toUpperCase(Locale.ROOT));refreshDownload();
                answer.setText(text);saveWord.setVisibility(View.VISIBLE);saveWord.setOnClickListener(v->VocabularyScreen.save(r,lang,word,text));source.setVisibility(View.VISIBLE);source.setOnClickListener(v->Discover.openExternal(r,"https://"+lang+".wiktionary.org/wiki/"+android.net.Uri.encode(entry)));
            });
        });
    }
    static String fetch(String lang,String word)throws Exception{
        if(!Languages.dictionarySupported(lang))throw new IOException("Unsupported dictionary");
        String api="https://"+lang+".wiktionary.org/w/api.php?action=parse&format=json&formatversion=2&redirects=1&page="+BookSource.encode(word);
        JSONObject parsed=new JSONObject(BookSource.get(api+"&prop=sections",1000000,12000));
        if(parsed.has("error"))return null;
        JSONArray sections=parsed.getJSONObject("parse").optJSONArray("sections");
        String section=null;
        if(sections!=null)for(int i=0;i<sections.length();i++){
            JSONObject s=sections.getJSONObject(i);
            String heading=Html.fromHtml(s.optString("line"),Html.FROM_HTML_MODE_LEGACY).toString().trim().toLowerCase(Locale.ROOT);
            String nativeName=Locale.forLanguageTag(lang).getDisplayLanguage(Locale.forLanguageTag(lang)).toLowerCase(Locale.ROOT);
            if(heading.equals(nativeName)||(lang.equals("es")&&heading.equals("castellano"))){section=s.getString("index");break;}
        }
        // Edition layouts vary; when a native-language heading is absent, show the entry as published rather than invent a definition.
        JSONObject response=new JSONObject(BookSource.get(api+"&prop=text"+(section==null?"":"&section="+BookSource.encode(section)),2000000,15000));
        if(response.has("error"))return null;
        String html=response.getJSONObject("parse").getString("text");
        html=html.replaceAll("(?is)<(script|style|table)[^>]*>.*?</\\1>","").replaceAll("(?is)<sup[^>]*>.*?</sup>","");
        String text=Html.fromHtml(html,Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\n{3,}","\n\n").trim();
        if(text.isEmpty())return null;
        return text.substring(0,Math.min(text.length(),24000));
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&download!=null)refreshDownload();}
    @Override public void dismiss(){generation++;worker.shutdownNow();super.dismiss();}
}
