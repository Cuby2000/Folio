package app.folio;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

/** The APK contains the signed, verified shared Supertonic 3 model; only EN/ES are exposed here. */
final class PremiumVoice {
    static final String[] FILES={"duration_predictor.int8.onnx","text_encoder.int8.onnx","vector_estimator.int8.onnx","vocoder.int8.onnx","tts.json","unicode_indexer.bin","voice.bin"};
    static boolean is(int id){return id>=200&&id<220;}
    static boolean studio(int id){return is(id)&&id>=210;}
    static String[] files(boolean studio){
        String[] names=FILES.clone();
        if(studio)for(int j=0;j<4;j++)names[j]=names[j].replace(".int8","");
        return names;
    }
    static String lang(int id){return id>=210?"es":"en";}
    static int sid(int id){return (id-200)%10;}
    static String name(int id){int j=sid(id);return ("es".equals(lang(id))?"Español":"English")+" · "+(j<5?"F"+(j+1):"M"+(j-4))+" · "+(studio(id)?"Natural Spanish v2":"Supertonic");}
    static File install(Context c,boolean studio)throws IOException{
        String[] files=files(studio);
        File dir=new File(c.getNoBackupFilesDir(),studio?"supertonic3-20260511-es-fp32":"supertonic3-20260511-int8");
        File flag=new File(dir,"ready");
        boolean complete=flag.isFile();
        for(String file:files)complete&=new File(dir,file).length()>0;
        if(complete)return dir;
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot prepare voice storage");
        if(dir.getUsableSpace()<(studio?480000000L:180000000L))throw new IOException("Free at least "+(studio?480:180)+" MB to prepare the included voices");
        flag.delete();
        Set<String> expected=new HashSet<>(Arrays.asList(files));
        try(ZipInputStream zip=new ZipInputStream(c.getAssets().open(studio?"speech/supertonic3-es-studio.zip":"speech/supertonic3.zip"))){
            byte[] buf=new byte[65536];
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                String name=e.getName();
                if(!expected.remove(name))continue;
                File dest=new File(dir,name),temp=new File(dir,name+".part");
                try{
                    try(FileOutputStream out=new FileOutputStream(temp)){
                        for(int count;(count=zip.read(buf))!=-1;)out.write(buf,0,count);
                        out.getFD().sync();
                    }
                    if(temp.length()==0)throw new IOException("Incomplete voice model: "+name);
                    Files.move(temp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }finally{temp.delete();}
            }
        }
        if(!expected.isEmpty())throw new IOException("Included voice model incomplete: "+expected);
        if(!flag.createNewFile()&&!flag.isFile())throw new IOException("Cannot finish voice installation");
        return dir;
    }
    static OfflineTts create(Context c,int id)throws IOException{
        boolean studio=studio(id);
        String[] files=files(studio);
        File dir=install(c,studio);
        OfflineTtsConfig config=new OfflineTtsConfig();
        config.getModel().setNumThreads(4);
        config.setMaxNumSentences(1);
        OfflineTtsSupertonicModelConfig m=config.getModel().getSupertonic();
        m.setDurationPredictor(new File(dir,files[0]).getAbsolutePath());
        m.setTextEncoder(new File(dir,files[1]).getAbsolutePath());
        m.setVectorEstimator(new File(dir,files[2]).getAbsolutePath());
        m.setVocoder(new File(dir,files[3]).getAbsolutePath());
        m.setTtsJson(new File(dir,files[4]).getAbsolutePath());
        m.setUnicodeIndexer(new File(dir,files[5]).getAbsolutePath());
        m.setVoiceStyle(new File(dir,files[6]).getAbsolutePath());
        OfflineTts tts=new OfflineTts(null,config);
        if(tts.numSpeakers()<10){tts.release();throw new IOException("Unexpected Supertonic speaker count");}
        return tts;
    }
    static GeneratedAudio generate(OfflineTts tts,String text,int id,float speed){
        GenerationConfig config=new GenerationConfig();
        config.setSid(sid(id));
        boolean spanish=studio(id);
        String normalized=spanish?SpanishSpeech.prepare(text):text;
        config.setSpeed(spanish?SpanishSpeech.pace(normalized,speed):speed);
        config.setNumSteps(12);
        Map<String,String> extra=new HashMap<>();
        extra.put("lang",lang(id));
        if(spanish){
            // Avoid a second arbitrary split of Folio's existing 360-character passages.
            extra.put("max_len","360");
            extra.put("silence_duration","0.18");
        }
        config.setExtra(extra);
        return tts.generateWithConfig(normalized,config);
    }
}
