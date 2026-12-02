import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * 두께가 있는 날개 (88 악마 · 89 빛) 모델 · 그림을 리소스팩 폴더에 넣기 (Claude, 2026-12-02. wings_rp.py 대신)
 * 사용법 (프로젝트 루트) : java tools/WingModels.java <리소스팩 폴더> [미리보기.png]   — 같은 폴더의 DrawWings.java (GPT 시안 C 를 그리는 소스) 를 같이 씀
 *   빛 : 깃털을 세 층 + 몸통 앞 · 뒤 두 장으로 띄우고 (끝으로 갈수록 얇아짐), 앞 가장자리 · 어깨는 흰 입체 막대로 둘러쌈
 *   악마 : 막 (tools/demon_wing.png) 은 얇고 뒤로 휘게, 팔뼈 · 손가락뼈 · 발톱은 끝으로 갈수록 가는 입체 막대
 * 좌표 = 블록 단위 (x 몸 → 바깥, y 위, z 앞). 모델은 절반 크기, 한쪽을 x = CUT 에서 세 조각으로 자름 (Wings.java 의 CUT 과 같게).
 * 26.3 은 반투명 아이템 면을 카메라 거리순으로 정렬해 그림 (RenderTypes item_translucent sortOnUpload) → 층끼리 순서가 맞음.
 * 요소 회전 {x,y,z} = Rz·Ry·Rx (CuboidRotation.EulerXYZRotation)
 */
public class WingModels {
    static final double[] CUT = {-0.2, 0.80, 1.70, 3.2};
    static final double X0 = -0.12, SPAN = 3.0;
    static final int PX = 1024;

    record El(double[] from, double[] to, double[] org, double ry, double rz, int tex, Map<String, double[]> faces) { }

    /** 날개 한 종류 : 조각 세 개의 요소 목록 (왼쪽 기준, 조각 원점 = 8,8,8) + 그림들 */
    static class Wing {
        final String name;
        final List<List<El>> parts = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        final List<String> texName = new ArrayList<>();
        final List<BufferedImage> tex = new ArrayList<>();

        Wing(String name) {
            this.name = name;
        }

        int tex(String n, BufferedImage im) {
            texName.add(n);
            tex.add(im);
            return tex.size() - 1;
        }

        static int part(double x) {
            return x < CUT[1] ? 0 : x < CUT[2] ? 1 : 2;
        }

        static double pivot(int part) {
            return part == 0 ? 0 : CUT[part];
        }

        /** 세로 띠로 나눈 판 : z(x) 를 따라 휘어짐. 그림 세로 범위 top ~ top - h (블록) */
        void sheet(int t, double top, double h, double xa, double xb, int strips, java.util.function.DoubleUnaryOperator z) {
            TreeSet<Double> xs = new TreeSet<>(List.of(xa, xb));
            for (int i = 1; i < strips; i++) xs.add(xa + (xb - xa) * i / strips);
            for (double c : new double[]{CUT[1], CUT[2]}) {
                xs.removeIf(v -> Math.abs(v - c) < .04);
                if (c > xa && c < xb) xs.add(c);
            }
            Double p = null;
            for (double q : xs) {
                if (p != null) {
                    int k = part((p + q) / 2);
                    double za = z.applyAsDouble(p), zb = z.applyAsDouble(q), len = Math.hypot(q - p, zb - za);
                    double x = 8 + (p - pivot(k)) * 8, zz = 8 + za * 8;
                    double u0 = (p - X0) / SPAN * 16, u1 = (q - X0) / SPAN * 16;
                    parts.get(k).add(new El(new double[]{x, 8 + (top - h) * 8, zz}, new double[]{x + len * 8, 8 + top * 8, zz}, new double[]{x, 8, zz},
                            Math.toDegrees(-Math.atan2(zb - za, q - p)), 0, t,
                            Map.of("south", new double[]{u0, 0, u1, 16}, "north", new double[]{u1, 0, u0, 16})));
                }
                p = q;
            }
        }

        /** 입체 막대 : 점들 {x, y, z, 반높이, 반두께} 을 잇는 상자들. 그림 t = 4칸 팔레트 (0 위 · 1 앞뒤 · 2 아래 · 3 끝) */
        void tube(int t, List<double[]> pts) {
            List<double[]> p = new ArrayList<>();
            for (double[] b : pts) {
                if (!p.isEmpty()) {
                    double[] a = p.get(p.size() - 1);
                    for (double c : a[0] < b[0] ? new double[]{CUT[1], CUT[2]} : new double[]{CUT[2], CUT[1]}) {
                        if ((a[0] - c) * (b[0] - c) < 0) p.add(lerp(a, b, (c - a[0]) / (b[0] - a[0])));
                    }
                }
                p.add(b);
            }
            for (int i = 1; i < p.size(); i++) {
                double[] a = p.get(i - 1), b = p.get(i);
                double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len < 1e-4) continue;
                int k = part((a[0] + b[0]) / 2);
                double h = (a[3] + b[3]) / 2 * 8, d = (a[4] + b[4]) / 2 * 8, over = Math.min(.25 * h, len);   // 이음매가 벌어지지 않게 조금 겹침
                double x = 8 + (a[0] - pivot(k)) * 8, y = 8 + a[1] * 8, z = 8 + a[2] * 8;
                boolean flip = dx < 0;                        // 왼쪽으로 가는 막대 = 위아래 색이 뒤집히지 않게
                double[] up = pal(flip ? 2 : 0), down = pal(flip ? 0 : 2), mid = pal(1), end = pal(3);
                parts.get(k).add(new El(new double[]{x - over, y - h, z - d}, new double[]{x + len * 8 + over, y + h, z + d}, new double[]{x, y, z},
                        Math.toDegrees(-Math.asin(dz / len)), Math.toDegrees(Math.atan2(dy, dx)), t,
                        Map.of("up", up, "down", down, "north", mid, "south", mid, "east", end, "west", end)));
            }
        }

        static double[] pal(int i) {
            return new double[]{i * 4 + 1, 4, i * 4 + 3, 12};
        }

        void write(Path rp) throws Exception {
            Path a = rp.resolve("assets/auric");
            for (String d : new String[]{"items", "models/item", "textures/item"}) Files.createDirectories(a.resolve(d));
            for (int i = 0; i < tex.size(); i++) ImageIO.write(tex.get(i), "png", a.resolve("textures/item/" + texName.get(i) + ".png").toFile());
            for (int k = 0; k < 3; k++) {
                for (boolean left : new boolean[]{true, false}) {
                    String n = name + "_" + k + (left ? "_l" : "_r");
                    StringBuilder s = new StringBuilder("{\"textures\":{\"particle\":\"auric:item/" + texName.get(0) + "\"");
                    for (int i = 0; i < tex.size(); i++) s.append(",\"").append(i).append("\":\"auric:item/").append(texName.get(i)).append("\"");
                    s.append("},\"elements\":[");
                    boolean first = true;
                    for (El e0 : parts.get(k)) {
                        El e = left ? e0 : mirror(e0);
                        s.append(first ? "" : ",").append("{\"from\":").append(arr(e.from)).append(",\"to\":").append(arr(e.to))
                                .append(",\"shade\":false,\"light_emission\":15,\"rotation\":{\"x\":0,\"y\":").append(num(e.ry)).append(",\"z\":").append(num(e.rz))
                                .append(",\"origin\":").append(arr(e.org)).append("},\"faces\":{");
                        boolean f1 = true;
                        for (Map.Entry<String, double[]> f : new TreeMap<>(e.faces).entrySet()) {
                            s.append(f1 ? "" : ",").append("\"").append(f.getKey()).append("\":{\"texture\":\"#").append(e.tex).append("\",\"uv\":").append(arr(f.getValue())).append("}");
                            f1 = false;
                        }
                        s.append("}}");
                        first = false;
                    }
                    Files.writeString(a.resolve("models/item/" + n + ".json"), s.append("]}").toString());
                    Files.writeString(a.resolve("items/" + n + ".json"), "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"auric:item/" + n + "\"}}");
                }
            }
            System.out.println(name + " elements " + parts.get(0).size() + " / " + parts.get(1).size() + " / " + parts.get(2).size());
        }
    }

    static El mirror(El e) {
        Map<String, double[]> f = new HashMap<>();
        for (Map.Entry<String, double[]> en : e.faces.entrySet()) {
            double[] u = en.getValue();
            String n = en.getKey().equals("east") ? "west" : en.getKey().equals("west") ? "east" : en.getKey();
            f.put(n, new double[]{u[2], u[1], u[0], u[3]});
        }
        return new El(new double[]{16 - e.to[0], e.from[1], e.from[2]}, new double[]{16 - e.from[0], e.to[1], e.to[2]},
                new double[]{16 - e.org[0], e.org[1], e.org[2]}, -e.ry, -e.rz, e.tex, f);
    }

    static double[] lerp(double[] a, double[] b, double t) {
        double[] o = new double[a.length];
        for (int i = 0; i < a.length; i++) o[i] = a[i] + (b[i] - a[i]) * t;
        return o;
    }

    static String num(double v) {
        return String.format(Locale.ROOT, "%.4f", Math.abs(v) < 5e-5 ? 0 : v);
    }

    static String arr(double[] v) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) s.append(i == 0 ? "" : ",").append(num(v[i]));
        return s.append("]").toString();
    }

    /** 그림 픽셀 좌표의 곡선을 길이가 같은 n 조각의 점으로 (블록 좌표) */
    static List<double[]> sample(Shape path, int n) {
        List<double[]> q = new ArrayList<>();
        double[] c = new double[6];
        for (PathIterator it = path.getPathIterator(null, .2); !it.isDone(); it.next()) {
            if (it.currentSegment(c) != PathIterator.SEG_CLOSE) q.add(new double[]{c[0] * SPAN / PX + X0, 1.5 - c[1] * SPAN / PX});
        }
        double total = 0;
        double[] at = new double[q.size()];
        for (int i = 1; i < q.size(); i++) at[i] = total += Math.hypot(q.get(i)[0] - q.get(i - 1)[0], q.get(i)[1] - q.get(i - 1)[1]);
        List<double[]> out = new ArrayList<>();
        for (int i = 0, j = 1; i <= n; i++) {
            double want = total * i / n;
            while (j < q.size() - 1 && at[j] < want) j++;
            out.add(lerp(q.get(j - 1), q.get(j), Math.min(1, (want - at[j - 1]) / Math.max(1e-9, at[j] - at[j - 1]))));
        }
        return out;
    }

    static BufferedImage palette(int... rgb) {
        BufferedImage p = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) p.setRGB(x, y, 0xff000000 | rgb[x / 4]);
        return p;
    }

    // ----- 89 빛의 날개 -----

    static final double THICK = .085;                          // 어깨에서 반두께 (게임에서 ×1.9 블록) — 임의로 정한 값

    /** 반두께 : 몸쪽에서 조금 얇고 어깨에서 가장 두껍고 끝으로 갈수록 얇음 */
    static double lens(double x) {
        double in = Math.min(1, .45 + Math.max(0, x) * .8), out = Math.max(0, 1 - Math.max(0, x - .7) / 2.15);
        return THICK * in * Math.pow(out, .8) + .004;
    }

    static Wing light() {
        Wing w = new Wing("wing");
        int top = 320, h = 512;                                // 그림에서 쓰는 세로 줄만 (아틀라스 절약)
        double yTop = 1.5 - top * SPAN / PX, yh = h * SPAN / PX;
        int body = w.tex("wing_body", DrawWings.texture(2, 0, true).getSubimage(0, top, PX, h));
        int a = w.tex("wing_feather_a", DrawWings.texture(2, 0b00101010101, false).getSubimage(0, top, PX, h));
        int b = w.tex("wing_feather_b", DrawWings.texture(2, 0b00010101010, false).getSubimage(0, top, PX, h));
        int c = w.tex("wing_feather_c", DrawWings.texture(2, 0b11000000000, false).getSubimage(0, top, PX, h));
        int rod = w.tex("wing_rod", palette(0xffffff, 0xe4f4ff, 0x9fd2ff, 0xf2faff));
        w.sheet(body, yTop, yh, X0, X0 + SPAN, 10, x -> lens(x) * .95);
        w.sheet(c, yTop, yh, X0, X0 + SPAN, 10, x -> lens(x) * .5);
        w.sheet(a, yTop, yh, X0, X0 + SPAN, 10, x -> lens(x) * .12);
        w.sheet(b, yTop, yh, X0, X0 + SPAN, 10, x -> lens(x) * -.35);
        w.sheet(body, yTop, yh, X0, X0 + SPAN, 10, x -> -lens(x) * .95);
        List<double[]> edge = new ArrayList<>();
        List<double[]> pts = sample(DrawWings.curve(DrawWings.UPPER[2]), 30);
        for (int i = 0; i < pts.size(); i++) {
            double t = i / (double) (pts.size() - 1), x = pts.get(i)[0];
            edge.add(new double[]{x, pts.get(i)[1], 0, .016 * (1 - .65 * t) * Math.min(1, .4 + t * 6), lens(x)});
        }
        w.tube(rod, edge);
        return w;
    }

    // ----- 88 악마 날개 -----

    /** 막이 바깥으로 갈수록 뒤로 휘는 정도 */
    static double sag(double x) {
        double t = Math.max(0, x - .65) / 2.1;
        return -.20 * t * t;
    }

    static Path2D svg(String s) {
        String[] v = s.trim().split("\\s+");
        Path2D p = new Path2D.Double();
        for (int i = 0; i < v.length; ) {
            String c = v[i++];
            double[] n = new double[c.equals("C") ? 6 : 2];
            for (int j = 0; j < n.length; j++) n[j] = Double.parseDouble(v[i++]);
            if (c.equals("M")) p.moveTo(n[0], n[1]);
            else p.curveTo(n[0], n[1], n[2], n[3], n[4], n[5]);
        }
        return p;
    }

    /** 뼈 하나 : 반지름 r0 → r1, z 는 막을 따라감 */
    static void bone(Wing w, int tex, String path, int n, double r0, double r1, double lift) {
        List<double[]> p = new ArrayList<>(), q = sample(svg(path), n);
        for (int i = 0; i < q.size(); i++) {
            double t = i / (double) (q.size() - 1), r = r0 + (r1 - r0) * Math.pow(t, .75);
            p.add(new double[]{q.get(i)[0], q.get(i)[1], sag(q.get(i)[0]) + lift * Math.sin(Math.PI * t), r, r * 1.15});
        }
        w.tube(tex, p);
    }

    static Wing demon() throws Exception {
        Wing w = new Wing("demon_wing");
        BufferedImage im = ImageIO.read(new File("tools/demon_wing.png"));
        int top = 256, h = 512;
        int skin = w.tex("demon_wing_skin", im.getSubimage(0, top, PX, h));
        int bone = w.tex("demon_wing_bone", palette(0x37333f, 0x1f1d25, 0x0b0a0e, 0x2a2730));
        int horn = w.tex("demon_wing_horn", palette(0x5d5768, 0x474250, 0x332f3a, 0x4f4a59));
        w.sheet(skin, 1.5 - top * SPAN / PX, h * SPAN / PX, X0, X0 + SPAN, 12, WingModels::sag);
        // 시안 B (GPT DrawDemonWings WINGS[1]) 의 팔뼈 · 손가락뼈 · 발톱 곡선
        bone(w, bone, "M 41 512 C 100 500 136 490 166 462 C 198 430 220 380 263 372", 7, .060, .085, .02);
        bone(w, bone, "M 263 376 C 478 337 646 473 777 498 C 860 514 927 515 984 518", 11, .070, .010, .02);
        bone(w, bone, "M 263 376 C 416 374 550 548 691 613 C 776 653 843 670 893 678", 10, .056, .009, .03);
        bone(w, bone, "M 263 376 C 361 397 424 555 506 632 C 555 679 608 717 651 737", 9, .052, .009, .03);
        bone(w, horn, "M 250 364 C 262 340 262 312 229 297", 5, .052, .006, .02);
        return w;
    }

    // ----- 미리보기 : Wings.java 의 서 있는 자세 그대로 여러 각도에서 -----

    static double[][] rot(char ax, double deg) {
        double c = Math.cos(Math.toRadians(deg)), s = Math.sin(Math.toRadians(deg));
        return ax == 'x' ? new double[][]{{1, 0, 0}, {0, c, -s}, {0, s, c}} : ax == 'y' ? new double[][]{{c, 0, s}, {0, 1, 0}, {-s, 0, c}} : new double[][]{{c, -s, 0}, {s, c, 0}, {0, 0, 1}};
    }

    static double[][] mul(double[][] a, double[][] b) {
        double[][] o = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) o[i][j] += a[i][k] * b[k][j];
        return o;
    }

    static double[] mul(double[][] a, double... v) {
        double[] o = new double[3];
        for (int i = 0; i < 3; i++) for (int k = 0; k < 3; k++) o[i] += a[i][k] * v[k];
        return o;
    }

    record Quad(double[][] p, double[][] uv, BufferedImage tex) { }

    static List<Quad> scene(Wing w, double size, double wide, double lift) {
        List<Quad> out = new ArrayList<>();
        for (int m = 1; m >= -1; m -= 2) {
            double[][] r = mul(rot('y', m * 14), rot('z', m * lift));
            double[] pos = {m * .08, 1.2, -.15};
            for (int k = 0; k < 3; k++) {
                if (k > 0) {
                    double[] d = mul(r, m * (CUT[k] - (k == 1 ? 0 : CUT[1])) * size * wide, 0, 0);
                    for (int i = 0; i < 3; i++) pos[i] += d[i];
                    r = mul(r, rot('y', m * 4));
                }
                for (El e0 : w.parts.get(k)) {
                    El e = m > 0 ? e0 : mirror(e0);
                    double[][] er = mul(rot('z', e.rz), rot('y', e.ry));
                    for (Map.Entry<String, double[]> f : e.faces.entrySet()) {
                        double[] a = e.from, b = e.to, u = f.getValue();
                        double[][] c = switch (f.getKey()) {
                            case "south" -> new double[][]{{a[0], b[1], b[2]}, {b[0], b[1], b[2]}, {b[0], a[1], b[2]}, {a[0], a[1], b[2]}};
                            case "north" -> new double[][]{{b[0], b[1], a[2]}, {a[0], b[1], a[2]}, {a[0], a[1], a[2]}, {b[0], a[1], a[2]}};
                            case "up" -> new double[][]{{a[0], b[1], a[2]}, {b[0], b[1], a[2]}, {b[0], b[1], b[2]}, {a[0], b[1], b[2]}};
                            case "down" -> new double[][]{{a[0], a[1], b[2]}, {b[0], a[1], b[2]}, {b[0], a[1], a[2]}, {a[0], a[1], a[2]}};
                            case "east" -> new double[][]{{b[0], b[1], b[2]}, {b[0], b[1], a[2]}, {b[0], a[1], a[2]}, {b[0], a[1], b[2]}};
                            default -> new double[][]{{a[0], b[1], a[2]}, {a[0], b[1], b[2]}, {a[0], a[1], b[2]}, {a[0], a[1], a[2]}};
                        };
                        double[][] p = new double[4][];
                        for (int i = 0; i < 4; i++) {
                            double[] v = mul(er, c[i][0] - e.org[0], c[i][1] - e.org[1], c[i][2] - e.org[2]);
                            double[] q = mul(r, (v[0] + e.org[0] - 8) / 8 * size * wide, (v[1] + e.org[1] - 8) / 8 * size, (v[2] + e.org[2] - 8) / 8 * size);
                            p[i] = new double[]{q[0] + pos[0], q[1] + pos[1], q[2] + pos[2]};
                        }
                        out.add(new Quad(p, new double[][]{{u[0], u[1]}, {u[2], u[1]}, {u[2], u[3]}, {u[0], u[3]}}, w.tex.get(e.tex)));
                    }
                }
            }
        }
        // 사람 크기 비교용 몸통 (0.5 × 1.8)
        BufferedImage g = palette(0x8a7a6a, 0x8a7a6a, 0x8a7a6a, 0x8a7a6a);
        double[][] uv = {{1, 4}, {3, 4}, {3, 12}, {1, 12}};
        for (double z : new double[]{-.12, .12}) out.add(new Quad(new double[][]{{-.25, 1.8, z}, {.25, 1.8, z}, {.25, 0, z}, {-.25, 0, z}}, uv, g));
        for (double x : new double[]{-.25, .25}) out.add(new Quad(new double[][]{{x, 1.8, -.12}, {x, 1.8, .12}, {x, 0, .12}, {x, 0, -.12}}, uv, g));
        return out;
    }

    /** 카메라 : 등 뒤 (yaw 0) 에서 yaw 만큼 돌고 pitch 만큼 위에서 */
    static void view(BufferedImage im, int ox, int oy, int w, int h, List<Quad> q, double yaw, double pitch, double dist, double zoom, Color bg) {
        double[][] cam = mul(rot('x', pitch), rot('y', 180 + yaw));
        double[] depth = new double[w * h];
        Arrays.fill(depth, 1e9);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) im.setRGB(ox + x, oy + y, bg.getRGB());
        record V(double[][] s, Quad q, double d) { }
        List<V> vs = new ArrayList<>();
        for (Quad a : q) {
            double[][] s = new double[4][];
            double mid = 0;
            for (int i = 0; i < 4; i++) {
                double[] v = mul(cam, a.p[i][0], a.p[i][1] - 1.1, a.p[i][2]);
                double d = dist - v[2];
                mid += d / 4;
                s[i] = new double[]{w / 2.0 + v[0] / d * zoom, h / 2.0 - v[1] / d * zoom, d};
            }
            vs.add(new V(s, a, mid));
        }
        vs.sort((a, b) -> Double.compare(b.d, a.d));
        for (V v : vs) {
            for (int[] t : new int[][]{{0, 1, 2}, {0, 2, 3}}) {
                double[] a = v.s[t[0]], b = v.s[t[1]], c = v.s[t[2]];
                if (a[2] < .2 || b[2] < .2 || c[2] < .2) continue;
                double area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
                if (Math.abs(area) < 1e-9) continue;
                int x0 = (int) Math.max(0, Math.min(a[0], Math.min(b[0], c[0]))), x1 = (int) Math.min(w - 1, Math.max(a[0], Math.max(b[0], c[0])));
                int y0 = (int) Math.max(0, Math.min(a[1], Math.min(b[1], c[1]))), y1 = (int) Math.min(h - 1, Math.max(a[1], Math.max(b[1], c[1])));
                for (int y = y0; y <= y1; y++) {
                    for (int x = x0; x <= x1; x++) {
                        double px = x + .5, py = y + .5;
                        double wb = ((px - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (py - a[1])) / area, wc = ((b[0] - a[0]) * (py - a[1]) - (px - a[0]) * (b[1] - a[1])) / area, wa = 1 - wb - wc;
                        if (wa < 0 || wb < 0 || wc < 0) continue;
                        double iz = wa / a[2] + wb / b[2] + wc / c[2], d = 1 / iz;
                        if (d > depth[y * w + x] + 1e-6) continue;
                        double uu = (wa * v.q.uv[t[0]][0] / a[2] + wb * v.q.uv[t[1]][0] / b[2] + wc * v.q.uv[t[2]][0] / c[2]) * d;
                        double vv = (wa * v.q.uv[t[0]][1] / a[2] + wb * v.q.uv[t[1]][1] / b[2] + wc * v.q.uv[t[2]][1] / c[2]) * d;
                        BufferedImage tx = v.q.tex;
                        int rgb = tx.getRGB(Math.max(0, Math.min(tx.getWidth() - 1, (int) (uu / 16 * tx.getWidth()))), Math.max(0, Math.min(tx.getHeight() - 1, (int) (vv / 16 * tx.getHeight()))));
                        int al = rgb >>> 24;
                        if (al < 26) continue;
                        depth[y * w + x] = d;
                        int o = im.getRGB(ox + x, oy + y), n = 0;
                        for (int s = 0; s <= 16; s += 8) n |= ((rgb >> s & 255) * al + (o >> s & 255) * (255 - al)) / 255 << s;
                        im.setRGB(ox + x, oy + y, 0xff000000 | n);
                    }
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Wing light = light(), demon = demon();
        light.write(Path.of(args[0]));
        demon.write(Path.of(args[0]));
        if (args.length < 2) return;
        double[][] cams = {{0, 5}, {40, 10}, {78, 8}, {20, 55}, {150, 0}, {20, -40}};
        int w = 900, h = 420, ss = 2;
        BufferedImage big = new BufferedImage(w * 2 * ss, h * cams.length * ss, BufferedImage.TYPE_INT_RGB);
        List<Quad> a = scene(light, 1.9, 1.3, 0), b = scene(demon, 1.35, .8, 6);
        for (int i = 0; i < cams.length; i++) {
            view(big, 0, i * h * ss, w * ss, h * ss, a, cams[i][0], cams[i][1], 15, 930 * ss, new Color(24, 38, 78));
            view(big, w * ss, i * h * ss, w * ss, h * ss, b, cams[i][0], cams[i][1], 9, 1180 * ss, new Color(112, 134, 158));
        }
        BufferedImage p = new BufferedImage(w * 2, h * cams.length, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = p.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(big, 0, 0, w * 2, h * cams.length, null);
        g.dispose();
        ImageIO.write(p, "png", new File(args[1]));
    }
}
