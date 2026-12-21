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
    String selected;TextView choice;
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
        LinearLayout root=r.box(true);root.setGravity(Gravity.CENTER_VERTICAL);r.pad(root,20,20);scroll.addView(root,-1,-1);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(20),i.top+r.dp(20),i.right+r.dp(20),i.bottom+r.dp(20));return in;});
        TextView brand=r.label("FOLIO",14,GlassUI.accent(),true);brand.setLetterSpacing(.18f);root.addView(brand);
        TextView title=r.label(first?"Welcome to Folio":"Language preferences",28,INK,true);title.setTypeface(r.display);root.addView(title);
        TextView intro=r.label("What is your main language? / ¿Cuál es tu idioma principal?",16,MUTED,false);r.pad(intro,0,12);root.addView(intro);
        choice=r.actionButton("",this::chooseLanguage,false);choice.setTextColor(INK);choice.setBackground(r.round(MINT,14));root.addView(choice,-1,-2);
        root.addView(new Space(r),1,r.dp(20));
        root.addView(r.actionButton(first?"Continue":"Save language",this::finishSetup,true),-1,-2);
        if(!first)root.addView(r.actionButton("Cancel",this::dismiss,false),-1,-2);
        setContentView(scroll);renderChoice();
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
                row.setOnClickListener(v->{selected=code;dialog.dismiss();renderChoice();});results.addView(row,-1,-2);
            }
            if(results.getChildCount()==0)results.addView(r.label("No supported languages match.",14,MUTED,false));
        };
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){render.run();}public void afterTextChanged(Editable e){}});
        render.run();dialog.show();
    }
    void renderChoice(){
        String name=LanguagePack.nativeName(selected),english=LanguagePack.englishName(selected);
        choice.setText(name+(name.equalsIgnoreCase(english)?"":" · "+english)+"   ▾");
        choice.setContentDescription("Main language: "+name+". Choose language.");
    }
    void finishSetup(){
        if(completed)return;
        if(!SetupRules.needsStarterOffer(selected)){save(false);return;}
        String code=selected,name=LanguagePack.nativeName(code);
        List<Integer> voices=SetupRules.starterVoices(code);
        long bytes=LanguagePack.missingStarterVoiceBytes(r,code);
        boolean dict=LanguagePack.dictionary(code),dictReady=DictionaryPack.installed(r,code),translator=LanguagePack.translation(code);
        StringBuilder detail=new StringBuilder();
        detail.append("Offline dictionary: ").append(dictReady?"Already included or installed":dict?(DictionaryPack.bilingual(code)?"Download available · English definitions, translated offline when possible":"Download available"):"Online dictionary only for now");
        detail.append("\n\nOffline translator: ").append(translator?"English ↔ "+name:"Not available for this language");
        detail.append("\n\nStandard voices: ");
        if(voices.isEmpty())detail.append("No standard offline voices available");
        else{
            for(int i=0;i<voices.size();i++){if(i>0)detail.append(", ");detail.append(Neural.name(voices.get(i)));}
            detail.append(bytes>0?" · about "+((bytes+999999)/1000000)+" MB":" · already installed");
        }
        if(dict&&!dictReady)detail.append("\n\nThe dictionary may require substantial storage.");
        if(!voices.isEmpty()||dict||translator)detail.append("\n\nDownloads continue in the background"+(Ui.prefs().getBoolean("wifiDownloads",true)?" over Wi-Fi.":"."));
        FolioSheet.Builder prompt=new FolioSheet.Builder(r).setTitle("Download "+name+" resources?")
            .setMessage(detail.toString()).setNegativeButton("Not now",(d,i)->save(false))
            .setNeutralButton("Change language",(d,i)->chooseLanguage());
        if(bytes>0||dict&&!dictReady||translator)prompt.setPositiveButton("Download",(d,i)->save(true));
        prompt.show();
    }
    void save(boolean download){
        if(completed)return;completed=true;
        String code=selected;
        boolean builtin=UiTranslation.builtIn(code);
        boolean machine=!builtin&&UiTranslation.supported(code)&&(download||UiTranslation.ready(r,code));
        boolean wifi=Ui.prefs().getBoolean("wifiDownloads",true);
        Ui.prefs().edit().putString("mainLanguage",code).putString("interfaceLanguage",builtin||machine?code:"en")
            .putBoolean("machineInterface",machine).putBoolean("languageSetupComplete",true)
            .putBoolean("languageOnboardingV2",true).putBoolean("languageOnboardingV3",true).putBoolean("wifiDownloads",wifi).commit();
        if(download){LanguagePack.enqueueStarter(r,code);if(machine)DownloadWork.interfaceTranslation(r,code);}
        dismiss();Ui.refresh();r.recreate();
        if(download)Ui.notifyUser("Language resources queued. See Downloads for progress.");
    }
}
