package app.folio;
import java.util.*;

public final class VoiceStyleTest {
    static void check(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
    static double distance(short[] a,short[] b){double result=0;for(int i=0;i<a.length;i++)result+=Math.abs((int)a[i]-b[i]);return result;}
    public static void main(String[] args){
        Set<String> keys=new HashSet<>();
        for(int smooth=0;smooth<4;smooth++)for(int expression=0;expression<3;expression++){
            int style=VoiceStyle.pack(smooth,expression);
            check(VoiceStyle.smooth(style)==smooth&&VoiceStyle.expression(style)==expression,"Style settings overlap");
            check(VoiceStyle.fromRecording("Qwen"+VoiceStyle.suffix(style))==style,"Recording style not frozen");
            keys.add(GeneratedPreviewCache.key("preview",String.valueOf(style)));
        }
        check(keys.size()==12,"Preview settings collided");
        check(VoiceStyle.fromRecording("old Qwen recording")==0,"Old recordings mistakenly use current style");
        check(VoiceStyle.fromRecording("old Spanish"+VoiceSmooth.suffix(2)+VoiceExpression.suffix(1))==6,"Old settings incompatible");
        short[] original=new short[24000];
        for(int i=0;i<original.length;i++)original[i]=(short)(9000*Math.sin(i*2*Math.PI*210/24000)+3500*Math.sin(i*2*Math.PI*8200/24000));
        String[] sentences={"What is that?","¡Qué alegría!","Elle chuchota.","彼は言った。","你好！","هل أنت هنا؟","Мне грустно."};
        for(String sentence:sentences){
            short[] off=VoiceStyle.pcm(original,24000,sentence,"",0);
            short[] smooth=VoiceStyle.pcm(original,24000,sentence,"",3);
            short[] expressive=VoiceStyle.pcm(original,24000,sentence,"",8);
            check(Arrays.equals(off,original),"Off altered original samples");
            check(smooth.length==original.length&&expressive.length==original.length,"Style changed timing");
            check(distance(original,smooth)>10000&&distance(original,expressive)>10000,"Style ineffective outside Spanish: "+sentence);
        }
        check(VoiceExpression.mood("你好！")==VoiceExpression.Mood.EXCITED,"Full-width punctuation ignored");
        check(VoiceExpression.mood("هل أنت هنا؟")==VoiceExpression.Mood.QUESTION,"Arabic punctuation ignored");
        check(VoiceExpression.mood("Elle chuchota.")==VoiceExpression.Mood.SOFT,"French whisper cue ignored");
        check(VoiceExpression.mood("Мне грустно.")==VoiceExpression.Mood.REFLECTIVE,"Russian emotion cue ignored");
        for(Catalog pack:Catalog.packs.values()){String language=pack.locale.getLanguage();String passage=VoiceSampleText.forLanguage(language);check(passage!=null&&!passage.isBlank(),"Missing native preview text: "+language);}
        check(VoiceStyle.pace("She whispered softly.","",1,8)<1,"Expression pace not applied");
        check(!VoiceStyle.direction(8,"Hello!","").isEmpty()&&VoiceStyle.direction(0,"Hello!","").isEmpty(),"Qwen instruction setting ignored");
        System.out.println("Global voice style: 12 isolated settings, multilingual effects, stable timing, native pace and Qwen direction passed");
    }
}
