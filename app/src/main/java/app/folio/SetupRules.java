package app.folio;

import java.util.*;

final class SetupRules {
    static int narrator(Locale locale){
        switch(locale.getLanguage()){
            case "en":return "GB".equals(locale.getCountry())?21:3;
            case "es":return 28;
            case "pt":return 42;
            case "it":return 35;
            case "ro":return 103;
            case "fr":return 30;
            default:return Catalog.recommended(locale.getLanguage());
        }
    }
    static boolean supported(String name){
        if(name==null || name.startsWith("."))return false;
        int dot=name.lastIndexOf('.');
        if(dot<1)return false;
        switch(name.substring(dot+1).toLowerCase(Locale.ROOT)){
            case "pdf":case "epub":case "txt":case "md":case "markdown":
            case "docx":case "odt":case "html":case "htm":return true;
            default:return false;
        }
    }
}
