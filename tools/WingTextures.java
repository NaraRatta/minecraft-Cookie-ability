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
    static final double[] CUT = {X0, 0.80, 1.70, X0 + SPAN};  // 세로로 자르는 자리 (Wings.java 의 CUT 과 같게)
    static final double FLAT = .66, TILT = -.135;             // 위아래 비율 · 바깥으로 1블록마다 내려가는 높이 (2026-12-02)
    static final int[] GLOW = {96, 176, 255};

    static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    static Graphics2D pen(BufferedImage im) {
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(N * SS / SPAN, -N * SS / SPAN);
        g.translate(-X0, -Y1);
        g.transform(new AffineTransform(1, TILT, 0, FLAT, 0, 0));   // 가로로 길쭉하게 : 위아래를 누르고, 바깥으로 갈수록 내려서 위로 굽지 않게
        return g;
    }

    static Color col(double[] c, double alpha) {
        return new Color((int) c[0], (int) c[1], (int) c[2], (int) Math.max(0, Math.min(255, alpha)));
    }

    static final double[] WHITE = {250, 253, 255}, SKY = {158, 216, 255}, BLUE = {72, 140, 255};

    /**
     * 끝이 뾰족한 깃털 하나 (2026-12-02) : 뿌리 → 끝, 휨 (+ = 가운데가 위로 볼록), 폭.
     * 색 = 안쪽 흰색 → 하늘색 → 끝 파랑, 바깥일수록 투명. 흰 테두리 + 안쪽 가는 줄
     */
    static void blade(Graphics2D g, double[] r, double[] t, double bend, double w, double inA, double outA, double line) {
        double dx = t[0] - r[0], dy = t[1] - r[1], len = Math.hypot(dx, dy), nx = -dy / len, ny = dx / len;
        double cx = (r[0] + t[0]) / 2 + nx * bend * len, cy = (r[1] + t[1]) / 2 + ny * bend * len;
        int k = 48;
        double[][] up = new double[k + 1][], dn = new double[k + 1][], mid = new double[k + 1][];
        for (int i = 0; i <= k; i++) {
            double q = i / (double) k, p = 1 - q;
            double x = p * p * r[0] + 2 * p * q * cx + q * q * t[0], y = p * p * r[1] + 2 * p * q * cy + q * q * t[1];
            double tx = 2 * p * (cx - r[0]) + 2 * q * (t[0] - cx), ty = 2 * p * (cy - r[1]) + 2 * q * (t[1] - cy), tl = Math.hypot(tx, ty);
            double prof = w * Math.pow(Math.min(1, .25 + q * 1.9), .8) * Math.pow(p, .72) * 1.15;      // 끝에서 0 → 뾰족
            up[i] = new double[]{x - ty / tl * prof * .32, y + tx / tl * prof * .32};
            dn[i] = new double[]{x + ty / tl * prof * .68, y - tx / tl * prof * .68};
            mid[i] = new double[]{x, y};
        }
        Path2D p = new Path2D.Double();
        p.moveTo(up[0][0], up[0][1]);
        for (int i = 1; i <= k; i++) p.lineTo(up[i][0], up[i][1]);
        for (int i = k - 1; i >= 0; i--) p.lineTo(dn[i][0], dn[i][1]);
        p.closePath();
        g.setPaint(new LinearGradientPaint(new Point2D.Double(r[0], r[1]), new Point2D.Double(t[0], t[1]), new float[]{0f, .22f, .52f, 1f},
                new Color[]{col(WHITE, 0), col(WHITE, inA), col(SKY, (inA + outA) / 2), col(BLUE, outA)}));
        g.fill(p);
        // 안쪽 가는 줄 두 가닥 (결)
        g.setStroke(new BasicStroke(.0075f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (double at : new double[]{.0, .42}) {
            Path2D v = new Path2D.Double();
            for (int i = 2; i <= k * 9 / 10; i++) {
                double x = mix(mid[i][0], dn[i][0], at), y = mix(mid[i][1], dn[i][1], at);
                if (i == 2) v.moveTo(x, y);
                else v.lineTo(x, y);
            }
            g.setColor(col(new double[]{226, 245, 255}, line * (at == 0 ? .55 : .33)));
            g.draw(v);
        }
        // 바깥 테두리 : 옅은 하늘색 넓게 → 흰색 가늘게
        g.setStroke(new BasicStroke(.034f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setPaint(fade(r, t, SKY, line * .28));
        g.draw(p);
        g.setStroke(new BasicStroke(.0155f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER, 12));
        g.setPaint(fade(r, t, WHITE, line));
        g.draw(p);
    }

    /** 뿌리 쪽 투명 → 끝 쪽 진하게 (테두리용) */
    static Paint fade(double[] r, double[] t, double[] c, double alpha) {
        return new LinearGradientPaint(new Point2D.Double(r[0], r[1]), new Point2D.Double(t[0], t[1]), new float[]{.10f, .42f, 1f},
                new Color[]{col(c, 0), col(c, alpha * .85), col(c, alpha)});
    }

    /** 뿌리 선 (a → b) 에서 끝 목록으로 깃털 한 줄. 뒤 (먼저 그림) = 목록 앞 */
    static void fan(Graphics2D g, double[] a, double[] b, double[][] tips, double bend, double w0, double w1, double inA, double outA, double line) {
        for (int i = 0; i < tips.length; i++) {
            double t = i / (double) (tips.length - 1);
            blade(g, new double[]{mix(a[0], b[0], t), mix(a[1], b[1], t)}, tips[i], bend, mix(w0, w1, t), inA, outA, line);
        }
    }

    /** 앞 가장자리 : 몸쪽 → 안으로 휘어 올라간 둥근 어깨 → 긴 곡선 하나로 날개 끝까지 */
    static Path2D lead() {
        Path2D p = new Path2D.Double();
        p.moveTo(-.12, .02);
        p.curveTo(.30, .0, .66, .10, .71, .33);
        p.curveTo(.73, .45, .66, .55, .56, .61);
        p.curveTo(.80, .77, 1.20, .72, 1.56, .69);
        p.curveTo(1.98, .66, 2.40, .80, 2.76, 1.05);
        return p;
    }

    /** 곡선을 따라 폭이 변하는 띠 (끝으로 갈수록 가늘게) */
    static void taper(Graphics2D g, Path2D path, double w0, double w1) {
        java.util.List<double[]> q = new java.util.ArrayList<>();
        double[] c = new double[6];
        for (PathIterator it = path.getPathIterator(null, .0006); !it.isDone(); it.next()) {
            it.currentSegment(c);
            q.add(new double[]{c[0], c[1]});
        }
        for (int i = 1; i < q.size(); i++) {
            double t = i / (double) q.size();
            g.setStroke(new BasicStroke((float) mix(w0, w1, t), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(q.get(i - 1)[0], q.get(i - 1)[1], q.get(i)[0], q.get(i)[1]));
        }
    }

    static BufferedImage wing() {
        BufferedImage im = new BufferedImage(N * SS, N * SS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = pen(im);
        Path2D under = lead();                                 // 앞 가장자리 아래쪽만 그림 → 깃털 뿌리가 위로 안 삐져나옴
        under.lineTo(3.1, 1.0);
        under.lineTo(3.1, -2);
        under.lineTo(-.4, -2);
        under.lineTo(-.4, .02);
        under.closePath();
        Shape old = g.getClip();
        g.clip(under);
        // 살 : 어깨는 흰색, 바깥 · 아래로 갈수록 투명한 하늘색
        g.setPaint(new RadialGradientPaint(new Point2D.Double(.66, .26), .86f, new float[]{0f, .35f, .75f, 1f},
                new Color[]{col(WHITE, 225), col(new double[]{214, 239, 255}, 165), col(SKY, 45), col(SKY, 0)}));
        Path2D flesh = new Path2D.Double();
        flesh.moveTo(-.12, .3);
        flesh.lineTo(1.0, 1.0);
        flesh.lineTo(2.3, 1.0);
        flesh.curveTo(1.9, .40, 1.5, .10, 1.05, -.10);
        flesh.curveTo(.7, -.22, .3, -.16, -.12, -.06);
        flesh.closePath();
        g.fill(flesh);
        // 1. 바깥 긴 깃 (파랑 · 가장 투명)
        fan(g, new double[]{.70, .10}, new double[]{1.00, .50}, new double[][]{{1.62, -.40}, {1.98, -.26}, {2.32, -.04}, {2.60, .24}, {2.80, .58}},
                .09, .30, .27, 190, 58, 240);
        blade(g, new double[]{.95, .56}, new double[]{2.755, 1.04}, -.10, .40, 200, 70, 240);      // 맨 위 깃 = 앞 곡선을 따라감
        // 2. 안쪽 긴 깃
        fan(g, new double[]{.06, .0}, new double[]{.74, .16}, new double[][]{{.12, -.32}, {.30, -.45}, {.52, -.54}, {.76, -.59}, {1.02, -.59}, {1.30, -.52}},
                .10, .19, .27, 200, 70, 235);
        // 3. 가운데 깃 (하늘색)
        fan(g, new double[]{.08, .04}, new double[]{1.00, .60}, new double[][]{{.22, -.17}, {.40, -.24}, {.62, -.29}, {.86, -.29}, {1.12, -.23}, {1.40, -.10}, {1.66, .09}, {1.88, .32}, {2.02, .60}},
                .08, .16, .20, 215, 100, 215);
        // 4. 짧은 깃 (거의 흰색)
        fan(g, new double[]{.10, .06}, new double[]{.90, .62}, new double[][]{{.26, -.05}, {.44, -.08}, {.64, -.08}, {.86, -.02}, {1.07, .10}, {1.26, .28}, {1.42, .50}},
                .07, .14, .16, 235, 150, 190);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(.74, .40), .95f, new float[]{0f, .3f, 1f},
                new Color[]{col(WHITE, 200), col(WHITE, 130), col(WHITE, 0)}));
        g.setClip(old);
        g.setComposite(AlphaComposite.SrcAtop);                // 이미 그린 곳만 하얗게 (잘린 경계 X)
        g.fill(new Rectangle2D.Double(-.4, -2, 3.5, 4));
        // 5. 앞 가장자리 테두리
        g.setComposite(AlphaComposite.SrcOver);
        Path2D edge = lead();
        g.setColor(col(new double[]{150, 212, 255}, 255));
        taper(g, edge, .062, .020);
        g.setColor(new Color(255, 255, 255));
        taper(g, edge, .036, .013);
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
        for (int pass = 0; pass < 3; pass++) blur = box(blur, 6);
        BufferedImage out = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                double[] p = c[y][x];
                double ga = .55 * blur[y][x], a = p[3] + ga * (1 - p[3]);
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
        // 2026-12-02 사용자 선택 : GPT 시안 A (tools/light_wing_A.png, 좌표 같음). 없으면 예전처럼 직접 그림
        File picked = new File("tools/light_wing_A.png");
        BufferedImage wing = picked.exists() ? ImageIO.read(picked) : wing();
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
                int px = (int) ((.02 + along * 2.72 - X0) * u), py = (int) ((Y1 - .42 + chord * .98) * u);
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
