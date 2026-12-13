package com.assessment.service;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** One-based page, left, top, width and height in integer percent of rendered page. */
public final class IdentityMask {
    private IdentityMask() {}
    private record Box(int page, int x, int y, int width, int height) {}

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Confirm a mask for every page. Use page,left,top,width,height in whole percentages.");
    }

    private static List<Box> parse(String text, int pages) {
        if (text.length() > 64000) throw invalid();
        if (text.isBlank()) return List.of();
        var boxes = new ArrayList<Box>();
        for (String line : text.strip().lines().toList()) {
            if (boxes.size() >= 2000 || !line.matches(" *[0-9]{1,3}( *, *[0-9]{1,3}){4} *")) throw invalid();
            int[] n = Arrays.stream(line.split(",")).mapToInt(v -> Integer.parseInt(v.strip())).toArray();
            if (n[0] < 1 || n[0] > pages || n[3] == 0 || n[4] == 0 ||
                n[1]+n[3] > 100 || n[2]+n[4] > 100 || n[3]*n[4] > 5000) throw invalid();
            boxes.add(new Box(n[0], n[1], n[2], n[3], n[4]));
        }
        return boxes;
    }

    public static void configure(Map<String,Object> script, int pages, int header, String regions,
                                 boolean confirmed, boolean required, String actor) {
        var boxes = parse(regions, pages);
        if (header < 0 || header > 50) throw invalid();
        if (required && header == 0 && boxes.stream().map(Box::page).distinct().count() != pages) throw invalid();
        if (header == 0 && boxes.isEmpty()) return;
        if (!confirmed || actor == null || actor.isBlank()) throw invalid();
        if (header > 0) script.put("maskHeaderPercent", header);
        if (!boxes.isEmpty()) script.put("maskRegions", regions.strip());
        script.put("maskConfirmedBy", actor);
        script.put("maskAllPages", header > 0 || boxes.stream().map(Box::page).distinct().count() == pages);
    }

    public static boolean active(Map<String,Object> script) {
        return script.containsKey("maskHeaderPercent") || script.containsKey("maskRegions");
    }

    public static boolean covered(Map<String,Object> script) {
        return active(script) && script.get("maskConfirmedBy") instanceof String who && !who.isBlank()
            && (script.containsKey("maskHeaderPercent") || Boolean.TRUE.equals(script.get("maskAllPages")));
    }

    static BufferedImage render(Map<String,Object> script, int page, BufferedImage source) {
        if (!active(script)) return source;
        Object header = script.getOrDefault("maskHeaderPercent", 0);
        if (!(header instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.intValue()!=n.doubleValue()
            || n.intValue() < (script.containsKey("maskHeaderPercent") ? 1 : 0) || n.intValue()>50) throw invalid();
        var regions = parse(Objects.toString(script.get("maskRegions"), ""), 500);
        if (n.intValue()==0 && (regions.isEmpty() || Boolean.TRUE.equals(script.get("maskAllPages"))
            && regions.stream().noneMatch(b -> b.page==page))) throw invalid();
        int w=source.getWidth(), h=source.getHeight();
        var safe = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        var g = safe.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0,0,w,h);
            g.drawImage(source,0,0,null);
            g.fillRect(0,0,w,(h*n.intValue()+99)/100);
            for (var b : regions) if (b.page==page) {
                int left=w*b.x/100, top=h*b.y/100;
                g.fillRect(left,top,(w*(b.x+b.width)+99)/100-left,(h*(b.y+b.height)+99)/100-top);
            }
        } finally { g.dispose(); }
        return safe;
    }
}
