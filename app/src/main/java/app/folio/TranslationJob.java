package app.folio;

import java.io.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.*;

/** A private, resumable sequence of complete sentence translations. */
final class TranslationJob {
    interface Translate {String apply(String sentence)throws Exception;}
    static String language(String code){
        switch(code){
            case "es":return "Español";
            case "ro":return "Română";
            case "en":return "English";
            case "":return "Original";
            default:return Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
        }
    }
    static int speaker(String code){
        switch(code){
            case "es":return 230;
            case "ro":return 103;
            case "en":return 200;
            default:return -1;
        }
    }
    static String group(String original,String language){return original+"/"+language;}
    static String run(File journal,List<String> lines,Translate translate,BooleanSupplier canceled,
                      IntConsumer progress)throws Exception{
        StringBuilder result=new StringBuilder();
        try(RandomAccessFile state=new RandomAccessFile(journal,"rw")){
            for(int i=0;i<lines.size();i++){
                if(canceled.getAsBoolean())throw new CancellationException();
                long start=state.getFilePointer();
                String out=null;
                if(start<state.length()){
                    try{out=state.readUTF();}
                    catch(EOFException|UTFDataFormatException incomplete){state.setLength(start);state.seek(start);}
                }
                if(out==null){
                    String sentence=lines.get(i);
                    out=sentence.codePoints().anyMatch(Character::isLetter)?translate.apply(sentence).trim():sentence;
                    if(out.isEmpty())throw new IOException("No translation");
                    state.writeUTF(out);
                    if(i%32==0)state.getFD().sync();
                }
                if(i>0)result.append("\n\n");
                result.append(out);
                if(result.length()>4000000)throw new IOException("Text too long");
                if(i%5==0 || i+1==lines.size())progress.accept(i+1);
            }
        }
        if(canceled.getAsBoolean())throw new CancellationException();
        return result.toString();
    }
}
