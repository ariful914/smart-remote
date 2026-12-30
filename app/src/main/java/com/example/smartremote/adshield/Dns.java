package com.example.smartremote.adshield;

import android.net.VpnService;
import android.util.LruCache;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class Dns {
    static int word(byte[] b,int i){return (b[i]&255)*256+(b[i+1]&255);}
    static void put(byte[] b,int i,int v){b[i]=(byte)(v>>>8); b[i+1]=(byte)v;}
    final byte[] query;
    final String name;
    final int end,type;
    Dns(byte[] data) throws IOException {
        query=data;
        if(data.length<17 || (word(data,2)&0xf800)!=0 || word(data,4)!=1) throw new IOException();
        int p=12;
        StringBuilder host=new StringBuilder();
        while(p<data.length && data[p]!=0){
            int len=data[p++]&255;
            if(len>63 || p+len>=data.length) throw new IOException();
            if(host.length()>0) host.append('.');
            while(len-->0){
                int c=data[p++]&255;
                if(c<=32 || c>=127 || c==46) throw new IOException();
                host.append((char)c);
            }
        }
        if(p>266 || p+5>data.length) throw new IOException();
        name=host.toString().toLowerCase(Locale.ROOT);
        type=word(data,p+1);
        end=p+5;
    }
    byte[] error(int code){
        byte[] b=Arrays.copyOf(query,end);
        put(b,2,0x8080|(word(query,2)&0x110)|code);
        Arrays.fill(b,6,12,(byte)0);
        return b;
    }
    boolean valid(byte[] reply){
        if(reply.length<end || word(reply,0)!=word(query,0) || (reply[2]&0xf8)!=0x80 || word(reply,4)!=1) return false;
        for(int i=12;i<end;i++) if(reply[i]!=query[i]) return false;
        return true;
    }
    byte[] forward(VpnService vpn,boolean tcp,boolean reddit) throws IOException {
        byte[] result=withFallback(tcp,reddit,(ip,timeout,stream)->
                exchange(vpn,stream,new InetSocketAddress(ip,53),timeout));
        return !tcp && result.length>4068?error(0x200):result;
    }
    interface Transport {
        byte[] ask(String ip,int timeout,boolean stream) throws IOException;
    }
    static byte[] withFallback(boolean tcp,boolean reddit,Transport transport) throws IOException {
        try {
            return retry(reddit,(ip,timeout)->transport.ask(ip,timeout,tcp));
        } catch(IOException unavailable){
            if(tcp) throw unavailable;
            return transport.ask(reddit?"185.228.168.10":FamilyFilter.PRIMARY,1000,true);
        }
    }
    interface Lookup {
        byte[] ask(String address,int timeout) throws IOException;
    }
    static byte[] retry(Lookup lookup) throws IOException {
        return retry(false,lookup);
    }
    static byte[] retry(boolean reddit,Lookup lookup) throws IOException {
        try {
            byte[] reply=lookup.ask(reddit?"185.228.168.10":FamilyFilter.PRIMARY,800);
            // Retry SERVFAIL only. Preserve policy responses and negative answers.
            if((reply[3]&15)!=2) return reply;
        } catch(IOException first){ /* Try the backup resolver for the same policy. */ }
        return lookup.ask(reddit?"185.228.169.11":FamilyFilter.SECONDARY,1600);
    }
    private byte[] exchange(VpnService vpn,boolean tcp,InetSocketAddress server,int timeout) throws IOException {
        if(!tcp){
            try(DatagramSocket s=new DatagramSocket()){
                if(!vpn.protect(s)) throw new IOException();
                s.connect(server);
                s.setSoTimeout(timeout);
                s.send(new DatagramPacket(query,query.length));
                DatagramPacket packet=new DatagramPacket(new byte[4069],4069);
                s.receive(packet);
                byte[] result=Arrays.copyOf(packet.getData(),packet.getLength());
                if(!valid(result)) throw new IOException();
                if(result.length>4068) return error(0x200);
                return result;
            }
        }
        try(Socket s=new Socket()){
            // Create the native socket before VpnService.protect inspects its descriptor.
            s.bind(new InetSocketAddress(0));
            if(!vpn.protect(s)) throw new IOException();
            s.connect(server,timeout);
            s.setSoTimeout(timeout);
            s.getOutputStream().write(tcpFrame(query));
            DataInputStream in=new DataInputStream(s.getInputStream());
            byte[] result=new byte[in.readUnsignedShort()];
            in.readFully(result);
            if(!valid(result)) throw new IOException();
            return result;
        }
    }
    static byte[] tcpFrame(byte[] message){
        byte[] frame=new byte[message.length+2];
        put(frame,0,message.length);
        System.arraycopy(message,0,frame,2,message.length);
        return frame;
    }
    // Cache complete address sets only. Expire the set at its shortest TTL.
    static class Answer {
        final byte[] data;
        final long time=System.nanoTime();
        final int[] offsets;
        final List<String> targets;
        Answer(byte[] reply,int... positions){
            this(reply,Collections.emptyList(),positions);
        }
        Answer(byte[] reply,List<String> targets,int[] positions){
            this.targets=targets;
            data=reply;
            offsets=positions;
        }
        byte[] read(int id){
            return read(id,(System.nanoTime()-time)/1000000000L);
        }
        byte[] read(int id,long age){
            if(age>=300) return null;
            for(int offset:offsets) if(age>=word(data,offset+2)) return null;
            byte[] copy=data.clone();
            put(copy,0,id);
            for(int offset:offsets) put(copy,offset+2,word(data,offset+2)-(int)age);
            return copy;
        }
    }
    DnsResponse resolve(VpnService service,boolean tcp,LruCache<String,Answer> cache,boolean reddit) throws IOException {
        if(query.length!=end || (type!=1 && type!=28))
            return DnsResponse.parse(this,forward(service,tcp,reddit),false);
        String key=(reddit?"R":"F")+new String(query,2,query.length-2,java.nio.charset.StandardCharsets.ISO_8859_1);
        Answer hit=cache.get(key);
        if(hit!=null){
            byte[] value=hit.read(word(query,0));
            if(value!=null) return DnsResponse.cached(value,hit);
        }
        DnsResponse response=DnsResponse.parse(this,forward(service,tcp,reddit),true);
        if(response.cacheEntry!=null) cache.put(key,response.cacheEntry);
        return response;
    }
}
