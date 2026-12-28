package app.folio;
import java.io.*;

/** PCM WAV fallback for offline Android engines that do not send onAudioAvailable. */
final class PhoneWave {
    private static int u16(RandomAccessFile in)throws IOException{return in.readUnsignedByte()|(in.readUnsignedByte()<<8);}
    private static long u32(RandomAccessFile in)throws IOException{return u16(in)|(long)u16(in)<<16;}
    static Recording.Clip read(File file)throws IOException{
        try(RandomAccessFile in=new RandomAccessFile(file,"r")){
            if(in.length()<44||in.length()>16000000||in.readInt()!=0x52494646)throw new IOException("Invalid device WAV");
            u32(in);if(in.readInt()!=0x57415645)throw new IOException("Invalid device WAV format");
            int channels=0,rate=0,bits=0,format=0;long dataAt=-1,dataSize=0;
            while(in.getFilePointer()+8<=in.length()){
                int tag=in.readInt();long size=u32(in),start=in.getFilePointer(),end=start+size;
                if(end>in.length())throw new IOException("Truncated device audio");
                if(tag==0x666d7420&&size>=16){format=u16(in);channels=u16(in);rate=(int)u32(in);u32(in);u16(in);bits=u16(in);}
                if(tag==0x64617461){dataAt=start;dataSize=size;}
                in.seek(Math.min(in.length(),end+(size&1)));
            }
            if(dataAt<0||rate<4000||rate>192000||channels<1||channels>8||!(format==1&&(bits==8||bits==16)||format==3&&bits==32))throw new IOException("Unsupported device WAV");
            int width=bits/8,frames=(int)(dataSize/(channels*width));
            if(frames<1)throw new IOException("Empty device WAV");
            short[] samples=new short[frames];in.seek(dataAt);
            for(int i=0;i<frames;i++){int sum=0;for(int c=0;c<channels;c++){
                if(bits==8)sum+=(in.readUnsignedByte()-128)*256;
                else if(bits==16)sum+=(short)u16(in);
                else sum+=(int)(Math.max(-1,Math.min(1,Float.intBitsToFloat((int)u32(in))))*32767);
            }samples[i]=(short)(sum/channels);}
            return new Recording.Clip(samples,rate);
        }
    }
}
