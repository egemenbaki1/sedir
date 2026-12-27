package app.sedir.home;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Which app names fit what was typed or said: Turkish letters folded, the start of the name first, then the start of a word, then anywhere. */
final class SearchMatch {
    private SearchMatch() { }

    static String fold(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case 'İ': case 'I': case 'ı': case 'i': b.append('i'); break;
                case 'Ş': case 'ş': b.append('s'); break;
                case 'Ğ': case 'ğ': b.append('g'); break;
                case 'Ü': case 'ü': b.append('u'); break;
                case 'Ö': case 'ö': b.append('o'); break;
                case 'Ç': case 'ç': b.append('c'); break;
                default: b.append(Character.toLowerCase(ch));
            }
        }
        return b.toString().replaceAll("\\s+", " ").trim();
    }

    /** 0 none; 3 the name starts with it, 2 a word starts with it, 1 it is somewhere in the name. */
    static int score(String name, String query) {
        String n = fold(name), q = fold(query);
        if (q.isEmpty() || n.isEmpty()) return 0;
        if (n.startsWith(q)) return 3;
        if (n.contains(" " + q)) return 2;
        if (q.length() >= 2 && n.contains(q)) return 1;
        String nq = n.replace(" ", ""), qq = q.replace(" ", "");   // "you tube" finds YouTube
        return qq.length() >= 3 && nq.contains(qq) ? 1 : 0;
    }

    /** Indexes of the names that fit, best first (ties keep the given order), at most max. */
    static List<Integer> rank(List<String> names, String query, int max) {
        List<int[]> hits = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) { int s = score(names.get(i), query); if (s > 0) hits.add(new int[]{s, i}); }
        Collections.sort(hits, (a, b) -> a[0] != b[0] ? Integer.compare(b[0], a[0]) : Integer.compare(a[1], b[1]));
        List<Integer> out = new ArrayList<>();
        for (int[] h : hits) { if (out.size() >= max) break; out.add(h[1]); }
        return out;
    }
}
