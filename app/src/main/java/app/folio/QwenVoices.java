package app.folio;

import java.util.*;

/** Stable language blocks with nine CustomVoice speakers and one reserved slot. */
final class QwenVoices {
    private static final String[] LANG={"en","es","de","fr","it","pt","ru","zh","ja","ko"};
    private static final String[] SPEAKERS={"Ryan","Serena","Vivian","Sohee","Ono_Anna","Eric","Aiden","Uncle_Fu","Dylan"};
    static boolean is(int id){return id>=300&&id<400&&id%10<SPEAKERS.length;}
    static String language(int id){return LANG[(id-300)/10];}
    static String speaker(int id){return SPEAKERS[id%10].toLowerCase(Locale.ROOT);}
    static String name(int id){return "Qwen3-TTS · "+SPEAKERS[id%10].replace('_',' ')+" · "+language(id);}
    static int preferred(String lang){
        int index=Arrays.asList(LANG).indexOf(lang);
        if(index<0)return -1;
        int voice=lang.equals("es")?1:lang.equals("zh")?2:lang.equals("ko")?3:lang.equals("ja")?4:0;
        return 300+index*10+voice;
    }
    static List<Integer> voices(int id){
        List<Integer> result=new ArrayList<>();
        for(int i=0;i<SPEAKERS.length;i++)result.add(id/10*10+i);
        return result;
    }
}
