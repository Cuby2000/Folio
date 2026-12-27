package app.folio;

import java.util.Locale;
import java.text.Normalizer;

/** Smooth, bounded stochastic prosody changes. Not a voice-cloning model.
 * Local resampling changes pitch and timing together by a few percent.
 * A linked gain contour adds emphasis without hard compression. */
final class VoiceExpression {
    private VoiceExpression(){}
    static int clamp(int level){return Math.max(0,Math.min(2,level));}
    static String label(int level){return new String[]{"Off","Gentle","Expressive"}[clamp(level)];}
    static String suffix(int level){return " · Expression v3 "+label(level);}
    static int fromRecording(String name,int fallback){
        for(int i=0;i<3;i++)if(name.contains(suffix(i))||name.contains(" · Expression v2 "+label(i)))return i;
        return clamp(fallback);
    }
    enum Mood {NARRATIVE,QUESTION,WH_QUESTION,EXCITED,REFLECTIVE,SOFT,FEAR,ANGER,JOY}
    static Mood mood(String text){
        String s=Normalizer.normalize(text,Normalizer.Form.NFC).toLowerCase(Locale.ROOT).trim();
        if(s.matches("(?s).*(?<![\\p{L}\\p{N}_])(susurró|murmuró|en voz baja|suavemente|con ternura)(?![\\p{L}\\p{N}_]).*"))return Mood.SOFT;
        if(s.contains("¿")||s.contains("?")){
            if(s.matches("(?s).*¿?(?<![\\p{L}\\p{N}_])(qué|quién|quiénes|cómo|cuándo|dónde|cuál|cuáles|cuánto|cuánta|cuántos|cuántas)(?![\\p{L}\\p{N}_]).*"))return Mood.WH_QUESTION;
            return Mood.QUESTION;
        }
        if(s.matches("(?s).*(?<![\\p{L}\\p{N}_])(miedo|asustad[oa]|terror|temblaba|fear|afraid|terrified)(?![\\p{L}\\p{N}_]).*"))return Mood.FEAR;
        if(s.matches("(?s).*(?<![\\p{L}\\p{N}_])(enfadad[oa]|furios[oa]|rabia|angry|furious)(?![\\p{L}\\p{N}_]).*"))return Mood.ANGER;
        if(s.matches("(?s).*(?<![\\p{L}\\p{N}_])(feliz|content[oa]|sonrió|happy|delighted)(?![\\p{L}\\p{N}_]).*"))return Mood.JOY;
        if(s.contains("¡")||s.contains("!"))return Mood.EXCITED;
        if(s.contains("…")||s.contains("...")||s.matches("(?s).*(?<![\\p{L}\\p{N}_])(triste|tristeza|lloró|recordó|nostalgia|lentamente|suspiró)(?![\\p{L}\\p{N}_]).*"))return Mood.REFLECTIVE;
        return Mood.NARRATIVE;
    }
    // Dialogue tags describe delivery but must never be inserted into spoken text.
    static Mood delivery(String text,String context){
        String c=Normalizer.normalize(context==null?"":context,Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        if(c.matches("(?s).*(?<![\\p{L}\\p{N}_])(susurró|murmuró|en voz baja|con ternura)(?![\\p{L}\\p{N}_]).*"))return Mood.SOFT;
        if(c.matches("(?s).*(?<![\\p{L}\\p{N}_])(sollozó|lloró|suspiró|con tristeza)(?![\\p{L}\\p{N}_]).*"))return Mood.REFLECTIVE;
        if(c.matches("(?s).*(?<![\\p{L}\\p{N}_])(gritó|exclamó|vociferó)(?![\\p{L}\\p{N}_]).*")){
            Mood m=mood(text);
            return m==Mood.ANGER||m==Mood.FEAR||m==Mood.JOY?m:Mood.EXCITED;
        }
        return mood(text);
    }
    // Change timing in the acoustic model rather than stretching the entire waveform.
    static float pace(String text,String context,float requested,int level){
        if(clamp(level)==0)return requested;
        double relative;
        switch(delivery(text,context)){
            case SOFT:relative=.86;break;
            case REFLECTIVE:relative=.88;break;
            case FEAR:relative=1.07;break;
            case ANGER:relative=1.06;break;
            case JOY:relative=1.07;break;
            case EXCITED:relative=1.09;break;
            case QUESTION:relative=.98;break;
            case WH_QUESTION:relative=.96;break;
            default:relative=1.0;
        }
        double strength=clamp(level)==1?.5:1;
        return (float)Math.max(.6,Math.min(2.0,requested*(1+(relative-1)*strength)));
    }
    static double shape(double x,double a,double b,double c){
        // Raised-cosine interpolation: no sudden jumps in pitch or loudness.
        x=Math.max(0,Math.min(1,x));
        double u=x<.5?x*2:(x-.5)*2;
        double w=(1-Math.cos(Math.PI*u))*.5;
        return x<.5?a+(b-a)*w:b+(c-b)*w;
    }
    static double semitones(Mood m,double x){
        switch(m){
            case QUESTION:return shape(x,-.12,.12,.68);
            case WH_QUESTION:return shape(x,.42,.12,-.42);
            case EXCITED:return shape(x,.55,1.45,-.38);
            case FEAR:return shape(x,.50,1.15,-.45);
            case ANGER:return shape(x,.35,1.25,-.75);
            case JOY:return shape(x,.45,1.35,.18);
            case REFLECTIVE:return shape(x,-.12,-.38,-.85);
            case SOFT:return shape(x,-.35,-.12,-.68);
            default:return shape(x,.16,.30,-.38);
        }
    }
    static double dynamics(Mood m,double x){
        switch(m){
            case QUESTION:return shape(x,.96,1.02,1.07);
            case WH_QUESTION:return shape(x,1.07,1.03,.91);
            case EXCITED:return shape(x,1.06,1.30,.94);
            case FEAR:return shape(x,.90,1.08,.86);
            case ANGER:return shape(x,1.10,1.18,.96);
            case JOY:return shape(x,1.03,1.12,.98);
            case REFLECTIVE:return shape(x,.96,.88,.72);
            case SOFT:return shape(x,.80,.88,.72);
            default:return shape(x,1.0,1.06,.91);
        }
    }
    static float[] process(float[] in,int rate,String text,int level){
        return process(in,rate,text,"",level);
    }
    static float[] process(float[] in,int rate,String text,String context,int level){
        level=clamp(level);
        if(level==0||rate<8000||in.length<rate/5)return in;
        float peak=0;
        for(float v:in)peak=Math.max(peak,Math.abs(v));
        if(peak<.0001f)return in;
        int first=0,last=in.length-1;
        float threshold=Math.max(.00015f,peak*.003f);
        while(first<last&&Math.abs(in[first])<threshold)first++;
        while(last>first&&Math.abs(in[last])<threshold)last--;
        if(last-first<rate/6)return in;
        Mood mood=delivery(text,context);
        double amount=level==1?.40:1.0;
        // Smooth local accents roughly every half second, not sample-level jitter.
        int knots=Math.max(3,Math.min(128,(int)((last-first)/(rate*.55))+2));
        double[] accents=new double[knots];
        java.util.concurrent.ThreadLocalRandom random=java.util.concurrent.ThreadLocalRandom.current();
        for(int k=1;k<knots-1;k++)accents[k]=random.nextDouble(-.36,.36);
        // A short-time energy envelope fades the contour out during quiet speech
        // and silence. Never inject artificial breaths or noise.
        double detector=1-Math.exp(-1.0/(rate*.025)),energy=0;
        float[] out=new float[(int)Math.ceil(in.length*1.13)+2];
        int n=0;double position=0,peakOut=0;
        while(position<in.length-1&&n<out.length){
            int i=(int)position;
            double fraction=position-i;
            double v=in[i]+(in[i+1]-in[i])*fraction;
            energy+=detector*(v*v-energy);
            double activity=Math.max(0,Math.min(1,(Math.sqrt(energy)/peak-.015)/.10));
            double x=Math.max(0,Math.min(1,(position-first)/(last-first)));
            // Neutral at the exact boundaries and gently shaped over the phrase.
            double edge=Math.min(1,Math.min(x*16,(1-x)*16));
            double strength=amount*activity*Math.max(0,edge);
            double knot=x*(knots-1);
            int k=Math.min(knots-2,(int)knot);
            double blend=(1-Math.cos(Math.PI*(knot-k)))*.5;
            double accent=accents[k]*(1-blend)+accents[k+1]*blend;
            // Bound pitch changes to avoid cartoonish or metallic voice artifacts.
            double semitone=Math.max(-1.5,Math.min(1.5,(semitones(mood,x)+accent)*strength));
            double gain=1+(dynamics(mood,x)-1+accent*.16)*strength;
            double y=v*gain;
            out[n++]=(float)y;peakOut=Math.max(peakOut,Math.abs(y));
            position+=Math.pow(2,semitone/12.0);
        }
        // Preserve the final sample and avoid truncation or clipping.
        if(n<out.length){out[n++]=in[in.length-1];peakOut=Math.max(peakOut,Math.abs(in[in.length-1]));}
        float[] result=java.util.Arrays.copyOf(out,n);
        if(peakOut>.97){float gain=(float)(.97/peakOut);for(int i=0;i<n;i++)result[i]*=gain;}
        return result;
    }
}
