"""blender -b assets-src/winter/Winter.blend -P assets-src/winter/studio.py"""
import bpy
from math import radians
from pathlib import Path
from mathutils import Vector

scene = bpy.context.scene
scene.render.engine = 'CYCLES'
scene.cycles.samples = 12
scene.cycles.use_denoising = True
scene.render.resolution_x = 1600
scene.render.resolution_y = 900
scene.render.resolution_percentage = 100
scene.world = bpy.data.worlds.new('Alpine dusk')
scene.world.color = (.23,.34,.63)
scene.view_settings.view_transform = 'AgX'
scene.view_settings.look = 'AgX - Medium High Contrast'
bpy.ops.mesh.primitive_plane_add(size=900)
ground = bpy.data.materials.new('Fresh snow')
ground.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value = (.61,.74,.92,1)
bpy.context.object.data.materials.append(ground)
bpy.ops.object.camera_add()
scene.camera = bpy.context.object
scene.camera.data.type = 'ORTHO'

def point(obj,h):
    obj.rotation_euler = (Vector((0,0,h))-obj.location).to_track_quat('-Z','Y').to_euler()

def render(label,layout,span,height,angle):
    for group in scene.collection.children:
        if group.name not in layout:
            group.hide_render = True
            continue
        group.hide_render = False
        x,y,yaw,scale = layout[group.name]
        obj = bpy.data.objects[group.name+' origin']
        obj.location = (x,y,0)
        obj.rotation_euler.z = radians(yaw)
        obj.scale = (scale,)*3
    scene.camera.data.ortho_scale = span
    scene.camera.location=(0,-span*2,height+span*angle)
    point(scene.camera,height)
    lamps=[]
    for pos,color,power,size in [((-.57,-.58,.85),(1,.79,.60),24,.56),
                                   ((.75,-.42,.51),(.46,.69,1),16,.5),
                                   ((.26,.45,.72),(1,.55,.3),35,.34)]:
        bpy.ops.object.light_add(type='AREA',location=Vector(pos)*span)
        lamp=bpy.context.object
        lamps.append(lamp)
        lamp.data.energy,lamp.data.color,lamp.data.size=power*span*span,color,size*span
        point(lamp,height)
    scene.render.filepath=str(Path(__file__).resolve().parent/(label+'.png'))
    bpy.ops.render.render(write_still=True)
    for lamp in lamps:
        bpy.data.objects.remove(lamp,do_unlink=True)

render('friends',{'snowman':(-1.44,.22,14,1),'woolly':(1.47,.15,-13,1),
                  'cranberry':(-.42,-.75,-22,.71),'mint':(.42,-.6,18,.83)},5.94,1.28,.49)
render('village',{'festive':(0,0,-12,1),'chalet':(-10,.2,28,1),'lodge':(10,.2,-27,1),
                  'fir':(-5.92,4,0,1.11),'spruce':(6.23,4,3,1.16),
                  'cranberry':(-2.87,-4,-18,1.56),'mint':(2.42,-4,23,1.29),
                  'snowman':(-5.39,-6,26,1.18),'woolly':(5.32,-5,-19,1.2)},35,6.03,.54)
