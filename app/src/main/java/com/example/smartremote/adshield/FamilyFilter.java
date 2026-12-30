package com.example.smartremote.adshield;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Mandatory rules are checked before custom exceptions and before cache lookups. */
final class FamilyFilter {
    static final String PRIMARY="185.228.168.168";
    static final String SECONDARY="185.228.169.168";
    private static final Set<String> local=new HashSet<>(Arrays.asList(
            "pornhub.com","pornhub.org","xvideos.com","xvideos.red","xnxx.com",
            "xhamster.com","xhamsterlive.com","redtube.com","youporn.com","tube8.com",
            "spankbang.com","porn.com","pornhd.com","pornhat.com","porntrex.com",
            "thumbzilla.com","tnaflix.com","eporner.com","beeg.com","youjizz.com",
            "hqporner.com","thisvid.com","motherless.com","sex.com","hclips.com",
            "rule34.xxx","hentaihaven.xxx","hanime.tv","nhentai.net","hentai2read.com",
            "onlyfans.com","fansly.com","manyvids.com","chaturbate.com","stripchat.com",
            "bongacams.com","livejasmin.com","myfreecams.com","cam4.com","camsoda.com",
            "brazzers.com","realitykings.com","adultfriendfinder.com","sex","xxx","porn","adult"));

    static final java.util.List<String> reddit=java.util.Collections.unmodifiableList(Arrays.asList(
            "reddit.com","redd.it","redditmedia.com","redditstatic.com"));

    static boolean redditAllowed(Set<String> allowed,String name){
        for(String root:reddit){
            if(allowed.contains(root) && (name.equals(root) || name.endsWith("."+root))) return true;
        }
        return false;
    }

    private FamilyFilter(){}

    static boolean isRule(String suffix){return local.contains(suffix);}

    static boolean mandatory(String name){
        return Repository.matches(local,name);
    }

}
