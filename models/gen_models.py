"""Showcase Example: original 3D models for the example mod, written in the game's compiled model format.

How custom models work (tutorial notes)
---------------------------------------
* The loader reads every  data/models/<Name>.model  file of a mod (folder listed in mod.json "data.models").
* A .model file is ONE compiled mesh record in the game's own runtime format (see meshlib.py for the byte layout).
* Its part id is "<Name> FBX" ('_' and ' ' become '-'), and its part uid = Java String.hashCode() of that id.
  Descriptors point at a model with  "PartUid": <that uid>  (tools/gen_descriptors.py computes it for you).
* Optional  data/models/<Name>.colliders : one "x y z" point per line. The game puts a collision sphere around
  every point. Without the file the game would put collision on every vertex, which fills doorways and rooms.
* Textures: the models do NOT carry textures. Every face picks a rectangle of the game's own texture atlas
  (UV region, see meshlib.R) plus a shading style (ttid, ctid). Nothing from the game is copied into the mod;
  the atlas is sampled at runtime from the player's own installation.
* Shading style ctid 7 is the game's recolourable "building colour" slot (the ACCENT style below).
* Glass: faces drawn with the GLASS style go into the record's separate glass triangle list. The game draws that
  list in its blended (see-through) pass, exactly like its own glass. See write() below.
* Units: metres, Y up. Piece origin = the point that sits on the ground / build target. Local +Z = the piece's front.

Usage:  python3 models/gen_models.py <output folder>      (needs Python 3 + numpy)
"""
import sys, os, math, struct
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import meshlib
from meshlib import quad, allf, reset, verts, tris, pack_dir, half_bits, R, PANEL, METAL, ACCENT, YELLOW, DARK
import numpy as np

# ------------------------------------------------------------------ styles (ttid, ctid) used in this file
WHITE = (5, 0)      # bright, unlit-looking white: used for "glowing" lamp parts
RED = (5, 1)
GREEN = (5, 3)
AMBER = (5, 10)
GREY = (5, 12)
DGREY = (6, 14)
BLACK = (6, 15)
WOOD = (5, 11)      # tan
GLASS = (5, 8)      # marker style: faces in this style become see-through glass (see write())
GLASS_TILE = GLASS[0] + GLASS[1] * 8

# ------------------------------------------------------------------ geometry helpers
def box(x0, x1, y0, y1, z0, z1, faces):
    """meshlib.box with sorted bounds, so a box given max..min never comes out inside-out (invisible)."""
    meshlib.box(min(x0, x1), max(x0, x1), min(y0, y1), max(y0, y1), min(z0, z1), max(z0, z1), faces)

def tri(p0, p1, p2, region, style):
    """one triangle, counter-clockwise seen from outside"""
    layer, x0, y0, x1, y1 = R[region]; ttid, ctid = style
    p = [np.array(q, float) for q in (p0, p1, p2)]
    n = np.cross(p[1] - p[0], p[2] - p[0]); n /= np.linalg.norm(n)
    t = p[1] - p[0]; t /= np.linalg.norm(t); b = np.cross(n, t)
    base = len(verts)
    for q, (s, tt) in zip(p, [(0, 0), (1, 0), (0.5, 1)]):
        u = (x0 + s * (x1 - x0)) / meshlib.ATLAS; v = 1.0 - (y1 - tt * (y1 - y0)) / meshlib.ATLAS
        verts.append(dict(pos=q, n=n, uv=(u, v), tile=ttid + ctid * 8, layer=layer, t=t, b=b))
    tris.append((base, base + 1, base + 2))

def cyl_y(cx, cz, r0, r1, y0, y1, style, n=16, region='strip', top=True, bottom=False):
    """upright cylinder / cone (radius r0 at y0, r1 at y1), outward faces"""
    for i in range(n):
        a0 = 2 * math.pi * i / n; a1 = 2 * math.pi * (i + 1) / n
        p0 = (cx + r0 * math.cos(a0), y0, cz - r0 * math.sin(a0)); p1 = (cx + r0 * math.cos(a1), y0, cz - r0 * math.sin(a1))
        p2 = (cx + r1 * math.cos(a1), y1, cz - r1 * math.sin(a1)); p3 = (cx + r1 * math.cos(a0), y1, cz - r1 * math.sin(a0))
        quad(p0, p1, p2, p3, region, style)
        if top and r1 > 1e-3: tri(p3, p2, (cx, y1, cz), region, style)
        if bottom and r0 > 1e-3: tri(p1, p0, (cx, y0, cz), region, style)

def cyl_z(cx, cy, r, z0, z1, style, n=16, region='strip', caps=True):
    """cylinder along Z (a disc / drum), outward faces"""
    for i in range(n):
        a0 = 2 * math.pi * i / n; a1 = 2 * math.pi * (i + 1) / n
        quad((cx + r * math.cos(a0), cy + r * math.sin(a0), z0), (cx + r * math.cos(a1), cy + r * math.sin(a1), z0),
             (cx + r * math.cos(a1), cy + r * math.sin(a1), z1), (cx + r * math.cos(a0), cy + r * math.sin(a0), z1), region, style)
        if caps:
            tri((cx, cy, z1), (cx + r * math.cos(a0), cy + r * math.sin(a0), z1), (cx + r * math.cos(a1), cy + r * math.sin(a1), z1), region, style)
            tri((cx, cy, z0), (cx + r * math.cos(a1), cy + r * math.sin(a1), z0), (cx + r * math.cos(a0), cy + r * math.sin(a0), z0), region, style)

# ------------------------------------------------------------------ writer with a glass list
def write(path):
    """Writes the compiled record. Triangles whose three corners use the GLASS style go to the glass (Gl) list,
    re-tagged as the game's own glass material (layer 5, tile 0), so the game renders them see-through."""
    gl = [t for t in tris if all(verts[i]['tile'] == GLASS_TILE for i in t)]
    op = [t for t in tris if not all(verts[i]['tile'] == GLASS_TILE for i in t)]
    for t in gl:
        for i in t: verts[i]['tile'] = 0; verts[i]['layer'] = 5
    if not op: op = [(0, 0, 0)]               # the loader needs at least one opaque triangle (zero-area here)
    pos = np.array([v['pos'] for v in verts]); mn = pos.min(0); mx = pos.max(0)
    out = bytearray()
    out += struct.pack('>b', 2)
    out += struct.pack('>4i', len(verts), len(op), len(gl), 0)       # nbVertex, nbTriangles, nbTrianglesGl, nbTrianglesG
    out += struct.pack('>3f', *mn) + struct.pack('>3f', *mx)
    out += struct.pack('>4i', 0, 0, 0, 0)                            # buffer offsets: filled in by the loader
    out += struct.pack('>16f', *[1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1])
    for v in verts:
        out += struct.pack('>3f', *v['pos'])
        out += struct.pack('>I', pack_dir(v['n']))
        out += struct.pack('>I', half_bits(v['uv'][0]) | half_bits(v['uv'][1]) << 16)
        out += struct.pack('>I', (v['tile'] & 0xFF) | 255 << 8 | (v['layer'] & 0xFF) << 16 | 255 << 24)
        out += struct.pack('>I', pack_dir(v['t']))
        out += struct.pack('>I', pack_dir(v['b']))
    for a, b, c in op: out += struct.pack('>3h', a, b, c)            # opaque list, then G list (none), then glass list
    for a, b, c in gl: out += struct.pack('>3h', a, b, c)
    open(path, 'wb').write(out)
    return mn, mx, len(op), len(gl)

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'out')
os.makedirs(OUT, exist_ok=True)
COLLIDERS = {}
def save(name, colliders=None):
    """write <name>.model (and <name>.colliders when collision points are given), then start a new mesh"""
    mn, mx, nop, ngl = write(os.path.join(OUT, name + '.model'))
    if colliders is not None:
        with open(os.path.join(OUT, name + '.colliders'), 'w') as f:
            f.write('# collision points (model units, x y z); the game puts a sphere around each\n')
            f.writelines(f'{x} {y} {z}\n' for x, y, z in colliders)
    print(f'{name}: {len(verts)} vertices, {nop} opaque + {ngl} glass triangles, bounds {mn.round(2)} .. {mx.round(2)}')
    reset()

reset()
# ================================================================== 1. Showcase Crate (static piece, building colour)
# A 1 m crate: panel faces with a frame in the recolourable building colour (ACCENT, ctid 7).
box(-0.46, 0.46, 0.04, 0.96, -0.46, 0.46, allf('wall5', PANEL))
for sx in (-1, 1):
    for sz in (-1, 1):                                           # vertical frame edges
        box(sx * 0.5, sx * 0.42, 0, 1.0, sz * 0.5, sz * 0.42, allf('strip', ACCENT))
for y0 in (0.0, 0.92):                                           # bottom and top frame rings
    box(-0.5, 0.5, y0, y0 + 0.08, 0.42, 0.5, allf('strip', ACCENT)); box(-0.5, 0.5, y0, y0 + 0.08, -0.5, -0.42, allf('strip', ACCENT))
    box(0.42, 0.5, y0, y0 + 0.08, -0.42, 0.42, allf('strip', ACCENT)); box(-0.5, -0.42, y0, y0 + 0.08, -0.42, 0.42, allf('strip', ACCENT))
box(-0.2, 0.2, 0.42, 0.58, 0.46, 0.475, {'+z': ('caution2', (0, 0))})   # hazard label on the front
save('ShowcaseCrate', colliders=[(0, 0.5, 0)])

# ================================================================== 2. Showcase Glass Panel (glass material)
# 2 m x 2.5 m frame with a see-through glass pane (GLASS style -> glass list).
F = 0.06
box(-1.0, -1.0 + F, 0, 2.5, -0.05, 0.05, allf('strip', DGREY)); box(1.0 - F, 1.0, 0, 2.5, -0.05, 0.05, allf('strip', DGREY))
box(-1.0, 1.0, 0, F, -0.06, 0.06, allf('strip', DGREY)); box(-1.0, 1.0, 2.5 - F, 2.5, -0.05, 0.05, allf('strip', ACCENT))
box(-0.015, 0.015, F, 2.5 - F, -0.035, 0.035, allf('strip', DGREY))            # middle mullion
box(-1.0 + F, 1.0 - F, F, 2.5 - F, -0.008, 0.008, allf('plain1', GLASS, skip=('+y', '-y', '+x', '-x')))   # the pane: both faces
save('ShowcaseGlassPanel', colliders=[(-0.5, 0.9, 0), (0.5, 0.9, 0), (-0.5, 1.9, 0), (0.5, 1.9, 0)])

# ================================================================== 3. Showcase Platform (walkable deck + ramp)
# Deck 2 x 2 m, top at 0.6 m, on four legs, with a 2.4 m ramp on its front (+Z) side.
# The mod's code holds the player on the deck and on the slope (see Floors.java); the surface heights there
# must match this geometry: deck |x|,|z| <= 1 -> 0.6 ; ramp |x| <= 0.6, 1 < z <= 3.4 -> 0.6 .. 0
DECK = 0.6
box(-1.0, 1.0, DECK - 0.08, DECK, -1.0, 1.0, {'+y': ('tread3', METAL), '-y': ('strip', DGREY), '+x': ('strip', ACCENT), '-x': ('strip', ACCENT), '-z': ('strip', ACCENT), '+z': ('strip', ACCENT)})
for sx in (-1, 1):
    for sz in (-1, 1):
        box(sx * 0.92, sx * 0.82, 0, DECK - 0.08, sz * 0.92, sz * 0.82, allf('strip', DGREY, skip=('+y',)))
# ramp: sloped top quad from (z=1, y=0.6) down to (z=3.4, y=0)
quad((-0.6, 0.0, 3.4), (0.6, 0.0, 3.4), (0.6, DECK, 1.0), (-0.6, DECK, 1.0), 'tread3', METAL)
tri((-0.6, 0.0, 1.0), (-0.6, 0.0, 3.4), (-0.6, DECK, 1.0), 'strip', DGREY)    # side skirts (triangles)
tri((0.6, 0.0, 1.0), (0.6, DECK, 1.0), (0.6, 0.0, 3.4), 'strip', DGREY)
for x0, x1 in ((-0.6, -0.55), (0.55, 0.6)):                      # yellow edge strips on the ramp
    quad((x0, 0.003, 3.4), (x1, 0.003, 3.4), (x1, DECK + 0.003, 1.0), (x0, DECK + 0.003, 1.0), 'strip', YELLOW)
# colliders only at the legs (low), so the deck and ramp stay walkable and the piece can still be aimed at
save('ShowcasePlatform', colliders=[(sx * 0.87, 0.2, sz * 0.87) for sx in (-1, 1) for sz in (-1, 1)])

# ================================================================== 4. Showcase Lamp (interactive: on / off)
# Main part: foot + pole. Children (separate models so the code can show / hide them): dark shade, glowing shade.
box(-0.18, 0.18, 0, 0.04, -0.18, 0.18, allf('strip', BLACK, skip=('-y',)))
cyl_y(0, 0, 0.03, 0.03, 0.04, 1.55, DGREY, n=8)
box(-0.06, 0.06, 1.0, 1.08, -0.06, 0.06, allf('strip', ACCENT))
save('ShowcaseLampBase', colliders=[(0, 0.5, 0), (0, 1.2, 0)])
cyl_y(0, 0, 0.30, 0.12, 0, 0.32, DGREY, n=16, top=True, bottom=True)          # shade while OFF (dark)
save('ShowcaseLampShadeOff')
cyl_y(0, 0, 0.30, 0.12, 0, 0.32, WHITE, n=16, region='plain1', top=True, bottom=True)   # shade while ON (bright)
save('ShowcaseLampShadeOn')

# ================================================================== 5. Showcase Fan (animated: spins, eased start / stop)
# Main part: pedestal with a motor housing. Child: the rotor (3 blades in the XY plane, facing +Z, origin = axle).
box(-0.25, 0.25, 0, 0.05, -0.25, 0.25, allf('strip', BLACK, skip=('-y',)))
cyl_y(0, 0, 0.05, 0.04, 0.05, 1.20, DGREY, n=8)
cyl_z(0, 1.30, 0.13, -0.25, 0.02, GREY, n=16)                     # motor housing behind the rotor
save('ShowcaseFanBase', colliders=[(0, 0.6, 0), (0, 1.3, 0)])
cyl_z(0, 0, 0.07, 0.02, 0.10, ACCENT, n=12)                       # hub
for k in range(3):
    a = 2 * math.pi * k / 3
    ca, sa = math.cos(a), math.sin(a)
    def P(r, w, z): return (r * ca - w * sa, r * sa + w * ca, z)
    # blade = thin quad slab from r=0.06 to r=0.55, 0.16 wide, slightly pitched (front + back faces)
    quad(P(0.06, -0.05, 0.07), P(0.55, -0.09, 0.05), P(0.55, 0.09, 0.03), P(0.06, 0.05, 0.05), 'strip', ACCENT)
    quad(P(0.06, 0.05, 0.05), P(0.55, 0.09, 0.03), P(0.55, -0.09, 0.05), P(0.06, -0.05, 0.07), 'strip', ACCENT)
save('ShowcaseFanRotor')

# ================================================================== 6. Showcase Music Box (interactive + custom looping sound)
# Main part: wooden box on a small table. Children: lid (hinged at the back edge, opens while playing),
# drum (spins while playing).
box(-0.30, 0.30, 0, 0.70, -0.25, 0.25, allf('wall5', GREY, skip=('-y',)))          # table body
box(-0.36, 0.36, 0.70, 0.74, -0.30, 0.30, allf('strip', DGREY))
box(-0.24, 0.24, 0.74, 0.94, -0.16, 0.16, allf('strip', WOOD))                       # the box
box(-0.25, 0.25, 0.80, 0.84, -0.165, 0.165, allf('strip', AMBER, skip=('+y', '-y')))  # brass band
box(-0.02, 0.02, 0.82, 0.88, 0.16, 0.175, allf('strip', AMBER))                     # little crank on the front
save('ShowcaseMusicBoxBody', colliders=[(0, 0.5, 0)])
box(-0.245, 0.245, 0.0, 0.03, 0.0, 0.33, allf('strip', WOOD))                       # lid: origin = hinge line
box(-0.10, 0.10, 0.03, 0.035, 0.10, 0.23, {'+y': ('strip', AMBER)})
save('ShowcaseMusicBoxLid')
cyl_z(0, 0, 0.05, -0.12, 0.12, AMBER, n=12)                       # the pinned drum (axis along X after rotation)
for k in range(6):
    a = 2 * math.pi * k / 6
    box(-0.004 + 0.05 * math.cos(a), 0.004 + 0.06 * math.cos(a), -0.004 + 0.05 * math.sin(a), 0.004 + 0.06 * math.sin(a), -0.1 + 0.04 * k, -0.09 + 0.04 * k, allf('strip', WHITE))
save('ShowcaseMusicBoxDrum')
