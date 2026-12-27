package app.folio;
import java.util.*;
public class CastTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static List<List<Cast.Part>> plan(List<String> text,String lang){
        int narrator=VoicePolicy.select(lang,true,null,id->true);
        return Cast.plan(text,lang,VoicePolicy.pool(narrator,id->true));
    }
    public static void main(String[] args){
        List<List<Cast.Part>> p=plan(Arrays.asList("A young woman named Mara met an elderly man named Esteban.", "Mara said, “Hello!”", "Esteban whispered, “Welcome.”", "Mara said, “Again!”"),"en");
        check(p.get(0).get(0).character.equals("Narrator"));
        Cast.Part a=p.get(1).get(1),b=p.get(2).get(1);
        check(a.character.equals("Mara")&&b.character.equals("Esteban")&&a.voice!=b.voice&&a.pitch==1f&&b.pitch==1f);
        check(a.voice==p.get(3).get(1).voice);
        p=plan(Arrays.asList("Un niño llamado Leo conoció a una anciana llamada Ana.", "Leo dijo: «Hola.»", "—Bienvenido —dijo Ana."),"es");
        check(p.get(1).get(1).character.equals("Leo"));
        check(p.get(2).get(0).character.equals("Ana"));
        check(p.get(2).get(1).text.endsWith("."));
        check(p.get(1).get(1).voice!=p.get(2).get(0).voice);
        p=plan(Arrays.asList("Mara said, “First sentence.", "Second sentence.”", "Normal narration."),"en");
        check(p.get(1).get(0).character.equals("Mara"));
        check(p.get(2).get(0).character.equals("Narrator"));
        List<String> demo=Arrays.asList(Cast.ES_TEXT.split("\\n\\n"));
        List<List<Cast.Part>> lab=plan(Passages.split(Cast.ES_TEXT),"es");
        List<List<Cast.Part>> book=plan(Passages.split(String.join("\n\n",demo)),"es");
        check(Cast.signature(lab,"es",210).equals(Cast.signature(book,"es",210)));
        check(lab.stream().flatMap(List::stream).map(part->part.voice).distinct().count()==4);
        check(lab.stream().flatMap(List::stream).noneMatch(part->part.voice==230));
        List<String> lines=Arrays.asList("Amy said, “First.”","Ben said, “Second.”",
            "“Anonymous.”","She said, “Later.”","Chapter II","Ben said, “Again.”","Cara said, “Last.”");
        for(int total=1;total<=6;total++){
            List<Integer> pool=Arrays.asList(200,201,202,203,204,205).subList(0,total);
            p=Cast.plan(lines,"en",pool);
            check(p.get(2).get(0).voice==200&&p.get(3).get(1).voice==200);
            check(p.get(1).get(1).voice==p.get(5).get(1).voice);
            check(p.get(1).get(1).variation==(total==1?1:0));
            check(p.stream().flatMap(List::stream).map(part->part.voice).distinct().count()==Math.min(total,4));
            check(p.stream().flatMap(List::stream).filter(part->part.variation>0).map(part->part.character).distinct().count()==Math.max(0,4-total));
            check(Cast.signature(p,"en",200).equals(Cast.signature(Cast.plan(lines,"en",pool),"en",200)));
            if(total<4){
                Cast.Part v=p.get(6).get(1);
                check(v.pitch>.92&&v.pitch<1.08&&v.pitch!=1&&v.pace!=1);
                short[] pcm={5000,-5000,15000,-15000,2000};
                short[] copy=pcm.clone();v.shape(copy,24000);check(!Arrays.equals(copy,pcm));
            }
        }
        check(!Cast.signature(Cast.plan(lines,"en",Arrays.asList(200,201)),"en",200)
            .equals(Cast.signature(Cast.plan(lines,"en",Arrays.asList(200,202)),"en",200)));
        check(VoicePolicy.select("es",false,null,id->true)==230);
        check(VoicePolicy.select("es",true,null,id->true)==210);
        check(VoicePolicy.select("es",true,230,id->true)==230);
        check(VoicePolicy.select("en",true,207,id->true)==207);
        check(VoicePolicy.select("en",false,-1,id->true)==-1);
        check(VoicePolicy.select("fr",false,null,id->id==30)==30);
        check(VoicePolicy.select("fr",false,null,id->id==200)==-1);
        check(VoicePolicy.select("ro",false,null,id->false)==-1);
        check(VoicePolicy.optional("es",210,id->false)==-1);
        check(VoicePolicy.optional("es",100,id->id==100)>=102);
        check(VoicePolicy.pool(101,id->id==102).equals(Arrays.asList(101,100,102)));
        check(VoicePolicy.pool(230,id->true).equals(Collections.singletonList(230)));
        List<List<Cast.Part>> whisper=plan(Arrays.asList("Esteban susurró: «Ven conmigo.»"),"es");
        check(whisper.get(0).get(1).context.contains("susurró"));
        check(whisper.get(0).get(1).text.equals("Ven conmigo."));
        for(String language:Arrays.asList("en","es","de","fr","it","pt","ru","zh","ja","ko")){
            int id=QwenVoices.preferred(language);
            check(VoicePolicy.models(language).contains(id));
            check(VoicePolicy.language(id).equals(language));
            check(VoicePolicy.select(language,true,id,QwenVoices::is)==id);
            List<Integer> voices=VoicePolicy.pool(id,QwenVoices::is);
            check(voices.get(0)==id&&voices.stream().map(QwenVoices::speaker).distinct().count()==9);
            check(VoicePolicy.optional(language,id,QwenVoices::is)==-1);
        }
        check(QwenVoices.preferred("ro")==-1);
        System.out.println("Cast checks passed");
    }
}
