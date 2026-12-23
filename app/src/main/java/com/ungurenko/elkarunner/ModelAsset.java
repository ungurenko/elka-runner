package com.ungurenko.elkarunner;

import android.content.res.AssetManager;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;

/** ELK1 stores RGB and gloss. ELK2 uses those four bytes for two normalized UV coordinates. */
final class ModelAsset {
    private ModelAsset() {}

    static Mesh load(AssetManager assets, String name) {
        Mesh[] parts = new Mesh[1];
        loadParts(assets, name, parts, new float[1][3]);
        return parts[0];
    }

    static void loadParts(AssetManager assets, String name, Mesh[] meshes, float[][] pivots) {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(assets.open("models/" + name + ".bin")))) {
            int format = in.readInt();
            boolean textured = format == 0x454c4b32;
            if (!textured && format != 0x454c4b31) throw new IOException("Unknown model format");
            for (int i = 0; i < meshes.length; i++) {
                for (int j = 0; j < 3; j++) pivots[i][j] = in.readFloat();
                int vertices = in.readUnsignedShort();
                int indices = in.readInt();
                if (vertices == 0 || indices <= 0 || indices % 3 != 0) throw new IOException("Invalid mesh counts");
                MeshBuilder b = new MeshBuilder();
                for (int j = 0; j < vertices; j++) {
                    float x = in.readFloat(), y = in.readFloat(), z = in.readFloat();
                    float nx = in.readFloat(), ny = in.readFloat(), nz = in.readFloat();
                    if (textured) {
                        float u = in.readUnsignedShort()/65535f, v = in.readUnsignedShort()/65535f;
                        b.vertex(x, y, z, nx, ny, nz, u, v, 0, 1);
                        continue;
                    }
                    float r = in.readUnsignedByte()/255f, g = in.readUnsignedByte()/255f, blue = in.readUnsignedByte()/255f;
                    b.gloss(in.readUnsignedByte()/255f);
                    b.vertex(x, y, z, nx, ny, nz, r, g, blue, 1f);
                }
                for (int j = 0; j < indices; j += 3) {
                    int a = in.readUnsignedShort(), c = in.readUnsignedShort(), d = in.readUnsignedShort();
                    if (a >= vertices || c >= vertices || d >= vertices) throw new IOException("Invalid vertex index");
                    b.tri(a, c, d);
                }
                meshes[i] = new Mesh(b);
            }
            if (in.read() != -1) throw new IOException("Unexpected model data");
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load model " + name, e);
        }
    }
}
