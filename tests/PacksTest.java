package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.k2fsa.sherpa.onnx.*;
public class PacksTest {
    public static void main(String[] args)throws Exception{
        // Upstream Sharvard speaker 0 is male; speaker 1 is female.
        if(VoicePacks.speaker(100)!=0 || VoicePacks.speaker(101)!=1 ||
           !"Sol".equals(Neural.name(100)) || !"Luna".equals(Neural.name(101)) ||
           !"Luna".equals(Neural.storageName(100)) || !"Sol".equals(Neural.storageName(101)) ||
           !"Sol".equals(Neural.displayRecordingName("Luna")) || !"Luna".equals(Neural.displayRecordingName("Sol")))
            throw new AssertionError("Sharvard speaker labels or stable recording keys changed");
        File data=new File(args[0]),dir=Files.createTempDirectory("voices").toFile();
        try{
            VoicePacks.store(dir,100,new ByteArrayInputStream(new byte[2]),p->{});
            throw new AssertionError();
        }catch(IOException expected){if(VoicePacks.installed(dir,100))throw new AssertionError();}
        Set<Integer> hashes=new HashSet<>();
        for(int id:VoicePacks.IDS){
            if(!VoicePacks.installed(dir,id)){
                try(InputStream in=new FileInputStream(VoicePacks.file(new File("downloads/voices"),id))){
                    VoicePacks.store(dir,id,in,p->{});
                }
            }
            OfflineTts model=VoicePacks.create(data,dir,id);
            try{
                String text=id==103?"În dimineața aceea, lumina soarelui se strecura încet printre copacii de pe malul lacului.":
                    "Al amanecer, la luz del sol se filtraba entre los árboles de la plaza, en el centro de Madrid.";
                GeneratedAudio audio=model.generate(text,VoicePacks.speaker(id),1f);
                float[] samples=audio.getSamples();
                double energy=0;
                for(float s:samples)energy+=s*s;
                if(!Double.isFinite(energy)||energy<1||samples.length<22050||audio.getSampleRate()!=22050||
                   !hashes.add(Arrays.hashCode(samples)))throw new AssertionError();
                System.out.println(id+" OK "+samples.length);
                if(args.length>1)audio.save(args[1]+"/"+id+".wav");
            }finally{model.release();}
        }
    }
}
