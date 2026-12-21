package com.ungurenko.elkarunner;

import static android.opengl.GLES20.*;

import android.util.Log;

/** GL-thread only. The Android surface stays fixed for the lifetime of the view. */
final class SceneBuffer {
    private final int[] ids = new int[3];
    private int width, height;
    private boolean disabled;

    int texture() { return ids[0]; }

    void resize(int w, int h, int surfaceWidth, int surfaceHeight) {
        if (disabled || (width == w && height == h)) return;
        release();
        width = w;
        height = h;
        if (w >= surfaceWidth || h >= surfaceHeight) return;

        glActiveTexture(GL_TEXTURE0);
        glGenTextures(1, ids, 0);
        glBindTexture(GL_TEXTURE_2D, ids[0]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, null);
        glBindTexture(GL_TEXTURE_2D, 0);

        glGenRenderbuffers(1, ids, 1);
        glBindRenderbuffer(GL_RENDERBUFFER, ids[1]);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT16, w, h);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);
        glGenFramebuffers(1, ids, 2);
        glBindFramebuffer(GL_FRAMEBUFFER, ids[2]);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, ids[0], 0);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, ids[1]);
        int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        if (status != GL_FRAMEBUFFER_COMPLETE || ids[0] == 0 || ids[1] == 0 || ids[2] == 0) {
            Log.w("Elka", "Scene buffer unavailable, using direct rendering: " + status);
            release();
            disabled = true;
        }
    }

    private void release() {
        glDeleteFramebuffers(1, ids, 2);
        glDeleteRenderbuffers(1, ids, 1);
        glDeleteTextures(1, ids, 0);
        ids[0] = ids[1] = ids[2] = 0;
    }

    void begin() {
        if (texture() == 0) return;
        glBindFramebuffer(GL_FRAMEBUFFER, ids[2]);
        glViewport(0, 0, width, height);
    }
}
