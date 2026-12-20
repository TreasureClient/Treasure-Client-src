"""Treasure Client tool: turns Dump.java's JSON into Java data for the client.

  python -I gen.py dump.json models.txt TCViaAnimData.java

models.txt gets the names()/data() cases to paste into TCViaModelData (one model per layer,
in the order given by LAYERS); TCViaAnimData.java is written whole. Numbers are the official
ones from the Minecraft 26.x client, unchanged (animation values are already in the units
the game applies: radians for rotation, y-flipped pixels for position, scale - 1 for scale).
"""
import json, sys

# (constant, model index in TCViaModelData, dump key)
LAYERS = [
    ('BREEZE', 34, 'layer:net.minecraft.client.model.monster.breeze.BreezeModel#createBodyLayer'),
    ('BREEZE_WIND', 35, 'layer:net.minecraft.client.model.monster.breeze.BreezeModel#createWindLayer'),
    ('BREEZE_EYES', 36, 'layer:net.minecraft.client.model.monster.breeze.BreezeModel#createEyesLayer'),
    ('WIND_CHARGE', 37, 'layer:net.minecraft.client.model.object.projectile.WindChargeModel#createBodyLayer'),
]
# (constant, dump key, animation field)
ANIMS = [
    ('BREEZE_IDLE', 'anim:net.minecraft.client.animation.definitions.BreezeAnimation', 'IDLE'),
    ('BREEZE_SHOOT', 'anim:net.minecraft.client.animation.definitions.BreezeAnimation', 'SHOOT'),
    ('BREEZE_JUMP', 'anim:net.minecraft.client.animation.definitions.BreezeAnimation', 'JUMP'),
    ('BREEZE_INHALE', 'anim:net.minecraft.client.animation.definitions.BreezeAnimation', 'INHALE'),
    ('BREEZE_SLIDE', 'anim:net.minecraft.client.animation.definitions.BreezeAnimation', 'SLIDE'),
    ('BREEZE_SLIDE_BACK', 'anim:net.minecraft.client.animation.definitions.BreezeAnimation', 'SLIDE_BACK'),
]

def f(x):
    x = float(x)
    if x == int(x) and abs(x) < 1e7:
        return '%dF' % int(x)
    s = ('%.6f' % x).rstrip('0')
    return s + 'F'

d = json.load(open(sys.argv[1]))
out = []
for const, idx, key in LAYERS:
    layer = d[key]
    names, data = [], []
    for p in layer['parts']:
        pose = p['pose']
        assert pose[6:] == [1.0, 1.0, 1.0], (key, p['name'], 'part scale is not supported')
        names.append(p['name'])
        data += [p['parent']] + pose[:6] + [len(p['cubes'])]
        for c in p['cubes']:
            g = c['g']
            assert g[0] == g[1] == g[2], (key, p['name'], 'uneven inflate')
            assert c['faces'] == 6 and c['ts'] == [1.0, 1.0], (key, p['name'], 'partial cube')
            for v in c['d']:
                assert float(v) == int(v), (key, p['name'], 'fractional size')
            data += c['uv'] + c['o'] + c['d'] + [g[0], 1 if c['m'] else 0]
    out.append('// %s (texture %dx%d)' % (const, layer['tex'][0], layer['tex'][1]))
    out.append('\tstatic final int %s = %d;' % (const, idx))
    out.append('\t\tcase %d: return new String[] { %s };' % (idx, ', '.join('"%s"' % n for n in names)))
    out.append('\t\tcase %d: return new float[] { %s };' % (idx, ', '.join(f(v) for v in data)))
open(sys.argv[2], 'w', newline='\n').write('\n'.join(out) + '\n')

consts, bones, datas = [], [], []
for i, (const, key, field) in enumerate(ANIMS):
    a = d[key][field]
    consts.append('%s = %d' % (const, i))
    bl, fl = [], [a['len'], 1 if a['loop'] else 0]
    chans = [(b, c) for b, cs in a['bones'].items() for c in cs]
    fl.append(len(chans))
    for b, c in chans:
        bl.append(b)
        t = {'pos': 0, 'rot': 1, 'scale': 2}[c['t']]
        fl += [t, len(c['k'])]
        for k in c['k']:
            assert k[1] in (0, 1), (const, b, 'unknown interpolation')
            fl += [k[0], k[1]] + k[2] + k[3]
    bones.append('\t\tcase %d: return new String[] { %s };' % (i, ', '.join('"%s"' % b for b in bl)))
    datas.append('\t\tcase %d: return new float[] { %s };' % (i, ', '.join(f(v) for v in fl)))

java = '''package net.minecraft.client.renderer.entity;

/**
 * Treasure Client: official keyframe animations of modern mobs, read from the Minecraft 26.3
 * client by tools/viamobs (do not edit by hand; run gen.py again). Played by {@link TCViaAnim}.
 *
 * data(): length in seconds, looping (1/0), channel count, then per channel: target
 * (0 position, 1 rotation, 2 scale), key count, then per key: time, interpolation
 * (0 linear, 1 smooth), value before xyz, value after xyz. bones() names each channel's part.
 */
final class TCViaAnimData {

	private TCViaAnimData() {
	}

	static final int %s, COUNT = %d;

	static String[] bones(int a) {
		switch (a) {
%s
		default: return null;
		}
	}

	static float[] data(int a) {
		switch (a) {
%s
		default: return null;
		}
	}
}
''' % (', '.join(consts), len(ANIMS), '\n'.join(bones), '\n'.join(datas))
open(sys.argv[3], 'w', newline='\n').write(java)
print('models', len(LAYERS), 'anims', len(ANIMS))
