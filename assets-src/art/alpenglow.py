"""Rebuild the three cylindrical elevation strips with Blender -b -P assets-src/art/alpenglow.py."""
from pathlib import Path
from math import sin, cos, pi
from random import Random
import bpy
from mathutils import Vector, noise

out = Path(__file__).resolve().parents[2] / 'app/src/main/assets/textures'
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = 'CYCLES'
scene.cycles.samples = 4
scene.cycles.use_denoising = False
scene.render.film_transparent = True
scene.render.resolution_x, scene.render.resolution_y = 2048, 512
scene.render.resolution_percentage = 100
scene.view_settings.view_transform = 'Standard'
bpy.ops.object.camera_add(location=(0,-80,1.5), rotation=(pi/2,0,0))
scene.camera = bpy.context.object
scene.camera.data.type = 'ORTHO'
scene.camera.data.ortho_scale = 140
scene.camera.data.clip_end = 200
mat = bpy.data.materials.new('Alpenglow')
mat.use_nodes = True
nodes = mat.node_tree.nodes
attr = nodes.new('ShaderNodeVertexColor')
attr.layer_name = 'Light'
emit = nodes.new('ShaderNodeEmission')
mat.node_tree.links.new(attr.outputs[0],emit.inputs[0])
mat.node_tree.links.new(emit.outputs[0],nodes.get('Material Output').inputs[0])

# Summit positions in degrees, leaving a saddle for the sun at -22 degrees.
profiles = [
    [(-65,13),(-50,8),(-40,14),(-33,10),(-27,6),(-19,4),(-11,9),(-5,6),
     (2,4),(9,8),(15,12),(19,15),(26,10),(33,8),(40,13),(54,9),(64,14)],
    [(-65,6),(-49,7),(-34,3),(-29,4),(-16,0),(-8,1),(3,-2),(14,2),(22,1),(32,6),(49,5),(65,8)],
    [(-61,2),(-45,0),(-34,-2),(-20,-3),(-3,-8),(12,-4),(22,-3),(42,1),(60,0)]
]
def mix(a,b,t):
    return a.lerp(b,max(0,min(1,t)))

for layer,peaks in enumerate(profiles):
    rng = Random(501+layer)
    verts,faces,colors = [],[],[]
    def face(i,j,k,col):
        faces.append((i,j,k))
        colors.extend([(*[(c/255)**2.2 for c in col],1)]*3)
    def height(x,y):
        h = max(z - ((x-u+.31*y)**2 + (y-2*sin(u))**2)**.5 * (1.14,.58,.34)[layer] for u,z in peaks)
        for size in (6,3,1.5,.75):
            h += size*(.43,.21,.10)[layer]*noise.noise(Vector((x/size,y/size*.63,layer+.27)))
        return h
    shadow,light,foot = [(Vector(a),Vector(b),Vector(c)) for a,b,c in [
        ((102,105,168),(255,179,128),(183,157,197)),
        ((69,84,144),(238,143,131),(146,148,192)),
        ((50,71,122),(156,146,181),(113,132,180))]][layer]
    for row in range(65):
        for col in range(289):
            x = col*.5-72+rng.uniform(-.2,.2)
            y = row*.5-25+rng.uniform(-.2,.2)
            z = height(x,y)
            i = len(verts)
            verts.append(Vector((x,y,z)))
            if not row or not col: continue
            for j,k in ((i-1,i-290),(i-290,i-289)):
                n = (verts[j]-verts[i]).cross(verts[k]-verts[i]).normalized()
                sun = -n.x*.86+n.y*.38+n.z*.33
                tint = shadow*(.75+.48*n.z) if n.z < .56 else shadow*(.96+.31*n.z)
                tint = mix(tint,light,(sun-.06)*1.8)
                face(i,j,k,mix(tint,foot,(9-6*layer-z)*.08))
    # Overlapping stands of conifers on the two closer ridges.
    for _ in range((0,8500,11500)[layer]):
        x,y = rng.uniform(-71,71),rng.uniform(-24,1)
        z = height(x,y)-.12
        h = rng.uniform(.26,.87)*(1 if layer==1 else 1.65)
        tint = mix(shadow*.65,foot,.12-y*.026)*rng.uniform(.88,1.1)
        for level in range(2):
            i = len(verts)
            r = (.21-.07*level)*h
            base = z+h*level*.36
            verts.extend([(x-r,y,base),(x+r,y,base),(x,y,base+.66*h)])
            face(i,i+1,i+2,tint)
    mesh = bpy.data.meshes.new('Ridge')
    mesh.from_pydata(verts,[],faces)
    mesh.materials.append(mat)
    mesh.color_attributes.new(name='Light',type='FLOAT_COLOR',domain='CORNER').data.foreach_set('color',[v for c in colors for v in c])
    obj = bpy.data.objects.new('Alps',mesh)
    scene.collection.objects.link(obj)
    scene.render.filepath = str(out/f'alps_{layer}.png')
    bpy.ops.render.render(write_still=True)
    bpy.data.objects.remove(obj,do_unlink=True)
