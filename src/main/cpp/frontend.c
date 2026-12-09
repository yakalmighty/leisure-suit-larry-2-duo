#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "libretro.h"

static void *core;
static int (*read_room)(void);
static uint64_t (*read_inventory)(void);
static uint32_t (*read_awards)(void);
static void (*request_resume)(int);
static int (*resume_result)(void);
static retro_keyboard_event_t keyboard;
static const struct retro_core_option_v2_definition *options;
static unsigned format, width, height;
static uint32_t pixels[2048 * 2048];
static int16_t samples[16384];
static size_t sample_count;
static char directory[4096], content[4096];
static int16_t pointer_x, pointer_y, stick_x, stick_y;
static bool stick_click;
static bool pointer_down, loaded, shutdown_requested;
static void (*run_core)(void), (*unload)(void), (*deinit)(void);

static void log_message(enum retro_log_level level, const char *pattern, ...) {
    va_list args;
    va_start(args, pattern);
    __android_log_vprint(level >= RETRO_LOG_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_DEBUG,
                         "OrganizerSCI", pattern, args);
    va_end(args);
}

static bool environment(unsigned command, void *data) {
    switch (command) {
    case RETRO_ENVIRONMENT_SHUTDOWN:
        shutdown_requested = true;
        return true;
    case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
        ((struct retro_log_callback *)data)->log = log_message;
        return true;
    case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
    case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
    case RETRO_ENVIRONMENT_GET_CORE_ASSETS_DIRECTORY:
        *(const char **)data = directory;
        return true;
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
        format = *(unsigned *)data;
        return format <= RETRO_PIXEL_FORMAT_RGB565;
    case RETRO_ENVIRONMENT_SET_KEYBOARD_CALLBACK:
        keyboard = ((struct retro_keyboard_callback *)data)->callback;
        return true;
    case RETRO_ENVIRONMENT_GET_CAN_DUPE:
        *(bool *)data = true;
        return true;
    case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
        *(bool *)data = false;
        return true;
    case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
        *(unsigned *)data = 2;
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2:
        options = ((struct retro_core_options_v2 *)data)->definitions;
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL:
        options = ((struct retro_core_options_v2_intl *)data)->us->definitions;
        return true;
    case RETRO_ENVIRONMENT_GET_VARIABLE: {
        struct retro_variable *var = data;
        if (!strcmp(var->key, "scummvm_pointer_device")) {
            var->value = "pointer";
            return true;
        }
        if (!strcmp(var->key, "scummvm_video_hw_acceleration")) {
            var->value = "disabled";
            return true;
        }
        for (const struct retro_core_option_v2_definition *it = options; it && it->key; it++) {
            if (!strcmp(var->key, it->key)) {
                var->value = it->default_value ? it->default_value : it->values[0].value;
                return true;
            }
        }
        var->value = NULL;
        return false;
    }
    case RETRO_ENVIRONMENT_GET_TARGET_REFRESH_RATE:
        *(float *)data = 60.0f;
        return true;
    case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS:
        return true;
    case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
    case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
    case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
    case RETRO_ENVIRONMENT_SET_GEOMETRY:
    case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO:
        return true;
    default:
        return false;
    }
}

static void video(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data || data == RETRO_HW_FRAME_BUFFER_VALID || !w || !h || w > 2048 || h > 2048) return;
    width = w;
    height = h;
    for (unsigned y = 0; y < h; y++) {
        const uint8_t *row = (const uint8_t *)data + y * pitch;
        for (unsigned x = 0; x < w; x++) {
            uint32_t color;
            if (format == RETRO_PIXEL_FORMAT_XRGB8888) {
                color = ((const uint32_t *)row)[x];
            } else {
                uint16_t value = ((const uint16_t *)row)[x];
                unsigned green_bits = format == RETRO_PIXEL_FORMAT_RGB565 ? 6 : 5;
                unsigned r = (value >> (5 + green_bits)) & 31;
                unsigned g = (value >> 5) & ((1 << green_bits) - 1);
                unsigned b = value & 31;
                color = (r * 255 / 31 << 16) | (g * 255 / ((1 << green_bits) - 1) << 8)
                        | (b * 255 / 31);
            }
            pixels[y * w + x] = 0xff000000 | color;
        }
    }
}

static size_t audio_batch(const int16_t *data, size_t frames) {
    size_t available = (sizeof(samples) / sizeof(samples[0]) - sample_count) / 2;
    size_t copied = frames < available ? frames : available;
    memcpy(samples + sample_count, data, copied * 2 * sizeof(int16_t));
    sample_count += copied * 2;
    return frames;
}

static void audio_sample(int16_t left, int16_t right) {
    int16_t stereo[] = {left, right};
    audio_batch(stereo, 1);
}

static void poll(void) {}

static int16_t input(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port != 0) return 0;
    if (device == RETRO_DEVICE_ANALOG && index == RETRO_DEVICE_INDEX_ANALOG_LEFT) {
        if (id == RETRO_DEVICE_ID_ANALOG_X) return stick_x;
        if (id == RETRO_DEVICE_ID_ANALOG_Y) return stick_y;
    }
    if (device == RETRO_DEVICE_JOYPAD) {
        if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return stick_click ? (1 << RETRO_DEVICE_ID_JOYPAD_L) : 0;
        return stick_click && id == RETRO_DEVICE_ID_JOYPAD_L;
    }
    if (index != 0 || device != RETRO_DEVICE_POINTER) return 0;
    if (id == RETRO_DEVICE_ID_POINTER_PRESSED || id == RETRO_DEVICE_ID_POINTER_COUNT)
        return pointer_down;
    if (id == RETRO_DEVICE_ID_POINTER_X) return pointer_x;
    if (id == RETRO_DEVICE_ID_POINTER_Y) return pointer_y;
    return 0;
}

JNIEXPORT jboolean JNICALL Java_org_pocketorganizer_Core_start(
        JNIEnv *env, jclass cls, jstring path, jstring storage) {
    if (core) return false;
    core = dlopen("libscummvm.so", RTLD_NOW | RTLD_LOCAL);
    if (!core) {
        log_message(RETRO_LOG_ERROR, "%s", dlerror());
        return false;
    }
    read_room = dlsym(core, "retro_organizer_room");
    read_inventory = dlsym(core, "retro_organizer_inventory");
    read_awards = dlsym(core, "retro_organizer_awards");
    request_resume = dlsym(core, "retro_organizer_request_resume");
    resume_result = dlsym(core, "retro_organizer_resume_result");
    shutdown_requested = false;
    pointer_down = stick_click = false;
    stick_x = stick_y = 0;
    const char *p = (*env)->GetStringUTFChars(env, path, NULL);
    const char *s = (*env)->GetStringUTFChars(env, storage, NULL);
    snprintf(content, sizeof(content), "%s", p);
    snprintf(directory, sizeof(directory), "%s", s);
    (*env)->ReleaseStringUTFChars(env, path, p);
    (*env)->ReleaseStringUTFChars(env, storage, s);
    void (*set_environment)(retro_environment_t) = dlsym(core, "retro_set_environment");
    void (*set_video)(retro_video_refresh_t) = dlsym(core, "retro_set_video_refresh");
    void (*set_audio)(retro_audio_sample_t) = dlsym(core, "retro_set_audio_sample");
    void (*set_batch)(retro_audio_sample_batch_t) = dlsym(core, "retro_set_audio_sample_batch");
    void (*set_poll)(retro_input_poll_t) = dlsym(core, "retro_set_input_poll");
    void (*set_input)(retro_input_state_t) = dlsym(core, "retro_set_input_state");
    void (*init)(void) = dlsym(core, "retro_init");
    void (*system_info)(struct retro_system_info *) = dlsym(core, "retro_get_system_info");
    struct retro_system_info build = {0};
    system_info(&build);
    log_message(RETRO_LOG_INFO, "Runtime %s %s", build.library_name, build.library_version);
    bool (*load)(const struct retro_game_info *) = dlsym(core, "retro_load_game");
    run_core = dlsym(core, "retro_run");
    unload = dlsym(core, "retro_unload_game");
    deinit = dlsym(core, "retro_deinit");
    set_environment(environment);
    set_video(video);
    set_audio(audio_sample);
    set_batch(audio_batch);
    set_poll(poll);
    set_input(input);
    init();
    const struct retro_game_info info = {content, NULL, 0, NULL};
    loaded = load(&info);
    if (!loaded) {
        deinit();
        dlclose(core);
        core = NULL;
    }
    return loaded;
}

JNIEXPORT void JNICALL Java_org_pocketorganizer_Core_controller(
        JNIEnv *env, jclass cls, jint x, jint y, jboolean click) {
    stick_x = x;
    stick_y = y;
    stick_click = click;
}

JNIEXPORT jboolean JNICALL Java_org_pocketorganizer_Core_run(JNIEnv *env, jclass cls) {
    if (loaded) run_core();
    return loaded && !shutdown_requested;
}

JNIEXPORT void JNICALL Java_org_pocketorganizer_Core_requestResume(JNIEnv *env, jclass cls,
                                                                   jint operation) {
    if (loaded && request_resume) request_resume(operation);
}

JNIEXPORT jint JNICALL Java_org_pocketorganizer_Core_resumeResult(JNIEnv *env, jclass cls) {
    return loaded && resume_result ? resume_result() : -1;
}

JNIEXPORT void JNICALL Java_org_pocketorganizer_Core_stop(JNIEnv *env, jclass cls) {
    if (!loaded) return;
    unload();
    deinit();
    dlclose(core);
    core = NULL;
    keyboard = NULL; options = NULL;
    loaded = false;
    width = height = sample_count = 0;
}

JNIEXPORT void JNICALL Java_org_pocketorganizer_Core_keyWithModifiers(
        JNIEnv *env, jclass cls, jboolean down, jint key, jint character, jboolean control) {
    if (keyboard) keyboard(down, key, character, control ? RETROKMOD_CTRL : 0);
}

JNIEXPORT void JNICALL Java_org_pocketorganizer_Core_pointer(
        JNIEnv *env, jclass cls, jint x, jint y, jboolean pressed) {
    if (!width || !height) return;
    pointer_x = (int16_t)((2 * x + 1) * 32767 / width - 32767);
    pointer_y = (int16_t)((2 * y + 1) * 32767 / height - 32767);
    pointer_down = pressed;
}

JNIEXPORT jint JNICALL Java_org_pocketorganizer_Core_room(JNIEnv *env, jclass cls) {
    return loaded && read_room ? read_room() : -1;
}

JNIEXPORT jlong JNICALL Java_org_pocketorganizer_Core_inventory(JNIEnv *env, jclass cls) {
    return loaded && read_inventory ? (jlong)read_inventory() : 0;
}

JNIEXPORT jint JNICALL Java_org_pocketorganizer_Core_awards(JNIEnv *env, jclass cls) {
    return loaded && read_awards ? (jint)read_awards() : 0;
}

JNIEXPORT jintArray JNICALL Java_org_pocketorganizer_Core_frame(JNIEnv *env, jclass cls) {
    if (!width || !height) return NULL;
    jint dimensions[] = {width, height};
    jintArray frame = (*env)->NewIntArray(env, width * height + 2);
    (*env)->SetIntArrayRegion(env, frame, 0, 2, dimensions);
    (*env)->SetIntArrayRegion(env, frame, 2, width * height, (jint *)pixels);
    return frame;
}

JNIEXPORT jshortArray JNICALL Java_org_pocketorganizer_Core_audio(JNIEnv *env, jclass cls) {
    if (!sample_count) return NULL;
    jshortArray output = (*env)->NewShortArray(env, sample_count);
    (*env)->SetShortArrayRegion(env, output, 0, sample_count, samples);
    sample_count = 0;
    return output;
}



