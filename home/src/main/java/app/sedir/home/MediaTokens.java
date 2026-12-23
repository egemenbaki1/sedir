package app.sedir.home;

final class MediaTokens {
    private MediaTokens() { }

    /** Media servers whose pictures need a token (Plex): sent as a header to that server only, never in the link or a log. */
    private static final java.util.Map<String, String> TOKENS = new java.util.concurrent.ConcurrentHashMap<>();

    static void put(String origin, String token) {
        if (origin == null) return;
        if (token == null) TOKENS.remove(origin); else TOKENS.put(origin, token);
    }

    static String forUrl(String url) {
        for (java.util.Map.Entry<String, String> e : TOKENS.entrySet()) {
            String o = e.getKey();
            if (url.startsWith(o) && (url.length() == o.length() || url.charAt(o.length()) == '/' || url.charAt(o.length()) == '?')) return e.getValue();
        }
        return null;
    }
}
