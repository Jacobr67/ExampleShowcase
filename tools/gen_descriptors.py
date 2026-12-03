"""Showcase Example: writes data/descriptors/*.json (one file = one buildable piece).

Descriptors use the game's own descriptor format (tools/descriptor-template.json is a complete example).
Only a few fields matter for a build piece; this script fills them in so the JSON files stay consistent.

IMPORTANT for modders
* The FILE NAME is the piece's identity. The loader gives every descriptor file a fixed uid computed from
  "edenmod:<mod id>:<file name>" (see README), and saves store that uid. Never rename a descriptor file or the
  mod id after people have placed the piece, or their placed pieces disappear.
* "Uid" inside the file is ignored (the loader sets it).
* "Cost" inside the file is ignored for build-menu pieces: costs and unlocks are copied from a normal game piece
  named in menu.json ("like"), so mod pieces always cost what comparable game pieces cost.
* Main.PartUid = which model: Java hashCode of "<Model name> FBX" (our data/models/<Name>.model, or a game model).
* Main.CustomBehaviourId = game behaviour. 0 = plain static piece (no code needed). 35 = the game's Elevator
  behaviour, which the loader forwards to code mods (onPieceUse / onPieceUpdate / onPieceMatrix).
* Main.Childrens = extra sub-parts (same fields as Main). The code can move / hide each sub-part every frame.

Usage: python3 tools/gen_descriptors.py <data/descriptors folder>
"""
import json, os, sys, copy
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', 'data', 'descriptors')
os.makedirs(OUT, exist_ok=True)
TPL = json.load(open(os.path.join(HERE, 'descriptor-template.json')))

def jhash(s):
    """Java String.hashCode()"""
    h = 0
    for ch in s: h = (31 * h + ord(ch)) & 0xFFFFFFFF
    return h - (1 << 32) if h >= 1 << 31 else h

def model_uid(name):
    """part uid of our own data/models/<name>.model (same rule as the loader's ModelInjector.partId)"""
    return jhash(name.replace('_', '-').replace(' ', '-') + ' FBX')

BEHAVIOUR_PLAIN = 0       # static piece, no code involved
BEHAVIOUR_HOOKED = 35     # the game's Elevator behaviour: use / update / matrix are forwarded to code mods

def part(uid, behaviour=BEHAVIOUR_HOOKED, colliders=True, ox=0.0, oy=0.0, oz=0.0, ax=0.0, ay=0.0, az=0.0, scale=1.0, params=()):
    return {"PartUid": uid, "CustomBehaviourId": behaviour, "ActivationMode": 0, "AngleX": ax, "AngleY": ay, "AngleZ": az,
            "OffsetX": ox, "OffsetY": oy, "OffsetZ": oz, "Scale": scale, "NoColliders": not colliders, "Parameters": list(params)}

def light(ox, oy, oz, ax=180.0):
    """the game's own light part (part uid 32): a real light source, lit while its parent piece is ON"""
    return part(32, behaviour=0, colliders=False, ox=ox, oy=oy, oz=oz, ax=ax)

def descriptor(fname, name, text, main, children=(), grid=True, size=0.25, extra=None):
    d = copy.deepcopy(TPL)
    d['Name'] = name; d['Description'] = text
    m = dict(main); m['ActivationMode'] = 1
    if children: m['Childrens'] = list(children)
    d['Main'] = m
    d['ElementSize'] = size
    d['PositionOnGrid'] = grid; d['AngleOnGrid'] = grid; d['PlaceOnGround'] = True; d['DefaultAngleAdd'] = 90.0
    if extra: d.update(extra)
    with open(os.path.join(OUT, fname + '.json'), 'w') as f: json.dump(d, f, indent=2)
    print(fname, '->', name)

# 1. plain piece with our own model + colliders; no code at all
descriptor('showcase-crate', 'Showcase Crate', 'A 1 m crate. Its frame follows your building colour.',
           part(model_uid('ShowcaseCrate'), behaviour=BEHAVIOUR_PLAIN))
# 2. glass: the model's glass triangles are see-through
descriptor('showcase-glass-panel', 'Showcase Glass Panel', 'A 2 x 2.5 m framed glass panel.',
           part(model_uid('ShowcaseGlassPanel'), behaviour=BEHAVIOUR_PLAIN))
# 3. a GAME model with a GAME behaviour: the game's editable sign, 1.75x size. Parameters are the sign's own
#    (copied from the game's sign descriptor); the game handles editing the text.
descriptor('showcase-big-sign', 'Showcase Big Sign', 'Editable sign at 1.75x size.',
           part(-1195894624, behaviour=0, ay=-90.0, ox=0.02, scale=1.75,
                params=["", "0.25", "20:20:20", "0.0:0.3:-0.025:0.0:90.0:0.0", "2"]),
           grid=False, size=0.5, extra={"Price": 200})
# 4. walkable platform: hooked behaviour so the code sees placed copies (onPieceUpdate) and can hold the player up
descriptor('showcase-platform', 'Showcase Platform', 'A raised 2 x 2 m deck with a ramp. Walk up the ramp onto it.',
           part(model_uid('ShowcasePlatform')))
# 5. interactive lamp: base + two shades (code shows one of them) + the game's real light
descriptor('showcase-lamp', 'Showcase Lamp', 'Use it to switch it on or off.',
           part(model_uid('ShowcaseLampBase')),
           [part(model_uid('ShowcaseLampShadeOff'), colliders=False, oy=1.45),
            part(model_uid('ShowcaseLampShadeOn'), colliders=False, oy=1.45),
            light(0.0, 1.40, 0.0)])
# 6. animated fan: the rotor child is turned by the code every frame
descriptor('showcase-fan', 'Showcase Fan', 'Use it to switch it on or off. It speeds up and slows down smoothly.',
           part(model_uid('ShowcaseFanBase')),
           [part(model_uid('ShowcaseFanRotor'), colliders=False, oy=1.30, oz=0.02)])
# 7. music box: lid opens, drum turns, and a custom looping sound plays while it is on
descriptor('showcase-musicbox', 'Showcase Music Box', 'Use it to play or stop its little tune.',
           part(model_uid('ShowcaseMusicBoxBody')),
           [part(model_uid('ShowcaseMusicBoxLid'), colliders=False, oy=0.94, oz=-0.165),
            part(model_uid('ShowcaseMusicBoxDrum'), colliders=False, oy=0.86, ay=90.0)])
