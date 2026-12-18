package app.folio;

import java.util.Locale;
import java.text.Normalizer;

/** Small, smooth, deterministic prosody changes. Not a voice-cloning model.
 * Local resampling changes pitch and timing together by a few percent.
 * A linked gain contour adds emphasis without hard compression. */
final class VoiceExpression {
    private VoiceExpression(){}
    static int clamp(int level){return Math.max(0,Math.min(2,level));}
    static String label(int level){return new String[]{"Off","Gentle","Expressive"}[clamp(level)];}
    static String suffix(int level){return " · Expression v1 "+label(level);}
    static int fromRecording(String name,int fallback){
        for(int i=0;i<3;i++)if(name.endsWith(suffix(i)))return i;
        return clamp(fallback);
    }
    enum Mood {NARRATIVE,QUESTION,WH_QUESTION,EXCITED,REFLECTIVE,SOFT}
    static Mood mood(String text){
        String s=Normalizer.normalize(text,Normalizer.Form.NFC).toLowerCase(Locale.ROOT).trim();
        if(s.matches("(?s).*\\b(susurró|murmuró|en voz baja|suavemente|con ternura)\\b.*"))return Mood.SOFT;
        if(s.contains("¿")||s.contains("?")){
            if(s.matches("(?s).*¿?\\b(qué|quién|quiénes|cómo|cuándo|dónde|cuál|cuáles|cuánto|cuánta|cuántos|cuántas)\\b.*"))return Mood.WH_QUESTION;
            return Mood.QUESTION;
        }
        if(s.contains("¡")||s.contains("!"))return Mood.EXCITED;
        if(s.contains("…")||s.contains("...")||s.matches("(?s).*\\b(triste|tristeza|lloró|recordó|nostalgia|lentamente|suspiró)\\b.*"))return Mood.REFLECTIVE;
        return Mood.NARRATIVE;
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
            case EXCITED:return shape(x,.35,.65,-.18);
            case REFLECTIVE:return shape(x,.03,-.18,-.55);
            case SOFT:return shape(x,-.14,.05,-.36);
            default:return shape(x,.16,.30,-.38);
        }
    }
    static double dynamics(Mood m,double x){
        switch(m){
            case QUESTION:return shape(x,.96,1.02,1.07);
            case WH_QUESTION:return shape(x,1.07,1.03,.91);
            case EXCITED:return shape(x,1.05,1.14,.96);
            case REFLECTIVE:return shape(x,1.00,.98,.83);
            case SOFT:return shape(x,.95,.97,.86);
            default:return shape(x,1.0,1.06,.91);
        }
    }
    static float[] process(float[] in,int rate,String text,int level){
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
        Mood mood=mood(text);
        double amount=level==1?.45:1.0;
        // A short-time energy envelope fades the contour out during quiet speech
        // and silence. Never inject artificial breaths or noise.
        double detector=1-Math.exp(-1.0/(rate*.025)),energy=0;
        float[] out=new float[(int)Math.ceil(in.length*1.07)+2];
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
            double semitone=semitones(mood,x)*strength;
            double gain=1+(dynamics(mood,x)-1)*strength;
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
