package app.folio;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import static app.folio.Reader.*;

/** Onboarding uses only supported speech languages, with an accessible themed search. */
final class LanguageSetup extends FolioScreen {
    final Reader r;final boolean first;final List<String> codes=LanguagePack.codes();
    String selected;TextView choice;LinearLayout options;CheckBox translate,pack,wifi;
    boolean completed;
    LanguageSetup(Reader r,boolean first){
        super(r);this.r=r;this.first=first;
        String main=Ui.preferred().getLanguage();selected=codes.contains(main)?main:"en";
        setCancelable(!first);setCanceledOnTouchOutside(false);
    }
    static ArrayAdapter<String> adapter(Reader r,List<String> labels){
        return new ArrayAdapter<String>(r,android.R.layout.simple_spinner_item,labels){
            @Override public View getView(int position,View recycled,android.view.ViewGroup parent){return label(position);}
            @Override public View getDropDownView(int position,View recycled,android.view.ViewGroup parent){return label(position);}
            TextView label(int position){TextView t=r.label(getItem(position),16,INK,false);r.pad(t,14,12);t.setMinHeight(r.dp(48));t.setBackgroundColor(PAPER);return t;}
        };
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(r);scroll.setFillViewport(true);scroll.setBackground(GlassUI.backdrop(r));
        LinearLayout root=r.box(true);r.pad(root,20,20);scroll.addView(root,-1,-2);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(20),i.top+r.dp(20),i.right+r.dp(20),i.bottom+r.dp(20));return in;});
        TextView brand=r.label("FOLIO",14,GlassUI.accent(),true);brand.setLetterSpacing(.18f);root.addView(brand);
        TextView title=r.label(first?"Welcome to Folio":"Language preferences",28,INK,true);title.setTypeface(r.display);root.addView(title);
        TextView intro=r.label("What is your main language? / ¿Cuál es tu idioma principal?",16,MUTED,false);r.pad(intro,0,12);root.addView(intro);
        choice=r.actionButton("",this::chooseLanguage,false);choice.setTextColor(INK);choice.setBackground(r.round(MINT,14));root.addView(choice,-1,-2);
        root.addView(new Space(r),1,r.dp(12));
        options=r.box(true);GlassUI.raised(r,options,20);r.pad(options,14,12);root.addView(options,-1,-2);
        wifi=new CheckBox(r);wifi.setText("Use Wi-Fi only for optional downloads");wifi.setTextColor(INK);wifi.setChecked(Ui.prefs().getBoolean("wifiDownloads",true));root.addView(wifi,-1,-2);
        TextView note=r.label("No downloads are required to start. Your books, notes and saved audio stay unchanged. You can change languages and install resources later in Settings.",13,MUTED,false);r.pad(note,0,12);root.addView(note);
        root.addView(r.actionButton(first?"Continue":"Save language preferences",this::finishSetup,true),-1,-2);
        if(!first)root.addView(r.actionButton("Cancel",this::dismiss,false),-1,-2);
        setContentView(scroll);renderOptions();
    }
    void chooseLanguage(){
        LinearLayout panel=r.box(true);EditText search=Controls.input(r);search.setSingleLine(true);search.setTextColor(INK);search.setHintTextColor(MUTED);search.setHint("Search languages");r.pad(search,12,8);panel.addView(search,-1,-2);
        LinearLayout results=r.box(true);ScrollView sc=new ScrollView(r);sc.addView(results,-1,-2);
        panel.addView(sc,-1,r.dp(Math.min(360,Math.max(160,r.getResources().getConfiguration().screenHeightDp/2))));
        final FolioSheet dialog=new FolioSheet.Builder(r).setTitle("Choose your main language").setView(panel).setNegativeButton("Cancel",null).create();
        Runnable render=()->{
            results.removeAllViews();String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for(String code:codes){
                String nativeName=LanguagePack.nativeName(code),englishName=LanguagePack.englishName(code);
                if(!(nativeName+" "+englishName+" "+code).toLowerCase(Locale.ROOT).contains(query))continue;
                String text=nativeName+(nativeName.equalsIgnoreCase(englishName)?"":" · "+englishName);
                if(code.equals(Ui.phone().getLanguage()))text+=" · phone language";
                if(code.equals(selected))text="✓ "+text;
                TextView row=r.label(text,16,INK,code.equals(selected));r.pad(row,12,12);row.setMinHeight(r.dp(48));row.setBackground(GlassUI.ripple(r,r.round(code.equals(selected)?MINT:PAPER,12)));row.setFocusable(true);
                row.setOnClickListener(v->{selected=code;dialog.dismiss();renderOptions();});results.addView(row,-1,-2);
            }
            if(results.getChildCount()==0)results.addView(r.label("No supported languages match.",14,MUTED,false));
        };
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){render.run();}public void afterTextChanged(Editable e){}});
        render.run();dialog.show();
    }
    CheckBox option(String title,String description,boolean enabled,boolean checked){
        CheckBox check=new CheckBox(r);check.setText(title);check.setTextColor(INK);check.setEnabled(enabled);check.setChecked(enabled&&checked);options.addView(check,-1,-2);
        TextView detail=r.label(description,13,MUTED,false);r.pad(detail,32,0);options.addView(detail,-1,-2);return check;
    }
    void renderOptions(){
        String code=selected;String name=LanguagePack.nativeName(code);
        choice.setText(name+" · "+LanguagePack.englishName(code)+"   ▾");choice.setContentDescription("Main language: "+name+". Choose language.");
        options.removeAllViews();options.addView(r.label("Make Folio yours",19,INK,true));
        boolean builtin=UiTranslation.builtIn(code),supported=builtin||UiTranslation.supported(code);
        boolean previous=code.equals(Ui.interfaceCode())&&Ui.prefs().getBoolean("languageSetupComplete",false);
        translate=option("Use "+name+" for the interface",builtin?"Built-in translations; newer labels may remain English.":supported?"Optional offline translation model. Some labels may remain English.":"Interface translation unavailable; keep English.",supported,code.equals("en")||code.equals("es")||previous);
        long bytes=LanguagePack.missingVoiceBytes(r,code);
        boolean qwen=Arrays.asList(Director.LANGUAGES).contains(code);
        String detail=(LanguagePack.count(code)>0?LanguagePack.count(code)+" standard voices":"No standard voices")+(qwen?" · Ultra Natural Voices supported":"")+(bytes>0?" · about "+((bytes+999999)/1000000)+" MB of additional voice files":LanguagePack.count(code)>0?" · standard voice models already included or installed":"")+(DictionaryPack.installed(r,code)?"\nOffline dictionary "+(DictionaryPack.bundled(r,code)?"included.":"installed."):LanguagePack.dictionary(code)?"\nOffline dictionary available (may need several GB).":"\nOffline dictionary not offered.")+(LanguagePack.translation(code)?" Offline translation models available.":"");
        pack=option("Install missing language resources",detail,bytes>0||LanguagePack.dictionary(code)&&!DictionaryPack.installed(r,code)||LanguagePack.translation(code),false);
    }
    void finishSetup(){
        if(completed)return;completed=true;
        boolean use=translate.isChecked(),machine=use&&!UiTranslation.builtIn(selected)&&UiTranslation.supported(selected);
        boolean full=pack.isChecked();
        Ui.prefs().edit().putString("mainLanguage",selected).putString("interfaceLanguage",use?selected:"en").putBoolean("machineInterface",machine).putBoolean("languageSetupComplete",true).putBoolean("languageOnboardingV2",true).putBoolean("wifiDownloads",wifi.isChecked()).commit();
        if(machine)DownloadWork.interfaceTranslation(r,selected);
        if(full)LanguagePack.enqueue(r,selected);
        if(full||machine)Ui.notifyUser("Optional language resources queued. See Downloads for progress.");
        dismiss();Ui.refresh();r.recreate();
    }
}
