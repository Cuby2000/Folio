package app.folio;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.folio.Reader.*;

/** Main reading language, UI choice and optional packs are independent. */
final class LanguageSetup extends FolioScreen {
    final Reader r;final boolean first;final List<String> codes;
    Spinner choice;LinearLayout options;CheckBox translate,voice,dictionary,wifi;
    boolean completed;
    LanguageSetup(Reader r,boolean first){
        super(r);this.r=r;this.first=first;
        Set<String> all=new HashSet<>(Languages.dictionaryCodes());all.addAll(Languages.translations());
        all.addAll(Arrays.asList(Locale.getISOLanguages()));for(Catalog pack:Catalog.packs.values())all.add(pack.locale.getLanguage());all.remove("simple");
        codes=Languages.ordered(all,Ui.preferred().getLanguage());setCancelable(!first);setCanceledOnTouchOutside(false);
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(r);scroll.setFillViewport(true);scroll.setBackground(GlassUI.backdrop(r));
        LinearLayout root=r.box(true);r.pad(root,20,18);scroll.addView(root,-1,-2);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(20),i.top+r.dp(18),i.right+r.dp(20),i.bottom+r.dp(18));return in;});
        TextView brand=r.label("FOLIO",14,GlassUI.accent(),true);brand.setLetterSpacing(.18f);root.addView(brand);
        TextView title=r.label(first?"Welcome to Folio":"Language preferences",28,INK,true);title.setTypeface(r.display);root.addView(title);
        TextView intro=r.label("What is your main language? / ¿Cuál es tu idioma principal?",16,MUTED,false);r.pad(intro,0,12);root.addView(intro);
        String[] labels=new String[codes.size()];
        for(int i=0;i<labels.length;i++){Locale l=Locale.forLanguageTag(codes.get(i));labels[i]=l.getDisplayLanguage(l)+" · "+l.getDisplayLanguage(Locale.ENGLISH);}
        choice=new Spinner(r);choice.setAdapter(new ArrayAdapter<>(r,android.R.layout.simple_spinner_dropdown_item,labels));choice.setSelection(Languages.preferredIndex(codes,Ui.preferred().getLanguage()));root.addView(choice,-1,r.dp(54));
        options=r.box(true);GlassUI.raised(r,options,20);r.pad(options,14,12);root.addView(options,-1,-2);
        wifi=new CheckBox(r);wifi.setText("Use Wi-Fi only for optional downloads");wifi.setTextColor(INK);wifi.setChecked(true);root.addView(wifi,-1,-2);
        TextView note=r.label("Downloads are optional. You can install them later. Your books and saved audio will not change.",13,MUTED,false);r.pad(note,0,12);root.addView(note);
        root.addView(r.actionButton(first?"Continue":"Save language preferences",this::finishSetup,true),-1,-2);
        if(!first)root.addView(r.actionButton("Cancel",this::dismiss,false),-1,-2);
        setContentView(scroll);
        choice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){renderOptions();}public void onNothingSelected(AdapterView<?> p){}});
        renderOptions();
    }
    String code(){return codes.get(Math.max(0,choice.getSelectedItemPosition()));}
    CheckBox option(String title,String description,boolean enabled,boolean checked){
        CheckBox check=new CheckBox(r);check.setText(title);check.setTextColor(INK);check.setEnabled(enabled);check.setChecked(enabled&&checked);options.addView(check,-1,-2);
        TextView detail=r.label(description,13,MUTED,false);r.pad(detail,32,0);options.addView(detail,-1,-2);return check;
    }
    void renderOptions(){
        String code=code();Locale lang=Locale.forLanguageTag(code);options.removeAllViews();options.addView(r.label("Make Folio yours",19,INK,true));
        boolean builtin=UiTranslation.builtIn(code),supported=builtin||UiTranslation.supported(code);
        boolean previous=code.equals(Ui.interfaceCode())&&Ui.prefs().getBoolean("languageSetupComplete",false);
        translate=option("Use "+lang.getDisplayLanguage(lang)+" for the interface",builtin?"Built-in translations; newer labels may remain English.":supported?"Optional offline translation model. Machine-translated interface; some labels may remain English.":"Interface translation unavailable; keep English.",supported,code.equals("en")||code.equals("es")||previous);
        int id=SetupRules.narrator(lang);boolean available=id>=0,installed=available&&VoicePacks.installed(r.getNoBackupFilesDir(),id);
        voice=option("Install offline narrator voices",installed?"Included / already installed · "+Neural.name(id):available?Neural.name(id)+" · about "+((VoicePacks.size(id)+999999)/1000000)+" MB. Quality varies by language.":"No Folio voice pack for this language. Android voice library may offer alternatives.",available&&!installed,false);
        boolean dict=DictionaryPack.available(code),has=DictionaryPack.installed(r,code);
        dictionary=option("Install offline dictionary",has?"Already installed.":dict?"Wiktionary data; may use hundreds of MB or several GB.":Languages.dictionarySupported(code)?"Online dictionary available; no offline pack offered.":"No dictionary pack currently offered.",dict&&!has,false);
    }
    void finishSetup(){
        if(completed)return;completed=true;
        String selected=code();boolean use=translate.isChecked(),machine=use&&!UiTranslation.builtIn(selected)&&UiTranslation.supported(selected);
        boolean v=voice.isChecked(),d=dictionary.isChecked();
        Ui.prefs().edit().putString("mainLanguage",selected).putString("interfaceLanguage",use?selected:"en").putBoolean("machineInterface",machine).putBoolean("languageSetupComplete",true).putBoolean("wifiDownloads",wifi.isChecked()).commit();
        if(machine)DownloadWork.interfaceTranslation(r,selected);
        if(v)DownloadWork.voice(r,SetupRules.narrator(Locale.forLanguageTag(selected)));
        if(d)DownloadWork.dictionary(r,selected);
        if(v||d||machine)Ui.notifyUser("Optional language resources queued. See Downloads for progress.");
        dismiss();Ui.refresh();r.recreate();
    }
}
