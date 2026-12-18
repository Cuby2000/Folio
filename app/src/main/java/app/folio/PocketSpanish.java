package app.folio;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.zip.*;

/** Independent native Spanish Pocket TTS model with the publisher's included narrator. */
final class PocketSpanish {
    private static final String[] FILES={"lm_flow.int8.onnx","lm_main.int8.onnx","encoder.onnx","decoder.onnx","text_conditioner.onnx","vocab.json","token_scores.json","lola.wav"};
    private static File directory(Context c){return new File(c.getNoBackupFilesDir(),"pocket-es-d92afeb");}
    private static File install(Context c)throws IOException{
        File dir=directory(c),ready=new File(dir,"ready");
        boolean complete=ready.isFile();
        for(String f:FILES)complete&=new File(dir,f).length()>0;
        if(complete)return dir;
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create Spanish voice directory");
        if(dir.getUsableSpace()<230000000L)throw new IOException("Free at least 230 MB for Pocket Spanish");
        ready.delete();
        Set<String> remaining=new HashSet<>(Arrays.asList(FILES));
        try(ZipInputStream zip=new ZipInputStream(c.getAssets().open("speech/pocket-es.zip"))){
            byte[] buf=new byte[65536];
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(!remaining.remove(e.getName()))continue;
                File target=new File(dir,e.getName()),temp=new File(dir,e.getName()+".part");
                try{
                    try(FileOutputStream out=new FileOutputStream(temp)){
                        for(int count;(count=zip.read(buf))!=-1;)out.write(buf,0,count);
                        out.getFD().sync();
                    }
                    if(temp.length()==0)throw new IOException("Empty Pocket voice file");
                    Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
                }finally{temp.delete();}
            }
        }
        if(!remaining.isEmpty())throw new IOException("Missing Pocket voice files: "+remaining);
        if(!ready.createNewFile()&&!ready.isFile())throw new IOException("Cannot finish Pocket voice installation");
        return dir;
    }
    static OfflineTts create(Context c)throws IOException{
        File dir=install(c);
        OfflineTtsConfig cfg=new OfflineTtsConfig();
        cfg.getModel().setNumThreads(4);
        cfg.getModel().getPocket().setLmFlow(new File(dir,FILES[0]).getPath());
        cfg.getModel().getPocket().setLmMain(new File(dir,FILES[1]).getPath());
        cfg.getModel().getPocket().setEncoder(new File(dir,FILES[2]).getPath());
        cfg.getModel().getPocket().setDecoder(new File(dir,FILES[3]).getPath());
        cfg.getModel().getPocket().setTextConditioner(new File(dir,FILES[4]).getPath());
        cfg.getModel().getPocket().setVocabJson(new File(dir,FILES[5]).getPath());
        cfg.getModel().getPocket().setTokenScoresJson(new File(dir,FILES[6]).getPath());
        cfg.getModel().getPocket().setVoiceEmbeddingCacheCapacity(1);
        return new OfflineTts(null,cfg);
    }
    static GeneratedAudio generate(Context c,OfflineTts tts,String text,float speed)throws IOException{
        WaveData voice=WaveReader.Companion.readWave(new File(directory(c),"lola.wav").getAbsolutePath());
        if(voice.getSamples()==null||voice.getSamples().length==0||voice.getSampleRate()<8000)throw new IOException("Pocket Spanish reference unavailable");
        GenerationConfig g=new GenerationConfig();
        g.setReferenceAudio(voice.getSamples());
        g.setReferenceSampleRate(voice.getSampleRate());
        g.setSpeed(speed);
        g.setNumSteps(5);
        Map<String,String> extra=new HashMap<>();
        extra.put("temperature","0.7");
        extra.put("chunk_size","15");
        g.setExtra(extra);
        return tts.generateWithConfig(SpanishSpeech.prepare(text),g);
    }
}
