import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** GPT (Codex) source for the light wing art, variant C picked by the user. */
public class DrawWings {
    static final int SIZE = 1024, SS = 3;
    static final double STRETCH = 1.3;
    static Path out;
    static BufferedImage reference;

    // M, followed by cubic Bezier segments. Coordinates are in texture pixels.
    static Path2D curve(double... p) {
        Path2D path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 6)
            path.curveTo(p[i], p[i+1], p[i+2], p[i+3], p[i+4], p[i+5]);
        return path;
    }

    // Each closed feather follows two separately drawn curves through its tip.
    static final double[][][] FEATHERS = {
        {
            {403,456, 603,434,780,504,991,513, 923,569,702,567,403,456},
            {370,476, 586,453,728,570,940,562, 875,636,637,599,370,476},
            {323,490, 460,469,557,579,786,613, 727,655,538,632,323,490},
            {270,509, 413,499,497,616,679,639, 609,680,466,649,270,509},
            {227,520, 353,509,424,632,551,661, 483,687,382,663,227,520},
            {182,520, 302,535,337,650,434,673, 384,694,335,652,182,520},
            {145,520, 243,540,287,647,354,673, 317,688,274,654,145,520},
            {120,521, 200,546,237,638,287,660, 253,678,223,637,120,521},
            {94,521, 162,534,185,626,230,649, 197,660,174,622,94,521},
            {72,517, 127,535,145,610,179,628, 150,638,132,607,72,517},
            {51,513, 101,529,103,575,135,603, 111,612,90,567,51,513},
            {309,442, 548,412,685,472,875,542, 777,548,566,490,309,442},
            {242,469, 426,450,568,540,702,573, 609,599,431,550,242,469},
            {156,522, 264,489,361,578,447,610, 385,628,253,586,156,522}
        },
        {
            {433,454, 661,442,854,510,984,514, 900,562,684,547,433,454},
            {411,462, 609,455,787,545,941,548, 849,594,662,570,411,462},
            {385,471, 572,469,706,563,880,578, 817,640,624,594,385,471},
            {350,480, 502,478,639,589,802,601, 732,647,566,617,350,480},
            {301,484, 463,483,575,611,723,623, 654,672,513,639,301,484},
            {265,496, 423,501,493,623,648,645, 582,686,444,650,265,496},
            {226,508, 388,510,425,636,559,657, 509,695,390,661,226,508},
            {187,515, 322,524,379,649,480,665, 443,697,349,674,187,515},
            {155,516, 274,529,314,651,404,668, 374,698,294,666,155,516},
            {130,515, 228,529,268,645,339,666, 316,692,244,664,130,515},
            {107,516, 202,530,213,644,282,658, 251,681,194,646,107,516},
            {84,517, 164,534,180,629,227,645, 202,671,150,627,84,517},
            {65,516, 135,533,141,612,178,630, 155,648,112,605,65,516},
            {47,512, 109,529,108,581,133,604, 113,623,82,575,47,512},
            {353,440, 534,417,723,481,831,527, 738,546,516,479,353,440},
            {254,463, 443,443,560,541,682,568, 604,604,436,551,254,463},
            {181,491, 323,463,416,566,507,594, 451,626,321,578,181,491},
            {120,517, 232,487,288,575,369,609, 307,627,213,588,120,517}
        },
        {
            {329,454, 582,424,770,505,1010,514, 889,563,637,531,329,454},
            {302,466, 534,435,729,556,968,570, 886,596,602,573,302,466},
            {259,484, 480,466,605,584,839,612, 759,637,511,599,259,484},
            {217,505, 367,479,470,609,693,651, 624,685,414,638,217,505},
            {168,520, 282,501,386,620,532,664, 471,687,325,644,168,520},
            {131,523, 232,521,284,637,391,669, 344,681,240,644,131,523},
            {100,521, 172,525,209,628,288,650, 248,664,180,620,100,521},
            {72,518, 134,528,151,606,214,633, 182,648,127,599,72,518},
            {49,513, 93,523,106,572,148,603, 122,613,89,566,49,513},
            {218,458, 395,415,576,480,709,533, 606,541,417,507,218,458},
            {124,511, 268,479,364,556,480,600, 406,619,258,569,124,511}
        }
    };

    static final double[][] UPPER = {
        {41,512, 96,519,184,532,252,504, 307,481,296,443,251,424,
         319,388,423,389,530,416, 680,455,826,496,991,513},
        {41,512, 118,541,216,536,281,504, 332,479,313,433,268,417,
         346,372,461,389,563,417, 727,463,851,494,984,514},
        {41,512, 105,522,166,531,223,508, 274,487,267,457,222,439,
         305,412,421,405,521,423, 672,448,863,499,1010,514}
    };
    static final double[][] LOWER = {
        {991,513, 899,554,806,521,731,512, 652,504,592,526,522,546,
         411,578,330,604,227,581, 172,570,110,549,41,512},
        {984,514, 891,537,791,516,713,528, 616,543,553,564,477,575,
         392,607,296,615,205,577, 150,559,89,542,41,512},
        {1010,514, 876,527,763,515,684,504, 593,497,518,515,445,542,
         332,587,240,585,164,561, 114,545,71,529,41,512}
    };

    static Color c(int r, int g, int b, int a) { return new Color(r,g,b,a); }

    static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    static void stroke(Graphics2D g, Shape path, Paint paint, float width) {
        g.setPaint(paint);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    static Paint grade(double x1, double y1, double x2, double y2, float[] stops, Color... colors) {
        return new LinearGradientPaint(new Point2D.Double(x1,y1), new Point2D.Double(x2,y2), stops, colors);
    }

    static void drawFeather(Graphics2D g, double[] p, int variant, int index) {
        Path2D s = curve(p);
        s.closePath();
        double x = p[6], y = p[7];
        g.setPaint(grade(p[0],p[1],x,y,new float[]{0,.40f,.78f,1},
                c(218,248,255,18), c(155,224,255,variant == 1 ? 114 : 89),
                c(77,161,248,66 + 7 * (index % 3)), c(151,220,255,55)));
        g.fill(s);
        // The return edge grows brighter and thinner as it approaches the tip.
        Path2D returnEdge = curve(x,y,p[8],p[9],p[10],p[11],p[12],p[13]);
        stroke(g, returnEdge, grade(p[0],p[1],x,y,new float[]{0,.48f,.84f,1},
                c(188,232,255,0), c(129,201,255,52), c(130,202,255,45), c(158,222,255,0)), 7);
        stroke(g, returnEdge, grade(p[0],p[1],x,y,new float[]{0,.41f,.71f,.96f,1},
                c(212,245,255,0), c(209,243,255,105), c(226,250,255,235),
                c(248,254,255,248), c(250,254,255,184)), variant == 1 ? 2.6f : 2.35f);
        stroke(g, curve(p[0],p[1],p[2],p[3],p[4],p[5],x,y),
                grade(p[0],p[1],x,y,new float[]{0,.43f,.83f,1}, c(219,249,255,0),
                        c(204,242,255,28),c(211,243,255,140),c(240,253,255,190)), 1.55f);
    }

    static BufferedImage texture(int variant) {
        return texture(variant, -1, true);
    }

    /** mask = which feathers to draw (bit per index), body = shoulder fill and edge. Split for layered 3D wings (Claude). */
    static BufferedImage texture(int variant, int mask, boolean drawBody) {
        BufferedImage high = new BufferedImage(SIZE*SS,SIZE*SS,BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = high.createGraphics();
        quality(g);
        g.scale(SS,SS);
        Path2D upper = curve(UPPER[variant]);
        Path2D featherClip = (Path2D) upper.clone();
        featherClip.lineTo(SIZE,512);
        featherClip.lineTo(SIZE,SIZE);
        featherClip.lineTo(41,SIZE);
        featherClip.closePath();
        Shape originalClip = g.getClip();
        g.clip(featherClip);
        for (int i = 0; i < FEATHERS[variant].length; i++)
            if ((mask >> i & 1) == 1) drawFeather(g,FEATHERS[variant][i],variant,i);

        g.setClip(originalClip);
        if (drawBody) {
        Path2D body = (Path2D) upper.clone();
        body.append(curve(LOWER[variant]),true);
        body.closePath();
        g.setPaint(grade(52,515,UPPER[variant][24],512,new float[]{0,.12f,.33f,.56f,.81f,1},
                c(235,252,255,220),c(246,253,255,225),c(228,249,255,225),
                c(171,226,255,variant == 1 ? 185 : 143),c(98,180,252,61),c(171,222,255,54)));
        g.fill(body);
        Shape clip = g.getClip();
        g.clip(body);
        // Translucent bands between the shoulder and the long outer feathers.
        Path2D ribbon = curve(43,512, 160,553,266,528,310,481, 361,427,455,418,606,448,
                510,455,448,487,386,521, 272,585,150,566,43,512);
        g.setPaint(grade(44,512,608,448,new float[]{0,.35f,.67f,1},
                c(247,254,255,19),c(255,255,255,105),c(236,253,255,variant == 1 ? 162 : 145),c(230,250,255,0)));
        g.fill(ribbon);
        Path2D shadow = curve(83,529, 233,571,339,533,432,480,
                515,433,586,450,718,488, 556,470,493,492,426,530, 292,605,183,556,83,529);
        g.setPaint(grade(100,530,714,488,new float[]{0,.47f,.77f,1},
                c(92,180,247,0),c(80,165,243,54),c(91,175,250,38),c(122,204,252,0)));
        g.fill(shadow);
        stroke(g,curve(83,530, 228,577,322,548,415,501, 489,463,569,461,702,493),
                grade(83,530,702,493,new float[]{0,.42f,.7f,1}, c(242,254,255,0),
                        c(247,254,255,137),c(238,252,255,92),c(229,249,255,0)),2.1f);
        g.setClip(clip);

        double tip = UPPER[variant][24];
        stroke(g,upper,grade(41,512,tip,512,new float[]{0,.16f,.38f,.75f,1},
                c(143,219,255,22), c(147,218,255,83),c(141,217,255,97),
                c(136,208,255,50),c(164,223,255,26)),8.2f);
        stroke(g,upper,grade(41,512,tip,512,new float[]{0,.15f,.42f,.83f,1},
                c(237,252,255,198),c(243,254,255,243),c(240,254,255,255),
                c(224,248,255,229),c(232,251,255,168)),3.5f);
        }
        g.dispose();

        // Alpha-weighted area downsampling preserves thin white edges and avoids dark fringes.
        BufferedImage result = new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) high.getRaster().getDataBuffer()).getData();
        int[] down = ((DataBufferInt) result.getRaster().getDataBuffer()).getData();
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int a=0,r=0,b=0,green=0;
            for (int dy = 0; dy < SS; dy++) for (int dx = 0; dx < SS; dx++) {
                int argb = pixels[(y*SS+dy)*SIZE*SS+x*SS+dx];
                a += argb >>> 24;
                r += argb >>> 16 & 255;
                green += argb >>> 8 & 255;
                b += argb & 255;
            }
            down[y*SIZE+x] = a < (SS*SS+1)/2 ? 0x008bd5ff :
                    ((a+SS*SS/2)/(SS*SS) << 24) | ((r*255+a/2)/a << 16) |
                    ((green*255+a/2)/a << 8) | ((b*255+a/2)/a);
        }
        return result;
    }

    static BufferedImage gameAlpha(BufferedImage texture) {
        BufferedImage visible = new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB);
        int[] src = ((DataBufferInt) texture.getRaster().getDataBuffer()).getData();
        int[] dst = ((DataBufferInt) visible.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < src.length; i++) dst[i] = (src[i] >>> 24) < 26 ? 0x008bd5ff : src[i];
        return visible;
    }

    static final String[] SCENES = {"BLUE NIGHT", "DEEP DARK", "DAYLIGHT"};
    static final Color[] TOP = {new Color(20,40,96),new Color(6,9,17),new Color(87,155,211)};
    static final Color[] BOTTOM = {new Color(48,94,163),new Color(16,20,33),new Color(206,229,245)};

    static void pair(Graphics2D g, BufferedImage wing, double cx, double rootY, double span) {
        final int cropTop = 360, cropHeight = 370;
        int outer = 1023;
        while (outer > 41 && !visibleColumn(wing,outer,cropTop,cropHeight)) outer--;
        double scale = span/(2*STRETCH*(outer-41)+171);
        int w = (int)Math.round(SIZE*STRETCH*scale);
        int h = (int)Math.round(cropHeight*scale);
        BufferedImage crop = wing.getSubimage(0,cropTop,SIZE,cropHeight);
        Image scaled = crop.getScaledInstance(w,h,Image.SCALE_AREA_AVERAGING);
        // Complete the area average before reflecting the same image into the second wing.
        Image ready = new javax.swing.ImageIcon(scaled).getImage();
        double anchorX = 41.0*w/SIZE;
        double anchorY = (512.0-cropTop)*h/cropHeight;
        for (int side : new int[]{-1,1}) {
            AffineTransform tx = new AffineTransform();
            tx.translate(Math.rint(cx+side*(85.5*scale-anchorX)),Math.rint(rootY-anchorY));
            tx.scale(side,1);
            g.drawImage(ready,tx,null);
        }
    }

    static boolean visibleColumn(BufferedImage wing, int x, int top, int height) {
        for (int y = top; y < top+height; y++)
            if ((wing.getRGB(x,y) >>> 24) >= 26) return true;
        return false;
    }
    static void scene(Graphics2D g, BufferedImage wing, int x, int y, int w, int h, int scene, boolean small) {
        g.setPaint(new GradientPaint(x,y,TOP[scene],x,y+h,BOTTOM[scene]));
        g.fillRect(x,y,w,h);
        g.setColor(scene == 2 ? new Color(11,42,75) : new Color(222,238,255));
        g.setFont(new Font("SansSerif",Font.BOLD,12));
        g.drawString(SCENES[scene]+(small ? "  /  256 PX" : ""),x+14,y+22);
        pair(g,wing,x+w/2.0,y+h*.51,small ? 256 : w*.95);
    }

    static void preview(BufferedImage wing, String name) throws Exception {
        BufferedImage sheet = new BufferedImage(1080,794,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        quality(g);
        g.setColor(new Color(12,20,38));
        g.fillRect(0,0,1080,794);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif",Font.BOLD,21));
        g.drawString(name+"  /  IN-GAME WIDTH 1.3x",16,32);
        for(int i=0;i<3;i++) {
            scene(g,wing,16,49+i*246,768,230,i,false);
            scene(g,wing,796,49+i*246,268,230,i,true);
        }
        g.dispose();
        ImageIO.write(sheet,"PNG",out.resolve(name).resolve("preview.png").toFile());
    }

    static void compare(BufferedImage[] wings) throws Exception {
        BufferedImage sheet = new BufferedImage(1592,819,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        quality(g);
        g.setColor(new Color(12,20,38));
        g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif",Font.BOLD,24));
        g.drawString("LIGHT WINGS  /  1.3x",16,33);
        String[] titles = {"A  /  FLOWING LINE", "B  /  LAYERED FEATHERS", "C  /  SPLIT TIPS"};
        for(int v=0;v<3;v++) {
            int x=16+v*408;
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif",Font.BOLD,16));
            g.drawString(titles[v],x,71);
            for (int i=0;i<3;i++) scene(g,wings[v],x,85+i*177,392,165,i,false);
            scene(g,wings[v],x,616,392,187,0,true);
        }
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif",Font.BOLD,16));
        g.drawString("REF-2",1240,71);
        int width=336, height=reference.getHeight()*width/reference.getWidth();
        g.drawImage(reference,1240,85,width,height,null);
        g.dispose();
        ImageIO.write(sheet,"PNG",out.resolve("compare.png").toFile());
    }

    public static void main(String[] args) throws Exception {
        out = Path.of(args.length == 0 ? "out1" : args[0]);
        reference = ImageIO.read(out.toAbsolutePath().getParent().resolve("ref-2.png").toFile());
        BufferedImage[] wings = new BufferedImage[3];
        for (int v = 0; v < 3; v++) {
            String name = String.valueOf((char)('A'+v));
            Path folder = Files.createDirectories(out.resolve(name));
            BufferedImage texture = texture(v);
            ImageIO.write(texture,"PNG",folder.resolve("wing_full.png").toFile());
            wings[v] = gameAlpha(texture);
            preview(wings[v],name);
        }
        compare(wings);
    }
}
