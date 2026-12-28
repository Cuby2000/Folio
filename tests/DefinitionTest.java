package app.folio;
public class DefinitionTest{
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        String html="<div id='toc'><ol><li>Contents</li></ol></div><h2>English</h2><h3>Etymology</h3><p>note + paper</p><h3>Noun</h3><ol><li>Writing paper for notes or letters.<ul><li>Example sentence</li></ul></li></ol><h4>Translations</h4><ol><li>Wrong translation</li></ol><h2>French</h2><h3>Nom</h3><ol><li>Wrong language</li></ol>";
        String text=DefinitionParser.parse(html,"en",true);
        check(text!=null&&text.contains("Writing paper")&&!text.contains("Contents")&&!text.contains("Wrong")&&!text.contains("Example"));
        check(DefinitionParser.parse("<h2>English</h2><h3>Translations</h3><ol><li>not a definition</li></ol>","en",true)==null);
        String es=DefinitionParser.parse("<h2>Español</h2><h3>Sustantivo masculino</h3><dl><dt>1</dt><dd>Papel para escribir notas.</dd></dl>","es",false);
        check(es!=null&&es.contains("Papel para escribir notas"));
        System.out.println("Definition parser checks passed");
    }
}
