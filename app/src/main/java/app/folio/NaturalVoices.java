package app.folio;

import java.util.Locale;

/** Stable speaker IDs of the upstream Kokoro v1.0 model; all exposed voices share one download.
 * Japanese speaker IDs 37-41 are reserved until a reliable Japanese text frontend is available. */
final class NaturalVoices {
    static final int[] IDS={3,16,2,21,26,7,9,6,10,11,13,15,17,18,20,22,23,24,25,27,14,28,29,53,42,43,44,30,35,36,
        0,1,4,5,8,12,19,31,32,33,34,45,46,47,48,49,50,51,52};
    private static final String[] NAMES={
        "Alloy","Aoede","Bella","Heart","Jessica","Kore","Nicole","Nova","River","Sarah","Sky",
        "Adam","Echo","Eric","Fenrir","Liam","Michael","Onyx","Puck","Santa (US)",
        "Alice","Emma","Isabella","Lily","Daniel","Fable","George","Lewis",
        "Dora (ES)","Alex (ES)","Siwis","Alpha (HI)","Beta (HI)","Omega (HI)","Psi (HI)",
        "Sara","Nicola",null,null,null,null,null,
        "Dora (BR)","Alex (BR)","Santa (BR)","Xiaobei","Xiaoni","Xiaoxiao","Xiaoyi",
        "Yunjian","Yunxi","Yunxia","Yunyang","Santa (ES)"};
    static String name(int id){return id>=0&&id<NAMES.length?NAMES[id]:null;}
    static String locale(int id){
        if(id<0||id>=NAMES.length)return "";
        if(id<20)return "en-US";
        if(id<28)return "en-GB";
        if(id==28||id==29||id==53)return "es-ES";
        if(id==30)return "fr-FR";
        if(id<=34)return "hi-IN";
        if(id<=36)return "it-IT";
        if(id<=41)return "ja-JP";
        if(id<=44)return "pt-BR";
        return "zh-CN";
    }
    static String gender(int id){
        if(name(id)==null)return "";
        return id<=10||id>=20&&id<=23||id==28||id==30||id==31||id==32||id==35||id==42||id>=45&&id<=48?"Female":"Male";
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
            case "hi":return 31;
            case "zh":return 45;
            default:return -1;
        }
    }
    static String language(int id){return Locale.forLanguageTag(locale(id)).getLanguage();}
}
