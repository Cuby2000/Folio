package app.folio;

import java.util.*;
public class SetupTest {
    public static void main(String[] args){
        String[] locales={"en-US","en-GB","es-ES","ro-RO","fr-CA","xx"};
        int[] expected={3,21,101,103,67000,-1};
        for(int i=0;i<locales.length;i++){
            int id=SetupRules.narrator(Locale.forLanguageTag(locales[i]));
            if(id!=expected[i])throw new AssertionError(locales[i]);
            if(id>=0 && VoicePacks.size(id)<=0)throw new AssertionError();
        }
        if(!Catalog.of(SetupRules.narrator(Locale.GERMANY)).locale.getLanguage().equals("de"))throw new AssertionError();
        for(String name:new String[]{"a.PDF","a.Txt","notes.md","BOOK.ePub","ab.HTML","a.odt","a.docx"})
            if(!SetupRules.supported(name))throw new AssertionError(name);
        for(String name:new String[]{null,"a.pdf.exe","a","a.tmp",".private.pdf","music.mp3"})
            if(SetupRules.supported(name))throw new AssertionError(name);
        System.out.println("Default voice mapping, unsupported locales and document filters passed.");
    }
}
