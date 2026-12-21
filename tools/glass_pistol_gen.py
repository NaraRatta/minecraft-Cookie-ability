"""Build glass_pistol.txt. Use --preview to also render the three PNGs.

Model generation uses the standard library. Previews require NumPy and Pillow.
"""

import argparse
from collections import Counter
from dataclasses import dataclass
from itertools import combinations, product
from math import atan2, cos, degrees, dist, hypot, radians, sin, sqrt, tan
from pathlib import Path


ROOT = Path(__file__).resolve().parent
WHITE = "SMOOTH_QUARTZ"
SILVER = "IRON_BLOCK"
FROST = "WHITE_CONCRETE"
SHADE = "LIGHT_GRAY_CONCRETE"
DEEP = "DARK_PRISMARINE"
TEAL = "PRISMARINE_BRICKS"
CYAN = "CYAN_CONCRETE"
GOLD = "GOLD_BLOCK"
VIOLET = "AMETHYST_BLOCK"
LIGHT = "SEA_LANTERN"
ICE = "LIGHT_BLUE_STAINED_GLASS"
PEARL = "WHITE_STAINED_GLASS"
CLEAR = "GLASS"

SIGNS = tuple(product((-1, 1), repeat=3))


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def sub(a, b):
    return tuple(x - y for x, y in zip(a, b))


def scale(a, factor):
    return tuple(x * factor for x in a)


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def cross(a, b):
    x, y, z = a
    u, v, w = b
    return y * w - z * v, z * u - x * w, x * v - y * u


def rotate(q, v):
    twice = scale(cross(q[:3], v), 2)
    return add(v, add(scale(twice, q[3]), cross(q[:3], twice)))


@dataclass(frozen=True)
class Box:
    group: str
    center: tuple
    size: tuple
    q: tuple
    material: str
    glow: int

    def axes(self):
        return [rotate(self.q, v) for v in ((1, 0, 0), (0, 1, 0), (0, 0, 1))]

    def corner(self):
        return sub(self.center, rotate(self.q, scale(self.size, 0.5)))

    def vertices(self):
        return tuple(
            add(self.center, rotate(self.q, tuple(s * d / 2 for s, d in zip(signs, self.size))))
            for signs in SIGNS
        )


class Model:
    def __init__(self):
        self.boxes = []
        self.group = ""

    def box(self, center, size, material, *, pitch=0, roll=0, glow=0):
        if pitch and roll:
            raise ValueError("Use one rotation axis per box")
        if roll and center[0]:
            raise ValueError("Use band() for mirrored rolls")
        p, r = radians(pitch) / 2, radians(roll) / 2
        self.boxes.append(Box(self.group, center, size, (sin(p), 0, sin(r), cos(p + r)), material, glow))

    def pair(self, x, yz, size, material, *, pitch=0, glow=0):
        for sign in (-1, 1):
            self.box((sign * x, *yz), size, material, pitch=pitch, glow=glow)

    def bar(self, start, end, width, depth, material, *, x=0, glow=0):
        """Lay a cuboid's local Z axis along two points in the YZ plane."""
        dy, dz = sub(end, start)
        yz = scale(add(start, end), 0.5)
        size = (width, depth, hypot(dy, dz))
        pitch = degrees(atan2(-dy, dz))
        if x:
            self.pair(x, yz, size, material, pitch=pitch, glow=glow)
        else:
            self.box((0, *yz), size, material, pitch=pitch, glow=glow)

    def band(self, y, z, radius, depth, length, materials, *, stagger=0.07, glow=0):
        """Eight flats at the given outer apothem, with staggered bevel end caps."""
        for index in range(8):
            angle = index * 45
            r = radians(angle)
            center = (-(radius - depth / 2) * sin(r), y + (radius - depth / 2) * cos(r),
                      z + (stagger if index % 2 else 0))
            # With a flush end cap, cut back to the inner chord for separated panes.
            chord = (radius if stagger else radius - depth) * 2 * tan(radians(22.5))
            material = materials[index] if isinstance(materials, tuple) else materials
            q = (0, 0, sin(r / 2), cos(r / 2))
            self.boxes.append(Box(self.group, center, (chord - 0.022, depth, length), q, material, glow))


def build():
    m = Model()
    chamber_y = 3.04
    shell = (CLEAR, PEARL, ICE, PEARL, CLEAR, PEARL, ICE, PEARL)
    pearl_metal = (WHITE, SILVER, WHITE, SHADE, WHITE, SHADE, WHITE, SILVER)
    dark_metal = (TEAL, DEEP, TEAL, DEEP, TEAL, DEEP, TEAL, DEEP)

    m.group = "Glass barrel and its suspended light"
    m.band(chamber_y, 11.42, 1.68, 0.225, 14.32, shell, stagger=0)
    m.box((0, chamber_y, 11.28), (0.66, 0.66, 15.06), LIGHT, glow=1)
    focus_metal = (SILVER, VIOLET, TEAL, DEEP, TEAL, DEEP, TEAL, VIOLET)
    for z, radius, thickness, length, finish in (
        (7.15, 1.10, 0.25, 0.34, dark_metal),
        (11.35, 1.28, 0.28, 0.48, focus_metal),
        (15.55, 1.10, 0.25, 0.34, dark_metal),
    ):
        m.band(chamber_y, z, radius, thickness, length, finish)
        m.box((0, chamber_y + radius - thickness - 0.03, z + 0.18),
              (0.36, 0.33, length / 2 + 0.22), GOLD)
    m.box((0, chamber_y, 11.35), (0.84, 0.84, 0.67), VIOLET, roll=45)
    m.box((0, chamber_y, 4.86), (0.96, 0.96, 0.54), VIOLET, roll=45)
    m.box((0, chamber_y, 17.95), (0.95, 0.95, 0.42), TEAL, roll=45)

    m.group = "Octagonal breech collar and open muzzle"
    m.band(chamber_y, 4.12, 1.93, 0.35, 1.22, pearl_metal)
    m.band(chamber_y, 18.63, 1.88, 0.26, 1.05, dark_metal)
    m.band(chamber_y, 19.86, 2.04, 0.50, 1.91, pearl_metal)
    m.band(chamber_y, 20.34, 1.67, 0.25, 0.78, dark_metal, stagger=-0.07)
    m.pair(1.88, (chamber_y, 18.68), (0.235, 0.44, 0.29), GOLD)
    m.pair(1.975, (chamber_y, 20.34), (0.235, 0.65, 0.26), TEAL)
    m.box((0, chamber_y, 19.43), (3.22, 2.22, 0.26), DEEP)
    m.box((0, chamber_y, 19.50), (2.22, 3.22, 0.26), DEEP)
    m.box((0, chamber_y, 19.71), (0.95, 0.95, 0.52), CYAN, roll=45)
    m.box((0, chamber_y, 20.02), (0.55, 0.55, 0.27), LIGHT, roll=45, glow=1)

    m.group = "Faceted receiver and silver underframe"
    m.band(2.97, -0.68, 1.78, 0.47, 6.55, pearl_metal)
    m.box((0, 2.96, -0.22), (2.57, 2.38, 8.18), DEEP)
    m.box((0, 2.97, 2.97), (2.08, 2.08, 2.40), SILVER, roll=45)
    m.pair(1.776, (3.05, -0.33), (0.22, 0.96, 4.57), DEEP, pitch=-4)
    m.bar((2.91, -1.86), (3.20, 1.61), 0.225, 0.35, TEAL, x=1.92)
    m.pair(1.945, (3.02, -2.25), (0.27, 0.38, 0.43), VIOLET, pitch=45)
    m.pair(1.953, (3.20, 2.00), (0.238, 0.34, 0.29), GOLD, pitch=45)
    m.box((0, 0.885, 2.13), (2.92, 0.81, 10.37), WHITE)
    m.bar((0.26, -2.96), (1.05, 2.32), 2.64, 0.83, SILVER)
    m.bar((0.51, 5.69), (1.48, 12.46), 2.44, 0.58, SILVER)
    m.bar((1.11, 9.80), (1.45, 16.36), 1.32, 0.62, WHITE)
    m.box((0, 1.38, 16.74), (1.01, 0.28, 2.42), DEEP)
    m.bar((0.99, 4.19), (1.14, 7.10), 0.24, 0.25, GOLD, x=1.41)
    m.bar((0.89, 7.43), (1.32, 10.47), 0.225, 0.25, TEAL, x=1.17)

    m.group = "Raked grip with inset glass and a silver heel"
    m.bar((-8.06, -3.40), (0.49, -0.64), 2.02, 2.80, DEEP)
    m.bar((-7.70, -4.40), (-0.08, -1.97), 2.49, 0.47, SILVER)
    m.bar((-7.85, -2.05), (-0.51, 0.37), 2.38, 0.46, WHITE)
    m.bar((-7.31, -3.27), (-1.13, -1.19), 0.28, 1.66, SHADE, x=1.05)
    m.bar((-6.94, -3.07), (-1.63, -1.27), 0.34, 1.21, ICE, x=1.25)
    m.bar((-6.65, -3.50), (-1.96, -1.93), 0.22, 0.24, TEAL, x=1.39)
    m.pair(1.23, (-7.27, -3.08), (0.34, 0.31, 0.31), GOLD, pitch=45)
    m.pair(1.28, (-1.30, -1.14), (0.34, 0.31, 0.31), VIOLET, pitch=45)
    m.box((0, -8.06, -3.32), (2.86, 0.53, 3.14), WHITE, pitch=-9)
    m.box((0, -8.53, -3.39), (2.58, 0.37, 2.69), SILVER, pitch=-9)
    m.box((0, -8.30, -3.48), (3.00, 0.21, 2.31), TEAL, pitch=-9)
    for y, z in ((-5.23, -0.92), (-5.91, -1.14), (-6.59, -1.37)):
        m.box((0, y, z), (1.46, 0.25, 0.29), DEEP, pitch=18)

    m.group = "Trigger and swept trigger guard"
    m.bar((-1.68, -0.14), (-3.26, 1.73), 1.04, 0.37, SILVER)
    m.bar((-3.26, 1.53), (-3.27, 4.89), 1.40, 0.40, WHITE)
    m.bar((-3.26, 4.77), (-2.37, 6.20), 1.19, 0.39, SILVER)
    m.bar((-2.46, 6.11), (0.72, 7.02), 1.34, 0.45, WHITE)
    m.bar((-3.27, 2.18), (-3.275, 4.33), 1.52, 0.22, TEAL)
    m.bar((0.86, 3.50), (-1.01, 3.29), 0.54, 0.40, SHADE)
    m.bar((-0.87, 3.32), (-1.74, 2.63), 0.69, 0.36, SILVER)
    m.bar((-1.56, 2.79), (-1.83, 2.55), 0.83, 0.26, GOLD)

    m.group = "Sights, hammer and stepped crystal fins"
    m.box((0, 5.06, 19.90), (1.02, 0.32, 1.06), DEEP)
    m.bar((5.08, 19.51), (5.50, 20.14), 0.54, 0.31, SILVER)
    m.box((0, 5.49, 20.20), (0.35, 0.25, 0.31), LIGHT, pitch=-30, glow=1)
    m.box((0, 4.82, 1.94), (1.26, 0.31, 1.13), DEEP)
    m.pair(0.62, (5.15, 1.87), (0.39, 0.47, 0.71), WHITE, pitch=-12)
    m.pair(0.62, (5.31, 1.43), (0.24, 0.23, 0.22), CYAN, glow=1)
    m.bar((3.50, -3.84), (5.11, -4.66), 1.23, 0.52, SHADE)
    m.bar((4.98, -4.55), (5.49, -4.86), 1.69, 0.46, SILVER)
    m.box((0, 5.67, -4.82), (1.30, 0.23, 0.39), TEAL, pitch=-18)
    m.bar((4.43, -1.22), (6.66, -2.71), 0.69, 0.59, ICE)
    m.bar((5.95, -2.32), (7.19, -3.19), 0.32, 0.32, PEARL)
    m.bar((4.48, -1.55), (5.82, -3.24), 0.42, 0.41, VIOLET, x=0.87)
    m.bar((5.30, -2.61), (6.28, -3.86), 0.24, 0.235, ICE, x=0.87)
    return m.boxes


def format_num(number):
    return f"{number:.8f}".rstrip("0").rstrip(".") if abs(number) >= 5e-9 else "0"


def export(path, boxes):
    lines = [
        "# Glass pistol | Minecraft block-display model",
        "# Pixels (16 px/block). Rotate each cuboid around the exported corner.",
        "# cornerX cornerY cornerZ qx qy qz qw sizeX sizeY sizeZ BLOCK_MATERIAL glow",
    ]
    last_group = None
    for box in boxes:
        if box.group != last_group:
            last_group = box.group
            lines.append("# " + last_group)
        fields = (*box.corner(), *box.q, *box.size)
        lines.append(" ".join([*(format_num(n) for n in fields), box.material, str(box.glow)]))
    path.write_text("\n".join(lines) + "\n", encoding="ascii")


def load(path):
    boxes = []
    group = ""
    for line in path.read_text(encoding="ascii").splitlines():
        if line.startswith("# "):
            group = line[2:]
        elif line.strip():
            *numbers, material, glow = line.split()
            x, y, z, qx, qy, qz, qw, sx, sy, sz = map(float, numbers)
            q, size = (qx, qy, qz, qw), (sx, sy, sz)
            center = add((x, y, z), rotate(q, scale(size, 0.5)))
            boxes.append(Box(group, center, size, q, material, int(glow)))
    return boxes


def face_clearance(boxes):
    """Find overlapping rectangles on parallel planes less than 0.05 px apart."""
    faces = []
    for index, box in enumerate(boxes):
        axes = box.axes()
        for k, normal in enumerate(axes):
            side_axes = [(axes[i], box.size[i] / 2) for i in range(3) if i != k]
            for sign in (-1, 1):
                center = add(box.center, scale(normal, sign * box.size[k] / 2))
                faces.append((index, k, sign, center, normal, side_axes))

    issues = []
    for (i, k, s, a, an, ae), (j, l, t, b, bn, be) in combinations(faces, 2):
        if i == j or abs(dot(an, bn)) < 1 - 1e-12:
            continue
        delta = sub(b, a)
        gap = abs(dot(delta, an))
        if gap >= 0.05 - 1e-7:
            continue
        # Separating axis test in the plane. A shared edge has no overlap area.
        for axis, _ in ae + be:
            reach = sum(abs(dot(axis, edge)) * half for edge, half in ae + be)
            if abs(dot(delta, axis)) >= reach - 1e-7:
                break
        else:
            issues.append((i + 1, "XYZ"[k] + ("+" if s > 0 else "-"),
                           j + 1, "XYZ"[l] + ("+" if t > 0 else "-"), round(gap, 6)))
    return issues


def validate(boxes):
    assert 90 <= len(boxes) <= 150
    minimum = min(min(box.size) for box in boxes)
    error = max(abs(sqrt(dot(box.q, box.q)) - 1) for box in boxes)
    assert minimum >= 0.20 and error < 1e-7
    assert all(box.material in PALETTE and box.glow in (0, 1) for box in boxes)

    def arrangement(sign):
        return Counter(
            (box.material, box.glow, tuple(sorted(
                (round(sign * x, 5), round(y, 5), round(z, 5)) for x, y, z in box.vertices()
            )))
            for box in boxes
        )

    assert arrangement(1) == arrangement(-1), "Asymmetric cuboid geometry"
    bounds = tuple((min(axis), max(axis)) for axis in zip(*(v for b in boxes for v in b.vertices())))
    (xmin, xmax), (ymin, ymax), (zmin, zmax) = bounds
    assert 3.5 <= xmax - xmin <= 4.5 and 15 <= ymax - ymin <= 17 and 25 <= zmax - zmin <= 27
    issues = face_clearance(boxes)
    print(f"{len(boxes)} cuboids, minimum dimension {minimum:.3f} px")
    print("Bounds " + "  ".join(f"{a} {lo:.3f} to {hi:.3f}" for a, (lo, hi) in zip("XYZ", bounds)))
    print(f"X reflection verified, maximum quaternion norm error {error:.2g}")
    if issues:
        raise ValueError(f"Overlapping parallel faces within 0.05 px: {issues}")
    print("Overlapping parallel faces within 0.05 px: 0")


# Preview material colors and front-surface opacities.
PALETTE = {
    WHITE: ((228, 230, 225), 1),
    SILVER: ((186, 200, 205), 1),
    FROST: ((222, 231, 231), 1),
    SHADE: ((131, 145, 152), 1),
    DEEP: ((43, 79, 78), 1),
    TEAL: ((101, 170, 155), 1),
    CYAN: ((32, 139, 162), 1),
    GOLD: ((239, 192, 87), 1),
    VIOLET: ((159, 114, 210), 1),
    LIGHT: ((159, 248, 242), 1),
    ICE: ((106, 185, 243), 0.22),
    PEARL: ((187, 222, 246), 0.19),
    CLEAR: ((174, 225, 241), 0.12),
}


def render_previews(boxes):
    import numpy as np
    from PIL import Image, ImageFilter

    def unit(vector):
        return vector / np.linalg.norm(vector)

    def render(filename, resolution, camera):
        width, height = (2 * n for n in resolution)
        view = unit(np.array(camera, dtype=float))
        right = unit(np.cross(view, (0, 1, 0)))
        up = np.cross(right, view)
        basis = np.array([right, -up, view])
        light = unit(np.array([0.69, 1.13, 0.47]))
        fill = unit(np.array([-0.62, 0.12, 0.82]))
        vertices = np.array([v for box in boxes for v in box.vertices()]) @ basis.T
        lo, hi = vertices[:, :2].min(axis=0), vertices[:, :2].max(axis=0)
        framing = np.array([0.85, 0.79]) * [width, height]
        zoom = min(framing / (hi - lo))
        offset = np.array([width * 0.50, height * 0.49]) - (lo + hi) * zoom / 2

        opaque_z = np.full((height, width), -np.inf, dtype=np.float32)
        glass_z = opaque_z.copy()
        opaque_rgb = np.zeros((height, width, 3), dtype=np.float32)
        glass_rgb = opaque_rgb.copy()
        glass_alpha = np.zeros((height, width), dtype=np.float32)
        emitter = glass_alpha.copy()

        for box in boxes:
            base, opacity = PALETTE[box.material]
            base = np.array(base, dtype=np.float32)
            solid = opacity == 1
            depth_map = opaque_z if solid else glass_z
            rgb_map = opaque_rgb if solid else glass_rgb
            axes = np.array(box.axes())
            half_size = 0.5 * np.array(box.size)
            for axis in range(3):
                normal = axes[axis]
                incidence = normal @ view
                if abs(incidence) < 1e-7:
                    continue
                side = np.sign(incidence)
                normal = side * normal
                center = np.array(box.center) + normal * half_size[axis]
                tangent = [(axis + 1) % 3, (axis + 2) % 3]
                u_axis, v_axis = axes[tangent]
                u_half, v_half = half_size[tangent]
                u_basis, v_basis = basis @ u_axis, basis @ v_axis
                center_view = basis @ center
                mid = center_view[:2] * zoom + offset
                span = (np.abs(u_basis[:2]) * u_half + np.abs(v_basis[:2]) * v_half) * zoom
                x1, y1 = np.maximum(np.floor(mid - span).astype(int), 0)
                x2, y2 = np.minimum(np.ceil(mid + span).astype(int) + 1, [width, height])
                if x1 >= x2 or y1 >= y2:
                    continue
                a, b = np.linalg.inv(np.column_stack((u_basis[:2], v_basis[:2])) * zoom)
                dx = np.arange(x1, x2)[None, :] + 0.5 - mid[0]
                dy = np.arange(y1, y2)[:, None] + 0.5 - mid[1]
                u, v = a[0] * dx + a[1] * dy, b[0] * dx + b[1] * dy
                z = center_view[2] + u * u_basis[2] + v * v_basis[2]
                region = np.s_[y1:y2, x1:x2]
                draw = (np.abs(u) <= u_half) & (np.abs(v) <= v_half) & (z > depth_map[region])
                if not np.any(draw):
                    continue
                u, v = u[draw], v[draw]
                edge = np.minimum(u_half - np.abs(u), v_half - np.abs(v))
                hard_edge = np.exp(-edge / 0.034)
                inset_edge = np.exp(-edge / 0.12)
                ux = np.clip((8 * (1 + u / u_half)).astype(int), 0, 15)
                vx = np.clip((8 * (1 + v / v_half)).astype(int), 0, 15)
                grain = ((ux * 31 + vx * 17 + ux * vx * 13) % 19 - 9) / 9
                diffuse = max(0, normal @ light)
                bounce = max(0, normal @ fill)
                if solid:
                    ambient = 0.57 + 0.39 * diffuse + 0.17 * bounce
                    texture = 0.047 if box.material in (DEEP, TEAL, VIOLET, LIGHT) else 0.016
                    highlight = (14 + 29 * diffuse) * hard_edge - 9 * inset_edge
                    rim = ((normal @ unit(np.array([-0.4, 0.7, -0.5]))) + 1) * 0.5
                    shade = ambient + grain * texture + 0.027 * v / v_half
                    rgb = base * shade[:, None]
                    rgb += highlight[:, None] + (1 - diffuse) * np.array([-6, 3, 12]) + rim * 3
                    if box.glow:
                        rgb = (base * 0.77 + np.array([66, 81, 81])) + (grain * 5)[:, None]
                    emitter[region][draw] = float(box.glow)
                else:
                    fresnel = (1 - abs(incidence)) ** 2
                    reflection = np.exp(-((v / v_half + 0.69 + 0.25 * u / u_half) / 0.11) ** 2)
                    rgb = base + (24 * diffuse + 20 * hard_edge + 17 * reflection)[:, None]
                    glass_alpha[region][draw] = np.minimum(
                        0.86, opacity + 0.29 * fresnel + 0.50 * hard_edge + 0.13 * reflection
                    )
                rgb_map[region][draw] = np.clip(rgb, 0, 255)
                depth_map[region][draw] = z[draw]

        x = np.linspace(-1, 1, width, dtype=np.float32)[None, :]
        y = np.linspace(-1, 1, height, dtype=np.float32)[:, None]
        vignette = np.exp(-1.7 * x**2 - 2.0 * (y + 0.12) ** 2)
        background = np.array([8, 14, 25]) + vignette[:, :, None] * np.array([19, 27, 37])
        result = np.where(np.isfinite(opaque_z)[:, :, None], opaque_rgb, background)
        alpha = np.where(glass_z > opaque_z, glass_alpha, 0)
        result = result * (1 - alpha[:, :, None]) + glass_rgb * alpha[:, :, None]
        emission = Image.fromarray(np.uint8(emitter * (1 - alpha * 0.47) * 255))
        for radius, strength in ((0.18, 0.26), (0.57, 0.15)):
            bloom = np.asarray(emission.filter(ImageFilter.GaussianBlur(float(zoom * radius))))
            result += bloom[:, :, None] * strength * np.array([0.48, 0.88, 1.0])
        image = Image.fromarray(np.uint8(np.clip(result, 0, 255)))
        image.resize(resolution, Image.Resampling.LANCZOS).save(ROOT / filename)

    render("preview_side.png", (1280, 820), (1, 0, 0))
    render("preview_front.png", (560, 960), (0, 0, 1))
    render("preview_34.png", (1280, 960), (1, 0.43, 0.93))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preview", action="store_true", help="also write the three preview PNGs")
    args = parser.parse_args()
    path = ROOT / "glass_pistol.txt"
    export(path, build())
    boxes = load(path)
    validate(boxes)
    if args.preview:
        render_previews(boxes)


if __name__ == "__main__":
    main()
