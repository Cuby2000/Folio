package app.folio;
import java.util.*;
import java.nio.*;
import java.nio.file.*;
public class Probe {
 public static void main(String[] args)throws Exception{
   List<String> lines=Arrays.asList("Frisaba la edad de nuestro hidalgo con los cincuenta años. Era de complexión recia, seco de carnes, enjuto de rostro, gran madrugador y amigo de la caza.","Quieren decir que tenía el sobrenombre de Quijada o Quezada, que en esto hay alguna diferencia en los autores que de este caso escriben.");
   List<Cast.Part> samples=new ArrayList<>();
   for(int i=0;i<lines.size();i++)samples.add(new Cast.Part(lines.get(i),"Narrator",210,1,1,Cast.scene(lines,i,"","Narrator")));
   samples.add(new Cast.Part("¡QUÉ ALEGRÍA VOLVER A VERTE! La Dra. Muñoz llegó el 12/03/2025.","Narrator",210,1,1,""));
   for(List<Cast.Part> row:Cast.plan(Arrays.asList(Cast.ES_TEXT.split("\\n\\n")),"es"))for(Cast.Part part:row)if(!part.character.equals("Narrator"))samples.add(part);
   for(int i=0;i<samples.size();i++){
     Cast.Part p=samples.get(i);
     float pace=VoiceExpression.pace(p.text,p.context,p.pace,2);
     if(!p.context.isEmpty())pace*=1f+(Math.floorMod(p.context.hashCode(),9)-4)*.003f;
     String text=SpanishSpeech.prepare(p.text);
     VoiceExpression.Mood mood=VoiceExpression.delivery(p.text,p.context);
     System.out.println(i+"\t"+(p.voice-210)+"\t"+SpanishSpeech.pace(text,pace)+"\t"+(Math.floorMod(p.context.hashCode(),100000)+401)+"\t"+mood+"\t"+text);
     if(args.length==0)continue;
     ByteBuffer bytes=ByteBuffer.wrap(Files.readAllBytes(Paths.get(i+".f32"))).order(ByteOrder.LITTLE_ENDIAN);
     float[] x=new float[bytes.capacity()/4];bytes.asFloatBuffer().get(x);
     float[] cleaned=VoiceSmooth.process(x,44100,1);
     short[] pcm=SpanishSpeech.finish(VoiceExpression.envelope(cleaned,mood,2),44100,p.text,p.pace);
     ByteBuffer out=ByteBuffer.allocate(pcm.length*2).order(ByteOrder.LITTLE_ENDIAN);
     for(short v:pcm)out.putShort(mood==VoiceExpression.Mood.SOFT?(short)Math.round(v*.79f):v);
     Files.write(Paths.get(i+".pcm"),out.array());
   }
 }
}
