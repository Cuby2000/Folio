package app.folio;

import java.text.Normalizer;
import java.util.Locale;

/** Spanish-specific conservative prosody hints and waveform finishing.
 * Does not change book text, sentence indices, or the speaker's pitch. */
final class SpanishSpeech {
    private SpanishSpeech(){}
    private static final String[] SMALL=("cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve veinte veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve").split(" ");
    private static final String[] TENS="a b c treinta cuarenta cincuenta sesenta setenta ochenta noventa".split(" ");
    private static final String[] HUNDREDS="a ciento doscientos trescientos cuatrocientos quinientos seiscientos setecientos ochocientos novecientos".split(" ");
    private static final String[] MONTHS="a enero febrero marzo abril mayo junio julio agosto septiembre octubre noviembre diciembre".split(" ");
    private static String cardinal(int n){
        if(n<30)return SMALL[n];
        if(n==100)return "cien";
        int unit=n<100?10:n<1000?100:n<1000000?1000:1000000;
        String prefix;
        if(unit==10)prefix=TENS[n/10];
        else if(unit==100)prefix=HUNDREDS[n/100];
        else if(n/unit==1)prefix=unit==1000?"mil":"un millón";
        else prefix=cardinal(n/unit).replaceFirst("veintiuno$","veintiún").replaceFirst("uno$","un")+
                (unit==1000?" mil":" millones");
        return n%unit==0?prefix:prefix+(unit==10?" y ":" ")+cardinal(n%unit);
    }
    private static final java.util.regex.Pattern NUMBERS=java.util.regex.Pattern.compile(
        "(?<![\\p{L}\\d/])(?<!\\d[.,])(?:(\\d{1,2})/(\\d{1,2})/(\\d{4})|(\\d{1,9})(?:,(\\d{1,6}))?(\\s*%)?)(?![\\p{L}\\d/]|[.,]\\d)");
    private static String numbers(String s){
        java.util.regex.Matcher m=NUMBERS.matcher(s);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String value;
            if(m.group(1)!=null){
                try{
                    java.time.LocalDate d=java.time.LocalDate.of(Integer.parseInt(m.group(3)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1)));
                    value=cardinal(d.getDayOfMonth())+" de "+MONTHS[d.getMonthValue()]+" de "+cardinal(d.getYear());
                }catch(java.time.DateTimeException invalid){continue;}
            }else{
                String digits=m.group(4);
                if(digits.startsWith("0")&&digits.length()>1)continue;
                value=cardinal(Integer.parseInt(digits));
                if(m.group(5)!=null){
                    value+=" coma";
                    for(char digit:m.group(5).toCharArray())value+=" "+SMALL[digit-'0'];
                }
                if(m.group(6)!=null)value+=" por ciento";
                else if(m.end()<s.length()&&s.substring(m.end()).matches("(?s)^\\s+(años?|días?|meses|euros?|libros?|minutos?|segundos?)\\b.*"))
                    value=value.replaceFirst("veintiuno$","veintiún").replaceFirst("uno$","un");
            }
            m.appendReplacement(out,value);
        }
        m.appendTail(out);
        return out.toString();
    }
    static String prepare(String text){
        String s=Normalizer.normalize(text,Normalizer.Form.NFC)
            .replace("\u00ad","").replace("\u200b","").replace("\u00a0"," ")
            .replaceAll("[\\p{Z}\\s]+"," ").trim();
        // Expand common titles only when they are standalone abbreviations.
        s=s.replaceAll("(?iu)(?<![\\p{L}\\p{N}])Sra\\.(?=\\s|$)","señora")
           .replaceAll("(?iu)(?<![\\p{L}\\p{N}])Sr\\.(?=\\s|$)","señor")
           .replaceAll("(?iu)(?<![\\p{L}\\p{N}])Dra\\.(?=\\s|$)","doctora")
           .replaceAll("(?iu)(?<![\\p{L}\\p{N}])Dr\\.(?=\\s|$)","doctor")
           .replaceAll("(?iu)(?<![\\p{L}\\p{N}])Uds\\.(?=\\s|$)","ustedes")
           .replaceAll("(?iu)(?<![\\p{L}\\p{N}])Ud\\.(?=\\s|$)","usted");
        return numbers(normalizeCaps(s.replaceAll("(?iu)\\bEE\\.\\s*UU\\.","Estados Unidos")
            .replaceAll("(?iu)\\bpág\\.","página").replaceAll("(?iu)\\bp\\.\\s*ej\\.","por ejemplo")));
    }
    // Keep normal names and sentence case; spell common initialisms explicitly.
    static String normalizeCaps(String text){
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?<![\\p{L}\\p{N}])(?:[\\p{Lu}]{2,}|[AYEOU])(?![\\p{L}\\p{N}])").matcher(text);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String word=m.group(), spoken;
            switch(word){
                case "ONU": spoken="onu";break;
                case "NASA": spoken="nasa";break;
                case "ADN": spoken="a de ene";break;
                case "DNI": spoken="de ene i";break;
                case "USB": spoken="u ese be";break;
                case "PDF": spoken="pe de efe";break;
                case "GPS": spoken="ge pe ese";break;
                case "IA": spoken="i a";break;
                case "EE": case "UU": spoken=word;break;
                default: spoken=word.toLowerCase(Locale.ROOT);
            }
            m.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(spoken));
        }
        m.appendTail(out);
        return out.toString();
    }
    static String ending(String text){
        return text.trim().replaceFirst("[»”’\"')\\]}]+$","").trim();
    }
    static int pauseMs(String text){
        String s=ending(text);
        if(s.endsWith("...")||s.endsWith("…"))return 340;
        if(s.endsWith("?")||s.endsWith("!"))return 185;
        if(s.endsWith("."))return 165;
        if(s.endsWith(";")||s.endsWith(":"))return 110;
        if(s.endsWith(","))return 110;
        return 75; // A continuation, not a finished thought.
    }
    static float pace(String text,float requested){
        String s=ending(text);
        int words=s.isEmpty()?0:s.split("\\s+").length;
        float relative=1f;
        // Small variations only, preserving the user's selected speed.
        if(words>24)relative=.97f;
        else if(words<7&&s.endsWith("!"))relative=1.025f;
        else if(s.endsWith("?")||s.endsWith("…")||s.endsWith("..."))relative=.98f;
        return Math.max(.6f,Math.min(2f,requested*relative));
    }
    static float directedPace(String text,float expressive,float userRate){
        float proposed=pace(text,expressive);
        // Preserve short word endings. The listener still controls the base rate.
        int words=text.trim().split("\\s+").length;
        float limit=words<=3?1f:words<=8?1.055f:1.08f;
        return Math.min(proposed,userRate*limit);
    }
    // No gate, pitch envelope, tail trim, normalization or added silence.
    static short[] transparent(float[] raw){
        float peak=1f;
        for(float v:raw){
            if(!Float.isFinite(v))throw new IllegalArgumentException("Invalid speech");
            peak=Math.max(peak,Math.abs(v));
        }
        return toPcm(raw,1f/peak);
    }
    static short[] finish(float[] raw,int rate,String text,float speed){
        if(raw.length==0)return new short[0];
        float peak=0f;
        for(float v:raw)peak=Math.max(peak,Math.abs(v));
        if(peak<1e-6f)return new short[raw.length]; // Do not invent speech.
        // Conservative endpoint detector: leave 35–85 ms around the first/last
        // audible samples, trim only outer silence, never internal consonants.
        float threshold=Math.min(.002f,Math.max(.00015f,peak*.0015f));
        int first=0,last=raw.length-1;
        while(first<raw.length&&Math.abs(raw[first])<threshold)first++;
        while(last>first&&Math.abs(raw[last])<threshold)last--;
        if(first>=raw.length)return toPcm(raw,1f);
        int lead=rate*35/1000;
        int start=Math.max(0,first-lead);
        int keepTail=rate*85/1000;
        int end=Math.min(raw.length,last+1+keepTail);
        double sum=0;int count=0;
        for(int k=first;k<=last;k++){
            float v=raw[k];
            if(Math.abs(v)>=.005f){sum+=(double)v*v;count++;}
        }
        // Gentle whole-utterance level matching, not a compressor or pitch shifter.
        double rms=count==0?0:Math.sqrt(sum/count);
        float gain=rms<1e-6?1f:(float)Math.max(.80,Math.min(1.25,.11/rms));
        gain=Math.min(gain,.94f/peak);
        float pace=Math.max(.8f,Math.min(1.4f,speed));
        int desired=Math.max(keepTail,(int)(rate*pauseMs(text)/1000f/pace));
        int trailing=Math.max(0,desired-(end-last-1));
        short[] result=new short[end-start+trailing];
        int fade=Math.max(1,rate*5/1000);
        for(int k=start;k<end;k++){
            float envelope=1f;
            // Fades are confined to retained edge silence, not voiced material.
            if(k<first&&k-start<fade)envelope=(k-start)/(float)fade;
            if(k>last&&end-1-k<fade)envelope=Math.min(envelope,(end-1-k)/(float)fade);
            result[k-start]=pcm(raw[k]*gain*envelope);
        }
        return result;
    }
    private static short[] toPcm(float[] raw,float gain){
        short[] pcm=new short[raw.length];
        for(int i=0;i<raw.length;i++)pcm[i]=pcm(raw[i]*gain);
        return pcm;
    }
    private static short pcm(float value){
        return (short)Math.round(32767f*Math.max(-1f,Math.min(1f,value)));
    }
}
