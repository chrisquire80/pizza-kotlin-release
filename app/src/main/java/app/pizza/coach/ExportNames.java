package app.pizza.coach;

final class ExportNames {
    private ExportNames() {}

    static String safeName(String name) {
        String s = name == null ? "" : name.replaceAll("[^A-Za-z0-9._-]", "");
        if (s.length() > 80) s = s.substring(0, 80);
        if (s.isEmpty() || s.charAt(0) == '.') return "pizza-export.png";
        return s;
    }

    static String safeMime(String mime) {
        if ("image/png".equals(mime) || "application/json".equals(mime) || "text/plain".equals(mime)) return mime;
        return "application/octet-stream";
    }
}
