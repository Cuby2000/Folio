package app.folio;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.os.*;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.*;

public final class Ui extends Application {
    private static Ui app;
    private static volatile Context strings;
    private static final String[] codes={"","en","es","ro","fr"};
    private static final ExecutorService downloads=Executors.newSingleThreadExecutor();
    private static volatile int downloading=-1,percent;
    static String s(int id){return strings.getString(id);}
    static String format(int id,Object... args){return strings.getString(id,args);}
    public void onCreate(){super.onCreate();app=this;refresh();Diagnostics.install(this);}
    public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);refresh();}
    static SharedPreferences prefs(){return app.getSharedPreferences("state",0);}
    static String manual(){
        if(Build.VERSION.SDK_INT>=33){
            LocaleList selected=app.getSystemService(LocaleManager.class).getApplicationLocales();
            return selected.isEmpty()?"":selected.get(0).getLanguage();
        }
        return prefs().getString("languageOverride","");
    }
    static Locale phone(){
        if(Build.VERSION.SDK_INT>=33)return app.getSystemService(LocaleManager.class).getSystemLocales().get(0);
        return Resources.getSystem().getConfiguration().getLocales().get(0);
    }
    static String voice(int id){return id<0?s(R.string.ui_phone):Neural.name(id);}
    static String language(String code){
        if(code.isEmpty())return s(R.string.ui_source);
        return Locale.forLanguageTag(code).getDisplayLanguage(locale());
    }
    static Locale preferred(){
        String code=manual();
        return code.isEmpty()?phone():Locale.forLanguageTag(code);
    }
    static Locale locale(){return strings.getResources().getConfiguration().getLocales().get(0);}
    static Locale displayLocale(){
        Locale desired=preferred();
        return Arrays.asList(codes).contains(desired.getLanguage())?desired:Locale.ENGLISH;
    }
    static Context localized(Context base){
        // Override only locale. Copying the entire configuration freezes the initial orientation.
        Configuration c=new Configuration();
        c.setLocale(displayLocale());
        return base.createConfigurationContext(c);
    }
    static void refresh(){strings=localized(app);}
    static void languages(Reader r){
        String[] labels={s(R.string.system)+" · "+phone().getDisplayName(locale()),
            "English","Español","Română","Français"};
        new FolioSheet.Builder(r).setTitle(s(R.string.language))
            .setSingleChoiceItems(labels,Arrays.asList(codes).indexOf(manual()),(d,i)->{
                d.dismiss();
                if(codes[i].equals(manual()))return;
                if(Build.VERSION.SDK_INT>=33){
                    app.getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags(codes[i]));
                    // Choosing the current system language may not cause a configuration change.
                    r.getWindow().getDecorView().postDelayed(()->{
                        if(!r.isDestroyed() && !r.isFinishing())r.recreate();
                    },350);
                }else{
                    prefs().edit().putString("languageOverride",codes[i]).apply();
                    refresh();r.recreate();
                }
            }).setNegativeButton(s(R.string.ui_cancel),null).show();
    }
    static int preferredVoice(){return SetupRules.narrator(preferred());}
    static String voiceStatus(){
        int id=preferredVoice();
        if(id<0)return s(R.string.voice_missing);
        String state=downloading==id?percent+"%":VoicePacks.installed(app.getNoBackupFilesDir(),id)?
            s(R.string.voice_ready):s(R.string.ui_download)+" · "+(VoicePacks.size(id)+999999)/1000000+" MB";
        return Neural.name(id)+" · "+state;
    }
    static void notifyUser(String text){
        new Handler(Looper.getMainLooper()).post(()->{
            if(!FolioScreen.banner(text))Toast.makeText(app,text,Toast.LENGTH_LONG).show();
        });
    }
    static void prepare(){
        refresh();
        int id=preferredVoice();
        if(!prefs().getBoolean("autoVoice",true) || !PremiumVoice.is(id) || downloading==id || VoicePacks.installed(app.getNoBackupFilesDir(),id))return;
        downloading=id;percent=0;
        notifyUser(s(R.string.ui_downloading)+Neural.name(id)+" · "+(VoicePacks.size(id)+999999)/1000000+" MB");
        Handler main=new Handler(Looper.getMainLooper());
        downloads.execute(()->{
            try{
                VoicePacks.download(app.getNoBackupFilesDir(),id,p->{if(downloading==id)percent=p;});
                main.post(()->notifyUser(s(R.string.voice_ready)+" · "+Neural.name(id)));
            }catch(Exception e){
                main.post(()->notifyUser(s(R.string.voice_error)+" · "+Neural.name(id)+". "+VoicePacks.failure(e)));
            }finally{if(downloading==id)downloading=-1;}
        });
    }
    static final int[] shelves={R.string.ui_starter_books,R.string.ui_self_help,R.string.ui_memoirs,R.string.ui_stories,R.string.ui_ideas};
    static String icon(String key){
        switch(key){
            case "Close":return s(R.string.ui_close);
            case "Saved audio":return Ui.s(R.string.ui_saved_audio);
            case "Reading tools":return s(R.string.settings);
            case "Library":return Ui.s(R.string.ui_library);
            case "Add document":return Ui.s(R.string.ui_add_document);
            case "Previous sentence":return Ui.s(R.string.ui_previous_sentence);
            case "Play":return Ui.s(R.string.ui_play);
            case "Next sentence":return Ui.s(R.string.ui_next_sentence);
            case "Pause":return Ui.s(R.string.ui_pause);
            case "Download":return Ui.s(R.string.ui_download);
            default:return key;
        }
    }
}
