package com.paodao.safeprobe;

/** User-entered configuration only, not a hardware measurement or trust proof. */
public final class DeviceProfile {
    private DeviceProfile() { }
    public static String create(String width, String height, String gameVersion, String layout, String sensitivity) {
        int w = dimension(width), h = dimension(height);
        if (w <= h) throw new IllegalArgumentException("请填写游戏横屏宽高，宽必须大于高");
        return "PROFILE1|" + w + "|" + h + "|" + text(gameVersion, "游戏版本") + "|"
                + text(layout, "键位布局") + "|" + text(sensitivity, "灵敏度记录");
    }
    public static boolean valid(String encoded) {
        if (encoded == null || encoded.length() > 256) return false;
        String[] parts = encoded.split("\\|", -1);
        if (parts.length != 6 || !parts[0].equals("PROFILE1")) return false;
        try { return encoded.equals(create(parts[1], parts[2], parts[3], parts[4], parts[5])); }
        catch (IllegalArgumentException e) { return false; }
    }
    private static int dimension(String s) {
        if (s == null || !s.matches("[0-9]{3,5}")) throw new IllegalArgumentException("宽高须为320至10000的像素整数");
        int value = Integer.parseInt(s);
        if (value < 320 || value > 10000) throw new IllegalArgumentException("宽高须为320至10000的像素整数");
        return value;
    }
    private static String text(String raw, String label) {
        if (raw == null) throw new IllegalArgumentException("请填写" + label);
        String value = raw.trim();
        if (value.isEmpty() || value.length() > 64 || value.indexOf('|') >= 0) throw new IllegalArgumentException(label + "须为1至64字符且不能包含竖线");
        for (int i=0; i<value.length(); i++) if (Character.isISOControl(value.charAt(i))) throw new IllegalArgumentException(label + "不能包含控制字符");
        return value;
    }
}
