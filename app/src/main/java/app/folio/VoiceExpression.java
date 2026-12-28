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
    static String suffix(int level){return " · Expression v4 "+label(level);}
    static int fromRecording(String name,int fallback){
        for(int i=0;i<3;i++)if(name.contains(suffix(i))||name.contains(" · Expression v3 "+label(i))||name.contains(" · Expression v2 "+label(i)))return i;
        return clamp(fallback);
    }
    enum Mood {NARRATIVE,QUESTION,WH_QUESTION,EXCITED,REFLECTIVE,SOFT,FEAR,ANGER,JOY,TENDER,IRONY,SURPRISE,HESITANT}
    static Mood mood(String text){
        String s=Normalizer.normalize(text,Normalizer.Form.NFC).toLowerCase(Locale.ROOT).trim();
        if(s.matches("(?s).*\\b(susurró|murmuró|en voz baja|suavemente|con ternura)(?![\\p{L}\\p{N}_]).*"))return Mood.SOFT;
        if(s.contains("¿")||s.contains("?")||s.contains("？")||s.contains("؟")){
            if(s.matches("(?s).*¿?\\b(qué|quién|quiénes|cómo|cuándo|dónde|cuál|cuáles|cuánto|cuánta|cuántos|cuántas|what|who|how|when|where|which|why|pourquoi|comment|quand|wer|wie|wann|warum|wo|cosa|come|quando|perché|como|onde|por que|почему|когда|где)(?![\\p{L}\\p{N}_]).*"))return Mood.WH_QUESTION;
            return Mood.QUESTION;
        }
        if(s.matches("(?s).*\\b(miedo|asustad[oa]|terror|temblaba|fear|afraid|terrified)(?![\\p{L}\\p{N}_]).*"))return Mood.FEAR;
        if(s.matches("(?s).*\\b(enfadad[oa]|furios[oa]|rabia|angry|furious)(?![\\p{L}\\p{N}_]).*"))return Mood.ANGER;
        if(s.matches("(?s).*\\b(feliz|content[oa]|sonrió|happy|delighted)(?![\\p{L}\\p{N}_]).*"))return Mood.JOY;
        if(s.contains("¡")||s.contains("!")||s.contains("！"))return Mood.EXCITED;
        if(s.contains("…")||s.contains("...")||s.matches("(?s).*\\b(triste|tristeza|lloró|recordó|nostalgia|lentamente|suspiró)(?![\\p{L}\\p{N}_]).*"))return Mood.REFLECTIVE;
        // Language-neutral punctuation above and conservative multilingual delivery cues.
        if(s.matches("(?s).*(?<![\\p{L}])(whispered|softly|chuchota|doucement|flüsterte|leise|sussurrò|sussurrou|șopti|шепотом|тихо|همس)(?![\\p{L}]).*")||contains(s,"轻声","低声","ささや","속삭","धीरे से"))return Mood.SOFT;
        if(s.matches("(?s).*(?<![\\p{L}])(triste|sad|sadly|traurig|tristemente|trist|грустно|حزين)(?![\\p{L}]).*")||contains(s,"悲伤","悲し","슬픈","उदास"))return Mood.REFLECTIVE;
        if(s.matches("(?s).*(?<![\\p{L}])(heureux|heureuse|glücklich|felice|feliz|fericit|радостно|سعيد)(?![\\p{L}]).*")||contains(s,"开心","高兴","嬉し","기쁜","खुश"))return Mood.JOY;
        if(s.matches("(?s).*(?<![\\p{L}])(peur|angst|paura|medo|frică|страх|خائف)(?![\\p{L}]).*")||contains(s,"害怕","恐れ","무서","डर"))return Mood.FEAR;
        if(s.matches("(?s).*(?<![\\p{L}])(furieux|furieuse|wütend|arrabbiato|zangado|furios|сердито|غاضب)(?![\\p{L}]).*")||contains(s,"生气","怒っ","화가","गुस्सा"))return Mood.ANGER;
        return Mood.NARRATIVE;
    }
    private static boolean contains(String text,String... cues){for(String cue:cues)if(text.contains(cue))return true;return false;}
    // Dialogue tags describe delivery but must never be inserted into spoken text.
    private static Mood evidence(String s){
        s=s.replaceAll("\\b(no (?:tenía|tengo|siento) miedo|sin miedo|not afraid|no estaba triste)\\b","");
        if(s.matches(".*\\b(ironía|sarc[aá]smo|sarcástic[oa]|sarcastically|rolled (his|her) eyes)(?![\\p{L}\\p{N}_]).*"))return Mood.IRONY;
        if(s.matches(".*\\b(ternura|acarició|mi amor|cariño|tenderly|darling)(?![\\p{L}\\p{N}_]).*"))return Mood.TENDER;
        if(s.matches(".*\\b(sorprendid[oa]|boquiabiert[oa]|no puede ser|astonished|surprised)(?![\\p{L}\\p{N}_]).*"))return Mood.SURPRISE;
        if(s.matches(".*\\b(vaciló|titubeó|dudó|no sé si|hesitated|unsure)(?![\\p{L}\\p{N}_]).*"))return Mood.HESITANT;
        if(s.matches(".*\\b(sollozó|lloraba|falleció|murió|duelo|lágrimas|echo de menos|died|tears|sobbed|grief|sadly)(?![\\p{L}\\p{N}_]).*"))return Mood.REFLECTIVE;
        if(s.matches(".*\\b(peligro|pánico|temblaban|amenaza|danger|trembling)(?![\\p{L}\\p{N}_]).*"))return Mood.FEAR;
        if(s.matches(".*\\b(alegría|alivio|celebraron|reía|relieved|laughed)(?![\\p{L}\\p{N}_]).*"))return Mood.JOY;
        return mood(s.replaceAll("[¡!¿?…！？؟]",""));
    }
    static Mood delivery(String text,String context){
        String[] scene=(context==null?"":context).toLowerCase(Locale.ROOT).split("\u001f",-1);
        String cue=scene[0];
        if(cue.matches(".*\\b(whispered|murmured|susurró|murmuró|en voz baja)(?![\\p{L}\\p{N}_]).*"))return Mood.SOFT;
        if(cue.matches(".*\\b(suspiró|sighed|sobbed|sollozó|lloró|con tristeza)(?![\\p{L}\\p{N}_]).*"))return Mood.REFLECTIVE;
        if(cue.matches(".*\\b(se ri[oó]|laughed)(?![\\p{L}\\p{N}_]).*"))return Mood.JOY;
        String line=text.toLowerCase(Locale.ROOT);
        Mood local=evidence(line);
        if(local!=Mood.NARRATIVE)return local;
        if(cue.matches(".*\\b(gritó|shouted|exclamó|vociferó|exclaimed)(?![\\p{L}\\p{N}_]).*"))return Mood.EXCITED;
        if(scene.length==7){
            // A positive reply to a failure can reverse the literal meaning.
            if(line.matches(".*\\b(genial|estupendo|perfecto|great|perfect)(?![\\p{L}\\p{N}_]).*")&&
                scene[2].matches(".*\\b(averió|rompió|falló|perdimos|broke|failed)(?![\\p{L}\\p{N}_]).*"))return Mood.IRONY;
            int[] votes=new int[Mood.values().length];
            for(int j=2;j<=5;j++){
                String neighbor=scene[j];
                boolean same=neighbor.contains(scene[1]);
                if(!same&&neighbor.matches(".*[«“\"—].*"))continue;
                Mood hint=evidence(neighbor);
                if(hint==Mood.NARRATIVE||hint==Mood.SOFT)continue;
                votes[hint.ordinal()]+=(j==5?1:5-j)+(same?2:0);
            }
            Mood best=Mood.NARRATIVE;
            for(Mood m:Mood.values())if(votes[m.ordinal()]>=3&&votes[m.ordinal()]>votes[best.ordinal()])best=m;
            if(best!=Mood.NARRATIVE)return best;
        }
        return mood(line.replaceAll("no tengo miedo|sin miedo|not afraid",""));
    }
    // Native prosody carries pitch. Apply only a slow amplitude envelope.
    static float[] envelope(float[] input,Mood mood,int level){
        if(level==0)return input;
        float[] result=new float[input.length];
        for(int i=0;i<input.length;i++){
            double gain=dynamics(mood,i/(double)input.length);
            result[i]=(float)(input[i]*(1+(gain-1)*clamp(level)*.32));
        }
        return result;
    }
    // Change timing in the acoustic model rather than stretching the entire waveform.
    static float pace(String text,String context,float requested,int level){
        if(clamp(level)==0)return requested;
        double relative;
        switch(delivery(text,context)){
            case TENDER:relative=.935;break;
            case IRONY:relative=.925;break;
            case SURPRISE:relative=1.045;break;
            case HESITANT:relative=.91;break;
            case SOFT:relative=.89;break;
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
            case TENDER:return shape(x,.98,.96,.82);
            case IRONY:return shape(x,1.06,.95,.91);
            case SURPRISE:return shape(x,.96,1.18,1.03);
            case HESITANT:return shape(x,.86,1.01,.89);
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
