import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * 붉은 악마 날개 그림 → 검은 날개 (Claude, 2026-12-02)
 * 사용법 : java tools/BlackWing.java <입력.png> <출력.png> [미리보기.png]
 *   밝기 (루마) 만 남겨 검정 → 먹빛 → 은은한 회보라 테두리로 다시 칠하고, 막은 덜 비치게 (알파 올림)
 */
public class BlackWing {
    static final double[] AT = {0, 45, 85, 125, 175, 255};
    static final int[][] TO = {{5, 5, 8}, {13, 12, 17}, {27, 25, 33}, {66, 61, 76}, {138, 130, 154}, {196, 190, 210}};

    static int tone(double l, int k) {
        for (int i = 1; i < AT.length; i++) {
            if (l <= AT[i]) {
                double t = (l - AT[i - 1]) / (AT[i] - AT[i - 1]);
                return (int) Math.round(TO[i - 1][k] * (1 - t) + TO[i][k] * t);
            }
        }
        return TO[AT.length - 1][k];
    }

    public static void main(String[] a) throws Exception {
        BufferedImage s = ImageIO.read(new File(a[0]));
        int n = s.getWidth();
        BufferedImage o = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int v = s.getRGB(x, y), al = v >>> 24;
                double l = .30 * (v >> 16 & 255) + .59 * (v >> 8 & 255) + .11 * (v & 255);
                int rgb = al == 0 ? 8 << 16 | 8 << 8 | 12 : tone(l, 0) << 16 | tone(l, 1) << 8 | tone(l, 2);
                int na = al < 90 ? al : Math.min(255, 90 + (int) ((al - 90) * 1.9));      // 막 = 더 진하게, 번짐은 그대로
                o.setRGB(x, y, na << 24 | rgb);
            }
        }
        ImageIO.write(o, "png", new File(a[1]));
        if (a.length < 3) return;
        int w = 620, h = 400;
        BufferedImage p = new BufferedImage(w * 3, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = p.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        Color[] bg = {new Color(12, 14, 22), new Color(34, 60, 124), new Color(140, 190, 230)};
        for (int i = 0; i < 3; i++) {
            g.setColor(bg[i]);
            g.fillRect(i * w, 0, w, h);
            int ww = 280, hh = 350, cx = i * w + w / 2;        // 게임 비율 (가로 0.8배)
            g.drawImage(o, cx, 20, ww, hh, null);
            g.drawImage(o, cx, 20, -ww, hh, null);
        }
        g.dispose();
        ImageIO.write(p, "png", new File(a[2]));
    }
}
