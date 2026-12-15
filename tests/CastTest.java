package app.folio;
import java.util.*;
public class CastTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        List<List<Cast.Part>> p=Cast.plan(Arrays.asList("A young woman named Mara met an elderly man named Esteban.", "Mara said, “Hello!”", "Esteban whispered, “Welcome.”", "Mara said, “Again!”"),"en");
        check(p.get(0).get(0).character.equals("Narrator"));
        Cast.Part a=p.get(1).get(1),b=p.get(2).get(1);
        check(a.character.equals("Mara")&&b.character.equals("Esteban")&&a.voice!=b.voice&&a.pitch>b.pitch);
        check(a.voice==p.get(3).get(1).voice);
        p=Cast.plan(Arrays.asList("Un niño llamado Leo conoció a una anciana llamada Ana.", "Leo dijo: «Hola.»", "—Bienvenido —dijo Ana."),"es");
        check(p.get(1).get(1).character.equals("Leo"));
        check(p.get(2).get(0).character.equals("Ana"));
        check(p.get(2).get(1).text.endsWith("."));
        check(p.get(1).get(1).voice!=p.get(2).get(0).voice);
        p=Cast.plan(Arrays.asList("Mara said, “First sentence.", "Second sentence.”", "Normal narration."),"en");
        check(p.get(1).get(0).character.equals("Mara"));
        check(p.get(2).get(0).character.equals("Narrator"));
        check(Cast.hasDialogue(Cast.EN_TEXT));check(Cast.hasDialogue(Cast.ES_TEXT));check(!Cast.hasDialogue("This is a short essay about light."));
        check(Cast.detectLanguage(Cast.EN_TEXT).equals("en"));check(Cast.detectLanguage(Cast.ES_TEXT).equals("es"));
        System.out.println("Cast checks passed");
    }
}
