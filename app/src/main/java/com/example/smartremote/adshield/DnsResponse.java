package com.example.smartremote.adshield;

import static com.example.smartremote.adshield.Dns.word;
import static com.example.smartremote.adshield.DomainRules.Decision;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Inspect only the answer chain rooted at the question, regardless of record order. */
final class DnsResponse {
    final byte[] data;
    final Dns.Answer cacheEntry;
    private final List<String> targets;
    private final boolean sinkhole;

    private DnsResponse(byte[] data,List<String> targets,boolean sinkhole,Dns.Answer cacheEntry){
        this.data=data;
        this.targets=targets;
        this.sinkhole=sinkhole;
        this.cacheEntry=cacheEntry;
    }

    static DnsResponse cached(byte[] data,Dns.Answer hit){
        return new DnsResponse(data,hit.targets,false,null);
    }

    Decision check(DomainRules rules,Set<String> threats,Decision original){
        Decision result=sinkhole?Decision.DNS_BLOCK:Decision.PASS;
        for(String target:targets){
            Decision next=rules.check(target,threats);
            if(next==Decision.THREAT_BLOCK) return next;
            if(next==Decision.FAMILY_BLOCK) result=next;
            if(next==Decision.BLOCKED && original==Decision.PASS && result==Decision.PASS)
                result=next;
        }
        return result;
    }

    static DnsResponse parse(Dns dns,byte[] data,boolean cache) throws IOException {
        if(!dns.valid(data)) throw new IOException("Unmatched DNS response");
        int count=word(data,6);
        if((word(data,2)&0x20f)!=0 || count==0)
            return new DnsResponse(data,Collections.emptyList(),false,null);
        int p=dns.end;
        if(count>(data.length-p)/11) throw new IOException("Incomplete answer section");
        boolean eligible=cache && data.length<=4068 && dns.query.length==dns.end &&
                (dns.type==1 || dns.type==28) && word(dns.query,dns.end-2)==1 &&
                word(data,8)==0 && word(data,10)==0;
        int[] ttl=eligible?new int[count]:null;
        Map<String,String> aliases=null;
        Set<String> zero=null;
        int addresses=0;
        String addressOwner=null;
        Name decoder=new Name(data);
        for(int i=0;i<count;i++){
            String owner;
            if(p+2<=data.length && word(data,p)==0xc00c){
                owner=dns.name;
                p+=2;
            }else{
                owner=decoder.read(p);
                p=decoder.next;
            }
            if(p+10>data.length) throw new IOException("Short record");
            int type=word(data,p),family=word(data,p+2),size=word(data,p+8);
            if(ttl!=null){
                if(family!=1 || (type!=dns.type && type!=5) || word(data,p+4)!=0 || word(data,p+6)==0)
                    ttl=null;
                else ttl[i]=p+4;
            }
            p+=10;
            int end=p+size;
            if(end>data.length) throw new IOException("Short record data");
            if(family==1 && type==5){
                String target=decoder.read(p);
                if(decoder.next!=end) throw new IOException("Bad CNAME length");
                if(aliases==null) aliases=new HashMap<>();
                String previous=aliases.put(owner,target);
                if(previous!=null && !previous.equals(target)) throw new IOException("Conflicting aliases");
            }else if(family==1 && (type==1 || type==28)){
                if(size!=(type==1?4:16)) throw new IOException("Bad address size");
                if(addressOwner!=null && !addressOwner.equals(owner)) ttl=null;
                addressOwner=owner;
                addresses++;
                int bits=0;
                for(int j=p;j<end;j++) bits|=data[j];
                if(bits==0){
                    if(zero==null) zero=new HashSet<>();
                    zero.add(owner);
                }
            }
            p=end;
        }
        List<String> targets=Collections.emptyList();
        String current=dns.name;
        boolean blocked=zero!=null && zero.contains(current);
        if(aliases!=null){
            targets=new ArrayList<>();
            while(aliases.containsKey(current)){
                if(targets.size()>=32) throw new IOException("CNAME loop or excessive depth");
                current=aliases.get(current);
                targets.add(current);
                if(zero!=null && zero.contains(current)) blocked=true;
            }
        }
        // Cache only complete, positive address sets with no unrelated records.
        Dns.Answer entry=null;
        if(ttl!=null && !blocked && p==data.length && current.equals(addressOwner)
                && targets.size()+addresses==count) entry=new Dns.Answer(data,targets,ttl);
        return new DnsResponse(data,targets,blocked,entry);
    }

    private static final class Name {
        final byte[] data;
        int next;
        Name(byte[] data){this.data=data;}

        String read(int p) throws IOException {
            int limit=data.length,hops=0;
            next=-1;
            StringBuilder name=new StringBuilder();
            while(p<limit){
                int length=data[p++]&255;
                if(length==0){
                    if(next<0) next=p;
                    return name.toString();
                }
                if((length&192)==192){
                    if(p>=limit || ++hops>32) throw new IOException("Bad DNS pointer");
                    if(next<0) next=p+1;
                    // A compressed suffix must precede this pointer in the message.
                    limit=p-1;
                    p=(length&63)*256+(data[p]&255);
                    if(p<12 || p>=limit) throw new IOException("Invalid pointer offset");
                    continue;
                }
                if(length>63 || p+length>=limit) throw new IOException("Bad DNS label");
                if(name.length()>0) name.append('.');
                if(name.length()+length>253) throw new IOException("Oversized DNS name");
                for(int i=0;i<length;i++){
                    int c=data[p++]&255;
                    if(c<=32 || c>=127 || c=='.') throw new IOException("Invalid name");
                    name.append((char)(c>='A' && c<='Z'?c+32:c));
                }
            }
            throw new IOException("Unterminated name");
        }
    }
}
