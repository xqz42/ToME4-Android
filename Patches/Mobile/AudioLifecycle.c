/* Android may pause without stopping the SDL surface, or before the engine
 * pumps its next event. Hold the device until BOTH lifecycles are active. */
#include <SDL.h>
#include <android/log.h>
#include <jni.h>
#include <pthread.h>
#include <time.h>
#define AL_ALEXT_PROTOTYPES
#include <AL/al.h>
#include <AL/alc.h>
#include <AL/alext.h>

#define NOTE(...) __android_log_print(ANDROID_LOG_INFO, "ToME-Audio", __VA_ARGS__)
#define WARN(...) __android_log_print(ANDROID_LOG_WARN, "ToME-Audio", __VA_ARGS__)

/* The Android build statically links OpenAL Soft with SOFT_pause_device,
 * SOFT_reopen_device and SOFT_device_clock. Do not create a second context. */
static ALCdevice *output;
static pthread_mutex_t audio_lock=PTHREAD_MUTEX_INITIALIZER;
static int activity_paused, sdl_paused;
static ALuint loop_id;
static int suspended, checking;
static Uint64 paused_at;
static Uint32 check_at;
static ALCint64SOFT clock_before;

static Uint64 elapsed_ms(void)
{
    struct timespec ts;
    if (clock_gettime(CLOCK_BOOTTIME, &ts)) return SDL_GetTicks64();
    return (Uint64)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

void tome_audio_observe(unsigned int id)
{
    pthread_mutex_lock(&audio_lock);
    loop_id = id;
    pthread_mutex_unlock(&audio_lock);
}

static ALint position(void)
{
    ALint state = 0, loop = 0, sample = -1;
    if (loop_id && alIsSource(loop_id)) {
        alGetSourcei(loop_id, AL_SOURCE_STATE, &state);
        alGetSourcei(loop_id, AL_LOOPING, &loop);
        if (state == AL_PLAYING && loop)
            alGetSourcei(loop_id, AL_SAMPLE_OFFSET, &sample);
    }
    return sample;
}

static int connected(void)
{
    ALCint active = 0;
    alcGetIntegerv(output, ALC_CONNECTED, 1, &active);
    return active != 0;
}

static void reopen(void)
{
    if (alcReopenDeviceSOFT(output, NULL, NULL) != ALC_TRUE || !connected())
        WARN("output unavailable after reopen error=%x", alcGetError(output));
}

static void synchronize_output(void)
{
    int hold=activity_paused || sdl_paused;
    if (!output || hold==suspended) return;
    if (hold) {
        checking = 0;
        suspended = 1;
        paused_at = elapsed_ms();
        alcDevicePauseSOFT(output);
        NOTE("paused loop=%u sample=%d", loop_id, position());
    } else {
        Uint64 duration = elapsed_ms() - paused_at;
        /* A long suspend may invalidate the Android output track even while
         * OpenSL still reports it as connected. Rebind the backend only. */
        int refresh = duration >= 30000 || !connected();
        ALint sample = position();
        if (refresh) reopen();
        alcGetInteger64vSOFT(output, ALC_DEVICE_CLOCK_SOFT, 1, &clock_before);
        alcDeviceResumeSOFT(output);
        suspended = 0;
        checking = 1;
        check_at = SDL_GetTicks() + 1000;
        NOTE("resume ms=%llu refresh=%d loop=%u sample=%d",
             (unsigned long long)duration, refresh, loop_id, sample);
    }
}

JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_activityAudio(JNIEnv *env,jclass type,jboolean playing)
{
    (void)env; (void)type;
    pthread_mutex_lock(&audio_lock);
    activity_paused = !playing;
    synchronize_output();
    pthread_mutex_unlock(&audio_lock);
}

static int SDLCALL watch(void *unused, SDL_Event *event)
{
    (void)unused;
    if (event->type!=SDL_APP_WILLENTERBACKGROUND && event->type!=SDL_APP_DIDENTERFOREGROUND)
        return 1;
    pthread_mutex_lock(&audio_lock);
    sdl_paused=event->type==SDL_APP_WILLENTERBACKGROUND;
    synchronize_output();
    pthread_mutex_unlock(&audio_lock);
    return 1;
}

/* Bound retries and never sleep on the UI, mixer or gameplay thread. */
void tome_audio_check(void)
{
    if (pthread_mutex_trylock(&audio_lock)!=0) return;
    if (!checking || !SDL_TICKS_PASSED(SDL_GetTicks(), check_at)) {
        pthread_mutex_unlock(&audio_lock);
        return;
    }
    ALCint64SOFT now = 0;
    alcGetInteger64vSOFT(output, ALC_DEVICE_CLOCK_SOFT, 1, &now);
    if (connected() && now > clock_before) {
        NOTE("running loop=%u sample=%d", loop_id, position());
        checking = 0;
    } else if (checking++ <= 2) {
        WARN("output stalled, reconnect attempt=%d", checking - 1);
        reopen();
        alcGetInteger64vSOFT(output, ALC_DEVICE_CLOCK_SOFT, 1, &clock_before);
        check_at = SDL_GetTicks() + 2000;
    } else {
        WARN("no output after recovery, will retry on next foreground");
        checking = 0;
    }
    pthread_mutex_unlock(&audio_lock);
}

void tome_audio_install(void)
{
    ALCcontext *ctx = alcGetCurrentContext();
    ALCdevice *device = ctx ? alcGetContextsDevice(ctx) : NULL;
    if (!device) {
        WARN("OpenAL not initialized");
        return;
    }
    /* Preserve live voices across a route disconnect when available. */
    if (alIsExtensionPresent("AL_SOFTX_hold_on_disconnect")) {
        ALenum stop = alGetEnumValue("AL_STOP_SOURCES_ON_DISCONNECT_SOFT");
        if (stop) alDisable(stop);
    }
    pthread_mutex_lock(&audio_lock);
    output=device;
    suspended=sdl_paused=checking=0;
    synchronize_output();
    pthread_mutex_unlock(&audio_lock);
    SDL_AddEventWatch(watch, NULL);
}

void tome_audio_finish(void)
{
    SDL_DelEventWatch(watch, NULL);
    pthread_mutex_lock(&audio_lock);
    if (output && !suspended) alcDevicePauseSOFT(output);
    output = NULL;
    checking = 0;
    pthread_mutex_unlock(&audio_lock);
}
