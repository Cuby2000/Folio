package app.folio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class ReadingTest {
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);
        check(Passages.split("Hello there. Next sentence!\n\nLast one").size()==3);
        check(Passages.split(" \n \n").isEmpty());
        String longText="a".repeat(359)+"🦉"+"go ".repeat(50000);
        List<String> pieces=Passages.split(longText);
        for(String s:pieces){
            check(s.length()<=360 && s.length()>0);
            check(!Character.isHighSurrogate(s.charAt(s.length()-1)));
        }
        check(String.join("",pieces).replace(" ","").equals(longText.replace(" ","")));
        check(Passages.split("一段目。次の文です。").size()==2);
        check(Passages.split("one\r\ntwo\r\n\r\nthree").equals(Arrays.asList("one two","three")));
        for(var charset:List.of(StandardCharsets.UTF_16,StandardCharsets.UTF_8)){
            String s="Café 漢字 🦉";
            check(s.equals(Documents.read(new ByteArrayInputStream(s.getBytes(charset)),128)));
        }
        try{Documents.read(new ByteArrayInputStream(new byte[100]),50);throw new AssertionError();}
        catch(IOException expected){}
        System.out.println("Reading tests passed.");
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
}
