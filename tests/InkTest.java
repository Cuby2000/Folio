package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class InkTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("folio-ink").toFile();
        try{
            String book=UUID.randomUUID().toString(),key=InkStore.key(book,"text",4,"A sentence.");
            String other=InkStore.key(book,"text",4,"Changed sentence."),pdf=InkStore.key(book,"pdf",4,"");
            check(!key.equals(other)&&!key.equals(pdf)&&InkStore.validName(key)&&!InkStore.validName("../bad.ink"));
            InkStore.Stroke pen=new InkStore.Stroke(0xff123456,.01f,false,new float[]{.1f,.2f,.7f,.8f});
            InkStore.Stroke marker=new InkStore.Stroke(0xffeeaa11,.04f,true,new float[]{.2f,.3f});
            InkStore.write(root,key,List.of(pen,marker));
            List<InkStore.Stroke> loaded=InkStore.load(root,key);
            check(loaded.size()==2&&Arrays.equals(loaded.get(0).points,pen.points)&&loaded.get(1).marker);
            check(InkStore.load(root,other).isEmpty()&&InkStore.load(root,pdf).isEmpty());
            try{InkStore.write(root,key,List.of(new InkStore.Stroke(0,1f,false,new float[]{0,0})));throw new AssertionError();}catch(IOException expected){}
            check(InkStore.load(root,key).size()==2);
            CountDownLatch latch=new CountDownLatch(2);
            InkStore.save(root,pdf,List.of(pen),e->{if(e!=null)throw new AssertionError(e);latch.countDown();});
            InkStore.save(root,pdf,List.of(marker),e->{if(e!=null)throw new AssertionError(e);latch.countDown();});
            check(latch.await(10,TimeUnit.SECONDS));
            check(InkStore.load(root,pdf).size()==1&&InkStore.load(root,pdf).get(0).marker);
            check(InkStore.locations(root,book).size()==2);
            InkStore.write(root,key,Collections.emptyList());check(InkStore.load(root,key).isEmpty());
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(InkStore.file(root,pdf)))){out.writeInt(InkStore.MAGIC);out.writeInt(Integer.MAX_VALUE);}
            try{InkStore.load(root,pdf);throw new AssertionError();}catch(IOException expected){}
            System.out.println("Ink tests passed: stable locations, round trip, ordered saves, invalid data and removal.");
        }finally{InkStore.IO.shutdown();}
    }
}
