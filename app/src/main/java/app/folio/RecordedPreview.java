package app.folio;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import java.io.IOException;

/** Short, uncompressed-in-APK MP3s. No model, network or cache directory needed. */
final class RecordedPreview {
    private MediaPlayer player;

    static boolean useRecording(int style,String path){return style==0&&path!=null;}

    static String standard(int id){
        if(id>=0&&id<100)return "previews/kokoro/"+id+".mp3";
        if((id>=100&&id<=103)||(id>=200&&id<=219)||id==230)return "previews/"+id+".mp3";
        return null;
    }

    static String forVoice(int ref,String language){
        if(!ModelVoices.valid(ref,language))return null;
        int raw=ModelVoices.raw(ref);
        // Supertonic and Qwen overlap in the 210–219 range.
        if(ModelVoices.model(ref)==ModelVoices.QWEN)
            return "previews/qwen/"+language+"-"+raw+".mp3";
        return standard(raw);
    }

    static String hint(){
        return Reader.tr("Tap Play to hear your settings. With both off, a recording plays when available. Hold Play for a generated sample.",
            "Toca Reproducir para escuchar tus ajustes. Con ambos desactivados se usa una grabación si está disponible. Mantén pulsado para generar una muestra.",
            "Apasă Redă pentru a asculta setările. Cu ambele dezactivate se folosește o înregistrare, dacă există. Ține apăsat pentru a genera o mostră.",
            "Touchez Lecture pour entendre vos réglages. Si les deux sont désactivés, un extrait enregistré est utilisé si disponible. Maintenez pour générer un extrait.");
    }

    static String playing(){
        return Reader.tr("Playing recorded sample","Reproduciendo muestra grabada",
            "Se redă mostra înregistrată","Lecture de l’extrait enregistré");
    }

    boolean play(Context context,String path,Runnable started,Runnable finished,Runnable failed){
        stop();
        if(path==null)return false;
        try(AssetFileDescriptor fd=context.getAssets().openFd(path)){
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            player.setOnPreparedListener(p->{
                if(p!=player)return;
                try{p.start();}
                catch(IllegalStateException e){stop();failed.run();return;}
                started.run();
            });
            player.setOnCompletionListener(p->{if(p==player){stop();finished.run();}});
            player.setOnErrorListener((p,what,extra)->{
                if(p==player){stop();failed.run();}
                return true;
            });
            player.prepareAsync();
            return true;
        }catch(IOException|RuntimeException e){
            stop();
            return false;
        }
    }

    void stop(){
        MediaPlayer old=player;
        player=null;
        if(old!=null)old.release();
    }
}
