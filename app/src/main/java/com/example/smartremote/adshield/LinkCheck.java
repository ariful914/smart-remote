package com.example.smartremote.adshield;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/** Local analysis only. Never fetch the URL or store its path, query or credentials. */
final class LinkCheck {
    static String inspect(String input,Set<String> sites){
        String raw=input.trim();
        String invalid="Cannot verify this link. Use a complete HTTP or HTTPS address. Do not open unexpected links.";
        if(raw.isEmpty() || raw.length()>4096 || raw.indexOf('\\')>=0) return invalid;
        try {
            boolean explicit=raw.contains("://");
            URI uri=new URI(explicit?raw:"https://"+raw);
            if(!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) return invalid;
            if(uri.getRawUserInfo()!=null)
                return "Suspicious link. Text before @ can disguise the real destination. Do not enter credentials.";
            String host=uri.getHost();
            if(host==null || uri.getPort()>65535) return invalid;
            host=host.toLowerCase(Locale.ROOT);
            if(host.startsWith("[") || host.matches("[0-9.]+"))
                return "IP address instead of a domain. Domain filtering cannot verify this address.";
            String name=Repository.normalize(host);
            if(name==null) return invalid;
            if(ThreatList.matches(sites,name))
                return "Known threat: "+name+"\nDo not open this link or share passwords or verification codes.";
            if(FamilyFilter.mandatory(name)) return name+"\nBlocked by content rules.";
            if(name.startsWith("xn--") || name.contains(".xn--"))
                return name+"\nInternationalized domain. Check the spelling with the sender through another channel.";
            if("http".equalsIgnoreCase(uri.getScheme()))
                return name+"\nUnencrypted HTTP. Avoid entering personal or payment information.";
            if(sites.isEmpty()) return name+"\nThreat list unavailable. Download it in Filters → Lists before checking.";
            return name+"\nNo local match. This does not prove safety. Redirects, page content and the rest of the URL were not checked.";
        } catch(URISyntaxException | IllegalArgumentException e){
            return invalid;
        }
    }
}
