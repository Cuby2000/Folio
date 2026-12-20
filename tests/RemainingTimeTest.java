package app.folio;
public final class RemainingTimeTest {
 public static void main(String[] args){
  RemainingTime eta=new RemainingTime();
  if(eta.remaining(100)!=-1)throw new AssertionError("unknown before measurements");
  eta.progress(1000,0);eta.progress(11000,10);
  if(eta.remaining(90)!=90000)throw new AssertionError("measured download rate");
  eta.progress(21000,20);
  if(eta.remaining(80)!=80000)throw new AssertionError("stable rate");
  RemainingTime resumed=new RemainingTime();resumed.sample(3000,1);
  if(resumed.remaining(20)!=60000)throw new AssertionError("remaining work only");
  System.out.println("Remaining-time tests passed");
 }
}
