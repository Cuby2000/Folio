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
    final String initial;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    EditText field;
    Spinner language;
    TextView answer,status,source;
    int generation;
    DictionaryScreen(Reader r,String initial){super(r);this.r=r;this.initial=initial;}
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
        language=new Spinner(r);language.setAdapter(new ArrayAdapter<>(r,android.R.layout.simple_spinner_dropdown_item,new String[]{"English","Español"}));
        String lang=r.n==null||r.n.id==null?"":r.n.language(r.n.id);
        language.setSelection("es".equals(lang)||(!"en".equals(lang)&&"es".equals(Ui.locale().getLanguage()))?1:0);
        root.addView(language,-1,r.dp(54));
        field=Controls.input(r);field.setSingleLine(true);field.setTextSize(20);field.setHint(tr("Enter a word","Escribe una palabra","Introdu un cuvânt","Saisissez un mot"));
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);root.addView(field,-1,-2);
        field.setText(initial==null?"":initial);
        field.setOnEditorActionListener((v,i,e)->{lookup();return true;});
        root.addView(r.actionButton(tr("Find definition","Buscar definición","Caută definiția","Chercher la définition"),this::lookup,true),-1,-2);
        status=r.label(tr("New words require internet. Previously saved entries can be read offline.","Las palabras nuevas necesitan internet. Las guardadas se pueden leer sin conexión.","Cuvintele noi necesită internet.","Les nouvelles recherches nécessitent internet."),15,MUTED,false);
        r.pad(status,0,12);root.addView(status,-1,-2);
        ScrollView scroll=new ScrollView(r);LinearLayout content=r.box(true);content.setGravity(Gravity.TOP);scroll.addView(content,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        answer=r.label("",18,INK,false);answer.setTextIsSelectable(true);answer.setLineSpacing(r.dp(4),1.1f);content.addView(answer,-1,-2);
        source=r.actionButton("Wiktionary · CC BY-SA",()->{},false);source.setVisibility(View.GONE);content.addView(source,-1,-2);
        setContentView(root);root.setFocusableInTouchMode(true);root.requestFocus();
        if(initial!=null&&!initial.trim().isEmpty())lookup();
    }
    void lookup(){
        String word=field.getText().toString().trim();
        if(word.isEmpty())return;
        if(word.length()>80||!word.matches("[\\p{L}\\p{M}][\\p{L}\\p{M}’' -]*")){
            status.setText(tr("Enter a word or short dictionary phrase.","Escribe una palabra o frase breve.","Introdu un cuvânt sau o expresie scurtă.","Saisissez un mot ou une expression courte."));return;
        }
        String lang=language.getSelectedItemPosition()==1?"es":"en";
        String url="https://"+lang+".wiktionary.org/wiki/"+android.net.Uri.encode(word);
        int token=++generation;
        r.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(),0);
        status.setText(tr("Searching…","Buscando…","Se caută…","Recherche…"));answer.setText("");source.setVisibility(View.GONE);
        worker.execute(()->{
            String result=null;boolean offline=false;String error=null;
            File dir=new File(r.getApplicationContext().getFilesDir(),"dictionary");
            File file=new File(dir,java.util.UUID.nameUUIDFromBytes((lang+"\n"+word).getBytes(StandardCharsets.UTF_8))+".txt");
            try{
                result=fetch(lang,word);
                if(result==null&&!word.equals(word.toLowerCase(Locale.ROOT)))result=fetch(lang,word.toLowerCase(Locale.ROOT));
                if(result!=null){try{dir.mkdirs();Files.write(file.toPath(),result.getBytes(StandardCharsets.UTF_8));}catch(IOException ignored){}}
            }catch(Exception e){
                try{if(file.isFile()){result=new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8);offline=true;}}catch(IOException ignored){}
                if(result==null)error=tr("Could not connect. Check your internet.","No se pudo conectar. Comprueba internet.","Verifică internetul.","Vérifiez votre connexion.");
            }
            String text=result,problem=error;boolean cached=offline;
            r.runOnUiThread(()->{
                if(!isShowing()||token!=generation||r.isDestroyed())return;
                if(text==null){status.setText(problem!=null?problem:tr("No entry found in this language. Try the base form or another language.","No se encontró una entrada. Prueba la forma básica u otro idioma.","Nu s-a găsit cuvântul.","Aucune entrée. Essayez une autre forme."));return;}
                status.setText(cached?tr("Saved entry · offline","Entrada guardada · sin conexión","Intrare salvată","Entrée enregistrée"):"Wiktionary · "+lang.toUpperCase(Locale.ROOT));
                answer.setText(text);source.setVisibility(View.VISIBLE);source.setOnClickListener(v->Discover.openExternal(r,url));
            });
        });
    }
    static String fetch(String lang,String word)throws Exception{
        if(!"en".equals(lang)&&!"es".equals(lang))throw new IOException("Unsupported dictionary");
        String api="https://"+lang+".wiktionary.org/w/api.php?action=parse&format=json&formatversion=2&redirects=1&page="+BookSource.encode(word);
        JSONObject parsed=new JSONObject(BookSource.get(api+"&prop=sections",1000000,12000));
        if(parsed.has("error"))return null;
        JSONArray sections=parsed.getJSONObject("parse").optJSONArray("sections");
        String section=null;
        if(sections!=null)for(int i=0;i<sections.length();i++){
            JSONObject s=sections.getJSONObject(i);
            String heading=Html.fromHtml(s.optString("line"),Html.FROM_HTML_MODE_LEGACY).toString().trim().toLowerCase(Locale.ROOT);
            if((lang.equals("en")&&heading.equals("english"))||(lang.equals("es")&&(heading.equals("español")||heading.equals("castellano")))){section=s.getString("index");break;}
        }
        if(section==null)return null;
        JSONObject response=new JSONObject(BookSource.get(api+"&prop=text&section="+BookSource.encode(section),2000000,15000));
        if(response.has("error"))return null;
        String html=response.getJSONObject("parse").getString("text");
        html=html.replaceAll("(?is)<(script|style|table)[^>]*>.*?</\\1>","").replaceAll("(?is)<sup[^>]*>.*?</sup>","");
        String text=Html.fromHtml(html,Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\n{3,}","\n\n").trim();
        if(text.isEmpty())return null;
        return text.substring(0,Math.min(text.length(),24000));
    }
    @Override public void dismiss(){generation++;worker.shutdownNow();super.dismiss();}
}
