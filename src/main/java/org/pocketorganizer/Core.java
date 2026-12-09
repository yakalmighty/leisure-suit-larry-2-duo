package org.pocketorganizer;

final class Core {
    static { System.loadLibrary("organizer"); }

    static native boolean start(String game, String storage);
    static native boolean run();
    static final int CANCEL_RESUME = 0, SAVE_RESUME = 1, LOAD_RESUME = 2;
    static native void requestResume(int operation);
    static native int resumeResult();
    static native void controller(int x, int y, boolean click);
    static native void stop();
    static void key(boolean down, int key, int character) {
        keyWithModifiers(down, key, character, false);
    }
    static native void keyWithModifiers(boolean down, int key, int character, boolean control);
    static native void pointer(int x, int y, boolean pressed);
    static native int[] frame();
    static native int room();
    static native long inventory();
    static native int awards();
    static native short[] audio();
}

