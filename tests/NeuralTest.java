package app.folio;

import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.tukaani.xz.XZInputStream;

public class NeuralTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("folio-voice");
        try(ZipFile apk=new ZipFile(args[0]);
            InputStream model=new XZInputStream(apk.getInputStream(apk.getEntry("assets/speech/model.xz")),32768);
            ZipInputStream files=new ZipInputStream(apk.getInputStream(apk.getEntry("assets/speech/english.zip")))){
            Files.copy(model,dir.resolve("model.int8.onnx"));
            for(ZipEntry e;(e=files.getNextEntry())!=null;){
                Path p=dir.resolve(e.getName()).normalize();
                if(!p.startsWith(dir))throw new IOException();
                Files.createDirectories(p.getParent());
                Files.copy(files,p);
            }
            for(int id:Neural.IDS)if(apk.getEntry("assets/previews/"+id+".mp3").getMethod()!=0)throw new AssertionError();
        }
        Set<Integer> distinct=new HashSet<>();
        for(String lang:new String[]{"en-us","en"}){
            OfflineTts t=Neural.create(dir.toFile(),lang);
            for(int id:Neural.IDS){
                if((id>=20)!=lang.equals("en"))continue;
                GeneratedAudio audio=t.generate("She set her mug on the windowsill and listened.",id,1f);
                float[] pcm=audio.getSamples();
                double sum=0;
                for(float sample:pcm)sum+=sample*sample;
                if(audio.getSampleRate()!=24000 || pcm.length<12000 || !Double.isFinite(sum)
                   || sum<1 || !distinct.add(Arrays.hashCode(pcm)))throw new AssertionError();
                System.out.println(Neural.name(id)+" "+pcm.length+" samples");
            }
            t.release();
        }
    }
}
