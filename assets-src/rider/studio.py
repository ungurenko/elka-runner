"""Render both sides of the editable rider with the in-game board profile.
blender -b assets-src/rider/Rider.blend -P assets-src/rider/studio.py
"""
import bpy
from math import radians
from mathutils import Vector, Matrix
from pathlib import Path

scene = bpy.context.scene
scene.render.engine = 'CYCLES'
scene.cycles.samples = 12
scene.cycles.use_denoising = True
scene.render.resolution_x = 1600
scene.render.resolution_y = 900
scene.render.resolution_percentage = 100
scene.world = bpy.data.worlds.new('Alpine sky')
scene.world.color = (.34,.43,.65)
scene.view_settings.view_transform = 'AgX'
scene.view_settings.look = 'AgX - Medium High Contrast'

def board():
    # Match the game's waist, sidecut, and curved tips.
    lengths = [0,.53,.60,.68,.78,.92,1.08,1.20,1.30,1.35]
    widths = [.25,.264,.27,.275,.28,.284,.28,.255,.185,.085]
    heights = [0,0,0,0,0,.015,.055,.113,.18,.23]
    v,f,m = [],[],[]
    for i in range(-9,10):
        k = abs(i)
        for h,x in [(0,-1),(0,1),(.1,1),(.1,-1)]:
            v.append((x*widths[k],lengths[k]*(1 if i>=0 else -1),heights[k]+h+.015))
        if i==-9:
            continue
        base = len(v)-8
        for a in range(4):
            b = (a+1)%4
            f.append((base+a,base+a+4,base+b+4,base+b))
            section = max(abs(i-1),k)
            m.append(0 if a%2 else 1 if section==2 or section>=7 else 0 if section==3 else 2)
    f.extend([(0,1,2,3),(75,74,73,72)])
    m.extend([0,0])
    data = bpy.data.meshes.new('Twin tips')
    data.from_pydata(v,[],f)
    for name in ['Ink','Yoke','Aqua']:
        data.materials.append(bpy.data.materials[name])
    for face,idx in zip(data.polygons,m):
        face.material_index = idx
    scene.collection.objects.link(bpy.data.objects.new('Board',data))

board()
for ob in list(scene.objects):
    rear = ob.copy()
    scene.collection.objects.link(rear)
    rest = ob.matrix_world.copy()
    for obj,offset,yaw in [(ob,-1.47,-73),(rear,1.47,148)]:
        obj.matrix_world = Matrix.Translation((offset,0,0)) @ Matrix.Rotation(radians(yaw),4,'Z') @ rest
bpy.ops.mesh.primitive_plane_add(size=200, location=(0,0,.014))
ground = bpy.data.materials.new('Ice')
ground.diffuse_color = (.37,.49,.69,1)
ground.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value = ground.diffuse_color
bpy.context.object.data.materials.append(ground)

def point(ob):
    ob.rotation_euler = (Vector((0,0,1.25))-ob.location).to_track_quat('-Z','Y').to_euler()

for pos,color,power,size in [((-4,-4,6),(1,.82,.62),680,4),((3,-2,4),(.48,.72,1),390,3),
                              ((2,4,5),(1,.61,.38),950,3)]:
    bpy.ops.object.light_add(type='AREA',location=pos)
    lamp = bpy.context.object
    lamp.data.energy, lamp.data.color, lamp.data.size = power,color,size
    point(lamp)
bpy.ops.object.camera_add(location=(0,-12,4.2))
scene.camera = bpy.context.object
point(scene.camera)
scene.camera.data.type='ORTHO'
scene.camera.data.ortho_scale=5.94
scene.render.filepath=str(Path(__file__).resolve().parent/'studio.png')
bpy.ops.render.render(write_still=True)
