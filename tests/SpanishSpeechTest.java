package app.folio;

public final class SpanishSpeechTest {
    private static void check(boolean b,String what){if(!b)throw new AssertionError(what);}
    public static void main(String[] args){
        check(SpanishSpeech.prepare("  El\u00a0Sr.  Muñoz preguntó: ¿Qué tal?  ").equals("El señor Muñoz preguntó: ¿Qué tal?"),"normalization");
        check(SpanishSpeech.prepare("cancio\u0301n 3,14 y 25 %").equals("canción tres coma uno cuatro y veinticinco por ciento"),"accent and spoken numbers");
        check(SpanishSpeech.prepare("La Sra. Ruiz y el Dr. Díaz").equals("La señora Ruiz y el doctor Díaz"),"titles");
        check(SpanishSpeech.prepare("¡HOLA, CÓMO ESTÁS!").equals("¡hola, cómo estás!"),"uppercase speech");
        check(SpanishSpeech.prepare("Mara leyó un PDF y habló con José.").equals("Mara leyó un pe de efe y habló con José."),"initialisms and names");
        check(SpanishSpeech.prepare("CAPÍTULO II: EL FARO").equals("capítulo ii: el faro"),"uppercase heading");
        check(SpanishSpeech.pauseMs("«¿Qué tal?»")>SpanishSpeech.pauseMs("porque"),"question pause");
        check(SpanishSpeech.pauseMs("No sé…")>SpanishSpeech.pauseMs("No sé."),"ellipsis pause");
        check(Math.abs(SpanishSpeech.pace("¡Hola!",1f)-1f)<.04f,"subtle speed");
        check(SpanishSpeech.prepare("El 12/03/2025 en EE. UU.").equals("El doce de marzo de dos mil veinticinco en Estados Unidos"),"date");
        check(SpanishSpeech.prepare("31/02/2025 B2 3.14 001").equals("31/02/2025 B2 3.14 001"),"ambiguous forms");
        check(SpanishSpeech.prepare("21 años").equals("veintiún años"),"apocope");
        check(SpanishSpeech.prepare("VOLVER A VERTE Y OÍRTE").equals("volver a verte y oírte"),"unaccented links");
        check(SpanishSpeech.directedPace("¡Lo conseguimos!",1.13f,1f)==1f,"retain short endings");
        check(SpanishSpeech.directedPace("¡Lo conseguimos!",1.65f,1.5f)==1.5f,"listener speed");
        int rate=24000;
        float[] raw=new float[rate*3];
        // Two voiced bursts separated by an internal pause; verify both survive.
        for(int k=rate/2;k<rate*2;k++)if(k<rate||k>rate*5/4)
            raw[k]=(float)(.2*Math.sin(2*Math.PI*200*k/rate));
        short[] fragment=SpanishSpeech.finish(raw,rate,"y entonces",1f);
        short[] sentence=SpanishSpeech.finish(raw,rate,"Y entonces.",1f);
        short[] question=SpanishSpeech.finish(raw,rate,"¿Y entonces?",1f);
        check(fragment.length<sentence.length&&sentence.length<question.length,"variable end pauses");
        check(sentence.length<raw.length,"trim excess outer silence");
        int nonzero=0;for(short v:sentence){if(v!=0)nonzero++;check(Math.abs((int)v)<32767,"no clipping");}
        check(nonzero>rate,"speech retained");
        short[] silent=SpanishSpeech.finish(new float[100],rate,"Hola.",1f);
        check(silent.length==100,"silent input safe");
        for(short v:silent)check(v==0,"no fabricated audio");
        System.out.println("Spanish naturalness algorithm tests passed");
    }
}
