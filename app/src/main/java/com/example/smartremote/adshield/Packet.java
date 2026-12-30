package com.example.smartremote.adshield;

import java.io.IOException;
import java.util.Arrays;

final class Packet {
    final byte[] raw, payload;
    final boolean tcp;
    final int port,flags,seq,ack;
    static int number(byte[] b,int i){return Dns.word(b,i)<<16|Dns.word(b,i+2);}
    static void number(byte[] b,int i,int value){
        Dns.put(b,i,value>>>16);
        Dns.put(b,i+2,value);
    }
    Packet(byte[] b) throws IOException {
        raw=b;
        if(b.length<28 || b[0]!=0x45 || Dns.word(b,2)!=b.length || (Dns.word(b,6)&0x3fff)!=0
                || number(b,16)!=0x0a700002 || Dns.word(b,22)!=53) throw new IOException();
        port=Dns.word(b,20);
        tcp=b[9]==6;
        int start=28;
        if(tcp){
            if(b.length<40) throw new IOException();
            start=20+((b[32]&240)>>>2);
            if(start<40 || start>b.length) throw new IOException();
            seq=number(b,24);
            ack=number(b,28);
            flags=b[33]&255;
        } else {
            if(b[9]!=17 || Dns.word(b,24)!=b.length-20) throw new IOException();
            seq=ack=flags=0;
        }
        payload=Arrays.copyOfRange(b,start,b.length);
    }
    static int checksum(byte[] b,int start,int end,int sum){
        for(int i=start;i<end;i+=2) sum+=((b[i]&255)<<8)+(i+1<end?b[i+1]&255:0);
        while((sum>>>16)!=0) sum=(sum&65535)+(sum>>>16);
        return ~sum&65535;
    }
    byte[] reply(byte[] data,int sequence,int next,int bits){
        int header=tcp?40:28;
        byte[] b=new byte[header+data.length];
        b[0]=0x45;
        Dns.put(b,2,b.length);
        b[8]=64;
        b[9]=raw[9];
        System.arraycopy(raw,16,b,12,4);
        System.arraycopy(raw,12,b,16,4);
        Dns.put(b,10,checksum(b,0,20,0));
        Dns.put(b,20,53);
        Dns.put(b,22,port);
        if(tcp){
            number(b,24,sequence);
            number(b,28,next);
            b[32]=80;
            b[33]=(byte)bits;
            Dns.put(b,34,65535);
        } else Dns.put(b,24,b.length-20);
        System.arraycopy(data,0,b,header,data.length);
        int sum=checksum(b,12,b.length,b[9]+b.length-20);
        Dns.put(b,tcp?36:26,sum==0?65535:sum);
        return b;
    }
}
