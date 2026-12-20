"""Rebuild with blender -b --factory-startup --python-exit-code 1 -P assets-src/rider/build.py
To export manual edits: blender -b assets-src/rider/Rider.blend -P assets-src/rider/build.py -- export
Coordinates in this script are game space: X chest, Y up, Z nose of the board.
"""
import bpy
import sys
import struct
from math import cos, sin, tau, pi, radians
from mathutils import Vector, Matrix
from pathlib import Path

HERE = Path(__file__).resolve().parent
PARTS = ('Boots', 'Parka', 'Leading sleeve', 'Trailing sleeve', 'Helmet', 'Scarf', 'Shins', 'Thighs')
# Rest pivots are stored alongside geometry, in game space.
PIVOTS = [(0,0,0), (-.10,1.02,0), (-.095,1.66,.35), (.205,1.66,-.32),
          (.085,1.865,.085), (-.14,1.88,-.13), (.02,.39,0), (.18,.72,0)]
COLORS = {
    'Ink': ('202b45', .15), 'Polar': ('f6fafc', .19), 'Shell': ('ff7218', .15),
    'Yoke': ('ffb322', .16), 'Seam': ('a73616', .14), 'Midnight': ('304574', .18),
    'Slate': ('405585', .16), 'Ocean': ('008c9b', .20), 'Aqua': ('18e1de', .26),
    'Rubber': ('101626', .09), 'Signal': ('ff1836', .13), 'Cherry': ('aa0920', .12),
    'Visor': ('ff9615', .81), 'Buckle': ('97b6cc', .48), 'Gloss': ('28467d', .56)
}

def xyz(p):
    return Vector((p[0], -p[2], p[1]))

def finish(obj, label, mat):
    obj.name = label
    obj['part'] = PARTS[part]
    obj.data.materials.append(bpy.data.materials[mat])
    for face in obj.data.polygons:
        face.use_smooth = True
    return obj

def mesh(label, mat, verts, faces):
    m = bpy.data.meshes.new(label)
    m.from_pydata([xyz(v) for v in verts], [], faces)
    m.update()
    obj = bpy.data.objects.new(label,m)
    bpy.context.collection.objects.link(obj)
    return finish(obj,label,mat)

def rounded(label, mat, center, size, bevel, angle=0):
    bpy.ops.mesh.primitive_cube_add(size=1, location=xyz(center))
    ob = finish(bpy.context.object,label,mat)
    ob.data.transform(Matrix.Diagonal(Vector((size[0],size[2],size[1],1))))
    ob.rotation_euler.z = radians(-angle)
    mod = ob.modifiers.new('Padded edges','BEVEL')
    mod.width = bevel
    mod.segments = 3
    ob.modifiers.new('Panel normals','WEIGHTED_NORMAL')
    return ob

def oval(label, mat, center, size, angle=0, seg=16):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=seg, ring_count=10, location=xyz(center))
    ob = finish(bpy.context.object,label,mat)
    ob.scale = (size[0],size[2],size[1])
    ob.rotation_euler.z = radians(-angle)
    return ob

def tube(label, mat, points, radii, n=14, twist=0, power=1):
    """Tailored cross sections swept along a centreline. Use a stable reference along X."""
    verts, faces = [], []
    path = list(map(Vector, points))
    ref = Vector((cos(radians(twist)),0,sin(radians(twist))))
    for j, (center, rad) in enumerate(zip(path, radii, strict=True)):
        tangent = (path[min(j+1,len(path)-1)] - path[max(j-1,0)]).normalized()
        v = tangent.cross(ref).normalized()
        u = v.cross(tangent)
        rx, rz = rad if isinstance(rad, tuple) else (rad,rad)
        for i in range(n):
            angle = tau*i/n
            a, b = cos(angle), sin(angle)
            verts.append(center + u*(rx*a*abs(a)**(power-1) if a else 0)
                         + v*(rz*b*abs(b)**(power-1) if b else 0))
            if j:
                k, l = (j-1)*n+i, (j-1)*n+(i+1)%n
                faces.append((k,l,l+n,k+n))
    faces.extend([tuple(reversed(range(n))),tuple(range(len(verts)-n,len(verts)))])
    return mesh(label,mat,verts,faces)

def line(label, mat, points, r):
    tube(label, mat, points, [r]*len(points), 8)

def build():
    global part
    bpy.ops.wm.read_factory_settings(use_empty=True)
    for name,(color,gloss) in COLORS.items():
        m = bpy.data.materials.new(name)
        m.diffuse_color = [pow(c/255,2.2) for c in bytes.fromhex(color)] + [1]
        m.roughness = 1-gloss
        shader = m.node_tree.nodes.get('Principled BSDF')
        shader.inputs['Base Color'].default_value = m.diffuse_color
        shader.inputs['Roughness'].default_value = m.roughness
        if name == 'Visor':
            shader.inputs['Metallic'].default_value = .54
    part = 0
    for side in (-1,1):
        part = 0
        z = side*.475
        rounded('Binding sole','Rubber',(.015,.154,z),(.47,.083,.32),.036)
        rounded('Toe cap','Ink',(.047,.256,z),(.436,.206,.295),.081)
        rounded('Heel cup','Ocean',(-.152,.328,z),(.114,.334,.322),.052)
        rounded('High back','Aqua',(-.20,.402,z),(.042,.072,.296),.019)
        rounded('Toe strap','Aqua',(.135,.28,z),(.073,.168,.303),.033)
        rounded('Ratchet','Buckle',(.13,.29,z+side*.151),(.082,.068,.025),.01)
        tube('Boot gaiter','Rubber',[(0,.255,z),(0,.39,z),(.04,.51,z)],[.145,.162,.13])
        part = 6
        tube('Gaiter shell','Midnight',[(.02,.37,z),(.032,.42,z),(.10,.53,z),(.11,.56,z),
             (.175,.68,z),(.186,.738,z)],[.156,.178,.155,.17,.178,.175],16,0,.82)
        tube('Reflective cuff','Slate',[(.04,.423,z),(.057,.469,z)],[.181,.175])
        oval('Knee panel','Ink',(.259,.707,z),(.124,.15,.169))
        part = 7
        tube('Shell trousers','Midnight',[(.186,.719,z),(.12,.79,z*.94),(-.035,.905,z*.72),
             (-.15,1.015,z*.49)],[.173,.17,.196,.218],16,0,.82)
        oval('Articulated knee','Midnight',(.179,.72,z),(.171,.171,.171))
        rounded('Cargo pocket','Slate',(.005,.88,z*.77+side*.16),(.222,.167,.063),.028)
        rounded('Pocket zip','Ink',(.01,.915,z*.77+side*.192),(.186,.023,.013),.006)
    oval('Seat','Midnight',(-.117,1.025,0),(.28,.23,.391))
    part = 1
    def shell(label,mat,rows):
        tube(label,mat,[(x,y,z) for y,x,z,_,_ in rows],[(a,b) for _,_,_,a,b in rows],24,24,.79)
    shell('Snow skirt','Ink',[(.963,-.113,0,.255,.357),(1.04,-.093,.01,.306,.417),(1.12,-.07,.02,.28,.39)])
    shell('Insulated anorak','Shell',[(1.018,-.102,0,.284,.385),(1.075,-.095,0,.332,.43),
          (1.14,-.07,.01,.335,.425),(1.2,-.05,.02,.314,.402),(1.255,-.041,.03,.32,.414),
          (1.42,.005,.046,.30,.39),(1.585,.04,.055,.318,.43),(1.72,.068,.07,.29,.404),
          (1.80,.08,.08,.216,.32)])
    shell('Shoulder panel','Yoke',[(1.604,.044,.059,.322,.431),(1.705,.059,.066,.328,.444),
          (1.79,.075,.075,.298,.387),(1.83,.08,.08,.205,.28)])
    line('Front placket','Ink',[(.213,1.08,.15),(.243,1.21,.15),(.285,1.42,.171),
         (.349,1.603,.196),(.373,1.703,.205),(.31,1.815,.177)],.025)
    rounded('Zip tab','Polar',(.38,1.655,.22),(.041,.079,.04),.013,24)
    for side in (-1,1):
        line('Hand pocket','Seam',[(.21-.083*side,1.14,.135+.18*side),
             (.226-.12*side,1.305,.164+.237*side)],.016)
    oval('Folded hood','Seam',(-.133,1.734,-.035),(.253,.184,.386),24)
    oval('Collar','Signal',(.079,1.864,.068),(.321,.13,.342),24)
    # Pack faces the chase camera. Local X runs through its depth, Z across its width.
    def back(x,y,z):
        return (-.33+.91*x-.414*z,y,-.13+.414*x+.91*z)
    for side in (-1,1):
        def chest(x,y,z):
            return (x-.414*side*z,y,.08+.45*(x-.08)+.91*side*z)
        line('Harness','Ink',[back(.157,1.20,side*.22),back(.114,1.56,side*.248),
                back(.33,1.82,side*.23),chest(.15,1.839,.224),chest(.257,1.81,.218),
                chest(.338,1.747,.214),chest(.35,1.67,.208),chest(.318,1.585,.203),
                chest(.277,1.45,.221),chest(.219,1.335,.28),chest(.09,1.302,.377),
                chest(-.12,1.30,.337),back(.149,1.312,side*.206)],.035)
        rounded('Harness adjuster','Slate',chest(.328,1.544,.21),(.059,.072,.097),.018,24)
    rounded('Daypack','Ink',back(0,1.443,0),(.286,.59,.489),.119,24)
    rounded('Teal lid','Ocean',back(-.058,1.48,0),(.24,.486,.453),.09,24)
    rounded('Lower pocket','Midnight',back(-.118,1.29,0),(.155,.185,.429),.064,24)
    rounded('Zip welt','Aqua',back(-.199,1.327,0),(.016,.022,.344),.007,24)
    for side in (-1,1):
        line('Mountain patch','Polar',[back(-.185,1.479,side*.119),back(-.185,1.606,0)],.021)
        rounded('Zip pull','Yoke',back(-.208,1.284,side*.125),(.022,.067,.028),.009,24)
    for side in (1,-1):
        part = 2 if side == 1 else 3
        start = Vector(PIVOTS[part])
        elbow = Vector((-.115,1.46,.714) if side==1 else (.30,1.426,-.675))
        wrist = Vector((-.125,1.485,1.082) if side==1 else (.50,1.298,-.985))
        axis = (wrist-elbow).normalized()
        oval('Shoulder','Yoke',start,(.178,.175,.18))
        tube('Raglan sleeve','Shell',[start,start.lerp(elbow,.24),start.lerp(elbow,.74),elbow,
              elbow.lerp(wrist,.2),elbow.lerp(wrist,.62),wrist],[.158,.183,.16,.17,.151,.142,.118],16)
        for name,mat,a,b,r in [('Stripe','Polar',.34,.49,.156),('Storm cuff','Ink',.81,1.02,.133)]:
            tube(name,mat,[elbow.lerp(wrist,a),elbow.lerp(wrist,b)],[r,r-.009])
        tube('Mittens','Ink',[wrist,wrist+axis*.08,wrist+axis*.20,wrist+axis*.245],
             [(.102,.097),(.127,.111),(.105,.094),(.054,.044)])
        oval('Thumb','Rubber',wrist+axis*.075+Vector((.098,.023,0)),(.069,.069,.081))
    part = 4
    oval('Balaclava','Rubber',(.098,2.036,.11),(.30,.303,.303),seg=24)
    oval('Helmet shell','Gloss',(.084,2.196,.094),(.355,.353,.36),seg=32)
    tube('Helmet rim','Ink',[(.084,2.116,.094),(.084,2.173,.094)],[.36,.367],32)
    tube('Goggle strap','Yoke',[(.084,2.157,.094),(.084,2.235,.094)],[.374,.374],40)
    # Goggles wrap around the face. The rider looks toward the nose.
    def head(depth,h,lateral):
        return (.084+.36*depth-.933*lateral,h,.094+.933*depth+.36*lateral)
    for side in (-1,1):
        oval('Ear pad','Ink',head(-.012,2.055,side*.298),(.137,.157,.068),69)
        oval('Ear inlay','Ocean',head(-.018,2.053,side*.348),(.082,.099,.034),69)
        line('Helmet stripe','Aqua',[head(.354*cos(a*pi/20),2.196+.35*sin(a*pi/20),side*.054)
             for a in range(1,20)],.014)
    rounded('Strap clasp','Ink',head(-.365,2.20,0),(.039,.099,.174),.018,69)
    rounded('Clasp stripe','Polar',head(-.385,2.20,0),(.012,.06,.055),.005,69)
    oval('Goggle gasket','Rubber',head(.256,2.11,0),(.161,.177,.373),69,24)
    oval('Mirror lens','Visor',head(.285,2.113,0),(.153,.151,.353),69,40)
    oval('Reflected sun','Polar',head(.407,2.171,-.105),(.012,.017,.092),69)
    part = 5
    path = [(-.14,1.88,-.13),(-.33,1.925,-.19),(-.55,1.93,-.23),
            (-.76,1.867,-.26),(-1.0,1.916,-.39),(-1.12,1.957,-.46),(-1.32,1.938,-.56)]
    tube('Wind scarf','Signal',path,[(.095,.071),(.051,.092),(.038,.088),(.028,.091),
            (.028,.087),(.028,.082),(.028,.081)],10,90,.48)
    tube('Scarf stripe','Polar',path[-3:-1],[(.031,.091),(.031,.085)],10,90,.48)
    for ob in bpy.context.scene.objects:
        ob.select_set(False)
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(HERE/'Rider.blend'))

def export():
    root = HERE.parents[1]/'app/src/main/assets/models'
    root.mkdir(exist_ok=True,parents=True)
    graph = bpy.context.evaluated_depsgraph_get()
    with (root/'rider.bin').open('wb') as out:
        out.write(b'ELK1')
        for part,pivot in zip(PARTS,PIVOTS):
            vertices, indices = [], []
            for obj in bpy.context.scene.objects:
                if obj.get('part') != part or obj.type != 'MESH':
                    continue
                ev = obj.evaluated_get(graph)
                data = ev.to_mesh()
                mat = data.materials[0]
                rgb = mat.diffuse_color[:3]
                normal = ev.matrix_world.to_3x3().inverted().transposed()
                base = len(vertices)
                for v in data.vertices:
                    x,z,y = ev.matrix_world @ v.co
                    a,c,b = (normal @ v.normal).normalized()
                    vertices.append(struct.pack('>6f4B',x,y,-z,a,b,-c,
                          *(round(255*t**0.69) for t in rgb),round(255*(1-mat.roughness))))
                for tri in data.loop_triangles:
                    indices.extend(base+i for i in tri.vertices)
                ev.to_mesh_clear()
            assert 0 < len(vertices) < 65536 and len(indices)%3 == 0
            print(part,len(vertices),len(indices)//3,'triangles')
            out.write(struct.pack('>3fHI',*pivot,len(vertices),len(indices)))
            out.writelines(vertices)
            out.write(struct.pack('>'+str(len(indices))+'H',*indices))

if 'export' not in sys.argv:
    build()
export()
