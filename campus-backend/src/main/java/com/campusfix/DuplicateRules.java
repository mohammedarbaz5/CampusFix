package com.campusfix;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;


@ConfigurationProperties("campusfix.duplicates")
record DuplicateRules(@DefaultValue("30") int days, @DefaultValue("24") int candidates,
    @DefaultValue("3") int suggestions, @DefaultValue("30") int location, @DefaultValue("15") int category,
    @DefaultValue("35") int text, @DefaultValue("15") int image, @DefaultValue("5") int time,
    @DefaultValue("65") int possible, @DefaultValue("85") int high) {
    DuplicateRules {
        if (days<1 || days>3650 || candidates<1 || candidates>32 || suggestions<1 || suggestions>Math.min(5,candidates)
            || possible<1 || high<=possible || high>100 || text<=0 ||
            List.of(location,category,text,image,time).stream().anyMatch(w->w<0 || w>100)
            || location+category+text+image+time!=100) throw new IllegalArgumentException("Invalid duplicate settings");
    }
    record Score(int score,String level,List<String> reasons) {}
    String level(int n) { return n>=high?"HIGH_MATCH":n>=possible?"POSSIBLE_MATCH":"LOW_MATCH"; }

    private static final Set<String> ASSETS=Set.of("fan","chair","door","light","pipe","projector","window","tap","desk","socket","switch","toilet","pump","bench","router","ac");
    private static final Pattern ID=Pattern.compile("\\b(fan|chair|pipe|light|door|projector|tap|asset|unit|desk|pump|router|ac)\\s*(?:no\\.?|number|#|-)?\\s*([a-z]*\\d+[a-z]*)\\b");
    static Set<String> words(String input) {
        String clean=input.toLowerCase(Locale.ROOT).replace("photo-assisted report.","")
            .replace("please verify the issue before assigning work.","").replace("no specific damage identified in the photo.","")
            .replace("identified visual markers:","").replaceAll("image quality — \\S+","")
            .replaceAll("\\b(isn't|doesn't|won't|cannot)\\b","not")
            .replaceAll("\\b(stopped (rotating|spinning|working)|not (working|functioning|rotating|spinning)|does not work)\\b","failed")
            .replaceAll("\\b(noisy|rattling|buzzing)\\b","noise")
            .replaceAll("\\b(leaking|leakage|leaks)\\b","leak").replaceAll("\\bpipeline\\b","pipe")
            .replaceAll("\\b(broken|damaged|malfunctioning)\\b","broken")
            .replaceAll("\\b(not displaying|remains blank)\\b","blank")
            .replaceAll("\\b(the|a|an|is|in|has|classroom|ceiling|problem|analysis|report|issue|maintenance|campus)\\b"," ");
        var set=new HashSet<>(Arrays.asList(clean.split("[^\\p{L}\\p{N}]+")));
        set.remove("");
        return set;
    }
    private static Set<String> identifiers(String text) {
        var ids=new HashSet<String>();
        var m=ID.matcher(text.toLowerCase(Locale.ROOT));
        while(m.find()) ids.add(m.group(1)+":"+m.group(2));
        return ids;
    }
    static double overlap(Set<String> a,Set<String> b) {
        if(a.isEmpty() || b.isEmpty()) return 0;
        long common=a.stream().filter(b::contains).count();
        return (double)common/(a.size()+b.size()-common);
    }
    static boolean conflict(Set<String> a,Set<String> b,Set<String> terms) {
        var x=new HashSet<>(a); x.retainAll(terms);
        var y=new HashSet<>(b); y.retainAll(terms);
        return !x.isEmpty() && !y.isEmpty() && Collections.disjoint(x,y);
    }
    Score score(String title,String description,String oldTitle,String oldDescription,Double semantic,
                Double photo,long age,boolean block,boolean label) {
        String input=title+" "+description, prior=oldTitle+" "+oldDescription;
        var a=words(input); var b=words(prior);
        var ids=identifiers(input); var oldIds=identifiers(prior);
        if(a.isEmpty() || b.isEmpty() || conflict(a,b,ASSETS)
            || conflict(words(title),words(oldTitle),ASSETS)
            || conflict(a,b,Set.of("leak","broken","failed","noise","noisy","sparking","blank","blocked","loose"))
            || conflict(a,b,Set.of("left","right")) || conflict(a,b,Set.of("east","west","north","south"))
            || (!ids.isEmpty() && !oldIds.isEmpty() && Collections.disjoint(ids,oldIds))
            || (a.contains("not")!=b.contains("not"))
            || (a.contains("working") && b.contains("failed") || b.contains("working") && a.contains("failed"))) return null;
        double basic=Math.max(overlap(a,b),.3*overlap(words(title),words(oldTitle))+.7*overlap(words(description),words(oldDescription)));
        double meaning=semantic==null?0:semantic;
        double similarity=Math.max(basic,meaning);
        if (basic<.32 && meaning<.68 || Collections.disjoint(a,b) && meaning<.72) return null;
        var common=new HashSet<>(a); common.retainAll(b); common.removeAll(ASSETS);
        common.removeAll(Set.of("near","first","year","block","main","masjid","hall","canteen","floor","room","at","on","of","to","and","with","from"));
        if(common.isEmpty() && meaning<.72) return null;
        double proximity=Math.max(0,1.-(double)Math.max(age,0)/days);
        int total=100-(photo==null?image:0);
        int value=(int)Math.round(100*(location+category+text*similarity+time*proximity+(photo==null?0:image*photo))/total);
        if(value<possible) return null;
        var reasons=new ArrayList<>(List.of(block?"Same block, floor and room":"Same campus location","Same category","Still unresolved",
            meaning>basic?"Similar meaning":"Similar issue wording"));
        if(!ids.isEmpty() && !Collections.disjoint(ids,oldIds)) reasons.add("Matching equipment number");
        if(photo!=null && photo>=.85) reasons.add(photo==1?"Identical original file":"Visually similar photographs");
        if(label) reasons.add("Shared detected object label");
        if(age<days) reasons.add("Reported within "+days+" days");
        return new Score(value,level(value),reasons);
    }
}
