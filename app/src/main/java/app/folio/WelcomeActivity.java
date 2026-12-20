package app.folio;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Build;
import android.os.LocaleList;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

/** A real first-launch destination. Never uses the platform Spinner or implicit text colors. */
public final class WelcomeActivity extends Activity {
    private static final int BG=0xff201d1b,CARD=0xff302a26,INK=0xfffaf3e9,SUB=0xffcec2b5,ACCENT=0xfff3ce9a,ON_ACCENT=0xff2b2118,LINE=0xff514840;
    private LinearLayout root,body,languageRows;
    private EditText search;
    private TextView next;
    private String selected="";
    private boolean second,editing;
    private CheckBox full,wifi;
    private final List<String> codes=LanguagePack.codes();
    int dp(float x){return Math.round(getResources().getDisplayMetrics().density*x);}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        editing=getIntent().getBooleanExtra("edit_language",false);
        if(!editing&&Ui.prefs().getBoolean("languageWelcomeComplete",false)){openReader();return;}
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if(saved!=null){selected=saved.getString("chosen","");second=saved.getBoolean("second");}
        else if(editing)selected=Ui.prefs().getString("mainLanguage","");
        if(!codes.contains(selected)){selected="";second=false;}
        if(second){details();if(saved!=null){if(full!=null)full.setChecked(saved.getBoolean("full"));wifi.setChecked(saved.getBoolean("wifi",true));}}
        else choose();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("chosen",selected);out.putBoolean("second",second);
        if(full!=null)out.putBoolean("full",full.isChecked());
        if(wifi!=null)out.putBoolean("wifi",wifi.isChecked());
        super.onSaveInstanceState(out);
    }
    GradientDrawable round(int fill,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));return t;
    }
    void space(LinearLayout l,int n){l.addView(new Space(this),1,dp(n));}
    void put(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    void base(){
        root=vertical();root.setBackgroundColor(BG);
        root.setPadding(dp(22),dp(14),dp(22),dp(16));
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            root.setPadding(i.left+dp(22),i.top+dp(14),i.right+dp(22),i.bottom+dp(12));return in;
        });
        setContentView(root);
        LinearLayout head=horizontal();TextView mark=text("F O L I O",14,ACCENT,true);
        head.addView(mark,new LinearLayout.LayoutParams(0,-2,1));
        TextView step=text(second?"02 / 02":"01 / 02",12,SUB,true);head.addView(step);put(root,head);space(root,16);
    }
    void heading(String title,String desc){
        TextView h=text(title,30,INK,true);h.setTypeface(Typeface.create("serif",Typeface.NORMAL));put(root,h);space(root,7);
        put(root,text(desc,15,SUB,false));space(root,16);
    }
    TextView button(String title,Runnable action,boolean primary){
        TextView t=text(title,16,primary?ON_ACCENT:INK,true);t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(54));t.setPadding(dp(12),dp(10),dp(12),dp(10));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),round(primary?ACCENT:CARD,17,primary?0:LINE),null));
        t.setFocusable(true);t.setOnClickListener(v->action.run());return t;
    }
    void choose(){
        second=false;full=null;wifi=null;base();
        heading("Choose your language","Choose the language you read or listen to most.");
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(16);search.setTextColor(INK);search.setHintTextColor(SUB);
        search.setHint("Search languages");search.setContentDescription("Search languages");search.setPadding(dp(15),dp(10),dp(15),dp(10));
        search.setBackground(round(CARD,14,LINE));search.setSelectAllOnFocus(false);put(root,search);space(root,10);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);languageRows=vertical();scroll.addView(languageRows,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        space(root,10);next=button("Continue",()->{if(!selected.isEmpty()){((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);details();}},true);put(root,next);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){renderLanguages(s.toString());}public void afterTextChanged(Editable e){}});
        root.setFocusableInTouchMode(true);root.requestFocus();renderLanguages("");
    }
    void section(String s){TextView t=text(s,12,ACCENT,true);t.setPadding(dp(3),dp(10),0,dp(8));put(languageRows,t);}
    boolean match(String code,String q){
        String all=LanguagePack.nativeName(code)+" "+LanguagePack.englishName(code)+" "+code;
        return all.toLowerCase(Locale.ROOT).contains(q);
    }
    void renderLanguages(String query){
        String q=query.trim().toLowerCase(Locale.ROOT);languageRows.removeAllViews();
        LinkedHashSet<String> first=new LinkedHashSet<>();String phone=Ui.phone().getLanguage();
        // Keep common languages first; add the device language to that group if supported.
        for(String code:Arrays.asList("en","es","fr","de","ar","pt","it","zh","ja","ko","hi","ru"))if(codes.contains(code))first.add(code);
        if(codes.contains(phone))first.add(phone);
        boolean shown=false;
        if(q.isEmpty()){section("POPULAR LANGUAGES");for(String code:first){row(code);shown=true;}section("ALL OTHER LANGUAGES");}
        for(String code:codes)if((!q.isEmpty()||!first.contains(code))&&match(code,q)){row(code);shown=true;}
        if(!shown)put(languageRows,text("No matching language with a Folio voice.",15,SUB,false));
        next.setEnabled(!selected.isEmpty());next.setAlpha(selected.isEmpty()?.45f:1f);
    }
    void row(String code){
        boolean chosen=code.equals(selected);String nativeName=LanguagePack.nativeName(code),english=LanguagePack.englishName(code);
        LinearLayout item=horizontal();item.setPadding(dp(14),dp(11),dp(14),dp(11));item.setMinimumHeight(dp(62));
        item.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),round(CARD,14,chosen?ACCENT:LINE),null));
        LinearLayout names=vertical();TextView main=text(nativeName,19,INK,true);
        main.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);names.addView(main);
        String secondary=(nativeName.equalsIgnoreCase(english)?"":english+" · ")+LanguagePack.count(code)+" voices"+(code.equals(Ui.phone().getLanguage())?" · Device language":"");
        names.addView(text(secondary,13,SUB,false));item.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        TextView indicator=text(chosen?"✓":"○",22,chosen?ACCENT:SUB,true);indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(indicator);
        item.setContentDescription(nativeName+", "+secondary);item.setSelected(chosen);item.setFocusable(true);
        item.setOnClickListener(v->{selected=code;renderLanguages(search.getText().toString());});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);languageRows.addView(item,lp);
    }
    CheckBox check(String label,boolean checked){
        CheckBox c=new CheckBox(this);c.setText(label);c.setTextColor(INK);c.setTextSize(16);c.setChecked(checked);c.setMinHeight(dp(48));
        c.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ACCENT,SUB}));return c;
    }
    void detailLine(LinearLayout panel,String title,String desc){
        space(panel,10);put(panel,text(title,16,INK,true));space(panel,3);put(panel,text(desc,14,SUB,false));
    }
    void details(){
        second=true;base();
        heading(LanguagePack.nativeName(selected),"Set up your reading experience.");
        ScrollView scroll=new ScrollView(this);body=vertical();scroll.addView(body,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        boolean included=LanguagePack.included(selected);
        LinearLayout panel=vertical();panel.setPadding(dp(16),dp(14),dp(16),dp(16));panel.setBackground(round(CARD,18,LINE));put(body,panel);
        if(included){
            put(panel,text("Ready to read",21,INK,true));
            detailLine(panel,"English and Spanish packs","Included voices are ready to use. Remaining offline voice models, dictionaries and English–Spanish translation prepare automatically over Wi-Fi after setup. You can remove downloaded resources in Settings.");
        }else{
            boolean dict=LanguagePack.dictionary(selected),trans=LanguagePack.translation(selected);
            put(panel,text(dict&&trans?"Full language pack":"Available language pack",21,INK,true));
            full=check("Install language pack",false);put(panel,full);
            long bytes=LanguagePack.missingVoiceBytes(this,selected);
            detailLine(panel,"All "+LanguagePack.count(selected)+" Folio voices",LanguagePack.models(selected).size()+" shared model packs · "+(bytes==0?"Voice files already available":String.format(Locale.ROOT,"%.0f MB of voice downloads",bytes/1000000.0)));
            detailLine(panel,"Dictionary",dict?"Offline dictionary · may use hundreds of MB or several GB":Languages.dictionarySupported(selected)?"Online dictionary only · no offline pack available":"No supported dictionary pack for this language yet");
            detailLine(panel,"Translator",trans?"Offline translation model · translate to and from English":"Offline translation model not offered for this language");
            space(panel,8);put(panel,text("Downloads run in the background. You can skip this and install resources later.",13,SUB,false));
        }
        space(body,10);wifi=check("Use Wi-Fi only for optional downloads",Ui.prefs().getBoolean("wifiDownloads",true));put(body,wifi);
        space(body,10);
        String ui=editing?LanguagePack.nativeName(Ui.locale().getLanguage()):Arrays.asList("en","es","ro","fr").contains(selected)?LanguagePack.nativeName(selected):"English";
        put(body,text("Interface: "+ui+". Your reading language is saved separately from the interface language.",14,SUB,false));
        space(root,12);put(root,button(included?"Get started":"Continue",this::finishSetup,true));space(root,8);put(root,button("Change language",this::choose,false));
    }
    void finishSetup(){
        boolean install=full!=null&&full.isChecked();
        boolean useWifi=wifi.isChecked();
        android.content.SharedPreferences.Editor edit=Ui.prefs().edit().putString("mainLanguage",selected).putBoolean("languageWelcomeComplete",true).putBoolean("wifiDownloads",useWifi);
        if(!edit.commit()){Toast.makeText(this,"Could not save language. Please retry.",Toast.LENGTH_LONG).show();return;}
        if(install)LanguagePack.enqueue(getApplicationContext(),selected);
        if(!editing){
            String interfaceCode=Arrays.asList("en","es","ro","fr").contains(selected)?selected:"en";
            if(Build.VERSION.SDK_INT>=33)getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags(interfaceCode));
            else Ui.prefs().edit().putString("languageOverride",interfaceCode).apply();
        }
        Ui.refresh();openReader();
    }
    void openReader(){
        Intent i=new Intent(this,Reader.class).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);finish();
    }
    @Override public void onBackPressed(){if(second)choose();else super.onBackPressed();}
}
