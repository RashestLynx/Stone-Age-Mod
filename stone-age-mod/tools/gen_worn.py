"""The quiver, and everything worn over a shoulder: pictures for both games, and the shapes, recipes and items of Bedrock.

Run it in the folder above this one: python tools/gen_worn.py
"""
import json, os, random
from PIL import Image

JA = 'java/src/main/resources/'
JT = JA + 'assets/living_seasons/textures/'
BR, BB = 'bedrock/resource/', 'bedrock/behavior/'
random.seed(7)


def save(im, *paths):
    for p in paths:
        os.makedirs(os.path.dirname(p), exist_ok=True)
        im.save(p)


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def shade(c, k):
    return tuple(max(0, min(255, round(v * k))) for v in c[:3]) + (255,)


DARK, MID, LIGHT, SEAM = (58, 32, 16), (122, 72, 34), (160, 100, 52), (212, 176, 112)
FEATHERS = [(200, 52, 44), (232, 228, 214), (96, 120, 150)]

# ------------------------------------------------------------------ the picture in the inventory


def icon():
    im = Image.new('RGBA', (32, 32))
    inside = {}
    # Along the quiver, t from its foot to its mouth, and s across it.
    for y in range(32):
        for x in range(32):
            dx, dy = x - 9.5, 25.5 - y
            t, s = (dx + dy * 1.25) / 1.6, (dx * 1.25 - dy) / 1.6
            if -2 <= t <= 17 and abs(s) <= (4.4 if t > -1 else 3.2):
                inside[x, y] = (t, s)
    # Arrows first, behind the mouth.
    for n, (s0, top) in enumerate(((-2.8, 25), (0, 27.5), (2.8, 24.5))):
        for i in range(140, int(top * 10)):
            t = i / 10
            x, y = 9.5 + (t + s0 * 1.25) / 1.6, 25.5 - (t * 1.25 - s0) / 1.6
            feather = t > top - 6
            for w in ((-1.1, 0, 1.1) if feather else (0,)):
                px, py = round(x + w * 1.25 / 1.6), round(y + w / 1.6)
                if 0 <= px < 32 and 0 <= py < 32:
                    im.putpixel((px, py), shade(FEATHERS[n], 1.08 if w < 0 else 0.72 if w > 0 else 0.95) if feather else (134, 100, 58, 255))
    for (x, y), (t, s) in inside.items():
        edge = any(q not in inside for q in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)))
        c = shade(MID, 1.28 - (s + 4.4) * 0.085)
        if t > 13.5:
            c = shade(LIGHT, 1.2 - (s + 4.4) * 0.06)
        if 12.4 < t <= 13.5 or 1.2 < t < 2.3:
            c = shade(DARK, 1.1)
        if abs(s) < 0.7 and 3 < t < 12 and int(t) % 2:
            c = SEAM + (255,)
        im.putpixel((x, y), shade(DARK, 0.75) if edge else c)
    # What is around it, so that it stands out on any ground.
    for x in range(32):
        for y in range(32):
            if im.getpixel((x, y))[3] == 0 and any(0 <= a < 32 and 0 <= b < 32 and im.getpixel((a, b))[3] == 255 and im.getpixel((a, b))[:3] in [shade(f, k)[:3] for f in FEATHERS for k in (1.08, 0.72, 0.95)] for a, b in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1))):
                im.putpixel((x, y), (40, 28, 22, 254))
    return im


def slot():
    im, c = Image.new('RGBA', (16, 16)), (85, 85, 85, 255)
    for x, y in [(x, 5) for x in range(5, 11)] + [(x, 14) for x in range(6, 10)] + [(5, y) for y in range(5, 14)] + [(10, y) for y in range(5, 14)] + [(x, 7) for x in range(5, 11)]:
        im.putpixel((x, y), c)
    for x, top in ((6, 2), (8, 1), (9, 3)):
        for y in range(top, 5):
            im.putpixel((x, y), c)
    return im


# ------------------------------------------------------------------ what is seen on somebody

W, H = 128, 64
#: name: [(offset in the texture, size, place of its corner)]. y goes down, and the place is from where it hangs.
SHAPES = {
    'quiver': [((0, 0), (4, 10, 4), (-2, 0, -2)), ((0, 14), (5, 2, 5), (-2.5, -0.5, -2.5))],
    'arrows': [((20, 0), (1, 5, 1), (-1.4, -4.5, -0.6)), ((24, 0), (1, 5, 1), (0.4, -5, -1.2)), ((28, 0), (1, 5, 1), (-0.3, -4, 0.5))],
    'strap': [((32, 0), (1, 14, 1), (-0.5, -7, -0.5))],
    'box': [((36, 0), (7, 4, 4), (-3.5, 0, -2))],
    'bag1': [((0, 24), (7, 8, 3), (-3.5, 0, -1.5)), ((0, 36), (5, 4, 1), (-2.5, 3.5, 1.5))],
    'bag2': [((20, 24), (7, 8, 3), (-3.5, 0, -1.5)), ((12, 36), (5, 4, 1), (-2.5, 3.5, 1.5))],
    'bag3': [((40, 24), (7, 8, 3), (-3.5, 0, -1.5)), ((24, 36), (5, 4, 1), (-2.5, 3.5, 1.5))],
    'bag4': [((60, 24), (7, 8, 3), (-3.5, 0, -1.5)), ((36, 36), (5, 4, 1), (-2.5, 3.5, 1.5))],
}


def faces(uv, size):
    (u, v), (w, h, d) = uv, size
    return {'up': (u + d, v, w, d), 'down': (u + d + w, v, w, d), 'a': (u, v + d, d, h), 'front': (u + d, v + d, w, h), 'b': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}


def skin():
    im = Image.new('RGBA', (W, H))

    def paint(uv, size, c, grain=0.07, edge=0.72):
        for name, (x0, y0, w, h) in faces(uv, size).items():
            k = {'up': 1.15, 'down': 0.7, 'a': 0.88, 'b': 0.88}.get(name, 1)
            for x in range(w):
                for y in range(h):
                    rim = w > 3 and h > 3 and (x in (0, w - 1) or y in (0, h - 1))
                    im.putpixel((x0 + x, y0 + y), shade(c, k * (edge if rim else 1) * random.uniform(1 - grain, 1 + grain)))
    q, rim = SHAPES['quiver']
    paint(q[0], q[1], MID, edge=0.95)
    for name, (x0, y0, w, h) in faces(q[0], q[1]).items():
        if h == 10:
            for x in range(w):
                im.putpixel((x0 + x, y0 + 8), shade(DARK, 1))
            if name in ('back', 'front'):
                for y in (3, 5, 7):
                    im.putpixel((x0 + 1, y0 + y), SEAM + (255,))
    paint(rim[0], rim[1], LIGHT, edge=0.9)
    x0, y0, w, h = faces(rim[0], rim[1])['up']
    for x in range(1, w - 1):
        for y in range(1, h - 1):
            im.putpixel((x0 + x, y0 + y), (30, 18, 10, 255))
    for (uv, size, _), c in zip(SHAPES['arrows'], FEATHERS):
        paint(uv, size, c)
        for name, (x0, y0, w, h) in faces(uv, size).items():
            if h == 5:
                for y in (3, 4):
                    im.putpixel((x0, y0 + y), (134, 100, 58, 255))
    paint(*SHAPES['strap'][0][:2], shade(DARK, 1.35))
    uv, size, _ = SHAPES['box'][0]
    paint(uv, size, (86, 104, 52))
    for name, (x0, y0, w, h) in faces(uv, size).items():
        if h == 4 and w > 4:
            for x in range(w):
                im.putpixel((x0 + x, y0 + 1), (44, 56, 28, 255))
            im.putpixel((x0 + w // 2, y0 + 1), (170, 176, 186, 255))
            for x in (1, 5):
                im.putpixel((x0 + x, y0 + 2), (236, 196, 60, 255))
    for n, c in enumerate(((112, 66, 34), (70, 84, 126), (186, 92, 40), (88, 98, 58)), 1):
        body, pocket = SHAPES[f'bag{n}']
        paint(body[0], body[1], c)
        paint(pocket[0], pocket[1], shade(c, 1.15))
        x0, y0, w, h = faces(pocket[0], pocket[1])['back']
        im.putpixel((x0 + 2, y0 + 1), SEAM + (255,))
        x0, y0, w, h = faces(body[0], body[1])['back']
        for x in range(1, w - 1):
            im.putpixel((x0 + x, y0 + 2), shade(c, 0.55))
    return im


#: The code of a thing is its place here, from 1. 7 is a quiver with arrows in it. The same as in WornLayer and worn.js.
KINDS = ['quiver', 'box', 'bag1', 'bag2', 'bag3', 'bag4']
SIDE, WIDER = 3, 3.5


def bedrock_shapes():
    """One bone for each thing in each place. Only those that are worn are drawn."""
    bones, shown = [{'name': 'pack', 'pivot': [0, 0, 0]}], [{'*': True}]

    def bone(name, parent, shape, at, turn=0):
        x, y, z = at[0] - 6.4, -at[1], at[2] - 1.6
        cubes = []
        for uv, (w, h, d), (a, b, c) in SHAPES[shape]:
            cubes.append({'origin': [round(x + a, 2), round(y - b - h, 2), round(z + c, 2)], 'size': [w, h, d], 'uv': list(uv)})
        bones.append({'name': name, 'parent': parent, 'pivot': [round(x, 2), round(y, 2), round(z, 2)], 'rotation': [0, 0, turn], 'cubes': cubes})

    for where, s in (('right', -1), ('left', 1), ('behind', 0)):
        p = f"q.property('ls:{where}')"
        bones.append({'name': where, 'parent': 'pack', 'pivot': [0, 0, 0]})
        for n, kind in enumerate(KINDS, 1):
            if kind == 'quiver':
                at, turn = ((s * SIDE, -1, 4.7), s * 8) if s else ((0, 0, 4.7), 0)
                bone(f'{where}_quiver', where, 'quiver', at, turn)
                bone(f'{where}_arrows', where, 'arrows', at, turn)
                shown += [{f'{where}_quiver': f'{p} == 1 || {p} == 7'}, {f'{where}_arrows': f'{p} == 7'}]
            else:
                bone(f'{where}_{kind}', where, kind, (s * SIDE, 5, 3.4) if s else (0, 1.5, 4.2 if kind == 'box' else 3.7))
                shown.append({f'{where}_{kind}': f'{p} == {n}'})
        if s:
            bone(f'{where}_strap', 'pack', 'strap', (0, 6, -2.3), s * 32)
            shown.append({f'{where}_strap': f'{p} > 0'})
    write(BR + 'models/entity/ls_worn.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.worn', 'texture_width': W, 'texture_height': H, 'visible_bounds_width': 4, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 0, 0]}, 'bones': bones}]})
    write(BR + 'render_controllers/ls_worn.render_controllers.json', {'format_version': '1.8.0', 'render_controllers': {'controller.render.ls.worn': {'geometry': 'Geometry.worn', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.worn'], 'part_visibility': shown}}})
    full = "(q.property('ls:pack') || q.property('ls:behind') > 0)"
    small = {f'{w}_{k}': {'scale': 0.6} for w in ('right', 'left') for k in KINDS[1:]}
    write(BR + 'animations/ls_worn.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.worn.beside': {'loop': True, 'bones': {
        'right': {'position': [f'{full} ? -{WIDER} : 0', 0, 0]}, 'left': {'position': [f'{full} ? {WIDER} : 0', 0, 0]}, **small}}}})


def bedrock_things():
    write(BB + 'items/arms/quiver.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': 'ls:quiver', 'menu_category': {'category': 'equipment'}}, 'components': {'minecraft:icon': 'ls_quiver', 'minecraft:display_name': {'value': 'item.ls:quiver'}, 'minecraft:max_stack_size': 1}}})
    for n, (f, h) in enumerate((('ls:plant_fiber', 'ls:hide'), ('minecraft:string', 'ls:hide'), ('ls:plant_fiber', 'minecraft:leather'), ('minecraft:string', 'minecraft:leather')), 1):
        name = 'quiver' if n == 1 else f'quiver_{n}'
        write(BB + f'recipes/arms/{name}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{name}'}, 'tags': ['crafting_table'], 'unlock': [{'item': h}], 'pattern': PATTERN, 'key': {'F': {'item': f}, 'H': {'item': h}}, 'result': {'item': 'ls:quiver', 'count': 1}}})


def rides_along():
    """What is worn is drawn on the same unseen rider as the backpack. gen_beasts.py and gen_parachute.py make that one, so run this after them."""
    def change(path, fn):
        with open(path, encoding='utf-8') as f:
            d = json.load(f)
        fn(d)
        write(path, d)

    def behavior(d):
        p = d['minecraft:entity']['description']['properties']
        p['ls:pack'] = {'type': 'bool', 'default': True, 'client_sync': True}
        for w in ('right', 'left', 'behind'):
            p[f'ls:{w}'] = {'type': 'int', 'range': [0, 7], 'default': 0, 'client_sync': True}

    def resource(d):
        c = d['minecraft:client_entity']['description']
        c['textures']['worn'], c['geometry']['worn'], c['animations']['beside'] = 'textures/entity/ls_worn', 'geometry.ls.worn', 'animation.ls.worn.beside'
        if 'beside' not in c['scripts']['animate']:
            c['scripts']['animate'].append('beside')
        mine = ('controller.render.ls.backpack', 'controller.render.ls.worn')
        others = [r for r in c['render_controllers'] if not any(m in r for m in mine)]
        c['render_controllers'] = [{mine[0]: "q.property('ls:pack')"}, *others, {mine[1]: "q.property('ls:right') + q.property('ls:left') + q.property('ls:behind') > 0"}]
    change(BB + 'entities/wild/backpack_worn.json', behavior)
    change(BR + 'entity/wild/backpack_worn.entity.json', resource)


PATTERN = ['FH', 'HH', 'HH']


def java_things():
    write(JA + 'assets/living_seasons/items/quiver.json', {'model': {'type': 'minecraft:model', 'model': 'living_seasons:item/quiver'}})
    write(JA + 'assets/living_seasons/models/item/quiver.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'living_seasons:item/quiver'}})
    hides = ['living_seasons:hide', 'minecraft:leather']
    write(JA + 'data/living_seasons/recipe/quiver.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'key': {'F': ['living_seasons:plant_fiber', 'minecraft:string'], 'H': hides}, 'pattern': PATTERN, 'result': {'count': 1, 'id': 'living_seasons:quiver'}})
    write(JA + 'data/living_seasons/advancement/recipes/quiver.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': hides}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': 'living_seasons:quiver'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': ['living_seasons:quiver']}})


if __name__ == '__main__':
    save(icon(), JT + 'item/quiver.png', BR + 'textures/items/arms/quiver.png')
    save(slot(), JT + 'gui/sprites/container/slot/shoulder.png')
    save(skin(), JT + 'entity/worn.png', BR + 'textures/entity/ls_worn.png')
    java_things()
    bedrock_things()
    bedrock_shapes()
    rides_along()
