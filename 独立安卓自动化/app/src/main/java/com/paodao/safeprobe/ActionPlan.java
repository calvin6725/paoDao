package com.paodao.safeprobe;

import java.util.Locale;

/** Pure validator for draft actions. A valid draft is not permission to run it. */
public final class ActionPlan {
    private ActionPlan() { }
    public static String validate(String input) {
        if (input == null || input.trim().isEmpty()) return "请填写动作";
        String[] lines = input.split("\\R", -1);
        if (lines.length > 100) return "最多 100 行";
        int actions = 0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] words = line.split("\\s+");
            String type = words[0].toUpperCase(Locale.ROOT);
            int count;
            if (type.equals("TAP")) count = 3;
            else if (type.equals("SWIPE")) count = 6;
            else if (type.equals("WAIT")) count = 2;
            else return "第 " + (i + 1) + " 行：未知动作";
            if (words.length != count) return "第 " + (i + 1) + " 行：参数数量不正确";
            int[] values = new int[count - 1];
            try {
                for (int j = 1; j < count; j++) {
                    if (!words[j].matches("[0-9]{1,5}")) throw new NumberFormatException();
                    values[j - 1] = Integer.parseInt(words[j]);
                }
            } catch (NumberFormatException error) { return "第 " + (i + 1) + " 行：只接受非负整数"; }
            int coordinates = type.equals("TAP") ? 2 : type.equals("SWIPE") ? 4 : 0;
            for (int j = 0; j < coordinates; j++)
                if (values[j] > 100) return "第 " + (i + 1) + " 行：坐标须为 0 至 100";
            if (type.equals("SWIPE") && (values[4] < 100 || values[4] > 3000))
                return "第 " + (i + 1) + " 行：滑动时长须为 100 至 3000 毫秒";
            if (type.equals("WAIT") && (values[0] < 100 || values[0] > 10000))
                return "第 " + (i + 1) + " 行：等待须为 100 至 10000 毫秒";
            actions++;
        }
        return actions == 0 ? "请填写动作" : null;
    }
}
