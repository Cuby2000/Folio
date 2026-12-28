package app.folio;

import java.util.Random;

/** Deterministic offline paper tiles. No photos, network, or external font assets required. */
final class PaperPatterns {
    static final String[] NAMES={"Plain white","Cream book paper","Sepia paper","Midnight paper","Antique book","Parchment","Recycled paper","Cotton paper","Newsprint","Lined notebook","Warm night paper","Ivory paper"};
    static final int[] BASE={0xfffefefe,0xfff7efd9,0xffe9d5ad,0xff142031,0xffe7cf9e,0xffefdfb9,0xffe3e0d4,0xfff4f0e7,0xffe9e7df,0xfff8f3e6,0xff29241e,0xfffaf5e7};
    static final int SIZE=256;
    static int clamp(int x){return Math.max(0,Math.min(NAMES.length-1,x));}
    static boolean dark(int id){return id==3||id==10;}
    static int channel(int x){return Math.min(255,Math.max(0,x));}
    static int rgb(int r,int g,int b){return 0xff000000|(channel(r)<<16)|(channel(g)<<8)|channel(b);}
    static int[] pixels(int style,int intensity){
        style=clamp(style);intensity=Math.max(0,Math.min(2,intensity));int base=BASE[style];int[] out=new int[SIZE*SIZE];
        if(intensity==0||style==0){java.util.Arrays.fill(out,base);return out;}
        Random random=new Random(32017L+style*771L);
        double strength=intensity==1?.62:1.25;
        // Multi-scale, periodic grain avoids visible rectangular tile seams.
        double[] phases=new double[6];for(int i=0;i<phases.length;i++)phases[i]=random.nextDouble()*Math.PI*2;
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
            double u=x*Math.PI*2/SIZE,v=y*Math.PI*2/SIZE;
            double fine=random.nextGaussian()*2.6;
            double cloud=Math.sin(u*3+v*2+phases[0])+Math.cos(v*5-u*2+phases[1])+Math.sin(u*7+v*4+phases[2])*.6;
            double fiber=Math.sin(u*33+v*41+phases[3])*.8;
            double grain;
            switch(style){
                case 1:grain=fine+cloud*1.6+fiber;break;
                case 2:grain=fine+cloud*2.3;break;
                case 3:grain=fine*.8+cloud*1.6;break;
                case 4:grain=fine*1.5+cloud*4.2-((random.nextInt(95)==0)?12:0);break;
                case 5:grain=fine*.9+cloud*4.6+Math.cos(u*13+v*9)*1.8;break;
                case 6:grain=fine*1.9+cloud*1.5-(random.nextInt(38)==0?13:0);break;
                case 7:grain=fine+Math.sin(u*64)*1.9+Math.sin(v*64)*1.9+cloud;break;
                case 8:grain=fine*1.5+Math.cos(v*64)*1.2+fiber;break;
                case 9:grain=fine*.7+cloud+(y%32==0?-15:0);break;
                case 10:grain=fine*.8+cloud*2;break;
                default:grain=fine*.7+cloud*1.2+fiber*.6;
            }
            int d=(int)Math.round(Math.max(-23,Math.min(15,grain*strength)));
            out[y*SIZE+x]=rgb(((base>>16)&255)+d,((base>>8)&255)+d,(base&255)+d);
        }
        return out;
    }
}
