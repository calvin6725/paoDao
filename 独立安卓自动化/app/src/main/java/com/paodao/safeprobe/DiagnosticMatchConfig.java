package com.paodao.safeprobe;

/** Validated image-pixel ROI and conservative threshold for manual file diagnostics only. */
public final class DiagnosticMatchConfig {
    public final int left, top, right, bottom, threshold;
    /** Refuse a winner within one percentage point of any alternative. */
    public static final int MARGIN=100;
    private DiagnosticMatchConfig(int left,int top,int right,int bottom,int threshold) {
        this.left=left; this.top=top; this.right=right; this.bottom=bottom; this.threshold=threshold;
    }
    private static int number(String s) {
        if (s == null || !s.matches("[0-9]{1,5}")) throw new IllegalArgumentException("请输入有效的非负整数");
        return Integer.parseInt(s);
    }
    public static DiagnosticMatchConfig parse(String left, String top, String right, String bottom, String percent,
                                               int fw, int fh, int tw, int th) {
        if (fw < 1 || fh < 1 || tw < 1 || th < 1 || fw > 4096 || fh > 4096) throw new IllegalArgumentException("图片尺寸无效");
        int l,t,r,b;
        if ("".equals(left) && "".equals(top) && "".equals(right) && "".equals(bottom)) { l=0; t=0; r=fw; b=fh; }
        else { l=number(left); t=number(top); r=number(right); b=number(bottom); }
        int p=number(percent);
        if (p < 90 || p > 100) throw new IllegalArgumentException("相似度应为90至100的整数百分比");
        if (l >= r || t >= b || r > fw || b > fh || tw > r-l || th > b-t)
            throw new IllegalArgumentException("搜索区域无效或无法容纳模板");
        return new DiagnosticMatchConfig(l,t,r,b,p*100);
    }
}
