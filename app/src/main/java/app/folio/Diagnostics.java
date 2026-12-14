package app.folio;

import android.content.*;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

final class Diagnostics {
    static void install(Context context){
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{
                // Do not include exception messages: those can contain document contents or paths.
                StringBuilder report=new StringBuilder(new Date().toString()).append("\n").append(error.getClass().getName()).append("\n");
                Throwable cause=error;for(int depth=0;cause!=null&&depth<3;depth++,cause=cause.getCause()){
                    report.append(cause.getClass().getName()).append("\n");
                    StackTraceElement[] frames=cause.getStackTrace();for(int i=0;i<Math.min(24,frames.length);i++)report.append(frames[i]).append("\n");
                }
                Files.write(new File(context.getNoBackupFilesDir(),"last-crash.txt").toPath(),report.toString().getBytes(StandardCharsets.UTF_8));
            }catch(Throwable ignored){}
            if(previous!=null)previous.uncaughtException(thread,error);
        });
    }
    static String report(Reader r){
        String version="unknown";try{version=r.getPackageManager().getPackageInfo(r.getPackageName(),0).versionName;}catch(Exception ignored){}
        String result="Folio "+version+"\nAndroid "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")\nDevice "+Build.MANUFACTURER+" "+Build.MODEL+
            "\nAvailable storage "+Reader.mb(r.getFilesDir().getUsableSpace())+"\nLibrary entries "+r.getSharedPreferences("books",0).getAll().size()+
            "\nApp locale "+Ui.locale().toLanguageTag()+"\nWi-Fi-only new downloads "+Ui.prefs().getBoolean("wifiDownloads",false);
        File crash=new File(r.getNoBackupFilesDir(),"last-crash.txt");
        if(crash.isFile()&&crash.length()<65536)try{result+="\n\nLast crash (no messages):\n"+new String(Files.readAllBytes(crash.toPath()),StandardCharsets.UTF_8);}catch(IOException ignored){}
        return result;
    }
    static void show(Reader r){
        String text=report(r);new FolioSheet.Builder(r).setTitle("Diagnostics").setMessage(text)
            .setPositiveButton("Copy report",(d,i)->{((ClipboardManager)r.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Folio diagnostics",text));Ui.notifyUser("Report copied. Review it before sharing.");})
            .setNeutralButton("Clear crash record",(d,i)->new File(r.getNoBackupFilesDir(),"last-crash.txt").delete()).setNegativeButton(Ui.s(R.string.ui_close),null).show();
    }
}
