package app.folio;

public final class VoiceExpressionTest {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static double crossings(float[] x,int from,int to){
        int count=0;
        for(int i=from+1;i<to;i++)if(x[i-1]<=0&&x[i]>0)count++;
        return (double)count/(to-from);
    }
    public static void main(String[] args){
        check(VoiceExpression.mood("¿Vienes mañana?")==VoiceExpression.Mood.QUESTION,"question");
        check(VoiceExpression.mood("¿Dónde estás?")==VoiceExpression.Mood.WH_QUESTION,"wh question");
        check(VoiceExpression.mood("¡Qué alegría!")==VoiceExpression.Mood.EXCITED,"exclamation");
        check(VoiceExpression.mood("Lo recordó con tristeza.")==VoiceExpression.Mood.REFLECTIVE,"reflection");
        check(VoiceExpression.mood("Susurró: «Ven.»")==VoiceExpression.Mood.SOFT,"soft");
        check(VoiceExpression.semitones(VoiceExpression.Mood.QUESTION,.85)>VoiceExpression.semitones(VoiceExpression.Mood.QUESTION,.15),"rising contour");
        check(VoiceExpression.semitones(VoiceExpression.Mood.NARRATIVE,.85)<VoiceExpression.semitones(VoiceExpression.Mood.NARRATIVE,.4),"falling contour");
        int rate=24000;
        float[] tone=new float[rate*3];
        for(int i=0;i<tone.length;i++)tone[i]=(float)(.3*Math.sin(2*Math.PI*200*i/rate));
        check(VoiceExpression.process(tone,rate,"Hola",0)==tone,"off");
        float[] q=VoiceExpression.process(tone,rate,"¿Vienes mañana?",2);
        check(q.length>tone.length*.94&&q.length<tone.length*1.06,"bounded timing");
        check(crossings(q,q.length*7/10,q.length*9/10)>crossings(q,q.length/10,q.length*3/10),"audio contour");
        for(float v:q)check(Float.isFinite(v)&&Math.abs(v)<=.971,"safe amplitude");
        float[] again=VoiceExpression.process(tone,rate,"¿Vienes mañana?",2);
        check(!java.util.Arrays.equals(q,again),"fresh randomized contours");
        check(VoiceExpression.mood("Tengo miedo.")==VoiceExpression.Mood.FEAR,"fear");
        check(VoiceExpression.mood("Estoy furioso.")==VoiceExpression.Mood.ANGER,"anger");
        check(VoiceExpression.mood("Estoy feliz.")==VoiceExpression.Mood.JOY,"joy");
        check(VoiceExpression.delivery("Ven conmigo.","Esteban susurró:")==VoiceExpression.Mood.SOFT,"dialogue whisper cue");
        check(VoiceExpression.delivery("Tenemos que irnos.","Mara gritó:")==VoiceExpression.Mood.EXCITED,"dialogue shout cue");
        check(VoiceExpression.pace("Ven conmigo.","Esteban susurró:",1f,2)<.90f,"soft synthesis pacing");
        check(VoiceExpression.pace("¡Vamos!","",1f,2)>1.05f,"excited synthesis pacing");
        check(VoiceExpression.pace("¡Vamos!","",1f,0)==1f,"off preserves speed");
        check(VoiceExpression.pace("¡Vamos!","",2f,2)==2f,"bounded speed");
        check(VoiceExpression.fromRecording("voice · Expression v2 Gentle",2)==1,"old recording settings");
        String context="Mara dijo:\u001fMara\u001fEl motor se averió.\u001f\u001f\u001f\u001f4";
        check(VoiceExpression.delivery("¡Genial!",context)==VoiceExpression.Mood.IRONY,"contradiction");
        check(VoiceExpression.delivery("Ya voy.",context.replace("El motor se averió.","Mara temblaba."))==VoiceExpression.Mood.FEAR,"prior action");
        check(VoiceExpression.delivery("Ya voy.",context.replace("El motor se averió.","Leo dijo: «Tengo miedo.»"))==VoiceExpression.Mood.NARRATIVE,"speaker isolation");
        check(VoiceExpression.delivery("No tengo miedo.","")==VoiceExpression.Mood.NARRATIVE,"negation");
        check(VoiceExpression.delivery("Hola.","Leo laughed,")==VoiceExpression.Mood.JOY,"laugh");
        check(VoiceExpression.delivery("Ven, cariño.","")==VoiceExpression.Mood.TENDER,"tender");
        check(VoiceExpression.delivery("No sé si ir.","")==VoiceExpression.Mood.HESITANT,"hesitation");
        check(VoiceExpression.delivery("No puede ser.","")==VoiceExpression.Mood.SURPRISE,"surprise");
        float[] clean=VoiceExpression.envelope(tone,VoiceExpression.Mood.EXCITED,2);
        check(clean.length==tone.length&&crossings(clean,0,clean.length)==crossings(tone,0,tone.length),"no resampling");
        float[] silent=new float[rate];
        check(VoiceExpression.process(silent,rate,"¡Hola!",2)==silent,"no generated noise");
        check(VoiceExpression.fromRecording("voice"+VoiceExpression.suffix(1),2)==1,"cache identity");
        System.out.println("Spanish expression tests passed");
    }
}
