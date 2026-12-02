import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import javax.imageio.ImageIO;

/**
 * 빛의 날개 리소스 만들기 (Claude, 2026-12-02)
 * 사용법 : java tools/WingTextures.java <리소스팩 폴더> [미리보기.png]
 *   입체 날개 : 펼친 날개 한 장 (textures/item/wing_full) 을 세로로 세 조각 (0 어깨 · 1 가운데 · 2 끝) 으로 자른 판. 원점 = 조각이 시작하는 세로선
 *     조각끼리 겹치지 않음 → 반투명이 서로를 가려 생기던 검은 이음매가 없음 (2026-12-02). 오른쪽 모델은 좌우를 뒤집음
 *     → models/item · items/wing_<0|1|2>_<l|r>
 *   겉날개 : textures/entity/equipment/wings/light_wings + equipment/light_wings
 * 그림 좌표 = 블록 단위 (x 바깥쪽, y 위), 캔버스 x -0.12~2.88 · y -1.5~1.5
 */
public class WingTextures {
    static final double X0 = -0.12, Y1 = 1.5, SPAN = 3.0;
    static final int N = 512, SS = 4;
    static final double WX = 0.78, WY = 0.46;                 // 손목 위치
    static final double[] CUT = {X0, 0.80, 1.70, X0 + SPAN};  // 세로로 자르는 자리 (Wings.java 의 CUT 과 같게)
    static final int[] GLOW = {120, 205, 255};

    static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    static Graphics2D pen(BufferedImage im) {
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(N * SS / SPAN, -N * SS / SPAN);
        g.translate(-X0, -Y1);
        return g;
    }

    /** 깃털 하나 : 뿌리 (x,y) · 방향(도) · 길이 · 폭 · 휨 (끝이 아래로) */
    static void feather(Graphics2D g, double x, double y, double deg, double len, double w, double bend, int fill, int line) {
        double a = Math.toRadians(deg), dx = Math.cos(a), dy = Math.sin(a), nx = -dy, ny = dx;
        int k = 40;
        double[][] up = new double[k + 1][], dn = new double[k + 1][], mid = new double[k + 1][];
        for (int i = 0; i <= k; i++) {
            double t = i / (double) k;
            double off = -bend * len * t * t;
            double cx = x + dx * len * t + nx * off, cy = y + dy * len * t + ny * off;
            double prof = Math.pow(Math.min(1, t * 2.2 + .18), .7) * Math.sqrt(Math.max(0, 1 - Math.pow(t, 5)));
            up[i] = new double[]{cx + nx * w * .38 * prof, cy + ny * w * .38 * prof};
            dn[i] = new double[]{cx - nx * w * .62 * prof, cy - ny * w * .62 * prof};
            mid[i] = new double[]{cx, cy};
        }
        Path2D p = new Path2D.Double();
        p.moveTo(up[0][0], up[0][1]);
        for (int i = 1; i <= k; i++) p.lineTo(up[i][0], up[i][1]);
        for (int i = k; i >= 0; i--) p.lineTo(dn[i][0], dn[i][1]);
        p.closePath();
        g.setPaint(new LinearGradientPaint(new Point2D.Double(x, y), new Point2D.Double(mid[k][0], mid[k][1]), new float[]{0f, .55f, 1f},
                new Color[]{new Color(226, 246, 255, Math.min(255, fill + 70)), new Color(150, 216, 255, fill),
                        new Color(196, 238, 255, Math.min(255, fill + 25))}));
        g.fill(p);
        g.setStroke(new BasicStroke(.017f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(250, 254, 255, line));
        g.draw(p);
        g.setStroke(new BasicStroke(.010f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(240, 251, 255, (int) (line * .7)));
        Path2D q = new Path2D.Double();
        q.moveTo(mid[0][0], mid[0][1]);
        for (int i = 1; i <= k * 9 / 10; i++) q.lineTo(mid[i][0], mid[i][1]);
        g.draw(q);
        g.setStroke(new BasicStroke(.006f));
        g.setColor(new Color(235, 250, 255, (int) (line * .38)));
        for (int i = 6; i < k - 5; i += 4) {                  // 깃결
            int j = Math.min(k, i + 4);
            g.draw(new Line2D.Double(mid[i][0], mid[i][1], dn[j][0], dn[j][1]));
        }
    }

    static void row(Graphics2D g, double[] a, double[] b, int n, double d0, double d1, double l0, double l1, double w, double bend, int fill, int line) {
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1);
            double arch = .05 * Math.sin(Math.PI * t);
            feather(g, mix(a[0], b[0], t), mix(a[1], b[1], t) + arch, mix(d0, d1, t), mix(l0, l1, t), w, bend, fill, line);
        }
    }

    static void bone(Graphics2D g, double[] a, double[] b, double w0, double lift) {
        Path2D p = new Path2D.Double();
        p.moveTo(a[0], a[1]);
        p.quadTo((a[0] + b[0]) / 2, (a[1] + b[1]) / 2 + lift, b[0], b[1]);
        for (int i = 0; i < 3; i++) {
            g.setStroke(new BasicStroke((float) (w0 * (1.6 - i * .5)), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(225 + i * 12, 246 + i * 4, 255, 110 + i * 70));
            g.draw(p);
        }
    }

    static BufferedImage wing() {
        BufferedImage im = new BufferedImage(N * SS, N * SS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = pen(im);
        double[] s = {0.02, 0.0}, w = {WX, WY}, o = {0, 0}, e = {.52, .13};
        AffineTransform base = g.getTransform();
        // 긴 깃 → 가운데 깃 → 짧은 깃 순서로, 팔과 손을 같은 층끼리 함께
        row(g, s, w, 9, -92, -52, .62, 1.12, .20, .10, 80, 225);
        g.translate(WX, WY);
        row(g, o, e, 10, -56, 8, 1.12, 1.52, .20, .10, 80, 225);
        g.setTransform(base);
        row(g, s, w, 10, -84, -44, .40, .66, .16, .08, 100, 225);
        g.translate(WX, WY);
        row(g, o, e, 9, -46, 6, .64, .78, .16, .08, 100, 225);
        g.setTransform(base);
        row(g, s, w, 11, -74, -34, .20, .34, .12, .05, 130, 235);
        g.translate(WX, WY);
        row(g, o, e, 8, -36, 6, .32, .36, .12, .05, 130, 235);
        bone(g, o, e, .05, .05);
        g.setTransform(base);
        bone(g, s, w, .055, .16);
        g.dispose();
        return finish(im);
    }

    /** 번짐 (푸른 빛) 을 밑에 깔고 1/SS 로 줄임. 투명한 곳의 색도 푸른색으로 (가장자리 검은 테 X) */
    static BufferedImage finish(BufferedImage big) {
        double[][][] c = new double[N][N][4];
        double[][] blur = new double[N][N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                double r = 0, gg = 0, b = 0, al = 0;
                for (int j = 0; j < SS; j++) {
                    for (int i = 0; i < SS; i++) {
                        int v = big.getRGB(x * SS + i, y * SS + j);
                        double q = (v >>> 24) / 255.0;
                        al += q;
                        r += q * (v >> 16 & 255);
                        gg += q * (v >> 8 & 255);
                        b += q * (v & 255);
                    }
                }
                if (al > 0) c[y][x] = new double[]{r / al, gg / al, b / al, al / SS / SS};
                blur[y][x] = c[y][x][3];
            }
        }
        for (int pass = 0; pass < 3; pass++) blur = box(blur, 3);
        BufferedImage out = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                double[] p = c[y][x];
                double ga = .42 * blur[y][x], a = p[3] + ga * (1 - p[3]);
                int[] rgb = GLOW.clone();
                if (a > 0) for (int k = 0; k < 3; k++) rgb[k] = (int) Math.round((p[k] * p[3] + GLOW[k] * ga * (1 - p[3])) / a);
                int ai = (int) Math.round(a * 255);
                out.setRGB(x, y, (ai < 5 ? 0 : ai) << 24 | rgb[0] << 16 | rgb[1] << 8 | rgb[2]);
            }
        }
        return out;
    }

    static double[][] box(double[][] s, int r) {
        double[][] t = new double[N][N], o = new double[N][N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                for (int k = -r; k <= r; k++) if (x + k >= 0 && x + k < N) t[y][x] += s[y][x + k] / (2 * r + 1);
            }
        }
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                for (int k = -r; k <= r; k++) if (y + k >= 0 && y + k < N) o[y][x] += t[y + k][x] / (2 * r + 1);
            }
        }
        return o;
    }

    /** 세로로 자른 조각 하나 (평평한 판). 원점 (8,8,8) = 조각이 시작하는 세로선 · 어깨 높이. 모델은 절반 크기 (표시할 때 ×2) */
    static String model(int part, boolean left) {
        double from = CUT[part], to = CUT[part + 1], pivot = part == 0 ? 0 : from;
        double u0 = (from - X0) / SPAN * 16, u1 = (to - X0) / SPAN * 16;
        double x0 = 8 + (from - pivot) * 8, x1 = 8 + (to - pivot) * 8;
        double a = left ? x0 : 16 - x1, b = left ? x1 : 16 - x0;
        // 남쪽 면 u=0 은 x 작은 쪽, 북쪽 면 u=0 은 x 큰 쪽. 그림의 왼쪽 = 몸쪽
        String in = String.format(Locale.ROOT, "[%.5f,0,%.5f,16]", u0, u1), rev = String.format(Locale.ROOT, "[%.5f,0,%.5f,16]", u1, u0);
        return String.format(Locale.ROOT, "{\"textures\":{\"0\":\"auric:item/wing_full\",\"particle\":\"auric:item/wing_full\"},\"elements\":[{"
                        + "\"from\":[%.4f,%.4f,8],\"to\":[%.4f,%.4f,8],\"shade\":false,\"light_emission\":15,\"faces\":{"
                        + "\"south\":{\"texture\":\"#0\",\"uv\":%s},\"north\":{\"texture\":\"#0\",\"uv\":%s}}}]}",
                a, 8 + (Y1 - SPAN) * 8, b, 8 + Y1 * 8, left ? in : rev, left ? rev : in);
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0], "assets", "auric");
        BufferedImage wing = wing();
        for (String d : new String[]{"items", "models/item", "textures/item", "equipment", "textures/entity/equipment/wings"}) {
            Files.createDirectories(root.resolve(d));
        }
        ImageIO.write(wing, "png", root.resolve("textures/item/wing_full.png").toFile());
        for (int part = 0; part < 3; part++) {
            for (String side : new String[]{"l", "r"}) {
                String n = "wing_" + part + "_" + side;
                Files.writeString(root.resolve("models/item/" + n + ".json"), model(part, side.equals("l")));
                Files.writeString(root.resolve("items/" + n + ".json"), "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"auric:item/" + n + "\"}}");
            }
        }
        // 겉날개 그림 · 미리보기용 크기
        int s = 1024;
        double u = s / SPAN;
        BufferedImage full = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = full.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(wing, 0, 0, s, s, null);
        g.dispose();
        // 겉날개 64x32 배치 ×8 : 상자 10×20×2 (u 22). 펼치면 세로 = 날개 길이, x 큰 쪽 = 앞 가장자리. 안쪽 면 u 24~34, 바깥 면 u 36~46 (좌우 반대)
        int k = 8;
        BufferedImage el = new BufferedImage(64 * k, 32 * k, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 20 * k; y++) {
            for (int x = 0; x < 10 * k; x++) {
                double along = (y + .5) / (20 * k), chord = (x + .5) / (10 * k);      // chord 0 = 앞 가장자리
                int px = (int) ((.02 + along * 2.72 - X0) * u), py = (int) ((Y1 - .95 + chord * 1.95) * u);
                if (px < 0 || py < 0 || px >= s || py >= s) continue;
                int al = full.getRGB(px, py) >>> 24;
                if (al < 70) continue;                         // 겉날개 층은 반투명이 안 됨 → 불투명하게, 색은 깃털 밝기
                double m = Math.min(1, (al - 70) / 170.0);
                int c = 255 << 24 | (int) mix(110, 235, m) << 16 | (int) mix(190, 250, m) << 8 | 255;
                el.setRGB(36 * k + x, 2 * k + y, c);
                el.setRGB(34 * k - 1 - x, 2 * k + y, c);
            }
        }
        ImageIO.write(el, "png", root.resolve("textures/entity/equipment/wings/light_wings.png").toFile());
        Files.writeString(root.resolve("equipment/light_wings.json"), "{\"layers\":{\"wings\":[{\"texture\":\"auric:light_wings\"}]}}");
        if (args.length > 1) {
            BufferedImage pv = new BufferedImage(s * 2, s + 260, BufferedImage.TYPE_INT_RGB);
            Graphics2D h = pv.createGraphics();
            h.setPaint(new GradientPaint(0, 0, new Color(24, 50, 120), 0, s, new Color(60, 110, 190)));
            h.fillRect(0, 0, s * 2, s + 260);
            h.drawImage(full, s, 0, null);
            h.drawImage(full, s, 0, -s, s, null);
            h.drawImage(el, 100, s + 2, null);
            h.dispose();
            ImageIO.write(pv, "png", new File(args[1]));
        }
    }
}
