package com.example.smartremote.adshield;

import java.util.Set;

/** Both sets come from the same reload and are read-only after publication. */
final class DomainRules {
    enum Decision {
        PASS, EXCEPTION, REDDIT, BLOCKED, FAMILY_BLOCK, THREAT_BLOCK, DNS_BLOCK;

        boolean blocked(){
            return this==BLOCKED || this==FAMILY_BLOCK || this==THREAT_BLOCK || this==DNS_BLOCK;
        }
    }

    private final Set<String> deny,allow;

    DomainRules(Set<String> deny,Set<String> allow){
        this.deny=deny;
        this.allow=allow;
    }

    Decision check(String name,Set<String> threats){
        boolean family=false,blocked=false,excepted=false,reddit=false;
        // Share each suffix and its computed hash across all four lookups.
        for(int start=0;;){
            String suffix=name.substring(start);
            if(threats.contains(suffix)) return Decision.THREAT_BLOCK;
            family|=FamilyFilter.isRule(suffix);
            if(allow.contains(suffix)){
                excepted=true;
                reddit|=FamilyFilter.reddit.contains(suffix);
            }
            if(!blocked && !excepted) blocked=deny.contains(suffix);
            int dot=name.indexOf('.',start);
            if(dot<0) break;
            start=dot+1;
        }
        if(family) return Decision.FAMILY_BLOCK;
        if(reddit) return Decision.REDDIT;
        if(excepted) return Decision.EXCEPTION;
        return blocked?Decision.BLOCKED:Decision.PASS;
    }
}
