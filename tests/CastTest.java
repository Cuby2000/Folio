package app.folio;
import java.util.*;
public class CastTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        List<List<Cast.Part>> p=Cast.plan(Arrays.asList("A young woman named Mara met an elderly man named Esteban.", "Mara said, “Hello!”", "Esteban whispered, “Welcome.”", "Mara said, “Again!”"),"en");
        check(p.get(0).get(0).character.equals("Narrator"));
        Cast.Part a=p.get(1).get(1),b=p.get(2).get(1);
        check(a.character.equals("Mara")&&b.character.equals("Esteban")&&a.voice!=b.voice&&a.pitch==1f&&b.pitch==1f);
        check(a.voice==p.get(3).get(1).voice);
        p=Cast.plan(Arrays.asList("Un niño llamado Leo conoció a una anciana llamada Ana.", "Leo dijo: «Hola.»", "—Bienvenido —dijo Ana."),"es");
        check(p.get(1).get(1).character.equals("Leo"));
        check(p.get(2).get(0).character.equals("Ana"));
        check(p.get(2).get(1).text.endsWith("."));
        check(p.get(1).get(1).voice!=p.get(2).get(0).voice);
        p=Cast.plan(Arrays.asList("Mara said, “First sentence.", "Second sentence.”", "Normal narration."),"en");
        check(p.get(1).get(0).character.equals("Mara"));
        check(p.get(2).get(0).character.equals("Narrator"));
        List<String> demo=Arrays.asList(Cast.ES_TEXT.split("\\n\\n"));
        List<List<Cast.Part>> oldDemo=Cast.plan(demo,"es");
        List<List<Cast.Part>> newDemo=Cast.plan(demo,"es",true);
        int pocket=0,other=0;
        for(int i=0;i<newDemo.size();i++){
            check(newDemo.get(i).size()==oldDemo.get(i).size());
            for(int j=0;j<newDemo.get(i).size();j++){
                Cast.Part part=newDemo.get(i).get(j), old=oldDemo.get(i).get(j);
                check(part.text.equals(old.text)&&part.character.equals(old.character));
                if(part.character.equals("Mara")){
                    check(part.voice==old.voice&&part.voice!=230);
                    pocket++;
                }else{
                    check(part.voice==old.voice&&part.voice!=230);
                    other++;
                }
            }
        }
        List<List<Cast.Part>> whisper=Cast.plan(Arrays.asList("Esteban susurró: «Ven conmigo.»"),"es");
        check(whisper.get(0).get(1).context.contains("susurró"));
        check(whisper.get(0).get(1).text.equals("Ven conmigo."));
        check(pocket>=2&&other>0);
        check(Arrays.stream(Cast.packs("es",true)).noneMatch(v->v==230));
        check(Arrays.stream(Cast.packs("es")).noneMatch(v->v==230));
        check(Cast.plan(Arrays.asList("Mara said, “Hello!”"),"en",true).get(0).get(1).voice!=230);
        check(Cast.plan(Arrays.asList("“An unidentified voice.”"),"en").get(0).get(0).character.equals("Narrator"));
        System.out.println("Cast checks passed");
    }
}
