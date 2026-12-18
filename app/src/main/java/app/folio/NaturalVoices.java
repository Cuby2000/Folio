package app.folio;

import java.util.Locale;

/** Stable upstream Kokoro v1 speaker IDs, shared by one offline model. */
final class NaturalVoices {
    static final int[] IDS={3,16,2,21,26,7,9,6,10,11,13,15,17,18,20,22,23,24,25,27,14,28,29,53,42,43,44,30,35,36};
    static final String[] NAMES={"Heart","Michael","Bella","Emma","George","Nova","Sarah","Nicole","Sky","Adam","Eric","Liam","Onyx","Puck","Alice","Isabella","Lily","Daniel","Fable","Lewis","Fenrir","Dora (ES)","Alex (ES)","Santa (ES)","Dora (BR)","Alex (BR)","Santa (BR)","Siwis","Sara","Nicola"};
    static String name(int id){for(int j=0;j<IDS.length;j++)if(IDS[j]==id)return NAMES[j];return null;}
    static String locale(int id){
        if(id<20)return "en-US";
        if(id<28)return "en-GB";
        if(id==28||id==29||id==53)return "es-ES";
        if(id==42||id==43||id==44)return "pt-BR";
        if(id==30)return "fr-FR";
        if(id==35||id==36)return "it-IT";
        if(id>=31&&id<=34)return "hi-IN";
        if(id>=37&&id<=41)return "ja-JP";
        return "";
    }
    static String phonemeLanguage(int id){
        String tag=locale(id);
        if(tag.equals("en-GB"))return "en";
        if(tag.equals("en-US"))return "en-us";
        if(tag.equals("pt-BR"))return "pt-br";
        return Locale.forLanguageTag(tag).getLanguage();
    }
    static int preferred(String lang){
        switch(lang){
            case "en":return 3;
            case "es":return 28;
            case "pt":return 42;
            case "fr":return 30;
            case "it":return 35;
            default:return -1;
        }
    }
    static String language(int id){
        return Locale.forLanguageTag(locale(id)).getLanguage();
    }
}
