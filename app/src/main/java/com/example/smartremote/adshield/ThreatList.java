package com.example.smartremote.adshield;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** HaGeZi TIF Mini, one suffix per line. Never accept a partial download. */
final class ThreatList {
    static final String URL="https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/wildcard/tif.mini-onlydomains.txt";
    static final int MAX_BYTES=12000000;
    private static final Pattern DOMAIN=Pattern.compile("([a-z0-9_][a-z0-9_-]{0,62}\\.)+[a-z][a-z0-9-]{1,62}");
    private static final String COUNT="# Number of entries: ";
    private static final Set<String> GUARD=new HashSet<>(Arrays.asList(
            "google.com","youtube.com","facebook.com","github.com","jsdelivr.net",
            "cdn.jsdelivr.net","cleanbrowsing.org","co.uk","com.bd","com.au","co.in"));

    static Set<String> parse(InputStream input) throws IOException {
        BufferedReader reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.US_ASCII));
        Set<String> domains=new HashSet<>();
        String line;
        boolean title=false;
        int expected=-1,size=0;
        while((line=reader.readLine())!=null){
            size+=line.length()+1;
            if(size>MAX_BYTES || line.length()>2048) throw new IOException("Oversized list");
            if(line.startsWith("#")){
                if(line.startsWith("# Title: HaGeZi's Threat Intelligence Feeds - mini")) title=true;
                if(line.startsWith(COUNT)){
                    try {expected=Integer.parseInt(line.substring(COUNT.length()).trim());}
                    catch(NumberFormatException e){throw new IOException("Invalid count");}
                }
                continue;
            }
            if(line.isEmpty()) continue;
            if(!title || expected<10000 || expected>300000 || line.length()>253 ||
                    !DOMAIN.matcher(line).matches() || GUARD.contains(line) ||
                    !domains.add(line) || domains.size()>expected)
                throw new IOException("Unexpected domain list");
        }
        if(!title || domains.size()!=expected || expected<10000) throw new IOException("Incomplete list");
        return Collections.unmodifiableSet(domains);
    }

    static boolean matches(Set<String> sites,String domain){
        return !sites.isEmpty() && Repository.matches(sites,domain);
    }
}
