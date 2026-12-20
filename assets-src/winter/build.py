"""blender -b --factory-startup --python-exit-code 1 -P assets-src/winter/build.py
Re-export edits: blender -b assets-src/winter/Winter.blend -P assets-src/winter/build.py -- export
Each named collection holds a model, its empty defines the game-space origin.
"""
import bpy
import sys
import struct
from math import sin, cos, pi, tau, radians, atan2, sqrt
from random import Random
from mathutils import Vector, Matrix
from pathlib import Path

HERE = Path(__file__).resolve().parent
MODELS = HERE.parents[1] / 'app/src/main/assets/models'
PALETTE = {
    'Powder':'f5fbff', 'Ice':'b1d6ef', 'Snow':'e4f2ff', 'Shade':'87b5dc',
    'Pine':'09524e', 'Spruce':'117560', 'Balsam':'0a403f', 'Fir':'16605c',
    'Holly':'0c915e', 'Ink':'192242', 'Night':'283868', 'Coal':'15162b',
    'Red':'f51a37', 'Berry':'af1032', 'Wine':'790e2e', 'Blush':'ff6555',
    'Carrot':'ff690e', 'Gold':'ffb326', 'Light':'ffe780', 'Champagne':'ffdf88',
    'Lagoon':'008c9b', 'Turquoise':'13bfc1', 'Aqua':'56e6dc', 'Cobalt':'156598',
    'Timber':'80402b', 'Log':'9b5031', 'Cedar':'b36239', 'Endgrain':'d18a51',
    'Oak':'4c2b2c', 'Shadow':'301f30', 'Slate':'485a77', 'Brick':'9f4432',
    'Window':'ffae42', 'Glow':'ffdb72', 'Roof':'963237', 'TealRoof':'184450',
}
GLOSS = {'Powder':.2,'Snow':.22,'Ice':.25,'Gold':.56,'Champagne':.41,'Window':1,'Glow':1,
         'Coal':.42,'Turquoise':.31,'Red':.29,'Light':.58,'Shade':.22}
# Model layout in the editable library. In game the origins follow the terrain.
LAYOUT = {'fir':(-13,0,0),'spruce':(-8,0,0),'festive':(0,0,0),
          'chalet':(12,0,0),'lodge':(23,0,0),'snowman':(-3,0,9),
          'woolly':(0,0,9),'cranberry':(2,0,9),'mint':(4,0,9)}

def xyz(p):
    return Vector((p[0],-p[2],p[1]))

def start(name):
    global group, origin
    group = bpy.data.collections.new(name)
    bpy.context.scene.collection.children.link(group)
    origin = bpy.data.objects.new(name + ' origin',None)
    group.objects.link(origin)
    origin.location = xyz(LAYOUT[name])

def mesh(label, mat, points, faces, smooth=True):
    data = bpy.data.meshes.new(label)
    data.from_pydata([xyz(p) for p in points],[],faces)
    data.update()
    obj = bpy.data.objects.new(label,data)
    group.objects.link(obj)
    obj.parent = origin
    data.materials.append(bpy.data.materials[mat])
    if smooth:
        for face in data.polygons:
            face.use_smooth = True
    return obj

def box(label, mat, center, size, bevel=0, tilt=0):
    x,y,z = [s/2 for s in size]
    rot = Matrix.Rotation(tilt,3,'Z')
    pts = [Vector(center)+rot @ Vector((a*x,b*y,c*z)) for c in (-1,1)
           for a,b in [(-1,-1),(1,-1),(1,1),(-1,1)]]
    obj = mesh(label,mat,pts,[(3,2,1,0),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)],bool(bevel))
    if bevel:
        mod = obj.modifiers.new('Soft edge','BEVEL')
        mod.width = bevel
        mod.segments = 2
        obj.modifiers.new('Panel normals','WEIGHTED_NORMAL')
    return obj

def rings(label,mat,rows,smooth=True):
    n = len(rows[0])
    faces = []
    for j in range(len(rows)-1):
        for i in range(n):
            a,b = j*n+i,j*n+(i+1)%n
            faces.append((a,a+n,b+n,b))
    faces.extend([tuple(range(n)),tuple(reversed(range((len(rows)-1)*n,len(rows)*n)))])
    return mesh(label,mat,[p for row in rows for p in row],faces,smooth)

def lathe(label,mat,center,profile,n=16,tilt=0):
    rot = Matrix.Rotation(tilt,3,'Z')
    return rings(label,mat,[[Vector(center)+rot @ Vector((r*cos(tau*i/n),y,r*sin(tau*i/n)))
                     for i in range(n)] for y,r in profile])

def ball(label,mat,pos,r,n=10,k=6):
    rx,ry,rz = r if isinstance(r,tuple) else (r,r,r)
    rows=[]
    for j in range(k+1):
        a = (j/k-.5)*(pi-.10)
        rows.append([(pos[0]+rx*cos(a)*cos(tau*i/n),pos[1]+ry*sin(a),pos[2]+rz*cos(a)*sin(tau*i/n)) for i in range(n)])
    return rings(label,mat,rows)

def pipe(label,mat,points,r,n=7):
    path = list(map(Vector,points))
    rows = []
    ref = Vector((0,0,1))
    for j,p in enumerate(path):
        axis = (path[min(len(path)-1,j+1)]-path[max(0,j-1)]).normalized()
        if abs(axis.dot(ref))>.97:
            ref = Vector((0,1,0))
        u = axis.cross(ref).normalized()
        ref = u.cross(axis)
        radius = r[j] if isinstance(r,list) else r
        rows.append([p+radius*(u*cos(tau*i/n)+ref*sin(tau*i/n)) for i in range(n)])
    return rings(label,mat,rows)

def gift(cool):
    base,lid,satin,trim = ('Cobalt','Turquoise','Powder','Aqua') if cool else ('Berry','Red','Gold','Light')
    box('Wrapped parcel',base,(0,.38,0),(1.0,.94,1.0),.052)
    box('Lid shadow','Ink' if cool else 'Wine',(0,.78,0),(1.025,.046,1.025),.018)
    box('Lid',lid,(0,.907,0),(1.09,.224,1.09),.043)
    for side in (-1,1):
        for h,w,d in [(.37,.86,.505),(.9,.228,.549)]:
            box('Band',satin,(0,h,side*d),(.186,w,.022))
            box('Band',satin,(side*d,h,0),(.022,w,.186))
        for x in (-.325,.325):
            for y in (.22,.55):
                box('Foil diamond',trim,(x,y,side*.503),(.077,.077,.009),tilt=pi/4)
    box('Cross wrap',satin,(0,1.025,0),(.19,.019,1.09))
    box('Cross wrap',satin,(0,1.03,0),(1.09,.02,.19))
    for sign in (-1,1):
        # Flattened grosgrain loops with a real opening and contrasting edge.
        rows = []
        for j in range(19):
            a = tau*j/18
            x = sign*(.234-.208*cos(a))
            y = 1.16-.066*cos(a)+.112*sin(a)
            z = .29*x
            dx,dy = sign*.208*sin(a),.066*sin(a)+.112*cos(a)
            scale = .017/sqrt(dx*dx+dy*dy)
            rows.append([(x-dy*scale*h,y+dx*scale*h,z+.092*t) for h,t in [(1,-1),(1,1),(-1,1),(-1,-1)]])
        # Close the loop along the ribbon instead of capping its coincident ends.
        faces = []
        for j in range(18):
            for i in range(4):
                a,b = 4*j+i,4*j+(i+1)%4
                faces.append((a,(a+4)%72,(b+4)%72,b))
        mesh('Looped bow',satin,[p for row in rows[:-1] for p in row],faces,False)
        pipe('Selvedge',trim,[row[1] for row in rows],.009,5)
        box('Ribbon tail',satin,(sign*.154,1.063,-.192),(.121,.024,.467),.01).rotation_euler.z = sign*.50
    box('Knot',trim,(0,1.14,0),(.195,.183,.22),.055)

def snowman(wool):
    scarf = 'Lagoon' if wool else 'Red'
    stripe = 'Champagne' if wool else 'Powder'
    ball('Packed snow','Snow',(0,.516,0),(.643,.635,.643),18,11)
    ball('Chest','Powder',(0,1.212,0),(.502,.525,.502),18,10)
    ball('Head','Powder',(0,1.862,0),(.432,.421,.432),22,14)
    for i,(y,z) in enumerate(((.855,.555),(1.118,.501),(1.365,.475))):
        ball('Coal button','Coal',(0,y,z),.066)
    for side in (-1,1):
        ball('Coal eye','Coal',(side*.149,1.937,.4),(.058,.071,.044))
        ball('Catchlight','Powder',(side*.149-.016,1.964,.438),.016,6,4)
        ball('Rosy cheek','Blush',(side*.257,1.835,.344),(.06,.032,.026))
        pipe('Branch','Oak',[(side*.362,1.29,0),(side*.704,1.436,.032),
            (side*.886,1.651+side*.093,.087)],[.07,.052,.04])
        ball('Mitten',scarf,(side*.91,1.69+side*.093,.1),(.126,.15,.113))
        ball('Thumb',scarf,(side*.808,1.704+side*.093,.151),.067)
        pipe('Wool cuff',stripe,[(side*.784,1.532+side*.052,.06),(side*.836,1.591+side*.077,.08)],.109)
    for i in range(-2,3):
        ball('Smile','Coal',(i*.075,1.703+i*i*.016,.393),.025,7,4)
    pipe('Carrot','Carrot',[(0,1.846,.375),(.014,1.843,.493),(.077,1.806,.77)],[.087,.078,.009],12)
    lathe('Knitted scarf',scarf,(0,1.554,0),[(-.123,.352),(-.09,.45),(.041,.46),(.104,.403)],24)
    lathe('Scarf trim',stripe,(0,1.554,0),[(-.065,.457),(-.032,.462)],24)
    for i in range(2):
        x,h = -.228-i*.125,.54-i*.138
        box('Scarf end',scarf,(x,1.535-h/2,.447-i*.093),(.164,h,.102),.047,-.16)
        box('Scarf end stripe',stripe,(x-.03,1.635-h,.447-i*.093),(.17,.057,.108),.02,-.16)
    if wool:
        ball('Beanie','Red',(0,2.214,0),(.411,.327,.406),18,10)
        lathe('Beanie welt','Berry',(0,2.153,0),[(-.1,.38),(-.077,.444),(.052,.447),(.075,.38)],24)
        for i in range(18):
            a = tau*i/18
            ball('Knit stitch','Red',(.443*cos(a),2.134,.443*sin(a)),(.026,.068,.026),6,4)
        ball('Pom-pom','Powder',(.087,2.555,0),.13)
    else:
        lathe('Top hat','Ink',(0,2.109,0),[(-.065,.47),(-.05,.54),(.02,.544),(.047,.329),
             (.36,.346),(.419,.322),(.425,.18)],24,-.115)
        lathe('Satin band','Red',(0,2.109,0),[(.05,.34),(.163,.35)],24,-.115)
        ball('Snow cap','Snow',(-.049,2.528,0),(.34,.067,.346),16,6)
        for j in range(3):
            ball('Holly berry','Red',(-.23+.067*j,2.252+.031*(j%2),.30),.054)
        ball('Holly leaf','Holly',(-.293,2.275,.247),(.068,.116,.048))

def crown(main=False, narrow=False):
    rnd = Random(82 if main else (53 if narrow else 8))
    height = 13 if main else 9
    radius = 5.84 if main else (2.03 if narrow else 2.67)
    tiers = 7 if main else (6 if narrow else 5)
    lathe('Heartwood','Timber',(0,0,0),[(-.77,radius*.14),(height*.24,radius*.115),
          (height*.952,.091)],10)
    for k in range(tiers):
        fraction = k/(tiers-1)
        bottom = height*(.128+fraction*.621)
        depth = height*(.298-.047*fraction)
        width = radius*(1-.768*fraction)
        lobes = (18-k) if main else (8-k//2)
        samples = lobes*(6 if main else 4)
        angles = [tau*i/samples + .617*k for i in range(samples)]
        waviness = [rnd.uniform(.91,1.08) for _ in range(lobes)]
        tips = []
        for i,a in enumerate(angles):
            f = i*lobes/samples
            wave = (1+cos(tau*f))*.5
            size = waviness[round(f)%lobes]
            tips.append((size*(.756+.244*wave), .095-.129*wave+.046*sin(a*3.0+k)))
        def layer(label,mat,profile):
            rows=[]
            for r,h,influence in profile:
                ring=[]
                for a,(extent,dip) in zip(angles,tips):
                    rr = width*r*(1+(extent-1)*influence)
                    y = bottom+depth*(h+dip*influence)
                    ring.append((rr*cos(a),y,rr*sin(a)))
                rows.append(ring)
            obj = rings(label,mat,rows)
            if label == 'Drift':
                # Bake cool occlusion near the trunk, preserving white outward ridges.
                values = obj.data.attributes.new('skylight','FLOAT','POINT')
                for i,item in enumerate(values.data):
                    row,tip = divmod(i,samples)
                    level = (0.50,0.78,1.0,1.0,0.91,1.0 if k==tiers-1 else 0.63)[row]
                    item.value = level * min(1.0,0.31+tips[tip][0]*.75)
        layer('Fronds', ('Pine','Spruce','Fir')[k%3],
              [(.19,.035,0),(.86,-.057,1),(1,0,1),(.54,.278,.51),(.012,.719,0)])
        layer('Drift','Powder' if k%2==0 else 'Snow',
              [(.59,.155,.63),(.882,.097,1),(.922,.145,1),(.815,.275,.85),
               (.408,.569,.51),(.033,.998,0)])
        if not main:
            continue
        for j in range(lobes):
            a = angles[j*6]
            extent,dip = tips[j*6]
            r = width*extent*.981
            x,z = r*cos(a),r*sin(a)
            scale = (.285-.111*fraction)*rnd.uniform(.91,1.18)
            y = bottom+dip*depth-scale*.89
            pipe('Hook','Gold',[(x,y+scale*.72,z),(x,y+scale*1.35,z)],scale*.26,6)
            ball('Bauble',('Red','Gold','Turquoise','Red','Champagne')[(k+j)%5],(x,y,z),scale,10,7)
            ball('Glint','Light',(x-.41*scale,y+.41*scale,z-.795*scale),scale*.144,6,4)
        # Scalloped golden chains draped over the snow.
        chain=[]
        for i,a in enumerate(angles+[angles[0]]):
            extent,dip = tips[i%samples]
            y = bottom+depth*(.207+dip*.84-.068*cos(5*(a-.617*k)))
            r = width*(.934+.88*(extent-1)+.052*cos(5*(a-.617*k)))
            chain.append((r*cos(a),y,r*sin(a)))
        pipe('Gold garland','Gold',chain,.035,6)
    if main:
        # Faceted five-point star facing the start camera.
        verts=[(0,13.7,.446),(0,13.7,-.446)]
        for i in range(10):
            a,r = pi/2+tau*i/10,1.382 if i%2==0 else .646
            verts.append((r*cos(a),13.7+r*sin(a),0))
        for i in range(10):
            a,b = 2+i,2+(i+1)%10
            mesh('Star facet','Glow' if i%2 else 'Gold',verts,[(0,a,b),(1,b,a)],False)

def cabin(blue):
    roof = 'TealRoof' if blue else 'Roof'
    shutter = 'Lagoon' if blue else 'Red'
    wood = 'Cedar' if blue else 'Log'
    box('Foundation','Slate',(0,-.55,0),(7.13,2.77,9.12))
    box('Cabin','Oak',(0,2.01,0),(7,3.54,9))
    for k in range(9):
        y = .608+k*.367
        box('Pine siding',wood if k%2 else 'Timber',(0,y,0),(7.14,.323,9.12))
    for s in (-1,1):
        for end in (-1,1):
            box('Corner post','Oak',(3.52*s,2.06,4.52*end),(.287,3.58,.29))
        for k in range(7):
            box('Gable siding',wood if k%2 else 'Timber',(0,3.80+.35*k,4.5*s),
                (max(.20,6.99-1.024*k),.363,.144))
        tilt = -s*atan2(3.21,4.70)
        for label,mat,y,thick,length,bevel in [
            ('Rafters','Oak',4.68,.37,11.01,0),('Fascia',roof,4.933,.32,11.22,.065),
            ('Roof snow','Powder',5.296,.561,11.36,.213)]:
            box(label,mat,(2.35*s,y,0),(5.752,thick,length),bevel,tilt)
        for i in range(8):
            z=-4.89+1.396*i
            box('Roof bracket','Timber',(s*3.83,3.145,z),(.91,.268,.24))
            box('Brace','Oak',(s*3.91,2.81,z),(1.095,.174,.194),tilt=s*.833)
            if i%3==0:
                ball('Overhanging snow','Snow',(4.67*s,3.607,z),(.296,.31,.752),9,5)
            lathe('Icicle','Ice',(s*4.604,3.025,z+.24),[(-.23-.13*(i%3),.015),(.212,.091)],6)
    box('Snow ridge','Snow',(0,6.854,0),(.568,.453,11.34),.191)
    # Recessed windows, warm interiors and contrasting shutters.
    def window(x,y,z,side=0,loft=False):
        w,h = (1.19,1.07) if loft else (1.32,1.46)
        def panel(label,mat,u,v,d,width,height,depth,bevel=0):
            if side:
                return box(label,mat,(x+side*d,y+v,z+u),(depth,height,width),bevel)
            return box(label,mat,(x+u,y+v,z+d),(width,height,depth),bevel)
        panel('Frame','Shadow',0,0,.057,w+.26,h+.25,.204)
        panel('Lit glass','Window',0,0,.17,w,h,.057)
        for sign in (-1,1):
            panel('Muntin','Oak',sign*.196*w,0,.214,.06,h,.088)
            if not loft:
                panel('Shutter',shutter,sign*(w*.5+.317),0,.072,.322,h,.142)
                for j in (-1,1):
                    panel('Hinge','Oak',sign*(w*.5+.316),j*h*.32,.156,.284,.071,.04)
        panel('Crossbar','Oak',0,.106,.222,w,.073,.082)
        panel('Sill','Timber',0,-h/2-.133,.122,w+.453,.163,.436)
        panel('Window snow','Powder',0,-h/2-.023,.218,w+.373,.137,.312,.061)
    for s in (-1,1):
        window(s*2.091,2.028,4.553)
        for j in range(-1,2):
            window(3.56*s,1.919,j*2.744,s)
    window(0,4.626,4.573,loft=True)
    box('Door frame','Shadow',(0,1.924,4.60),(1.53,2.715,.194))
    box('Door',roof,(0,1.917,4.714),(1.305,2.434,.124))
    box('Door light','Glow',(0,2.41,4.797),(.58,.58,.057),tilt=pi/4)
    ball('Knob','Gold',(.47,1.71,4.803),.089,7,5)
    for k in range(3):
        box('Steps','Timber',(0,.473+.186*k,5.63-.371*k),(2.12,.668,.442))
    box('Porch beam','Oak',(0,3.355,5.144),(4.166,.239,1.121))
    box('Porch drift','Snow',(0,3.547,5.144),(4.237,.21,1.201),.087)
    for s in (-1,1):
        box('Porch post','Oak',(1.72*s,1.889,5.508),(.169,2.928,.157))
        box('Lantern','Glow',(1.72*s,2.659,5.638),(.271,.427,.261),.045)
        box('Lantern cap','Ink',(1.72*s,2.927,5.638),(.36,.111,.356))
    if blue:
        box('Balcony','Oak',(0,3.856,5.068),(4.61,.223,1.227))
        for i in range(-6,7):
            box('Baluster','Cedar',(.342*i,4.208,5.596),(.132,.747,.124))
        box('Rail','Oak',(0,4.59,5.611),(4.52,.121,.198))
        box('Rail snow','Snow',(0,4.702,5.611),(4.55,.148,.246),.061)
    for side in (-1,1):
        for j in range(3):
            ball('Snow bank','Snow',(side*3.49,.22-j*.34,3.8-j*3.3),(.78,.93,2.52),10,6)
    chimney = -1.96 if blue else 2.13
    box('Stack','Brick',(chimney,6.224,-1.774),(.946,3.184,.98))
    for j in range(4):
        box('Brick course','Timber',(chimney,6.215+.417*j,-1.774),(.981,.052,1.02))
    box('Chimney cap','Slate',(chimney,7.838,-1.774),(1.22,.331,1.24))
    box('Chimney snow','Snow',(chimney,8.024,-1.774),(1.23,.271,1.26),.113)

def build():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    for name,color in PALETTE.items():
        m = bpy.data.materials.new(name)
        m.diffuse_color = [pow(c/255,2.2) for c in bytes.fromhex(color)]+[1]
        m.roughness = 1-GLOSS.get(name,.118)
        shader = m.node_tree.nodes.get('Principled BSDF')
        shader.inputs['Base Color'].default_value = m.diffuse_color
        shader.inputs['Roughness'].default_value = m.roughness
        if name in ('Glow','Window'):
            shader.inputs['Emission Color'].default_value = m.diffuse_color
            shader.inputs['Emission Strength'].default_value = 2.4
        if name in ('Gold','Champagne'):
            shader.inputs['Metallic'].default_value = .43
    for name in LAYOUT:
        start(name)
        if name in ('spruce','fir','festive'):
            crown(name=='festive',name=='spruce')
        elif name in ('chalet','lodge'):
            cabin(name=='lodge')
        elif name in ('snowman','woolly'):
            snowman(name=='woolly')
        else:
            gift(name=='mint')
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(HERE/'Winter.blend'))

def export(distant=False):
    MODELS.mkdir(parents=True,exist_ok=True)
    names = ('fir','spruce') if distant else LAYOUT
    if distant:
        for name in names:
            for obj in bpy.data.collections[name].objects:
                if obj.type == 'MESH':
                    obj.modifiers.new('Distance simplification','DECIMATE').ratio = .24
    graph = bpy.context.evaluated_depsgraph_get()
    for name in names:
        vertices,indices = [],[]
        local = bpy.data.objects[name+' origin'].matrix_world.inverted()
        for obj in bpy.data.collections[name].objects:
            if obj.type != 'MESH':
                continue
            ev = obj.evaluated_get(graph)
            data = ev.to_mesh()
            transform = local @ ev.matrix_world
            normal = transform.to_3x3().inverted().transposed()
            mat = data.materials[0]
            rgba = bytes([round(255*t**.69) for t in mat.diffuse_color[:3]]+[round(255*(1-mat.roughness))])
            ambient = data.attributes.get('skylight')
            lookup = {}
            for tri in data.loop_triangles:
                for loop in tri.loops:
                    v = data.loops[loop].vertex_index
                    a,c,b = (normal @ data.corner_normals[loop].vector).normalized()
                    key = (v,round(a,4),round(b,4),round(c,4))
                    if key not in lookup:
                        x,z,y = transform @ data.vertices[v].co
                        lookup[key] = len(vertices)
                        tint = rgba
                        if ambient:
                            light = ambient.data[v].value
                            tint = bytes((round(rgba[0]*light), round(rgba[1]*(.3+.7*light)),
                                          round(rgba[2]*(.7+.3*light)), rgba[3]))
                        vertices.append(struct.pack('>6f',x,y,-z,a,b,-c)+tint)
                    indices.append(lookup[key])
            ev.to_mesh_clear()
        assert 0 < len(vertices) < 65536 and len(indices)%3 == 0
        if distant:
            name += '_far'
        with (MODELS/(name+'.bin')).open('wb') as out:
            out.write(struct.pack('>4s3fHI',b'ELK1',0,0,0,len(vertices),len(indices)))
            out.writelines(vertices)
            out.write(struct.pack('>'+str(len(indices))+'H',*indices))
        print(name,len(vertices),'vertices',len(indices)//3,'triangles')

if 'export' not in sys.argv:
    build()
export()
# Modifiers only affect the derived meshes. Never save them over the source scene.
export(distant=True)
