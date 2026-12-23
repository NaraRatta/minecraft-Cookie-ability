from itertools import combinations
from math import cos, pi, radians, sin, sqrt
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont


OUT = Path(__file__).resolve().parent
ASSETS = OUT / "assets" / "cookie_warp"
AXES = "xyz"
ANGLE_OPTIONS = (-45, -22.5, 22.5, 45)

# Face corners in UV order, looking at the face from outside the element.
FACES = {
    "down": ((0, -1, 0), ((0, 0, 1), (1, 0, 1), (1, 0, 0), (0, 0, 0))),
    "up": ((0, 1, 0), ((0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1))),
    "north": ((0, 0, -1), ((1, 1, 0), (0, 1, 0), (0, 0, 0), (1, 0, 0))),
    "south": ((0, 0, 1), ((0, 1, 1), (1, 1, 1), (1, 0, 1), (0, 0, 1))),
    "west": ((-1, 0, 0), ((0, 1, 0), (0, 1, 1), (0, 0, 1), (0, 0, 0))),
    "east": ((1, 0, 0), ((1, 1, 1), (1, 1, 0), (1, 0, 0), (1, 0, 1))),
}

# Each material occupies one 8-pixel tile in the 32-pixel atlas.
PALETTE = {
    "crown":       ((253, 253, 255), (207, 198, 222)),
    "ice":         ((226, 243, 255), (175, 177, 202)),
    "blue":        ((168, 203, 242), (127, 132, 159)),
    "shadow":      ((113, 140, 196), (86, 88, 116)),
    "pearl":       ((239, 233, 255), (189, 172, 207)),
    "violet":      ((194, 187, 235), (143, 133, 169)),
    "deep_violet": ((155, 157, 209), (112, 107, 141)),
    "point":       ((241, 249, 255), (193, 189, 215)),
    "stream_lit":  ((231, 249, 255), (177, 178, 201)),
    "stream":      ((186, 225, 250), (141, 148, 173)),
    "stream_dark": ((148, 189, 228), (108, 115, 142)),
    "ring_lit":    ((197, 223, 249), (144, 146, 173)),
    "wisp_lit":    ((243, 232, 255), (187, 167, 200)),
    "wisp":        ((203, 187, 238), (147, 130, 169)),
    "wisp_dark":   ((166, 150, 209), (116, 102, 141)),
    "ring_dark":   ((106, 132, 183), (78, 83, 109)),
}


def rotation_matrix(axis, angle):
    matrix = np.eye(3)
    if angle:
        index = AXES.index(axis)
        first, second = (index + 1) % 3, (index + 2) % 3
        c, s = cos(radians(angle)), sin(radians(angle))
        matrix[first, first] = matrix[second, second] = c
        matrix[second, first], matrix[first, second] = s, -s
    return matrix


def uv(tile):
    index = tuple(PALETTE).index(tile)
    left, top = 4 * (index % 4), 4 * (index // 4)
    return [left, top, left + 4, top + 4]


def add_box(elements, center, half, axis, angle, material):
    center, half = np.array(center), np.array(half)
    matrix = rotation_matrix(axis, angle)
    element = {
        "from": np.round(center - half, 5).tolist(),
        "to": np.round(center + half, 5).tolist(),
        "shade": False,
        "light_emission": 15,
        "faces": {
            face: {"uv": uv(material(face, matrix @ normal)), "texture": "#atlas"}
            for face, (normal, _) in FACES.items()
        },
    }
    if angle:
        element["rotation"] = {"origin": np.round(center, 5).tolist(), "axis": axis, "angle": angle}
    elements.append(element)


def crystal_material(face, normal):
    x, y, z = normal
    if y > 0.9:
        return "crown"
    if y < -0.9:
        return "shadow"
    if y > 0.2:
        return "ice" if x + z > 0 else "crown"
    if y < -0.2:
        return "deep_violet" if x + z > 0 else "blue"
    if face in ("west", "north"):
        return "pearl" if x + z > -0.1 else "violet"
    return "ice" if x + z > 0.1 else "blue"


def star(elements):
    center = (8, 22.2, 8)
    lo, hi = 21.57, 22.83
    add_box(elements, center, (3.12 / sqrt(2), 0.63, 3.12 / sqrt(2)), "y", 45, crystal_material)
    levels = ((1.78, 2.52), (2.98, 1.83), (4.17, 1.25), (5.28, 0.84),
              (6.28, 0.56), (7.15, 0.36), (7.91, 0.22), (8.80, 0.12))
    for direction, edge, reach in ((1, hi, 1), (-1, lo, 0.91)):
        previous = edge
        for distance, width in levels:
            tip = center[1] + direction * distance * reach
            heel = previous - direction * 0.015
            add_box(elements, (8, (tip + heel) / 2, 8),
                    (width / sqrt(2), abs(tip - heel) / 2, width / sqrt(2)),
                    "y", 45, crystal_material)
            previous = tip

    arms = ((2.60, 2.16), (3.46, 1.55), (4.25, 1.09), (4.99, 0.74),
            (5.66, 0.51), (6.26, 0.34), (6.80, 0.21), (7.27, 0.115))
    for axis in ("x", "z"):
        index = AXES.index(axis)
        for direction in (-1, 1):
            previous = 0.81
            for segment, (distance, width) in enumerate(arms):
                start = previous - 0.014
                arm_center = list(center)
                arm_center[index] += direction * (start + distance) / 2
                arm_center[1] += 0.012 * (1 + index) * direction
                half = [width / sqrt(2)] * 3
                half[index] = (distance - start) / 2

                def material(face, normal):
                    if normal[index] * direction > 0.99:
                        return "point" if segment >= 6 else "ice"
                    return crystal_material(face, normal)

                add_box(elements, arm_center, half, axis, 45, material)
                previous = distance


def ribbon_point(t, strand):
    sweep = sin(pi * t)
    angle = -0.55 + 2 * pi * 0.98 * t + 0.13 * sin(2 * pi * t) + strand * (pi * 0.97 + 0.17 * sweep)
    radius = 2.00 + (3.72 - 0.34 * strand) * sweep ** 0.66 + 0.30 * t
    return np.array((8 + radius * cos(angle) + 0.42 * sin(2 * pi * t),
                     -13.80 + 26.62 * t + strand * (0.65 - 1.43 * t),
                     8 + radius * sin(angle) + 0.23 * sweep))


def ribbons(elements):
    rotations = [("y", 0, np.eye(3))]
    rotations.extend((axis, angle, rotation_matrix(axis, angle))
                     for axis in ("x", "z") for angle in ANGLE_OPTIONS)
    count = 47
    for strand, tones in enumerate((("stream_lit", "stream", "stream_dark"),
                                    ("wisp_lit", "wisp", "wisp_dark"))):
        for index in range(count):
            start = ribbon_point(index / count, strand)
            end = ribbon_point((index + 1) / count, strand)
            center, delta = (start + end) / 2, end - start
            t = (index + 0.5) / count
            fullness = sin(pi * t) ** 1.18
            width = 0.11 + (0.455 - strand * 0.085) * fullness
            axis, angle, matrix = max(rotations, key=lambda entry: entry[2][:, 1] @ delta)
            half = abs(matrix.T @ delta) / 2 + (width, 0.09 + width * 0.27, width)
            radial = np.array((center[0] - 8, 0, center[2] - 8))
            radial /= np.linalg.norm(radial)

            def material(face, normal):
                facing = normal @ radial
                if face == "up":
                    return tones[1]
                if normal[1] < -0.65 or (facing < -0.5 and normal[1] < 0.12):
                    return tones[2]
                if normal[1] > 0.34 or facing > 0.53:
                    return tones[0]
                return tones[1]

            add_box(elements, center, half, axis, angle, material)


def ring(elements):
    apothem, thickness = 2.79, 0.34
    for index in range(8):
        theta = index * pi / 4
        diagonal = index % 2
        center = (8 + apothem * sin(theta), -14.83 + diagonal * 0.027, 8 + apothem * cos(theta))
        angle = (0, 45, 0, -45)[index % 4]
        turn = index % 4 == 2

        def material(face, normal):
            if face == "up":
                return "ring_lit"
            if face == "down" or (normal[0] * sin(theta) + normal[2] * cos(theta) < -0.1):
                return "ring_dark"
            return "blue"

        length = apothem * (sqrt(2) - 1) + 0.05
        half = (thickness / 2, 0.17, length) if turn else (length, 0.17, thickness / 2)
        add_box(elements, center, half, "y", angle, material)


def shards(elements):
    for (x, y, z), angle, width, height in (
        ((12.44, 17.41, 11.60), 22.5, 0.34, 0.73),
        ((4.32, 16.25, 5.39), -22.5, 0.26, 0.59),
        ((10.15, 20.07, 2.70), 45, 0.23, 0.49),
    ):
        add_box(elements, (x, y, z), (width, height / 2, width), "z", angle, crystal_material)
        offset = rotation_matrix("z", angle) @ (0, height * 0.48, 0)
        add_box(elements, np.array((x, y, z)) + offset, (width * 0.58, height * 0.26, width * 0.58),
                "z", angle, crystal_material)


def atlas(dim):
    pixels = np.empty((32, 32, 3), dtype=np.uint8)
    for tile, colors in PALETTE.items():
        left, top, _, _ = (coordinate * 2 for coordinate in uv(tile))
        base = np.array(colors[dim])
        for v in range(8):
            for u in range(8):
                tone = round(5 - 1.2 * v + (u - 3.5) * 0.42)
                if u in (0, 7):
                    tone -= 2
                pixels[top + v, left + u] = np.clip(base + tone, 0, 255)
    return Image.fromarray(pixels)


def save_json(path, payload):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")


def write_pack(elements):
    for dim, name in enumerate(("warp_star", "warp_star_dim")):
        model_id = f"cookie_warp:item/{name}"
        texture = ASSETS / "textures" / "item" / f"{name}.png"
        texture.parent.mkdir(parents=True, exist_ok=True)
        atlas(dim).save(texture)
        save_json(ASSETS / "items" / f"{name}.json",
                  {"model": {"type": "minecraft:model", "model": model_id}})
        save_json(ASSETS / "models" / "item" / f"{name}.json", {
            "ambientocclusion": False,
            "gui_light": "front",
            "textures": {"atlas": model_id, "particle": model_id},
            "display": {
                "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "gui": {"rotation": [14, 32, 0], "translation": [0, 0, 0], "scale": [0.33] * 3},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 7.5, 0], "scale": [0.32] * 3},
            },
            "elements": elements,
        })


def model_faces(model):
    for index, element in enumerate(model["elements"]):
        start, end = (np.array(element[key]) for key in ("from", "to"))
        rotation = element.get("rotation", {})
        matrix = rotation_matrix(rotation.get("axis"), rotation.get("angle", 0))
        origin = np.array(rotation.get("origin", (0, 0, 0)))
        for name, (normal, corners) in FACES.items():
            if name not in element["faces"]:
                continue
            points = start + np.array(corners) * (end - start)
            points = (points - origin) @ matrix.T + origin
            yield index, name, matrix @ normal, points, element["faces"][name]


def overlap_on_plane(first, second):
    # The four edge directions are separating axes for these coplanar rectangles.
    for points in (first, second):
        for edge in (points[1] - points[0], points[3] - points[0]):
            axis = edge / np.linalg.norm(edge)
            a, b = first @ axis, second @ axis
            if min(a.max(), b.max()) - max(a.min(), b.min()) <= 0.000025:
                return False
    return True


def validate(model):
    elements = model["elements"]
    assert len(elements) <= 160
    for element in elements:
        assert all(-16 <= lo < hi <= 32 for lo, hi in zip(element["from"], element["to"]))
        assert element["shade"] is False and element["light_emission"] == 15
        rotation = element.get("rotation")
        assert not rotation or (rotation["axis"] in AXES and rotation["angle"] in ANGLE_OPTIONS)
        assert all(0 <= coordinate <= 16 for face in element["faces"].values() for coordinate in face["uv"])

    planes = {}
    vertices = []
    for index, name, normal, points, _ in model_faces(model):
        vertices.extend(points)
        normal *= np.sign(normal[np.flatnonzero(np.abs(normal) > 1e-7)[0]])
        key = tuple(np.round(normal, 6))
        planes.setdefault(key, []).append((normal @ points[0], index, name, points))
    collisions = []
    for faces in planes.values():
        for (a, i, f, p), (b, j, g, q) in combinations(faces, 2):
            if abs(a - b) < 0.000025 and overlap_on_plane(p, q):
                collisions.append((i, f, j, g))
    assert not collisions, f"Overlapping coplanar faces: {collisions}"

    vertices = np.array(vertices)
    lower, upper = vertices.min(axis=0), vertices.max(axis=0)
    assert np.allclose((lower + upper)[[0, 2]] / 2, 8, atol=0.02)
    assert np.allclose((lower[1], upper[1]), (-15, 31), atol=0.001)
    assert np.linalg.norm(vertices[:, (0, 2)] - 8, axis=1).max() <= 11
    return lower, upper


def draw_model(model, texture, yaw, pitch, size, scale):
    yaw, pitch = radians(yaw), radians(pitch)
    view = np.array((sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch)))
    right = np.array((cos(yaw), 0, -sin(yaw)))
    up = np.cross(view, right)
    projection = np.stack((right, -up), axis=1)
    width, height = size
    frame = np.zeros((height, width, 4), dtype=np.uint8)
    depth = np.full((height, width), -np.inf)
    texture = np.array(texture.convert("RGB"))

    # Orthographic depth is affine over each face. Resolve intersections per pixel.
    for _, _, normal, points, face in model_faces(model):
        if normal @ view <= 1e-8:
            continue
        points -= (8, 8, 8)
        screen = points @ projection * scale + (width / 2, height / 2)
        x0, y0 = np.maximum(0, np.floor(screen.min(axis=0)).astype(int))
        x1, y1 = np.minimum((width, height), np.ceil(screen.max(axis=0)).astype(int))
        x, y = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
        offsets = np.stack((x, y), axis=-1) - screen[0]
        basis = np.stack((screen[1] - screen[0], screen[3] - screen[0]), axis=1)
        u, v = np.moveaxis(offsets @ np.linalg.inv(basis).T, -1, 0)
        d0, d1, _, d3 = points @ view
        distance = d0 + u * (d1 - d0) + v * (d3 - d0)
        local_depth = depth[y0:y1, x0:x1]
        mask = (u >= 0) & (u <= 1) & (v >= 0) & (v <= 1) & (distance > local_depth)
        local_depth[mask] = distance[mask]
        left, top, right_uv, bottom = face["uv"]
        tx = np.minimum(right_uv * 2 - 1, (2 * (left + u[mask] * (right_uv - left))).astype(int))
        ty = np.minimum(bottom * 2 - 1, (2 * (top + v[mask] * (bottom - top))).astype(int))
        local_frame = frame[y0:y1, x0:x1]
        local_frame[mask, :3] = texture[ty, tx]
        local_frame[mask, 3] = 255
    return Image.fromarray(frame)


def font(name, size):
    for path in (Path("C:/Windows/Fonts") / name, Path("/usr/share/fonts/truetype/dejavu") / "DejaVuSans.ttf"):
        if path.is_file():
            return ImageFont.truetype(str(path), size)
    return ImageFont.load_default(size=size)


def preview(models, textures):
    width, height = 1192, 888
    image = Image.new("RGB", (width, height), "#10141e")
    draw = ImageDraw.Draw(image)
    draw.text((30, 23), "Warp point", font=font("seguisb.ttf", 26), fill="#e9eefb")
    draw.text((width - 30, 35), "MINECRAFT JAVA", font=font("segoeui.ttf", 12), fill="#9ca9c2", anchor="rm")
    draw.line((30, 62, width - 30, 62), fill="#333e53")
    views = ((0, 0, "0° yaw"), (30, 0, "30° yaw"), (60, 0, "60° yaw"), (37, 23, "37° yaw · 23° above"))
    for col, (yaw, pitch, label) in enumerate(views):
        left = 110 + col * 265
        draw.text((left + 124, 81), label, font=font("segoeui.ttf", 14), fill="#b3bfd6", anchor="mt")
        for row, state in enumerate(("Active", "Dim")):
            top = 111 + row * 379
            bounds = (left, top, left + 248, top + 365)
            draw.rounded_rectangle(bounds, radius=9, fill="#171e2c", outline="#29354a")
            if col == 0:
                draw.text((30, top + 178), state, font=font("seguisb.ttf", 16), fill="#b3bfd6", anchor="lm")
            panel = draw_model(models[row], textures[row], yaw, pitch, (496, 726), 14.6)
            panel = panel.resize((248, 363), Image.Resampling.LANCZOS)
            image.paste(panel, (left, top + 1), panel)
    image.save(OUT / "preview.png")


def main():
    elements = []
    star(elements)
    ribbons(elements)
    ring(elements)
    shards(elements)
    write_pack(elements)
    names = ("warp_star", "warp_star_dim")
    models = [json.loads((ASSETS / "models" / "item" / f"{name}.json").read_text(encoding="utf-8")) for name in names]
    textures = [Image.open(ASSETS / "textures" / "item" / f"{name}.png") for name in names]
    assert models[0]["elements"] == models[1]["elements"]
    assert all(texture.size == (32, 32) and texture.mode == "RGB" for texture in textures)
    lower, upper = validate(models[0])
    preview(models, textures)
    print(f"Elements per model: {len(elements)}")
    print(f"Bounding box after rotation: {tuple(np.round(lower, 3).tolist())} to {tuple(np.round(upper, 3).tolist())}")


if __name__ == "__main__":
    main()
