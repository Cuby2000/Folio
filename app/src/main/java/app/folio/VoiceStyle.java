package app.folio;

/** Shared, language-independent style controls. Amplitude processing preserves sample count
 * and word alignment. Engines apply expression pace / native instructions before synthesis. */
final class VoiceStyle {
    static final String SMOOTH="voice.smoothing", EXPRESSION="voice.expression";
    static final String LEGACY_SMOOTH="spanish.smoothing", LEGACY_EXPRESSION="spanish.expression";
    static int pack(int smooth,int expression){return VoiceSmooth.clamp(smooth)+4*VoiceExpression.clamp(expression);}
    static int smooth(int style){return VoiceSmooth.clamp(style%4);}
    static int expression(int style){return VoiceExpression.clamp(style/4);}
    static int fromRecording(String name){return pack(VoiceSmooth.fromRecording(name,0),VoiceExpression.fromRecording(name,0));}
    static String suffix(int style){return " · Global voice style v1"+VoiceSmooth.suffix(smooth(style))+VoiceExpression.suffix(expression(style));}
    static float pace(String text,String context,float speed,int style){return VoiceExpression.pace(text,context,speed,expression(style));}
    static float[] filter(float[] input,int rate,String text,String context,int style){
        if(style==0)return input;
        float[] cleaned=VoiceSmooth.process(input,rate,smooth(style));
        float[] result=VoiceExpression.envelope(cleaned,VoiceExpression.delivery(text,context),expression(style));
        return result;
    }
    static short[] pcm(float[] input,int rate,String text,String context,int style){
        return SpanishSpeech.transparent(filter(input,rate,text,context,style));
    }
    static short[] pcm(short[] input,int rate,String text,String context,int style){
        if(style==0)return input;
        float[] raw=new float[input.length];for(int i=0;i<input.length;i++)raw[i]=input[i]/32768f;
        return pcm(raw,rate,text,context,style);
    }
    static String direction(int style,String text,String context){
        int level=expression(style);if(level==0)return "";
        String mood=VoiceExpression.delivery(text,context).name().toLowerCase(java.util.Locale.ROOT).replace('_',' ');
        return " Use "+(level==1?"subtle":"more pronounced but natural")+" expressive intonation and phrasing, appropriate to the "+mood+" delivery. Preserve clear articulation.";
    }
}
