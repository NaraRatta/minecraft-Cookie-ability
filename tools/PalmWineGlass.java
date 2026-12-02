import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * 88번 Palm wine 의 술잔 (위가 넓은 유리잔 + 분홍 술 + 얼음) 모델 · 그림 (Claude, 2026-12-02)
 * 사용법 (프로젝트 루트) : java tools/PalmWineGlass.java <리소스팩 폴더> [미리보기.png]   — WingModels.java 의 미리보기 그리기를 같이 씀
 *   옆면 네 장을 바깥으로 기울여 세움 + 술 윗면 + 바닥 → auric:palm_wine_glass
 */
public class PalmWineGlass {
    static final double BOT = 3.6, TOP = 5.0, H = 14;                 // 반폭 (아래 · 위) · 높이 (px)

    static BufferedImage texture() {
        int k = 8;
        BufferedImage big = new BufferedImage(64 * k, 64 * k, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(k, k);
        double in = 20 * (1 - BOT / TOP);                             // 아래로 갈수록 좁아짐 (옆면 40 × 56)
        Path2D side = new Path2D.Double();
        side.moveTo(0, 0);
        side.lineTo(40, 0);
        side.lineTo(40 - in, 56);
        side.lineTo(in, 56);
        side.closePath();
        g.setColor(new Color(255, 226, 238, 70));
        g.fill(side);
        Shape old = g.getClip();
        g.clip(side);
        Path2D wine = new Path2D.Double();                            // 술 (윗면은 물결)
        wine.moveTo(0, 15);
        wine.curveTo(12, 12, 26, 18, 40, 14);
        wine.lineTo(40, 51);
        wine.lineTo(0, 51);
        wine.closePath();
        g.setPaint(new LinearGradientPaint(0, 13, 0, 51, new float[]{0, .45f, 1}, new Color[]{new Color(255, 176, 208, 215), new Color(240, 112, 164, 225), new Color(206, 52, 112, 235)}));
        g.fill(wine);
        Path2D deep = new Path2D.Double();                            // 안쪽 짙은 물결
        deep.moveTo(0, 33);
        deep.curveTo(10, 27, 16, 38, 25, 31);
        deep.curveTo(31, 27, 36, 33, 40, 30);
        deep.lineTo(40, 51);
        deep.lineTo(0, 51);
        deep.closePath();
        g.setColor(new Color(186, 32, 92, 90));
        g.fill(deep);
        for (double[] c : new double[][]{{11, 19, 9, 14}, {23, 22, 8, -18}}) {    // 얼음
            AffineTransform t = g.getTransform();
            g.translate(c[0] + c[2] / 2, c[1] + c[2] / 2);
            g.rotate(Math.toRadians(c[3]));
            g.setColor(new Color(255, 232, 242, 165));
            g.fill(new RoundRectangle2D.Double(-c[2] / 2, -c[2] / 2, c[2], c[2], 2, 2));
            g.setColor(new Color(255, 255, 255, 220));
            g.setStroke(new BasicStroke(.9f));
            g.draw(new RoundRectangle2D.Double(-c[2] / 2, -c[2] / 2, c[2], c[2], 2, 2));
            g.setTransform(t);
        }
        g.setColor(new Color(255, 206, 226, 150));                    // 두꺼운 유리 바닥
        g.fill(new Rectangle2D.Double(0, 51, 40, 5));
        g.setColor(new Color(255, 255, 255, 190));                    // 반짝임
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(5.5, 6, 8.5, 40));
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(34, 8, 32.2, 26));
        g.setColor(new Color(118, 22, 62));                           // 짙은 자주 테두리
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
        g.draw(side);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Line2D.Double(0, 51, 40, 51));
        g.setClip(old);
        g.setColor(new Color(255, 190, 216, 225));                    // 술 윗면
        g.fill(new Rectangle2D.Double(42, 0, 16, 16));
        g.setColor(new Color(255, 236, 244, 220));
        g.fill(new Rectangle2D.Double(45, 4, 6, 6));
        g.fill(new Rectangle2D.Double(51, 8, 5, 5));
        g.setColor(new Color(150, 36, 84, 235));                      // 바닥
        g.fill(new Rectangle2D.Double(42, 18, 16, 16));
        g.dispose();
        BufferedImage o = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                double al = 0, r = 0, gg = 0, b = 0;
                for (int j = 0; j < k * k; j++) {
                    int v = big.getRGB(x * k + j % k, y * k + j / k), q = v >>> 24;
                    al += q;
                    r += q * (v >> 16 & 255);
                    gg += q * (v >> 8 & 255);
                    b += q * (v & 255);
                }
                o.setRGB(x, y, al == 0 ? 0x00ffb0d0 : (int) (al / k / k) << 24 | (int) (r / al) << 16 | (int) (gg / al) << 8 | (int) (b / al));
            }
        }
        return o;
    }

    public static void main(String[] a) throws Exception {
        Path root = Path.of(a[0], "assets", "auric");
        for (String d : new String[]{"items", "models/item", "textures/item"}) Files.createDirectories(root.resolve(d));
        BufferedImage tex = texture();
        ImageIO.write(tex, "png", root.resolve("textures/item/palm_wine_glass.png").toFile());
        double tilt = Math.toDegrees(Math.atan((TOP - BOT) / H)), slant = Math.hypot(H, TOP - BOT);
        StringBuilder s = new StringBuilder("{\"textures\":{\"0\":\"auric:item/palm_wine_glass\",\"particle\":\"auric:item/palm_wine_glass\"},\"elements\":[");
        List<WingModels.Quad> q = new ArrayList<>();
        double[][] uv = {{0, 0}, {10, 0}, {10, 14}, {0, 14}};
        for (int i = 0; i < 4; i++) {
            s.append(String.format(Locale.ROOT, "{\"from\":[%.3f,1,%.3f],\"to\":[%.3f,%.3f,%.3f],\"rotation\":{\"x\":%.4f,\"y\":%d,\"z\":0,\"origin\":[8,1,8]},\"shade\":false,\"light_emission\":6,"
                            + "\"faces\":{\"south\":{\"texture\":\"#0\",\"uv\":[0,0,10,14]},\"north\":{\"texture\":\"#0\",\"uv\":[10,0,0,14]}}},",
                    8 - TOP, 8 + BOT, 8 + TOP, 1 + slant, 8 + BOT, tilt, i * 90));
            double[][] r = WingModels.mul(WingModels.rot('y', i * 90), WingModels.rot('x', tilt));
            double[][] p = {{-TOP, slant, BOT}, {TOP, slant, BOT}, {TOP, 0, BOT}, {-TOP, 0, BOT}};
            for (int j = 0; j < 4; j++) {
                p[j] = WingModels.mul(r, p[j]);
                p[j] = new double[]{p[j][0] / 8, p[j][1] / 8 + .25, p[j][2] / 8};
            }
            q.add(new WingModels.Quad(p, uv, tex));
        }
        double[][] plates = {{10.4, 4.45, 42}, {1.35, 3.55, 42}};
        for (int i = 0; i < 2; i++) {
            double y = plates[i][0], w = plates[i][1], v = i * 4.5;
            s.append(String.format(Locale.ROOT, "{\"from\":[%.3f,%.3f,%.3f],\"to\":[%.3f,%.3f,%.3f],\"shade\":false,\"light_emission\":6,\"faces\":{\"up\":{\"texture\":\"#0\",\"uv\":[10.5,%.2f,14.5,%.2f]},\"down\":{\"texture\":\"#0\",\"uv\":[10.5,%.2f,14.5,%.2f]}}}%s",
                    8 - w, y, 8 - w, 8 + w, y, 8 + w, v, v + 4, v, v + 4, i == 0 ? "," : ""));
            double yy = (y - 1) / 8 + .25, d = w / 8;
            q.add(new WingModels.Quad(new double[][]{{-d, yy, -d}, {d, yy, -d}, {d, yy, d}, {-d, yy, d}}, new double[][]{{10.5, v}, {14.5, v}, {14.5, v + 4}, {10.5, v + 4}}, tex));
        }
        Files.writeString(root.resolve("models/item/palm_wine_glass.json"), s.append("]}").toString());
        Files.writeString(root.resolve("items/palm_wine_glass.json"), "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"auric:item/palm_wine_glass\"}}");
        if (a.length < 2) return;
        BufferedImage im = new BufferedImage(1500, 500, BufferedImage.TYPE_INT_RGB);
        WingModels.view(im, 0, 0, 500, 500, q, 0, 8, 6, 1200, new Color(60, 50, 70));
        WingModels.view(im, 500, 0, 500, 500, q, 35, 30, 6, 1200, new Color(60, 50, 70));
        WingModels.view(im, 1000, 0, 500, 500, q, 20, -25, 6, 1200, new Color(150, 180, 210));
        ImageIO.write(im, "png", new File(a[1]));
    }
}
