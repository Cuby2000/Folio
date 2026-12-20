package app.folio;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

/** One place to select optional language resources, without a first-launch download. */
final class LanguageResources extends FolioScreen {
    final Reader r;
    final List<String> codes,inkTags;
    Spinner choice;
    LinearLayout cards;
    LanguageResources(Reader r){super(r);this.r=r;
        Set<String> all=new HashSet<>(Languages.dictionaryCodes());
        all.addAll(Languages.translations());
        inkTags=Languages.handwriting();for(String tag:inkTags)all.add(Locale.forLanguageTag(tag).getLanguage());
        for(Catalog pack:Catalog.packs.values())all.add(pack.locale.getLanguage());
        codes=Languages.ordered(all,Ui.preferred().getLanguage());
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=r.box(true);r.pad(root,18,12);root.setBackgroundColor(PAPER);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left+r.dp(18),i.top+r.dp(12),i.right+r.dp(18),i.bottom+r.dp(12));return in;
        });
        LinearLayout head=r.box(false);root.addView(head,-1,-2);
        r.flex(head,r.label(tr("Language resources","Recursos de idiomas","Resurse lingvistice","Ressources linguistiques"),24,INK,true));
        head.addView(r.actionButton(tr("Back","Volver","Înapoi","Retour"),this::dismiss,false));
        TextView note=r.label(tr("Recommended for your phone: ","Recomendado para tu teléfono: ","Recomandat pentru telefon: ","Recommandé pour votre téléphone : ")+Ui.phone().getDisplayName(Ui.locale()),16,MUTED,false);
        r.pad(note,0,10);root.addView(note,-1,-2);
        choice=new Spinner(r);choice.setAdapter(new ArrayAdapter<String>(r,android.R.layout.simple_spinner_item,Languages.labels(codes)){
            private View style(View view){if(view instanceof TextView){TextView t=(TextView)view;t.setTextColor(INK);t.setBackgroundColor(PAPER);t.setTextSize(16);r.pad(t,12,12);}return view;}
            @Override public View getView(int p,View v,android.view.ViewGroup parent){return style(super.getView(p,v,parent));}
            @Override public View getDropDownView(int p,View v,android.view.ViewGroup parent){return style(super.getDropDownView(p,v,parent));}
        });choice.setSelection(0);root.addView(choice,-1,r.dp(54));
        ScrollView scroll=new ScrollView(r);cards=r.box(true);cards.setGravity(Gravity.TOP);scroll.addView(cards,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(r.actionButton(tr("View downloads","Ver descargas","Vezi descărcările","Voir les téléchargements"),r::downloads,false),-1,-2);
        setContentView(root);
        choice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){render();}public void onNothingSelected(AdapterView<?> p){}});
        render();
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&cards!=null)render();}
    private void card(String title,String detail,String button,Runnable action){
        LinearLayout row=r.box(true);r.pad(row,14,14);row.setBackground(r.round(android.graphics.Color.WHITE,16));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=r.dp(10);cards.addView(row,lp);
        row.addView(r.label(title,20,INK,true));TextView description=r.label(detail,15,MUTED,false);r.pad(description,0,8);row.addView(description);
        if(action!=null)row.addView(r.actionButton(button,action,false),-1,-2);
    }
    void render(){
        cards.removeAllViews();String code=codes.get(choice.getSelectedItemPosition());
        boolean dict=DictionaryPack.available(code),installed=DictionaryPack.installed(r,code);
        if(LanguagePack.count(code)>0){
            long mb=(LanguagePack.missingVoiceBytes(r,code)+999999)/1000000;
            card("Language pack",LanguagePack.count(code)+" voices · "+mb+" MB of remaining voice downloads"+(dict?" · Offline dictionary":" · Offline dictionary unavailable")+(LanguagePack.translation(code)?" · Translator to/from English":" · Offline translator unavailable"),"Install available resources",()->new FolioSheet.Builder(r).setTitle("Install language pack?").setMessage("This downloads all available voices, an offline dictionary and translation models where supported. Dictionary files may require several GB.").setPositiveButton(Ui.s(R.string.ui_download),(d,i)->{LanguagePack.enqueue(r,code);r.downloads();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show());
        }
        if(LanguagePack.count(code)>0)card("Manage storage",LanguagePack.removed(code)?"Pack removed from automatic setup. Shared and built-in files remain.":"Remove downloaded voices and dictionary for this language. Shared voice files and built-in APK files remain; removing translation models can affect other language pairs.","Remove downloaded pack",()->PackRemoval.confirm(r,code,this::render));
        card(tr("Dictionary","Diccionario","Dicționar","Dictionnaire"),
            installed?tr("Installed on this device","Instalado","Instalat","Installé"):dict?tr("Optional offline dictionary. Large download.","Diccionario offline opcional. Descarga grande.","Dicționar offline opțional.","Dictionnaire hors ligne facultatif."):tr("Offline pack not offered; online lookup where supported.","Sin paquete offline; consulta en línea.","Fără pachet offline.","Pas de dictionnaire hors ligne."),
            tr("Download","Descargar","Descarcă","Télécharger"),dict&&!installed?()->offerDictionary(r,code):null);
        List<String> tags=new ArrayList<>();for(String tag:inkTags)if(Locale.forLanguageTag(tag).getLanguage().equals(code))tags.add(tag);
        card(tr("Handwriting","Escritura a mano","Scriere de mână","Écriture manuscrite"),tags.isEmpty()?tr("No supported recognition model","Sin modelo compatible","Fără model compatibil","Aucun modèle compatible"):tr("Recognize notes offline after downloading.","Reconoce notas sin conexión.","Recunoaște notițe offline.","Reconnaître les notes hors ligne."),
            tr("Choose model","Elegir modelo","Alege modelul","Choisir le modèle"),tags.isEmpty()?null:()->new FolioSheet.Builder(r).setTitle(tr("Handwriting model","Modelo de escritura","Model de scriere","Modèle manuscrit")).setItems(Languages.labels(tags),(d,i)->{DownloadWork.handwriting(r,tags.get(i));r.downloads();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show());
        List<String> translate=Languages.translations();
        card(tr("Translation","Traducción","Traducere","Traduction"),translate.contains(code)?tr("Choose a language to translate to or from.","Elige otro idioma.","Alege o altă limbă.","Choisissez une autre langue."):tr("No offline translation model","Sin modelo offline","Fără model offline","Aucun modèle hors ligne"),
            tr("Choose languages","Elegir idiomas","Alege limbile","Choisir les langues"),!translate.contains(code)?null:()->{
                ArrayList<String> other=new ArrayList<>(translate);other.remove(code);
                new FolioSheet.Builder(r).setTitle(tr("Translate between languages","Traducir entre idiomas","Tradu între limbi","Traduire entre langues")).setItems(Languages.labels(other),(d,i)->{DownloadWork.language(r,code,other.get(i));r.downloads();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
            });
        int voice=SetupRules.narrator(Locale.forLanguageTag(code));
        if(voice<0)voice=Catalog.recommended(code);
        final int id=voice;
        card(tr("Narrator voices","Voces","Voci","Voix"),id<0?tr("Check your phone's available voices.","Consulta las voces del teléfono.","Verifică vocile telefonului.","Vérifiez les voix du téléphone."):Neural.name(id)+(VoicePacks.installed(r.getNoBackupFilesDir(),id)?" · "+Ui.s(R.string.voice_ready):" · "+(VoicePacks.size(id)+999999)/1000000+" MB"),
            id>=0&&!VoicePacks.installed(r.getNoBackupFilesDir(),id)?tr("Download voice","Descargar voz","Descarcă vocea","Télécharger la voix"):tr("Browse voices","Ver voces","Vezi vocile","Parcourir les voix"),
            id>=0&&!VoicePacks.installed(r.getNoBackupFilesDir(),id)?()->{DownloadWork.voice(r,id);r.downloads();}:r::voices);
    }
    static void offerDictionary(Reader r,String code){
        if(!DictionaryPack.available(code)||DictionaryPack.installed(r,code))return;
        new FolioSheet.Builder(r).setTitle(Languages.label(code)+" · "+tr("Offline dictionary","Diccionario offline","Dicționar offline","Dictionnaire hors ligne"))
            .setMessage(tr("This downloads and indexes Wiktionary data. Depending on the language, it can use hundreds of MB or several GB. Wi-Fi is recommended. Start only if you have enough storage.","Descarga e indexa datos de Wikcionario. Puede ocupar cientos de MB o varios GB. Se recomienda Wi-Fi.","Descarcă date Wikționar. Poate ocupa sute de MB sau câțiva GB. Recomandăm Wi-Fi.","Télécharge des données Wiktionnaire. Plusieurs centaines de Mo ou Go peuvent être nécessaires. Wi-Fi recommandé."))
            .setPositiveButton(Ui.s(R.string.ui_download),(d,i)->{DownloadWork.dictionary(r,code);r.downloads();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
}
