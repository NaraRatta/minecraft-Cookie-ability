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
 *   입체 날개 : 한쪽 = 팔 (arm) + 손 (hand) 두 조각. 원점 = 관절 (어깨 · 손목). 그림은 왼쪽 기준, 오른쪽 모델은 좌우를 뒤집음
 *     → textures/item/wing_arm · wing_hand, models/item · items/wing_<조각>_<l|r>
 *   겉날개 : textures/entity/equipment/wings/light_wings + equipment/light_wings
 * 그림 좌표 = 블록 단위 (x 바깥쪽, y 위), 캔버스 x -0.4~2.2 · y -1.4~1.2
 */
public class WingTextures {
    static final double X0 = -0.4, Y1 = 1.2, SPAN = 2.6;
    static final int N = 256, SS = 4;
    static final double WX = 0.78, WY = 0.46;                 // 손목 위치 (Wings.java 와 같게)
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

    static BufferedImage arm() {
        BufferedImage im = new BufferedImage(N * SS, N * SS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = pen(im);
        double[] s = {0.02, 0.0}, w = {WX, WY};
        row(g, s, w, 9, -92, -52, .62, 1.12, .20, .10, 80, 225);
        row(g, s, w, 10, -84, -44, .40, .66, .16, .08, 100, 225);
        row(g, s, w, 11, -74, -34, .20, .34, .12, .05, 130, 235);
        bone(g, s, w, .055, .16);
        g.dispose();
        return finish(im);
    }

    static BufferedImage hand() {
        BufferedImage im = new BufferedImage(N * SS, N * SS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = pen(im);
        double[] s = {0.0, 0.0}, w = {.52, .13};
        row(g, s, w, 10, -56, 8, 1.12, 1.52, .20, .10, 80, 225);
        row(g, s, w, 9, -46, 6, .64, .78, .16, .08, 100, 225);
        row(g, s, w, 8, -36, 6, .32, .36, .12, .05, 130, 235);
        bone(g, s, w, .05, .05);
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

    /** 가로로 자른 4조각 판 (서로 안 겹침 → 반투명 순서 문제 없음). 관절 아래로 갈수록 뒤로 휘어 곡면처럼. 모델은 절반 크기 (표시할 때 ×2) */
    static String model(String tex, boolean left) {
        StringBuilder sb = new StringBuilder("{\"textures\":{\"0\":\"auric:item/" + tex + "\",\"particle\":\"auric:item/" + tex + "\"},\"elements\":[");
        double top = 8 + Y1 * 8, x0 = 8 + X0 * 8, x1 = x0 + SPAN * 8, full = SPAN * 8;
        double[] cut = {0, Y1 / SPAN, .64, .82, 1};            // 위에서부터 (0~1). 첫 조각 = 관절 위
        double[] ang = {0, 4, 11, 19};                         // 아래로 갈수록 뒤 (-z) 로 (도) — 임의로 정한 값
        double jy = 8, jz = 8;
        for (int i = 0; i < 4; i++) {
            double len = (cut[i + 1] - cut[i]) * full, v0 = cut[i] * 16, v1 = cut[i + 1] * 16;
            double yt = i == 0 ? top : jy, z = i == 0 ? 8 : jz;
            double a = left ? x0 : 16 - x1, b = left ? x1 : 16 - x0;
            // 남쪽 면 u=0 은 x 작은 쪽, 북쪽 면 u=0 은 x 큰 쪽. 그림의 왼쪽 = 몸쪽
            String in = String.format(Locale.ROOT, "[0,%.4f,16,%.4f]", v0, v1), rev = String.format(Locale.ROOT, "[16,%.4f,0,%.4f]", v0, v1);
            sb.append(i == 0 ? "" : ",").append(String.format(Locale.ROOT,
                    "{\"from\":[%.4f,%.4f,%.4f],\"to\":[%.4f,%.4f,%.4f],\"shade\":false,\"light_emission\":15,", a, yt - len, z, b, yt, z));
            if (ang[i] != 0) sb.append(String.format(Locale.ROOT, "\"rotation\":{\"angle\":%.2f,\"axis\":\"x\",\"origin\":[8,%.4f,%.4f]},", ang[i], yt, z));
            sb.append("\"faces\":{\"south\":{\"texture\":\"#0\",\"uv\":").append(left ? in : rev)
                    .append("},\"north\":{\"texture\":\"#0\",\"uv\":").append(left ? rev : in).append("}}}");
            if (i > 0) {
                double r = Math.toRadians(ang[i]);
                jy = yt - len * Math.cos(r);
                jz = z - len * Math.sin(r);
            }
        }
        return sb.append("]}").toString();
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0], "assets", "auric");
        BufferedImage arm = arm(), hand = hand();
        for (String d : new String[]{"items", "models/item", "textures/item", "equipment", "textures/entity/equipment/wings"}) {
            Files.createDirectories(root.resolve(d));
        }
        ImageIO.write(arm, "png", root.resolve("textures/item/wing_arm.png").toFile());
        ImageIO.write(hand, "png", root.resolve("textures/item/wing_hand.png").toFile());
        for (String seg : new String[]{"arm", "hand"}) {
            for (String side : new String[]{"l", "r"}) {
                String n = "wing_" + seg + "_" + side;
                Files.writeString(root.resolve("models/item/" + n + ".json"), model("wing_" + seg, side.equals("l")));
                Files.writeString(root.resolve("items/" + n + ".json"), "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"auric:item/" + n + "\"}}");
            }
        }
        // 두 조각을 펼친 모습
        int s = 1024;
        double u = s / 3.2;                                    // 화면 x -0.15~3.05, y 1.5~-1.7
        BufferedImage full = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = full.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        int sz = (int) (SPAN * u);
        g.drawImage(arm, (int) ((X0 + .15) * u), (int) ((1.5 - Y1) * u), sz, sz, null);
        g.drawImage(hand, (int) ((X0 + .15 + WX) * u), (int) ((1.5 - Y1 - WY) * u), sz, sz, null);
        g.dispose();
        // 겉날개 64x32 배치 ×8 : 상자 10×20×2 (u 22). 펼치면 세로 = 날개 길이, x 큰 쪽 = 앞 가장자리. 안쪽 면 u 24~34, 바깥 면 u 36~46 (좌우 반대)
        int k = 8;
        BufferedImage el = new BufferedImage(64 * k, 32 * k, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 20 * k; y++) {
            for (int x = 0; x < 10 * k; x++) {
                double along = (y + .5) / (20 * k), chord = (x + .5) / (10 * k);      // chord 0 = 앞 가장자리
                int px = (int) ((.02 + along * 2.72 + .15) * u), py = (int) ((1.5 - .95 + chord * 1.95) * u);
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
